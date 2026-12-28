package com.family.tutor

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AiReplyTest {
    private fun response(text:String, finish:String="stop") = buildJsonObject {
        put("choices",buildJsonArray {
            add(buildJsonObject {
                put("finish_reason",finish)
                put("message",buildJsonObject { put("content",text) })
            })
        })
    }
    private fun fails(block:()->Unit):String {
        val e=runCatching { block() }.exceptionOrNull()
        assertTrue(e is AiException)
        return e?.message.orEmpty()
    }

    @Test fun truncatedReplyIsNotAJsonOrAuthenticationError() {
        val root=AiReply.envelope(200,"""{"choices":[{"finish_reason":"length","message":{"content":""}}],"usage":{"completion_tokens":900,"completion_tokens_details":{"reasoning_tokens":900}}}""")
        val msg=fails { AiReply.decode(root,"parse_problem") }
        assertTrue(msg.contains("太长"))
        assertEquals(msg,fails { AiReply.decode(response("""{"stem":"half"}""","length"),"parse_problem") })
    }
    @Test fun emptyMalformedAndMissingStemAreNotConfused() {
        val errors=listOf("", """{"stem":""", """{"stem":"  "}""").map {
            fails { AiReply.decode(response(it),"parse_problem") }
        }
        assertEquals(3,errors.distinct().size)
    }
    @Test fun mathWithMultiplePartsSurvivesDecoding() {
        val text="(1) 求 x² - 2x - 3 = 0 的解。\n(2) 证明结论。"
        val data=AiReply.decode(response(buildJsonObject { put("stem",text) }.toString()),"parse_problem")
        assertEquals(text,data["stem"]?.jsonPrimitive?.content)
    }
    @Test fun errorsDoNotEchoResponseOrTreatMissingVerdictAsWrong(){
        assertFalse(fails { AiReply.envelope(401,"private data") }.contains("private"))
        fails { AiReply.decode(response("""{"hint":"再试试"}"""),"guide_step") }
        fails { AiReply.decode(response("""{"verdict":"wrong"}"""),"diagnose") }
        fails { AiReply.decode(response("""{"steps":[]}"""),"full_solution") }
    }
}
