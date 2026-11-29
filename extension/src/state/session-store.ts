// 単一エージェントの状態管理、承認待機解決、およびデバッグ用シミュレーション制御

import { EventEmitter } from "node:events";
import {
  AgentStatus,
  ContextUsage,
  DEFAULT_AVAILABLE_MODELS,
  DEFAULT_MODEL,
  DEFAULT_ORCHESTRATOR_CONFIG,
  formatQuestionAnswerForAgent,
  OrchestratorConfig,
  parseAntigravityModelId,
  PendingQuestion,
  QuestionAnswerItem,
  ReasoningEffort,
  resolveOrchestratorPresetModelName,
  SlashCommandItem
} from "../config/antigravity-bindings";
import { BUILTIN_SLASH_COMMANDS } from "../config/slash-commands";
import {
  ArtifactDocument,
  ConversationMessage,
  ConversationSummary
} from "./transcript-reader";

export { ArtifactDocument, ConversationMessage, ConversationSummary };

export interface AgentSession {
  title: string;
  status: AgentStatus;
  approval_preview: string | null;
  last_response: string | null;
  messages: ConversationMessage[];
  conversation_id: string | null;
  conversations: ConversationSummary[];
  artifacts: ArtifactDocument[];
  reasoning_effort: ReasoningEffort;
  model_name: string;
  auto_approve: boolean;
  antigravity_turbo: boolean;
  orchestrator_config: OrchestratorConfig;
  pending_question: PendingQuestion | null;
  slash_commands: SlashCommandItem[];
  context_usage: ContextUsage | null;
  updated_at: string;
}

export interface ApprovalDecision {
  decision: "allow" | "deny" | "ask";
  reason?: string;
}

interface PendingApprovalEntry {
  resolve: (result: ApprovalDecision) => void;
  timer: NodeJS.Timeout;
  isSimulation: boolean;
}

export class SessionStore extends EventEmitter {
  private session: AgentSession;
  private conversationId?: string;
  private pendingApproval: PendingApprovalEntry | null = null;
  private pendingQuestionEntry: PendingApprovalEntry | null = null;
  private simulationTimers: NodeJS.Timeout[] = [];
  private simulationGeneration = 0;
  private readonly availableModels: string[] = [...DEFAULT_AVAILABLE_MODELS];
  private mobileAutoApprove = false;

  constructor() {
    super();
    this.session = {
      title: "待機中",
      status: "idle",
      approval_preview: null,
      last_response: null,
      messages: [],
      conversation_id: null,
      conversations: [],
      artifacts: [],
      reasoning_effort: "medium",
      model_name: DEFAULT_MODEL,
      auto_approve: false,
      antigravity_turbo: false,
      orchestrator_config: { ...DEFAULT_ORCHESTRATOR_CONFIG },
      pending_question: null,
      slash_commands: [...BUILTIN_SLASH_COMMANDS],
      context_usage: null,
      updated_at: new Date().toISOString()
    };
  }

  public getAvailableModels(): string[] {
    return [...this.availableModels];
  }

  public getState(): AgentSession {
    return {
      ...this.session,
      messages: [...this.session.messages],
      conversations: [...this.session.conversations],
      artifacts: [...this.session.artifacts]
    };
  }

  public getConversationId(): string | undefined {
    return this.conversationId;
  }

  public setConversationId(conversationId?: string): void {
    if (conversationId) {
      this.conversationId = conversationId;
      this.session.conversation_id = conversationId;
    }
  }

  public getMobileAutoApprove(): boolean {
    return this.mobileAutoApprove;
  }

  public hasPendingApproval(): boolean {
    return this.pendingApproval !== null;
  }

  public hasPendingQuestion(): boolean {
    return this.pendingQuestionEntry !== null;
  }

