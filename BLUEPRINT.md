# **Promise-Me: Detailed Android Implementation Plan & Blueprint**

Production Engineering Architecture, Vision Pipeline, and System Specifications

## **1. Product Vision, Audience & Compliance**

### **Core Purpose**

Promise-Me is engineered for self-aware teenagers (ages 13+) who recognize their vulnerability to compulsive short-form video algorithms (TikTok, Instagram Reels, YouTube Shorts) and seek an autonomous mechanism to reclaim their focus. The application replaces passive doomscrolling spirals with verifiable physical, intellectual, and social habits: structured movement, focused reading, and offline peer connection.

### **Positioning & Autonomy**

Promise-Me is positioned strictly as a self-directed digital pact. It is fundamentally not a parental control tool, remote monitoring utility, or background surveillance system. Teens retain complete ownership of their behavioral metrics, app usage telemetry, and local notes. The core value proposition relies on personal agency, intrinsic motivation, and peer solidarity rather than administrative restriction or punitive enforcement.

### **The Behavioral Loop**

The behavioral modification loop executes across five distinct stages designed to introduce cognitive friction and facilitate low-effort behavioral pivots:

* **Catch the Spiral:** Background usage monitoring detects compulsive looping behaviors (prolonged session duration or rapid app re-open cycles) and surfaces a non-intrusive full-screen check-in.  
* **The "Promise" Check-In:** The user is immediately presented with their own self-authored pact—either a custom text declaration or a locally recorded audio reminder ("Note to Future Me")—interrupting automated dopamine-seeking loops.  
* **Take the Off-Ramp:** The user is provided an actionable, low-friction off-ramp menu offering verified micro-habits rather than punitive app lockouts.  
* **Proof of Life:** The selected replacement habit is validated via on-device multi-modal verification mechanisms (Health Connect telemetry, MediaPipe computer vision inference, or screen-off reading timers).  
* **Friend Circle Encouragement:** Completed verifications publish lightweight, ephemeral celebratory signals to a trusted circle of up to 6 peers, reinforcing real-world engagement via micro-cheers.

### **Compliance & Age Positioning (13+ Audience)**

To ensure strict regulatory compliance with the Children's Online Privacy Protection Act (COPPA), the EU General Data Protection Regulation (GDPR/GDPR-K), and Google Play Families Policies, the application is rated and targeted exclusively for users aged 13 and older in V1.

* Visual identity intentionally avoids juvenile or child-directed character art, animations, or marketing phrasing.  
* Under-13 account registration is prohibited via explicit age-gating during setup.  
* Collection of personal identifiers (e-mail, authentication tokens) is deferred until voluntary Circle creation (Tier 2).  
* Zero audio memos, camera frames, or facial templates are ingested or stored on cloud infrastructure.

### **Monetization & Access Tiers**

| Feature Capability | Tier 1: Guest Mode (Free) | Tier 2: Free Account (Sign-Up) | Tier 3: Promise-Me Pro (Paid Post-MVP) |
| :---- | :---- | :---- | :---- |
| **Account Requirement** | None (100% On-Device) | Free Auth (Google / Email) | Active Subscription / One-Time Pass |
| **Monitored Apps** | Up to 3 Target Apps | Up to 3 Target Apps | Unlimited Applications |
| **Intervention Engine** | Note to Future Me, Panic Shield | Note to Future Me, Panic Shield | Custom Schedules, Homework/Sleep Windows |
| **Habit Verification** | Full Access (Solo Mode) | Full Access (Solo Mode) | Full Access \+ Custom Habit Definitions |
| **Friend Circles** | Inactive | 1 Circle (Up to 6 Members) | Multiple Circles, Custom Team Challenges |
| **Data Synchronization** | Local Room DB Only | Encrypted Streaks & Circle Feed | Full Cross-Device Cloud Sync & Deep Stats |
| **Acquisition Vector** | Instant zero-friction trial | Social network virality | Teen self-upgrade or "Parent Gift" link |

## **2. UI/UX Design Direction: Simple, Encouraging, Happy — Not Childish**

### **Design Philosophy**

The visual language balances modern youth aesthetic standards with functional digital wellbeing utilities. Drawing inspiration from Material 3 Expressive and minimalist consumer applications, the interface rejects patronizing gamification, infantilizing illustrations, and sterile clinical diagnostic layouts. It prioritizes soft tactile elevation, generous negative space, crisp typography, and responsive micro-interactions.

### **Color Tokens & Palette Architecture**

