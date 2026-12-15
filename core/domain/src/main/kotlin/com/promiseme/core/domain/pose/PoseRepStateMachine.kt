package com.promiseme.core.domain.pose

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

enum class PoseExerciseType(val displayName: String, val targetReps: Int = 15) {
    JUMPING_JACK("Jumping Jacks", 15),
    PUSH_UP("Push-Ups", 15),
    SQUAT("Bodyweight Squats", 15)
}

enum class RepPhase {
    READY,
    DOWN,
    UP
}

enum class PoseCoachingCue {
    SEARCHING,
    READY_GO_DOWN,
    GO_LOWER,
    PUSH_UP,
    REP_COUNTED
}

data class PoseLandmarkPoint(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val visibility: Float = 1f
)

data class PoseFrame(
    val leftShoulder: PoseLandmarkPoint,
    val rightShoulder: PoseLandmarkPoint,
    val leftElbow: PoseLandmarkPoint,
    val rightElbow: PoseLandmarkPoint,
    val leftWrist: PoseLandmarkPoint,
    val rightWrist: PoseLandmarkPoint,
    val leftHip: PoseLandmarkPoint,
    val rightHip: PoseLandmarkPoint,
    val leftKnee: PoseLandmarkPoint,
    val rightKnee: PoseLandmarkPoint,
    val leftAnkle: PoseLandmarkPoint,
    val rightAnkle: PoseLandmarkPoint
)

data class PoseRepState(
    val exerciseType: PoseExerciseType,
    val repCount: Int = 0,
    val targetReps: Int = exerciseType.targetReps,
    val phase: RepPhase = RepPhase.READY,
    val currentAngleDeg: Double? = null,
    val detectedSide: String? = null,
    val coachingCue: PoseCoachingCue = PoseCoachingCue.SEARCHING,
    val formFeedback: String? = null,
    val repJustCompleted: Boolean = false
) {
    val isCompleted: Boolean get() = repCount >= targetReps
}

/**
 * Pure Kotlin hybrid kinematic state machine for Quick Physical Reset (Push-Ups & Squats).
 *
 * Works from front, 45°, or side camera angles by combining:
 * 1. Best-visibility side joint angle (elbow for push-ups, knee for squats), AND
 * 2. Vertical travel fallback (shoulder drop for push-ups, hip drop relative to torso height for squats)
 *    so foreshortening or cropped ankles never block valid reps.
 * 3. 2-frame debounce to prevent jitter double-counts.
 */
