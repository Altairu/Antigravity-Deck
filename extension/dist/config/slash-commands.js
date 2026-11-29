"use strict";
// Antigravity のビルトインスラッシュコマンドおよびワークスペース/グローバルのカスタムコマンドを収集する
var __importDefault = (this && this.__importDefault) || function (mod) {
    return (mod && mod.__esModule) ? mod : { "default": mod };
};
Object.defineProperty(exports, "__esModule", { value: true });
exports.BUILTIN_SLASH_COMMANDS = void 0;
exports.discoverSlashCommands = discoverSlashCommands;
const node_fs_1 = require("node:fs");
const node_os_1 = __importDefault(require("node:os"));
const node_path_1 = __importDefault(require("node:path"));
const MAX_SLASH_COMMANDS = 40;
// Antigravity App / CLI で利用可能な公式スラッシュコマンド一覧
exports.BUILTIN_SLASH_COMMANDS = [
    {
        command: "/plan",
        description: "コード変更前にコードベースを調査し、実装計画を作成する",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/goal",
        description: "目標を達成するまで検証と修正を自律的にやり切る",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/grill-me",
        description: "曖昧な要件を対話形式の質問で洗い出し仕様を固める",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/boost",
        description: "複雑な設計やバグに対して深い推論と多角的検証を行う",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/compact",
        description: "会話履歴とコンテキストを要約して圧縮する",
        category: "builtin",
        expects_args: false
    },
    {
        command: "/schedule",
        description: "タイマーや定期実行のスケジュールタスクを作成する",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/browser",
        description: "ブラウザエージェントで Web ページの操作や調査を行う",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/teamwork",
        description: "複数エージェントのチーム連携で大規模タスクを進める",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/swarm",
        description: "共有ボード上で並列ワーカー群を起動して作業を分担する",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/learn",
        description: "作業中の知見や修正方針をルールやスキルとして定着させる",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/plugin",
        description: "プラグインの管理や新規プラグイン作成を行う",
        category: "builtin",
        expects_args: true
    },
    {
        command: "/automation",
        description: "定期実行のバックグラウンド自動化タスクを設計する",
        category: "builtin",
        expects_args: true
    }
];
function extractFrontmatterAndBody(raw) {
    const normalized = raw.replace(/\r\n/g, "\n");
    if (!normalized.startsWith("---\n")) {
        return { body: normalized };
    }
    const endIdx = normalized.indexOf("\n---\n", 4);
    if (endIdx < 0) {
        return { body: normalized };
    }
    const frontmatter = normalized.slice(4, endIdx);
    const body = normalized.slice(endIdx + 5);
    let name;
    let description;
    for (const line of frontmatter.split("\n")) {
        const nameMatch = line.match(/^name:\s*(.+)$/);
        if (nameMatch) {
            name = nameMatch[1].trim().replace(/^["']|["']$/g, "");
            continue;
        }
        const descMatch = line.match(/^description:\s*(.+)$/);
        if (descMatch) {
            const candidate = descMatch[1].trim().replace(/^["']|["']$/g, "");
            if (candidate && candidate !== ">-" && candidate !== "|") {
                description = candidate;
            }
        }
    }
    return { name, description, body };
}
function extractFallbackDescription(body, defaultLabel) {
    for (const rawLine of body.split("\n")) {
        const trimmed = rawLine.trim();
        if (!trimmed || trimmed === "---") {
            continue;
        }
        const heading = trimmed.replace(/^#+\s*/, "").trim();
        if (heading.length > 0) {
            return heading.length > 100 ? `${heading.slice(0, 97)}...` : heading;
        }
    }
    return defaultLabel;
}
async function scanWorkflowDir(dirPath, commands) {
    let entries;
    try {
        entries = await node_fs_1.promises.readdir(dirPath, { withFileTypes: true });
    }
    catch {
        return;
    }
    for (const entry of entries) {
        if (!entry.isFile() || !entry.name.toLowerCase().endsWith(".md")) {
            continue;
        }
        const baseName = entry.name.slice(0, -3).trim();
        if (!baseName) {
            continue;
        }
        try {
            const content = await node_fs_1.promises.readFile(node_path_1.default.join(dirPath, entry.name), "utf8");
            const meta = extractFrontmatterAndBody(content);
            const cmdName = (meta.name || baseName).replace(/^\/+/, "").trim();
            if (!cmdName) {
                continue;
            }
            const description = meta.description || extractFallbackDescription(meta.body, `ワークフロー /${cmdName}`);
            commands.push({
                command: `/${cmdName}`,
                description,
                category: "workflow",
                expects_args: true
            });
        }
        catch {
            // 読み取れないファイルはスキップする
        }
    }
}
async function scanSkillsDir(dirPath, commands) {
    let entries;
    try {
        entries = await node_fs_1.promises.readdir(dirPath, { withFileTypes: true });
    }
    catch {
        return;
    }
    for (const entry of entries) {
        if (!entry.isDirectory()) {
            continue;
        }
        const skillPath = node_path_1.default.join(dirPath, entry.name, "SKILL.md");
        try {
            const content = await node_fs_1.promises.readFile(skillPath, "utf8");
            const meta = extractFrontmatterAndBody(content);
            const cmdName = (meta.name || entry.name).replace(/^\/+/, "").trim();
            if (!cmdName) {
                continue;
            }
            const description = meta.description || extractFallbackDescription(meta.body, `スキル /${cmdName}`);
            commands.push({
                command: `/${cmdName}`,
                description,
                category: "skill",
                expects_args: true
            });
        }
        catch {
            // SKILL.md が存在しないディレクトリはスキップする
        }
    }
}
// ワークスペースとグローバルディレクトリから利用可能なスラッシュコマンドを探索して返す
async function discoverSlashCommands(workspaceDirs, homeDir = node_os_1.default.homedir()) {
    const discovered = [];
    // ワークスペース固有の定義を優先して収集する
    for (const wsDir of workspaceDirs) {
        if (!wsDir) {
            continue;
        }
        await scanWorkflowDir(node_path_1.default.join(wsDir, ".agents", "workflows"), discovered);
        await scanWorkflowDir(node_path_1.default.join(wsDir, ".agent", "workflows"), discovered);
        await scanSkillsDir(node_path_1.default.join(wsDir, ".agents", "skills"), discovered);
    }
    // ホーム配下のグローバル定義を収集する
    await scanWorkflowDir(node_path_1.default.join(homeDir, ".gemini", "antigravity", "global_workflows"), discovered);
    await scanWorkflowDir(node_path_1.default.join(homeDir, ".gemini", "config", "workflows"), discovered);
    await scanSkillsDir(node_path_1.default.join(homeDir, ".agents", "skills"), discovered);
    await scanSkillsDir(node_path_1.default.join(homeDir, ".gemini", "config", "skills"), discovered);
    // ビルトインを末尾に追加し、同名コマンドは先に出現したもの (ワークスペース優先) を採用する
    const merged = [...discovered, ...exports.BUILTIN_SLASH_COMMANDS];
    const seen = new Set();
    const result = [];
    for (const item of merged) {
        const key = item.command.toLowerCase();
        if (seen.has(key)) {
            continue;
        }
        seen.add(key);
        result.push(item);
        if (result.length >= MAX_SLASH_COMMANDS) {
            break;
        }
    }
    return result;
}
//# sourceMappingURL=slash-commands.js.map