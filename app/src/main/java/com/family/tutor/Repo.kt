package com.family.tutor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.room.withTransaction
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.WeekFields
import kotlin.random.Random

/** 全局容器：数据库、配置、设置读写。所有数据存本机。 */
object App {
    lateinit var ctx: Context
    lateinit var db: AppDb
    lateinit var dao: TutorDao

    @Synchronized fun init(context: Context) {
        if (::db.isInitialized) return
        ctx = context.applicationContext
        db = Room.databaseBuilder(ctx, AppDb::class.java, "tutor.db")
            .addMigrations(AppDb.MIGRATION_1_2, AppDb.MIGRATION_2_3)
            .build()
        dao = db.dao()
    }
}

object Prefs {
    suspend fun grade(): String = App.dao.setting("grade") ?: ""
    suspend fun apiKey(): String {
        val stored = App.dao.setting("api_key") ?: return ""
        if (stored.isBlank()) return ""
        if (LocalSecretVault.isEncrypted(stored)) return runCatching { LocalSecretVault.decrypt(stored) }.getOrDefault("")
        // Upgrade keys written by earlier builds without ever re-saving plaintext.
        val encrypted = LocalSecretVault.encrypt(stored)
        App.dao.putSetting(Setting("api_key", encrypted))
        return stored
    }
    suspend fun parentPinHash(): String = App.dao.setting("parent_pin") ?: ""
    suspend fun set(k: String, v: String) {
        val value = if (k == "api_key" && v.isNotBlank()) LocalSecretVault.encrypt(v) else v
        App.dao.putSetting(Setting(k, value))
    }
}

object Repo {
    suspend fun seedIfNeeded() {
        if (App.dao.nodeCount() > 0 && App.dao.node("H-1A")==null) App.db.withTransaction {
            App.dao.insertNodes(Seed.senior)
            App.dao.upsertMethodScopes(Seed.methods)
        }
        if (App.dao.nodeCount() == 0) {
            App.dao.insertNodes(Seed.nodes)
            App.dao.upsertMethodScopes(Seed.methods)
            // 初始化所有知识点状态
            for (n in Seed.nodes) App.dao.upsertMastery(MasteryState(n.id))
        }
    }

    /** 保存一次真实作答（普通/复习），写证据并更新掌握度与复习间隔。 */
    suspend fun saveQuizEvidence(
        nodeId: String,
        questionId: Long,
        attemptId: Long?,
        attempt: Attempt? = null,
        aiVerdict: Boolean,
        selfReport: Float,
        hintTier: String,
        d0: Int,
        isReview: Boolean,
        reviewFail: Boolean = false,
        tagJson: String = "{}",
        weeklyKey: String? = null
    ): Evidence {
        val now = System.currentTimeMillis()
        return App.db.withTransaction {
            val persistedAttemptId = attempt?.let { App.dao.insertAttempt(it.copy(questionId = questionId)) } ?: attemptId
            val old = App.dao.mastery(nodeId) ?: MasteryState(nodeId = nodeId)
            var applied = MasteryEngine.applyQuiz(old, now, aiVerdict, selfReport, hintTier, d0, isReview)
            if (isReview) {
                applied = if (aiVerdict) IntervalScheduler.scheduleOnSuccess(applied, now) else IntervalScheduler.scheduleOnFail(applied, now)
            } else if (applied.dueDate == null) {
                // 让新学的知识点排进之后的周场
                applied = applied.copy(
                    dueDate = now + 2 * DAY_MS,
                    fsrsS = if (applied.fsrsS <= 0f) 1f else applied.fsrsS,
                    fsrsIntervalDays = if (applied.fsrsIntervalDays <= 0f) 2f else applied.fsrsIntervalDays
                )
            }
            val ev = Evidence(
                ts = now, kind = K_QUIZ, nodeId = nodeId, questionId = questionId, attemptId = persistedAttemptId,
                aiVerdict = if (aiVerdict) 1f else 0f, selfReport = selfReport, hintTier = hintTier,
                d0 = d0.toFloat(), alpha = MasteryEngine.alpha(old.nQuiz),
                mBefore = old.m, mAfter = applied.m,
                source = if (isReview) "review" else "normal", reviewFail = reviewFail, tagJson = tagJson
            )
            val id = App.dao.insertEvidence(ev)
            App.dao.upsertMastery(applied)
            if (isReview) removeFromWeeklyPack(persistedQuestionId = questionId, weekKey = weeklyKey ?: weeklySessionKey(now), now = now)
            ev.copy(id = id)
        }
    }

    suspend fun saveSeedGap(nodeId: String, questionId: Long): Evidence {
        val now = System.currentTimeMillis()
        return App.db.withTransaction {
            val old = App.dao.mastery(nodeId) ?: MasteryState(nodeId = nodeId)
            val applied = MasteryEngine.applySeedGap(old, now)
            val ev = Evidence(
                ts = now, kind = K_SEED_GAP, nodeId = nodeId, questionId = questionId,
                hintTier = MasteryEngine.SOLUTION, source = "initial_profile"
            )
            val id = App.dao.insertEvidence(ev)
            App.dao.upsertMastery(applied)
            ev.copy(id = id)
        }
    }