* **Light Mode (Daylight Optimism — Default):**  
  * `Surface Background`: Warm Alabaster (`#FAF9F6`)  
  * `Surface Elevated Card`: Crisp White (`#FFFFFF`)  
  * `Primary Brand Accent`: Vibrant Coral-Tangerine (`#FF6B4A`)  
  * `Success & Verified Proof`: Fresh Mint Emerald (`#22C58B`)  
  * `Streak & Energy Metric`: Warm Amber Gold (`#FFB830`)  
  * `Primary Typography`: Deep Slate Charcoal (`#1E2430`)  
  * `Muted Elements & Dividers`: Soft Neutral Grey (`#E2E8F0`)  
* **Dark Mode (Cozy Late-Night Focus):**  
  * `Surface Background`: Deep Velvet Slate (`#12141A`)  
  * `Surface Elevated Card`: Dark Muted Slate (`#1C1F29`)  
  * `Primary Brand Accent`: Softened Tangerine (`#FF7D5F`)  
  * `Success & Verified Proof`: Soft Emerald Mint (`#34D399`)  
  * `Primary Typography`: Off-White Alabaster (`#F3F4F6`)  
* **The Anti-Shame Design Rule:** Destructive, high-saturation red alert screens, "FAILED" status badges, and aggressive error iconography are strictly prohibited across all intervention flows. When a spiral is intercepted or a habit sequence is abandoned, the application surfaces neutral slate and calm indigo styling paired with empathetic copy ("Nice catch. Ready for a quick reset?").

### **Typography System**

* **Headings & Display:** *Plus Jakarta Sans* (Semi-Bold 600 / Bold 700). Clean geometric grotesque styling providing confident visual hierarchy without playful distortion.  
* **Body & Numerical Data:** *Inter* (Regular 400 / Medium 500\) paired with OpenType Tabular Figures (`tnum`) for timers, rep counters, and streak tallies to eliminate layout shifting during active states.

### **Tactile Interactions & Accessibility**

* **Component Elevation:** High-radius container surfaces (20–24dp corner radii) with subtle ambient drop shadows.  
* **Sensory Feedback:** Precise haptic pulses (`HapticFeedbackType.TextHandleMove` and `HapticFeedbackType.LongPress`) trigger on individual physical rep completions, timer milestones, and peer cheer interactions.  
* **Accessibility Standards:** Complete compliance with WCAG 2.1 AA standards (minimum 4.5:1 text-to-background contrast ratio), full semantic role labeling for TalkBack screen readers, and dynamic Compose layout adaptations supporting up to 200% OS-level font scaling without clipping.

## **3. Upfront Non-Functional Requirements (Architecture Pillars)**

### **A. Privacy-by-Design**

* **Telemetry Isolation:** All monitored app access records, `UsageStats` querying outputs, panic activation counters, and audio notes remain isolated within the device's local database. No diagnostic telemetry tracking individual usage habits leaves the device.  
* **Zero-Video Vision Pipeline:** The real-time camera inference loop operates entirely in volatile memory. Individual preview frames delivered via `androidx.camera.core.ImageAnalysis` are evaluated within native heap memory by the MediaPipe engine and immediately released. No frames are buffered to physical storage or encoded into video streams.  
* **Non-Biometric Computer Vision:** On-device face detection models operate exclusively as multi-person counters (`numFaces >= 2`). No facial landmark templates, geometric embeddings, identity classifiers, or biometric signatures are generated, extracted, or retained.  
* **Ephemeral Media Sanitization:** Live snapshot images captured to document real-world hangouts undergo mandatory client-side EXIF scrubbing (stripping GPS, device serials, and timestamps), are re-encoded to WebP format (\< 180 KB), and are configured with a strict 48-hour Time-To-Live (TTL) deletion policy in cloud storage.

### **B. Security Architecture**

* **Cryptographic Key Management:** Tokens, persistent user preferences, and sensitive credentials are encrypted using Google Tink wrapped inside Jetpack Encrypted DataStore, leveraging hardware-backed Android Keystore integration.  
* **Backend Authorization Rules:** Firestore Security Rules mandate that read and write operations on Circle documents and Proof Logs require valid token authentication, active membership within the target Circle (`request.auth.uid in resource.data.memberUids`), and conform to strict 6-member document limits.  
* **API Integrity Assertion:** Firebase App Check integrated with the Google Play Integrity API is enforced across all cloud function triggers and database paths, rejecting requests originating from rooted environments, emulators, or tampered APKs.  
* **Application Hardening:** R8 full-mode shrinking, dead-code elimination, and string/class obfuscation are enforced on release variants. Local SQLite database export is disabled via `android:allowBackup="false"`.

### **C. Scalability & System Boundaries**

