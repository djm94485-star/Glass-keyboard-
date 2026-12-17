package com.glasskeys.keyboard

import java.util.Locale

/** Lightweight offline English suggestion and autocorrection engine. */
object Words {
    private val baseWords = ("the be to of and a in that have I it for not on with he as you do at this but his by from they we say her she or an will my one all would there their what so up out if about who get which go me when make can like time no just him know take people into year your good some could them see other than then now look only come its over think also back after use two how our work first well way even new want because any these give day most us is are was were been being am has had did does said made going went got really very much more many such here where why while should may might must shall hello hi thanks thank please yes okay ok sorry love great today tomorrow tonight morning night home phone call message send need help feel life friend friends family always never maybe still again another before between both through during without within against around however though although whatever whenever wherever somewhere something someone everything everyone anything anyone nothing nobody little long right left big small old young high low next last same different important easy hard free happy sad busy ready sure late early soon already often together enough quite actually probably definitely absolutely beautiful wonderful awesome amazing keyboard glass liquid" ).split(' ').toSet()

    // Common real-world typing errors that are safe to correct with high confidence.
    private val commonTypos = mapOf(
        "teh" to "the", "thier" to "their", "recieve" to "receive", "beleive" to "believe",
        "becuase" to "because", "definately" to "definitely", 
        "seperate" to "separate", "occured" to "occurred", "untill" to "until",
        "wich" to "which", "whcih" to "which", "waht" to "what", "whta" to "what",
        "thsi" to "this", "tihs" to "this", "adn" to "and", "nad" to "and",
        "hte" to "the", "taht" to "that", "thta" to "that", "yu" to "you",
        "yuo" to "you", "youre" to "you're", "dont" to "don't", "doesnt" to "doesn't",
        "didnt" to "didn't", "cant" to "can't", "wont" to "won't", "isnt" to "isn't",
        "im" to "I'm", "ive" to "I've", "thats" to "that's", "whats" to "what's",
        "hve" to "have", "htey" to "they", "tehre" to "there", "ther" to "there",
        "goign" to "going", "goin" to "going", "comign" to "coming", "becaus" to "because",
        "freind" to "friend", "frend" to "friend", "agian" to "again", "agianst" to "against",
        "somthing" to "something", "everyting" to "everything", "thnk" to "think",
        "thnks" to "thanks", "pleas" to "please", "woudl" to "would", "shoudl" to "should"
    )

    private val vocabulary: Set<String> = (baseWords + commonTypos.values.map { it.lowercase(Locale.ROOT) } + setOf(
        "about", "above", "accept", "account", "across", "action", "actually", "address", "after", "afternoon",
        "again", "against", "air", "almost", "along", "already", "also", "although", "always", "among",
        "answer", "anything", "apartment", "apple", "around", "arrive", "article", "ask", "available",
        "away", "awesome", "baby", "back", "bad", "bank", "beautiful", "before", "begin", "best", "better",
        "birthday", "black", "blue", "body", "book", "break", "bring", "brother", "business", "buy",
        "call", "camera", "car", "care", "change", "check", "child", "city", "class", "clean", "close",
        "coffee", "college", "color", "come", "computer", "continue", "cool", "could", "country", "create",
        "dark", "data", "day", "decide", "different", "dinner", "display", "doing", "down", "each", "early",
        "easy", "education", "email", "end", "enjoy", "enough", "especially", "every", "example", "experience",
        "face", "family", "far", "fast", "feel", "few", "find", "fine", "finish", "first", "food", "for",
        "forget", "friend", "game", "gaming", "girl", "give", "glass", "going", "good", "great", "group",
        "happen", "happy", "hard", "head", "hear", "hello", "here", "high", "home", "hope", "hour", "house",
        "idea", "important", "inside", "install", "internet", "issue", "just", "keep", "keyboard", "kind", "know",
        "language", "large", "last", "later", "learn", "leave", "less", "let", "letter", "life", "like", "little",
        "live", "long", "look", "love", "low", "main", "make", "many", "maybe", "mean", "message", "might",
        "minute", "mobile", "money", "month", "more", "most", "move", "much", "music", "name", "near", "need",
        "never", "new", "next", "nice", "night", "nothing", "now", "number", "office", "often", "okay", "once",
        "online", "only", "open", "option", "other", "our", "out", "over", "page", "people", "phone", "photo",
        "place", "please", "point", "possible", "power", "pretty", "problem", "probably", "program", "provide",
        "quick", "quite", "read", "real", "really", "reason", "remember", "right", "room", "same", "school",
        "screen", "second", "see", "send", "sentence", "service", "set", "share", "she", "show", "simple",
        "since", "small", "smart", "something", "sound", "space", "start", "still", "stop", "story", "study",
        "such", "sure", "system", "take", "talk", "technology", "tell", "text", "than", "thank", "thanks",
        "that", "their", "them", "then", "there", "these", "thing", "think", "this", "those", "though", "through",
        "time", "today", "together", "too", "try", "turn", "two", "under", "understand", "until", "update",
        "use", "used", "user", "usually", "very", "video", "voice", "wait", "want", "watch", "way", "week",
        "well", "what", "when", "where", "which", "while", "white", "who", "why", "will", "with", "without",
        "word", "work", "world", "would", "write", "wrong", "year", "yes", "yesterday", "young", "your", "you're"
    ).map { it.trim().lowercase(Locale.ROOT) } + WordList2.all + WordList.all.map { it.lowercase(Locale.ROOT) })