    /** Upgrade startup reconciliation: snapshots are rebuilt from the append-only evidence log. */
    suspend fun reconcileMastery() {
        App.db.withTransaction {
            val byNode = App.dao.allEvidence().groupBy { it.nodeId }
            val now = System.currentTimeMillis()
            for (node in App.dao.nodes()) {
                val events = byNode[node.id].orEmpty()
                if (events.isNotEmpty()) {
                    App.dao.upsertMastery(MasteryEngine.replay(node.id, events, now).copy(recomputedAt = now))
                }
            }
        }
    }

    /** 为到期且启用模板的节点补变式题（离线模板，确定性）。 */
    suspend fun ensureDueVariants(now: Long, masteries: List<MasteryState>, questions: List<Question>): List<Question> {
        val out = questions.toMutableList()
        for (st in masteries) {
            if (st.nQuiz <= 0 || st.graduatedAt != null || (st.dueDate ?: 0L) > now) continue
            val node = App.dao.node(st.nodeId) ?: continue
            if (!node.variantEnabled) continue
            val variants = out.filter { it.source == "variant" && parseIds(it.nodeIds).firstOrNull() == node.id }.toMutableList()
            val stems = variants.map { it.stemText }.toMutableSet()
            while (variants.size < 2) {
                var candidate: Question? = null
                for (attempt in 0 until 16) {
                    val seed = now + variants.size * 104_729L + attempt * 37L
                    val generated = VariantTemplates.generate(node.id, now, Random(seed))
                    if (generated != null && generated.stemText !in stems) {
                        candidate = generated
                        break
                    }
                }
                val q = candidate ?: break
                val newId = App.dao.insertQuestion(q.copy(createdAt = now))
                val saved = q.copy(id = newId)
                out.add(saved)
                variants.add(saved)
                stems.add(saved.stemText)
            }
        }
        return out
    }

    suspend fun buildWeekly(now: Long = System.currentTimeMillis()): List<Long> {
        val weekKey = weeklySessionKey(now)
        App.dao.weeklyPack(weekKey)?.let { cached ->
            if (cached.consumedAt != null) return emptyList()
            return parseIds(cached.questionIds).mapNotNull { it.toLongOrNull() }
        }
        val masteries = App.dao.allMastery()
        var questions = App.dao.allQuestions()
        questions = ensureDueVariants(now, masteries, questions)
        val evidences = App.dao.allEvidence()
        val ids = SessionBuilder.buildWeeklySession(now, masteries, questions, evidences)
        if (ids.isEmpty()) return emptyList()
        return App.db.withTransaction {
            val racedCache = App.dao.weeklyPack(weekKey)
            if (racedCache != null) {
                if (racedCache.consumedAt != null) emptyList()
                else parseIds(racedCache.questionIds).mapNotNull { it.toLongOrNull() }
            } else {
                val participants = ids.mapNotNull { qid -> questions.firstOrNull { it.id == qid } }
                    .flatMap { parseIds(it.nodeIds).take(1) }.distinct()
                for (nodeId in participants) {
                    App.dao.insertPack(
                        ReviewPack(nodeId = nodeId, weekKey = weekKey, questionIds = idsJson(ids.map { it.toString() }), generatedAt = now)
                    )
                }
                ids
            }
        }
    }

    suspend fun consumeWeekly(weekKey: String? = null) {
        val now = System.currentTimeMillis()
        App.dao.consumeWeeklyPack(weekKey ?: weeklySessionKey(now), now)
    }

    fun currentWeeklyKey(now: Long = System.currentTimeMillis()): String = weeklySessionKey(now)

    private fun weeklySessionKey(now: Long): String {
        val date = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val isoWeek = WeekFields.ISO
        return "session_v2_${date.get(isoWeek.weekBasedYear())}w${date.get(isoWeek.weekOfWeekBasedYear())}"
    }

    private suspend fun removeFromWeeklyPack(persistedQuestionId: Long, weekKey: String, now: Long) {
        val cached = App.dao.weeklyPack(weekKey) ?: return
        if (cached.consumedAt != null) return
        val ids = parseIds(cached.questionIds).mapNotNull { it.toLongOrNull() }
        if (persistedQuestionId !in ids) return
        val remaining = ids.filterNot { it == persistedQuestionId }
        App.dao.updateWeeklyQuestions(weekKey, idsJson(remaining.map { it.toString() }))
        if (remaining.isEmpty()) App.dao.consumeWeeklyPack(weekKey, now)
    }

