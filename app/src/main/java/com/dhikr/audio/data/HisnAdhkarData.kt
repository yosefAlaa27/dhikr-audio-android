package com.dhikr.audio.data

import androidx.annotation.RawRes
import com.dhikr.audio.R

enum class AdhkarCategory(val arabicTitle: String, val arabicSubtitle: String) {
    MORNING("أذكار الصباح", "من حصن المسلم والصحيحين"),
    EVENING("أذكار المساء", "من حصن المسلم والصحيحين"),
    AFTER_PRAYER("أذكار بعد الصلاة", "الأذكار الثابتة عقب السلام"),
    SLEEP("أذكار النوم", "الأذكار الصحيحة قبل النوم"),
    DUAS("أدعية قرآنية ونبوية", "أدعية جامعة صحيحة")
}

data class HisnDhikrEntry(
    val id: String,
    val category: AdhkarCategory,
    val text: String,
    val repeatCount: Int,
    val source: String,
    @RawRes val audioResId: Int? = null
)

/**
 * Strictly authentic Adhkar & Duas sourced from Hisn Al-Muslim (Sheikh Sa'eed Al-Qahtani)
 * and verified Sahih al-Bukhari, Sahih Muslim, and mainstream Sunni collections.
 */
object HisnAdhkarData {

    fun byCategory(category: AdhkarCategory): List<HisnDhikrEntry> =
        allEntries.filter { it.category == category }