* **Decoupled Repository Contracts:** Domain-layer interactors interact exclusively with interface abstractions (`HabitRepository`, `UserRepository`, `CircleRepository`). Guest mode instances read and write to Room DAOs; cloud authentication triggers transparent synchronization adapters without presentation layer changes.  
* **Serverless Backend Paradigm:** Scalability is managed via managed serverless infrastructure (Firebase Cloud Firestore, Firebase Storage, Cloud Functions, and Firebase Cloud Messaging), ensuring scale elasticity up to 100,000+ active circles.  
* **Bounded Data Cardinality:** Friend Circles enforce a strict architectural ceiling of 6 users. Weekly Reclaimed Points aggregates are denormalized and mutated atomically directly on the parent Circle document (`FieldValue.increment()`), eliminating full-collection aggregations.

### **D. Power Optimization & Execution Speed**

* **Screen-Gated Monitoring Cycle:** Foreground monitoring services bind directly to hardware display state broadcasts (`ACTION_SCREEN_ON`, `ACTION_SCREEN_OFF`). Polling loops for `UsageStatsManager.queryEvents()` operate at 5-second intervals exclusively when the screen is powered and active, dropping to absolute zero execution while the display is sleeping.  
* **Rendering Performance:** Jetpack Compose rendering maintains consistent 60–120 FPS via unbundled stable data classes marked with `@Immutable`, leveraging `StateFlow.collectAsStateWithLifecycle()` to suppress recomposition while the app resides in the background. Baseline Profiles ensure cold startup completes under 500 ms.  
* **Optimized Inference Execution:** MediaPipe Tasks Vision runs against the mobile GPU delegate with immediate fallback to optimized CPU NNAPI. Frame pipelines enforce `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST`, automatically dropping incoming frames if ML inference exceeds frame processing intervals.

## **4. Best-Practice Android Architecture & Tech Stack**

```
+---------------------------------------------------------------------------------+
|                               Presentation Layer                                |
|  Jetpack Compose UI (M3 Expressive)  |  ViewModels (UDF)  |  Navigation Compose |
+---------------------------------------------------------------------------------+
                                      |
                                      v
+---------------------------------------------------------------------------------+
|                                  Domain Layer                                   |
|   Use Cases  |  Domain Models (HabitType, ProofLog)  |  Repository Interfaces   |
+---------------------------------------------------------------------------------+
                                      |
                                      v
+---------------------------------------------------------------------------------+
|                                   Data Layer                                    |
|   Room Database  |  DataStore (Tink)  |  Health Connect  |  Firebase / Cloud    |
|   MediaPipe Vision Engines           |  UsageStatsManager Client                |
+---------------------------------------------------------------------------------+
```

### **Complete Dependency Matrix**

| Category | Library Identifier | Version | Implementation Scope |
| :---- | :---- | :---- | :---- |
| **Language / Core** | `org.jetbrains.kotlin:kotlin-stdlib` | 2.2.0 | Core modern language platform |
| **Async / Stream** | `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.9.0 | Asynchronous flow and background processing |
| **Serialization** | `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.7.3 | Type-safe JSON parsing and Navigation routes |
| **Compose BOM** | `androidx.compose:compose-bom` | 2026.11.01 | Compose framework dependency alignment |
| **UI Components** | `androidx.compose.material3:material3` | 1.5.0 | Material 3 Expressive design implementation |
| **DI Engine** | `com.google.dagger:hilt-android` | 2.52 | Compile-time dependency injection |
| **DI Compiler** | `com.google.dagger:hilt-compiler` | 2.52 | Annotation processing for DI graph |
| **Persistence (DB)** | `androidx.room:room-runtime` / `room-ktx` | 2.7.0 | Structured local entity storage |
| **Preferences** | `androidx.datastore:datastore-preferences` | 1.1.1 | Encrypted application and user flags |
| **Background** | `androidx.work:work-runtime-ktx` | 2.10.0 | Guaranteed background deferrable jobs |
| **Health Platform** | `androidx.health.connect:connect-client` | 1.1.0 | Standardized physical activity ingestion |
| **Camera Core** | `androidx.camera:camera-camera2` / `camera-lifecycle` | 1.4.0 | Hardware camera orchestration |
| **ML Inference** | `com.google.mediapipe:tasks-vision` | 1.2.1 | On-device Pose, Face, & Gesture classification |
| **Backend Sync** | `com.google.firebase:firebase-firestore-ktx` | 25.1.1 | Cloud multi-user synchronization |
| **Security Token** | `com.google.firebase:firebase-appcheck-playintegrity` | 18.0.0 | Attestation and backend request validation |

### **Modular Directory Structure**

