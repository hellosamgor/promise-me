# Spec: Phase 2 — Fitness Sync, On-Device Vision Proof & Reclaimed Time Stats

- **Status:** Approved
- **Date:** 2026-12-14 | **Slug:** `phase-2-fitness-vision-stats` | **Tier:** L
- **Related Tasks:** `docs/tasks/phase-2-fitness-vision-stats/README.md`

## 1. Problem & Goal

Phase 1 delivers Guest Mode onboarding, spiral detection overlay, Panic Shield, and the Focused Reading timer. Phase 2 completes the **Solo Habit Verification MVP** so users can verify physical movement (Health Connect + on-device fallback), complete 15-rep push-up/squat resets via CameraX + MediaPipe Pose Landmarker, and view 7-day Reclaimed Time analytics—all 100% on-device with zero cloud backend.

## 2. Scope Lock

### In Scope
- **Exercise Sync (`:feature:proof/health`):** Health Connect SDK integration (`ExerciseSessionRecord` only — least privilege) with `externalRecordId` deduplication via `AwardReclaimedPointsUseCase`, plus an on-device fallback Movement Session tracker based on `SystemClock.elapsedRealtime()` (survives screen-off / locked pocket on devices without Health Connect, e.g. Android 9).
- **Quick Physical Reset (`:core:domain` + `:feature:proof/pose`):** Pure Kotlin kinematic rep-counting state machine (side-view best-visibility chain selection + 2–3 frame debounce for push-ups with torso-alignment anti-cheat & squats) + CameraX (`STRATEGY_KEEP_ONLY_LATEST`, ~640x480 `ResolutionSelector`, `rotationDegrees` handling) + MediaPipe `PoseLandmarker` live rep counter (GPU with CPU fallback throttled to ~12–15 FPS; 15 reps = 15 RP, max 2x/day, haptic feedback per rep).
- **Reclaimed Time Stats (`:core:domain` + `:feature:stats`):** New `:feature:stats` module displaying 7-day daily RP trend bars, total reclaimed minutes, per-habit breakdown, and spiral check-in summary.
- **Dashboard & Navigation Wiring (`:app`, `:feature:dashboard`):** Replace the Phase 2 placeholder dialog on Dashboard with live routes to Exercise Sync, Quick Reset, and Stats.

### Explicit Non-Goals (Do Not Build)
- Firebase Auth, Firestore, Friend Circles, or Hangout Snap camera flow (Phase 3).
- Baseline Profiles, R8 release tuning, or Google Play Billing (Phase 4).
- Writing/encoding any camera frames or video to storage (strictly zero-video volatile memory).
- Database schema migrations (Room v1 `local_proof_logs` already includes `externalRecordId`, `habitType`, `pointsEarned`, `durationMins`, and `createdAt`).

### High-Consequence Changes (Require Approval)
- **New dependencies in `gradle/libs.versions.toml`:**
  - `androidx.health.connect:connect-client` (Health Connect)
  - `androidx.camera:camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view` (CameraX)
  - `com.google.mediapipe:tasks-vision` (MediaPipe Pose Landmarker)
- **New Android manifest permissions / declarations (`app/src/main/AndroidManifest.xml`):**
  - `android.permission.CAMERA` (runtime-requested only when entering Quick Reset)
  - `android.permission.health.READ_EXERCISE` only (least privilege; `READ_STEPS` omitted for Phase 2)
  - Both legacy `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` intent filter and Android 14+ `android.intent.action.VIEW_PERMISSION_USAGE` (`android.intent.category.HEALTH_PERMISSIONS`) activity-alias.
- **Bundled ML model asset:** `pose_landmarker_lite.task` (~5.8 MB) in `feature/proof/src/main/assets/` so Quick Reset works 100% offline.

## 3. Architecture & Public Contracts

```mermaid
flowchart LR
    Dash[DashboardScreen] --> Health[ExerciseSyncRoute]
    Dash --> Pose[QuickResetRoute]
    Dash --> Stats[StatsRoute]
    Health --> Award[AwardReclaimedPointsUseCase]
    Pose --> FSM[PoseRepStateMachine]
    FSM --> Award
    Award --> Repo[HabitRepository Room]
    Repo --> StatsUC[ComputeWeeklyStatsUseCase]
    StatsUC --> Stats
```

