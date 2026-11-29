package com.antigravity.deck.model

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

// PC側と共有するエージェント実行状態
enum class AgentStatus(val wireValue: String, val label: String) {
    IDLE("idle", "待機"),
    THINKING("thinking", "思考中"),
    WAITING_APPROVAL("waiting_approval", "承認待ち"),
    WAITING_QUESTION("waiting_question", "質問待ち"),
    DONE("done", "完了"),
    ERROR("error", "エラー");

    companion object {
        fun parse(raw: String?): AgentStatus {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: IDLE
        }
    }
}

// 推論の深さレベル
enum class ReasoningEffort(val wireValue: String, val label: String) {
    LOW("low", "LOW"),
    MEDIUM("medium", "MED"),
    HIGH("high", "HIGH"),
    XHIGH("xhigh", "XHIGH");

    companion object {
        fun parse(raw: String?): ReasoningEffort {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: MEDIUM
        }
    }
}

// 会話履歴のロール種別
enum class MessageRole(val wireValue: String) {
    USER("user"),
    ASSISTANT("assistant");

    companion object {
        fun parse(raw: String?): MessageRole {
            return if (raw.equals("user", ignoreCase = true)) USER else ASSISTANT
        }
    }
}

// ユーザーとエージェント間の1件の会話メッセージ
data class ConversationMessage(
    val role: MessageRole,
    val content: String,
    val timestamp: String? = null
)

// 過去の会話セッション一覧用の概要データ
data class ConversationSummary(
    val id: String,
    val title: String,
    val updatedAt: String? = null,
    val messageCount: Int = 0,
    val artifactCount: Int = 0,
    val contextTokens: Int? = null
)

// 会話セッションのコンテキスト使用トークン数情報
data class ContextUsage(
    val contextTokens: Int,
    val inputTokens: Int = 0,
    val cacheReadTokens: Int = 0,
    val outputTokens: Int = 0,
    val contextLimit: Int = 1_000_000,
    val usageRatio: Float = 0f,
    val compactionCount: Int = 0
)

// 会話内で生成されたMarkdownアーティファクト
data class ArtifactDocument(
    val name: String,
    val title: String,
    val content: String,
    val summary: String? = null,
    val updatedAt: String? = null
)

// Orchestrator モードの Planner と Executor の設定モデル
data class OrchestratorConfig(
    val plannerModel: String = "Gemini 4 Neon",
    val plannerEffort: ReasoningEffort = ReasoningEffort.MEDIUM,
    val executorModel: String = "Gemini 4 Hydrogen",
    val executorEffort: ReasoningEffort = ReasoningEffort.MEDIUM
)

// ask_question ツールによる単一の選択式質問エントリ
data class QuestionEntry(
    val question: String,
    val options: List<String>,
    val isMultiSelect: Boolean = false
)

// 応答待ちの選択式質問セット
data class PendingQuestion(
    val id: String,
    val questions: List<QuestionEntry>,
    val createdAt: String? = null
)

// スマホから送信する質問回答エントリ
data class QuestionAnswerSubmission(
    val question: String,
    val selectedOptions: List<String>,
    val customText: String? = null
)

// スラッシュコマンド一覧の項目
enum class SlashCommandCategory(val wireValue: String) {
    BUILTIN("builtin"),
    WORKFLOW("workflow"),
    SKILL("skill");

    companion object {
        fun parse(raw: String?): SlashCommandCategory {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: BUILTIN
        }
    }
}

data class SlashCommandItem(
    val command: String,
    val description: String,
    val category: SlashCommandCategory = SlashCommandCategory.BUILTIN,
    val expectsArgs: Boolean = true
)