  public setOrchestratorConfig(
    config: OrchestratorConfig,
    activateOrchestrator = true
  ): AgentSession {
    const normalizedPlanner = parseAntigravityModelId(config.planner_model).modelName;
    const normalizedExecutor = parseAntigravityModelId(config.executor_model).modelName;
    const nextConfig: OrchestratorConfig = {
      planner_model: normalizedPlanner,
      planner_effort: config.planner_effort,
      executor_model: normalizedExecutor,
      executor_effort: config.executor_effort
    };
    const nextModelName = activateOrchestrator
      ? resolveOrchestratorPresetModelName(normalizedPlanner)
      : this.session.model_name;

    return this.updateState({
      orchestrator_config: nextConfig,
      ...(activateOrchestrator ? { model_name: nextModelName } : {})
    });
  }

  public setSlashCommands(commands: SlashCommandItem[]): AgentSession {
    return this.updateState({
      slash_commands: [...commands]
    });
  }

  public setMobileAutoApprove(enabled: boolean): void {
    this.mobileAutoApprove = enabled;
    if (this.session.auto_approve !== enabled) {
      this.updateState({ auto_approve: enabled });
    }
  }

  public setAntigravityTurbo(enabled: boolean): void {
    if (this.session.antigravity_turbo !== enabled) {
      this.updateState({ antigravity_turbo: enabled });
    }
  }

  // 単一セッションの状態を更新し変更イベントを発行する
  public updateState(
    patch: Partial<Omit<AgentSession, "updated_at">>
  ): AgentSession {
    const nextMessages = patch.messages ? [...patch.messages] : [...this.session.messages];
    const nextConversations = patch.conversations
      ? [...patch.conversations]
      : [...this.session.conversations];
    const nextArtifacts = patch.artifacts ? [...patch.artifacts] : [...this.session.artifacts];
    this.session = {
      ...this.session,
      ...patch,
      messages: nextMessages,
      conversations: nextConversations,
      artifacts: nextArtifacts,
      updated_at: new Date().toISOString()
    };
    this.emit("state_updated", this.getState());
    return this.getState();
  }

  private withAppendedMessage(
    role: "user" | "assistant",
    content: string,
    timestamp = new Date().toISOString()
  ): ConversationMessage[] {
    const current = [...this.session.messages];
    const trimmed = content.trim();
    if (!trimmed) {
      return current;
    }
    const last = current[current.length - 1];
    if (last && last.role === role && last.content === trimmed) {
      return current;
    }
    current.push({ role, content: trimmed, timestamp });
    return current;
  }

  public setReasoningEffort(effort: ReasoningEffort): AgentSession {
    return this.updateState({ reasoning_effort: effort });
  }

  public setModel(modelName: string): AgentSession {
    const parsed = parseAntigravityModelId(modelName);
    const normalized = parsed.modelName || DEFAULT_MODEL;
    if (!this.availableModels.includes(normalized)) {
      this.availableModels.push(normalized);
    }
    return this.updateState({
      model_name: normalized,
      ...(parsed.effort ? { reasoning_effort: parsed.effort } : {})
    });
  }

  public recordPrompt(prompt: string): AgentSession {
    const trimmed = prompt.trim();
    const title = trimmed.length > 44 ? `${trimmed.slice(0, 41)}...` : trimmed;
    const nextMessages = this.withAppendedMessage("user", trimmed);
    return this.updateState({
      title: title || this.session.title,
      status: "thinking",
      approval_preview: null,
      last_response: null,
      messages: nextMessages
    });
  }

  // スマホ側からの承認待ちPromiseを登録する
  public requestApproval(
    preview: string,
    title?: string,
    timeoutMs = 290000,
    isSimulation = false,
    modelName?: string
  ): Promise<ApprovalDecision> {
    this.clearPendingApproval({ decision: "ask", reason: "新しい承認要求に置き換わりました" });

    this.updateState({
      ...(title ? { title } : {}),
      ...(modelName ? { model_name: modelName } : {}),
      status: "waiting_approval",
      approval_preview: preview
    });

    return new Promise<ApprovalDecision>((resolve) => {
      const timer = setTimeout(() => {
        this.pendingApproval = null;
        if (!isSimulation) {
          this.updateState({
            status: "idle",
            approval_preview: null
          });
        }
        resolve({
          decision: "ask",
          reason: "スマートフォンからの応答がタイムアウトしました"
        });
      }, timeoutMs);

      this.pendingApproval = { resolve, timer, isSimulation };
    });
  }

