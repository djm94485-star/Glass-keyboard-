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

    // Contractions are always fixed, even though the bare form can also be a word ("wont", "cant").
    private val contractions = mapOf(
        "i" to "I", "i'm" to "I'm", "i've" to "I've", "i'll" to "I'll", "i'd" to "I'd",
        "im" to "I'm", "ive" to "I've", "dont" to "don't", "doesnt" to "doesn't", "didnt" to "didn't",
        "cant" to "can't", "wont" to "won't", "isnt" to "isn't", "arent" to "aren't", "wasnt" to "wasn't",
        "werent" to "weren't", "hasnt" to "hasn't", "havent" to "haven't", "hadnt" to "hadn't",
        "wouldnt" to "wouldn't", "couldnt" to "couldn't", "shouldnt" to "shouldn't",
        "youre" to "you're", "theyre" to "they're", "youve" to "you've", "theyve" to "they've",
        "youll" to "you'll", "theyll" to "they'll", "thats" to "that's", "whats" to "what's",
        "wouldve" to "would've", "couldve" to "could've", "shouldve" to "should've"
    )

    private val coreVocabulary: Set<String> = (baseWords + commonTypos.values.map { it.lowercase(Locale.ROOT) } + contractions.values.map { it.lowercase(Locale.ROOT) } + setOf(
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
    ).map { it.trim().lowercase(Locale.ROOT) } + WordList2.all + WordList.all.map { it.lowercase(Locale.ROOT) } + Verbs.all)

    // The add-on list comes last, so every word that was already there keeps its old rank.
    private val vocabulary: Set<String> = coreVocabulary + WordList3.all.map { it.lowercase(Locale.ROOT) } + WordList4.all + WordList5.all

    /** Ranks from this number on belong to the add-on list (rare words and names). */
    fun extraStart(): Int = coreVocabulary.size

    /** Position in the dictionary: smaller = more common. */
    private val rank: Map<String, Int> = vocabulary.withIndex().associate { it.value to it.index }

    /** Rank of every built-in word (smaller = more common). */
    fun lexiconRanks(): Map<String, Int> = rank

    /** Fixed corrections: contractions always, famous typos only when the typed word is not a real word. */
    fun fixedFix(lower: String): String? =
        contractions[lower] ?: commonTypos[lower]?.takeIf { lower !in vocabulary }

    /** True for a real-looking word that the keyboard does not know yet (and would not auto-correct). */
    fun isNewWord(word: String, personalWords: Set<String>, ignoreCorrection: Boolean = false): Boolean {
        if (word.length < 3 || word.length > 24) return false
        if (word.any { !it.isLetter() && it != '\'' }) return false
        val lower = word.lowercase(Locale.ROOT)
        if (lower in vocabulary || lower in commonTypos || lower in contractions) return false
        if (personalWords.any { it.equals(lower, ignoreCase = true) }) return false
        if (ignoreCorrection) return true
        return AutoCorrect.analyze(word, AutoCorrect.Context.NONE, null, personalWords).isNewWord
    }

    fun correct(
        word: String,
        personalWords: Set<String> = emptySet(),
        ctx: AutoCorrect.Context = AutoCorrect.Context.NONE,
        taps: Taps? = null,
        user: UserModel? = null,
        level: Int = 1
    ): String? {
        val r = AutoCorrect.analyze(word, ctx, taps, personalWords, user, level)
        return if (r.autoCorrect) r.best else null
    }

    fun suggestions(
        word: String,
        personalWords: Set<String> = emptySet(),
        ctx: AutoCorrect.Context = AutoCorrect.Context.NONE,
        taps: Taps? = null,
        user: UserModel? = null,
        level: Int = 1,
        autoCorrectOn: Boolean = true
    ): List<String> = AutoCorrect.suggest(word, ctx, taps, personalWords, user, level, autoCorrectOn)
        .map { WordList5.cased(WordList4.cased(it)) }
}
