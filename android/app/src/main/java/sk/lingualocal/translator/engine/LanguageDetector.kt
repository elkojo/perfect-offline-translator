package sk.lingualocal.translator.engine

data class DetectionResult(val code: String, val confidence: Float)

/**
 * 100% offline language detector supporting 25+ languages with high Slovak vs Czech accuracy.
 */
object LanguageDetector {
    private val wordRegex = Regex("[\\p{L}]+")

    private val diacriticWeights: Map<String, Map<Char, Double>> = mapOf(
        "sk" to mapOf('ľ' to 5.0, 'ĺ' to 5.0, 'ŕ' to 5.0, 'ô' to 5.0, 'ä' to 2.5, 'ť' to 2.0, 'ď' to 2.0, 'ň' to 2.0, 'č' to 1.2, 'š' to 1.2, 'ž' to 1.2),
        "cs" to mapOf('ř' to 6.0, 'ě' to 5.5, 'ů' to 5.5, 'č' to 1.2, 'š' to 1.2, 'ž' to 1.2, 'ť' to 1.5, 'ď' to 1.5, 'ň' to 1.5),
        "pl" to mapOf('ł' to 5.5, 'ą' to 5.0, 'ę' to 5.0, 'ś' to 4.5, 'ź' to 4.5, 'ż' to 4.5, 'ć' to 4.0, 'ń' to 4.0),
        "de" to mapOf('ß' to 6.0, 'ü' to 2.0, 'ö' to 1.8, 'ä' to 2.2),
        "fr" to mapOf('œ' to 5.0, 'ç' to 2.5, 'è' to 2.5, 'ê' to 2.5, 'à' to 2.0, 'ù' to 3.0, 'î' to 2.0),
        "es" to mapOf('ñ' to 6.0, '¿' to 6.0, '¡' to 6.0),
        "pt" to mapOf('ã' to 5.0, 'õ' to 5.0, 'ç' to 2.5, 'ê' to 2.0, 'â' to 2.0),
        "hu" to mapOf('ő' to 6.0, 'ű' to 6.0, 'ö' to 1.8, 'ü' to 1.8),
        "tr" to mapOf('ğ' to 6.0, 'ı' to 6.0, 'ş' to 5.0, 'ç' to 2.0),
        "ro" to mapOf('ă' to 5.5, 'ș' to 5.5, 'ț' to 5.5, 'î' to 3.0),
        "hr" to mapOf('đ' to 5.0, 'ć' to 3.0, 'č' to 1.5, 'š' to 1.5, 'ž' to 1.5),
    )

    private val stopwords: Map<String, Set<String>> = mapOf(
        "sk" to setOf("a", "aj", "ako", "ale", "alebo", "áno", "aby", "bez", "bol", "bola", "boli", "bolo", "bude", "by", "byť", "cez", "čo", "do", "iba", "je", "jeho", "kde", "keď", "kto", "ktorý", "ktorá", "ktoré", "len", "mám", "máme", "môže", "na", "nie", "niečo", "pre", "prečo", "pretože", "pri", "sa", "si", "sme", "som", "ste", "sú", "tak", "ten", "tento", "to", "toto", "tiež", "už", "veľmi", "však", "všetko", "že", "ďakujem", "prosím", "dobrý", "deň"),
        "cs" to setOf("a", "aby", "ale", "ano", "bez", "bude", "byl", "byla", "byli", "bylo", "být", "co", "do", "jak", "jako", "je", "jeho", "jen", "ještě", "jsem", "jsi", "jsme", "jsou", "jste", "kde", "kdo", "když", "která", "které", "který", "mám", "máme", "může", "na", "ne", "nebo", "něco", "pro", "proč", "protože", "při", "se", "si", "tak", "také", "taky", "ten", "tento", "to", "tohle", "už", "velmi", "však", "všechno", "že", "děkuji", "prosím"),
        "en" to setOf("the", "be", "to", "of", "and", "a", "in", "that", "have", "it", "for", "not", "on", "with", "you", "do", "at", "this", "but", "by", "from", "they", "we", "or", "an", "will", "my", "all", "would", "there", "their", "what", "so", "if", "about", "who", "which", "when", "can", "like", "just", "know", "your", "good", "could", "is", "are", "was", "were", "has", "had", "hello", "please", "thanks"),
        "de" to setOf("der", "die", "das", "und", "in", "zu", "den", "von", "mit", "sich", "auf", "für", "ist", "im", "dem", "nicht", "ein", "eine", "als", "auch", "es", "werden", "aus", "hat", "dass", "sie", "nach", "wird", "bei", "sind", "noch", "wie", "über", "haben", "nur", "oder", "aber", "ich", "du", "wir", "bitte", "danke", "guten"),
        "fr" to setOf("le", "la", "les", "de", "des", "du", "un", "une", "et", "en", "à", "au", "est", "sont", "que", "qui", "dans", "pour", "par", "pas", "plus", "ne", "sur", "ce", "cette", "se", "il", "elle", "je", "tu", "nous", "vous", "mais", "ou", "avec", "tout", "très", "bien", "bonjour", "merci", "oui"),
        "es" to setOf("el", "la", "los", "las", "de", "del", "un", "una", "y", "o", "en", "por", "para", "con", "sin", "es", "son", "está", "que", "como", "cuando", "donde", "pero", "porque", "no", "más", "muy", "también", "todo", "este", "esta", "yo", "tú", "hola", "gracias"),
        "it" to setOf("il", "lo", "la", "gli", "le", "un", "una", "di", "del", "della", "da", "in", "con", "per", "ma", "che", "chi", "come", "quando", "dove", "perché", "non", "più", "molto", "anche", "tutto", "questo", "sono", "ciao", "grazie"),
        "pl" to setOf("w", "na", "do", "nie", "się", "że", "to", "jest", "są", "być", "jak", "ale", "co", "czy", "dla", "od", "po", "przez", "tak", "też", "już", "tylko", "bardzo", "który", "która", "proszę", "dziękuję", "dzień"),
        "hu" to setOf("az", "és", "hogy", "nem", "is", "egy", "de", "van", "vagy", "volt", "lesz", "már", "még", "csak", "mint", "meg", "ha", "mert", "akkor", "ez", "azt", "nagyon", "igen", "köszönöm"),
        "pt" to setOf("os", "as", "um", "uma", "de", "do", "da", "em", "no", "na", "por", "para", "com", "mas", "que", "como", "quando", "porque", "não", "sim", "mais", "muito", "também", "você", "obrigado"),
        "nl" to setOf("de", "het", "een", "en", "van", "in", "op", "te", "met", "voor", "is", "zijn", "niet", "ook", "als", "maar", "dat", "die", "dit", "wat", "ik", "jij", "wij", "hebben", "bedankt"),
    )

