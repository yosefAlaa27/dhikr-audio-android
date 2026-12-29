package com.dhikr.audio

import com.dhikr.audio.data.DhikrSelector
import com.dhikr.audio.data.SelectionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DhikrSelectorTest {

    @Test
    fun clampIntervalMinutes_enforcesBounds() {
        assertEquals(1, DhikrSelector.clampIntervalMinutes(0))
        assertEquals(1, DhikrSelector.clampIntervalMinutes(-25))
        assertEquals(15, DhikrSelector.clampIntervalMinutes(15))
        assertEquals(1440, DhikrSelector.clampIntervalMinutes(9999))
    }

    @Test
    fun pickNextId_sequentialCyclesInOrder() {
        val ids = listOf("astaghfirullah", "allahu_akbar", "salawat")

        val (first, idx1) = DhikrSelector.pickNextId(ids, -1, SelectionMode.SEQUENTIAL)
        assertEquals("astaghfirullah", first)
        assertEquals(0, idx1)

        val (second, idx2) = DhikrSelector.pickNextId(ids, idx1, SelectionMode.SEQUENTIAL)
        assertEquals("allahu_akbar", second)
        assertEquals(1, idx2)

        val (third, idx3) = DhikrSelector.pickNextId(ids, idx2, SelectionMode.SEQUENTIAL)
        assertEquals("salawat", third)
        assertEquals(2, idx3)

        val (wrapped, idx4) = DhikrSelector.pickNextId(ids, idx3, SelectionMode.SEQUENTIAL)
        assertEquals("astaghfirullah", wrapped)
        assertEquals(0, idx4)
    }

    @Test
    fun pickNextId_randomAvoidsImmediateRepeatWhenMultipleSelected() {
        val ids = listOf("astaghfirullah", "allahu_akbar", "salawat")
        val (chosen, idx) = DhikrSelector.pickNextId(
            orderedIds = ids,
            lastIndex = 1,
            mode = SelectionMode.RANDOM,
            randomInt = { 1 } // force collision with lastIndex
        )
        assertNotEquals("allahu_akbar", chosen)
        assertEquals(2, idx)
    }

    @Test
    fun pickNextId_singleItemAlwaysReturnsSameItem() {
        val ids = listOf("astaghfirullah")
        val (chosen, idx) = DhikrSelector.pickNextId(ids, 0, SelectionMode.RANDOM)
        assertEquals("astaghfirullah", chosen)
        assertEquals(0, idx)
    }

    @Test
    fun formatIntervalArabic_formatsMinutesAndHoursNaturally() {
        assertEquals("كل دقيقة", DhikrSelector.formatIntervalArabic(1))
        assertEquals("كل دقيقتين", DhikrSelector.formatIntervalArabic(2))
        assertEquals("كل 5 دقائق", DhikrSelector.formatIntervalArabic(5))
        assertEquals("كل 15 دقيقة", DhikrSelector.formatIntervalArabic(15))
        assertEquals("كل ساعة", DhikrSelector.formatIntervalArabic(60))
        assertEquals("كل ساعتين", DhikrSelector.formatIntervalArabic(120))
        assertEquals("كل 3 ساعات", DhikrSelector.formatIntervalArabic(180))
        assertEquals("كل ساعة و 30 دقيقة", DhikrSelector.formatIntervalArabic(90))
    }
}
