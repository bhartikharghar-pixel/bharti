package com.bharti.shopcam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector

/**
 * Phone par hi chalne wali AI - tasveer me aadmi dhoondhti hai.
 * Internet nahi lagta, koi tasveer bahar nahi jaati.
 */
object Vision {
    private var det: ObjectDetector? = null
    @Volatile var ready = false
    @Volatile var lastErr = ""

    fun init(c: Context) {
        if (det != null) return
        try {
            val base = BaseOptions.builder().setModelAssetPath("person.tflite").build()
            det = ObjectDetector.createFromOptions(
                c,
                ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(base)
                    .setRunningMode(RunningMode.IMAGE)
                    .setScoreThreshold(0.45f)
                    .setMaxResults(10)
                    .setCategoryAllowlist(listOf("person"))
                    .build()
            )
            ready = true
        } catch (e: Exception) {
            lastErr = e.message ?: "model nahi khula"
            Log.e("Vision", "model", e)
        }
    }

    fun close() { try { det?.close() } catch (e: Exception) {}; det = null; ready = false }

    /** Tasveer me jitne aadmi dikhe, unke dabbe (0..1 ke paimane par) */
    fun people(bmp: Bitmap): List<RectF> {
        val d = det ?: return emptyList()
        return try {
            val r = d.detect(BitmapImageBuilder(bmp).build())
            val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
            r.detections().mapNotNull { det ->
                val b = det.boundingBox()
                RectF(b.left / w, b.top / h, b.right / w, b.bottom / h)
            }
        } catch (e: Exception) {
            lastErr = e.message ?: ""
            emptyList()
        }
    }
}
