# Voice notes

An Android app for people who would rather say a note than type it. Press the microphone, speak Greek with English
terms mixed in, check what it understood, save. Notes, categories and reminders stay on the phone. A recording goes to a
small Cloudflare Worker to be written, and to a model on the phone when there is no connection.

- **Day, week and all notes**, split into things to do and plain notes
- **Speech to text** with Whisper large-v3-turbo through the Worker, or a small Whisper on the phone when offline
- **Time and kind** read from what was said: "στις έντεκα και μισή", "απόφαση"
- **Category by meaning** with an embedding model, for categories that the person makes
- **Merging** by dragging one note onto another. The notes keep their own words, and splitting restores them
- **Reminders** for every note with a time

## Install

1. Open **Releases** on the phone and download `voice-notes.apk` from the newest build.
2. Allow the browser to install apps when Android asks.
3. In the app, open **Όλα → Μοντέλα** and download the category model, and a speech model for when there is no connection, over Wi-Fi.

Later builds install over the old one and keep the notes.

## How it works

```
microphone ──> Worker, or whisper.cpp when offline ──> text ──┬─> time and kind (rules)
                                                        └─> llama.cpp + EmbeddingGemma ──> category
                                                                                              │
                                          Room database <── the person checks and saves <─────┘
```

| Module | What is in it |
|---|---|
| `app` | Kotlin and Jetpack Compose. `domain` is plain Kotlin with unit tests |
| `notes-transcriber` | The Cloudflare Worker: takes the audio and a key, answers with the text |
| `whisper` | whisper.cpp behind a small JNI layer |
| `embedder` | llama.cpp behind a small JNI layer, for embeddings only |

Both native modules carry a version of ggml. Each links its own statically and exports only its JNI functions, so the
two never meet.

| Model | Job | Size | In memory |
|---|---|---|---|
| Whisper small, q5_1 | speech to text | 190 MB | from the start of a recording until its text is ready |
| Whisper base, q5_1 | the same, faster and less accurate | 60 MB | the same |
| EmbeddingGemma 300M, Q8 | category | 334 MB | up to a minute after its last use |

## Decisions

**Categories use embeddings, not keywords or an LLM.** People make their own categories, so there is nothing to train
on. A category is its name, an optional description, and the last 50 notes that the person saved in it. Only confirmed
notes count, so a wrong guess never feeds the next one. When two categories are too close, the app leaves the choice open.

**The phone is the fallback, not the first choice.** Whisper small made too many mistakes in Greek speech with English
terms. When the Worker is out of reach, slow or answers with an error, the model on the phone writes the note and the app
says so. With no model on the phone either, the recording stays in memory for another try.

**One recording is one note.** Splitting a recording by topic needs a model that understands it. A rule would cut
thoughts in half.

**Merged notes have no summary, for now.** A wrong summary is worse than none. These are single runs on a laptop with
Ollama, on hand-written Greek notes in which a later note changes an earlier one:

| Approach | Result |
|---|---|
| Qwen3.5 2B, Greek | Kept the person who had been replaced as the owner |
| Qwen3.5 2B, English | Good on the same notes: the limit was the language, not the reasoning |
| Greek → English on the phone, then 2B | Offline translation turned "deadline Τρίτη" into "the Deadline goes third" |
| Qwen3.5 4B, Greek | Right decisions in 3 of 3 summaries, small slips, about 3 GB |

Next step: the 4B model as an optional download, after a larger test. The scripts are in `eval/`.

## Not verified yet

- `MIN_SCORE` and `MIN_LEAD` in `CategoryMatcher` are first guesses. Turn on the scores in **Μοντέλα** to tune them.
- Speed and accuracy on real phones.

## Build

`./gradlew :app:assembleRelease` with JDK 17 and the Android SDK. CMake downloads whisper.cpp and llama.cpp at fixed
versions. For a phone from before about 2019, add `-PnotesArmArch=armv8-a`.

### Transcriber

The address of the Worker is `notesTranscriberUrl` in `gradle.properties`. The key is the secret `CLOUDFLARE_APP_KEY` on
GitHub, with the same value as `APP_KEY` on the Worker. It is inside every APK, so anyone with the file can read it: fine
for personal use, not for handing the app out. For that, signing in with Google replaces it.

### Signing key

Android accepts an update only when it is signed with the same key as the installed app. The key is not in this
repository. Make it once, in Git Bash, and keep a copy of the file and its password somewhere safe:

```bash
MSYS_NO_PATHCONV=1 openssl req -x509 -newkey rsa:2048 -sha256 -days 10950 -subj "/CN=Voice Notes" -keyout key.pem -out cert.pem
openssl pkcs12 -export -inkey key.pem -in cert.pem -name voicenotes -out voice-notes.p12
rm key.pem cert.pem
base64 -w0 voice-notes.p12 > voice-notes.p12.txt
```

Then add two secrets under **Settings > Secrets and variables > Actions**: `SIGNING_KEYSTORE`, the text of
`voice-notes.p12.txt`, and `SIGNING_PASSWORD`, the export password.

The font is Commissioner, under the SIL Open Font License (`licenses/`).
