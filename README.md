English | [日本語](./README.ja.md)

# Antigravity Deck

A companion system for monitoring and controlling Google Antigravity agents directly from your Android phone.

It connects a VS Code-compatible extension on your PC to an Android app over WebSocket, allowing you to send prompts, read responses, and approve or reject tool executions even while away from your desk.

## Key Features

* Real-time Agent Sync: Mirrors `idle`, `thinking`, `waiting_approval`, `done`, and `error` states to your phone with status colors and haptic feedback
* Conversation History, Session Switcher & Artifacts Viewer: Switch between past Antigravity conversation sessions from your phone, browse chronological chat history, read generated Markdown artifacts (`implementation_plan.md`, `task.md`, `walkthrough.md`, `changed_files.md`, and `scratch/` files extracted from transcripts), and send prompts via text, `/` slash command picker, or Push-to-Talk voice input
* Approval Previews & Notification Actions: Inspect pending commands or file changes captured via `PreToolUse` hooks and respond directly from the app or Approve/Reject notification buttons
* Interactive `ask_question` Support: Receive notifications for agent multiple-choice/single-choice questions (`ask_question`) and answer directly from your phone or hand back to PC
* Auto-Approve & Antigravity Turbo Detection: Toggle mobile auto-approve mode to bypass approval prompts and notifications, or let the extension automatically detect Antigravity IDE Turbo mode (`Eager`) and allow tool calls without prompting
* Notification & Language Settings: Toggle notifications and vibration per event (approval requests, preview details, task completion, errors) and switch app language between System, Japanese, and English
* IDE Model & Reasoning Effort Sync: Mirrors the active Antigravity IDE model (`Gemini 4 Neon`, `Gemini 4 Carbon`, `Gemini 4 Hydrogen`, `Gemini 4 Argon`, `Gemini 3.8 Flash`, `Claude Opus 5.5`, `Claude Sonnet 5.5`, `GPT-OSS 120B`, or `Orchestrator` with Planner/Executor info) and reasoning effort level (`LOW` / `MED` / `HIGH` / `XHIGH`) as read-only status on your phone
* Context Token Usage & `/compact` Guide: Displays per-conversation context token usage against model limits with color-coded `/compact` guidance, token breakdown details, and a one-tap `/compact` button
* Background Connection: Runs as a foreground service so you still receive status updates and approval prompts with the screen off
* Built-in Updates: Supports updates via Visual Studio Marketplace / Open VSX Registry / GitHub Releases for the PC extension and in-app updates from GitHub Releases for the Android app

## Getting Started

### Installation

* PC Extension: Search for `Altairu.antigravity-deck` (`Antigravity Deck`) in the Antigravity IDE Extensions view, or install a `.vsix` package from [GitHub Releases](https://github.com/Altairu/Antigravity-Deck/releases)
* Android App: Download the latest `antigravity-deck-*.apk` from [GitHub Releases](https://github.com/Altairu/Antigravity-Deck/releases) and install it on your device

### Pairing PC and Phone

* Over Wi-Fi: Run `Antigravity Deck: Show Pairing QR` from the Command Palette on your PC, then tap the `QR` button in the Android app to scan the code
* Over USB: Enable USB debugging on your phone, run port forwarding on your PC, and tap the `USB` button in the Android app

```powershell
adb reverse tcp:8765 tcp:8765
```

### Daily Usage

* Type in the bottom input bar or hold the microphone button to send a prompt to Antigravity
* When approval is required, review the command details in the app or notification and tap `Approve` or `Reject`
* Open the settings icon in the top-right corner to configure per-event notifications, switch language, or check for app updates

## Architecture

```mermaid
flowchart LR
    AG[Antigravity Agent] -->|"Hook stdin"| HK[deck-hook.mjs]
    HK -->|"HTTP POST 127.0.0.1:8766/hook"| EX[Antigravity Deck Extension]
    TR[transcript.jsonl] -->|"Extract response on stop"| EX
    EX <-->|"WebSocket port 8765"| AN[Android Companion App]
```

## Repository Structure

* `protocol/` : Shared WebSocket JSON schemas and protocol specifications
* `extension/` : VS Code-compatible extension written in TypeScript
* `android/` : Android companion app built with Kotlin and Jetpack Compose
* `.agents/` : Antigravity Lifecycle Hooks configuration and relay scripts
* `.github/workflows/` : GitHub Actions workflows for building and publishing `.vsix` and `.apk` releases on tags

## Building from Source

### PC Extension

```powershell
cd extension
npm install
npm run compile
node ./test/integration-test.mjs
npm run package
```

To test the protocol without launching the IDE, run the standalone bridge:

```powershell
node extension/scripts/standalone-bridge.mjs --simulate
```

### Android App

```powershell
cd android
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

## Lifecycle Hooks Integration

Run `Antigravity Deck: Setup Workspace Hooks` from the Command Palette or click the setup button in the Pairing panel to automatically write `.agents/scripts/deck-hook.mjs` and create or merge `.agents/hooks.json` into any workspace. You can also enable `antigravityDeck.autoSetupWorkspaceHooks` in settings to set up hooks automatically on startup.

`.agents/hooks.json` forwards `SessionStart`, `PreInvocation`, `PreToolUse`, `PostToolUse`, and `Stop` events to `.agents/scripts/deck-hook.mjs`. To prevent premature timeouts while waiting for mobile approval, `PreToolUse` uses a `300000` ms hook timeout, `295000` ms script wait, and `290000` ms extension hold timeout.

## License

Released under the MIT License. See [LICENSE](./LICENSE) for details.
