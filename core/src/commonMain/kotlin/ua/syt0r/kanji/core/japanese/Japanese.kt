package ua.syt0r.kanji.core.japanese

data class KanaInfo(
    val kana: Char,
    val classification: CharacterClassification.Kana,
    val reading: KanaReading
)

data class KanaReading(
    val nihonShiki: String,
    val alternative: List<String>? = null
)

val hiraganaReadings = mapOf(
    'あ' to KanaReading("a"),
    'い' to KanaReading("i"),
    'う' to KanaReading("u"),
    'え' to KanaReading("e"),
    'お' to KanaReading("o"),
    'か' to KanaReading("ka"),
    'き' to KanaReading("ki"),
    'く' to KanaReading("ku"),
    'け' to KanaReading("ke"),
    'こ' to KanaReading("ko"),
    'さ' to KanaReading("sa"),
    'し' to KanaReading("shi"),
    'す' to KanaReading("su"),
    'せ' to KanaReading("se"),
    'そ' to KanaReading("so"),
    'た' to KanaReading("ta"),
    'ち' to KanaReading("chi"), // Not nihon shiki but ti and tu are weird. Update kana
    'つ' to KanaReading("tsu"), // tts timestamp keys if changed if
    'て' to KanaReading("te"),
    'と' to KanaReading("to"),
    'な' to KanaReading("na"),
    'に' to KanaReading("ni"),
    'ぬ' to KanaReading("nu"),
    'ね' to KanaReading("ne"),
    'の' to KanaReading("no"),
    'は' to KanaReading("ha", alternative = listOf("wa")),
    'ひ' to KanaReading("hi"),
    'ふ' to KanaReading("fu"),
    'へ' to KanaReading("he"),
    'ほ' to KanaReading("ho"),
    'ま' to KanaReading("ma"),
    'み' to KanaReading("mi"),
    'む' to KanaReading("mu"),
    'め' to KanaReading("me"),
    'も' to KanaReading("mo"),
    'ら' to KanaReading("ra"),
    'り' to KanaReading("ri"),
    'る' to KanaReading("ru"),
    'れ' to KanaReading("re"),
    'ろ' to KanaReading("ro"),
    'や' to KanaReading("ya"),
    'ゆ' to KanaReading("yu"),
    'よ' to KanaReading("yo"),
    'わ' to KanaReading("wa"),
    'を' to KanaReading("wo"),
    'ん' to KanaReading("n", alternative = listOf("m")),
)

val dakutenHiraganaReadings = mapOf(
    'が' to KanaReading("ga"),
    'ぎ' to KanaReading("gi"),
    'ぐ' to KanaReading("gu"),
    'げ' to KanaReading("ge"),
    'ご' to KanaReading("go"),
    'ざ' to KanaReading("za"),
    'じ' to KanaReading("zi", alternative = listOf("ji")),
    'ず' to KanaReading("zu"),
    'ぜ' to KanaReading("ze"),
    'ぞ' to KanaReading("zo"),
    'だ' to KanaReading("da"),
    'ぢ' to KanaReading("di", alternative = listOf("ji", "zi")),
    'づ' to KanaReading("du", alternative = listOf("zu")),
    'で' to KanaReading("de"),
    'ど' to KanaReading("do"),
    'ば' to KanaReading("ba"),
    'び' to KanaReading("bi"),
    'ぶ' to KanaReading("bu"),
    'べ' to KanaReading("be"),
    'ぼ' to KanaReading("bo"),
    'ぱ' to KanaReading("pa"),
    'ぴ' to KanaReading("pi"),
    'ぷ' to KanaReading("pu"),
    'ぺ' to KanaReading("pe"),
    'ぽ' to KanaReading("po"),
)

val smallHiraganaReadings = mapOf(
    'ぁ' to KanaReading("a"),
    'ぃ' to KanaReading("i"),
    'ぅ' to KanaReading("u"),
    'ぇ' to KanaReading("e"),
    'ぉ' to KanaReading("o"),
    'っ' to KanaReading("tsu"),
    'ゃ' to KanaReading("ya"),
    'ゅ' to KanaReading("yu"),
    'ょ' to KanaReading("yo"),
)

val allHiraganaReadings = hiraganaReadings + dakutenHiraganaReadings + smallHiraganaReadings

fun hiraganaToKatakana(hiragana: Char): Char {
    return (hiragana.code + 0x60).toChar()
}

fun katakanaToHiragana(katakana: Char): Char {
    return (katakana.code - 0x60).toChar()
}

fun getHiraganaReading(hiragana: Char): KanaReading {
    return allHiraganaReadings.getValue(hiragana)
}

fun getKatakanaReading(katakana: Char): KanaReading {
    return getHiraganaReading(katakanaToHiragana(katakana))
}

fun getKanaReading(kana: Char): KanaReading {
    return if (kana.isHiragana()) getHiraganaReading(kana)
    else getKatakanaReading(kana)
}

fun getKanaInfo(kana: Char): KanaInfo {
    return when {
        kana.isHiragana() -> {
            KanaInfo(
                kana = kana,
                classification = CharacterClassification.Kana.Hiragana,
                reading = getHiraganaReading(kana)
            )
        }

        else -> {
            KanaInfo(
                kana = kana,
                classification = CharacterClassification.Kana.Katakana,
                reading = getKatakanaReading(kana)
            )
        }
    }
}

expect fun String.kanaToRomaji(): String
expect fun Char.isKanji(): Boolean
expect fun Char.isHiragana(): Boolean
expect fun Char.isKatakana(): Boolean
expect fun Char.isKana(): Boolean