    /** 用本地库计算 7 天 / 30 天报告数据。 */
    suspend fun weeklyReportData(days: Int, now: Long = System.currentTimeMillis()): ReportData {
        val nodes = App.dao.nodes().associateBy { it.id }
        return ReportCalculator.calculate(days, now, nodes, App.dao.allEvidence())
    }

    fun causeOf(tagJson: String): String = runCatching {
        val obj = appJson.parseToJsonElement(tagJson)
        if (obj is kotlinx.serialization.json.JsonObject) {
            (obj["ai"] as? kotlinx.serialization.json.JsonObject)?.get("cause")?.toString()?.trim('"') ?: "未归类"
        } else "未归类"
    }.getOrDefault("未归类")
}

data class ReportRow(
    val nodeId: String, val name: String, val subject: String,
    val m: Float, val prev: Float, val nQuiz: Int, val graduated: Boolean, val seedGap: Boolean
)

data class ReportData(
    val days: Int, val quizCount: Int,
    val rows: List<ReportRow>, val weakTop: List<ReportRow>,
    val causeDist: List<Pair<String, Int>>,
    val selfAvg: Double, val aiAvg: Double,
    val hiddenGaps: List<Pair<String, String>>,
    val newNodes: Int, val graduated: Int
)

/** Pure period calculation so the displayed report can be verified from evidence alone. */
object ReportCalculator {
    fun calculate(
        days: Int,
        now: Long,
        nodes: Map<String, KnowledgeNode>,
        evidence: List<Evidence>,
        periodStart: Long? = null
    ): ReportData {
        val periodDays = days.coerceAtLeast(1)
        val since = periodStart ?: (now - periodDays * DAY_MS)
        val all = evidence.filter { it.ts <= now }
        val period = all.filter { it.ts >= since && it.kind == K_QUIZ }
        val rows = mutableListOf<ReportRow>()
        val graduatedThisPeriod = mutableSetOf<String>()
        val newThisPeriod = mutableSetOf<String>()
        for ((nodeId, events) in all.groupBy { it.nodeId }) {
            val node = nodes[nodeId] ?: continue
            if (events.none { it.kind == K_QUIZ || it.kind == K_MIGRATION }) continue
            val before = MasteryEngine.replay(nodeId, events.filter { it.ts < since }, since)
            val current = MasteryEngine.replay(nodeId, events, now)
            val activity = events.filter { it.kind == K_QUIZ && it.ts >= since }
            if (before.nQuiz == 0 && activity.isNotEmpty()) newThisPeriod.add(nodeId)
            if (before.graduatedAt == null && current.graduatedAt != null && current.graduatedAt >= since) {
                graduatedThisPeriod.add(nodeId)
            }
            rows.add(
                ReportRow(
                    nodeId = nodeId, name = node.name, subject = node.subject,
                    m = current.m, prev = before.m, nQuiz = activity.size,
                    graduated = current.graduatedAt != null, seedGap = current.seedGapOpen
                )
            )
        }
        val ordered = rows.sortedBy { it.m }
        val selfAvg = period.mapNotNull { it.selfReport }.average().takeIf { !it.isNaN() } ?: 0.0
        val aiAvg = period.mapNotNull { it.aiVerdict }.average().takeIf { !it.isNaN() } ?: 0.0
        val gaps = period.filter { (it.ds ?: 0f) > 0f && (it.d0 ?: 0f) > 0f && (it.ds ?: 0f) - (it.d0 ?: 0f) >= 2f }
            .mapNotNull { e -> nodes[e.nodeId]?.let { it.name to "主观${e.ds}★ / 客观${e.d0}★" } }.distinct()
        val causes = period.groupingBy { Repo.causeOf(it.tagJson) }.eachCount().toList().sortedByDescending { it.second }
        return ReportData(
            days = periodDays,
            quizCount = period.size,
            rows = ordered,
            weakTop = ordered.take(8),
            causeDist = causes,
            selfAvg = selfAvg,
            aiAvg = aiAvg,
            hiddenGaps = gaps,
            newNodes = newThisPeriod.size,
            graduated = graduatedThisPeriod.size
        )
    }
}

/** 文件与图片工具。 */
object Files {
    fun photosDir(ctx: Context): File = File(ctx.filesDir, "photos").apply { mkdirs() }

    fun newPhotoFile(ctx: Context): File = File(photosDir(ctx), "p_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}.jpg")

    fun copyUri(ctx: Context, uri: Uri): String {
        val file = newPhotoFile(ctx)
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { out -> input.copyTo(out) }
        }
        return file.absolutePath
    }

    /** 压图并转 base64（长边 ≤1600，JPEG 80）。 */
    fun base64Jpeg(path: String, maxSide: Int = 1600, quality: Int = 80): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = BitmapFactory.decodeFile(path, opts) ?: return ""
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { matrix.setRotate(180f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        if (!matrix.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        val curMax = maxOf(bmp.width, bmp.height)
        if (curMax > maxSide) {
            val scale = maxSide.toFloat() / curMax
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
        }
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }
}
