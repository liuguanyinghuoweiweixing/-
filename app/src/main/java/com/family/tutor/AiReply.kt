package com.family.tutor

import kotlinx.serialization.json.*

/** Do not show the provider's raw body (it may contain the submitted text or credentials). */
internal object AiReply {
    private fun JsonObject.string(key: String) =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()

    fun envelope(status: Int, body: String): JsonObject {
        if (status !in 200..299) throw AiException(when (status) {
            401, 403 -> "接口验证失败，请在设置中检查 API Key 和权限。"
            402 -> "接口余额不足，请联系家长。"
            413 -> "照片太大，请只拍一道题。"
            429 -> "请求太频繁，请稍后再试。"
            else -> "学习服务请求失败（$status），请稍后再试。"
        })
        val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            ?: throw AiException("学习服务未返回有效数据，请稍后重试。")
        if (root["error"] != null && root["error"] != JsonNull)
            throw AiException("学习服务未能完成请求，请稍后重试。")
        return root
    }

    fun decode(root: JsonObject, purpose: String): JsonObject {
        val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: throw AiException("没有收到回答，请重新尝试。")
        when (choice.string("finish_reason")) {
            "length" -> throw AiException("回答太长，未能完整返回。请重试，或只拍一道题。")
            "content_filter" -> throw AiException("无法处理这次内容，请换一道题。")
            "stop" -> Unit
            else -> throw AiException("回答中断，请稍后重试。")
        }
        val text = (choice["message"] as? JsonObject)?.string("content").orEmpty()
        if (text.isBlank()) throw AiException("这次没有收到回答，请重试。")
        val obj = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: throw AiException("没有读懂这次回答，请重试。")
        val valid = when (purpose) {
            "parse_problem" -> obj.string("stem").isNotEmpty()
            "guide_step" -> obj.string("hint").isNotEmpty() &&
                obj.string("verdict") in setOf("correct", "partial", "wrong", "no_idea")
            "diagnose" -> obj.string("summary").isNotEmpty() &&
                obj.string("verdict") in setOf("correct", "partial", "wrong")
            "full_solution" -> (obj["steps"] as? JsonArray)?.let { steps ->
                steps.isNotEmpty() && steps.all { it is JsonPrimitive && it.isString && it.content.isNotBlank() }
            } == true
            else -> true
        }
        if (!valid) throw AiException(if (purpose == "parse_problem")
            "没有读出完整题干，请重新识别或手动补全。" else "这次回答不完整，请重试。")
        return obj
    }
}
