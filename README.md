# DroidMind

**A privacy-conscious Android AI assistant that combines conversational intelligence with native device actions.**

![Kotlin](https://img.shields.io/badge/Kotlin-Android-7F52FF?logo=kotlin&logoColor=white) ![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4) ![Android](https://img.shields.io/badge/Android-API%2026%2B-3DDC84?logo=android&logoColor=white) ![Firebase](https://img.shields.io/badge/Firebase-AI%20Logic-FFCA28?logo=firebase&logoColor=black)

DroidMind is a native Android workspace for everyday questions, device commands and scheduled routines. It routes supported local commands to native Android functionality and uses Gemini through Firebase AI Logic for cloud-assisted conversations and planning. Action-capable requests are handled separately from ordinary chat, with approval checks for actions that require user confirmation.

**Release status:** v1.0.0 preparation. Debug verification and optimized release compilation have succeeded; signed release installation and release-mode AI verification remain pending.

## App preview

<img src="docs/screenshots/assistant.png" alt="DroidMind assistant screen with purple orb and floating navigation" width="280" />

*Development-build screenshot captured during the interface redesign. The final release may differ slightly.*

## Features

| Area | Capabilities |
| --- | --- |
| Conversational AI | Gemini streaming, multi-turn context, Markdown rendering, stop, retry, regenerate, copy and share |
| Native device tools | Supported device queries and app handoffs, battery checks, calculator and alarm requests; local routing for supported commands |
| Agent orchestration | Intent routing, planning, tool execution and user confirmation where required; retry and regeneration do not replay native actions |
| Conversation history | Room persistence, restoration, conversation switching, search, rename and deletion |
| Voice interaction | Speech-to-text, transcript review before sending, read-aloud and configurable speech preferences; device capabilities determine recognition availability |
| Personal memory | User-managed context with explicit review before approved cloud-assisted memory requests |
| Notification intelligence | Opt-in metadata capture for selected apps, local summaries and separately approved cloud summaries; no notification message bodies captured by the listener |
| Routines | Scheduled actions and reminders with scheduling and execution history |
| Processing preferences | Automatic hybrid routing or local-commands-only mode; ordinary generative chat requires connectivity |
| Interface | Material 3, light/dark styling, floating navigation, compact chat composer and animated assistant orb |

DroidMind is not an always-listening assistant and does not bundle an on-device generative language model. Supported local commands can work without Gemini; not all device actions or speech services are available offline.

## Architecture

The application uses a layered, ViewModel-driven architecture with Hilt dependency injection and coroutine-based asynchronous work.

```mermaid
flowchart TD
    U[Jetpack Compose UI] --> V[Assistant ViewModel]
    V --> R[Intent Router and Processing Policy]
    R -->|Conversation| AI[AI Repository]
    AI --> G[Firebase AI Logic / Gemini]
    R -->|Action-capable request| A[Agent Orchestrator]
    A --> P[Planning and Tool Selection]
    P --> C{Confirmation required?}
    C -->|Yes| Q[User Approval]
    Q -->|Approved| T[Native Tool Execution]
    Q -->|Denied| O[Local Outcome]
    C -->|No| T
    T --> O
    O --> V
    V --> D[Conversation Repository]
    D --> DB[(Room)]
    U --> S[Settings and Local Preferences]
    U --> N[Notification Intelligence]
    U --> W[Routine Scheduling]
```

This diagram is a conceptual overview of the request lifecycle, not an exact class dependency graph. Cloud planning may be used by the orchestrator according to the processing policy.

### Technology stack

| Layer | Technologies |
| --- | --- |
| Language / UI | Kotlin, Jetpack Compose, Material 3, Navigation Compose |
| State / concurrency | ViewModel, StateFlow, Kotlin coroutines |
| Dependency injection | Hilt, KSP |
| Persistence | Room, DataStore |
| Background scheduling | WorkManager and Android alarm APIs |
| AI and app attestation | Firebase AI Logic, Gemini, Firebase App Check |
| Testing / build | JUnit, Compose UI tests, Android instrumentation, Gradle, Android Lint, R8 |

### Source layout

```text
app/src/
  main/java/com/droidmind/assistant/
    agent/          # Routing, planning, orchestration and tools
    core/           # Design system, policies and platform integrations
    data/           # Local and remote data implementations
    domain/         # Models and repository contracts
    di/             # Dependency injection modules
    presentation/   # Screens, ViewModels and navigation
    service/        # Notification and routine components
    ui/theme/       # Application theme
  debug/            # Debug App Check implementation
  release/          # Play Integrity App Check implementation
  test/             # Local tests
  androidTest/      # Device / instrumentation tests
```

## Getting started

### Prerequisites

- Android Studio and a compatible Gradle JDK (use the project's Android Gradle Plugin requirements).
- Android SDK 37, as configured by the project; a device or emulator running Android 8.0 (API 26) or newer.
- A Firebase project with Firebase AI Logic and a supported Gemini model configured.
- Internet access for dependency downloads and cloud AI functionality.

### Build locally

```powershell
git clone https://github.com/Anirudh071006/DroidMind.git
cd DroidMind
```

For the release-preparation snapshot before the final merge, check out `feature/final-production-readiness`.

1. Register the Android app `com.droidmind.assistant` in your Firebase project and place your own `google-services.json` in `app/`.
2. Enable Firebase AI Logic and configure its required backend and access settings. See [Firebase AI Logic](https://firebase.google.com/docs/ai-logic).
3. Configure Firebase App Check for the appropriate build variant. For local debug testing, use the debug provider and register your own debug token privately. Release uses the Play Integrity provider; configure your signing certificate and distribution settings as described in [Firebase App Check](https://firebase.google.com/docs/app-check/android/play-integrity-provider).
4. Sync Gradle in Android Studio, connect a device, then run:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug
```

Grant only the permissions needed for the features you choose to use. Never commit signing keys, debug tokens or local Firebase configuration. Debug App Check is not a production attestation mechanism.

## Privacy and security

- Local command routing avoids unnecessary cloud requests for supported actions.
- Action approval capabilities are checked before execution; retry and regeneration are restricted to chat or persistence recovery.
- Notification capture is opt-in, restricted to selected applications, and stores metadata rather than notification bodies. It uses bounded processing and retention controls.
- Speech input is user-initiated, and transcripts are reviewed before sending. System speech services may process audio outside the device depending on configuration.
- Approved cloud AI features can send relevant input and context to Gemini; the app is not fully offline.
- Android automatic backup is disabled and backup/device-transfer exclusion rules are configured for private app data. Platform and device behavior should still be verified.
- Sensitive configuration files and signing keys are excluded from version control. Debug and release App Check providers are separated.

These measures describe implemented controls, not a formal security certification or guarantee of absolute privacy.

## Testing

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug connectedDebugAndroidTest lintRelease --no-configuration-cache
```

Recorded verification on a Realme RMX1825 (Android 10), December 2026:

| Check | Result |
| --- | --- |
| Device test suite | 94 passed, 5 live AI tests skipped (99 reported) |
| Local unit test task | Successful |
| Debug and release lint tasks | Successful |
| Debug and unsigned optimized release builds | Successful |
| Signed release runtime and Gemini | Pending |

The device test count comes from the pre-final-privacy-patch run. Both build variants and lint were rerun successfully after the privacy configuration changes. Live AI tests require separate opt-in and valid Firebase configuration. A successful lint task does not imply zero warnings.

## Performance

| Measurement | Observed result |
| --- | --- |
| Debug APK | 16.81 MiB |
| Optimized unsigned release APK | 2.70 MiB |
| Release vs debug package size | Approximately 84% smaller |
| Foreground Home memory (PSS) | 103.71 MiB after lazy initialization |
| Short idle rendering sample | 1 janky frame out of 907 (0.11%); p95 11 ms |

The size comparison is between different build variants, not an isolated R8 experiment. The memory and rendering values are debug-build snapshots on one Android 10 device; startup speed improvement was not established. These are development measurements rather than general release performance guarantees.

Engineering changes include deferred Assistant ViewModel and conversation database initialization, coalesced streaming scroll updates, reusable lazy-list item types, cached orb drawing resources, and lifecycle-aware animation handling.

## Release build

```powershell
.\gradlew.bat assembleRelease --no-configuration-cache
```

Release optimization is enabled. Use Android Studio's signed APK workflow with your own securely stored signing key. Test the signed APK on a device, including Gemini with release App Check, before publishing it. Direct APK distribution may require a different Play Integrity configuration from Play Store distribution; do not disable attestation as a shortcut.

## Limitations

- Cloud generative AI requires network connectivity and working Firebase configuration.
- Device tools and voice capabilities depend on OS version, installed apps, permissions and hardware.
- Routine scheduling is subject to Android background and alarm restrictions.
- The release APK is not yet verified for signed, sideloaded Gemini access.

## Repository

[DroidMind on GitHub](https://github.com/Anirudh071006/DroidMind) — native Android engineering project.
