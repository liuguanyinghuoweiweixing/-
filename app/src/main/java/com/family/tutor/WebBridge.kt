package com.family.tutor

import android.app.Activity
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Narrow bridge between the local prototype and the Android use cases.
 * The page never receives database handles or the API key; it only gets JSON DTOs.
 */
class WebBridge(
    private val activity: Activity,
    private val webView: WebView,
    private val scope: CoroutineScope
) {
    private fun callback(id: String, ok: Boolean, data: Any? = null, error: String? = null) {
        val result = JSONObject().apply {
            put("ok", ok)
            if (data != null) put("data", data)
            if (error != null) put("error", error)
        }
        val js = "window.NativeAdapter&&window.NativeAdapter.receive(${JSONObject.quote(id)},${result})"
        activity.runOnUiThread { webView.evaluateJavascript(js, null) }
    }

    private fun o(payload: String): JSONObject = runCatching { JSONObject(payload) }.getOrElse { JSONObject() }
    private fun JSONObject.str(k: String): String = optString(k, "")
    private fun jsonList(values: List<String>): JSONArray = JSONArray().apply { values.forEach(::put) }

    @JavascriptInterface
    fun call(id: String, action: String, payload: String) {
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { handle(action, o(payload)) }
                callback(id, true, result)
            } catch (e: Exception) {
                callback(id, false, error = e.message ?: "操作失败")
            }
        }
    }

    @JavascriptInterface
    fun speak(text: String, rate: Float) {
        activity.runOnUiThread { Tts.speak(activity, text, rate) }
    }

    private suspend fun handle(action: String, p: JSONObject): Any {
        App.init(activity)
        Repo.seedIfNeeded()
        return when (action) {
            "settings.get" -> settingsGet()
            "settings.set" -> settingsSet(p)
            "file.saveData" -> saveData(p)
            "home.snapshot" -> homeSnapshot()
            "questions.list" -> questionsList()
            "study.createQuestion" -> createQuestion(p)
            "study.save" -> saveStudy(p)
            "ai.parseProblem" -> parseProblem(p)
            "ai.guideStep" -> guideStep(p)
            "ai.solution" -> solution(p)
            "ai.diagnose" -> diagnose(p)
            "ai.parseWordList" -> parseWordList(p)
            "review.start" -> reviewStart()
            "review.answer" -> reviewAnswer(p)
            "vocab.list" -> vocabList()
            "vocab.import" -> vocabImport(p)
            "vocab.answer" -> vocabAnswer(p)
            "parent.setPin" -> parentSetPin(p)
            "parent.verify" -> parentVerify(p)
            "parent.report" -> parentReport(p)
            "parent.comment" -> parentComment(p)
            else -> throw IllegalArgumentException("未知操作：$action")
        }
    }

    private suspend fun settingsGet(): JSONObject = JSONObject().apply {
        put("grade", Prefs.grade().ifBlank { "九上" })
        put("accent", App.dao.setting("theme_accent") ?: "blue")
        put("mode", App.dao.setting("theme_mode") ?: "system")
        val key = Prefs.apiKey()
        put("apiConfigured", key.isNotBlank())
        put("keyTail", key.takeLast(4))
        put("parentPinSet", Prefs.parentPinHash().isNotBlank())
    }

    private suspend fun settingsSet(p: JSONObject): JSONObject {
        if (p.has("grade")) Prefs.set("grade", p.str("grade"))
        if (p.has("accent")) Prefs.set("theme_accent", p.str("accent"))
        if (p.has("mode")) Prefs.set("theme_mode", p.str("mode"))
        if (p.has("apiKey")) Prefs.set("api_key", p.str("apiKey"))
        return settingsGet()
    }

    private fun saveData(p: JSONObject): JSONObject {
        val raw = p.str("data").substringAfter(",", p.str("data"))
        val bytes = Base64.decode(raw, Base64.DEFAULT)
        val file = Files.newPhotoFile(activity)
        file.writeBytes(bytes)
        return JSONObject().put("path", file.absolutePath)
    }

    private suspend fun homeSnapshot(): JSONObject {
        val nodes = App.dao.nodes().associateBy { it.id }
        val mastery = App.dao.allMastery().associateBy { it.nodeId }
        val questions = App.dao.allQuestions()
        val words = App.dao.wordCount()
        val due = mastery.values.count { (it.dueDate ?: 0L) <= System.currentTimeMillis() && it.nQuiz > 0 }
        val recent = JSONArray()
        questions.take(3).forEach { q ->
            val nid = parseIds(q.nodeIds).firstOrNull()
            val st = mastery[nid]
            recent.put(JSONObject().apply {
                put("stem", q.stemText)
                put("status", when { st == null || st.nQuiz == 0 -> "未测"; st.graduatedAt != null -> "已掌握"; else -> "待攻克" })
            })
        }
        return JSONObject().apply {
            put("grade", Prefs.grade().ifBlank { "九上" })
            put("nodes", nodes.size)
            put("questions", questions.size)
            put("due", due)
            put("words", words)
            put("recent", recent)
        }
    }

    private suspend fun questionsList(): JSONArray {
        val nodes = App.dao.nodes().associateBy { it.id }
        val mastery = App.dao.allMastery().associateBy { it.nodeId }
        return JSONArray().apply {
            App.dao.allQuestions().forEach { q ->
                val ids = parseIds(q.nodeIds)
                val primary = ids.firstOrNull()
                val st = mastery[primary]
                put(JSONObject().apply {
                    put("id", q.id); put("subject", q.subject); put("stem", q.stemText)
                    put("answer", q.answerText); put("difficulty", q.difficultyD0)
                    put("node", ids.joinToString("、") { nodes[it]?.name ?: it })
                    put("status", when { st == null || st.nQuiz == 0 -> "未测"; st.graduatedAt != null -> "已掌握"; else -> "待攻克" })
                    put("gap", st?.seedGapOpen == true); put("imagePath", q.imagePath ?: "")
                    put("createdAt", q.createdAt)
                })
            }
        }
    }

    private suspend fun createQuestion(p: JSONObject): JSONObject {
        val q = Question(
            subject = p.str("subject"), stemText = p.str("stem"), answerText = p.str("answer"),
            type = p.str("type"), difficultyD0 = p.optInt("difficulty", 3).coerceIn(1, 5),
            nodeIds = idsJson(List(p.optJSONArray("nodeIds")?.length() ?: 0) { p.optJSONArray("nodeIds")!!.optString(it) }),
            imagePath = p.str("imagePath").ifBlank { null }, draftImagePath = p.str("draftImagePath").ifBlank { null },
            source = "photo", createdAt = System.currentTimeMillis()
        )
        return JSONObject().put("questionId", App.dao.insertQuestion(q))
    }

    private suspend fun saveStudy(p: JSONObject): JSONObject {
        val qid = p.optLong("questionId")
        val nid = p.str("nodeId")
        val now = System.currentTimeMillis()
        val attempt = Attempt(
            questionId = qid,
            entryMode = p.str("mode").ifBlank { "blank" },
            hintRounds = p.optInt("hintRounds"),
            usedFullSolution = p.optBoolean("usedSolution"),
            selfReport = p.optDouble("selfReport", 0.0).toFloat(),
            startedAt = now,
            endedAt = now
        )
        Repo.saveQuizEvidence(nid, qid, null, attempt, p.optBoolean("aiVerdict"), p.optDouble("selfReport", 0.0).toFloat(), p.str("hintTier").ifBlank { MasteryEngine.INDEP }, p.optInt("difficulty", 3), false, tagJson = JSONObject().put("ai", JSONObject().put("cause", p.str("cause").ifBlank { "未归类" })).toString())
        return JSONObject().put("saved", true)
    }

    private suspend fun parseProblem(p: JSONObject): JSONObject {
        val all = App.dao.nodes()
        val parsed = Ai.parseProblem(p.str("imagePath"), Prefs.grade().ifBlank { "九上" }, all)
        val node = parsed.nodeIds.firstOrNull()?.let { id -> all.firstOrNull { it.id == id } }
        return JSONObject().apply { put("subject", parsed.subject); put("stem", parsed.stem); put("type", parsed.type); put("difficulty", parsed.d0); put("answer", parsed.answer); put("confidence", parsed.confidence); put("nodeIds", jsonList(parsed.nodeIds)); put("nodeName", node?.name ?: "") }
    }

    private suspend fun guideStep(p: JSONObject): JSONObject {
        val nodeId = p.str("nodeId")
        val node = App.dao.node(nodeId)
        val allowed = allowedMethods(App.dao.methodScopes(), App.dao.unlocks(), Prefs.grade().ifBlank { "九上" }).toList()
        val result = Ai.guideStep(p.str("stem"), node?.name ?: p.str("nodeName"), Prefs.grade().ifBlank { "九上" }, allowed, p.optInt("round", 1), 4, p.str("history"), p.str("childAnswerImage").ifBlank { null }, "当前知识点掌握情况由本机记录决定，避免超纲。")
        return JSONObject().apply { put("verdict", result.verdict); put("stuck", result.stuck); put("hint", result.hint); put("done", result.done) }
    }

    private suspend fun solution(p: JSONObject): JSONObject = JSONObject().put("steps", jsonList(Ai.fullSolution(p.str("stem"), p.str("nodeName"), Prefs.grade().ifBlank { "九上" }, emptyList())))

    private suspend fun diagnose(p: JSONObject): JSONObject {
        val r = Ai.diagnose(p.str("stem"), Prefs.grade().ifBlank { "九上" }, p.str("problemImage"), p.str("draftImage").ifBlank { null })
        return JSONObject().apply { put("verdict", r.verdict); put("where", r.where); put("summary", r.summary); put("cause", r.cause) }
    }

    private suspend fun parseWordList(p: JSONObject): JSONArray = JSONArray().apply { Ai.parseWordList(p.str("imagePath"), Prefs.grade().ifBlank { "九上" }).forEach { w -> put(JSONObject().apply { put("w", w.word); put("ph", w.phonetic); put("pos", w.pos); put("m", w.meaning) }) } }

    private suspend fun reviewStart(): JSONObject {
        val ids = Repo.buildWeekly()
        val items = JSONArray()
        ids.forEach { id -> App.dao.question(id)?.let { q -> items.put(JSONObject().apply { put("id", q.id); put("kind", if (q.source == "variant") "variant" else "origin"); put("stem", q.stemText); put("difficulty", q.difficultyD0); put("answer", q.answerText); put("nodeId", parseIds(q.nodeIds).firstOrNull() ?: "") }) } }
        return JSONObject().put("ids", jsonList(ids.map(Long::toString))).put("items", items).put("weekKey", Repo.currentWeeklyKey())
    }

    private suspend fun reviewAnswer(p: JSONObject): JSONObject {
        val q = App.dao.question(p.optLong("questionId")) ?: throw IllegalArgumentException("题目不存在")
        Repo.saveQuizEvidence(parseIds(q.nodeIds).firstOrNull() ?: throw IllegalArgumentException("知识点不存在"), q.id, null, null, p.optBoolean("correct"), if (p.optBoolean("correct")) 1f else 0f, MasteryEngine.INDEP, q.difficultyD0, true, !p.optBoolean("correct"), weeklyKey = p.str("weekKey"))
        return JSONObject().put("saved", true)
    }

    private suspend fun vocabList(): JSONArray = JSONArray().apply { App.dao.allWords().forEach { w -> put(JSONObject().apply { put("id", w.id); put("w", w.word); put("ph", w.phonetic); put("pos", w.pos); put("m", parseIds(w.meanings).firstOrNull() ?: "") }) } }

    private suspend fun vocabImport(p: JSONObject): JSONObject {
        val rows = p.optJSONArray("rows") ?: JSONArray(); val batchId = App.dao.insertBatch(WordBatch(title = p.str("title").ifBlank { "Web 导入" }, source = p.str("source").ifBlank { "manual" }, createdAt = System.currentTimeMillis())); var added = 0; var skipped = 0
        for (i in 0 until rows.length()) { val r = rows.getJSONObject(i); val norm = WordRules.norm(r.str("w")); if (norm.isBlank()) continue; if (App.dao.wordByNorm(norm) != null) { skipped++; continue }; App.dao.insertWord(VocabWord(word = r.str("w"), wordNorm = norm, phonetic = r.str("ph"), pos = r.str("pos"), meanings = idsJson(listOf(r.str("m"))), firstBatchId = batchId, createdAt = System.currentTimeMillis())); added++ }
        return JSONObject().put("added", added).put("skipped", skipped)
    }

    private suspend fun vocabAnswer(p: JSONObject): JSONObject {
        val w = App.dao.allWords().firstOrNull { it.id == p.optLong("wordId") } ?: throw IllegalArgumentException("单词不存在")
        val dim = p.str("dim"); val old = App.dao.wordDim(w.id, dim) ?: WordDimState("${w.id}|$dim", w.id, dim); val next = WordRules.applyAnswer(old, p.optBoolean("correct"), System.currentTimeMillis(), p.optInt("replays")); App.dao.upsertWordDim(next); return JSONObject().put("saved", true)
    }

    private suspend fun parentSetPin(p: JSONObject): JSONObject { val pin = p.str("pin"); if (!pin.matches(Regex("\\d{4,6}"))) throw IllegalArgumentException("请输入 4~6 位数字 PIN"); Prefs.set("parent_pin", ParentPinHasher.hash(pin)); return JSONObject().put("unlocked", true) }

    private suspend fun parentVerify(p: JSONObject): JSONObject { val stored = Prefs.parentPinHash(); if (stored.isBlank() || !ParentPinHasher.verify(p.str("pin"), stored)) throw IllegalArgumentException("PIN 不正确"); if (ParentPinHasher.needsUpgrade(stored)) Prefs.set("parent_pin", ParentPinHasher.hash(p.str("pin"))); return JSONObject().put("unlocked", true) }

    private suspend fun parentReport(p: JSONObject): JSONObject { val d = Repo.weeklyReportData(p.optInt("days", 7)); return JSONObject().apply { put("days", d.days); put("quizCount", d.quizCount); put("newNodes", d.newNodes); put("graduated", d.graduated); put("selfAvg", d.selfAvg); put("aiAvg", d.aiAvg); put("rows", JSONArray().apply { d.rows.forEach { r -> put(JSONObject().apply { put("name", r.name); put("subject", r.subject); put("m", r.m); put("prev", r.prev); put("nQuiz", r.nQuiz); put("graduated", r.graduated); put("seedGap", r.seedGap) }) } }); put("causes", JSONArray().apply { d.causeDist.forEach { put(JSONObject().put("name", it.first).put("count", it.second)) } }); put("gaps", JSONArray().apply { d.hiddenGaps.forEach { put(JSONObject().put("name", it.first).put("text", it.second)) } }) } }

    private suspend fun parentComment(p: JSONObject): JSONObject = JSONObject().put("comment", Ai.reportComment(p.str("text")))
}