fun String.containsJapaneseText(): Boolean = any { ch ->
    ch.isKanji() || ch.isKana() || ch == 'ー' || ch == '々'
}

fun String.isLikelyRomajiQuery(): Boolean {
    val trimmed = trim()
    if (trimmed.isEmpty()) return false
    var hasAsciiLetter = false
    for (ch in trimmed) {
        when {
            ch in 'a'..'z' || ch in 'A'..'Z' -> hasAsciiLetter = true
            ch == ' ' || ch == '-' || ch == '\'' -> Unit
            else -> return false
        }
    }
    return hasAsciiLetter
}

private val romajiToHiraganaMap: Map<String, String> = mapOf(
    // 3-char digraphs
    "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
    "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
    "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ", "she" to "しぇ",
    "sya" to "しゃ", "syu" to "しゅ", "syo" to "しょ",
    "zha" to "じゃ", "zhu" to "じゅ", "zho" to "じょ",
    "jya" to "じゃ", "jyu" to "じゅ", "jyo" to "じょ",
    "zya" to "じゃ", "zyu" to "じゅ", "zyo" to "じょ",
    "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ", "che" to "ちぇ",
    "tya" to "ちゃ", "tyu" to "ちゅ", "tyo" to "ちょ",
    "cya" to "ちゃ", "cyu" to "ちゅ", "cyo" to "ちょ",
    "dya" to "ぢゃ", "dyu" to "ぢゅ", "dyo" to "ぢょ",
    "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
    "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
    "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
    "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
    "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
    "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
    "shi" to "し", "chi" to "ち", "tsu" to "つ", "dzu" to "づ",
    "fya" to "ふゃ", "fyu" to "ふゅ", "fyo" to "ふょ",
    "thi" to "てぃ", "dhi" to "でぃ", "thu" to "てゅ", "dhu" to "でゅ",
    "tsa" to "つぁ", "tsi" to "つぃ", "tse" to "つぇ", "tso" to "つぉ",
    // 2-char syllables
    "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
    "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
    "sa" to "さ", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
    "za" to "ざ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
    "ja" to "じゃ", "ji" to "じ", "ju" to "じゅ", "je" to "じぇ", "jo" to "じょ",
    "ta" to "た", "ti" to "ち", "tu" to "つ", "te" to "て", "to" to "と",
    "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
    "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
    "ha" to "は", "hi" to "ひ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
    "fa" to "ふぁ", "fi" to "ふぃ", "fu" to "ふ", "fe" to "ふぇ", "fo" to "ふぉ",
    "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
    "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
    "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
    "ya" to "や", "yu" to "ゆ", "yo" to "よ",
    "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
    "la" to "ら", "li" to "り", "lu" to "る", "le" to "れ", "lo" to "ろ",
    "wa" to "わ", "wi" to "ゐ", "we" to "ゑ", "wo" to "を",
    "nn" to "ん", "n'" to "ん", "xn" to "ん",
    "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
    "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
    // 1-char vowels
    "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
    "-" to "ー"
)

fun String.romajiToHiragana(): String {
    val input = lowercase().replace(" ", "")
    if (input.isEmpty()) return ""
    val sb = StringBuilder()
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        // Handle apostrophe separator
        if (ch == '\'') {
            i++
            continue
        }
        // Handle geminate consonant (double consonant -> っ), excluding 'n' and vowels
        if (i + 1 < input.length) {
            val next = input[i + 1]
            val isConsonant = ch in 'a'..'z' && ch !in "aeioun"
            if (isConsonant && (ch == next || (ch == 't' && next == 'c'))) {
                sb.append('っ')
                i++
                continue
            }
        }
        // Try 3-char, 2-char, 1-char match
        val match3 = if (i + 3 <= input.length) romajiToHiraganaMap[input.substring(i, i + 3)] else null
        if (match3 != null) {
            sb.append(match3)
            i += 3
            continue
        }
        val match2 = if (i + 2 <= input.length) romajiToHiraganaMap[input.substring(i, i + 2)] else null
        if (match2 != null) {
            sb.append(match2)
            i += 2
            continue
        }
        if (ch == 'n') {
            val next = input.getOrNull(i + 1)
            if (next == null || (next !in "aeiouy")) {
                sb.append('ん')
                i++
                continue
            }
        }
        val match1 = romajiToHiraganaMap[ch.toString()]
        if (match1 != null) {
            sb.append(match1)
            i++
            continue
        }
        // Unmapped character kept as-is
        sb.append(ch)
        i++
    }
    return sb.toString()
}

fun String.romajiToKatakana(): String {
    val hira = romajiToHiragana()
    return buildString(hira.length) {
        for (ch in hira) {
            append(if (ch.isHiragana()) hiraganaToKatakana(ch) else ch)
        }
    }
}

fun String.toSearchQueryVariants(): List<String> {
    val trimmed = trim()
    if (trimmed.isEmpty()) return emptyList()
    if (!trimmed.isLikelyRomajiQuery()) return listOf(trimmed)
    val hira = trimmed.romajiToHiragana()
    val kata = trimmed.romajiToKatakana()
    return buildList {
        add(trimmed)
        if (hira.isNotBlank() && hira != trimmed && hira.containsJapaneseText()) add(hira)
        if (kata.isNotBlank() && kata != hira && kata != trimmed && kata.containsJapaneseText()) add(kata)
    }.distinct()
}

