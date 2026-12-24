<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/brand/strata-remote-lockup-dark.svg">
    <img src="assets/brand/strata-remote-lockup-light.svg" alt="Strata Remote" width="420">
  </picture>
</p>

<h3 align="center">La tua AI locale, dal telefono.</h3>
<p align="center">App companion per <a href="https://github.com/Niko1221/Strata">Strata</a> — chat in streaming, tool calls e blocco biometrico.</p>

<p align="center">
  <a href="https://github.com/Mosky87/strata-remote/releases/latest"><b>Download</b></a> ·
  <a href="#cosa-fa">Cosa fa</a> ·
  <a href="#come-si-avvia">Come si avvia</a> ·
  <a href="#struttura">Struttura</a> ·
  <a href="#licenza">Licenza</a> ·
  <a href="https://github.com/Niko1221/Strata">Progetto principale: Strata</a>
</p>

<p align="center">
  <a href="https://github.com/Mosky87/strata-remote/releases/latest"><img src="https://img.shields.io/github/v/release/Mosky87/strata-remote?label=download&color=34d399" alt="Scarica Strata Remote"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/Mosky87/strata-remote?color=34d399" alt="Licenza MIT"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-34d399?logo=android&logoColor=white" alt="Android 8.0+">
  <a href="https://github.com/Niko1221/Strata"><img src="https://img.shields.io/badge/Strata-main_project-0ab887" alt="Progetto principale: Strata"></a>
</p>

<p align="center"><sub><b>Italiano</b> · <a href="README.md">English</a></sub></p>

Cliente Android per Strata — fa chat con i tuoi LLM locali sulla LAN,
con streaming, tool calls e blocco biometrico.

> **Progetto principale:** [Strata](https://github.com/Niko1221/Strata) fa
> girare i modelli sul tuo hardware e serve un'API OpenAI-compatible (app
> desktop, terminal, installer, docs). Strata Remote è solo un client di quella
> API pubblica — non tocca engine, terminal o serve.

## Release attuale — v0.3.0 (24 dicembre 2026)

La prima release ufficiale.