```
app/
├── core/
│   ├── designsystem/     # Theme, Color, Typography, Shape, tactile components
│   ├── database/         # Room Database, AppDatabase, TypeConverters, DAOs
│   ├── datastore/        # Encrypted Preferences DataStore, Tink wrappers
│   ├── model/            # Pure Kotlin Domain entities (Habit, Circle, User, Pact)
│   └── domain/           # Business interactors (EvaluateSpiral, AwardPoints)
└── feature/
    ├── onboarding/       # Self-Pact contract builder, Target App picker
    ├── dashboard/        # Main hub, Streak header, Panic action, Habit launcher
    ├── monitor/          # SpiralMonitorService, ScreenStateReceiver, WindowOverlay
    ├── proof/
    │   ├── health/       # Health Connect integration and manual step fallback
    │   ├── pose/         # CameraX + MediaPipe Push-Up / Squat state machine
    │   ├── reading/      # Proximity / Screen-Off reading focus timer engine
    │   └── hangout/      # Multi-face / Gesture verification camera workflow
    ├── circle/           # Peer feed, Shared weekly goal progress, QR sharing
    ├── stats/            # Reclaimed time aggregations, Weekly behavioral trends
    └── settings/         # Local pact editor, App blacklist, Hardware permissions
```

## **5. Data Models (Local Room vs. Cloud BaaS)**

### **On-Device Room Database Schema (Private — Zero Cloud Telemetry)**

```
@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val maxSessionMins: Int = 15,
    val maxOpensPer20m: Int = 4,
    val isEnabled: Boolean = true
)

@Entity(tableName = "spiral_events")
data class SpiralEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val triggeredAt: Long,
    val triggerReason: String, // "CONTINUOUS_SESSION" | "RAPID_REOPEN" | "PANIC_SHIELD"
    val actionTaken: String    // "OFF_RAMP" | "SNOOZE_5M" | "DISMISSED"
)

@Entity(tableName = "personal_pact")
data class PersonalPactEntity(
    @PrimaryKey val id: Int = 1,
    val noteText: String,
    val voiceMemoPath: String?,
    val updatedAt: Long
)

@Entity(tableName = "panic_shield")
data class PanicShieldEntity(
    @PrimaryKey val id: Int = 1,
    val isActive: Boolean,
    val expiresAt: Long,
    val durationMins: Int
)

@Entity(tableName = "local_proof_logs")
data class LocalProofLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitType: String,      // "MOVE" | "QUICK_RESET" | "READ" | "HANGOUT"
    val pointsEarned: Int,
    val offRampBonus: Boolean,
    val durationMins: Int,
    val externalRecordId: String?, // Health Connect record ID to prevent double dipping
    val createdAt: Long,
    val syncedToCloud: Boolean = false
)
```

### **Cloud Database Schema (Firestore / Supabase — Account Tier Only)**

```
// Collection: users
{
  "uid": "USER_UUID_AUTH",
  "displayName": "Alex M.",
  "avatarId": "avatar_mint_fox",
  "currentStreak": 14,
  "restPassesBanked": 2,
  "lastVerifiedDate": "2026-11-20",
  "fcmToken": "c7x...9L1",
  "circleIds": ["circle_north_crew_89"]
}

// Collection: circles
{
  "circleId": "circle_north_crew_89",
  "name": "North Squad Focus",
  "inviteCode": "PROMISE-7729",
  "memberUids": ["USER_UUID_AUTH", "UID_2", "UID_3"],
  "weeklyGoalRp": 500,
  "currentWeekRp": 385,
  "weekStartDate": "2026-11-16"
}

// Collection: proof_logs
{
  "proofId": "prf_883192039",
  "uid": "USER_UUID_AUTH",
  "circleId": "circle_north_crew_89",
  "habitType": "MOVE",
  "pointsEarned": 45,
  "offRampBonus": true,
  "photoUrl": "https://storage.googleapis.com/.../proof.webp",
  "taggedUid": "UID_2",
  "durationMins": 25,
  "createdAt": 1795182900000,
  "expiresAt": 1795355700000
}

// Sub-Collection: proof_logs/{proofId}/cheers
{
  "cheerId": "chr_991823",
  "fromUid": "UID_3",
  "reactionType": "FIRE", // "FIRE" | "PROUD" | "CLAP"
  "createdAt": 1795183200000
}
```

## **6. Core Technical Engines & Business Rules**

### **A. Spiral Detection & Overlay Engine**

```
[Screen State Broadcast: ON]
             │
             ▼
[SpiralMonitorService (Foreground: specialUse)]
             │
   (5-Second Polling Loop)
             │
             ▼
[UsageStatsManager: queryEvents()]
             │
             ├─► Panic Shield Active? ──────────────┐
             ├─► Session Duration >= maxSessionMins? ─┼─► [Trigger SYSTEM_ALERT_WINDOW]
             └─► Rolling 20m Resumes >= maxOpens? ──┘                 │
                                                                      ▼
                                                         [Display Personal Pact]
                                                         ├── "Take the Off-Ramp" (+15 RP Bonus)
                                                         └── "5 More Minutes" (Snooze Event)
```

