package com.dhikr.audio.data

import androidx.annotation.RawRes
import com.dhikr.audio.R

data class DhikrItem(
    val id: String,
    val title: String,
    val subtitle: String,
    @RawRes val rawResId: Int,
    val defaultSelected: Boolean
)

object DhikrCatalog {

    val items: List<DhikrItem> = listOf(
        DhikrItem(
            id = "astaghfirullah",
            title = "أستغفر الله العظيم",
            subtitle = "الاستغفار",
            rawResId = R.raw.dhikr_astaghfirullah,
            defaultSelected = true
        ),
        DhikrItem(
            id = "allahu_akbar",
            title = "الله أكبر",
            subtitle = "التكبير",
            rawResId = R.raw.dhikr_allahu_akbar,
            defaultSelected = true
        ),
        DhikrItem(
            id = "salawat",
            title = "اللهم صلِّ وسلم على نبينا محمد",
            subtitle = "الصلاة على النبي ﷺ",
            rawResId = R.raw.dhikr_salawat,
            defaultSelected = true
        ),
        DhikrItem(
            id = "subhanallah",
            title = "سبحان الله",
            subtitle = "التسبيح",
            rawResId = R.raw.dhikr_subhanallah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "alhamdulillah",
            title = "الحمد لله",
            subtitle = "التحميد",
            rawResId = R.raw.dhikr_alhamdulillah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "la_ilaha_illa_allah",
            title = "لا إله إلا الله",
            subtitle = "التهليل",
            rawResId = R.raw.dhikr_la_ilaha_illa_allah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_wabihamdihi",
            title = "سبحان الله وبحمده، سبحان الله العظيم",
            subtitle = "كلمتان حبيبتان إلى الرحمن",
            rawResId = R.raw.dhikr_subhanallah_wabihamdihi,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hawqala",
            title = "لا حول ولا قوة إلا بالله",
            subtitle = "كنز من كنوز الجنة",
            rawResId = R.raw.dhikr_hawqala,
            defaultSelected = false
        )
    )

    private val byId: Map<String, DhikrItem> = items.associateBy { it.id }

    fun findById(id: String): DhikrItem? = byId[id]

    fun defaultSelectedIds(): Set<String> =
        items.filter { it.defaultSelected }.map { it.id }.toSet()

    fun orderedSelected(selectedIds: Set<String>): List<DhikrItem> {
        val filtered = items.filter { it.id in selectedIds }
        return if (filtered.isNotEmpty()) filtered else items.filter { it.defaultSelected }
    }
}
