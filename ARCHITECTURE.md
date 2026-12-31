# Architecture

VoiceToText is a single-screen Android app. Kotlin and Jetpack Compose handle the UI, recording and downloads; speech
recognition runs in Rust, in the [TinyASR](https://github.com/dkaraush/tinyasr) library. There is no server: the only
network traffic is downloading models. For setup and usage, see [README.md](README.md).

## Overview

```mermaid
flowchart TD
    subgraph UI["UI (Compose)"]
        MainActivity --> MainScreen --> LanguageSheet
    end
    subgraph State
        VM[MainViewModel]
    end
    subgraph ASR["asr package"]
        Recorder
        Transcriber
        ModelStore
        ModelCatalog
        NativeAsr
    end
    subgraph Rust["Rust (libvoicetotext.so)"]
        Bridge["JNI bridge<br/>native/src"] --> TinyASR["TinyASR<br/>native/tinyasr"]
    end
    MainScreen -- user actions --> VM
    VM -- UiState --> MainScreen
    VM --> Recorder
    VM --> Transcriber
    VM --> ModelStore
    ModelStore --> ModelCatalog
    ModelStore -- HTTPS --> HF[(Hugging Face)]
    Recorder -- audio channel --> Transcriber
    Transcriber --> NativeAsr --> Bridge
```

## Components

Kotlin paths are under `app/src/main/java/dev/jewel/voicetotext/`.

| Component | Responsibility |
| --- | --- |
| `MainActivity` | Hosts the UI; stops recording when the app goes to the background |
| `MainViewModel` | Holds all UI state, runs recordings and downloads, saves the text and language |
| `ui/MainScreen` | Transcript, record button, copy and clear, microphone permission |
| `ui/LanguageSheet` | Language search; model download, cancel and delete |
| `asr/ModelCatalog` | Languages, their model files, sizes and hashes, and the pinned download URL |
| `asr/ModelStore` | Downloads, verifies, unpacks and deletes model files |
| `asr/Recorder` | Reads the microphone |
| `asr/Transcriber` | Owns the recognition thread and the loaded model |
| `asr/NativeAsr` | Declares the native functions; used only by `Transcriber` |
| `native/src/lib.rs` | JNI functions: converts types, turns errors into `IOException` |
| `native/src/session.rs` | Turns TinyASR's word events into final and partial text |
| `native/src/cpu.rs` | Picks the big CPU cores and detects slow processors |
| `native/tinyasr/` | TinyASR source, vendored; see `VENDORED.md` |

## State

The UI has one source of truth: `MainViewModel.state`, a `StateFlow<UiState>`. Composables draw it and call view model
functions; they keep only UI details, such as the search text, themselves.

A recording moves through three phases:

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Recording: startRecording
    Recording --> Finishing: stopRecording, or the app is left
    Finishing --> Idle: remaining audio processed
    Recording --> Idle: error
    Finishing --> Idle: error
```

Changing the language, deleting a model and clearing the text are possible only in `Idle`.

## Recording to text

```mermaid
sequenceDiagram
    participant VM as MainViewModel
    participant R as Recorder
    participant T as Transcriber
    participant N as NativeAsr / Rust
    VM->>R: record(channel)
    VM->>T: transcribe(channel)
    T->>N: loadModels (only if the model changed)
    T->>N: startSession
    loop every 0.1 s of audio
        R-->>T: audio chunk
        T->>N: push
        N-->>T: final and partial text
        T-->>VM: Transcript
    end
    VM->>R: stop
    R-->>T: channel closed
    T->>N: finish, then freeSession
    T-->>VM: final Transcript
```

- **Audio format:** mono, 16 kHz, converted from 16-bit samples to floats from -1 to 1.
- **No lost speech:** recording starts before the model has loaded, and the channel between recorder and transcriber is
  unlimited. A slow phone shows text later but does not drop audio. The cost is memory: about 64 KB per second of
  backlog.
- **Final and partial text:** final text no longer changes, except once at the end, when a long transcript may be split
  into paragraphs. Partial text is replaced as recognition improves.

## Threads

| Thread | Work |
| --- | --- |
| Main | UI and view model |
| `Dispatchers.IO` | Microphone reads, downloads |
| `transcriber` (one, for the whole process) | Every native call |
| TinyASR's own threads | Parallel steps inside a native call |

Native objects are not safe to share between threads, so every native call goes through the `transcriber` thread. It is
pinned to the phone's big cores, and TinyASR's threads inherit that. On ARM processors without dot-product
instructions, the bridge turns on TinyASR's low-CPU mode.

## Native bridge

Kotlin holds native objects as `Long` handles, which are raw pointers:

- `loadModels` / `freeModels`: a loaded model, about 120 MB in memory. The last used one stays loaded.
- `startSession` / `freeSession`: one recording. A session keeps its model alive, so the order of freeing is safe.

The functions are found by name, such as `Java_dev_jewel_voicetotext_asr_NativeAsr_push`. Renaming or moving
`NativeAsr` means renaming them in `lib.rs` and updating `app/src/main/keepRules/rules.keep`.

## Models

`ModelStore` downloads each `.gz` file from a pinned Hugging Face revision and unpacks it to a `.part` file while
computing the SHA-256 of the download. The file gets its real name only if the hash matches, so **a file that exists is
complete and verified**. Downloads run one at a time; a cancelled or failed one starts over.

Each language needs its model plus two shared files: `silero_vad.onnx` (speech detection) and `tinypar.tpar`
(paragraphs). One model can serve several languages, so deleting it affects all of them.

## Storage

| Data | Location | In Android backups |
| --- | --- | --- |
| Models | `noBackupFilesDir/models/` | No |
| Transcript and selected language | `SharedPreferences` named `app` | Yes |

Audio is never written to storage.

## Build

The `cargoBuild` task in `app/build.gradle.kts` compiles `native/` with the NDK's linkers for three ABIs and hands the
libraries to the Android build. It reruns only when the Rust sources or its settings change.

Release builds go through R8, which shrinks and renames code, so **test the release build as well as the debug build**.
They are signed with the key in `keystore.properties`, or the debug key if that file is missing.

## Tests

| Test | Covers |
| --- | --- |
| `ModelStoreTest` (JVM) | Download, hash check and errors, against a local server |
| `TranscriberTest` (device) | Real model and audio clip, through JNI |
| `native/src/session.rs` (`cargo test`) | Joining words into text; an ignored test transcribes a clip |

The UI and view model have no automated tests.

## Known limits

- Recording works only while the app is open; doing it in the background needs a foreground service.
- Downloads stop if the app is closed, and do not resume.
- The language must be chosen by hand. TinyASR has a language detector, which the app does not use.
- The transcript is one text, without a history of recordings, and cannot be edited in the app.

## Common changes

- **Add a language or update models:** `ModelCatalog.kt`. Revision, sizes and hashes must match.
- **Update TinyASR:** replace `native/tinyasr/`, update `VENDORED.md`, then run all three kinds of tests.
- **Transcribe audio files:** decode to 16 kHz mono and send the chunks to `Transcriber.transcribe` in place of
  `Recorder`.