  // Androidからの承認または拒否コマンドで待機中のHookを解決する
  public resolveApproval(approved: boolean, reason?: string): boolean {
    const entry = this.pendingApproval;
    if (entry) {
      clearTimeout(entry.timer);
      this.pendingApproval = null;

      if (approved) {
        this.updateState({
          status: "thinking",
          approval_preview: null
        });
        entry.resolve({ decision: "allow" });
      } else {
        this.updateState({
          status: "error",
          approval_preview: reason || "スマートフォンから拒否されました"
        });
        entry.resolve({
          decision: "deny",
          reason: reason || "スマートフォンから拒否されました"
        });
      }
      return true;
    }

    if (this.session.status === "waiting_approval") {
      if (approved) {
        this.updateState({ status: "thinking", approval_preview: null });
      } else {
        this.updateState({
          status: "error",
          approval_preview: reason || "スマートフォンから拒否されました"
        });
      }
      return true;
    }

    return false;
  }

  private clearPendingApproval(fallback: ApprovalDecision): void {
    const entry = this.pendingApproval;
    if (!entry) {
      return;
    }
    clearTimeout(entry.timer);
    this.pendingApproval = null;
    entry.resolve(fallback);
  }

  // スマホ側からの選択式質問回答の待機 Promise を登録する
  public requestQuestion(
    question: PendingQuestion,
    timeoutMs = 290000,
    title?: string,
    modelName?: string
  ): Promise<ApprovalDecision> {
    this.clearPendingQuestion({ decision: "allow" });

    this.updateState({
      ...(title ? { title } : {}),
      ...(modelName ? { model_name: modelName } : {}),
      status: "waiting_question",
      approval_preview: null,
      pending_question: question
    });

    return new Promise<ApprovalDecision>((resolve) => {
      const timer = setTimeout(() => {
        this.pendingQuestionEntry = null;
        this.updateState({
          status: "thinking",
          pending_question: null
        });
        resolve({ decision: "allow" });
      }, timeoutMs);

      this.pendingQuestionEntry = { resolve, timer, isSimulation: false };
    });
  }

  // スマホ側からの回答または「PCで回答」操作で待機中の ask_question Hook を解決する
  public resolveQuestion(answers: QuestionAnswerItem[], dismissToPc: boolean): boolean {
    const entry = this.pendingQuestionEntry;
    if (entry) {
      clearTimeout(entry.timer);
      this.pendingQuestionEntry = null;
      this.updateState({
        status: "thinking",
        pending_question: null
      });
      if (dismissToPc) {
        entry.resolve({ decision: "allow" });
      } else {
        const reason = formatQuestionAnswerForAgent(answers, true);
        entry.resolve({ decision: "deny", reason });
      }
      return true;
    }

    if (this.session.pending_question || this.session.status === "waiting_question") {
      this.updateState({
        status: "thinking",
        pending_question: null
      });
      return true;
    }

    return false;
  }

  private clearPendingQuestion(fallback: ApprovalDecision): void {
    const entry = this.pendingQuestionEntry;
    if (!entry) {
      return;
    }
    clearTimeout(entry.timer);
    this.pendingQuestionEntry = null;
    entry.resolve(fallback);
  }

  private clearSimulationTimers(): void {
    this.simulationGeneration += 1;
    for (const timer of this.simulationTimers) {
      clearTimeout(timer);
    }
    this.simulationTimers = [];
  }