The monitoring engine executes within a decoupled Foreground Service (`foregroundServiceType="specialUse"` under Android 14+ specifications). It avoids problematic `AccessibilityService` declarations to maintain compliance with Google Play store distribution standards.

1. **State Management:** The service maintains an internal state machine registered to `Intent.ACTION_SCREEN_ON` and `Intent.ACTION_SCREEN_OFF`. The background polling loop completely suspends operations when the display is dark.  
2. **Telemetry Ingestion:** While the screen is active, a coroutine worker polls `UsageStatsManager.queryEvents(System.currentTimeMillis() - 60000, System.currentTimeMillis())` every 5 seconds to identify the top package.  
3. **Trigger Conditions:** The check-in overlay renders via `WindowManager.addView()` with layout type `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY` when:  
   * An application marked within `monitored_apps` is opened while a Panic Shield is active.  
   * The continuous foreground duration of a monitored target reaches `maxSessionMins` (default: 15 minutes).  
   * An application logs `UsageEvents.Event.ACTIVITY_RESUMED` 4 or more times within a rolling 20-minute window.  
4. **User Decision Handling:**  
   * **Take the Off-Ramp:** Dismisses the overlay, sets an in-memory flag `offRampPending = true` with a 20-minute expiration window, opens the habit selector, and flags the next completed habit for an additional \+15 RP bonus.  
   * **5 More Minutes:** Dismisses the overlay and logs an internal snooze marker preventing triggers on the target package for precisely 300 seconds.

### **B. Proof of Life Verification Engines**

```
                                  [Habit Selected]
                                         │
        ┌──────────────────┬─────────────┴──────────────┬──────────────────┐
        ▼                  ▼                            ▼                  ▼
[Exercise Sync]     [Quick Reset]               [Focused Reading]   [Hangout Snap]
Health Connect      CameraX + MediaPipe         Screen-Off Timer    CameraX + MediaPipe
Duration >= 15m     Pose Landmarker             Duration >= 15m     FaceCount >= 2
De-dupe via UUID    15 Reps (Angles: <90, >160) Cover snap / note   Target Gesture Match
        │                  │                            │                  │
        └──────────────────┼────────────────────────────┴──────────────────┘
                           ▼
             [Award Base Reclaimed Points]
                           │
             [Apply Off-Ramp Bonus (+15 RP)?]
                           │
             [Bank Streak & Evaluate Rest Passes]
```

#### **1. Exercise Sync Engine**

* **Base Metric:** 30 RP awarded for 15+ minutes of verified cardiovascular exertion; bonus \+10 RP for 30+ minutes (Maximum 1 claim per calendar day).  
* **Pipeline:** Queries `HealthConnectClient` for `ExerciseSessionRecord` or aggregates from `StepsRecord`.  
* **Deduplication:** The external unique record ID (`record.metadata.id`) is stored inside `local_proof_logs.externalRecordId`. Subsequent query synchronizations matching existing persisted IDs are ignored.  
* **Fallback Tracker:** If the user lacks Health Connect-compatible wearable apps, the app exposes an internal foreground GPS and step counting session tracker.

#### **2. Quick Physical Reset Engine**

* **Base Metric:** 15 RP awarded for completing 15 validated push-ups or bodyweight squats (Maximum 2 claims per calendar day).  
* **Vision Pipeline:** CameraX preview frame feeds `PoseLandmarker` executing with GPU delegate acceleration.  
* **Kinematic State Machine (Push-Up Tracking):**  
  * Calculates Euclidean 3D angle between shoulder, elbow, and wrist landmarks:  
    \$\$\\theta \= \\arccos\\left(\\frac{\\mathbf{v}*{es} \\cdot \\mathbf{v}*{ew}}{|\\mathbf{v}*{es}| |\\mathbf{v}*{ew}|}\\right)\$\$  
  * `INFLECTION_DOWN`: Angle drops below 90° with chest parallel to wrists.  
  * `INFLECTION_UP`: Angle extends beyond 160°.  
  * **Anti-Cheat Validation:** A rep is invalidated if hip sagging breaks torso alignment: the angle between shoulder, hip, and ankle must remain within \$180^\\circ \\pm 20^\\circ\$ throughout the repetition.

#### **3. Focused Reading Engine**

