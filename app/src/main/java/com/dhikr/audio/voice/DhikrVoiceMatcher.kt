package com.dhikr.audio.voice

import com.dhikr.audio.data.DhikrItem

data class VoiceDhikrMatch(
    val dhikrId: String,
    val title: String,
    val count: Int
)

/**
 * Pure Kotlin Arabic Dhikr speech matcher covering all 30 authentic Sunnah Adhkar
 * plus any user-added custom audio or written Adhkar/Duas.
 */
object DhikrVoiceMatcher {

    private data class PatternEntry(
        val dhikrId: String,
        val normalizedPhrase: String
    )

    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val NON_ARABIC_ALNUM_REGEX = Regex("[^\\u0621-\\u064A0-9a-zA-Z\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val builtInAliases: Map<String, List<String>> = mapOf(
        "sayyid_istighfar" to listOf(
            "اللهم انت ربي لا اله الا انت خلقتني وانا عبدك",
            "اللهم انت ربي لا اله الا انت",
            "ابوء لك بنعمتك علي وابوء بذنبي فاغفر لي"
        ),
        "hamm_hazan" to listOf(
            "اللهم اني اعوذ بك من الهم والحزن والعجز والكسل والبخل والجبن وضلع الدين وغلبه الرجال",
            "اللهم اني اعوذ بك من الهم والحزن والعجز والكسل",
            "اعوذ بك من الهم والحزن"
        ),
        "baqiyat" to listOf(
            "سبحان الله والحمد لله ولا اله الا الله والله اكبر ولا حول ولا قوه الا بالله",
            "سبحان الله والحمد لله ولا اله الا الله والله اكبر",
            "سبحان الله الحمد لله لا اله الا الله الله اكبر",
            "الباقيات الصالحات"
        ),
        "astaghfirullah_azim" to listOf(
            "استغفر الله العظيم الذي لا اله الا هو الحي القيوم واتوب اليه",
            "استغفرالله العظيم الذي لا اله الا هو الحي القيوم واتوب اليه",
            "الذي لا اله الا هو الحي القيوم واتوب اليه"
        ),
        "tahlil_full" to listOf(
            "لا اله الا الله وحده لا شريك له له الملك وله الحمد وهو علي كل شيء قدير",
            "لا اله الا الله وحده لا شريك له له الملك وله الحمد",
            "لا اله الا الله وحده لا شريك له",
            "وحده لا شريك له له الملك وله الحمد"
        ),
        "subhanallah_adad" to listOf(
            "سبحان الله وبحمده عدد خلقه ورضا نفسه وزنه عرشه ومداد كلماته",
            "سبحان الله وبحمده عدد خلقه ورضا نفسه",
            "عدد خلقه ورضا نفسه وزنه عرشه ومداد كلماته",
            "سبحان الله عدد خلقه"
        ),
        "subhanallah_wabihamdihi" to listOf(
            "سبحان الله وبحمده سبحان الله العظيم",
            "سبحان الله العظيم وبحمده",
            "سبحانالله وبحمده سبحانالله العظيم"
        ),
        "ya_hayyu" to listOf(
            "يا حي يا قيوم برحمتك استغيث اصلح لي شاني كله ولا تكلني الي نفسي طرفه عين",
            "يا حي يا قيوم برحمتك استغيث",
            "ياحي ياقيوم برحمتك استغيث",
            "برحمتك استغيث اصلح لي شاني كله"
        ),
        "rahmataka_arju" to listOf(
            "اللهم رحمتك ارجو فلا تكلني الي نفسي طرفه عين واصلح لي شاني كله لا اله الا انت",
            "اللهم رحمتك ارجو فلا تكلني الي نفسي طرفه عين",
            "اللهم رحمتك ارجو"
        ),
        "bismillah_la_yadur" to listOf(
            "بسم الله الذي لا يضر مع اسمه شيء في الارض ولا في السماء وهو السميع العليم",
            "بسم الله الذي لا يضر مع اسمه شيء في الارض ولا في السماء",
            "بسم الله الذي لا يضر مع اسمه شيء"
        ),
        "tawakkaltu" to listOf(
            "بسم الله توكلت علي الله ولا حول ولا قوه الا بالله",
            "بسم الله توكلت علي الله"
        ),
        "la_sahl" to listOf(
            "اللهم لا سهل الا ما جعلته سهلا وانت تجعل الحزن اذا شئت سهلا",
            "اللهم لا سهل الا ما جعلته سهلا"
        ),
        "ikfini_halalik" to listOf(
            "اللهم اكفني بحلالك عن حرامك واغنني بفضلك عمن سواك",
            "اللهم اكفني بحلالك عن حرامك"
        ),
        "ilm_nafi" to listOf(
            "اللهم اني اسالك علما نافعا ورزقا طيبا وعملا متقبلا",
            "اللهم اني اسالك علما نافعا ورزقا طيبا",
            "اسالك علما نافعا ورزقا طيبا"
        ),
        "ighfirli_warhamni" to listOf(
            "اللهم اغفر لي وارحمني واهدني وعافني وارزقني",
            "اللهم اغفر لي وارحمني واهدني وارزقني",
            "اغفر لي وارحمني واهدني وعافني وارزقني"
        ),
        "rabbana_hamd" to listOf(
            "ربنا ولك الحمد حمدا كثيرا طيبا مباركا فيه",
            "ربنا ولك الحمد حمدا كثيرا طيبا",
            "حمدا كثيرا طيبا مباركا فيه"
        ),
        "la_ilaha_illa_anta" to listOf(
            "لا اله الا انت سبحانك اني كنت من الظالمين",
            "لا اله الا انت سبحانك"
        ),
        "hasbi_allah" to listOf(
            "حسبي الله لا اله الا هو عليه توكلت وهو رب العرش العظيم",
            "حسبي الله لا اله الا هو عليه توكلت"
        ),
        "hasbunallah" to listOf(
            "حسبنا الله ونعم الوكيل",
            "حسبي الله ونعم الوكيل"
        ),
        "raditu" to listOf(
            "رضيت بالله ربا وبالاسلام دينا وبمحمد صلي الله عليه وسلم نبيا",
            "رضيت بالله ربا وبالاسلام دينا وبمحمد نبيا",
            "رضيت بالله ربا وبالاسلام دينا"
        ),
        "kalimat_tammat" to listOf(
            "اعوذ بكلمات الله التامات من شر ما خلق",
            "اعوذ بكلمات الله التامه من شر ما خلق",
            "بكلمات الله التامات من شر ما خلق"
        ),
        "qini_adhabak" to listOf(
            "اللهم قني عذابك يوم تبعث عبادك",
            "قني عذابك يوم تبعث عبادك"
        ),
        "salawat" to listOf(
            "اللهم صل وسلم علي نبينا محمد",
            "اللهم صلي وسلم علي نبينا محمد",
            "اللهم صل وسلم علي سيدنا محمد",
            "اللهم صلي وسلم علي سيدنا محمد",
            "اللهم صل علي محمد وعلي ال محمد",
            "اللهم صلي علي محمد وعلي ال محمد",
            "اللهم صل علي سيدنا محمد",
            "اللهم صلي علي سيدنا محمد",
            "اللهم صل علي محمد",
            "اللهم صلي علي محمد",
            "صلي الله عليه وسلم",
            "عليه الصلاه والسلام",
            "صلي علي النبي",
            "صل علي النبي",
            "صلوا علي النبي"
        ),
        "hawqala" to listOf(
            "لا حول ولا قوه الا بالله العلي العظيم",
            "لا حول ولا قوه الا بالله",
            "لاحول ولاقوه الا بالله",
            "لا حول الا بالله"
        ),
        "astaghfirullah" to listOf(
            "استغفر الله العظيم واتوب اليه",
            "استغفر الله واتوب اليه",
            "استغفر الله العظيم",
            "استغفرالله العظيم",
            "استغفر الله",
            "استغفرالله"
        ),
        "subhanallah_short" to listOf(
            "سبحان الله وبحمده",
            "سبحانالله وبحمده"
        ),
        "la_ilaha_illa_allah" to listOf(
            "لا اله الا الله محمد رسول الله",
            "لا اله الا الله",
            "لااله الا الله",
            "لا اله الاالله"
        ),
        "allahu_akbar" to listOf(
            "الله اكبر كبيرا",
            "الله اكبر",
            "الله واكبر",
            "والله اكبر"
        ),
        "alhamdulillah" to listOf(
            "الحمد لله رب العالمين",
            "الحمدلله رب العالمين",
            "الحمد لله",
            "الحمدلله",
            "والحمد لله"
        ),
        "subhanallah" to listOf(
            "سبحان الله العظيم",
            "سبحان الله",
            "سبحانالله",
            "سبحان لله"
        )
    )

