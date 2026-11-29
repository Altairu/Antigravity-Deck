"use strict";
// Antigravityの会話トランスクリプトから最新の返答や会話履歴を読み取るユーティリティ
var __importDefault = (this && this.__importDefault) || function (mod) {
    return (mod && mod.__esModule) ? mod : { "default": mod };
};
Object.defineProperty(exports, "__esModule", { value: true });
exports.cleanUserInputContent = cleanUserInputContent;
exports.extractConversationHistoryFromJsonl = extractConversationHistoryFromJsonl;
exports.findLatestConversationId = findLatestConversationId;
exports.readLatestAgentResponse = readLatestAgentResponse;
exports.extractContextUsageFromJsonl = extractContextUsageFromJsonl;
exports.readConversationContextUsage = readConversationContextUsage;
exports.readConversationHistory = readConversationHistory;
exports.extractTranscriptArtifactsFromJsonl = extractTranscriptArtifactsFromJsonl;
exports.extractPendingQuestionFromJsonl = extractPendingQuestionFromJsonl;
exports.readPendingQuestion = readPendingQuestion;
exports.readConversationArtifacts = readConversationArtifacts;
exports.listConversations = listConversations;
const node_fs_1 = require("node:fs");
const node_os_1 = __importDefault(require("node:os"));
const node_path_1 = __importDefault(require("node:path"));
const antigravity_bindings_1 = require("../config/antigravity-bindings");
const MAX_RESPONSE_LENGTH = 8000;
const MAX_HISTORY_MESSAGE_LENGTH = 6000;
const MAX_ARTIFACT_LENGTH = 16000;
function resolveBrainRoot(brainRootDir) {
    return brainRootDir || node_path_1.default.join(node_os_1.default.homedir(), ".gemini", "antigravity", "brain");
}
function isSafeConversationId(conversationId) {
    return Boolean(conversationId && !/[\\/]|\.\./.test(conversationId));
}
function truncateText(text, maxLength) {
    if (text.length <= maxLength) {
        return text;
    }
    return `${text.slice(0, maxLength - 3)}...`;
}
// ユーザー入力文字列からシステムラッパーやメタデータタグを取り除いて本文を抽出する
function cleanUserInputContent(rawContent) {
    const userRequestMatch = rawContent.match(/<USER_REQUEST>([\s\S]*?)<\/USER_REQUEST>/);
    if (userRequestMatch) {
        const inner = userRequestMatch[1].trim();
        return inner.length > 0 ? inner : null;
    }
    if (rawContent.includes("<CONTEXT_SUMMARY>") ||
        rawContent.includes("<SYSTEM_MESSAGE>")) {
        return null;
    }
    const stripped = rawContent
        .replace(/<ADDITIONAL_METADATA>[\s\S]*?<\/ADDITIONAL_METADATA>/g, "")
        .replace(/<USER_SETTINGS_CHANGE>[\s\S]*?<\/USER_SETTINGS_CHANGE>/g, "")
        .trim();
    return stripped.length > 0 ? stripped : null;
}
// トランスクリプトJSONLファイルを末尾から走査し直近のモデル返答を抽出する
function extractLatestResponseFromJsonl(rawText) {
    const lines = rawText.split(/\r?\n/);
    for (let i = lines.length - 1; i >= 0; i -= 1) {
        const line = lines[i]?.trim();
        if (!line) {
            continue;
        }
        let entry;
        try {
            entry = JSON.parse(line);
        }
        catch {
            continue;
        }
        // 最新のユーザー入力より前のターンまでは遡らない
        if (entry.type === "USER_INPUT") {
            break;
        }
        if (entry.source === "MODEL" &&
            entry.type === "PLANNER_RESPONSE" &&
            typeof entry.content === "string") {
            const trimmed = entry.content.trim();
            if (trimmed.length > 0) {
                return truncateText(trimmed, MAX_RESPONSE_LENGTH);
            }
        }
    }
    return null;
}
// トランスクリプトJSONLを先頭から走査し会話履歴配列を抽出する
function extractConversationHistoryFromJsonl(rawText, maxMessages = 40) {
    const result = [];
    const lines = rawText.split(/\r?\n/);
    const appendMessage = (role, content, rawTimestamp) => {
        const timestamp = typeof rawTimestamp === "string" && rawTimestamp.trim()
            ? rawTimestamp.trim()
            : undefined;
        const prev = result[result.length - 1];
        if (prev && prev.role === role && prev.content === content) {
            return;
        }
        result.push({
            role,
            content,
            ...(timestamp ? { timestamp } : {})
        });
    };
    for (const rawLine of lines) {
        const line = rawLine.trim();
        if (!line) {
            continue;
        }
        let entry;
        try {
            entry = JSON.parse(line);
        }
        catch {
            continue;
        }
        if (entry.type === "USER_INPUT" && typeof entry.content === "string") {
            const cleaned = cleanUserInputContent(entry.content);
            if (cleaned) {
                appendMessage("user", truncateText(cleaned, MAX_HISTORY_MESSAGE_LENGTH), entry.created_at);
            }
            continue;
        }
        if (entry.source === "MODEL" &&
            entry.type === "PLANNER_RESPONSE" &&
            typeof entry.content === "string") {
            const trimmed = entry.content.trim();
            if (trimmed.length > 0) {
                appendMessage("assistant", truncateText(trimmed, MAX_HISTORY_MESSAGE_LENGTH), entry.created_at);
            }
        }
    }
    if (maxMessages > 0 && result.length > maxMessages) {
        return result.slice(-maxMessages);
    }
    return result;
}
// 更新時刻が最も新しいトランスクリプトを持つ会話IDを探す
async function findLatestConversationId(brainRootDir) {
    const rootDir = brainRootDir || node_path_1.default.join(node_os_1.default.homedir(), ".gemini", "antigravity", "brain");
    let dirEntries;
    try {
        dirEntries = await node_fs_1.promises.readdir(rootDir, { withFileTypes: true });
    }
    catch {
        return undefined;
    }
    let latestId;
    let latestMtimeMs = -1;
    for (const entry of dirEntries) {
        if (!entry.isDirectory()) {
            continue;
        }
        const logsDir = node_path_1.default.join(rootDir, entry.name, ".system_generated", "logs");
        for (const fileName of ["transcript_full.jsonl", "transcript.jsonl"]) {
            try {
                const stat = await node_fs_1.promises.stat(node_path_1.default.join(logsDir, fileName));
                if (stat.mtimeMs > latestMtimeMs) {
                    latestMtimeMs = stat.mtimeMs;
                    latestId = entry.name;
                }
            }
            catch {
                // 該当ログが存在しないディレクトリは無視する
            }
        }
    }
    return latestId;
}
// 会話IDに対応するトランスクリプトログから最新のエージェント返答を取得する
async function readLatestAgentResponse(conversationId, brainRootDir) {
    if (!conversationId) {
        return null;
    }
    const rootDir = brainRootDir || node_path_1.default.join(node_os_1.default.homedir(), ".gemini", "antigravity", "brain");
    const logsDir = node_path_1.default.join(rootDir, conversationId, ".system_generated", "logs");
    const candidates = [
        node_path_1.default.join(logsDir, "transcript_full.jsonl"),
        node_path_1.default.join(logsDir, "transcript.jsonl")
    ];
    for (const filePath of candidates) {
        try {
            const content = await node_fs_1.promises.readFile(filePath, "utf8");
            const extracted = extractLatestResponseFromJsonl(content);
            if (extracted) {
                return extracted;
            }
        }
        catch {
            // ファイルが存在しない場合は次の候補を試す
        }
    }
    return null;
}
// トランスクリプト JSONL から最新のコンテキスト使用トークン数と圧縮回数を算出する
function extractContextUsageFromJsonl(rawText, fallbackModelName) {
    const lines = rawText.split(/\r?\n/);
    let compactionCount = 0;
    let latestEntry = null;
    const toNonNegativeInt = (value) => {
        if (typeof value !== "number" || !Number.isFinite(value) || value < 0) {
            return null;
        }
        return Math.floor(value);
    };
    for (const rawLine of lines) {
        const line = rawLine.trim();
        if (!line) {
            continue;
        }
        let entry;
        try {
            entry = JSON.parse(line);
        }
        catch {
            continue;
        }
        if (entry.type === "CHECKPOINT") {
            compactionCount += 1;
        }
        if (entry.type !== "PLANNER_RESPONSE" && entry.type !== "CHECKPOINT") {
            continue;
        }
        const input = toNonNegativeInt(entry.input_tokens);
        const cache = toNonNegativeInt(entry.cache_read_tokens);
        const output = toNonNegativeInt(entry.output_tokens);
        if (input === null && cache === null && output === null) {
            continue;
        }
        latestEntry = {
            type: entry.type,
            model: typeof entry.model === "string" && entry.model.trim() ? entry.model.trim() : undefined,
            inputTokens: input ?? 0,
            cacheReadTokens: cache ?? 0,
            outputTokens: output ?? 0
        };
    }
    if (!latestEntry) {
        return null;
    }
    // CHECKPOINT 直後は output_tokens が圧縮後のコンテキストサイズ、通常ターンは input + cache_read が総コンテキスト量になる
    const contextTokens = latestEntry.type === "CHECKPOINT"
        ? latestEntry.outputTokens
        : latestEntry.inputTokens + latestEntry.cacheReadTokens;
    const contextLimit = (0, antigravity_bindings_1.resolveModelContextLimit)(latestEntry.model || fallbackModelName);
    const usageRatio = Math.min(1, Math.max(0, Number((contextTokens / contextLimit).toFixed(4))));
    return {
        context_tokens: contextTokens,
        input_tokens: latestEntry.inputTokens,
        cache_read_tokens: latestEntry.cacheReadTokens,
        output_tokens: latestEntry.outputTokens,
        context_limit: contextLimit,
        usage_ratio: usageRatio,
        compaction_count: compactionCount
    };
}
// 会話IDに対応するトランスクリプトログからコンテキスト使用トークン数を取得する
async function readConversationContextUsage(conversationId, brainRootDir, fallbackModelName) {
    const resolvedId = isSafeConversationId(conversationId)
        ? conversationId
        : await findLatestConversationId(brainRootDir);
    if (!isSafeConversationId(resolvedId)) {
        return null;
    }
    const rootDir = resolveBrainRoot(brainRootDir);
    const logsDir = node_path_1.default.join(rootDir, resolvedId, ".system_generated", "logs");
    for (const fileName of ["transcript_full.jsonl", "transcript.jsonl"]) {
        try {
            const raw = await node_fs_1.promises.readFile(node_path_1.default.join(logsDir, fileName), "utf8");
            return extractContextUsageFromJsonl(raw, fallbackModelName);
        }
        catch {
            // 次の候補を試す
        }
    }
    return null;
}
// 会話IDに対応するトランスクリプトログから会話履歴を取得する
async function readConversationHistory(conversationId, brainRootDir, maxMessages = 40) {
    const targetId = conversationId || (await findLatestConversationId(brainRootDir));
    if (!targetId) {
        return [];
    }
    const rootDir = brainRootDir || node_path_1.default.join(node_os_1.default.homedir(), ".gemini", "antigravity", "brain");
    const logsDir = node_path_1.default.join(rootDir, targetId, ".system_generated", "logs");
    const candidates = [
        node_path_1.default.join(logsDir, "transcript_full.jsonl"),
        node_path_1.default.join(logsDir, "transcript.jsonl")
    ];
    for (const filePath of candidates) {
        try {
            const content = await node_fs_1.promises.readFile(filePath, "utf8");
            const messages = extractConversationHistoryFromJsonl(content, maxMessages);
            if (messages.length > 0) {
                return messages;
            }
        }
        catch {
            // ファイルが存在しない場合は次の候補を試す
        }
    }
    return [];
}
function extractMarkdownTitle(content, fallbackName) {
    const match = content.match(/^#\s+(.+)$/m);
    if (match && match[1]) {
        const title = match[1].trim();
        if (title.length > 0) {
            return truncateText(title, 80);
        }
    }
    return fallbackName;
}
function artifactSortWeight(fileName) {
    const lower = fileName.toLowerCase();
    if (lower === "implementation_plan.md")
        return 0;
    if (lower === "task.md")
        return 1;
    if (lower === "walkthrough.md")
        return 2;
    return 10;
}
const SCRATCH_TEXT_EXTENSIONS = new Set([
    ".md",
    ".txt",
    ".json",
    ".py",
    ".ts",
    ".js",
    ".kt",
    ".sh",
    ".yaml",
    ".yml",
    ".sql",
    ".html",
    ".css"
]);
const MAX_SCRATCH_FILE_BYTES = 32 * 1024;
const MAX_SCRATCH_FILES = 5;
const FILE_MODIFICATION_TOOLS = new Set([
    "write_file",
    "edit_file",
    "replace_file_content",
    "multi_replace_file_content"
]);
// トランスクリプト JSONL 内の計画・ステップ・ファイル編集・質問のツール呼び出しから成果物を生成する
function extractTranscriptArtifactsFromJsonl(rawText) {
    const lines = rawText.split(/\r?\n/);
    let latestPlan = null;
    let latestSteps = null;
    const changedFilesMap = new Map();
    for (const rawLine of lines) {
        const line = rawLine.trim();
        if (!line) {
            continue;
        }
        let entry;
        try {
            entry = JSON.parse(line);
        }
        catch {
            continue;
        }
        const createdAt = typeof entry.created_at === "string" && entry.created_at.trim()
            ? entry.created_at.trim()
            : undefined;
        for (const tc of entry.tool_calls || []) {
            const toolName = tc.name || "";
            const args = tc.args || {};
            if (toolName === "exit_plan_mode" && typeof args.plan === "string" && args.plan.trim()) {
                latestPlan = {
                    content: truncateText(args.plan.trim(), MAX_ARTIFACT_LENGTH),
                    updatedAt: createdAt
                };
            }
            else if (toolName === "update_steps" && args.steps !== undefined) {
                let parsedSteps = args.steps;
                if (typeof parsedSteps === "string") {
                    try {
                        parsedSteps = JSON.parse(parsedSteps);
                    }
                    catch {
                        parsedSteps = null;
                    }
                }
                if (Array.isArray(parsedSteps) && parsedSteps.length > 0) {
                    const normalized = parsedSteps
                        .filter((s) => Boolean(s && typeof s === "object"))
                        .map((s) => ({
                        title: typeof s.title === "string" ? s.title.trim() : "",
                        status: typeof s.status === "string" ? s.status.trim().toLowerCase() : "pending"
                    }))
                        .filter((s) => s.title.length > 0);
                    if (normalized.length > 0) {
                        latestSteps = { steps: normalized, updatedAt: createdAt };
                    }
                }
            }
            else if (FILE_MODIFICATION_TOOLS.has(toolName)) {
                const filePath = String(args.Path || args.TargetFile || args.path || "").trim();
                if (filePath) {
                    changedFilesMap.set(filePath, { path: filePath, tool: toolName, updatedAt: createdAt });
                }
            }
        }
    }
    const artifacts = [];
    if (latestPlan) {
        artifacts.push({
            name: "implementation_plan.md",
            title: "実施計画 (Plan)",
            content: latestPlan.content,
            ...(latestPlan.updatedAt ? { updated_at: latestPlan.updatedAt } : {})
        });
    }
    if (latestSteps) {
        const doneCount = latestSteps.steps.filter((s) => s.status === "done").length;
        const totalCount = latestSteps.steps.length;
        const linesOut = [
            "# タスク進行状況",
            "",
            ...latestSteps.steps.map((s) => {
                const mark = s.status === "done"
                    ? "[x]"
                    : s.status === "in_progress"
                        ? "[/]"
                        : s.status === "skipped" || s.status === "failed"
                            ? "[-]"
                            : "[ ]";
                return `- ${mark} ${s.title}`;
            })
        ];
        artifacts.push({
            name: "task.md",
            title: "タスク進行状況",
            content: linesOut.join("\n"),
            summary: `完了 ${doneCount}/${totalCount} 件`,
            ...(latestSteps.updatedAt ? { updated_at: latestSteps.updatedAt } : {})
        });
    }
    if (changedFilesMap.size > 0) {
        const entries = [...changedFilesMap.values()];
        const latestUpdatedAt = entries[entries.length - 1]?.updatedAt;
        const linesOut = [
            "# 変更ファイル一覧",
            "",
            ...entries.map((item) => `* \`${item.path}\` (${item.tool})`)
        ];
        artifacts.push({
            name: "changed_files.md",
            title: "変更ファイル一覧",
            content: truncateText(linesOut.join("\n"), MAX_ARTIFACT_LENGTH),
            summary: `編集・作成された ${entries.length} 件のファイル`,
            ...(latestUpdatedAt ? { updated_at: latestUpdatedAt } : {})
        });
    }
    return artifacts;
}
// トランスクリプト末尾から未回答の ask_question ツール呼び出しを検出する
function extractPendingQuestionFromJsonl(rawText) {
    const lines = rawText.split(/\r?\n/);
    for (let i = lines.length - 1; i >= 0; i -= 1) {
        const line = lines[i]?.trim();
        if (!line) {
            continue;
        }
        let entry;
        try {
            entry = JSON.parse(line);
        }
        catch {
            continue;
        }
        if (entry.type === "USER_INPUT" || entry.type === "GENERIC") {
            return null;
        }
        const askCall = [...(entry.tool_calls || [])]
            .reverse()
            .find((tc) => tc.name === "ask_question");
        if (askCall) {
            const questions = (0, antigravity_bindings_1.parseAskQuestionArgs)(askCall.args);
            if (questions.length === 0) {
                return null;
            }
            const createdAt = typeof entry.created_at === "string" && entry.created_at.trim()
                ? entry.created_at.trim()
                : undefined;
            const stepSuffix = typeof entry.step_index === "number" ? String(entry.step_index) : "latest";
            return {
                id: `q-${stepSuffix}`,
                questions,
                ...(createdAt ? { created_at: createdAt } : {})
            };
        }
    }
    return null;
}
async function readPendingQuestion(conversationId, brainRootDir) {
    const resolvedId = isSafeConversationId(conversationId)
        ? conversationId
        : await findLatestConversationId(brainRootDir);
    if (!isSafeConversationId(resolvedId)) {
        return null;
    }
    const rootDir = resolveBrainRoot(brainRootDir);
    const logsDir = node_path_1.default.join(rootDir, resolvedId, ".system_generated", "logs");
    for (const fileName of ["transcript_full.jsonl", "transcript.jsonl"]) {
        try {
            const raw = await node_fs_1.promises.readFile(node_path_1.default.join(logsDir, fileName), "utf8");
            return extractPendingQuestionFromJsonl(raw);
        }
        catch {
            // 次の候補を試す
        }
    }
    return null;
}
async function readTranscriptRawForConversation(convDir) {
    const logsDir = node_path_1.default.join(convDir, ".system_generated", "logs");
    for (const fileName of ["transcript_full.jsonl", "transcript.jsonl"]) {
        try {
            return await node_fs_1.promises.readFile(node_path_1.default.join(logsDir, fileName), "utf8");
        }
        catch {
            // 次の候補を試す
        }
    }
    return null;
}
async function listEligibleScratchFiles(convDir) {
    const scratchDir = node_path_1.default.join(convDir, "scratch");
    let entries;
    try {
        entries = await node_fs_1.promises.readdir(scratchDir, { withFileTypes: true });
    }
    catch {
        return [];
    }
    const candidates = [];
    for (const entry of entries) {
        if (!entry.isFile()) {
            continue;
        }
        const ext = node_path_1.default.extname(entry.name).toLowerCase();
        if (!SCRATCH_TEXT_EXTENSIONS.has(ext)) {
            continue;
        }
        const fullPath = node_path_1.default.join(scratchDir, entry.name);
        try {
            const stat = await node_fs_1.promises.stat(fullPath);
            if (stat.size > 0 && stat.size <= MAX_SCRATCH_FILE_BYTES) {
                candidates.push({ name: entry.name, fullPath, mtimeMs: stat.mtimeMs });
            }
        }
        catch {
            // stat 失敗は無視する
        }
    }
    return candidates
        .sort((a, b) => b.mtimeMs - a.mtimeMs)
        .slice(0, MAX_SCRATCH_FILES)
        .map(({ name, fullPath }) => ({ name, fullPath }));
}
// 会話ディレクトリ直下の Markdown、トランスクリプト由来、および scratch のアーティファクトを取得する
async function readConversationArtifacts(conversationId, brainRootDir) {
    const resolvedId = isSafeConversationId(conversationId)
        ? conversationId
        : await findLatestConversationId(brainRootDir);
    if (!isSafeConversationId(resolvedId)) {
        return [];
    }
    const rootDir = resolveBrainRoot(brainRootDir);
    const convDir = node_path_1.default.join(rootDir, resolvedId);
    let entries;
    try {
        entries = await node_fs_1.promises.readdir(convDir, { withFileTypes: true });
    }
    catch {
        entries = [];
    }
    const mdEntries = entries
        .filter((entry) => entry.isFile() && entry.name.toLowerCase().endsWith(".md"))
        .sort((a, b) => {
        const weightDiff = artifactSortWeight(a.name) - artifactSortWeight(b.name);
        return weightDiff !== 0 ? weightDiff : a.name.localeCompare(b.name);
    });
    const artifacts = [];
    const existingNames = new Set();
    for (const entry of mdEntries) {
        const filePath = node_path_1.default.join(convDir, entry.name);
        try {
            const [rawContent, fileStat] = await Promise.all([
                node_fs_1.promises.readFile(filePath, "utf8"),
                node_fs_1.promises.stat(filePath)
            ]);
            const content = truncateText(rawContent.trim(), MAX_ARTIFACT_LENGTH);
            if (!content) {
                continue;
            }
            let summary;
            let updatedAt = fileStat.mtime.toISOString();
            try {
                const metaRaw = await node_fs_1.promises.readFile(`${filePath}.metadata.json`, "utf8");
                const meta = JSON.parse(metaRaw);
                if (typeof meta.summary === "string" && meta.summary.trim().length > 0) {
                    summary = truncateText(meta.summary.trim(), 240);
                }
                if (typeof meta.updatedAt === "string" && meta.updatedAt.trim().length > 0) {
                    updatedAt = meta.updatedAt.trim();
                }
            }
            catch {
                // メタデータJSONが存在しない場合はファイル更新日時のみ使う
            }
            artifacts.push({
                name: entry.name,
                title: extractMarkdownTitle(content, entry.name),
                content,
                ...(summary ? { summary } : {}),
                updated_at: updatedAt
            });
            existingNames.add(entry.name.toLowerCase());
        }
        catch {
            // 読み取れないファイルは無視する
        }
    }
    // 直下 .md に存在しない項目をトランスクリプトログから補完する
    const rawTranscript = await readTranscriptRawForConversation(convDir);
    if (rawTranscript) {
        const derived = extractTranscriptArtifactsFromJsonl(rawTranscript);
        for (const item of derived) {
            if (!existingNames.has(item.name.toLowerCase())) {
                artifacts.push(item);
                existingNames.add(item.name.toLowerCase());
            }
        }
    }
    // scratch ディレクトリ内のテキストファイルを読み込む
    const scratchFiles = await listEligibleScratchFiles(convDir);
    for (const file of scratchFiles) {
        try {
            const [rawContent, fileStat] = await Promise.all([
                node_fs_1.promises.readFile(file.fullPath, "utf8"),
                node_fs_1.promises.stat(file.fullPath)
            ]);
            const trimmed = rawContent.trim();
            if (!trimmed) {
                continue;
            }
            const ext = node_path_1.default.extname(file.name).toLowerCase();
            const body = ext === ".md"
                ? truncateText(trimmed, MAX_ARTIFACT_LENGTH)
                : truncateText(`\`\`\`${ext.slice(1)}\n${trimmed}\n\`\`\``, MAX_ARTIFACT_LENGTH);
            artifacts.push({
                name: `scratch/${file.name}`,
                title: file.name,
                content: body,
                updated_at: fileStat.mtime.toISOString()
            });
        }
        catch {
            // 読み取れない scratch ファイルは無視する
        }
    }
    return artifacts;
}
// ローカルの会話ディレクトリを走査し更新時刻順のセッション一覧を返す
async function listConversations(brainRootDir, maxSessions = 20) {
    const rootDir = resolveBrainRoot(brainRootDir);
    let dirEntries;
    try {
        dirEntries = await node_fs_1.promises.readdir(rootDir, { withFileTypes: true });
    }
    catch {
        return [];
    }
    const candidates = [];
    for (const entry of dirEntries) {
        if (!entry.isDirectory() || entry.name.startsWith(".")) {
            continue;
        }
        const convDir = node_path_1.default.join(rootDir, entry.name);
        const logsDir = node_path_1.default.join(convDir, ".system_generated", "logs");
        let latestMtimeMs = -1;
        let transcriptPath = null;
        for (const fileName of ["transcript_full.jsonl", "transcript.jsonl"]) {
            const candidatePath = node_path_1.default.join(logsDir, fileName);
            try {
                const stat = await node_fs_1.promises.stat(candidatePath);
                if (!transcriptPath) {
                    transcriptPath = candidatePath;
                }
                if (stat.mtimeMs > latestMtimeMs) {
                    latestMtimeMs = stat.mtimeMs;
                }
            }
            catch {
                // 該当ログが存在しない場合は次を確認する
            }
        }
        let mdFileNames = [];
        try {
            const files = await node_fs_1.promises.readdir(convDir, { withFileTypes: true });
            mdFileNames = files
                .filter((f) => f.isFile() && f.name.toLowerCase().endsWith(".md"))
                .map((f) => f.name);
            for (const mdName of mdFileNames) {
                try {
                    const stat = await node_fs_1.promises.stat(node_path_1.default.join(convDir, mdName));
                    if (stat.mtimeMs > latestMtimeMs) {
                        latestMtimeMs = stat.mtimeMs;
                    }
                }
                catch {
                    // stat失敗は無視する
                }
            }
        }
        catch {
            // ディレクトリ読み取り失敗は無視する
        }
        if (!transcriptPath && mdFileNames.length === 0) {
            continue;
        }
        candidates.push({
            id: entry.name,
            convDir,
            latestMtimeMs,
            transcriptPath,
            mdFileNames
        });
    }
    candidates.sort((a, b) => b.latestMtimeMs - a.latestMtimeMs);
    const topCandidates = maxSessions > 0 ? candidates.slice(0, maxSessions) : candidates;
    const summaries = [];
    for (const candidate of topCandidates) {
        let messageCount = 0;
        let derivedTitle = "";
        let derivedArtifactCount = 0;
        let contextTokens;
        const directMdLower = new Set(candidate.mdFileNames.map((n) => n.toLowerCase()));
        if (candidate.transcriptPath) {
            try {
                const rawTranscript = await node_fs_1.promises.readFile(candidate.transcriptPath, "utf8");
                const messages = extractConversationHistoryFromJsonl(rawTranscript, 0);
                messageCount = messages.length;
                const latestUserMsg = [...messages].reverse().find((m) => m.role === "user");
                if (latestUserMsg) {
                    derivedTitle = truncateText(latestUserMsg.content.replace(/\s+/g, " ").trim(), 48);
                }
                const derived = extractTranscriptArtifactsFromJsonl(rawTranscript);
                derivedArtifactCount = derived.filter((item) => !directMdLower.has(item.name.toLowerCase())).length;
                const usage = extractContextUsageFromJsonl(rawTranscript);
                if (usage) {
                    contextTokens = usage.context_tokens;
                }
            }
            catch {
                // トランスクリプト読み取り失敗時はフォールバックタイトルを使う
            }
        }
        const scratchFiles = await listEligibleScratchFiles(candidate.convDir);
        if (!derivedTitle && candidate.mdFileNames.length > 0) {
            const sortedMd = [...candidate.mdFileNames].sort((a, b) => {
                const diff = artifactSortWeight(a) - artifactSortWeight(b);
                return diff !== 0 ? diff : a.localeCompare(b);
            });
            try {
                const firstMd = await node_fs_1.promises.readFile(node_path_1.default.join(candidate.convDir, sortedMd[0]), "utf8");
                derivedTitle = extractMarkdownTitle(firstMd, sortedMd[0]);
            }
            catch {
                derivedTitle = sortedMd[0];
            }
        }
        if (!derivedTitle) {
            derivedTitle = candidate.id.slice(0, 8);
        }
        summaries.push({
            id: candidate.id,
            title: derivedTitle,
            ...(candidate.latestMtimeMs > 0
                ? { updated_at: new Date(candidate.latestMtimeMs).toISOString() }
                : {}),
            message_count: messageCount,
            artifact_count: candidate.mdFileNames.length + derivedArtifactCount + scratchFiles.length,
            ...(contextTokens !== undefined ? { context_tokens: contextTokens } : {})
        });
    }
    return summaries;
}
//# sourceMappingURL=transcript-reader.js.map