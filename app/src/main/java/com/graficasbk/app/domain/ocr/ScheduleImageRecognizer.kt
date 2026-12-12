package com.graficasbk.app.domain.ocr

import java.io.File

interface ScheduleImageRecognizer {
    suspend fun recognizeLines(imageFile: File): List<OcrTextLine>
}