- **`:core:domain` — Pure Kinematic State Machine (`PoseRepStateMachine`):**
  - `enum class PoseExerciseType { PUSH_UP, SQUAT }`
  - `data class PoseLandmarkPoint(val x: Float, val y: Float, val z: Float, val visibility: Float)`
  - `data class PoseFrame(val leftShoulder: ..., rightShoulder, leftElbow, rightElbow, leftWrist, rightWrist, leftHip, rightHip, leftKnee, rightKnee, leftAnkle, rightAnkle)`
  - `fun evaluateFrame(frame: PoseFrame): PoseRepState` → returns `{ repCount, targetReps = 15, phase: UP | DOWN | READY, formFeedback: String?, repJustCompleted: Boolean }`
  - **Side-View Best-Visibility Chain:** For each frame, selects whichever body side (left vs. right landmark chain) has higher average visibility so side-profile push-ups/squats don't drop frames when the far side is occluded.
  - **Debounce / Smoothing:** Requires `CONSECUTIVE_FRAMES_REQUIRED` (2 consecutive frames) in `DOWN` or `UP` before committing a phase transition, preventing landmark jitter double-counts.
  - Push-up rule: elbow angle `< 90°` (`DOWN`) → `> 160°` (`UP`); torso alignment (`shoulder-hip-ankle`) must stay within `180° ± 20°` or the rep is not counted and calm coaching text is returned.
  - Squat rule: knee angle `< 95°` (`DOWN`) → `> 160°` (`UP`).
- **`:core:domain` — Weekly Stats Aggregator (`ComputeWeeklyStatsUseCase`):**
  - `operator fun invoke(proofLogs: List<ProofLog>, spiralEvents: List<SpiralEvent>, today: LocalDate): WeeklyStatsSummary`
  - Returns 7-day ordered buckets (`DayRpPoint`), `weeklyTotalRp`, `weeklyReclaimedMins`, `habitBreakdown: Map<HabitType, Int>`, and `offRampsTakenCount`.
- **`:feature:proof/health` (`ExerciseSyncRoute` + `HealthConnectAdapter`):**
  - Narrow interface `ExerciseDataSource` abstracting Health Connect SDK availability (`AVAILABLE`, `UNAVAILABLE`, `PROVIDER_UPDATE_REQUIRED`), permission state (`READ_EXERCISE`), and today's `ExerciseSessionSummary(externalRecordId, durationMins, title)`.
  - Fallback timed movement tracker (`15m` / `30m`) anchored to `SystemClock.elapsedRealtime()` (via injectable `ElapsedRealtimeProvider`) so timing remains accurate while screen is locked in pocket.
