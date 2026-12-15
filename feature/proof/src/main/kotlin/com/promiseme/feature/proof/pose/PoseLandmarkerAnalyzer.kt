package com.promiseme.feature.proof.pose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.promiseme.core.domain.pose.PoseFrame
import com.promiseme.core.domain.pose.PoseLandmarkPoint
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Zero-video on-device CameraX ImageAnalysis.Analyzer backed by MediaPipe PoseLandmarker.
 *
 * ANR-safe design:
 * - Constructor does ZERO heavy work on the Main Thread.
 * - PoseLandmarker model loading & delegate init happen lazily on the CameraX background executor.
 * - On Android 9 (API 28) and below, uses CPU delegate directly to avoid slow legacy GPU shader stalls.
 * - close() releases native resources on the same background executor so the UI thread never blocks.
 * - Every ImageProxy and temporary Bitmap is closed/recycled immediately in volatile memory.
 */
class PoseLandmarkerAnalyzer(
    context: Context,
    private val onPoseFrame: (PoseFrame) -> Unit,
    private val onNoPoseDetected: () -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val appContext = context.applicationContext
    @Volatile private var landmarker: PoseLandmarker? = null
    @Volatile private var initAttempted: Boolean = false
    @Volatile var isUsingCpuFallback: Boolean = true
        private set
    private var lastProcessedElapsedMs: Long = 0L
    private val isClosed = AtomicBoolean(false)

    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed.get()) {
            imageProxy.close()
            return
        }

        // Lazy-initialize MediaPipe strictly on this background analyzer thread (never Main Thread)
        if (!initAttempted) {
            initAttempted = true
            val (instance, cpuFallback) = createLandmarkerWithFallback(appContext)
            if (isClosed.get()) {
                runCatching { instance?.close() }
                imageProxy.close()
                return
            }
            landmarker = instance
            isUsingCpuFallback = cpuFallback
            if (instance == null) {
                onError("Could not initialize on-device pose engine.")
                imageProxy.close()
                return
            }
        }

        val activeLandmarker = landmarker
        if (activeLandmarker == null) {
            imageProxy.close()
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val minInterval = if (isUsingCpuFallback) CPU_THROTTLE_INTERVAL_MS else GPU_THROTTLE_INTERVAL_MS
        if (nowElapsed - lastProcessedElapsedMs < minInterval) {
            imageProxy.close()
            return
        }
        lastProcessedElapsedMs = nowElapsed

        var rawBitmap: Bitmap? = null
        var rotatedBitmap: Bitmap? = null
        try {
            rawBitmap = imageProxy.toBitmap()
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees
            val targetBitmap = if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                rotatedBitmap = Bitmap.createBitmap(
                    rawBitmap,
                    0,
                    0,
                    rawBitmap.width,
                    rawBitmap.height,
                    matrix,
                    true
                )
                rotatedBitmap
            } else {
                rawBitmap
            }

            val mpImage = BitmapImageBuilder(targetBitmap).build()
            val result = activeLandmarker.detectForVideo(mpImage, nowElapsed)
            val landmarks = result.landmarks().firstOrNull()
            if (landmarks == null || landmarks.size <= RIGHT_ANKLE_INDEX) {
                onNoPoseDetected()
            } else {
                onPoseFrame(landmarks.toPoseFrame())
            }
        } catch (t: Throwable) {
            onError(t.message ?: "Pose detection error")
        } finally {
            rotatedBitmap?.recycle()
            rawBitmap?.recycle()
            imageProxy.close()
        }
    }

    /**
     * Releases native MediaPipe resources asynchronously on [executor] so the Main Thread
     * never stalls waiting for an in-flight frame to finish.
     */
    fun closeAsync(executor: ExecutorService) {
        if (isClosed.compareAndSet(false, true)) {
            runCatching {
                executor.execute {
                    runCatching { landmarker?.close() }
                    landmarker = null
                    executor.shutdown()
                }
            }.onFailure {
                executor.shutdown()
            }
        }
    }

    private fun createLandmarkerWithFallback(context: Context): Pair<PoseLandmarker?, Boolean> {
        // Legacy Android 9 GPUs (e.g. Adreno 530) can stall for 4-6s compiling TFLite GPU shaders;
        // go straight to CPU delegate on API <= 28 for instant startup and ANR-free stability.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val gpuResult = runCatching {
                buildLandmarker(context, Delegate.GPU)
            }.getOrNull()
            if (gpuResult != null) {
                return gpuResult to false
            }
        }

        val cpuResult = runCatching {
            buildLandmarker(context, Delegate.CPU)
        }.getOrNull()
        return cpuResult to true
    }

    private fun buildLandmarker(context: Context, delegate: Delegate): PoseLandmarker {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(MODEL_ASSET_PATH)
            .setDelegate(delegate)
            .build()
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.VIDEO)
            .setNumPoses(1)
            .setMinPoseDetectionConfidence(0.4f)
            .setMinPosePresenceConfidence(0.4f)
            .setMinTrackingConfidence(0.4f)
            .build()
        return PoseLandmarker.createFromOptions(context, options)
    }

    private fun List<NormalizedLandmark>.toPoseFrame(): PoseFrame {
        fun pt(index: Int): PoseLandmarkPoint {
            val lm = this[index]
            return PoseLandmarkPoint(
                x = lm.x(),
                y = lm.y(),
                z = lm.z(),
                visibility = lm.visibility().orElse(1f)
            )
        }
        return PoseFrame(
            leftShoulder = pt(LEFT_SHOULDER_INDEX),
            rightShoulder = pt(RIGHT_SHOULDER_INDEX),
            leftElbow = pt(LEFT_ELBOW_INDEX),
            rightElbow = pt(RIGHT_ELBOW_INDEX),
            leftWrist = pt(LEFT_WRIST_INDEX),
            rightWrist = pt(RIGHT_WRIST_INDEX),
            leftHip = pt(LEFT_HIP_INDEX),
            rightHip = pt(RIGHT_HIP_INDEX),
            leftKnee = pt(LEFT_KNEE_INDEX),
            rightKnee = pt(RIGHT_KNEE_INDEX),
            leftAnkle = pt(LEFT_ANKLE_INDEX),
            rightAnkle = pt(RIGHT_ANKLE_INDEX)
        )
    }

    companion object {
        const val MODEL_ASSET_PATH = "pose_landmarker_lite.task"
        const val CPU_THROTTLE_INTERVAL_MS = 85L // ~11.8 FPS on CPU fallback
        const val GPU_THROTTLE_INTERVAL_MS = 33L // ~30 FPS on GPU

        // BlazePose 33-landmark indices
        private const val LEFT_SHOULDER_INDEX = 11
        private const val RIGHT_SHOULDER_INDEX = 12
        private const val LEFT_ELBOW_INDEX = 13
        private const val RIGHT_ELBOW_INDEX = 14
        private const val LEFT_WRIST_INDEX = 15
        private const val RIGHT_WRIST_INDEX = 16
        private const val LEFT_HIP_INDEX = 23
        private const val RIGHT_HIP_INDEX = 24
        private const val LEFT_KNEE_INDEX = 25
        private const val RIGHT_KNEE_INDEX = 26
        private const val LEFT_ANKLE_INDEX = 27
        private const val RIGHT_ANKLE_INDEX = 28
    }
}