// 単一エージェントの状態モデル
data class AgentSession(
    val title: String,
    val status: AgentStatus,
    val approvalPreview: String?,
    val lastResponse: String? = null,
    val reasoningEffort: ReasoningEffort,
    val modelName: String = DEFAULT_MODEL,
    val updatedAt: String? = null,
    val messages: List<ConversationMessage> = emptyList(),
    val conversationId: String? = null,
    val conversations: List<ConversationSummary> = emptyList(),
    val artifacts: List<ArtifactDocument> = emptyList(),
    val autoApprove: Boolean = false,
    val antigravityTurbo: Boolean = false,
    val orchestratorConfig: OrchestratorConfig = OrchestratorConfig(),
    val pendingQuestion: PendingQuestion? = null,
    val slashCommands: List<SlashCommandItem> = emptyList(),
    val contextUsage: ContextUsage? = null
) {
    companion object {
        const val DEFAULT_MODEL = "Gemini 4 Hydrogen"

        val LEGACY_MODELS = setOf(
            "auto",
            "gemini-2.5-pro",
            "gemini-2.5-flash",
            "claude-sonnet-4-5",
            "o3"
        )

        val DEFAULT_AVAILABLE_MODELS = listOf(
            "Gemini 4 Neon",
            "Gemini 4 Carbon",
            "Gemini 4 Hydrogen",
            "Gemini 4 Argon",
            "Gemini 3.8 Flash",
            "Claude Opus 5.5",
            "Claude Sonnet 5.5",
            "GPT-OSS 120B",
            "Orchestrator (Neon)",
            "Orchestrator (Carbon)",
            "Orchestrator (Argon)"
        )

        fun initial(): AgentSession {
            return AgentSession(
                title = "Antigravity Agent",
                status = AgentStatus.IDLE,
                approvalPreview = null,
                reasoningEffort = ReasoningEffort.MEDIUM,
                modelName = DEFAULT_MODEL
            )
        }
    }
}

// 通知とバイブレーションの詳細設定
data class NotificationPreferences(
    val notifyOnApproval: Boolean = true,
    val showApprovalPreviewInNotification: Boolean = true,
    val notifyOnDone: Boolean = true,
    val notifyOnError: Boolean = true,
    val hapticsEnabled: Boolean = true
) {
    fun shouldNotify(status: AgentStatus): Boolean {
        return when (status) {
            AgentStatus.WAITING_APPROVAL,
            AgentStatus.WAITING_QUESTION -> notifyOnApproval
            AgentStatus.DONE -> notifyOnDone
            AgentStatus.ERROR -> notifyOnError
            AgentStatus.IDLE,
            AgentStatus.THINKING -> false
        }
    }

    fun shouldVibrate(status: AgentStatus): Boolean {
        return hapticsEnabled && shouldNotify(status)
    }
}

// WebSocket接続先設定
data class DeckEndpointConfig(
    val host: String,
    val port: Int = 8765,
    val token: String = DEFAULT_TOKEN,
    val label: String = "LAN"
) {
    fun buildWebSocketUrl(): String {
        val safeToken = URLEncoder.encode(token, "UTF-8")
        return "ws://$host:$port?token=$safeToken"
    }

    companion object {
        const val DEFAULT_PORT = 8765
        const val DEFAULT_TOKEN = "antigravity-local"

        fun usbLocalhost(token: String = DEFAULT_TOKEN): DeckEndpointConfig {
            return DeckEndpointConfig(
                host = "127.0.0.1",
                port = DEFAULT_PORT,
                token = token,
                label = "USB localhost:8765"
            )
        }
    }
}

// サーバーからの受信メッセージモデル
sealed interface ServerEvent {
    data class StateSync(
        val session: AgentSession,
        val availableModels: List<String>? = null
    ) : ServerEvent

    data class AuthAck(
        val authenticated: Boolean,
        val message: String?
    ) : ServerEvent
}

// JSONメッセージの相互変換ユーティリティ
object ProtocolCodec {

    fun decodeServerEvent(jsonText: String): ServerEvent? {
        val root = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            return null
        }