| | |
| --- | --- |
| **Download** | [strata-remote-v0.3.0-debug.apk](https://github.com/Mosky87/strata-remote/releases/tag/v0.3.0) (~16 MB) |
| **Requisiti** | Android 8.0+ (minSdk 26) e un server Strata raggiungibile sulla stessa LAN |
| **Installazione** | sideload dell'APK (consentire "app da sorgenti sconosciute"); niente store |
| **Firma** | chiave debug — va benissimo per uso personale, non per il Play Store |

Dentro: chat in streaming con Stop, tool calls, gate biometrico per le sessioni
con API key, conversazioni persistenti (Room), server recenti, tema
chiaro/scuro/sistema, foreground service di keep-alive durante lo streaming.
Costruita con Gradle 9.9.4 / AGP 9.5.3 / Kotlin 2.5.0 / Compose BOM 2026.12.00,
target Android 17 (API 37.1).

## Cosa fa

1. **Schermata di connessione** — inserisci l'indirizzo del server
   (`http://host:port`, come stampato da `strata launch --access lan`) e
   l'eventuale API key (`strata launch --show-key`). "Connetti" valida con
   `GET /v1/models`, mostra i modelli serviti con il loro stato
   (`loaded`/`unloaded`) e i server usati di recente come chip one-tap.
2. **Chat** — invii un prompt, la risposta arriva in streaming da
   `POST /v1/chat/completions` (SSE), con pulsante **Stop** che cancella la
   richiesta a metà generazione.
3. **Keep-alive** — mentre arriva una risposta, un foreground service
   (`dataSync`) tiene vivo il processo: se l'app va in background Android
   congela i socket e troncherebbe lo stream.
4. **Conversazioni persistenti** — ogni modello conserva la sua chat in un
   database Room (`strata.db`: una riga per conversazione, una per messaggio,
   delete a cascata); riaprendo il modello si riapre la conversazione
   ("Pulisci" la elimina).
5. **Tool calls** — il client pubblicizza due tool locali (`get_current_time`,
   `add`) con ogni richiesta; se il modello li chiama, il telefono li esegue e
   rimanda il risultato, fino a 5 round per turno. L'attività dei tool appare
   in chat come riga piccola (`🔧 add → {"result":5}`).
6. **Allegati e cartelle** — il tasto **+** allega foto (JPEG ridimensionate
   inviate come parti `image_url`; serve un modello con vision, altrimenti
   emerge l'errore del server), file di testo/codice (inline nel prompt, max
   100 KB ciascuno) o una **cartella collegata**: con la cartella attiva il
   modello riceve anche i tool `list_folder`/`read_file` e la sfoglia al
   bisogno tramite SAF (i percorsi restano dentro l'albero, niente percorsi
   assoluti né fughe con `..`).
7. **Piccoli comfort** — la riga di input sale sopra la tastiera così vedi il
   testo mentre scrivi; **✎** nel titolo della chat assegna un soprannome al
   modello (visibile in cima alla chat, memorizzato per modello); il tasto
   **QR** nel campo indirizzo scansiona un codice di connessione generato
   dall'host — formati accettati: `http://ip:porta`, `http://ip:porta/?key=
   APIKEY` (anche `apiKey`/`api_key`) o semplicemente `host:porta` — e
   compila il modulo per te.

Le credenziali restano sul telefono, cifrate: ogni valore è siglato AES256-GCM
con una chiave nell'Android Keystore (usato direttamente, senza wrapper di
terze parti). Le sessioni che usano una API key chiedono biometria (o PIN del dispositivo)
prima di aprire la chat: BiometricPrompt, una volta per sessione.

## Endpoint del server usati (terminal/serve/server.py)

| Endpoint | Uso |
| --- | --- |
| `GET /v1/models` | verifica connessione + lista modelli |
| `GET /v1/health` | probe di disponibilità |
| `POST /v1/chat/completions` (`stream: true`) | chat SSE, stop su `[DONE]` |

Auth: header `Authorization: Bearer <key>` solo se il server ha una API key.

## Come si avvia

1. Sul PC: `strata launch --family qwen --model q2_0 --access lan --yes --no-tui`
   (l'annotazione LAN genera una API key; stampala con `strata launch --show-key`).
2. Il wrapper Gradle è incluso (Gradle 9.9.4, AGP 9.5.3 con Kotlin 2.5.0
   integrato, Compose BOM 2026.12.00, compileSdk/targetSdk 37.1; minSdk 26).
   Da questa cartella: `.\gradlew.bat :app:assembleDebug` produce un APK debug
   installabile; oppure apri la cartella in Android Studio. Serve solo un
   `local.properties` con `sdk.dir=` (gitignored).
3. Installa sul telefono nella **stessa LAN** del PC e connetti.

Stato: `assembleDebug` e `lintDebug` passano puliti (build verificata su questa
macchina con JDK 21 e SDK Android locale; lint senza errori).

Nota: il manifest usa `usesCleartextTraffic="true"` solo perché i server LAN
parlano HTTP in chiaro. Per la release: `network_security_config.xml` che
consente il cleartext solo su range privati, oppure tunnel
`--access tailscale|cloudflare`.

### Build firmate (preparazione Play Store)

`:app:assembleRelease` usa la chiave di upload quando esiste un file
`keystore.properties` alla radice del repo; senza quello la release resta non
firmata, quindi CI e checkout nuovi non ne soffrono. Per APK firmati:

1. Copia `keystore.properties.example` in `keystore.properties` e compilalo.
2. Fait `storeFile` puntare alla tua chiave di upload (PKCS12, alias `upload`
   è la convenzione Play). Keystore e file delle credenziali sono in
   `.gitignore`: falli un backup, la Play Console non può recuperarli.

Privacy policy per gli store: [PRIVACY.md](PRIVACY.md).

## Struttura

```
app/src/main/java/com/strata/remote/
├── MainActivity.kt            # navigazione: connect -> chat, permesso notifiche
├── data/
│   ├── Models.kt              # tipi wire dell'API OpenAI-compatible + UiMessage
│   ├── ServerConfig.kt        # URL + API key + server recenti, persistiti
│   ├── ConversationStore.kt   # chat salvate in Room per modello
│   ├── db/
│   │   └── ConversationDb.kt  # entità, DAO e database Room (strata.db)
│   ├── StrataClient.kt        # OkHttp: /v1/models, /v1/health, SSE stream
│   └── Tools.kt               # tool locali eseguiti sul telefono (function calling)
├── service/
│   └── KeepAliveService.kt    # foreground service dataSync durante lo streaming
└── ui/
    ├── ConnectScreen.kt       # indirizzo, key, chip recenti, selettore modello
    ├── BiometricGate.kt       # sblocco biometrico/PIN prima delle sessioni con API key
    ├── ChatViewModel.kt       # stato conversazione, loop tool, cancellazione stream, autosave
    └── ChatScreen.kt          # bolle, autoscroll, Stop, avvio/stop del servizio
```

## Prossimi passi (dallo scheletro a un'app vera)

Fatto in questo giro: foreground service di keep-alive, stato modello nel
selettore, server recenti, credenziali in EncryptedSharedPreferences/Keystore,
wrapper Gradle, build debug verificata, **tool calls** (executor locale + loop
nel ViewModel), **gate biometrico** davanti alle sessioni con API key e
**persistenza Room** (le vecchie chat su file JSON non sono migrate, erano di
sviluppo; il database è versionato e pronto a migrare). Resta:

1. **Scoperta dei server** — mDNS/NSD **non è fattibile oggi**: Strata non
   pubblica alcun servizio `_strata._tcp` (verificato: nessuna occorrenza di
   mDNS/zeroconf/bonjour nel repo). O si aggiunge l'advertise nel server, o
   restano i chip "server recenti". La lista recenti è il ripiego attuale.
2. **CI** — attiva: `.github/workflows/android.yml` esegue build debug + lint
   e pubblica l'APK come artifact a ogni push/PR (ubuntu-latest ha l'SDK Android
   già installato; AGP lo trova via ANDROID_HOME, niente `local.properties`
   necessario).

Nota sul cleartext: una network security config non copre gli IP LAN
(dominii, non range), quindi o si tiene `usesCleartextTraffic` documentato
come qui, o si spingono gli utenti sui tunnel `--access tailscale|cloudflare`
(HTTPS end-to-end).

## E dopo? L'inferenza on-device (Opzione B)

Se un giorno si vuole il modello *sul telefono*, la strada realistica non è
portare l'engine Strata (C++/CUDA/HIP/SYCL/Metal per GPU desktop) ma partire da
una libreria mobile matura:

| Libreria | Pro | Contro |
| --- | --- | --- |
| **llama.cpp (GGML)** via NDK/JNI | GGUF + quantizzazioni, backend Vulkan su Android, community ampia | da mantenere in-house, termica/memoria da gestire tu |
| **MLC-LLM** | compilation per mobile, buon supporto Vulkan/OpenCL, modelli piccoli pronti | più pesante da integrare, meno flessibile sui formati |
| **MediaPipe LLM Inference** | Supporto Google, modelli Gemini Nano integrati | modelli piccoli e fissi, poco controllo |

Vincoli da progettare fin da subito: modelli 1–4B quantizzati (Q3/Q4), budget
~60–70% della RAM libera, foreground service, throttling termico. I modelli da
30–95B di Strata restano fuori in ogni caso: sono il motivo per cui l'engine gira su
GPU desktop.

## Note tecniche (bugfind sul campo)

Due scorciatoie di kotlinx si sono mangiate una richiesta intera; se modifichi
`StrataClient.kt`, tienile presente:

- **`encodeDefaults = true` sul `Json` è obbligatorio.** Di default
  kotlinx.serialization omette i campi uguali al loro valore predefinito: senza,
  `ToolSpec.type = "function"` e `ChatRequest.stream = true` non vengono mai
  scritti, e il server Strata rifiuta la richiesta con
  `HTTP 400: tools[0] has no name` (estrae il nome del tool solo quando
  `type == "function"`).
- **`streamChat` usa `channelFlow`, non `flow`.** Le letture OkHttp bloccanti
  girano su `Dispatchers.IO`; un `flow {}` builder vieta l'emissione da un altro
  dispatcher ("Flow invariant is violated": raccolto su Main, emesso su IO).
  `channelFlow` è il costrutto previsto per questo. La chiamata OkHttp viene
  annullata quando il job del flow finisce (`invokeOnCompletion`), così il tasto
  **Stop** chiude davvero la connessione invece di aspettare il timeout.

## Licenza

MIT (vedi [LICENSE](LICENSE)). Questo progetto è un client esterno di Strata:
usa solo la sua API pubblica OpenAI-compatible e non tocca engine, terminal o
serve del repo upstream.