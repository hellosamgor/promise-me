package com.promiseme.core.domain.pose

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PoseRepStateMachineTest {

    @Test
    fun `counts 15 valid push-ups using side-view best-visibility chain`() {
        val machine = PoseRepStateMachine(PoseExerciseType.PUSH_UP, targetReps = 15)

        // Left side occluded (visibility 0.1f), right side clearly visible (0.95f)
        val upFrame = buildPushUpFrame(elbowBent = false, hipSag = false, leftVis = 0.1f, rightVis = 0.95f)
        val downFrame = buildPushUpFrame(elbowBent = true, hipSag = false, leftVis = 0.1f, rightVis = 0.95f)

        var state = machine.evaluateFrame(upFrame)
        state = machine.evaluateFrame(upFrame)
        assertEquals(RepPhase.UP, state.phase)

        repeat(15) { expectedIdx ->
            // 2 consecutive DOWN frames
            machine.evaluateFrame(downFrame)
            state = machine.evaluateFrame(downFrame)
            assertEquals(RepPhase.DOWN, state.phase)

            // 2 consecutive UP frames
            machine.evaluateFrame(upFrame)
            state = machine.evaluateFrame(upFrame)
            assertEquals(expectedIdx + 1, state.repCount)
            assertTrue(state.repJustCompleted)
        }

        assertTrue(state.isCompleted)
        assertEquals(15, state.repCount)
    }

    @Test
    fun `debounce ignores single-frame jitter spikes and prevents double counting`() {
        val machine = PoseRepStateMachine(PoseExerciseType.PUSH_UP)
        val upFrame = buildPushUpFrame(elbowBent = false, hipSag = false)
        val downFrame = buildPushUpFrame(elbowBent = true, hipSag = false)

        // Establish UP
        machine.evaluateFrame(upFrame)
        machine.evaluateFrame(upFrame)

        // Single-frame DOWN jitter followed by UP should NOT count a rep
        machine.evaluateFrame(downFrame)
        machine.evaluateFrame(upFrame)
        val state = machine.evaluateFrame(upFrame)

        assertEquals(0, state.repCount)
        assertFalse(state.repJustCompleted)
    }

    @Test
    fun `anti-cheat rejects push-up rep when hip sag breaks torso alignment`() {
        val machine = PoseRepStateMachine(PoseExerciseType.PUSH_UP)
        val upAligned = buildPushUpFrame(elbowBent = false, hipSag = false)
        val downSagged = buildPushUpFrame(elbowBent = true, hipSag = true)

        machine.evaluateFrame(upAligned)
        machine.evaluateFrame(upAligned)

        machine.evaluateFrame(downSagged)
        val downState = machine.evaluateFrame(downSagged)
        assertNotNull(downState.formFeedback)

        machine.evaluateFrame(upAligned)
        val upState = machine.evaluateFrame(upAligned)

        assertEquals(0, upState.repCount)
        assertFalse(upState.repJustCompleted)
    }

    @Test
    fun `counts push-up even when ankles are out of camera frame`() {
        val machine = PoseRepStateMachine(PoseExerciseType.PUSH_UP, targetReps = 1)
        val baseUp = buildPushUpFrame(elbowBent = false, hipSag = false)
        val baseDown = buildPushUpFrame(elbowBent = true, hipSag = false)
        val upNoAnkles = baseUp.copy(
            leftAnkle = baseUp.leftAnkle.copy(visibility = 0.1f),
            rightAnkle = baseUp.rightAnkle.copy(visibility = 0.1f)
        )
        val downNoAnkles = baseDown.copy(
            leftAnkle = baseDown.leftAnkle.copy(visibility = 0.1f),
            rightAnkle = baseDown.rightAnkle.copy(visibility = 0.1f)
        )

        machine.evaluateFrame(upNoAnkles)
        machine.evaluateFrame(upNoAnkles)
        machine.evaluateFrame(downNoAnkles)
        machine.evaluateFrame(downNoAnkles)
        machine.evaluateFrame(upNoAnkles)
        val result = machine.evaluateFrame(upNoAnkles)

        assertEquals(1, result.repCount)
        assertTrue(result.repJustCompleted)
    }

    @Test
    fun `counts front-facing squat via vertical hip drop even when ankles are cropped`() {
        val machine = PoseRepStateMachine(PoseExerciseType.SQUAT, targetReps = 1)
        val standing = PoseFrame(
            leftShoulder = PoseLandmarkPoint(0.4f, 0.25f, 0f, 0.9f),
            rightShoulder = PoseLandmarkPoint(0.6f, 0.25f, 0f, 0.9f),
            leftElbow = PoseLandmarkPoint(0.35f, 0.4f, 0f, 0.8f),
            rightElbow = PoseLandmarkPoint(0.65f, 0.4f, 0f, 0.8f),
            leftWrist = PoseLandmarkPoint(0.35f, 0.55f, 0f, 0.8f),
            rightWrist = PoseLandmarkPoint(0.65f, 0.55f, 0f, 0.8f),
            leftHip = PoseLandmarkPoint(0.42f, 0.55f, 0f, 0.9f),
            rightHip = PoseLandmarkPoint(0.58f, 0.55f, 0f, 0.9f),
            leftKnee = PoseLandmarkPoint(0.42f, 0.78f, 0f, 0.6f),
            rightKnee = PoseLandmarkPoint(0.58f, 0.78f, 0f, 0.6f),
            leftAnkle = PoseLandmarkPoint(0.42f, 0.98f, 0f, 0.1f), // cropped out
            rightAnkle = PoseLandmarkPoint(0.58f, 0.98f, 0f, 0.1f)
        )
        // Hips drop by +0.10 (> 18% of 0.30 torso height = 0.054)
        val squatting = standing.copy(
            leftShoulder = standing.leftShoulder.copy(y = 0.35f),
            rightShoulder = standing.rightShoulder.copy(y = 0.35f),
            leftHip = standing.leftHip.copy(y = 0.65f),
            rightHip = standing.rightHip.copy(y = 0.65f)
        )

        machine.evaluateFrame(standing)
        machine.evaluateFrame(standing)
        machine.evaluateFrame(squatting)
        machine.evaluateFrame(squatting)
        machine.evaluateFrame(standing)
        val result = machine.evaluateFrame(standing)

        assertEquals(1, result.repCount)
        assertTrue(result.repJustCompleted)
        assertEquals("Front", result.detectedSide)
    }

    @Test
    fun `counts front-facing jumping jacks when wrists rise overhead and return down`() {
        val machine = PoseRepStateMachine(PoseExerciseType.JUMPING_JACK, targetReps = 3)
        val armsDown = PoseFrame(
            leftShoulder = PoseLandmarkPoint(0.4f, 0.35f, 0f, 0.9f),
            rightShoulder = PoseLandmarkPoint(0.6f, 0.35f, 0f, 0.9f),
            leftElbow = PoseLandmarkPoint(0.35f, 0.48f, 0f, 0.9f),
            rightElbow = PoseLandmarkPoint(0.65f, 0.48f, 0f, 0.9f),
            leftWrist = PoseLandmarkPoint(0.35f, 0.58f, 0f, 0.9f),
            rightWrist = PoseLandmarkPoint(0.65f, 0.58f, 0f, 0.9f),
            leftHip = PoseLandmarkPoint(0.42f, 0.65f, 0f, 0.8f),
            rightHip = PoseLandmarkPoint(0.58f, 0.65f, 0f, 0.8f),
            leftKnee = PoseLandmarkPoint(0.42f, 0.82f, 0f, 0.5f),
            rightKnee = PoseLandmarkPoint(0.58f, 0.82f, 0f, 0.5f),
            leftAnkle = PoseLandmarkPoint(0.42f, 0.95f, 0f, 0.2f),
            rightAnkle = PoseLandmarkPoint(0.58f, 0.95f, 0f, 0.2f)
        )
        val armsUp = armsDown.copy(
            leftWrist = PoseLandmarkPoint(0.42f, 0.15f, 0f, 0.9f),
            rightWrist = PoseLandmarkPoint(0.58f, 0.15f, 0f, 0.9f)
        )

        machine.evaluateFrame(armsDown)
        machine.evaluateFrame(armsDown)

        repeat(3) { idx ->
            machine.evaluateFrame(armsUp)
            machine.evaluateFrame(armsUp)
            machine.evaluateFrame(armsDown)
            val state = machine.evaluateFrame(armsDown)
            assertEquals(idx + 1, state.repCount)
            assertTrue(state.repJustCompleted)
        }
    }

    @Test
    fun `recalibrates baseline after user steps away and repositions lower in frame`() {
        val machine = PoseRepStateMachine(PoseExerciseType.SQUAT, targetReps = 1)
        val highStanding = PoseFrame(
            leftShoulder = PoseLandmarkPoint(0.4f, 0.15f, 0f, 0.9f),
            rightShoulder = PoseLandmarkPoint(0.6f, 0.15f, 0f, 0.9f),
            leftElbow = PoseLandmarkPoint(0.35f, 0.25f, 0f, 0.8f),
            rightElbow = PoseLandmarkPoint(0.65f, 0.25f, 0f, 0.8f),
            leftWrist = PoseLandmarkPoint(0.35f, 0.35f, 0f, 0.8f),
            rightWrist = PoseLandmarkPoint(0.65f, 0.35f, 0f, 0.8f),
            leftHip = PoseLandmarkPoint(0.42f, 0.40f, 0f, 0.9f),
            rightHip = PoseLandmarkPoint(0.58f, 0.40f, 0f, 0.9f),
            leftKnee = PoseLandmarkPoint(0.42f, 0.65f, 0f, 0.6f),
            rightKnee = PoseLandmarkPoint(0.58f, 0.65f, 0f, 0.6f),
            leftAnkle = PoseLandmarkPoint(0.42f, 0.90f, 0f, 0.1f),
            rightAnkle = PoseLandmarkPoint(0.58f, 0.90f, 0f, 0.1f)
        )
        // User briefly disappears / repositions
        val searching = highStanding.copy(
            leftHip = highStanding.leftHip.copy(visibility = 0.05f),
            rightHip = highStanding.rightHip.copy(visibility = 0.05f)
        )
        // Now standing lower in frame (hip.y = 0.60 instead of 0.40)
        val lowerStanding = highStanding.copy(
            leftShoulder = highStanding.leftShoulder.copy(y = 0.35f),
            rightShoulder = highStanding.rightShoulder.copy(y = 0.35f),
            leftHip = highStanding.leftHip.copy(y = 0.60f),
            rightHip = highStanding.rightHip.copy(y = 0.60f)
        )
        val lowerSquatting = lowerStanding.copy(
            leftShoulder = lowerStanding.leftShoulder.copy(y = 0.45f),
            rightShoulder = lowerStanding.rightShoulder.copy(y = 0.45f),
            leftHip = lowerStanding.leftHip.copy(y = 0.72f),
            rightHip = lowerStanding.rightHip.copy(y = 0.72f)
        )

        machine.evaluateFrame(highStanding)
        machine.evaluateFrame(searching)
        machine.evaluateFrame(lowerStanding)
        machine.evaluateFrame(lowerStanding)
        machine.evaluateFrame(lowerSquatting)
        machine.evaluateFrame(lowerSquatting)
        machine.evaluateFrame(lowerStanding)
        val result = machine.evaluateFrame(lowerStanding)

        assertEquals(1, result.repCount)
        assertTrue(result.repJustCompleted)
    }

    @Test
    fun `counts valid bodyweight squats with 2-frame debounce`() {
        val machine = PoseRepStateMachine(PoseExerciseType.SQUAT, targetReps = 3)
        val standing = buildSquatFrame(bent = false, leftVis = 0.9f, rightVis = 0.2f)
        val squatting = buildSquatFrame(bent = true, leftVis = 0.9f, rightVis = 0.2f)

        machine.evaluateFrame(standing)
        machine.evaluateFrame(standing)

        repeat(3) { idx ->
            machine.evaluateFrame(squatting)
            machine.evaluateFrame(squatting)
            machine.evaluateFrame(standing)
            val result = machine.evaluateFrame(standing)
            assertEquals(idx + 1, result.repCount)
        }
    }

    private fun buildPushUpFrame(
        elbowBent: Boolean,
        hipSag: Boolean,
        leftVis: Float = 0.95f,
        rightVis: Float = 0.95f
    ): PoseFrame {
        // Straight arm (180°): shoulder(0,0) -> elbow(0,1) -> wrist(0,2)
        // Bent arm (~75°): shoulder(0,0) -> elbow(0,1) -> wrist(1.0, 0.7)
        val shoulder = PoseLandmarkPoint(0f, 0f, 0f, 1f)
        val elbow = PoseLandmarkPoint(0f, 1f, 0f, 1f)
        val wrist = if (elbowBent) {
            PoseLandmarkPoint(1.0f, 0.7f, 0f, 1f)
        } else {
            PoseLandmarkPoint(0f, 2f, 0f, 1f)
        }
        // Aligned torso (180°): shoulder(0,0) -> hip(-1,0) -> ankle(-2,0)
        // Sagged hip (~126°): hip drops to (-1, 0.5)
        val hip = if (hipSag) {
            PoseLandmarkPoint(-1f, 0.5f, 0f, 1f)
        } else {
            PoseLandmarkPoint(-1f, 0f, 0f, 1f)
        }
        val knee = PoseLandmarkPoint(-1.5f, 0f, 0f, 1f)
        val ankle = PoseLandmarkPoint(-2f, 0f, 0f, 1f)

        return PoseFrame(
            leftShoulder = shoulder.copy(visibility = leftVis),
            rightShoulder = shoulder.copy(visibility = rightVis),
            leftElbow = elbow.copy(visibility = leftVis),
            rightElbow = elbow.copy(visibility = rightVis),
            leftWrist = wrist.copy(visibility = leftVis),
            rightWrist = wrist.copy(visibility = rightVis),
            leftHip = hip.copy(visibility = leftVis),
            rightHip = hip.copy(visibility = rightVis),
            leftKnee = knee.copy(visibility = leftVis),
            rightKnee = knee.copy(visibility = rightVis),
            leftAnkle = ankle.copy(visibility = leftVis),
            rightAnkle = ankle.copy(visibility = rightVis)
        )
    }

    private fun buildSquatFrame(
        bent: Boolean,
        leftVis: Float = 0.95f,
        rightVis: Float = 0.95f
    ): PoseFrame {
        val shoulder = PoseLandmarkPoint(0f, -1f, 0f, 1f)
        val elbow = PoseLandmarkPoint(0f, -0.5f, 0f, 1f)
        val wrist = PoseLandmarkPoint(0f, 0f, 0f, 1f)
        val hip = PoseLandmarkPoint(0f, 0f, 0f, 1f)
        // Standing (180°): hip(0,0) -> knee(0,1) -> ankle(0,2)
        // Squatting (~80°): hip(0,0) -> knee(1, 0.2) -> ankle(0.8, 1.2)
        val knee = if (bent) PoseLandmarkPoint(1f, 0.2f, 0f, 1f) else PoseLandmarkPoint(0f, 1f, 0f, 1f)
        val ankle = if (bent) PoseLandmarkPoint(0.8f, 1.2f, 0f, 1f) else PoseLandmarkPoint(0f, 2f, 0f, 1f)

        return PoseFrame(
            leftShoulder = shoulder.copy(visibility = leftVis),
            rightShoulder = shoulder.copy(visibility = rightVis),
            leftElbow = elbow.copy(visibility = leftVis),
            rightElbow = elbow.copy(visibility = rightVis),
            leftWrist = wrist.copy(visibility = leftVis),
            rightWrist = wrist.copy(visibility = rightVis),
            leftHip = hip.copy(visibility = leftVis),
            rightHip = hip.copy(visibility = rightVis),
            leftKnee = knee.copy(visibility = leftVis),
            rightKnee = knee.copy(visibility = rightVis),
            leftAnkle = ankle.copy(visibility = leftVis),
            rightAnkle = ankle.copy(visibility = rightVis)
        )
    }
}
