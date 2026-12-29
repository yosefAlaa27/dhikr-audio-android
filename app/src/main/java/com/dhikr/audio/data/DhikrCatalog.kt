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

    /**
     * 30 authentic Prophetic Adhkar & Duas from Hisn Al-Muslim (Sahih al-Bukhari, Sahih Muslim,
     * and authentic Sunan collections agreed upon by mainstream Islamic scholarship), all in
     * studio-recorded human Sheikh voice.
     */
    val builtInItems: List<DhikrItem> = listOf(
        DhikrItem(
            id = "astaghfirullah",
            title = "أستغفر الله وأتوب إليه",
            subtitle = "الاستغفار (صحيح البخاري) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_astaghfirullah,
            defaultSelected = true
        ),
        DhikrItem(
            id = "allahu_akbar",
            title = "الله أكبر",
            subtitle = "التكبير (متفق عليه) • $SHEIKH_LABEL",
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
            subtitle = "التسبيح (متفق عليه) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "alhamdulillah",
            title = "الحمد لله",
            subtitle = "التحميد (أفضل الدعاء) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_alhamdulillah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "la_ilaha_illa_allah",
            title = "لا إله إلا الله",
            subtitle = "التهليل (أفضل الذكر) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_la_ilaha_illa_allah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_wabihamdihi",
            title = "سبحان الله وبحمده، سبحان الله العظيم",
            subtitle = "كلمتان حبيبتان إلى الرحمن (متفق عليه) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah_wabihamdihi,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_short",
            title = "سبحان الله وبحمده",
            subtitle = "التسبيح والتحميد (متفق عليه) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah_short,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hawqala",
            title = "لا حول ولا قوة إلا بالله",
            subtitle = "كنز من كنوز الجنة (متفق عليه) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_hawqala,
            defaultSelected = false
        ),
        DhikrItem(
            id = "la_ilaha_illa_anta",
            title = "لا إله إلا أنت سبحانك إني كنت من الظالمين",
            subtitle = "دعاء ذي النون عليه السلام (صحيح الترمذي) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_la_ilaha_illa_anta,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hasbunallah",
            title = "حسبنا الله ونعم الوكيل",
            subtitle = "التوكل والتفويض (صحيح البخاري) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_hasbunallah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "astaghfirullah_azim",
            title = "أستغفر الله العظيم الذي لا إله إلا هو الحي القيوم وأتوب إليه",
            subtitle = "الاستغفار العظيم (أبو داود والترمذي) • $SHEIKH_LABEL",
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
            subtitle = "التهليل الكامل (متفق عليه) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_tahlil_full,
            defaultSelected = false
        ),
        DhikrItem(
            id = "subhanallah_adad",
            title = "سبحان الله وبحمده عدد خلقه ورضا نفسه وزنة عرشه ومداد كلماته",
            subtitle = "التسبيح المضاعف (صحيح مسلم) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_subhanallah_adad,
            defaultSelected = false
        ),
        DhikrItem(
            id = "rabbana_hamd",
            title = "ربنا ولك الحمد، حمداً كثيراً طيباً مباركاً فيه",
            subtitle = "الحمد المبارك (صحيح البخاري) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_rabbana_hamd,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hasbi_allah",
            title = "حسبي الله لا إله إلا هو عليه توكلت وهو رب العرش العظيم",
            subtitle = "التوكل والكفاية (أبو داود) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_hasbi_allah,
            defaultSelected = false
        ),
        DhikrItem(
            id = "raditu",
            title = "رضيت بالله رباً، وبالإسلام ديناً، وبمحمد صلى الله عليه وسلم نبياً",
            subtitle = "الرضا بالله (أحمد وأبو داود) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_raditu,
            defaultSelected = false
        ),
        DhikrItem(
            id = "ya_hayyu",
            title = "يا حي يا قيوم برحمتك أستغيث، أصلح لي شأني كله ولا تكلني إلى نفسي طرفة عين",
            subtitle = "دعاء الاستغاثة (النسائي والحاكم) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_ya_hayyu,
            defaultSelected = false
        ),
        DhikrItem(
            id = "rahmataka_arju",
            title = "اللهم رحمتك أرجو فلا تكلني إلى نفسي طرفة عين، وأصلح لي شأني كله، لا إله إلا أنت",
            subtitle = "دعاء الكرب والرحمة (أبو داود وأحمد) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_rahmataka_arju,
            defaultSelected = false
        ),
        DhikrItem(
            id = "bismillah_la_yadur",
            title = "بسم الله الذي لا يضر مع اسمه شيء في الأرض ولا في السماء وهو السميع العليم",
            subtitle = "التحصين والحفظ (أبو داود والترمذي) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_bismillah_la_yadur,
            defaultSelected = false
        ),
        DhikrItem(
            id = "kalimat_tammat",
            title = "أعوذ بكلمات الله التامات من شر ما خلق",
            subtitle = "الاستعاذة والحفظ (صحيح مسلم) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_kalimat_tammat,
            defaultSelected = false
        ),
        DhikrItem(
            id = "tawakkaltu",
            title = "بسم الله، توكلت على الله، ولا حول ولا قوة إلا بالله",
            subtitle = "دعاء التوكل والخروج (أبو داود والترمذي) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_tawakkaltu,
            defaultSelected = false
        ),
        DhikrItem(
            id = "ighfirli_warhamni",
            title = "اللهم اغفر لي، وارحمني، واهدني، وعافني، وارزقني",
            subtitle = "الدعاء الجامع (صحيح مسلم) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_ighfirli_warhamni,
            defaultSelected = false
        ),
        DhikrItem(
            id = "ilm_nafi",
            title = "اللهم إني أسألك علماً نافعاً، ورزقاً طيباً، وعملاً متقبلاً",
            subtitle = "طلب العلم والرزق الطيب (ابن ماجه) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_ilm_nafi,
            defaultSelected = false
        ),
        DhikrItem(
            id = "la_sahl",
            title = "اللهم لا سهل إلا ما جعلته سهلاً، وأنت تجعل الحزن إذا شئت سهلاً",
            subtitle = "تيسير الأمور (صحيح ابن حبان) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_la_sahl,
            defaultSelected = false
        ),
        DhikrItem(
            id = "ikfini_halalik",
            title = "اللهم اكفني بحلالك عن حرامك، وأغنني بفضلك عمن سواك",
            subtitle = "الغنى بالحلال وقضاء الدين (الترمذي) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_ikfini_halalik,
            defaultSelected = false
        ),
        DhikrItem(
            id = "hamm_hazan",
            title = "اللهم إني أعوذ بك من الهم والحزن، والعجز والكسل، والبخل والجبن، وضلع الدين وغلبة الرجال",
            subtitle = "تفريج الهم والحزن (صحيح البخاري) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_hamm_hazan,
            defaultSelected = false
        ),
        DhikrItem(
            id = "qini_adhabak",
            title = "اللهم قني عذابك يوم تبعث عبادك",
            subtitle = "الوقاية من العذاب (أبو داود والترمذي) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_qini_adhabak,
            defaultSelected = false
        ),
        DhikrItem(
            id = "sayyid_istighfar",
            title = "سيد الاستغفار: اللهم أنت ربي لا إله إلا أنت، خلقتني وأنا عبدك…",
            subtitle = "سيد الاستغفار الكامل (صحيح البخاري) • $SHEIKH_LABEL",
            rawResId = R.raw.dhikr_sayyid_istighfar,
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