class PoseRepStateMachine(
    private val exerciseType: PoseExerciseType,
    private val targetReps: Int = exerciseType.targetReps
) {
    private var repCount: Int = 0
    private var phase: RepPhase = RepPhase.READY
    private var consecutiveDownFrames: Int = 0
    private var consecutiveUpFrames: Int = 0
    private var currentRepFormValid: Boolean = true
    private var baselineY: Float? = null

    fun reset(): PoseRepState {
        repCount = 0
        phase = RepPhase.READY
        consecutiveDownFrames = 0
        consecutiveUpFrames = 0
        currentRepFormValid = true
        baselineY = null
        return PoseRepState(
            exerciseType = exerciseType,
            repCount = 0,
            targetReps = targetReps,
            phase = RepPhase.READY
        )
    }

    fun evaluateFrame(frame: PoseFrame): PoseRepState {
        if (repCount >= targetReps) {
            return PoseRepState(
                exerciseType = exerciseType,
                repCount = repCount,
                targetReps = targetReps,
                phase = phase,
                coachingCue = PoseCoachingCue.REP_COUNTED,
                formFeedback = "All $targetReps reps complete!",
                repJustCompleted = false
            )
        }

        return when (exerciseType) {
            PoseExerciseType.JUMPING_JACK -> evaluateJumpingJack(frame)
            PoseExerciseType.PUSH_UP -> evaluatePushUp(frame)
            PoseExerciseType.SQUAT -> evaluateSquat(frame)
        }
    }

    /**
     * Front-facing Jumping Jack detector:
     * - Arms UP (hands raised above shoulders): enters [RepPhase.DOWN] (peak of jack)
     * - Arms DOWN (hands lowered below shoulders): completes rep and returns to [RepPhase.UP]
     */
    private fun evaluateJumpingJack(frame: PoseFrame): PoseRepState {
        val visibleShoulders = listOf(frame.leftShoulder, frame.rightShoulder)
            .filter { it.visibility >= MIN_LANDMARK_VISIBILITY }
        val visibleWrists = listOf(frame.leftWrist, frame.rightWrist)
            .filter { it.visibility >= MIN_LANDMARK_VISIBILITY }

        if (visibleShoulders.isEmpty() || visibleWrists.isEmpty()) {
            return PoseRepState(
                exerciseType = exerciseType,
                repCount = repCount,
                targetReps = targetReps,
                phase = phase,
                detectedSide = null,
                coachingCue = PoseCoachingCue.SEARCHING,
                formFeedback = "Face the camera so your arms and shoulders are visible."
            )
        }

        val shoulderY = visibleShoulders.map { it.y }.average().toFloat()
        val wristY = visibleWrists.map { it.y }.average().toFloat()
        // Remember: smaller Y = higher on screen
        val handsAboveShoulders = wristY < shoulderY - 0.04f
        val handsBelowShoulders = wristY > shoulderY + 0.10f

        var repJustCompleted = false
        var cue = if (phase == RepPhase.DOWN) PoseCoachingCue.PUSH_UP else PoseCoachingCue.READY_GO_DOWN
        var feedback = if (phase == RepPhase.DOWN) {
            "Arms down!"
        } else {
            "Jump & raise arms overhead!"
        }

        when {
            handsAboveShoulders -> {
                consecutiveDownFrames++
                consecutiveUpFrames = 0
                if (consecutiveDownFrames >= CONSECUTIVE_FRAMES_REQUIRED && phase != RepPhase.DOWN) {
                    phase = RepPhase.DOWN
                    cue = PoseCoachingCue.PUSH_UP
                    feedback = "Great — arms back down!"
                }
            }

            handsBelowShoulders -> {
                consecutiveUpFrames++
                consecutiveDownFrames = 0
                if (consecutiveUpFrames >= CONSECUTIVE_FRAMES_REQUIRED) {
                    if (phase == RepPhase.DOWN) {
                        repCount++
                        repJustCompleted = true
                        cue = PoseCoachingCue.REP_COUNTED
                        feedback = "Awesome! ($repCount / $targetReps)"
                    }
                    phase = RepPhase.UP
                }
            }

            else -> {
                consecutiveDownFrames = 0
                consecutiveUpFrames = 0
            }
        }

        return PoseRepState(
            exerciseType = exerciseType,
            repCount = repCount,
            targetReps = targetReps,
            phase = phase,
            currentAngleDeg = null,
            detectedSide = "Front",
            coachingCue = cue,
            formFeedback = feedback,
            repJustCompleted = repJustCompleted
        )
    }

    private fun evaluatePushUp(frame: PoseFrame): PoseRepState {
        val leftArm = listOf(frame.leftShoulder, frame.leftElbow, frame.leftWrist)
        val rightArm = listOf(frame.rightShoulder, frame.rightElbow, frame.rightWrist)
        val useLeft = averageVisibility(leftArm) >= averageVisibility(rightArm)
        val chosenArm = if (useLeft) leftArm else rightArm
        val armVisible = chosenArm.all { it.visibility >= MIN_LANDMARK_VISIBILITY }

        val visibleShoulders = listOf(frame.leftShoulder, frame.rightShoulder)
            .filter { it.visibility >= MIN_LANDMARK_VISIBILITY }

        if (!armVisible && visibleShoulders.isEmpty()) {
            baselineY = null
            return PoseRepState(
                exerciseType = exerciseType,
                repCount = repCount,
                targetReps = targetReps,
                phase = phase,
                detectedSide = null,
                coachingCue = PoseCoachingCue.SEARCHING,
                formFeedback = "Position your upper body in view."
            )
        }

        val sideLabel = if (armVisible) (if (useLeft) "Left" else "Right") else "Front"
        val elbowAngle = if (armVisible) {
            calculateAngle3D(chosenArm[0], chosenArm[1], chosenArm[2])
        } else {
            null
        }

        val shoulderY = if (visibleShoulders.isNotEmpty()) {
            visibleShoulders.map { it.y }.average().toFloat()
        } else {
            chosenArm[0].y
        }

        // Track shoulder baseline while in UP / READY; adapt smoothly via EMA so repositioning lower never sticks
        val currentBaseline = baselineY
        if (currentBaseline == null) {
            baselineY = shoulderY
        } else if (phase != RepPhase.DOWN) {
            baselineY = if (shoulderY < currentBaseline) {
                shoulderY
            } else if (elbowAngle == null || elbowAngle > UP_MIN_DEG) {
                currentBaseline * (1f - BASELINE_EMA_ALPHA) + shoulderY * BASELINE_EMA_ALPHA
            } else {
                currentBaseline
            }
        }
        val dropY = (shoulderY - (baselineY ?: shoulderY)).coerceAtLeast(0f)

        // Optional torso anti-cheat only when hip & ankle are clearly visible in side profile
        val hip = if (useLeft) frame.leftHip else frame.rightHip
        val ankle = if (useLeft) frame.leftAnkle else frame.rightAnkle
        val checkTorso = armVisible &&
            hip.visibility >= TORSO_CHECK_MIN_VISIBILITY &&
            ankle.visibility >= TORSO_CHECK_MIN_VISIBILITY
        val isTorsoAligned = if (checkTorso) {
            calculateAngle3D(chosenArm[0], hip, ankle) >= MIN_TORSO_ALIGNMENT_DEG
        } else {
            true
        }
        if (!isTorsoAligned) {
            currentRepFormValid = false
        }

        val isDown = (elbowAngle != null && elbowAngle < PUSH_UP_DOWN_MAX_DEG) ||
            (dropY >= PUSH_UP_VERTICAL_DROP_DOWN)
        val isUp = (elbowAngle != null && elbowAngle > UP_MIN_DEG && dropY <= PUSH_UP_VERTICAL_DROP_UP) ||
            (elbowAngle == null && dropY <= PUSH_UP_VERTICAL_DROP_UP)
        val isHalfway = !isDown && !isUp && (
            (elbowAngle != null && elbowAngle < 138.0) || dropY >= (PUSH_UP_VERTICAL_DROP_DOWN * 0.45f)
        )

        var repJustCompleted = false
        var cue = when {
            phase == RepPhase.DOWN -> PoseCoachingCue.PUSH_UP
            isHalfway -> PoseCoachingCue.GO_LOWER
            else -> PoseCoachingCue.READY_GO_DOWN
        }
        var feedback: String? = when {
            !isTorsoAligned -> "Keep your core steady and hips aligned."
            phase == RepPhase.DOWN -> "Good depth — push back up!"
            isHalfway -> "A little lower!"
            else -> "Lower down smoothly"
        }

        when {
            isDown -> {
                consecutiveDownFrames++
                consecutiveUpFrames = 0
                if (consecutiveDownFrames >= CONSECUTIVE_FRAMES_REQUIRED && phase != RepPhase.DOWN) {
                    phase = RepPhase.DOWN
                    currentRepFormValid = isTorsoAligned
                    cue = PoseCoachingCue.PUSH_UP
                    feedback = "Good depth — push back up!"
                }
            }

            isUp -> {
                consecutiveUpFrames++
                consecutiveDownFrames = 0
                if (consecutiveUpFrames >= CONSECUTIVE_FRAMES_REQUIRED) {
                    if (phase == RepPhase.DOWN) {
                        if (currentRepFormValid && isTorsoAligned) {
                            repCount++
                            repJustCompleted = true
                            cue = PoseCoachingCue.REP_COUNTED
                            feedback = "Nice rep! ($repCount / $targetReps)"
                        } else {
                            feedback = "Keep your core steady — that rep didn't count."
                        }
                        currentRepFormValid = true
                    }
                    phase = RepPhase.UP
                }
            }

            else -> {
                consecutiveDownFrames = 0
                consecutiveUpFrames = 0
            }
        }

        return PoseRepState(
            exerciseType = exerciseType,
            repCount = repCount,
            targetReps = targetReps,
            phase = phase,
            currentAngleDeg = elbowAngle,
            detectedSide = sideLabel,
            coachingCue = cue,
            formFeedback = feedback,
            repJustCompleted = repJustCompleted
        )
    }

    private fun evaluateSquat(frame: PoseFrame): PoseRepState {
        val leftLeg = listOf(frame.leftHip, frame.leftKnee, frame.leftAnkle)
        val rightLeg = listOf(frame.rightHip, frame.rightKnee, frame.rightAnkle)
        val useLeft = averageVisibility(leftLeg) >= averageVisibility(rightLeg)
        val chosenLeg = if (useLeft) leftLeg else rightLeg
        val legVisible = chosenLeg.all { it.visibility >= MIN_LANDMARK_VISIBILITY }

        val visibleHips = listOf(frame.leftHip, frame.rightHip)
            .filter { it.visibility >= MIN_LANDMARK_VISIBILITY }
        val visibleShoulders = listOf(frame.leftShoulder, frame.rightShoulder)
            .filter { it.visibility >= MIN_LANDMARK_VISIBILITY }

        if (!legVisible && visibleHips.isEmpty()) {
            baselineY = null
            return PoseRepState(
                exerciseType = exerciseType,
                repCount = repCount,
                targetReps = targetReps,
                phase = phase,
                detectedSide = null,
                coachingCue = PoseCoachingCue.SEARCHING,
                formFeedback = "Step back slightly so your hips and legs are visible."
            )
        }

        val sideLabel = if (legVisible) (if (useLeft) "Left" else "Right") else "Front"
        val kneeAngle = if (legVisible) {
            calculateAngle3D(chosenLeg[0], chosenLeg[1], chosenLeg[2])
        } else {
            null
        }

        val hipY = if (visibleHips.isNotEmpty()) {
            visibleHips.map { it.y }.average().toFloat()
        } else {
            chosenLeg[0].y
        }
        val shoulderY = if (visibleShoulders.isNotEmpty()) {
            visibleShoulders.map { it.y }.average().toFloat()
        } else {
            hipY - 0.25f
        }
        val torsoHeight = abs(hipY - shoulderY).coerceAtLeast(0.15f)

        // Track standing hip baseline; adapt smoothly via EMA so stepping back/shifting lower never sticks
        val currentBaseline = baselineY
        if (currentBaseline == null) {
            baselineY = hipY
        } else if (phase != RepPhase.DOWN) {
            baselineY = if (hipY < currentBaseline) {
                hipY
            } else if (kneeAngle == null || kneeAngle > SQUAT_UP_MIN_DEG) {
                currentBaseline * (1f - BASELINE_EMA_ALPHA) + hipY * BASELINE_EMA_ALPHA
            } else {
                currentBaseline
            }
        }
        val dropRatio = ((hipY - (baselineY ?: hipY)).coerceAtLeast(0f)) / torsoHeight

        val isDown = (kneeAngle != null && kneeAngle < SQUAT_DOWN_MAX_DEG) ||
            (dropRatio >= SQUAT_VERTICAL_DROP_RATIO_DOWN)
        val isUp = (kneeAngle != null && kneeAngle > SQUAT_UP_MIN_DEG && dropRatio <= SQUAT_VERTICAL_DROP_RATIO_UP) ||
            (kneeAngle == null && dropRatio <= SQUAT_VERTICAL_DROP_RATIO_UP)
        val isHalfway = !isDown && !isUp && (
            (kneeAngle != null && kneeAngle < 142.0) || dropRatio >= (SQUAT_VERTICAL_DROP_RATIO_DOWN * 0.45f)
        )

        var repJustCompleted = false
        var cue = when {
            phase == RepPhase.DOWN -> PoseCoachingCue.PUSH_UP
            isHalfway -> PoseCoachingCue.GO_LOWER
            else -> PoseCoachingCue.READY_GO_DOWN
        }
        var feedback: String? = when {
            phase == RepPhase.DOWN -> "Good depth — stand back up!"
            isHalfway -> "A little lower!"
            else -> "Squat down smoothly"
        }

        when {
            isDown -> {
                consecutiveDownFrames++
                consecutiveUpFrames = 0
                if (consecutiveDownFrames >= CONSECUTIVE_FRAMES_REQUIRED && phase != RepPhase.DOWN) {
                    phase = RepPhase.DOWN
                    cue = PoseCoachingCue.PUSH_UP
                    feedback = "Good depth — stand back up!"
                }
            }

            isUp -> {
                consecutiveUpFrames++
                consecutiveDownFrames = 0
                if (consecutiveUpFrames >= CONSECUTIVE_FRAMES_REQUIRED) {
                    if (phase == RepPhase.DOWN) {
                        repCount++
                        repJustCompleted = true
                        cue = PoseCoachingCue.REP_COUNTED
                        feedback = "Solid squat! ($repCount / $targetReps)"
                    }
                    phase = RepPhase.UP
                }
            }

            else -> {
                consecutiveDownFrames = 0
                consecutiveUpFrames = 0
            }
        }

        return PoseRepState(
            exerciseType = exerciseType,
            repCount = repCount,
            targetReps = targetReps,
            phase = phase,
            currentAngleDeg = kneeAngle,
            detectedSide = sideLabel,
            coachingCue = cue,
            formFeedback = feedback,
            repJustCompleted = repJustCompleted
        )
    }

    private fun averageVisibility(points: List<PoseLandmarkPoint>): Float =
        points.sumOf { it.visibility.toDouble() }.toFloat() / points.size

    companion object {
        const val MIN_LANDMARK_VISIBILITY = 0.30f
        const val TORSO_CHECK_MIN_VISIBILITY = 0.50f
        const val CONSECUTIVE_FRAMES_REQUIRED = 2
        const val BASELINE_EMA_ALPHA = 0.12f

        // Forgiving hybrid thresholds
        const val PUSH_UP_DOWN_MAX_DEG = 120.0
        const val UP_MIN_DEG = 145.0
        const val PUSH_UP_VERTICAL_DROP_DOWN = 0.11f
        const val PUSH_UP_VERTICAL_DROP_UP = 0.05f

        const val SQUAT_DOWN_MAX_DEG = 130.0
        const val SQUAT_UP_MIN_DEG = 148.0
        const val SQUAT_VERTICAL_DROP_RATIO_DOWN = 0.18f
        const val SQUAT_VERTICAL_DROP_RATIO_UP = 0.08f

        const val MIN_TORSO_ALIGNMENT_DEG = 145.0

        /**
         * Euclidean 3D angle (in degrees, [0, 180]) at vertex [b] formed by segments b->a and b->c.
         */
        fun calculateAngle3D(
            a: PoseLandmarkPoint,
            b: PoseLandmarkPoint,
            c: PoseLandmarkPoint
        ): Double {
            val v1x = (a.x - b.x).toDouble()
            val v1y = (a.y - b.y).toDouble()
            val v1z = (a.z - b.z).toDouble()

            val v2x = (c.x - b.x).toDouble()
            val v2y = (c.y - b.y).toDouble()
            val v2z = (c.z - b.z).toDouble()

            val mag1 = sqrt(v1x * v1x + v1y * v1y + v1z * v1z)
            val mag2 = sqrt(v2x * v2x + v2y * v2y + v2z * v2z)
            if (mag1 == 0.0 || mag2 == 0.0) return 180.0

            val dot = v1x * v2x + v1y * v2y + v1z * v2z
            val cosTheta = (dot / (mag1 * mag2)).coerceIn(-1.0, 1.0)
            return Math.toDegrees(acos(cosTheta))
        }
    }
}
