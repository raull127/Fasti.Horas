package com.graficasbk.app.data.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.graficasbk.app.domain.ocr.OcrTextLine
import com.graficasbk.app.domain.ocr.ScheduleImageRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MlKitScheduleRecognizer : ScheduleImageRecognizer {

    private val client by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeLines(imageFile: File): List<OcrTextLine> =
        withContext(Dispatchers.IO) {
            require(imageFile.exists() && imageFile.length() > 0L) {
                "No se encontró la imagen para analizar."
            }

            val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
                ?: throw IllegalStateException("No se pudo leer la imagen para OCR.")

            val ocrBitmap = if (bitmap.width in 1 until MIN_OCR_WIDTH_PX) {
                Bitmap.createScaledBitmap(bitmap, bitmap.width * 2, bitmap.height * 2, true)
            } else {
                bitmap
            }

            try {
                val inputImage = InputImage.fromBitmap(ocrBitmap, 0)
                val visionText = suspendCancellableCoroutine { continuation ->
                    client.process(inputImage)
                        .addOnSuccessListener { result ->
                            if (continuation.isActive) {
                                continuation.resume(result)
                            }
                        }
                        .addOnFailureListener { error ->
                            if (continuation.isActive) {
                                continuation.resumeWithException(error)
                            }
                        }
                }

                buildList {
                    for (block in visionText.textBlocks) {
                        for (line in block.lines) {
                            val cleanText = line.text.trim()
                            if (cleanText.isEmpty()) continue
                            val box = line.boundingBox
                            add(
                                OcrTextLine(
                                    text = cleanText,
                                    left = box?.left ?: 0,
                                    top = box?.top ?: 0,
                                    right = box?.right ?: 0,
                                    bottom = box?.bottom ?: 0
                                )
                            )
                        }
                    }
                }
            } finally {
                if (ocrBitmap !== bitmap) {
                    ocrBitmap.recycle()
                }
                bitmap.recycle()
            }
        }

    companion object {
        private const val MIN_OCR_WIDTH_PX = 1200
    }
}