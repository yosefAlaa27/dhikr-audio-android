package com.dhikr.audio.data

import androidx.annotation.RawRes
import com.dhikr.audio.R

data class DhikrItem(
    val id: String,
    val title: String,
    val subtitle: String,
    @RawRes val rawResId: Int? = null,
    val customFilePath: String? = null,
    val writtenText: String? = null,
    val defaultSelected: Boolean = false
) {
    val isCustom: Boolean get() = customFilePath != null || !writtenText.isNullOrBlank()
}

object DhikrCatalog {

    private const val SHEIKH_LABEL = "بصوت الشيخ حمد الدريهم"

    val builtInItems: List<DhikrItem> = listOf(
        DhikrItem(
            id = "astaghfirullah",
            title = "أستغفر الله وأتوب إليه",
            subtitle = "الاستغفار • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_astaghfirullah,
            defaultSelected = true
        ),
        DhikrItem(
            id = "allahu_akbar",
            title = "الله أكبر",
            subtitle = "التكبير • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_allahu_akbar,
            defaultSelected = true
        ),
        DhikrItem(
            id = "salawat",
            title = "اللهم صلِّ وسلم على نبينا محمد",
            subtitle = "الصلاة على النبي ﷺ • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_salawat,
            defaultSelected = true
        ),
        DhikrItem(
            id = "subhanallah",
            title = "سبحان الله",
            subtitle = "التسبيح • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "alhamdulillah",
            title = "الحمد لله",
            subtitle = "التحميد • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_alhamdulillah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "la_ilaha_illa_allah",
            title = "لا إله إلا الله",
            subtitle = "التهليل • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_la_ilaha_illa_allah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_wabihamdihi",
            title = "سبحان الله وبحمده، سبحان الله العظيم",
            subtitle = "كلمتان حبيبتان إلى الرحمن • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah_wabihamdihi,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_short",
            title = "سبحان الله وبحمده",
            subtitle = "التسبيح والتحميد • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah_short,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hawqala",
            title = "لا حول ولا قوة إلا بالله",
            subtitle = "كنز من كنوز الجنة • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_hawqala,
            defaultSelected = false
        ),
        DhikrItem(
            id = "astaghfirullah_azim",
            title = "أستغفر الله العظيم الذي لا إله إلا هو الحي القيوم وأتوب إليه",
            subtitle = "الاستغفار العظيم • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_astaghfirullah_azim,
            defaultSelected = false
        ),
        DhikrItem(
            id = "baqiyat",
            title = "سبحان الله، والحمد لله، ولا إله إلا الله، والله أكبر، ولا حول ولا قوة إلا بالله",
            subtitle = "الباقيات الصالحات • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_baqiyat,
            defaultSelected = false
        ),
        DhikrItem(
            id = "tahlil_full",
            title = "لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير",
            subtitle = "التهليل الكامل • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_tahlil_full,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_adad",
            title = "سبحان الله وبحمده عدد خلقه ورضا نفسه وزنة عرشه ومداد كلماته",
            subtitle = "التسبيح المضاعف • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah_adad,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hasbi_allah",
            title = "حسبي الله لا إله إلا هو عليه توكلت وهو رب العرش العظيم",
            subtitle = "التوكل والكفاية • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_hasbi_allah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "raditu",
            title = "رضيت بالله رباً، وبالإسلام ديناً، وبمحمد صلى الله عليه وسلم نبياً",
            subtitle = "الرضا بالله • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_raditu,
            defaultSelected = false
        ),
        DhikrItem(
            id = "ya_hayyu",
            title = "يا حي يا قيوم برحمتك أستغيث، أصلح لي شأني كله ولا تكلني إلى نفسي طرفة عين",
            subtitle = "دعاء الاستغاثة • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_ya_hayyu,
            defaultSelected = false
        ),
        DhikrItem(
            id = "bismillah_la_yadur",
            title = "بسم الله الذي لا يضر مع اسمه شيء في الأرض ولا في السماء وهو السميع العليم",
            subtitle = "التحصين • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_bismillah_la_yadur,
            defaultSelected = false
        ),
        DhikrItem(
            id = "kalimat_tammat",
            title = "أعوذ بكلمات الله التامات من شر ما خلق",
            subtitle = "الحفظ والاستعاذة • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_kalimat_tammat,
            defaultSelected = false
        )
    )

    private val builtInById: Map<String, DhikrItem> = builtInItems.associateBy { it.id }

    fun defaultSelectedIds(): Set<String> =
        builtInItems.filter { it.defaultSelected }.map { it.id }.toSet()

    fun findBuiltIn(id: String): DhikrItem? = builtInById[id]

    fun allItems(customItems: List<DhikrItem>): List<DhikrItem> =
        customItems + builtInItems

    fun findById(id: String, customItems: List<DhikrItem>): DhikrItem? =
        customItems.firstOrNull { it.id == id } ?: builtInById[id]

    fun orderedSelected(selectedIds: Set<String>, customItems: List<DhikrItem>): List<DhikrItem> {
        val all = allItems(customItems)
        val filtered = all.filter { it.id in selectedIds }
        return if (filtered.isNotEmpty()) filtered else builtInItems.filter { it.defaultSelected }
    }
}
