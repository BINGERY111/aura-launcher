package com.auralauncher.ai.ai

import com.auralauncher.ai.model.AiConfig
import com.auralauncher.ai.model.RemoteModelInfo
import com.auralauncher.ai.model.ThinkingDepth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class LlmToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

data class LlmTurnResponse(
    val content: String,
    val reasoningContent: String,
    val toolCalls: List<LlmToolCall>
)

class DeepSeekClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun resolveChatEndpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }

    private fun resolveModelsEndpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
            .removeSuffix("/chat/completions")
            .trimEnd('/')
        return if (trimmed.endsWith("/models")) trimmed else "$trimmed/models"
    }

    /**
     * Automatically fetches all available models from the user's configured Base URL + API Key
     * via standard OpenAI/DeepSeek GET /models endpoint.
     */
    suspend fun fetchModels(baseUrl: String, apiKey: String): Result<List<RemoteModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = baseUrl.trim()
            val cleanKey = apiKey.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) { "请输入有效的 API 地址" }
            require(cleanKey.isNotEmpty()) { "请先输入 API Key" }

            val req = Request.Builder()
                .url(resolveModelsEndpoint(cleanUrl))
                .addHeader("Authorization", "Bearer $cleanKey")
                .addHeader("Accept", "application/json")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("拉取模型列表失败 (HTTP ${resp.code}): ${raw.take(200)}")
                }
                val root = json.parseToJsonElement(raw).jsonObject
                val dataArr = root["data"]?.jsonArray
                    ?: root["models"]?.jsonArray
                    ?: throw IllegalStateException("接口未返回标准 models 列表")

                val models = dataArr.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (id.isEmpty()) return@mapNotNull null
                    val owner = obj["owned_by"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    classifyRemoteModel(id, owner)
                }.distinctBy { it.id }

                // Prioritize DeepSeek flagship models cleanly at the top
                models.sortedWith(
                    compareByDescending<RemoteModelInfo> { it.id.contains("deepseek", ignoreCase = true) }
                        .thenByDescending { it.isThinkingCapable }
                        .thenBy { it.id.lowercase() }
                )
            }
        }
    }

    private fun classifyRemoteModel(id: String, owner: String): RemoteModelInfo {
        val l = id.lowercase()
        val thinkingCapable = l.contains("reasoner") || l.contains("r1") ||
            l.contains("v4") || l.contains("v3.2") || l.contains("thinking") ||
            l.contains("deepseek-pro") || l.contains("o1") || l.contains("o3") || l.contains("qwq")
        val tag = when {
            l.contains("reasoner") || l.contains("r1") -> "深度思考"
            l.contains("v4-pro") || l.contains("pro") -> "旗舰思考"
            l.contains("flash") || l.contains("mini") || l.contains("lite") -> "极速轻量"
            l.contains("deepseek-chat") || l.contains("v3") -> "均衡推荐"
            l.contains("coder") -> "代码专精"
            thinkingCapable -> "支持思考"
            else -> owner.take(10)
        }
        return RemoteModelInfo(
            id = id,
            ownedBy = owner,
            tag = tag,
            isThinkingCapable = thinkingCapable
        )
    }

    private fun JsonObjectBuilder.applyDeepSeekThinkingParams(
        config: AiConfig,
        includeExtraThinkingParams: Boolean
    ) {
        val modelLower = config.model.lowercase()
        val inherentlyReasoner = modelLower.contains("reasoner") || modelLower.contains("-r1")
        val thinkingActive = when (config.thinkingDepth) {
            ThinkingDepth.OFF -> false
            ThinkingDepth.LOW, ThinkingDepth.HIGH, ThinkingDepth.MAX -> true
            ThinkingDepth.AUTO -> inherentlyReasoner
        }

        // Per DeepSeek API protocol: omit temperature when thinking mode is active
        if (!thinkingActive) {
            put("temperature", config.temperature.toDouble())
        }

        if (!includeExtraThinkingParams) return

        when (config.thinkingDepth) {
            ThinkingDepth.AUTO -> {
                // Respect model's native default behavior
            }
            ThinkingDepth.OFF -> {
                put("thinking", buildJsonObject { put("type", "disabled") })
                put("reasoning_effort", "none")
            }
            ThinkingDepth.LOW -> {
                put("thinking", buildJsonObject { put("type", "enabled") })
                put("reasoning_effort", "low")
            }
            ThinkingDepth.HIGH -> {
                put("thinking", buildJsonObject { put("type", "enabled") })
                put("reasoning_effort", "high")
            }
            ThinkingDepth.MAX -> {
                put("thinking", buildJsonObject { put("type", "enabled") })
                put("reasoning_effort", "max")
            }
        }
    }

    suspend fun streamChatCompletion(
        config: AiConfig,
        messages: JsonArray,
        tools: JsonArray? = null,
        onContentDelta: (String) -> Unit = {},
        onReasoningDelta: (String) -> Unit = {}
    ): Result<LlmTurnResponse> = withContext(Dispatchers.IO) {
        val firstTry = executeStreamOnce(config, messages, tools, includeThinkingParams = true, onContentDelta, onReasoningDelta)
        if (firstTry.isFailure && config.thinkingDepth != ThinkingDepth.AUTO) {
            val msg = firstTry.exceptionOrNull()?.message.orEmpty()
            // Graceful fallback for third-party gateways that don't yet support DeepSeek thinking/reasoning_effort fields
            if (msg.contains("HTTP 400") || msg.contains("HTTP 422")) {
                return@withContext executeStreamOnce(config, messages, tools, includeThinkingParams = false, onContentDelta, onReasoningDelta)
            }
        }
        firstTry
    }

    private fun executeStreamOnce(
        config: AiConfig,
        messages: JsonArray,
        tools: JsonArray?,
        includeThinkingParams: Boolean,
        onContentDelta: (String) -> Unit,
        onReasoningDelta: (String) -> Unit
    ): Result<LlmTurnResponse> = runCatching {
        require(config.apiKey.isNotBlank()) { "尚未配置 DeepSeek API Key，请先在设置中填写" }

        val bodyObj = buildJsonObject {
            put("model", config.model.ifBlank { "deepseek-chat" })
            put("messages", messages)
            put("stream", true)
            applyDeepSeekThinkingParams(config, includeExtraThinkingParams = includeThinkingParams)
            if (tools != null && tools.isNotEmpty()) {
                put("tools", tools)
                put("tool_choice", "auto")
            }
        }

        val req = Request.Builder()
            .url(resolveChatEndpoint(config.baseUrl))
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string()?.take(500).orEmpty()
                throw IllegalStateException("API 请求失败 (HTTP ${resp.code}): $errBody")
            }

            val body = resp.body ?: throw IllegalStateException("API 返回空响应体")
            val contentSb = StringBuilder()
            val reasoningSb = StringBuilder()

            val tcId = HashMap<Int, StringBuilder>()
            val tcName = HashMap<Int, StringBuilder>()
            val tcArgs = HashMap<Int, StringBuilder>()

            BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (trimmed.isEmpty() || !trimmed.startsWith("data:")) continue
                    val payload = trimmed.removePrefix("data:").trim()
                    if (payload == "[DONE]") break

                    val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
                        ?: continue
                    val choices = root["choices"]?.jsonArray ?: continue
                    val firstChoice = choices.firstOrNull()?.jsonObject ?: continue
                    val delta = firstChoice["delta"]?.jsonObject ?: continue

                    delta["content"]?.jsonPrimitive?.contentOrNull?.let { chunk ->
                        if (chunk.isNotEmpty()) {
                            contentSb.append(chunk)
                            onContentDelta(chunk)
                        }
                    }
                    delta["reasoning_content"]?.jsonPrimitive?.contentOrNull?.let { rChunk ->
                        if (rChunk.isNotEmpty()) {
                            reasoningSb.append(rChunk)
                            onReasoningDelta(rChunk)
                        }
                    }

                    delta["tool_calls"]?.jsonArray?.forEach { tcElem ->
                        val tcObj = tcElem.jsonObject
                        val idx = tcObj["index"]?.jsonPrimitive?.intOrNull ?: 0
                        tcObj["id"]?.jsonPrimitive?.contentOrNull?.let { idPart ->
                            tcId.getOrPut(idx) { StringBuilder() }.append(idPart)
                        }
                        val fn = tcObj["function"]?.jsonObject
                        fn?.get("name")?.jsonPrimitive?.contentOrNull?.let { namePart ->
                            tcName.getOrPut(idx) { StringBuilder() }.append(namePart)
                        }
                        fn?.get("arguments")?.jsonPrimitive?.contentOrNull?.let { argPart ->
                            tcArgs.getOrPut(idx) { StringBuilder() }.append(argPart)
                        }
                    }
                }
            }

            val assembledCalls = tcName.keys.sorted().mapNotNull { idx ->
                val name = tcName[idx]?.toString()?.trim().orEmpty()
                if (name.isEmpty()) null else LlmToolCall(
                    id = tcId[idx]?.toString()?.ifBlank { "call_$idx" } ?: "call_$idx",
                    name = name,
                    argumentsJson = tcArgs[idx]?.toString()?.ifBlank { "{}" } ?: "{}"
                )
            }

            LlmTurnResponse(
                content = contentSb.toString(),
                reasoningContent = reasoningSb.toString(),
                toolCalls = assembledCalls
            )
        }
    }

    suspend fun completeJsonObject(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val first = executeJsonOnce(config, systemPrompt, userPrompt, includeThinkingParams = true)
        if (first.isFailure && config.thinkingDepth != ThinkingDepth.AUTO) {
            val msg = first.exceptionOrNull()?.message.orEmpty()
            if (msg.contains("HTTP 400") || msg.contains("HTTP 422")) {
                return@withContext executeJsonOnce(config, systemPrompt, userPrompt, includeThinkingParams = false)
            }
        }
        first
    }

    private fun executeJsonOnce(
        config: AiConfig,
        systemPrompt: String,
        userPrompt: String,
        includeThinkingParams: Boolean
    ): Result<String> = runCatching {
        require(config.apiKey.isNotBlank()) { "尚未配置 DeepSeek API Key" }
        val isReasoner = config.model.contains("reasoner", ignoreCase = true) ||
            config.thinkingDepth in setOf(ThinkingDepth.LOW, ThinkingDepth.HIGH, ThinkingDepth.MAX)

        val bodyObj = buildJsonObject {
            put("model", config.model.ifBlank { "deepseek-chat" })
            put("stream", false)
            applyDeepSeekThinkingParams(config.copy(temperature = 0.2f), includeExtraThinkingParams = includeThinkingParams)
            if (!isReasoner) {
                put("response_format", buildJsonObject { put("type", "json_object") })
            }
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }

        val req = Request.Builder()
            .url(resolveChatEndpoint(config.baseUrl))
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("API 请求失败 (HTTP ${resp.code}): ${rawBody.take(400)}")
            }
            val root = json.parseToJsonElement(rawBody).jsonObject
            val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                ?: throw IllegalStateException("响应缺少 content 字段")
            extractPureJson(content)
        }
    }

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "请先输入 API Key" }
            val bodyObj = buildJsonObject {
                put("model", config.model.ifBlank { "deepseek-chat" })
                put("max_tokens", 24)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "回复OK")
                    })
                })
            }
            val req = Request.Builder()
                .url(resolveChatEndpoint(config.baseUrl))
                .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(bodyObj.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${text.take(220)}")
                }
                val reply = runCatching {
                    json.parseToJsonElement(text).jsonObject["choices"]
                        ?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("message")?.jsonObject
                        ?.get("content")?.jsonPrimitive?.contentOrNull
                }.getOrNull().orEmpty()
                "连接成功 (${config.model} · ${config.thinkingDepth.displayName}): ${reply.take(40).ifBlank { "OK" }}"
            }
        }
    }

    private fun extractPureJson(raw: String): String {
        val trimmed = raw.trim()
        val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(trimmed)?.groupValues?.get(1)?.trim()
        if (!fenced.isNullOrBlank()) return fenced
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }
        return trimmed
    }

    companion object {
        fun buildAssistantToolCallMessage(
            content: String,
            toolCalls: List<LlmToolCall>,
            reasoningContent: String = ""
        ): JsonObject {
            return buildJsonObject {
                put("role", "assistant")
                put("content", JsonPrimitive(content))
                if (reasoningContent.isNotEmpty()) {
                    put("reasoning_content", reasoningContent)
                }
                put("tool_calls", buildJsonArray {
                    for (tc in toolCalls) {
                        add(buildJsonObject {
                            put("id", tc.id)
                            put("type", "function")
                            put("function", buildJsonObject {
                                put("name", tc.name)
                                put("arguments", tc.argumentsJson)
                            })
                        })
                    }
                })
            }
        }

        fun buildToolResultMessage(toolCallId: String, resultText: String): JsonObject {
            return buildJsonObject {
                put("role", "tool")
                put("tool_call_id", toolCallId)
                put("content", resultText)
            }
        }

        fun buildSimpleMessage(role: String, content: String): JsonObject {
            return buildJsonObject {
                put("role", role)
                put("content", content)
            }
        }
    }
}