    private fun preserveCase(source: String, replacement: String): String = when {
        source.length > 1 && source.all { !it.isLetter() || it.isUpperCase() } -> replacement.uppercase(Locale.ROOT)
        source.firstOrNull()?.isUpperCase() == true -> replacement.replaceFirstChar { it.uppercase() }
        else -> replacement
    }

    /** Position in the dictionary: smaller = more common. Used to pick the likeliest correction. */
    private val rank: Map<String, Int> = vocabulary.withIndex().associate { it.value to it.index }

    private fun normalize(personalWords: Set<String>): Set<String> =
        personalWords.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }

    /** True for a real-looking word that the keyboard does not know yet (and would not auto-correct). */
    fun isNewWord(word: String, personalWords: Set<String>, ignoreCorrection: Boolean = false): Boolean {
        if (word.length < 3 || word.length > 24) return false
        if (word.any { !it.isLetter() && it != '\'' }) return false
        val lower = word.lowercase(Locale.ROOT)
        if (lower in vocabulary || lower in commonTypos) return false
        val personal = normalize(personalWords)
        if (lower in personal) return false
        return ignoreCorrection || correct(word, personal) == null
    }

    fun correct(word: String, personalWords: Set<String> = emptySet()): String? {
        if (word.length < 3 || word.any { !it.isLetter() && it != '\'' }) return null
        val lower = word.lowercase(Locale.ROOT)
        val personal = normalize(personalWords)
        if (lower in vocabulary || lower in personal) return null
        commonTypos[lower]?.let { return preserveCase(word, it) }
        if (lower.length < 4) return null

        // 1) Words the user taught the keyboard. Up to 2 mistakes allowed for longer words
        //    (gagot -> ghaghot). A half-typed word (ghagh) is not treated as a mistake.
        val maxP = if (lower.length >= 5) 2 else 1
        var bestP: String? = null
        var bestPd = Int.MAX_VALUE
        for (p in personal) {
            if (p.length < 3 || kotlin.math.abs(p.length - lower.length) > maxP) continue
            if (p.startsWith(lower)) continue
            val d = editDistance(lower, p, maxP)
            if (d <= maxP && (d < bestPd || (d == bestPd && p.length < (bestP?.length ?: Int.MAX_VALUE)))) {
                bestP = p; bestPd = d
            }
        }

        // 2) Built-in dictionary: exactly one mistake, most common word wins.
        var bestD: String? = null
        var bestDr = Int.MAX_VALUE
        var count = 0
        for ((w, r) in rank) {
            if (kotlin.math.abs(w.length - lower.length) > 1) continue
            if (editDistance(lower, w, 1) != 1) continue
            count++
            if (r < bestDr) { bestDr = r; bestD = w }
        }
        // Too many equally plausible candidates for an uncommon word: better to leave it alone.
        if (bestD != null && count > 4 && bestDr > 1500) bestD = null

        // A taught word wins when it is one mistake away, or when the dictionary has nothing better.
        val chosen = (if (bestP != null && (bestPd <= 1 || bestD == null)) bestP else bestD ?: bestP)
            ?: return null
        return preserveCase(word, chosen)
    }

    fun suggestions(word: String, personalWords: Set<String> = emptySet()): List<String> {
        if (word.isBlank()) return emptyList()
        val personal = normalize(personalWords)
        val lower = word.lowercase(Locale.ROOT)
        val corrected = correct(word, personal)
        val result = mutableListOf<String>()
        if (corrected != null) result += corrected
        result += word
        // Words the user taught the keyboard come first, so ghagh -> Ghaghot shows up at once.
        result += personal.asSequence()
            .filter { it.startsWith(lower) && it != lower }
            .sortedBy { it.length }.take(2).map { preserveCase(word, it) }.toList()
        result += rank.entries.asSequence()
            .filter { it.key.startsWith(lower) && it.key != lower }
            .sortedBy { it.value }.take(5).map { preserveCase(word, it.key) }.toList()
        return result.distinct().take(3)
    }

    /** Edit distance (insert, delete, replace, swap of two neighbours). Stops early above [max]. */
    private fun editDistance(a: String, b: String, max: Int): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        val n = a.length
        val m = b.length
        var prev2 = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, prev2[j - 2] + 1)
                }
                cur[j] = v
            }
            val t = prev2; prev2 = prev; prev = cur; cur = t
        }
        return prev[m]
    }
}
