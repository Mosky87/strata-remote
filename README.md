<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/brand/strata-remote-lockup-dark.svg">
    <img src="assets/brand/strata-remote-lockup-light.svg" alt="Strata Remote" width="420">
  </picture>
</p>

<h3 align="center">Chat with your local AI, from your phone.</h3>
<p align="center">Companion app for <a href="https://github.com/Niko1221/Strata">Strata</a> — streaming chat, tool calls and a biometric lock.</p>

<p align="center">
  <a href="https://github.com/Mosky87/strata-remote/releases/latest"><b>Download</b></a> ·
  <a href="#what-it-does">What it does</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="#structure">Structure</a> ·
  <a href="#license">License</a> ·
  <a href="https://github.com/Niko1221/Strata">Main project: Strata</a>
</p>

<p align="center">
  <a href="https://github.com/Mosky87/strata-remote/releases/latest"><img src="https://img.shields.io/github/v/release/Mosky87/strata-remote?label=download&color=34d399" alt="Download Strata Remote"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/Mosky87/strata-remote?color=34d399" alt="MIT license"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-34d399?logo=android&logoColor=white" alt="Android 8.0+">
  <a href="https://github.com/Niko1221/Strata"><img src="https://img.shields.io/badge/Strata-main_project-0ab887" alt="Main project: Strata"></a>
</p>

<p align="center"><sub><b>English</b> · <a href="README.it.md">Italiano</a></sub></p>

Android companion app for Strata — chat with your local LLMs over your LAN,
with streaming, tool calls and a biometric lock.

A Kotlin/Compose app that mirrors Strata's "app" experience: it connects to a
Strata server already running (on your PC or another machine) and chats with
the served models, streaming token by token.

The app covers the **experience**, not the engine: inference stays where Strata
does it best (desktop GPUs); the phone is just the mobile terminal.