    fun normalizeArabic(raw: String): String {
        if (raw.isBlank()) return ""
        val noDiacritics = DIACRITICS_REGEX.replace(raw, "")
        val sb = StringBuilder(noDiacritics.length)
        for (ch in noDiacritics) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى', 'ئ' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                else -> sb.append(ch.lowercaseChar())
            }
        }
        val cleaned = NON_ARABIC_ALNUM_REGEX.replace(sb.toString(), " ")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun matchHypotheses(
        hypotheses: List<String>,
        availableItems: List<DhikrItem>
    ): List<VoiceDhikrMatch> {
        if (hypotheses.isEmpty() || availableItems.isEmpty()) return emptyList()

        val itemsById = availableItems.associateBy { it.id }
        val patterns = buildPatterns(availableItems)

        var bestResult: List<VoiceDhikrMatch> = emptyList()
        var bestScore = 0

        for (raw in hypotheses) {
            val normalized = normalizeArabic(raw)
            if (normalized.isBlank()) continue

            val (matches, coveredChars) = matchNormalizedText(normalized, patterns, itemsById, availableItems)
            if (matches.isNotEmpty()) {
                val score = coveredChars * 10 + matches.sumOf { it.count }
                if (score > bestScore) {
                    bestScore = score
                    bestResult = matches
                }
            }
        }
        return bestResult
    }

    fun matchText(
        spokenText: String,
        availableItems: List<DhikrItem>
    ): List<VoiceDhikrMatch> = matchHypotheses(listOf(spokenText), availableItems)

    private fun buildPatterns(availableItems: List<DhikrItem>): List<PatternEntry> {
        val list = mutableListOf<PatternEntry>()
        val seen = HashSet<Pair<String, String>>()

        fun addPattern(id: String, phrase: String) {
            val norm = normalizeArabic(phrase)
            if (norm.length >= 4 && seen.add(id to norm)) {
                list.add(PatternEntry(id, norm))
            }
        }

        for (item in availableItems) {
            addPattern(item.id, item.title)
            builtInAliases[item.id]?.forEach { alias ->
                addPattern(item.id, alias)
            }
        }

        list.sortByDescending { it.normalizedPhrase.length }
        return list
    }

    private fun matchNormalizedText(
        normalized: String,
        patterns: List<PatternEntry>,
        itemsById: Map<String, DhikrItem>,
        availableItems: List<DhikrItem>
    ): Pair<List<VoiceDhikrMatch>, Int> {
        val padded = " $normalized "
        val occupied = BooleanArray(padded.length)
        val counts = LinkedHashMap<String, Int>()
        var coveredChars = 0

        for (entry in patterns) {
            val needle = " ${entry.normalizedPhrase} "
            var searchFrom = 0
            while (searchFrom < padded.length) {
                val idx = padded.indexOf(needle, searchFrom)
                if (idx < 0) break
                val start = idx + 1
                val end = idx + needle.length - 1

                var overlaps = false
                for (pos in start until end) {
                    if (occupied[pos]) {
                        overlaps = true
                        break
                    }
                }
                if (!overlaps) {
                    for (pos in start until end) {
                        occupied[pos] = true
                    }
                    counts[entry.dhikrId] = (counts[entry.dhikrId] ?: 0) + 1
                    coveredChars += (end - start)
                }
                searchFrom = end
            }
        }

        if (counts.isEmpty()) {
            val spokenTokens = normalized.split(' ').filter { it.length >= 2 }.toSet()
            if (spokenTokens.size >= 2) {
                var bestCustom: DhikrItem? = null
                var bestRatio = 0.0
                for (item in availableItems.filter { it.isCustom }) {
                    val titleTokens = normalizeArabic(item.title)
                        .split(' ')
                        .filter { it.length >= 2 }
                        .toSet()
                    if (titleTokens.size < 2) continue
                    val overlap = spokenTokens.intersect(titleTokens).size
                    val ratio = overlap.toDouble() / titleTokens.size.toDouble()
                    if (ratio >= 0.70 && ratio > bestRatio) {
                        bestRatio = ratio
                        bestCustom = item
                    }
                }
                if (bestCustom != null) {
                    counts[bestCustom.id] = 1
                    coveredChars = normalized.length / 2
                }
            }
        }

        val result = counts.entries.mapNotNull { (id, count) ->
            val item = itemsById[id] ?: return@mapNotNull null
            VoiceDhikrMatch(dhikrId = id, title = item.title, count = count)
        }
        return result to coveredChars
    }
}