    val allEntries: List<HisnDhikrEntry> = listOf(
        // ==================== أذكار الصباح ====================
        HisnDhikrEntry(
            id = "m_kursi",
            category = AdhkarCategory.MORNING,
            text = "﴿اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ ۚ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ ۚ لَّهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ ۗ مَن ذَا الَّذِي يَشْفَعُ عِندَهُ إِلَّا بِإِذْنِهِ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَيْءٍ مِّنْ عِلْمِهِ إِلَّا بِمَا شَاءَ ۚ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ ۖ وَلَا يَئُودُهُ حِفْظُهُمَا ۚ وَهُوَ الْعَلِيُّ الْعَظِيمُ﴾",
            repeatCount = 1,
            source = "آية الكرسي — صحيح الترغيب (من قالها حين يصبح أُجير من الجن حتى يمسي)"
        ),
        HisnDhikrEntry(
            id = "m_asbahna",
            category = AdhkarCategory.MORNING,
            text = "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، رَبِّ أَسْأَلُكَ خَيْرَ مَا فِي هَذَا الْيَوْمِ وَخَيْرَ مَا بَعْدَهُ، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِي هَذَا الْيَوْمِ وَشَرِّ مَا بَعْدَهُ.",
            repeatCount = 1,
            source = "صحيح مسلم"
        ),
        HisnDhikrEntry(
            id = "m_sayyid",
            category = AdhkarCategory.MORNING,
            text = "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ بِذَنْبِي فَاغْفِرْ لِي فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ.",
            repeatCount = 1,
            source = "سيد الاستغفار — صحيح البخاري",
            audioResId = R.raw.dhikr_sayyid_istighfar
        ),
        HisnDhikrEntry(
            id = "m_bismillah",
            category = AdhkarCategory.MORNING,
            text = "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ.",
            repeatCount = 3,
            source = "أبو داود والترمذي (صحيح)",
            audioResId = R.raw.dhikr_bismillah_la_yadur
        ),
        HisnDhikrEntry(
            id = "m_raditu",
            category = AdhkarCategory.MORNING,
            text = "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا.",
            repeatCount = 3,
            source = "أحمد وأبو داود والنسائي",
            audioResId = R.raw.dhikr_raditu
        ),
        HisnDhikrEntry(
            id = "m_ya_hayyu",
            category = AdhkarCategory.MORNING,
            text = "يَا حَيُّ يَا قَيُّومُ بِرَحْمَتِكَ أَسْتَغِيثُ، أَصْلِحْ لِي شَأْنِي كُلَّهُ وَلَا تَكِلْنِي إِلَى نَفْسِي طَرْفَةَ عَيْنٍ.",
            repeatCount = 1,
            source = "النسائي والحاكم (صحيح)",
            audioResId = R.raw.dhikr_ya_hayyu
        ),
        HisnDhikrEntry(
            id = "m_hasbi",
            category = AdhkarCategory.MORNING,
            text = "حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ.",
            repeatCount = 7,
            source = "أبو داود وابن السني",
            audioResId = R.raw.dhikr_hasbi_allah
        ),
        HisnDhikrEntry(
            id = "m_subhan_adad",
            category = AdhkarCategory.MORNING,
            text = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، عَدَدَ خَلْقِهِ، وَرِضَا نَفْسِهِ، وَزِنَةَ عَرْشِهِ، وَمِدَادَ كَلِمَاتِهِ.",
            repeatCount = 3,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_subhanallah_adad
        ),
        HisnDhikrEntry(
            id = "m_ilm_nafi",
            category = AdhkarCategory.MORNING,
            text = "اللَّهُمَّ إِنِّي أَسْأَلُكَ عِلْمًا نَافِعًا، وَرِزْقًا طَيِّبًا، وَعَمَلًا مُتَقَبَّلًا.",
            repeatCount = 1,
            source = "سنن ابن ماجه (صحيح)",
            audioResId = R.raw.dhikr_ilm_nafi
        ),
        HisnDhikrEntry(
            id = "m_tahlil",
            category = AdhkarCategory.MORNING,
            text = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            repeatCount = 10,
            source = "متفق عليه",
            audioResId = R.raw.dhikr_tahlil_full
        ),
        HisnDhikrEntry(
            id = "m_subhan_100",
            category = AdhkarCategory.MORNING,
            text = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ.",
            repeatCount = 100,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_subhanallah_short
        ),
        HisnDhikrEntry(
            id = "m_salawat",
            category = AdhkarCategory.MORNING,
            text = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ.",
            repeatCount = 10,
            source = "الطبراني (صحيح الترغيب)",
            audioResId = R.raw.dhikr_salawat
        ),

        // ==================== أذكار المساء ====================
        HisnDhikrEntry(
            id = "e_kursi",
            category = AdhkarCategory.EVENING,
            text = "﴿اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ ۚ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ ۚ لَّهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ ۗ مَن ذَا الَّذِي يَشْفَعُ عِندَهُ إِلَّا بِإِذْنِهِ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَيْءٍ مِّنْ عِلْمِهِ إِلَّا بِمَا شَاءَ ۚ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ ۖ وَلَا يَئُودُهُ حِفْظُهُمَا ۚ وَهُوَ الْعَلِيُّ الْعَظِيمُ﴾",
            repeatCount = 1,
            source = "آية الكرسي — من قالها حين يمسي أُجير من الجن حتى يصبح"
        ),
        HisnDhikrEntry(
            id = "e_amsayna",
            category = AdhkarCategory.EVENING,
            text = "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، رَبِّ أَسْأَلُكَ خَيْرَ مَا فِي هَذِهِ اللَّيْلَةِ وَخَيْرَ مَا بَعْدَهَا، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِي هَذِهِ اللَّيْلَةِ وَشَرِّ مَا بَعْدَهَا.",
            repeatCount = 1,
            source = "صحيح مسلم"
        ),
        HisnDhikrEntry(
            id = "e_sayyid",
            category = AdhkarCategory.EVENING,
            text = "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ بِذَنْبِي فَاغْفِرْ لِي فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ.",
            repeatCount = 1,
            source = "سيد الاستغفار — صحيح البخاري",
            audioResId = R.raw.dhikr_sayyid_istighfar
        ),
        HisnDhikrEntry(
            id = "e_kalimat",
            category = AdhkarCategory.EVENING,
            text = "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ.",
            repeatCount = 3,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_kalimat_tammat
        ),
        HisnDhikrEntry(
            id = "e_bismillah",
            category = AdhkarCategory.EVENING,
            text = "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ.",
            repeatCount = 3,
            source = "أبو داود والترمذي (صحيح)",
            audioResId = R.raw.dhikr_bismillah_la_yadur
        ),
        HisnDhikrEntry(
            id = "e_raditu",
            category = AdhkarCategory.EVENING,
            text = "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا.",
            repeatCount = 3,
            source = "أحمد وأبو داود والنسائي",
            audioResId = R.raw.dhikr_raditu
        ),
        HisnDhikrEntry(
            id = "e_ya_hayyu",
            category = AdhkarCategory.EVENING,
            text = "يَا حَيُّ يَا قَيُّومُ بِرَحْمَتِكَ أَسْتَغِيثُ، أَصْلِحْ لِي شَأْنِي كُلَّهُ وَلَا تَكِلْنِي إِلَى نَفْسِي طَرْفَةَ عَيْنٍ.",
            repeatCount = 1,
            source = "النسائي والحاكم (صحيح)",
            audioResId = R.raw.dhikr_ya_hayyu
        ),
        HisnDhikrEntry(
            id = "e_hasbi",
            category = AdhkarCategory.EVENING,
            text = "حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ.",
            repeatCount = 7,
            source = "أبو داود وابن السني",
            audioResId = R.raw.dhikr_hasbi_allah
        ),
        HisnDhikrEntry(
            id = "e_tahlil",
            category = AdhkarCategory.EVENING,
            text = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            repeatCount = 10,
            source = "متفق عليه",
            audioResId = R.raw.dhikr_tahlil_full
        ),
        HisnDhikrEntry(
            id = "e_subhan_100",
            category = AdhkarCategory.EVENING,
            text = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ.",
            repeatCount = 100,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_subhanallah_short
        ),
        HisnDhikrEntry(
            id = "e_salawat",
            category = AdhkarCategory.EVENING,
            text = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ.",
            repeatCount = 10,
            source = "الطبراني (صحيح الترغيب)",
            audioResId = R.raw.dhikr_salawat
        ),

        // ==================== أذكار بعد الصلاة ====================
        HisnDhikrEntry(
            id = "p_istighfar",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "أَسْتَغْفِرُ اللَّهَ (ثلاثاً)، اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ، تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ.",
            repeatCount = 1,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_astaghfirullah
        ),
        HisnDhikrEntry(
            id = "p_tahlil",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، اللَّهُمَّ لَا مَانِعَ لِمَا أَعْطَيْتَ وَلَا مُعْطِيَ لِمَا مَنَعْتَ وَلَا يَنْفَعُ ذَا الْجَدِّ مِنْكَ الْجَدُّ.",
            repeatCount = 1,
            source = "متفق عليه",
            audioResId = R.raw.dhikr_tahlil_full
        ),
        HisnDhikrEntry(
            id = "p_subhan",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "سُبْحَانَ اللَّهِ.",
            repeatCount = 33,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_subhanallah
        ),
        HisnDhikrEntry(
            id = "p_hamd",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "الْحَمْدُ لِلَّهِ.",
            repeatCount = 33,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_alhamdulillah
        ),
        HisnDhikrEntry(
            id = "p_akbar",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "اللَّهُ أَكْبَرُ.",
            repeatCount = 33,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_allahu_akbar
        ),
        HisnDhikrEntry(
            id = "p_khatm",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ (تمام المائة).",
            repeatCount = 1,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_tahlil_full
        ),
        HisnDhikrEntry(
            id = "p_kursi",
            category = AdhkarCategory.AFTER_PRAYER,
            text = "قراءة آية الكرسي دبر كل صلاة مكتوبة.",
            repeatCount = 1,
            source = "النسائي (صححه الألباني: لم يمنعه من دخول الجنة إلا أن يموت)"
        ),

        // ==================== أذكار النوم ====================
        HisnDhikrEntry(
            id = "s_bismika",
            category = AdhkarCategory.SLEEP,
            text = "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا.",
            repeatCount = 1,
            source = "صحيح البخاري"
        ),
        HisnDhikrEntry(
            id = "s_qini",
            category = AdhkarCategory.SLEEP,
            text = "اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَبْعَثُ عِبَادَكَ.",
            repeatCount = 3,
            source = "أبو داود والترمذي (صحيح)",
            audioResId = R.raw.dhikr_qini_adhabak
        ),
        HisnDhikrEntry(
            id = "s_fatima_subhan",
            category = AdhkarCategory.SLEEP,
            text = "سُبْحَانَ اللَّهِ (33) • الْحَمْدُ لِلَّهِ (33) • اللَّهُ أَكْبَرُ (34).",
            repeatCount = 1,
            source = "متفق عليه — وصية النبي ﷺ لفاطمة وعلي رضي الله عنهما",
            audioResId = R.raw.dhikr_baqiyat
        ),
        HisnDhikrEntry(
            id = "s_kursi",
            category = AdhkarCategory.SLEEP,
            text = "قراءة آية الكرسي، وآخر آيتين من سورة البقرة (آمن الرسول…)، والمعوذات ثلاثاً في الكفين مع النفث والمسح.",
            repeatCount = 1,
            source = "صحيح البخاري"
        ),

        // ==================== أدعية قرآنية ونبوية صحيحة ====================
        HisnDhikrEntry(
            id = "d_rabbana",
            category = AdhkarCategory.DUAS,
            text = "﴿رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ﴾",
            repeatCount = 1,
            source = "سورة البقرة: 201 — أكثر دعاء النبي ﷺ (متفق عليه)"
        ),
        HisnDhikrEntry(
            id = "d_yunus",
            category = AdhkarCategory.DUAS,
            text = "لَا إِلَهَ إِلَّا أَنْتَ سُبْحَانَكَ إِنِّي كُنْتُ مِنَ الظَّالِمِينَ.",
            repeatCount = 1,
            source = "سورة الأنبياء: 87 — سنن الترمذي (صحيح)",
            audioResId = R.raw.dhikr_la_ilaha_illa_anta
        ),
        HisnDhikrEntry(
            id = "d_hamm",
            category = AdhkarCategory.DUAS,
            text = "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ، وَالْعَجْزِ وَالْكَسَلِ، وَالْبُخْلِ وَالْجُبْنِ، وَضَلَعِ الدَّيْنِ وَغَلَبَةِ الرِّجَالِ.",
            repeatCount = 1,
            source = "صحيح البخاري",
            audioResId = R.raw.dhikr_hamm_hazan
        ),
        HisnDhikrEntry(
            id = "d_ikfini",
            category = AdhkarCategory.DUAS,
            text = "اللَّهُمَّ اكْفِنِي بِحَلَالِكَ عَنْ حَرَامِكَ، وَأَغْنِنِي بِفَضْلِكَ عَمَّنْ سِوَاكَ.",
            repeatCount = 1,
            source = "سنن الترمذي (حسنه الألباني)",
            audioResId = R.raw.dhikr_ikfini_halalik
        ),
        HisnDhikrEntry(
            id = "d_la_sahl",
            category = AdhkarCategory.DUAS,
            text = "اللَّهُمَّ لَا سَهْلَ إِلَّا مَا جَعَلْتَهُ سَهْلًا، وَأَنْتَ تَجْعَلُ الْحَزْنَ إِذَا شِئْتَ سَهْلًا.",
            repeatCount = 1,
            source = "صحيح ابن حبان",
            audioResId = R.raw.dhikr_la_sahl
        ),
        HisnDhikrEntry(
            id = "d_ighfirli",
            category = AdhkarCategory.DUAS,
            text = "اللَّهُمَّ اغْفِرْ لِي، وَارْحَمْنِي، وَاهْدِنِي، وَعَافِنِي، وَارْزُقْنِي.",
            repeatCount = 1,
            source = "صحيح مسلم",
            audioResId = R.raw.dhikr_ighfirli_warhamni
        ),
        HisnDhikrEntry(
            id = "d_rahmataka",
            category = AdhkarCategory.DUAS,
            text = "اللَّهُمَّ رَحْمَتَكَ أَرْجُو فَلَا تَكِلْنِي إِلَى نَفْسِي طَرْفَةَ عَيْنٍ، وَأَصْلِحْ لِي شَأْنِي كُلَّهُ، لَا إِلَهَ إِلَّا أَنْتَ.",
            repeatCount = 1,
            source = "أبو داود وأحمد (حسن)",
            audioResId = R.raw.dhikr_rahmataka_arju
        ),
        HisnDhikrEntry(
            id = "d_tawakkaltu",
            category = AdhkarCategory.DUAS,
            text = "بِسْمِ اللَّهِ، تَوَكَّلْتُ عَلَى اللَّهِ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ.",
            repeatCount = 1,
            source = "أبو داود والترمذي (صحيح)",
            audioResId = R.raw.dhikr_tawakkaltu
        ),
        HisnDhikrEntry(
            id = "d_hasbunallah",
            category = AdhkarCategory.DUAS,
            text = "حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ.",
            repeatCount = 1,
            source = "صحيح البخاري",
            audioResId = R.raw.dhikr_hasbunallah
        )
    )
}
