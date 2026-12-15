# Phase 2 Tasks — Fitness Sync, On-Device Vision Proof & Reclaimed Time Stats

- **Spec:** [2026-12-14-phase-2-fitness-vision-stats.md](../../specs/2026-12-14-phase-2-fitness-vision-stats.md)

| # | Task | Scope | Status |
| :--- | :--- | :--- | :--- |
| T1 | Add Phase 2 Gradle dependencies, Manifest permissions/rationale intents, `:feature:stats` module, and `pose_landmarker_lite.task` asset | `gradle/libs.versions.toml`, `settings.gradle.kts`, `app/src/main/AndroidManifest.xml`, `feature/proof/build.gradle.kts`, `feature/proof/src/main/assets/pose_landmarker_lite.task`, `feature/stats/build.gradle.kts` | `done` |
| T2 | Implement `PoseRepStateMachine` (side-view best-visibility chain + 2-frame debounce + push-up anti-cheat + squat) & `ComputeWeeklyStatsUseCase` with JUnit 5 tests (TDD) | `core/domain/...` | `done` |
| T3 | Implement Exercise Sync (`ExerciseDataSource`, `HealthConnectExerciseDataSource`, `ExerciseSyncViewModel`, `ExerciseSyncScreen` with `elapsedRealtime()` fallback timer) | `feature/proof/src/main/kotlin/com/promiseme/feature/proof/health/...` | `done` |
| T4 | Implement Quick Reset (`PoseLandmarkerAnalyzer` with 640x480 cap, rotation, GPU→CPU 12–15 FPS throttle, `QuickResetViewModel`, `QuickResetScreen`) | `feature/proof/src/main/kotlin/com/promiseme/feature/proof/pose/...` | `done` |
| T5 | Implement `:feature:stats` (`StatsViewModel`, `StatsScreen` 7-day chart & habit breakdown) and wire Dashboard + `MainActivity` Navigation | `feature/stats/...`, `feature/dashboard/...`, `app/...` | `done` |
| T6 | Run full verification (`:core:domain:test`, `:app:assembleDebug`), install & smoke-test on OnePlus 3 (`ec882a84`) | Verification & device QA | `done` |