- **`:feature:proof/pose` (`QuickResetRoute` + `PoseAnalyzer`):**
  - CameraX `Preview` + `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, `ResolutionSelector` capped to ~640x480) feeding MediaPipe `PoseLandmarker` (GPU delegate with CPU fallback throttled to ~12–15 FPS). Applies `imageProxy.imageInfo.rotationDegrees` before inference and releases every `ImageProxy` immediately in `finally`.
- **`:feature:stats` (`StatsRoute` + `StatsViewModel`):**
  - New Gradle module included in `settings.gradle.kts`, observing `HabitRepository.observeProofLogs()` and `MonitorRepository.observeRecentSpiralEvents()`.
- **Persistence / Rollback:** No Room schema change required (`LocalProofLogEntity` already supports `MOVE`, `QUICK_RESET`, and `externalRecordId`).

## 4. Failure Modes & Edge Cases

| Scenario | Observable Behavior |
| :--- | :--- |
| Health Connect unavailable (e.g., Android 9 without Health Connect APK) | Displays calm card explaining Health Connect isn't installed and offers the built-in 15m/30m Movement Session Tracker immediately. |
| Health Connect sync returns already-claimed workout | `AwardReclaimedPointsUseCase` returns `DuplicateRecord`; UI shows "Already synced today" without double-awarding RP. |
| Camera permission denied on Quick Reset | Shows calm anti-shame permission rationale with button to grant/open settings; never crashes. |
| GPU delegate fails on older hardware (e.g., OnePlus 3 Snapdragon 820) | `PoseLandmarker` automatically falls back to CPU delegate without crashing. |
| Poor lighting / landmarks out of frame (`visibility < 0.5f`) | Frame ignored; calm hint shown ("Step back so your full body is visible") without resetting rep count. |
| Zero habits logged in past 7 days on Stats screen | Renders empty 7-day chart with encouraging copy ("Your reclaimed minutes will show up here after your first off-ramp"). |

## 5. Acceptance Criteria

- [ ] **AC-1:** Given a sequence of 3D pose landmarks performing 15 valid push-ups (elbow `< 90°` → `> 160°`, torso within `180° ± 20°`), when evaluated by `PoseRepStateMachine`, then `repCount` reaches `15` and triggers completion; reps with hip sag outside `180° ± 20°` are rejected with calm form feedback.
- [ ] **AC-2:** Given a sequence of 3D pose landmarks performing 15 valid squats (knee `< 95°` → `> 160°`), when evaluated by `PoseRepStateMachine`, then `repCount` reaches `15`.
- [ ] **AC-3:** Given Health Connect returns a 20-minute `ExerciseSessionRecord`, when synced in `ExerciseSyncViewModel`, then `AwardReclaimedPointsUseCase` awards `30 RP` (`+15 RP` if Off-Ramp active) and a second sync with the same `externalRecordId` returns `DuplicateRecord` with zero additional RP.
- [ ] **AC-4:** Given a device without Health Connect installed (such as Android 9), when opening Exercise Sync, then the user can complete a fallback 15-min or 30-min Movement Session and claim `MOVE` RP without errors.
- [ ] **AC-5:** Given CameraX + MediaPipe `PoseLandmarker` on Quick Reset, when 15 reps are completed, then tactile haptic feedback fires per rep, `QUICK_RESET` (`15 RP`, max `2x/day`) is persisted via `AwardReclaimedPointsUseCase`, and zero frames are saved to disk.
- [ ] **AC-6:** Given proof logs and spiral events spanning 10 days, when `ComputeWeeklyStatsUseCase` runs, then `:feature:stats` renders exact 7-day daily RP totals, weekly reclaimed minutes, habit counts, and off-ramps taken.
- [ ] **AC-7:** Full unit tests (`:core:domain:test` including new `PoseRepStateMachineTest` and `ComputeWeeklyStatsUseCaseTest`) and `:app:assembleDebug` pass cleanly, and the APK installs and launches on the connected OnePlus 3 (Android 9).

## 6. Behavioral Test Strategy

- **Public Test Seams:**
  - `PoseRepStateMachine.evaluateFrame(...)` (deterministic 3D coordinate streams for valid push-ups, hip-sag anti-cheat rejection, low-visibility frames, and valid squats).
  - `ComputeWeeklyStatsUseCase.invoke(...)` (7-day windowing, timezone day boundaries, empty history, habit breakdown, off-ramp counting).
  - `ExerciseSyncViewModel` / `AwardReclaimedPointsUseCase` (Health Connect sync, deduplication, and unavailable-SDK fallback).
- **External I/O Stubs Only:** Fake `ExerciseDataSource`, `TimeProvider`, `HabitRepository`, and `UserPreferencesRepository`.
- **Out of Test Scope:** CameraX hardware bindings, MediaPipe native JNI calls, and trivial Compose UI wrappers.

## 7. Open Questions & Risks

- **Resolved & Approved:** User approved all dependencies, manifest permissions (least-privilege `READ_EXERCISE` + legacy/API 34+ rationale intents), and bundling `pose_landmarker_lite.task`.

## 8. Post-QA Approved Addendum (Real-Device OnePlus 3 Iteration)

During real-device QA, the user approved these product refinements:
- **Direct Minute Bank:** Replaced abstract RP copy with direct **Banked Minutes** (`+15/+30 min` Reading & Walk/Workout, `+10 min` Sweat Burst / Breathe & Hydrate, `+5 min` Off-Ramp bonus), persisted in DataStore and spendable directly on the check-in overlay.
- **Proportional Snooze & Shared Pool:** Snooze duration is half the configured session limit (capped at 5m, max 3 per session); user-configurable session/re-open limits with **Shared Pool (default)** vs. **Per-App** toggle.
- **Forgiving Hybrid Pose + New Calm Off-Ramp:** Added **Jumping Jacks**, hybrid angle + vertical-drop detection with baseline EMA recalibration, 5-rep test mode, live skeleton/angle debug HUD, throttled TTS voice coaching, ANR-safe background MediaPipe init/close, hardware step counter (`ACTIVITY_RECOGNITION` on API 29+), and **1-Min Breathe & Hydrate** (with screen-on away-pause).
