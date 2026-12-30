package com.dhikr.audio

import com.dhikr.audio.audio.PlaybackSpeed
import com.dhikr.audio.data.AdhkarCategory
import com.dhikr.audio.data.DhikrItem
import com.dhikr.audio.data.DhikrSelector
import com.dhikr.audio.data.HisnAdhkarData
import com.dhikr.audio.data.SelectionMode
import com.dhikr.audio.overlay.FloatingTasbihMath
import com.dhikr.audio.prayer.AsrMadhab
import com.dhikr.audio.prayer.CalculationMethod
import com.dhikr.audio.prayer.HijriDateHelper
import com.dhikr.audio.prayer.PrayerTimesCalculator
import com.dhikr.audio.prayer.PrayerType
import com.dhikr.audio.voice.DhikrVoiceMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class DhikrSelectorTest {

    private val sampleItems = listOf(
        DhikrItem("astaghfirullah", "أستغفر الله وأتوب إليه", "الاستغفار"),
        DhikrItem("allahu_akbar", "الله أكبر", "التكبير"),
        DhikrItem("salawat", "اللهم صلِّ وسلم على نبينا محمد", "الصلاة على النبي"),
        DhikrItem("subhanallah", "سبحان الله", "التسبيح"),
        DhikrItem("alhamdulillah", "الحمد لله", "التحميد"),
        DhikrItem("la_ilaha_illa_allah", "لا إله إلا الله", "التهليل"),
        DhikrItem("subhanallah_wabihamdihi", "سبحان الله وبحمده، سبحان الله العظيم", "كلمتان"),
        DhikrItem("subhanallah_short", "سبحان الله وبحمده", "التسبيح والتحميد"),
        DhikrItem("hawqala", "لا حول ولا قوة إلا بالله", "الحوقلة"),
        DhikrItem("baqiyat", "سبحان الله، والحمد لله، ولا إله إلا الله، والله أكبر، ولا حول ولا قوة إلا بالله", "الباقيات"),
        DhikrItem("la_ilaha_illa_anta", "لا إله إلا أنت سبحانك إني كنت من الظالمين", "دعاء يونس"),
        DhikrItem("hasbunallah", "حسبنا الله ونعم الوكيل", "التوكل"),
        DhikrItem("la_sahl", "اللهم لا سهل إلا ما جعلته سهلاً، وأنت تجعل الحزن إذا شئت سهلاً", "تيسير"),
        DhikrItem("ikfini_halalik", "اللهم اكفني بحلالك عن حرامك، وأغنني بفضلك عمن سواك", "قضاء الدين"),
        DhikrItem("ighfirli_warhamni", "اللهم اغفر لي، وارحمني، واهدني، وعافني، وارزقني", "الدعاء الجامع"),
        DhikrItem("sayyid_istighfar", "سيد الاستغفار: اللهم أنت ربي لا إله إلا أنت، خلقتني وأنا عبدك…", "سيد الاستغفار"),
        DhikrItem(
            id = "custom_1",
            title = "اللهم اشفني وعافني وارزقني",
            subtitle = "دعاء مخصص",
            rawResId = null,
            customFilePath = "/tmp/custom.m4a"
        )
    )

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
            randomInt = { 1 }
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

    @Test
    fun floatingTasbih_incrementCapsAt9999AndUsesEnglishDigits() {
        val prevLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            assertEquals(1, FloatingTasbihMath.increment(0))
            assertEquals(9999, FloatingTasbihMath.increment(9998))
            assertEquals(9999, FloatingTasbihMath.increment(9999))
            assertEquals("0", FloatingTasbihMath.formatEnglishCount(-5))
            assertEquals("42", FloatingTasbihMath.formatEnglishCount(42))
            assertEquals("9999", FloatingTasbihMath.formatEnglishCount(15000))
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun floatingTasbih_diameterOpacityAndWallDocking() {
        assertEquals(30, FloatingTasbihMath.clampDiameterDp(10))
        assertEquals(44, FloatingTasbihMath.clampDiameterDp(44))
        assertEquals(68, FloatingTasbihMath.clampDiameterDp(200))

        assertEquals(25, FloatingTasbihMath.clampOpacityPercent(5))
        assertEquals(55, FloatingTasbihMath.clampOpacityPercent(55))
        assertEquals(90, FloatingTasbihMath.clampOpacityPercent(100))

        assertTrue(
            FloatingTasbihMath.textSizeSpFor(32, 9999) < FloatingTasbihMath.textSizeSpFor(32, 5)
        )

        assertEquals(
            FloatingTasbihMath.DockSide.LEFT,
            FloatingTasbihMath.detectWallDock(xPx = 8, bubbleWidthPx = 120, screenWidthPx = 1080, thresholdPx = 30)
        )
        assertEquals(
            FloatingTasbihMath.DockSide.RIGHT,
            FloatingTasbihMath.detectWallDock(xPx = 940, bubbleWidthPx = 120, screenWidthPx = 1080, thresholdPx = 30)
        )
        assertEquals(
            FloatingTasbihMath.DockSide.NONE,
            FloatingTasbihMath.detectWallDock(xPx = 450, bubbleWidthPx = 120, screenWidthPx = 1080, thresholdPx = 30)
        )
    }

    @Test
    fun playbackSpeed_clampsSnapsAndFormatsFrom1xTo2x() {
        assertEquals(1.0f, PlaybackSpeed.clamp(0.2f), 0.001f)
        assertEquals(1.25f, PlaybackSpeed.clamp(1.25f), 0.001f)
        assertEquals(2.0f, PlaybackSpeed.clamp(3.5f), 0.001f)

        assertEquals(1.25f, PlaybackSpeed.snapToNearestPreset(1.22f), 0.001f)
        assertEquals(1.75f, PlaybackSpeed.snapToNearestPreset(1.78f), 0.001f)

        assertEquals("1x", PlaybackSpeed.formatLabel(1.0f))
        assertEquals("1.25x", PlaybackSpeed.formatLabel(1.25f))
        assertEquals("1.5x", PlaybackSpeed.formatLabel(1.5f))
        assertEquals("1.75x", PlaybackSpeed.formatLabel(1.75f))
        assertEquals("2x", PlaybackSpeed.formatLabel(2.0f))

        assertEquals(1.25f, PlaybackSpeed.nextPreset(1.0f), 0.001f)
        assertEquals(1.0f, PlaybackSpeed.nextPreset(2.0f), 0.001f)
    }

    @Test
    fun voiceMatcher_recognizesNormalizedArabicAndMultipleRepetitions() {
        val repeated = DhikrVoiceMatcher.matchText("سبحان الله سبحان الله سبحان الله", sampleItems)
        assertEquals(1, repeated.size)
        assertEquals("subhanallah", repeated[0].dhikrId)
        assertEquals(3, repeated[0].count)

        val collapsedAsr = DhikrVoiceMatcher.matchText("الحمدلله استغفرالله", sampleItems)
        assertEquals(2, collapsedAsr.size)
        assertTrue(collapsedAsr.any { it.dhikrId == "alhamdulillah" && it.count == 1 })
        assertTrue(collapsedAsr.any { it.dhikrId == "astaghfirullah" && it.count == 1 })

        val salawat = DhikrVoiceMatcher.matchText("اللهم صلي وسلم على سيدنا محمد", sampleItems)
        assertEquals(1, salawat.size)
        assertEquals("salawat", salawat[0].dhikrId)
    }

    @Test
    fun voiceMatcher_prefersLongerSpecificPhraseWithoutDoubleCounting() {
        val longSubhan = DhikrVoiceMatcher.matchText(
            "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ سُبْحَانَ اللَّهِ الْعَظِيمِ",
            sampleItems
        )
        assertEquals(1, longSubhan.size)
        assertEquals("subhanallah_wabihamdihi", longSubhan[0].dhikrId)
        assertEquals(1, longSubhan[0].count)

        val baqiyat = DhikrVoiceMatcher.matchText(
            "سبحان الله والحمد لله ولا إله إلا الله والله أكبر ولا حول ولا قوة إلا بالله",
            sampleItems
        )
        assertEquals(1, baqiyat.size)
        assertEquals("baqiyat", baqiyat[0].dhikrId)
    }

    @Test
    fun voiceMatcher_recognizesUserCustomDhikrAndHypotheses() {
        val customMatch = DhikrVoiceMatcher.matchText("اللهم اشفني وعافني وارزقني", sampleItems)
        assertEquals(1, customMatch.size)
        assertEquals("custom_1", customMatch[0].dhikrId)

        val hypothesisMatch = DhikrVoiceMatcher.matchHypotheses(
            listOf("كلام غير مفهوم", "لا حول ولا قوة إلا بالله"),
            sampleItems
        )
        assertEquals(1, hypothesisMatch.size)
        assertEquals("hawqala", hypothesisMatch[0].dhikrId)
    }

    @Test
    fun voiceMatcher_recognizesExpandedAuthenticSunnahAdhkar() {
        val yunus = DhikrVoiceMatcher.matchText("لا إله إلا أنت سبحانك إني كنت من الظالمين", sampleItems)
        assertEquals(1, yunus.size)
        assertEquals("la_ilaha_illa_anta", yunus[0].dhikrId)

        val hasbunallah = DhikrVoiceMatcher.matchText("حسبنا الله ونعم الوكيل", sampleItems)
        assertEquals(1, hasbunallah.size)
        assertEquals("hasbunallah", hasbunallah[0].dhikrId)

        val laSahl = DhikrVoiceMatcher.matchText("اللهم لا سهل إلا ما جعلته سهلا", sampleItems)
        assertEquals(1, laSahl.size)
        assertEquals("la_sahl", laSahl[0].dhikrId)

        val sayyid = DhikrVoiceMatcher.matchText("اللهم أنت ربي لا إله إلا أنت خلقتني وأنا عبدك", sampleItems)
        assertEquals(1, sayyid.size)
        assertEquals("sayyid_istighfar", sayyid[0].dhikrId)
    }

    @Test
    fun prayerCalculator_cairoTimesNawafilOffsetsAndClockFormatting() {
        val tz = TimeZone.getTimeZone("GMT+02:00")
        val base = PrayerTimesCalculator.calculateDay(
            year = 2026,
            month1Based = 12,
            dayOfMonth = 30,
            latitude = 30.0444,
            longitude = 31.2357,
            timeZone = tz,
            method = CalculationMethod.EGYPT,
            madhab = AsrMadhab.STANDARD
        )

        // Verify exact chronological order across Obligatory + Sunrise + Nawafil
        assertTrue(base.fajrMillis < base.sunriseMillis)
        assertTrue(base.sunriseMillis < base.duhaStartMillis)
        assertTrue(base.duhaStartMillis < base.duhaEndMillis)
        assertTrue(base.duhaEndMillis < base.dhuhrMillis)
        assertTrue(base.dhuhrMillis < base.asrMillis)
        assertTrue(base.asrMillis < base.maghribMillis)
        assertTrue(base.maghribMillis < base.ishaMillis)
        assertTrue(base.ishaMillis < base.midnightMillis)
        assertTrue(base.midnightMillis < base.lastThirdStartMillis)

        // Verify manual minute offset shifts Dhuhr by exactly +5 minutes (300,000 ms)
        val shifted = PrayerTimesCalculator.calculateDay(
            year = 2026,
            month1Based = 12,
            dayOfMonth = 30,
            latitude = 30.0444,
            longitude = 31.2357,
            timeZone = tz,
            method = CalculationMethod.EGYPT,
            madhab = AsrMadhab.STANDARD,
            offsetsMinutes = mapOf(PrayerType.DHUHR to 5)
        )
        assertEquals(5 * 60_000L, shifted.dhuhrMillis - base.dhuhrMillis)

        // Verify English 12h & 24h formatting even under Arabic locale
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            val f12 = PrayerTimesCalculator.formatTimeEnglish(base.dhuhrMillis, use24Hour = false, timeZone = tz)
            val f24 = PrayerTimesCalculator.formatTimeEnglish(base.dhuhrMillis, use24Hour = true, timeZone = tz)
            assertTrue("Expected AM/PM English digits, got $f12", f12.matches(Regex("\\d{2}:\\d{2} (AM|PM)")))
            assertTrue("Expected 24h English digits, got $f24", f24.matches(Regex("\\d{2}:\\d{2}")))
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun qiblaCalculator_andHijriAndHisnCatalog() {
        val cairo = PrayerTimesCalculator.calculateQibla(30.0444, 31.2357)
        assertTrue("Cairo Qibla should be ~136 deg, got ${cairo.bearingDegrees}", cairo.bearingDegrees in 134.0..138.0)
        assertTrue("Cairo distance should be ~1280 km, got ${cairo.distanceKm}", cairo.distanceKm in 1250.0..1320.0)

        val london = PrayerTimesCalculator.calculateQibla(51.5074, -0.1278)
        assertTrue("London Qibla should be ~119 deg, got ${london.bearingDegrees}", london.bearingDegrees in 117.0..121.0)

        val (hy, hm, hd) = HijriDateHelper.gregorianToHijri(2026, 12, 30)
        assertTrue(hy in 1447..1449)
        assertTrue(hm in 1..12)
        assertTrue(hd in 1..30)

        for (cat in AdhkarCategory.entries) {
            val items = HisnAdhkarData.byCategory(cat)
            assertTrue("Category $cat must not be empty", items.isNotEmpty())
            assertTrue(items.all { it.text.isNotBlank() && it.source.isNotBlank() && it.repeatCount >= 1 })
        }
    }
}