        return when (root.optString("type")) {
            "state_sync" -> {
                val item = parseSession(root) ?: return null
                val availableModels = parseAvailableModels(root.optJSONArray("available_models"))
                ServerEvent.StateSync(item, availableModels)
            }

            "session_update" -> {
                val item = parseSession(root) ?: return null
                val availableModels = parseAvailableModels(root.optJSONArray("available_models"))
                ServerEvent.StateSync(item, availableModels)
            }

            "full_sync" -> {
                val array = root.optJSONArray("sessions") ?: JSONArray()
                val activeId = root.optInt("active_session_id", -1)
                var chosenObj: JSONObject? = null
                for (idx in 0 until array.length()) {
                    val obj = array.optJSONObject(idx) ?: continue
                    if (chosenObj == null || (activeId > 0 && obj.optInt("session_id", -1) == activeId)) {
                        chosenObj = obj
                    }
                }
                val item = chosenObj?.let { parseSession(it) } ?: return null
                val availableModels = parseAvailableModels(root.optJSONArray("available_models"))
                ServerEvent.StateSync(item, availableModels)
            }

            "auth_ack" -> {
                val authenticated = root.optBoolean("authenticated", false)
                val message = if (root.isNull("message")) null else root.optString("message")
                ServerEvent.AuthAck(authenticated, message)
            }

            else -> null
        }
    }

    private fun parseAvailableModels(modelsArray: JSONArray?): List<String>? {
        if (modelsArray == null || modelsArray.length() == 0) {
            return null
        }
        val list = buildList {
            for (idx in 0 until modelsArray.length()) {
                val name = modelsArray.optString(idx, "").trim()
                if (name.isNotEmpty()) add(name)
            }
        }
        if (list.isEmpty()) {
            return null
        }
        val isAllLegacy = list.all { AgentSession.LEGACY_MODELS.contains(it.lowercase()) }
        return if (isAllLegacy) AgentSession.DEFAULT_AVAILABLE_MODELS else list
    }

    private fun parseSession(obj: JSONObject): AgentSession? {
        val title = obj.optString("title", "").ifBlank { "Antigravity Agent" }
        val status = AgentStatus.parse(obj.optString("status", "idle"))
        val preview = if (obj.isNull("approval_preview")) {
            null
        } else {
            obj.optString("approval_preview").takeIf { it.isNotEmpty() }
        }
        val lastResponse = if (obj.isNull("last_response")) {
            null
        } else {
            obj.optString("last_response").takeIf { it.isNotBlank() }
        }
        val effort = ReasoningEffort.parse(obj.optString("reasoning_effort", "medium"))
        val rawModel = obj.optString("model_name", AgentSession.DEFAULT_MODEL)
            .trim()
            .ifBlank { AgentSession.DEFAULT_MODEL }
        val modelName = if (AgentSession.LEGACY_MODELS.contains(rawModel.lowercase())) {
            AgentSession.DEFAULT_MODEL
        } else {
            rawModel
        }
        val updatedAt = if (obj.isNull("updated_at")) null else obj.optString("updated_at")
        val messages = parseMessages(obj.optJSONArray("messages"))
        val conversationId = if (obj.isNull("conversation_id")) {
            null
        } else {
            obj.optString("conversation_id").takeIf { it.isNotBlank() }
        }
        val conversations = parseConversations(obj.optJSONArray("conversations"))
        val artifacts = parseArtifacts(obj.optJSONArray("artifacts"))
        val autoApprove = obj.optBoolean("auto_approve", false)
        val antigravityTurbo = obj.optBoolean("antigravity_turbo", false)
        val orchestratorConfig = parseOrchestratorConfig(obj.optJSONObject("orchestrator_config"))
        val pendingQuestion = parsePendingQuestion(obj.optJSONObject("pending_question"))
        val slashCommands = parseSlashCommands(obj.optJSONArray("slash_commands"))
        val contextUsage = parseContextUsage(obj.optJSONObject("context_usage"))
        return AgentSession(
            title = title,
            status = status,
            approvalPreview = preview,
            lastResponse = lastResponse,
            reasoningEffort = effort,
            modelName = modelName,
            updatedAt = updatedAt,
            messages = messages,
            conversationId = conversationId,
            conversations = conversations,
            artifacts = artifacts,
            autoApprove = autoApprove,
            antigravityTurbo = antigravityTurbo,
            orchestratorConfig = orchestratorConfig,
            pendingQuestion = pendingQuestion,
            slashCommands = slashCommands,
            contextUsage = contextUsage
        )
    }

    private fun parseContextUsage(obj: JSONObject?): ContextUsage? {
        if (obj == null) return null
        if (!obj.has("context_tokens")) return null
        val contextTokens = obj.optInt("context_tokens", -1)
        if (contextTokens < 0) return null
        val contextLimit = obj.optInt("context_limit", 1_000_000).coerceAtLeast(1)
        val rawRatio = obj.optDouble("usage_ratio", contextTokens.toDouble() / contextLimit.toDouble())
        val usageRatio = rawRatio.toFloat().coerceIn(0f, 1f)
        return ContextUsage(
            contextTokens = contextTokens,
            inputTokens = obj.optInt("input_tokens", 0).coerceAtLeast(0),
            cacheReadTokens = obj.optInt("cache_read_tokens", 0).coerceAtLeast(0),
            outputTokens = obj.optInt("output_tokens", 0).coerceAtLeast(0),
            contextLimit = contextLimit,
            usageRatio = usageRatio,
            compactionCount = obj.optInt("compaction_count", 0).coerceAtLeast(0)
        )
    }

    private fun parseOrchestratorConfig(obj: JSONObject?): OrchestratorConfig {
        if (obj == null) return OrchestratorConfig()
        val plannerModel = obj.optString("planner_model", "Gemini 4 Neon").trim().ifBlank { "Gemini 4 Neon" }
        val plannerEffort = ReasoningEffort.parse(obj.optString("planner_effort", "medium"))
        val executorModel = obj.optString("executor_model", "Gemini 4 Hydrogen").trim().ifBlank { "Gemini 4 Hydrogen" }
        val executorEffort = ReasoningEffort.parse(obj.optString("executor_effort", "medium"))
        return OrchestratorConfig(
            plannerModel = plannerModel,
            plannerEffort = plannerEffort,
            executorModel = executorModel,
            executorEffort = executorEffort
        )
    }

    private fun parsePendingQuestion(obj: JSONObject?): PendingQuestion? {
        if (obj == null) return null
        val id = obj.optString("id", "").trim()
        if (id.isEmpty()) return null
        val qArray = obj.optJSONArray("questions") ?: return null
        val questions = buildList {
            for (idx in 0 until qArray.length()) {
                val item = qArray.optJSONObject(idx) ?: continue
                val text = item.optString("question", "").trim()
                if (text.isEmpty()) continue
                val optsArray = item.optJSONArray("options")
                val options = buildList {
                    if (optsArray != null) {
                        for (optIdx in 0 until optsArray.length()) {
                            val opt = optsArray.optString(optIdx, "").trim()
                            if (opt.isNotEmpty()) add(opt)
                        }
                    }
                }
                add(
                    QuestionEntry(
                        question = text,
                        options = options,
                        isMultiSelect = item.optBoolean("is_multi_select", false)
                    )
                )
            }
        }
        if (questions.isEmpty()) return null
        val createdAt = if (obj.isNull("created_at")) null else obj.optString("created_at").takeIf { it.isNotBlank() }
        return PendingQuestion(id = id, questions = questions, createdAt = createdAt)
    }

    private fun parseSlashCommands(array: JSONArray?): List<SlashCommandItem> {
        if (array == null || array.length() == 0) return emptyList()
        return buildList {
            for (idx in 0 until array.length()) {
                val item = array.optJSONObject(idx) ?: continue
                val command = item.optString("command", "").trim()
                if (command.isEmpty()) continue
                val description = item.optString("description", "").trim()
                val category = SlashCommandCategory.parse(item.optString("category", "builtin"))
                val expectsArgs = item.optBoolean("expects_args", true)
                add(
                    SlashCommandItem(
                        command = command,
                        description = description,
                        category = category,
                        expectsArgs = expectsArgs
                    )
                )
            }
        }
    }

    private fun parseConversations(array: JSONArray?): List<ConversationSummary> {
        if (array == null || array.length() == 0) {
            return emptyList()
        }
        return buildList {
            for (idx in 0 until array.length()) {
                val item = array.optJSONObject(idx) ?: continue
                val id = item.optString("id", "").trim()
                if (id.isEmpty()) continue
                val title = item.optString("title", "").trim().ifBlank { id.take(8) }
                val updatedAt = if (item.isNull("updated_at")) {
                    null
                } else {
                    item.optString("updated_at").takeIf { it.isNotBlank() }
                }
                val contextTokens = if (item.isNull("context_tokens") || !item.has("context_tokens")) {
                    null
                } else {
                    item.optInt("context_tokens", -1).takeIf { it >= 0 }
                }
                add(
                    ConversationSummary(
                        id = id,
                        title = title,
                        updatedAt = updatedAt,
                        messageCount = item.optInt("message_count", 0).coerceAtLeast(0),
                        artifactCount = item.optInt("artifact_count", 0).coerceAtLeast(0),
                        contextTokens = contextTokens
                    )
                )
            }
        }
    }

    private fun parseArtifacts(array: JSONArray?): List<ArtifactDocument> {
        if (array == null || array.length() == 0) {
            return emptyList()
        }
        return buildList {
            for (idx in 0 until array.length()) {
                val item = array.optJSONObject(idx) ?: continue
                val name = item.optString("name", "").trim()
                val content = item.optString("content", "").trim()
                if (name.isEmpty() || content.isEmpty()) continue
                val title = item.optString("title", "").trim().ifBlank { name }
                val summary = if (item.isNull("summary")) {
                    null
                } else {
                    item.optString("summary").takeIf { it.isNotBlank() }
                }
                val updatedAt = if (item.isNull("updated_at")) {
                    null
                } else {
                    item.optString("updated_at").takeIf { it.isNotBlank() }
                }
                add(
                    ArtifactDocument(
                        name = name,
                        title = title,
                        content = content,
                        summary = summary,
                        updatedAt = updatedAt
                    )
                )
            }
        }
    }

    private fun parseMessages(messagesArray: JSONArray?): List<ConversationMessage> {
        if (messagesArray == null || messagesArray.length() == 0) {
            return emptyList()
        }
        return buildList {
            for (idx in 0 until messagesArray.length()) {
                val item = messagesArray.optJSONObject(idx) ?: continue
                val content = item.optString("content", "").trim()
                if (content.isEmpty()) {
                    continue
                }
                val role = MessageRole.parse(item.optString("role", "assistant"))
                val timestamp = if (item.isNull("timestamp")) {
                    null
                } else {
                    item.optString("timestamp").takeIf { it.isNotBlank() }
                }
                add(
                    ConversationMessage(
                        role = role,
                        content = content,
                        timestamp = timestamp
                    )
                )
            }
        }
    }

    fun commandApprove(): String =
        JSONObject().put("type", "approve").toString()

    fun commandReject(reason: String = "スマートフォンから拒否されました"): String =
        JSONObject()
            .put("type", "reject")
            .put("reason", reason)
            .toString()

    fun commandSendPrompt(prompt: String): String =
        JSONObject()
            .put("type", "send_prompt")
            .put("prompt", prompt)
            .toString()

    fun commandSetReasoningEffort(effort: ReasoningEffort): String =
        JSONObject()
            .put("type", "set_reasoning_effort")
            .put("reasoning_effort", effort.wireValue)
            .toString()

    fun commandSetModel(modelName: String): String =
        JSONObject()
            .put("type", "set_model")
            .put("model_name", modelName)
            .toString()

    fun commandSimulateLifecycle(): String =
        JSONObject()
            .put("type", "simulate_lifecycle")
            .toString()

    fun commandSelectConversation(conversationId: String): String =
        JSONObject()
            .put("type", "select_conversation")
            .put("conversation_id", conversationId)
            .toString()

    fun commandSetAutoApprove(enabled: Boolean): String =
        JSONObject()
            .put("type", "set_auto_approve")
            .put("enabled", enabled)
            .toString()

    fun commandSetOrchestratorConfig(
        config: OrchestratorConfig,
        activateOrchestrator: Boolean = true
    ): String =
        JSONObject()
            .put("type", "set_orchestrator_config")
            .put("planner_model", config.plannerModel)
            .put("planner_effort", config.plannerEffort.wireValue)
            .put("executor_model", config.executorModel)
            .put("executor_effort", config.executorEffort.wireValue)
            .put("activate_orchestrator", activateOrchestrator)
            .toString()

    fun commandAnswerQuestion(
        questionId: String,
        answers: List<QuestionAnswerSubmission>,
        dismissToPc: Boolean = false
    ): String {
        val answersArray = JSONArray()
        answers.forEach { item ->
            val obj = JSONObject()
                .put("question", item.question)
                .put("selected_options", JSONArray(item.selectedOptions))
            val custom = item.customText?.trim()
            if (!custom.isNullOrEmpty()) {
                obj.put("custom_text", custom)
            }
            answersArray.put(obj)
        }
        return JSONObject()
            .put("type", "answer_question")
            .put("question_id", questionId)
            .put("answers", answersArray)
            .put("dismiss_to_pc", dismissToPc)
            .toString()
    }

    // QRコード文字列や手入力文字列を接続設定へ変換する
    fun parsePairingInput(rawInput: String): DeckEndpointConfig? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null

        if (text.startsWith("{")) {
            val obj = try {
                JSONObject(text)
            } catch (_: Exception) {
                return null
            }
            val wsUrl = obj.optString("wsUrl", "")
            if (wsUrl.startsWith("ws://") || wsUrl.startsWith("wss://")) {
                parseWsUrl(wsUrl)?.let { return it }
            }
            val host = obj.optString("host", "").trim()
            if (host.isEmpty()) return null
            val port = obj.optInt("port", DeckEndpointConfig.DEFAULT_PORT)
            val token = obj.optString("token", DeckEndpointConfig.DEFAULT_TOKEN)
            return DeckEndpointConfig(host = host, port = port, token = token, label = "LAN ($host:$port)")
        }

        if (text.startsWith("ws://") || text.startsWith("wss://")) {
            return parseWsUrl(text)
        }

        val hostPort = text.split(":")
        val host = hostPort.firstOrNull()?.trim().orEmpty()
        if (host.isEmpty()) return null
        val port = hostPort.getOrNull(1)?.toIntOrNull() ?: DeckEndpointConfig.DEFAULT_PORT
        val label = if (host == "127.0.0.1" || host == "localhost") "USB $host:$port" else "LAN ($host:$port)"
        return DeckEndpointConfig(host = host, port = port, token = DeckEndpointConfig.DEFAULT_TOKEN, label = label)
    }

    private fun parseWsUrl(wsUrl: String): DeckEndpointConfig? {
        val uri = try {
            URI(wsUrl)
        } catch (_: Exception) {
            return null
        }
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else DeckEndpointConfig.DEFAULT_PORT
        var token = DeckEndpointConfig.DEFAULT_TOKEN
        uri.rawQuery?.split("&")?.forEach { pair ->
            val sep = pair.indexOf('=')
            if (sep > 0) {
                val key = URLDecoder.decode(pair.substring(0, sep), "UTF-8")
                if (key == "token") {
                    token = URLDecoder.decode(pair.substring(sep + 1), "UTF-8")
                }
            }
        }
        val label = if (host == "127.0.0.1" || host == "localhost") "USB $host:$port" else "LAN ($host:$port)"
        return DeckEndpointConfig(host = host, port = port, token = token, label = label)
    }
}
