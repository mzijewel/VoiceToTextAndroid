# VoiceToText

An Android app that turns speech into text on the device, using
[TinyASR](https://github.com/dkaraush/tinyasr). Internet is needed only to download a language model.

## Screenshots

| Recording | Editing | Languages |
| --- | --- | --- |
| <img src="docs/screenshots/recording.png" width="240" alt="Recording, with the transcript above a red stop button"> | <img src="docs/screenshots/editing.png" width="240" alt="Editing the transcript with the keyboard open"> | <img src="docs/screenshots/languages.png" width="240" alt="List of languages and their models"> |

## Features

- **Record and transcribe:** text appears while you speak, with punctuation. New recordings are added below the
  existing text, which is kept when the app restarts.
- **Download models:** search the language list, then download, cancel or delete. Models are about 30–40 MB, and
  some cover several languages.
- **Edit text:** tap the text to correct it when you are not recording.
- **Copy text:** copy the whole transcript with one tap, or select part of it.

## Using the app

1. Tap the language name at the top and choose a language.
2. Download its model.
3. Tap the microphone, allow recording, and speak.
4. Tap stop, then copy the text.

Recording stops when you leave the app, because Android mutes the microphone for background apps.

## Building

Requirements:

- Android Studio with SDK platform 37 and NDK `28.2.13676358`
- [Rust](https://rustup.rs) with the Android targets:

  ```bash
  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
  ```

Then press Run in Android Studio, or:

```bash
./gradlew :app:assembleDebug
```

Gradle's `cargoBuild` task compiles the Rust code and packages it for `arm64-v8a`, `armeabi-v7a` and `x86_64`. The
app runs on Android 7.0 (API 24) and later.

## Releasing

```bash
./gradlew :app:assembleRelease    # app/build/outputs/apk/release/app-release.apk
```

Without a release key, the APK is signed with the Android debug key. That is fine for sharing it directly, but Google
Play rejects it. To use your own key, create one in the project root:

```bash
keytool -genkeypair -v -keystore release.jks -alias voicetotext -keyalg RSA -keysize 4096 -validity 10000
```

and a `keystore.properties` next to it (git ignores both):

```properties
storeFile=release.jks
storePassword=...
keyAlias=voicetotext
keyPassword=...
```

Back up the key: updates must be signed with the same one. Switching from the debug key to your own means users have
to uninstall the app first, which deletes its text and models.

## How it works

```
Microphone ─► Recorder ─► Transcriber ─► NativeAsr (JNI) ─► TinyASR (Rust)
                              │
                              └─► MainViewModel ─► Compose UI
```

1. `Recorder` reads 16 kHz mono audio in 0.1 s chunks and queues them, so nothing is lost if recognition falls behind.
2. `Transcriber` loads the model and feeds it the chunks on its own thread. The last used model stays in memory, so
   the next recording starts faster.
3. TinyASR returns final text, which no longer changes, and partial text, shown in a lighter color until it settles.
4. On stop, the remaining audio is processed and long text may be split into paragraphs.

**Model downloads:** `ModelStore` downloads from
[Hugging Face](https://huggingface.co/TelegramMessenger/TinyASR), checks each file's SHA-256 hash and unpacks it into
the app's private storage, outside backups. The first download also fetches two small files that every language uses:
speech detection and paragraph splitting.

For threads, state and design decisions, see [ARCHITECTURE.md](ARCHITECTURE.md).

## Project layout

| Path | Contents |
| --- | --- |
| `app/src/main/java/dev/jewel/voicetotext/` | `MainActivity`, `MainViewModel` |
| `…/voicetotext/ui/` | Main screen, language list, theme |
| `…/voicetotext/asr/` | Recording, transcription, model list and downloads |
| `native/src/` | JNI bridge between Kotlin and TinyASR |
| `native/tinyasr/` | TinyASR source; origin and version in `VENDORED.md` |

To move to newer models, update the revision, sizes and hashes in `ModelCatalog.kt` together.

## Tests

```bash
./gradlew :app:testDebugUnitTest            # model downloads
./gradlew :app:connectedDebugAndroidTest    # transcribes a clip on a device; downloads the English model if missing
cd native && cargo test                     # text assembly
```

`connectedDebugAndroidTest` runs on every connected device and may uninstall the app afterwards, which deletes its
text and models.

## Credits

- [TinyASR](https://github.com/dkaraush/tinyasr) and its models: Apache License 2.0 (`native/tinyasr/LICENSE`)
- [Silero VAD](https://github.com/snakers4/silero-vad): MIT
