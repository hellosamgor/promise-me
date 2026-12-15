# Engineering Handbook (`docs/engineering.md`)

> Single source of truth for commands, test boundaries, and guardrails in this repo. Keep under 80 lines.

## Stack & Layout

- **Language / Runtime:** Kotlin 2.2.21, JDK 21 (`C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot`), Gradle 9.3.1, AGP 9.1.0, Jetpack Compose BOM 2026.11.01, Hilt 2.61, Room 2.7.2, Material 3
- **Key Directories:**
  - `app/` — Android entry point (`MainActivity`, `PromiseMeApplication`, Navigation Compose)
  - `core/` — `:core:model`, `:core:domain`, `:core:database`, `:core:datastore`, `:core:designsystem`
  - `feature/` — `:feature:onboarding`, `:feature:dashboard`, `:feature:monitor`, `:feature:proof`
- **Related Docs:** [BLUEPRINT.md](../BLUEPRINT.md)

## Verification Commands

Set `JAVA_HOME` and `ANDROID_HOME` if not yet in shell PATH:
`$env:JAVA_HOME='C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot'; $env:ANDROID_HOME='C:\Users\Sam\AppData\Local\Android\Sdk'`

| Tier | Check | Command | When to Run |
| :--- | :--- | :--- | :--- |
| **Inner loop** | Targeted unit test | `.\gradlew.bat :core:domain:test --tests "*<TestClass>*"` | Every Red → Green step |
| **Task close** | Domain tests + debug compile | `.\gradlew.bat :core:domain:test :app:compileDebugKotlin` | End of every task |
| **Pre-ship** | Full unit tests + APK build | `.\gradlew.bat testDebugUnitTest :app:assembleDebug` | Final task / `eng-review` (~30–60s warm) |
| **Device install** | Install debug APK | `android install --apks=app\build\outputs\apk\debug\app-debug.apk` | Manual device QA |

## Testing & Scope Boundaries

- **Public Test Seams:** Domain use cases (`EvaluateSpiralUseCase`, `AwardReclaimedPointsUseCase`, `UpdateStreakAndRestPassUseCase`) and repository interfaces in `:core:model`.
- **Mock External I/O Only:** `TimeProvider`, Room/DataStore repositories, `UsageStatsManager`, Health Connect, and Firebase clients.
- **High-Consequence Paths (Require Explicit Approval):** Room schema migrations (`core/database/`), Android permissions & `AndroidManifest.xml`, `SpiralOverlayController` / `SpiralMonitorService` window/service flags, `gradle/libs.versions.toml` dependency upgrades.

## Git Conventions

- **Base Branch:** `main` | **Branches:** `feat/<slug>`, `fix/<slug>` | **Commits:** Conventional Commits (`feat:`, `fix:`, `chore:`)

## Repo-Specific Guardrails & Gotchas

- **Anti-Shame UX:** Never use destructive red alert screens or "FAILED" badges in intervention or streak flows.
- **No AccessibilityService:** Monitoring must strictly use `UsageStatsManager` + `foregroundServiceType="specialUse"` paused on `ACTION_SCREEN_OFF`.
- **Overlay Safety:** `SpiralMonitorService` must never interrupt Promise-Me or Android system/settings packages, must auto-dismiss overlays on screen off, and must expose one-tap "Stop Guard" controls.
- **Privacy:** Local usage telemetry, audio notes, and raw camera frames must never leave the device (`android:allowBackup="false"`).
