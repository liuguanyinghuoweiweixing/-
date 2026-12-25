package com.family.tutor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** 全局容器：数据库、配置、设置读写。所有数据存本机。 */
object App {
    lateinit var ctx: Context
    lateinit var db: AppDb
    lateinit var dao: TutorDao

    fun init(context: Context) {
        if (::db.isInitialized) return
        ctx = context.applicationContext
        db = Room.databaseBuilder(ctx, AppDb::class.java, "tutor.db").build()
        dao = db.dao()
    }
}

object Prefs {
    suspend fun grade(): String = App.dao.setting("grade") ?: ""
    suspend fun apiKey(): String = App.dao.setting("api_key") ?: ""
    suspend fun parentPinHash(): String = App.dao.setting("parent_pin") ?: ""
    suspend fun set(k: String, v: String) = App.dao.putSetting(Setting(k, v))
}

object Repo {
    suspend fun seedIfNeeded() {
        if (App.dao.nodeCount() == 0) {
            App.dao.insertNodes(Seed.nodes)
            App.dao.upsertMethodScopes(Seed.methods)
            // 初始化所有知识点状态
            for (n in Seed.nodes) App.dao.upsertMastery(MasteryState(n.id))
        }
    }

    /** 保存一次真实作答（普通/复习），写证据并更新掌握度与 FSRS。 */
    suspend fun saveQuizEvidence(
        nodeId: String,
        questionId: Long,
        attemptId: Long?,
        aiVerdict: Boolean,
        selfReport: Float,
        hintTier: String,
        d0: Int,
        isReview: Boolean,
        reviewFail: Boolean = false,
        tagJson: String = "{}"
    ): Evidence {
        val now = System.currentTimeMillis()
        val old = App.dao.mastery(nodeId) ?: MasteryState(nodeId = nodeId)
        var applied = MasteryEngine.applyQuiz(old, now, aiVerdict, selfReport, hintTier, d0, isReview)
        if (isReview) {
            applied = if (aiVerdict) Fsrs.scheduleOnSuccess(applied, now) else Fsrs.scheduleOnFail(applied, now)
        } else {
            // 让新学的知识点排进之后的周场
            if (applied.dueDate == null) {
                applied = applied.copy(
                    dueDate = now + 2 * DAY_MS,
                    fsrsS = if (applied.fsrsS <= 0f) 1f else applied.fsrsS,
                    fsrsIntervalDays = if (applied.fsrsIntervalDays <= 0f) 2f else applied.fsrsIntervalDays
                )
            }
        }
        val ev = Evidence(
            ts = now, kind = K_QUIZ, nodeId = nodeId, questionId = questionId, attemptId = attemptId,
            aiVerdict = if (aiVerdict) 1f else 0f, selfReport = selfReport, hintTier = hintTier,
            d0 = d0.toFloat(), alpha = MasteryEngine.alpha(old.nQuiz),
            mBefore = old.m, mAfter = applied.m,
            source = if (isReview) "review" else "normal", reviewFail = reviewFail, tagJson = tagJson
        )
        val id = App.dao.insertEvidence(ev)
        App.dao.upsertMastery(applied)
        return ev.copy(id = id)
    }

    suspend fun saveSeedGap(nodeId: String, questionId: Long): Evidence {
        val now = System.currentTimeMillis()
        val old = App.dao.mastery(nodeId) ?: MasteryState(nodeId = nodeId)
        val applied = MasteryEngine.applySeedGap(old, now)
        val ev = Evidence(
            ts = now, kind = K_SEED_GAP, nodeId = nodeId, questionId = questionId,
            hintTier = MasteryEngine.SOLUTION, source = "initial_profile"
        )
        val id = App.dao.insertEvidence(ev)
        App.dao.upsertMastery(applied)
        return ev.copy(id = id)
    }

    /** 为到期且启用模板的节点补变式题（离线模板，确定性）。 */
    suspend fun ensureDueVariants(now: Long, masteries: List<MasteryState>, questions: List<Question>): List<Question> {
        val out = questions.toMutableList()
        val have = questions.filter { it.source == "variant" }.mapNotNull { parseIds(it.nodeIds).firstOrNull() }.toSet()
        for (st in masteries) {
            if (st.nQuiz <= 0 || st.graduatedAt != null || (st.dueDate ?: 0L) > now) continue
            if (st.nodeId in have) continue
            val node = App.dao.node(st.nodeId) ?: continue
            if (!node.variantEnabled) continue
            val q = VariantTemplates.generate(node.id, now) ?: continue
            val newId = App.dao.insertQuestion(q.copy(createdAt = now))
            out.add(q.copy(id = newId))
            App.dao.insertPack(ReviewPack(nodeId = node.id, weekKey = "w" + (now / (7 * DAY_MS)), questionIds = idsJson(listOf(newId.toString())), generatedAt = now))
        }
        return out
    }

    suspend fun buildWeekly(now: Long = System.currentTimeMillis()): List<Long> {
        val masteries = App.dao.allMastery()
        var questions = App.dao.allQuestions()
        questions = ensureDueVariants(now, masteries, questions)
        val evidences = App.dao.allEvidence()
        return SessionBuilder.buildWeeklySession(now, masteries, questions, evidences)
    }

    /** 用本地库计算 7 天 / 30 天报告数据。 */
    suspend fun weeklyReportData(days: Int, now: Long = System.currentTimeMillis()): ReportData {
        val since = now - days * DAY_MS
        val evidences = App.dao.allEvidence().filter { it.ts >= since && it.kind == K_QUIZ }
        val nodes = App.dao.nodes().associateBy { it.id }
        val masteries = App.dao.allMastery()
        val quizCount = evidences.size
        val allEv = App.dao.allEvidence().filter { it.kind == K_QUIZ }
        val mWithBefore = mutableListOf<ReportRow>()
        for (st in masteries) {
            val node = nodes[st.nodeId] ?: continue
            if (st.nQuiz == 0) continue
            val evs = allEv.filter { it.nodeId == st.nodeId }
            val lastBefore = evs.maxByOrNull { it.ts }?.mBefore ?: 0f
            mWithBefore.add(
                ReportRow(
                    nodeId = st.nodeId, name = node.name, subject = node.subject, m = st.m, prev = lastBefore,
                    nQuiz = st.nQuiz, graduated = st.graduatedAt != null, seedGap = st.seedGapOpen
                )
            )
        }
        val sortedWeak = mWithBefore.sortedBy { it.m }.take(8)
        val dist = evidences.groupingBy { causeOf(it.tagJson) }.eachCount().toList().sortedByDescending { it.second }
        val selfAvg = evidences.mapNotNull { it.selfReport }.average().takeIf { !it.isNaN() } ?: 0.0
        val aiAvg = evidences.mapNotNull { it.aiVerdict }.average().takeIf { !it.isNaN() } ?: 0.0
        val gaps = evidences.filter { (it.ds ?: 0f) > 0f && (it.d0 ?: 0f) > 0f && (it.ds ?: 0f) - (it.d0 ?: 0f) >= 2f }
            .mapNotNull { e -> nodes[e.nodeId]?.let { it.name to "主观${e.ds}★ / 客观${e.d0}★" } }.distinct()
        return ReportData(
            days = days, quizCount = quizCount,
            rows = mWithBefore.sortedBy { it.m },
            weakTop = sortedWeak,
            causeDist = dist,
            selfAvg = selfAvg, aiAvg = aiAvg,
            hiddenGaps = gaps,
            newNodes = masteries.count { it.nQuiz > 0 },
            graduated = masteries.count { it.graduatedAt != null }
        )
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
