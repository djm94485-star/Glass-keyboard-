package com.glasskeys.keyboard

import java.util.Locale

/** Lightweight offline English suggestion and autocorrection engine. */
object Words {
    private val baseWords = ("the be to of and a in that have I it for not on with he as you do at this but his by from they we say her she or an will my one all would there their what so up out if about who get which go me when make can like time no just him know take people into year your good some could them see other than then now look only come its over think also back after use two how our work first well way even new want because any these give day most us is are was were been being am has had did does said made going went got really very much more many such here where why while should may might must shall hello hi thanks thank please yes okay ok sorry love great today tomorrow tonight morning night home phone call message send need help feel life friend friends family always never maybe still again another before between both through during without within against around however though although whatever whenever wherever somewhere something someone everything everyone anything anyone nothing nobody little long right left big small old young high low next last same different important easy hard free happy sad busy ready sure late early soon already often together enough quite actually probably definitely absolutely beautiful wonderful awesome amazing keyboard glass liquid" ).split(' ').toSet()

    // Common real-world typing errors that are safe to correct with high confidence.
    private val commonTypos = mapOf(
        "teh" to "the", "thier" to "their", "recieve" to "receive", "beleive" to "believe",
        "becuase" to "because", "definately" to "definitely", " seperate" to "separate",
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
        "face", "family", "far", "fast", "feel", "few", "find", "fine", "finish", "first", "food", " for",
        "forget", "friend", "game", "gaming", "girl", "give", "glass", "going", "good", "great", "group",
        "happen", "happy", "hard", "head", "hear", "hello", "here", "high", "home", "hope", "hour", "house",
        "idea", "important", "inside", "install", "internet", "issue", "just", "keep", "keyboard", "kind", "know",
        "language", "large", "last", "later", "learn", "leave", "less", "let", "letter", "life", "like", "little",
        "live", "long", "look", "love", "low", "main", "make", "many", "maybe", "mean", "message", "might",
        "minute", "mobile", "money", "month", "more", "most", "move", "much", "music", "name", "near", "need",
        "never", "new", "next", "nice", "night", "nothing", "now", "number", "office", "often", "okay", "once",
        "online", "only", "open", "option", "other", "our", "out", "over", "page", "people", "phone", "photo",
        "place", "please", "point", "possible", "power", "pretty", "problem", "probably", " program", "provide",
        "quick", "quite", "read", "real", "really", "reason", "remember", "right", "room", "same", "school",
        "screen", "second", "see", "send", "sentence", "service", "set", "share", "she", "show", "simple",
        "since", "small", "smart", "something", "sound", "space", "start", "still", "stop", "story", "study",
        "such", "sure", "system", "take", "talk", "technology", "tell", "text", "than", "thank", "thanks",
        "that", "their", "them", "then", "there", "these", "thing", "think", "this", "those", "though", "through",
        "time", "today", "together", "too", "try", "turn", "two", "under", "understand", "until", "update",
        "use", "used", "user", "usually", "very", "video", "voice", "wait", "want", "watch", "way", "week",
        "well", "what", "when", "where", "which", "while", "white", "who", "why", "will", "with", "without",
        "word", "work", "world", "would", "write", "wrong", "year", "yes", "yesterday", "young", "your", "you're"
    ).map { it.trim().lowercase(Locale.ROOT) })

    private fun preserveCase(source: String, replacement: String): String = when {
        source.all { !it.isLetter() || it.isUpperCase() } -> replacement.uppercase(Locale.ROOT)
        source.firstOrNull()?.isUpperCase() == true -> replacement.replaceFirstChar { it.uppercase() }
        else -> replacement
    }

    fun correct(word: String, personalWords: Set<String> = emptySet()): String? {
        if (word.length < 3 || word.any { !it.isLetter() && it != '\'' }) return null
        val lower = word.lowercase(Locale.ROOT)
        val personal = personalWords.map { it.lowercase(Locale.ROOT) }.toSet()
        if (lower in vocabulary || lower in personal) return null
        commonTypos[lower]?.let { return preserveCase(word, it) }
        if (lower.length < 4) return null

        val candidates = (vocabulary + personal).asSequence()
            .filter { kotlin.math.abs(it.length - lower.length) <= 1 }
            .map { it to distanceAtMostOne(lower, it) }
            .filter { it.second <= 1 }
            .sortedWith(compareBy<Pair<String, Int>> { it.second }.thenBy { it.first.length })
            .take(8)
            .toList()
        val best = candidates.firstOrNull() ?: return null
        // Conservative threshold: only a single-edit candidate with a sufficiently distinctive match.
        val tied = candidates.count { it.second == best.second }
        if (best.second != 1 || tied > 2) return null
        return preserveCase(word, best.first)
    }

    fun suggestions(word: String, personalWords: Set<String> = emptySet()): List<String> {
        if (word.isBlank()) return emptyList()
        val corrected = correct(word, personalWords)
        val result = mutableListOf<String>()
        if (corrected != null) result += corrected
        result += word
        val prefix = (vocabulary + personalWords.map { it.lowercase(Locale.ROOT) }).asSequence()
            .filter { it.startsWith(word.lowercase(Locale.ROOT)) && !it.equals(word, true) }
            .take(5).map { preserveCase(word, it) }.toList()
        result += prefix
        return result.distinct().take(3)
    }

    private fun distanceAtMostOne(a: String, b: String): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        var i = 0; var j = 0; var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            edits++
            if (edits > 1) return edits
            when {
                a.length > b.length -> i++
                b.length > a.length -> j++
                else -> { i++; j++ }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits
    }
}