* **Base Metric:** 30 RP awarded for 15+ minutes of continuous reading; bonus \+10 RP for 30+ minutes (Maximum 1 claim per calendar day).  
* **Focus Verification:** User starts session and locks device. A local background timer runs. If the device display is unlocked and navigated away from the Promise-Me lock screen for longer than 15 seconds, the active timer pauses.  
* **Completion Gate:** Once the timer completes, the user provides verification by capturing a snapshot of the open page (analyzed locally via ML Kit Text Recognition to verify printed typography density) or entering a one-sentence conceptual takeaway.

#### **4. Real-World Hangout Engine**

* **Base Metric:** 40 RP awarded for an in-person peer gathering; bonus \+10 RP if tagged peer is an active member of the user's Circle (Maximum 1 claim per calendar day).  
* **Capture Security:** System gallery image picking is disabled; photo capture must be completed live via CameraX.  
* **Vision Validation (MediaPipe):**  
  * *Face Counter:* Passes frame to `FaceDetector` ensuring `detectedFaces.size >= 2`.  
  * *Dynamic Gesture Challenge:* To eliminate static photo spoofing, the app issues an ephemeral prompt (e.g., "Both throw a Peace Sign" or "Thumbs Up"). The `GestureRecognizer` must confirm the designated hand gestures within the live viewfinder.  
* **Sanitization & Ingestion:** The image is stripped of all EXIF headers, transformed to WebP, and dispatched to Cloud Storage with a metadata flag establishing 48-hour automated deletion.

### **Point Structure & Incentive Rules**

| Verification Mode | Minimum Threshold | Base RP | Off-Ramp Bonus | Daily Limit | Validation Method |
| :---- | :---- | :---- | :---- | :---- | :---- |
| **Exercise Session** | 15 Minutes | 30 RP | \+15 RP | 1x / Day | Health Connect / Sensor Fusion |
| **Extended Workout** | 30+ Minutes | 40 RP | \+15 RP | 1x / Day | Health Connect (Duration Check) |
| **Push-Up Reset** | 15 Valid Reps | 15 RP | \+15 RP | 2x / Day | MediaPipe Pose Landmarker |
| **Squat Reset** | 15 Valid Reps | 15 RP | \+15 RP | 2x / Day | MediaPipe Pose Landmarker |
| **Focused Reading** | 15 Minutes | 30 RP | \+15 RP | 1x / Day | Screen-Off Timer \+ Page Snap |
| **Real Hangout** | 2+ People Live | 40 RP | \+15 RP | 1x / Day | Live CameraX \+ Face/Gesture Detect |
| **Circle Peer Tag** | In Hangout Snap | \+10 RP | — | 1x / Day | Reciprocal Circle Member Tag |

### **Streak & Rest Pass State Machine**

* **Streak Increment:** Verification of any single habit category during a calendar day (00:00:00 to 23:59:59 local time) satisfies the daily pact and increments the active streak counter by \+1.  
* **Rest Pass Banking:** For every 5 consecutive days of successful habit verification, the user automatically banks 1 Rest Pass (capped at a maximum reserve of 2 passes).  
* **Graceful Recovery:** If a calendar day concludes with zero verified habits:  
  * If `restPassesBanked > 0`, the system automatically consumes 1 Rest Pass. The streak remains intact, and the user receives an empathetic notification: *"Life happened! Your banked Rest Pass kept your streak safe."*  
  * If `restPassesBanked == 0`, the streak counter resets to 0.  
  * **Zero Public Shame:** Broken streaks and rest pass redemptions are kept private to the user's personal device. Circle notifications are emitted only for positive habit completions and milestone achievements.

## **7. Phased Implementation Roadmap**

```
Week:   1   2   3   4   5   6   7   8+
Phase 1 [=======]                           Scaffolding, Guest Core, Overlay, Reading
Phase 2         [=======]                   Health Connect, MediaPipe Vision, Stats
Phase 3                 [===========]       Accounts, Circles, Hangout, Ephemeral Cloud
Phase 4                             [====]  Profiles, R8, Play Store Compliance & Launch
```

### **Phase 1: Foundation & Guest Mode Core (Weeks 1–2)**

* Scaffold multi-module clean architecture: `:core:designsystem`, `:core:database`, `:core:model`, `:feature:onboarding`, `:feature:dashboard`, `:feature:monitor`.  
* Implement Material 3 Expressive design tokens, Plus Jakarta Sans typography, and baseline tactile cards.  
* Establish Room persistence: `MonitoredAppDao`, `SpiralEventDao`, `PersonalPactDao`, and `LocalProofLogDao`.  
* Develop `SpiralMonitorService` using `UsageStatsManager` with screen lifecycle receivers.  
* Build `WindowManager` floating overlay presenting "Note to Future Me", Off-Ramp navigation, and snooze logic.  
* Build the Screen-Off Reading focus timer with lifecycle screen lock awareness.  
* Implement the local Streak & Rest Pass calculation engine.  
* **Milestone Deliverable:** Functional, standalone Phase 1 Guest Mode APK operating entirely offline.