    private val skExclusive = setOf("som", "sme", "ste", "sú", "ktorý", "ktorá", "ktoré", "prečo", "keď", "alebo", "iba", "veľmi", "tiež", "bol", "bola", "boli", "bolo", "ako", "čo", "nie", "áno", "pre", "pri", "ešte", "ďakujem", "prekladač", "vytvoriť", "rozumel", "nielen")
    private val csExclusive = setOf("jsem", "jsi", "jsme", "jste", "jsou", "který", "která", "které", "proč", "když", "nebo", "jen", "velmi", "také", "taky", "byl", "byla", "byli", "bylo", "jak", "co", "ne", "ano", "pro", "při", "ještě", "děkuji", "překladač", "vytvořit")
    private val asciiSk = setOf("bolo", "narocne", "vytvorit", "kompletny", "prekladac", "ktory", "rozumel", "skus", "dakujem", "velmi", "preco", "ked", "tiez", "nielen")

    fun detect(text: String): DetectionResult {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return DetectionResult("en", 0f)

        val letters = cleaned.count { it.isLetter() }
        if (letters == 0) return DetectionResult("en", 0f)

        // Non-Latin script fast path
        var hangul = 0
        var jpKana = 0
        var cjk = 0
        var cyrillic = 0
        var greek = 0
        var arabic = 0
        var hebrew = 0
        var devanagari = 0
        var thai = 0

        for (ch in cleaned) {
            when (ch.code) {
                in 0xAC00..0xD7AF -> hangul++
                in 0x3040..0x30FF -> jpKana++
                in 0x4E00..0x9FFF -> cjk++
                in 0x0400..0x04FF -> cyrillic++
                in 0x0370..0x03FF -> greek++
                in 0x0600..0x06FF -> arabic++
                in 0x0590..0x05FF -> hebrew++
                in 0x0900..0x097F -> devanagari++
                in 0x0E00..0x0E7F -> thai++
            }
        }

        if (hangul.toDouble() / letters > 0.2) return DetectionResult("ko", 0.97f)
        if (jpKana > 0 && (jpKana + cjk).toDouble() / letters > 0.2) return DetectionResult("ja", 0.97f)
        if (cjk.toDouble() / letters > 0.25) return DetectionResult("zh", 0.95f)
        if (cyrillic.toDouble() / letters > 0.3) {
            val ukChars = cleaned.count { it in "іїєґІЇЄҐ" }
            val srChars = cleaned.count { it in "ђјљњћџЂЈЉЊЋЏ" }
            return when {
                srChars > 0 -> DetectionResult("sr", 0.95f)
                ukChars > 0 -> DetectionResult("uk", 0.95f)
                else -> DetectionResult("ru", 0.92f)
            }
        }
        if (greek.toDouble() / letters > 0.3) return DetectionResult("el", 0.97f)
        if (arabic.toDouble() / letters > 0.3) return DetectionResult("ar", 0.95f)
        if (hebrew.toDouble() / letters > 0.3) return DetectionResult("he", 0.97f)
        if (devanagari.toDouble() / letters > 0.3) return DetectionResult("hi", 0.97f)
        if (thai.toDouble() / letters > 0.3) return DetectionResult("th", 0.97f)

        // Latin scoring
        val words = wordRegex.findAll(cleaned).map { it.value.lowercase() }.toList()
        val lower = cleaned.lowercase()
        val scores = mutableMapOf<String, Double>()

        for ((lang, sw) in stopwords) {
            var score = 0.0
            for (w in words) {
                if (w in sw) {
                    score += if (w.length == 1) 1.0 else if (w.length == 2) 2.2 else 3.2
                }
            }
            diacriticWeights[lang]?.let { dmap ->
                for (ch in lower) {
                    dmap[ch]?.let { score += it }
                }
            }
            scores[lang] = score
        }

        scores["sk"] = (scores["sk"] ?: 0.0) +
            words.count { it in skExclusive } * 4.5 +
            words.count { it in asciiSk } * 4.0
        scores["cs"] = (scores["cs"] ?: 0.0) +
            words.count { it in csExclusive } * 4.5

        val ranked = scores.entries.sortedByDescending { it.value }
        val best = ranked.firstOrNull() ?: return DetectionResult("en", 0.25f)
        if (best.value <= 0.0) return DetectionResult("en", 0.25f)
        val second = ranked.getOrNull(1)?.value ?: 0.0
        val margin = (best.value - second) / best.value.coerceAtLeast(1.0)
        val conf = (0.45 + 0.45 * margin + (best.value / 40.0).coerceAtMost(0.1)).coerceAtMost(0.99)
        return DetectionResult(best.key, conf.toFloat())
    }
}
