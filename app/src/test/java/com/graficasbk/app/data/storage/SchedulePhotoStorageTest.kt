package com.graficasbk.app.data.storage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SchedulePhotoStorageTest {

    @Test
    fun buildPhotoFileName_includesIsoDateAndTimestamp() {
        val fileName = SchedulePhotoStorage.buildPhotoFileName(
            date = LocalDate.of(2026, 12, 2),
            timestampMillis = 1733100000000L
        )
        assertEquals("grafica_2026-12-02_1733100000000.jpg", fileName)
    }

    @Test
    fun computeSubsampleFactor_returnsExpectedPowersOfTwo() {
        assertEquals(1, SchedulePhotoStorage.computeSubsampleFactor(1600, 1200, 2000))
        assertEquals(2, SchedulePhotoStorage.computeSubsampleFactor(4000, 3000, 2000))
        assertEquals(4, SchedulePhotoStorage.computeSubsampleFactor(8200, 6000, 2000))
    }

    @Test
    fun computeScaledDimensions_keepsAspectRatioAndNeverUpscales() {
        // Más chica que el límite: se mantiene igual
        assertEquals(1200 to 900, SchedulePhotoStorage.computeScaledDimensions(1200, 900, 2000))

        // Horizontal grande: lado mayor = 2000
        assertEquals(2000 to 1500, SchedulePhotoStorage.computeScaledDimensions(4000, 3000, 2000))

        // Vertical grande: lado mayor = 2000
        assertEquals(1000 to 2000, SchedulePhotoStorage.computeScaledDimensions(1500, 3000, 2000))
    }
}