### **Phase 2: Fitness & On-Device Vision Proof (Weeks 3–4)**

* Integrate Health Connect Jetpack SDK (`androidx.health.connect:connect-client:1.1.0`) with permission contract handling.  
* Build deduplication ingest pipeline matching `ExerciseSessionRecord` against local storage.  
* Construct CameraX pipeline configured with `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST`.  
* Integrate MediaPipe Tasks Vision (`PoseLandmarker`) for live push-up and squat rep tracking.  
* Implement rep angle state machines with anti-cheat alignment algorithms.  
* Build the Reclaimed Time analytics dashboard with weekly trend visualizations.  
* **Milestone Deliverable:** Complete Solo Habit Verification APK ready for internal stress testing.

### **Phase 3: Accounts, Friend Circles & Group Challenges (Weeks 5–7)**

* Integrate Firebase Auth (Google Sign-In \+ Email Link) with seamless Guest-to-Account Room migration.  
* Configure Cloud Firestore collections: `users`, `circles`, `proof_logs`, `cheers`.  
* Enforce Firestore Security Rules restricting visibility strictly to verified Circle members (max 6).  
* Implement CameraX \+ MediaPipe `FaceDetector` (multi-face) and `GestureRecognizer` for Hangout verification.  
* Implement client-side EXIF metadata wiping and WebP image compression pipeline.  
* Configure Cloud Storage bucket with 48-hour automated lifecycle object deletion rules.  
* Build Circle social feed with one-tap haptic reactions (Fire, Proud, Clap) and FCM push notifications.  
* Integrate Firebase App Check with Google Play Integrity API.  
* **Milestone Deliverable:** Closed-group Friend Circle beta release distributed via Google Play Internal Testing.

### **Phase 4: Polish, Pro Tier & Play Store Launch (Weeks 8+)**

* Generate Baseline Profiles to ensure app cold starts achieve \< 500 ms performance on mid-tier hardware.  
* Profile memory and power footprint using Android Studio Profiler (verifying zero battery drain while screen is off).  
* Enforce R8 full-mode obfuscation and compile release builds.  
* Complete Google Play Health Apps Declaration and submit Data Safety declarations.  
* Integrate Google Play Billing for Tier 3 "Promise-Me Pro" post-MVP subscription access.  
* Launch Google Play Closed Testing track followed by Open Beta rollout.

## **8. Testing & Quality Assurance Strategy**

```
+---------------------------------------------------------------------------------+
|                                 Test Suite Map                                  |
+---------------------------------------------------------------------------------+
| Unit Tests (JUnit 5 + MockK + Turbine)                                         |
|  ├── EvaluateSpiralUseCaseTest (Session thresholds & rolling reopen windows)    |
|  ├── AwardReclaimedPointsUseCaseTest (Off-ramp bonuses & daily limits)          |
|  ├── PushUpStateMachineTest (Angle calculations & anti-cheat checks)           |
|  └── StreakAndRestPassEngineTest (Consecutive day logic & automatic pass bank)  |
+---------------------------------------------------------------------------------+
| Integration & Database Tests (AndroidX Runner + Room In-Memory)                 |
|  ├── MonitoredAppDaoTest & LocalProofLogDaoTest                                 |
|  └── RoomMigrationTest (Schema migrations from V1 onward)                       |
+---------------------------------------------------------------------------------+
| UI & Snapshot Tests (Compose Test Rule)                                         |
|  ├── DashboardScreenTest (Light/Dark themes, scaled fonts, dynamic states)      |
|  └── SpiralOverlayUITest (Focus interruption & CTA trigger paths)               |
+---------------------------------------------------------------------------------+
| Hardware Matrix Physical Testing                                                |
|  ├── Background service survivability on aggressive OEMs (Samsung, Xiaomi)     |
|  ├── MediaPipe frame rate sustained >= 15 FPS on Snapdragon 6-series / Tensor  |
|  └── Health Connect permission acquisition & synchronization accuracy          |
+---------------------------------------------------------------------------------+
```

### **Unit Testing Suite**

* **Interactors:** Complete isolated coverage of `EvaluateSpiralUseCase`, `AwardReclaimedPointsUseCase`, and `UpdateStreakAndRestPassUseCase` using MockK and Turbine for coroutine `StateFlow` assertions.  
* **Kinematic State Machines:** Deterministic unit tests injecting fixed coordinate streams into the push-up and squat calculators to verify rep tracking and anti-cheat rejections under irregular form.