  // 実機テスト用: 思考中 -> 承認待ち -> 完了 のライフサイクルを順次シミュレートする
  public simulateAgentLifecycle(options?: {
    thinkingMs?: number;
    autoApproveDelayMs?: number;
    finishMs?: number;
  }): void {
    this.clearSimulationTimers();
    this.clearPendingApproval({ decision: "ask" });
    const generation = this.simulationGeneration;

    const thinkingMs = options?.thinkingMs ?? 2000;
    const autoApproveDelayMs = options?.autoApproveDelayMs ?? 12000;
    const finishMs = options?.finishMs ?? 1500;

    const simStartMessages = this.withAppendedMessage(
      "user",
      "Antigravity Deck の結合テストを実行して結果を教えて"
    );
    const simArtifacts: ArtifactDocument[] = [
      {
        name: "implementation_plan.md",
        title: "Antigravity Deck 結合テスト計画",
        summary: "シミュレーション用の実装計画サンプルです。",
        updated_at: new Date().toISOString(),
        content: [
          "# Antigravity Deck 結合テスト計画",
          "",
          "* WebSocket 状態同期の確認",
          "* `PreToolUse` 承認待ちと応答の確認",
          "* Markdown アーティファクト表示の確認"
        ].join("\n")
      },
      {
        name: "task.md",
        title: "タスク一覧",
        updated_at: new Date().toISOString(),
        content: [
          "# タスク一覧",
          "",
          "- [x] PC 側 WebSocket サーバー起動",
          "- [ ] Android 側からの承認応答",
          "- [ ] 完了レスポンス受信"
        ].join("\n")
      }
    ];

    this.updateState({
      title: "Antigravity Deck 結合テスト",
      status: "thinking",
      approval_preview: null,
      messages: simStartMessages,
      artifacts: this.session.artifacts.length > 0 ? this.session.artifacts : simArtifacts
    });

    const t1 = setTimeout(() => {
      if (this.simulationGeneration !== generation) {
        return;
      }

      const preview = [
        "$ ./gradlew assembleDebug && adb reverse tcp:8765 tcp:8765",
        "--- extension/src/server/ws-server.ts",
        "+++ extension/src/server/ws-server.ts",
        "@@ -42,1 +42,3 @@",
        "+  this.broadcastStateSync();"
      ].join("\n");

      if (this.mobileAutoApprove || this.session.antigravity_turbo) {
        const tDone = setTimeout(() => {
          if (this.simulationGeneration !== generation) {
            return;
          }
          const doneText = "結合テストが完了しました。変更箇所のビルドと検証に問題はありません。";
          const simDoneMessages = this.withAppendedMessage("assistant", doneText);
          this.updateState({
            status: "done",
            approval_preview: null,
            last_response: doneText,
            messages: simDoneMessages
          });
        }, finishMs);
        this.simulationTimers.push(tDone);
        return;
      }

      const approvalPromise = this.requestApproval(
        preview,
        "Antigravity Deck 結合テスト",
        autoApproveDelayMs,
        true
      );

      approvalPromise.then((res) => {
        if (this.simulationGeneration !== generation) {
          return;
        }
        if (res.decision === "deny") {
          return;
        }
        if (res.decision === "ask") {
          this.updateState({
            status: "thinking",
            approval_preview: null
          });
        }
        const tDone = setTimeout(() => {
          if (this.simulationGeneration !== generation) {
            return;
          }
          const doneText = "結合テストが完了しました。変更箇所のビルドと検証に問題はありません。";
          const simDoneMessages = this.withAppendedMessage("assistant", doneText);
          this.updateState({
            status: "done",
            approval_preview: null,
            last_response: doneText,
            messages: simDoneMessages
          });
        }, finishMs);
        this.simulationTimers.push(tDone);
      });
    }, thinkingMs);

    this.simulationTimers.push(t1);
  }

  public dispose(): void {
    this.clearSimulationTimers();
    this.clearPendingApproval({ decision: "ask" });
    this.clearPendingQuestion({ decision: "allow" });
  }
}
