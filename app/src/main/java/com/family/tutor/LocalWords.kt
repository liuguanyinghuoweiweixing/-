package com.family.tutor

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

suspend fun localLines(ctx: Context,path:String):List<String> = withContext(Dispatchers.IO) {
    val image=InputImage.fromFilePath(ctx,Uri.fromFile(File(path)))
    val reader=TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    try {
        suspendCancellableCoroutine { continuation ->
            reader.process(image).addOnSuccessListener { result ->
                val lines=result.textBlocks.flatMap { it.lines }
                    .sortedWith(compareBy({it.boundingBox?.top},{it.boundingBox?.left}))
                    .map { it.text.trim().replace(Regex("""^\d+[.、)）:\s]+"""),"") }
                    .filter { it.isNotBlank() }
                continuation.resume(lines)
            }.addOnFailureListener { continuation.resumeWithException(it) }
        }
    } finally { reader.close() }
}

fun localDraft(line:String,source:String):Draft {
    val word=Regex("""^[A-Za-z]+(?:['’-][A-Za-z]+)*""").find(line)?.value
        ?: return Draft(line,"",source,true)
    val meaning=line.substring(word.length).trim().trimStart(',', '，', ':', '：',' ')
    return Draft(word,meaning,source,meaning.isBlank()||meaning.firstOrNull()?.isDigit()==true)
}