### **Integration & Architecture Testing**

* **Room Migrations:** Automated schema tests using `MigrationTestHelper` verifying entity integrity between progressive database versions.  
* **Repository Contracts:** Verification of `FakeHabitRepository` and `FakeUserRepository` modules ensuring UI layers render deterministically under disconnected, empty, and corrupted data conditions.

### **Compose UI & Snapshot Testing**

* Verify Compose rendering integrity across device profiles (standard phone, foldable unpacked, 10-inch tablet) using `createComposeRule()`.  
* Validate dynamic text scaling (100% through 200%) to confirm no UI clipping occurs on high-density displays.

### **Physical OEM Matrix Validation**

* **Background Longevity:** Validate that the foreground service and screen receiver survive OEM background management policies across Google Pixel (Stock), Samsung One UI, and Xiaomi HyperOS.  
* **Vision Pipeline Performance:** Guarantee that the CameraX and MediaPipe Vision pipeline sustains a minimum of 15–20 FPS without thermal throttling on mid-tier hardware (Snapdragon 6-series, MediaTek Dimensity, Google Tensor).

## **9. Antigravity IDE Starting Prompt (Phase 1 Kickoff)**

```
You are an expert Principal Android Software Engineer specializing in modern Android development (Kotlin 2.2+, Jetpack Compose BOM 2026.11.01, Material 3 Expressive, Hilt, Room, and Clean Architecture with UDF).

Read the detailed implementation blueprint for "Promise-Me" above. Your task is to scaffold and implement Phase 1 (Foundation, Design System, Guest Mode Core, Room DB, Spiral Monitor Service, Window Overlay, Screen-Off Reading Timer, and Unit Tests) step by step.

Follow these strict engineering rules throughout implementation:
1. Architecture: Clean Architecture with three distinct layers:
   - :core:model (Pure Kotlin models: HabitType, ProofLog, MonitoredApp, SpiralEvent, PersonalPact, StreakState)
   - :core:database (Room Database, Entities, TypeConverters, DAOs)
   - :core:datastore (Encrypted/Typed DataStore preferences)
   - :core:designsystem (Theme, Color tokens, Plus Jakarta Sans & Inter Typography, tactile M3 Expressive surfaces)
   - :feature:monitor (SpiralMonitorService, ScreenStateReceiver, WindowManager Overlay)
   - :feature:dashboard (Home Dashboard, Streak/Rest Pass header, Panic Shield button, Habit cards)
   - :feature:proof (Screen-Off Reading focus timer)
2. Dependency Injection: Use Dagger Hilt (@HiltAndroidApp, @AndroidEntryPoint, @InstallIn(SingletonComponent::class)).
3. Concurrency & Flow: Use Kotlin Coroutines and StateFlow. Collect state in Compose via collectAsStateWithLifecycle().
4. Design System Compliance:
   - Light Mode background: #FAF9F6, Card surface: #FFFFFF, Primary CTA: #FF6B4A, Mint Emerald: #22C58B, Slate Text: #1E2430.
   - Enforce the Anti-Shame rule: Never use aggressive red alerts or "FAILED" badges for spirals or broken streaks.
   - Use Plus Jakarta Sans for headings and Inter for body text and numerical displays.
5. Monitoring & Overlay:
   - Implement SpiralMonitorService as a Foreground Service (foregroundServiceType="specialUse").
   - Listen to ACTION_SCREEN_ON and ACTION_SCREEN_OFF broadcasts to pause polling while screen is dark.
   - Poll UsageStatsManager every 5 seconds while screen is ON.
   - Surface the overlay via WindowManager.addView() with TYPE_APPLICATION_OVERLAY when a monitored app hits maxSessionMins or maxOpensPer20m.
   - Display the user's "Note to Future Me" with two calm buttons: "Take the Off-Ramp" (+15 RP bonus) and "5 More Minutes" (snooze).
6. Local Habit Engine:
   - Build the Screen-Off Reading Timer (pauses if user unlocks and exits app for > 15 seconds).
   - Implement the local Streak and Rest Pass engine (5 consecutive days = 1 Rest Pass, max 2 banked).
7. Testing: Provide comprehensive JUnit 5 + MockK + Turbine unit tests for:
   - EvaluateSpiralUseCaseTest
   - AwardReclaimedPointsUseCaseTest
   - UpdateStreakAndRestPassUseCaseTest

Begin by scaffolding the Gradle version catalog (libs.versions.toml), module structures, core design system, database entities/DAOs, and progress logically through the service, overlay, and UI features. Ensure all code is production-ready, fully commented, and completely written without stubs or placeholders.
```

