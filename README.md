# Orb

**Private AI assistant that lives on your Android device.**

Orb is a hardened, privacy-first personal agent. It runs as a floating orb, can read the screen (with your permission), execute actions under strict feature gates, and talks to any OpenAI-compatible model you choose — including uncensored ones.

## Status (what really works)

| Area | State |
|---|---|
| Floating orb overlay | Works (lifecycle owners added). Tap opens the chat. |
| Chat + tool loop | Works: model → tools → model, max 6 steps, confirmation dialog for actions |
| LLM backends | One OpenAI-compatible backend for Local (Ollama/LM Studio), Groq, OpenRouter, OpenAI, Anthropic; failover in priority order |
| Feature gates (20) | Enforced. HIGH/CRITICAL features need a 2-minute biometric session; toggles persist encrypted |
| Per-app policies | Enforced on the app that is actually in front. Unknown apps = READ_ONLY. Banks, UPI, brokers, password managers, system apps = BLOCKED |
| Content sanitizer | Enforced before screen text reaches a model; secrets also stripped from anything sent to cloud models |
| Memory | Encrypted on device. Model-written memory is stored as an unverified note and can never become an instruction |
| Self-update | Check → download → SHA-256 + host check → system installer (you confirm). Needs the release workflow below |
| Skills | Placeholders only, in memory, not persisted. SHELL/HTTP skills are blocked unless gated features are on |
| Voice lock | **Not implemented** (no speaker model bundled). Biometric confirmation is the active protection |
| Voice input/output | **Not implemented** yet. Text chat only |
| Web search | **Not implemented**; the tool answers "not configured" |

## Project structure

```
orb-project/
├── app/                          # Android application
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/com/orb/assistant/
│   │   │   ├── OrbApp.kt
│   │   │   ├── MainActivity.kt
│   │   │   ├── BootReceiver.kt
│   │   │   ├── accessibility/
│   │   │   ├── notification/
│   │   │   └── ui/  (ball, onboarding, settings, theme)
│   │   └── res/
├── core/                         # Pure Kotlin domain (no Android deps)
│   └── src/main/java/com/orb/assistant/
│       ├── security/   (feature, app, sanitize)
│       ├── memory/
│       ├── personality/
│       ├── voice/
│       ├── skill/
│       ├── selfmod/
│       ├── brain/
│       ├── dispatcher/
│       ├── tools/
│       └── update/
├── .github/workflows/build.yml
├── gradle/libs.versions.toml
└── README.md
```

## Requirements

- Android 8.1+ (API 27); Android 11+ recommended
- JDK 17
- Android SDK 34

## Build

```bash
git clone <your-repo-url>
cd orb-project

# The repo ships a placeholder wrapper script. Use a locally installed Gradle 8.10.2,
# or generate the real wrapper once and commit it:
gradle wrapper --gradle-version 8.10.2

gradle :core:test :app:assembleDebug     # or ./gradlew ... after generating the wrapper
```

APK:

`app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions

Push to `main` → runs the core unit tests and builds a debug APK (artifact).

### Releases and self-update (one-time setup)

Self-update only works if every build is signed with the **same key**.

1. Create a keystore once: `keytool -genkeypair -v -keystore orb.jks -alias orb -keyalg RSA -keysize 4096 -validity 10000`
2. Add repository secrets: `ORB_KEYSTORE_BASE64` (`base64 -w0 orb.jks`), `ORB_KEYSTORE_PASSWORD`, `ORB_KEY_ALIAS`, `ORB_KEY_PASSWORD`.
3. Set `orb.version.name` in `gradle.properties` (e.g. `1.0.1`), commit, then push a tag `v1.0.1`.
4. The workflow builds the signed release APK and publishes it to GitHub Releases together with a `.sha256` file. Orb refuses any update without a matching checksum.

Install the **release** APK on your phone to receive release updates (the debug build has a different package id).
The update source is `UpdateConfig` in `update/SelfUpdater.kt` (owner / repo).

## Install

1. Enable “Install unknown apps” for your browser / file manager  
2. Install the APK  
3. Open Orb → complete onboarding (mic, overlay, accessibility, API keys)  
4. Grant Accessibility + Overlay when asked  
5. Start the floating orb from the home screen  

## Security

See [SECURITY.md](SECURITY.md).

- High / Critical features require biometric  
- Banking / payment / crypto apps default to BLOCKED  
- Screen content is sanitized before it reaches any model  
- Memory and keys stay on-device (encrypted); cloud models only ever see sanitized text  
- Self-update and self-modification always need explicit user approval  

This is research-grade software. **You are responsible for how you use it.**

## License

Apache-2.0
