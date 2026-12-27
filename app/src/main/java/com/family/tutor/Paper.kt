package com.family.tutor

import androidx.room.withTransaction

fun PaperRun.ids() = parseIds(wordIds).map { it.toLong() }
fun PaperRun.missed() = parseIds(errors).map { it.toLong() }
fun PaperRun.waiting() = status=="pending" || status=="recheck"
fun PaperRun.caption() = when(status) {
    "done" -> "$via · 错 ${missed().size} 词"
    "running" -> "续听 $position/${ids().size}"
    "void" -> "未核对"
    else -> "待检查"
}
data class Draft(val en:String,val meaning:String,val source:String,val unsure:Boolean=false)
fun validEnglish(text:String)=text.trim().matches(Regex("[A-Za-z]+(?:['’ -][A-Za-z]+)*"))
fun manualDraft(text: String,source:String) = text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.map {
    val parts=it.split(Regex("[,，\\s]+"),limit=2)
    Draft(parts.first(),parts.getOrNull(1).orEmpty(),source)
}.toList()

fun mergeWords(rows:List<Draft>)=rows.groupBy { WordRules.norm(it.en) }.values.map { group ->
    group.first().copy(meaning=group.firstOrNull { it.meaning.isNotBlank() }?.meaning.orEmpty(),
        source=group.map { it.source }.distinct().joinToString("、"),unsure=group.any { it.unsure })
}

suspend fun saveList(rows:List<Draft>, title:String, source:String):List<Long> = App.db.withTransaction {
    require(rows.isNotEmpty() && rows.all { validEnglish(it.en) }) { "先补充或修正英文单词" }
    val ts=System.currentTimeMillis()
    val batch=App.dao.insertBatch(WordBatch(title=title,source=source,createdAt=ts))
    val links=mergeWords(rows).map { row ->
        val norm=WordRules.norm(row.en)
        val old=App.dao.wordByNorm(norm)
        val word=VocabWord(word=row.en.trim(),wordNorm=norm,meanings=idsJson(listOf(row.meaning.trim())),
            firstBatchId=batch,createdAt=ts)
        if(old!=null && row.meaning.isNotBlank() && parseIds(old.meanings).firstOrNull().orEmpty() in listOf("","（无释义）"))
            App.dao.updateWord(old.copy(meanings=word.meanings))
        WordGroup(batch,old?.id ?: App.dao.insertWord(word),row.source)
    }
    App.dao.joinWords(links)
    links.map { it.wordId }
}

suspend fun checkPaper(run:PaperRun, bad:Set<Long>,via:String)=App.db.withTransaction {
    val current=App.dao.paper(run.id) ?: error("找不到本次记录")
    require(current.waiting()) { "这次听写已处理" }
    current.replacementFor?.let {
        require(App.dao.paper(it)?.status=="pending") { "原记录已处理" }
        App.dao.voidPaper(it)
    } ?: App.dao.voidPaper(current.id)
    val ids=current.ids()
    val checked=current.copy(status="done",errors=idsJson(ids.filter { it in bad }.map { it.toString() }),via=via)
    App.dao.updatePaper(checked)
    App.dao.addResults(ids.map {
        WordResult(ts=current.started,wordId=it,mode=PAPER,correct=it !in bad,session="paper:${current.id}",via=via)
    })
    checked
}