> **Main project:** [Strata](https://github.com/Niko1221/Strata) runs the models
> on your own hardware and serves an OpenAI-compatible API (desktop app,
> terminal, installers, docs). Strata Remote is only a client of that public
> API — it never touches the engine, the terminal or serve.

## Current release — v0.4.0 (24 December 2026)

Second official release, still pre-Play Store: 1.0.0 will be the store one.

| | |
| --- | --- |
| **Download** | [strata-remote-v0.4.0-release.apk](https://github.com/Mosky87/strata-remote/releases/tag/v0.4.0) (~17 MB) |
| **Requirements** | Android 8.0+ (minSdk 26) and a Strata server reachable on the same LAN |
| **Install** | sideload the APK (allow "install unknown apps"); no store listing |
| **Signed with** | the upload key from `keystore.properties`, the same lineage 1.0.0 will use for the Play Store |

What's new since v0.3.0: a keyboard-aware composer that shows what you are
typing in real time, model nicknames, QR quick-connect for the shared serving
address, attachments (photos, text files, a browsable folder) in chat, opt-in
release signing plus a privacy policy for store prep, and the definitive brand
lockups. What was inside before stays: streaming chat with Stop, tool calls,
biometric lock for API-key sessions, persistent conversations (Room), recent
servers, light/dark/system theme, keep-alive foreground service during
streaming. Built with Gradle 9.9.4 / AGP 9.5.3 / Kotlin 2.5.0 / Compose BOM
2026.12.00, targeting Android 17 (API 37.1).

## What it does

1. **Connect screen** — enter the server address (`http://host:port`, as printed
   by `strata launch --access lan`) and the API key if any
   (`strata launch --show-key`). "Connect" validates with `GET /v1/models`,
   shows the served models with their state (`loaded`/`unloaded`) and recently
   used servers as one-tap chips.
2. **Chat** — send a prompt; the answer streams in from
   `POST /v1/chat/completions` (SSE), with a **Stop** button that cancels the
   request mid-generation.
3. **Keep-alive** — while an answer streams, a foreground service (`dataSync`)
   keeps the process alive: in the background Android freezes sockets and would
   truncate the stream.
4. **Persistent conversations** — each model keeps its chat in a Room database
   (`strata.db`: one row per conversation, one per message, cascading delete);
   reopening the model reopens the conversation ("Clear" deletes it).
5. **Tool calls** — the client advertises two local tools (`get_current_time`,
   `add`) with every request; if the model calls them, the phone runs them and
   sends the result back, up to 5 rounds per turn. Tool activity appears in the
   chat as a small line (`🔧 add → {"result":5}`).
6. **Attachments and folders** — the **+** button attaches photos (downscaled
   JPEG sent as `image_url` parts; needs a vision-capable model, the server's
   error surfaces otherwise), text/code files (inlined into the prompt, capped
   at 100 KB each) or a **linked folder**: with a folder connected the model
   also gets `list_folder`/`read_file` tools and browses it on demand through
   SAF (paths stay inside the tree, no absolute paths, no `..` escapes).
7. **Quality of life** — the input row rides above the keyboard so you can
   watch the text while typing; **✎** in the chat title assigns a nickname to
   the model (shown at the top of the chat, kept per model); the **QR** button
   on the address field scans a host-generated connection code — accepted
   shapes: `http://ip:port`, `http://ip:port/?key=APIKEY` (also `apiKey`/
   `api_key`), or plain `host:port` — and fills the form for you.

Credentials stay on the phone, encrypted: each value is sealed with AES256-GCM
under a key in the Android Keystore (used directly, no third-party crypto
wrapper). Sessions using an API key ask for
biometrics (or the device PIN) before opening the chat: BiometricPrompt, once
per session.

## Server endpoints used (terminal/serve/server.py)

| Endpoint | Use |
| --- | --- |
| `GET /v1/models` | connection check + model list |
| `GET /v1/health` | liveness probe |
| `POST /v1/chat/completions` (`stream: true`) | SSE chat, stops on `[DONE]` |

Auth: `Authorization: Bearer <key>` header only when the server has an API key.

## Getting started

1. On the PC: `strata launch --family qwen --model q2_0 --access lan --yes --no-tui`
   (the LAN annotation generates an API key; print it with
   `strata launch --show-key`).
2. The Gradle wrapper is included (Gradle 9.9.4, AGP 9.5.3 with built-in
   Kotlin 2.5.0, Compose BOM 2026.12.00, compileSdk/targetSdk 37.1; minSdk 26).
   From this folder: `.\gradlew.bat :app:assembleDebug` produces an installable
   debug APK; or open the folder in Android Studio. All you need is a
   `local.properties` with `sdk.dir=` (gitignored).
3. Install on a phone in the **same LAN** as the PC and connect.

Status: `assembleDebug` and `lintDebug` pass clean (build verified on this
machine with JDK 21 and a local Android SDK; lint with no errors).

Note: the manifest uses `usesCleartextTraffic="true"` only because LAN servers
speak plain HTTP. For a release: a `network_security_config.xml` allowing
cleartext on private ranges only, or `--access tailscale|cloudflare` tunnels.

### Signed release builds (Play Store prep)

`:app:assembleRelease` picks up an upload key when a `keystore.properties`
file exists at the repo root; without it the release build stays unsigned, so
CI and fresh checkouts are unaffected. To build signed APKs:

1. Copy `keystore.properties.example` to `keystore.properties` and fill it in.
2. Point `storeFile` at your upload keystore (PKCS12, alias `upload` is the
   Play convention). The keystore and the properties file are gitignored —
   back them up, the Play Console cannot recover them.

Privacy policy for store listings: [PRIVACY.md](PRIVACY.md).

## Structure

```
app/src/main/java/com/strata/remote/
├── MainActivity.kt            # navigation: connect -> chat, notification permission
├── data/
│   ├── Models.kt              # wire types of the OpenAI-compatible API + UiMessage
│   ├── ServerConfig.kt        # URL + API key + recent servers, persisted
│   ├── ConversationStore.kt   # chats saved in Room, per model
│   ├── db/
│   │   └── ConversationDb.kt  # entities, DAO and Room database (strata.db)
│   ├── StrataClient.kt        # OkHttp: /v1/models, /v1/health, SSE stream
│   └── Tools.kt               # local tools executed on the phone (function calling)
├── service/
│   └── KeepAliveService.kt    # dataSync foreground service during streaming
└── ui/
    ├── ConnectScreen.kt       # address, key, recent chips, model picker
    ├── BiometricGate.kt       # biometric/PIN unlock before API-key sessions
    ├── ChatViewModel.kt       # conversation state, tool loop, stream cancel, autosave
    └── ChatScreen.kt          # bubbles, autoscroll, Stop, service start/stop
```

## Next steps (from skeleton to a real app)

Done in this pass: keep-alive foreground service, model state in the picker,
recent servers, credentials in EncryptedSharedPreferences/Keystore, Gradle
wrapper, verified debug build, **tool calls** (local executor + loop in the
ViewModel), **biometric gate** in front of API-key sessions and **Room
persistence** (old JSON-file chats were not migrated, they were development
ones; the database is versioned and ready to migrate). Remaining:

1. **Server discovery** — mDNS/NSD is **not feasible today**: Strata publishes
   no `_strata._tcp` service (verified: no mDNS/zeroconf/bonjour occurrence in
   the repo). Either the server adds the advertise, or the "recent servers"
   chips stay. The recent list is the current fallback.
2. **CI** — active: `.github/workflows/android.yml` runs debug build + lint and
   publishes the APK as an artifact on every push/PR (ubuntu-latest has the
   Android SDK preinstalled; AGP finds it via ANDROID_HOME, no
   `local.properties` needed).

Note on cleartext: a network security config does not cover LAN IPs (domains,
not ranges), so either keep `usesCleartextTraffic` documented as here, or point
users at `--access tailscale|cloudflare` tunnels (end-to-end HTTPS).

## And after? On-device inference (Option B)

If one day you want the model *on the phone*, the realistic road is not to
carry the Strata engine (C++/CUDA/HIP/SYCL/Metal for desktop GPUs) but to start
from a mature mobile library:

| Library | Pros | Cons |
| --- | --- | --- |
| **llama.cpp (GGML)** via NDK/JNI | GGUF + quantizations, Vulkan backend on Android, broad community | in-house maintenance, thermals/memory you manage yourself |
| **MLC-LLM** | mobile compilation, good Vulkan/OpenCL support, ready small models | heavier to integrate, less flexible on formats |
| **MediaPipe LLM Inference** | Google support, built-in Gemini Nano models | small fixed models, little control |

Constraints to design for from the start: 1–4B quantized models (Q3/Q4),
budget ~60–70% of free RAM, foreground service, thermal throttling. Strata's
30–95B models stay out of reach either way: that is why the engine runs on
desktop GPUs.

## Technical notes (field-found bugs)

Two kotlinx shortcuts ate a whole request; keep them in mind if you modify
`StrataClient.kt`:

- **`encodeDefaults = true` on the `Json` is mandatory.** By default
  kotlinx.serialization omits fields equal to their default value: without it,
  `ToolSpec.type = "function"` and `ChatRequest.stream = true` are never
  written, and the Strata server rejects the request with
  `HTTP 400: tools[0] has no name` (it extracts the tool name only when
  `type == "function"`).
- **`streamChat` uses `channelFlow`, not `flow`.** The blocking OkHttp reads run
  on `Dispatchers.IO`; a `flow {}` builder forbids emitting from another
  dispatcher ("Flow invariant is violated": collected on Main, emitted on IO).
  `channelFlow` is the construct designed for this. The OkHttp call is cancelled
  when the flow's job ends (`invokeOnCompletion`), so the **Stop** button really
  closes the connection instead of waiting for the timeout.

## License

MIT (see [LICENSE](LICENSE)). This project is an external Strata client: it
uses only its public OpenAI-compatible API and does not touch the engine,
terminal or serve of the upstream repo.