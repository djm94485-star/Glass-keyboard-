package com.glasskeys.keyboard

import java.util.Locale
import kotlin.math.ln
import kotlin.math.min

/**
 * Gboard-style typing correction, fully on-device and pure Kotlin (no Android classes).
 *
 *  1. Touch model      - every tap is a point, not a key. Neighbouring keys get a probability (Gaussian).
 *  2. Candidate search - a beam-pruned walk over a word trie with weighted edits
 *                        (neighbour key, missing / extra / doubled letter, swapped letters, vowel slips).
 *  3. Language model   - word frequency + previous-word context + what the user types a lot.
 *  4. Combined score   - score = -(touch + edit cost) - word cost + context bonus; the typed text is scored too.
 *  5. Decision policy  - auto-correct only when clearly better and not ambiguous, otherwise only suggest.
 *  6. Learning         - undoing a correction teaches the engine to leave that word alone.
 */

/** Where each QWERTY letter sits, measured in key widths (row 2 is shifted half a key, row 3 one and a half). */
object KeyGeometry {
    private val rows = arrayOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val shift = floatArrayOf(0f, 0.5f, 1.5f)
    private val cx = FloatArray(26)
    private val cy = FloatArray(26)

    init {
        for (r in rows.indices) for (i in rows[r].indices) {
            val k = rows[r][i] - 'a'
            cx[k] = i + shift[r]
            cy[k] = r.toFloat()
        }
    }

    fun isLetter(c: Char) = c in 'a'..'z'
    fun x(c: Char) = cx[c - 'a']
    fun y(c: Char) = cy[c - 'a']
}

/** Tap positions for the letters of one word, in key widths (see [KeyGeometry]). */
class Taps(val x: FloatArray, val y: FloatArray)

/** Remembers where the finger landed for the last few letters typed. */
class TapLog {
    private val chars = StringBuilder()
    private val xs = FloatArray(CAP)
    private val ys = FloatArray(CAP)
    private var n = 0

    /** [dx], [dy] = tap offset from the key centre, in key widths. */
    fun add(c: Char, dx: Float, dy: Float) {
        val l = c.lowercaseChar()
        if (!KeyGeometry.isLetter(l)) { clear(); return }
        if (n == CAP) {
            System.arraycopy(xs, 1, xs, 0, CAP - 1)
            System.arraycopy(ys, 1, ys, 0, CAP - 1)
            chars.deleteCharAt(0)
            n--
        }
        chars.append(l)
        xs[n] = KeyGeometry.x(l) + dx.coerceIn(-0.9f, 0.9f)
        ys[n] = KeyGeometry.y(l) + dy.coerceIn(-0.9f, 0.9f)
        n++
    }

    fun removeLast() {
        if (n > 0) { chars.setLength(chars.length - 1); n-- }
    }

    fun clear() { chars.setLength(0); n = 0 }

    /** The taps of [word] if the log really ends with exactly those letters, otherwise null. */
    fun forWord(word: String): Taps? {
        val w = word.lowercase(Locale.ROOT)
        if (w.isEmpty() || w.length > n) return null
        val off = n - w.length
        for (i in w.indices) if (chars[off + i] != w[i]) return null
        return Taps(xs.copyOfRange(off, n), ys.copyOfRange(off, n))
    }

    private companion object { const val CAP = 48 }
}

/** What the user writes most (words and word pairs) plus the words they undid. Stored on the device only. */
class UserModel(private val store: Store) {
    interface Store {
        fun get(key: String): String?
        fun put(key: String, value: String)
    }

    private val uni = HashMap<String, Int>()
    private val bi = HashMap<String, Int>()
    private val rej = HashSet<String>()
    private var dirty = 0

    init { reload() }

    fun reload() {
        uni.clear(); bi.clear(); rej.clear(); dirty = 0
        val raw = store.get(KEY) ?: return
        for (line in raw.split('\n')) {
            val p = line.split('\t')
            try {
                when {
                    p[0] == "U" && p.size == 3 -> uni[p[1]] = p[2].toInt()
                    p[0] == "B" && p.size == 4 -> bi[p[1] + " " + p[2]] = p[3].toInt()
                    p[0] == "R" && p.size == 2 -> rej += p[1]
                }
            } catch (_: Exception) {
            }
        }
    }

    fun unigram(w: String) = uni[w] ?: 0
    fun bigram(prev: String, w: String) = bi["$prev $w"] ?: 0
    fun isRejected(typed: String) = typed in rej

    fun learn(prev: String?, word: String) {
        if (word.length < 2) return
        uni[word] = (uni[word] ?: 0) + 1
        if (prev != null && prev.isNotEmpty()) {
            val k = "$prev $word"
            bi[k] = (bi[k] ?: 0) + 1
        }
        touched()
    }

    fun reject(typed: String) {
        if (rej.size < MAX_REJ && rej.add(typed)) touched(force = true)
    }

    /** Words the user usually writes after [prev], most used first. */
    fun followers(prev: String): List<String> {
        val pre = "$prev "
        return bi.entries.asSequence()
            .filter { it.key.startsWith(pre) && it.value >= 1 }
            .sortedByDescending { it.value }
            .take(4).map { it.key.substring(pre.length) }.toList()
    }

    private fun touched(force: Boolean = false) {
        dirty++
        if (force || dirty >= 20) flush()
    }

    fun flush() {
        if (dirty == 0) return
        dirty = 0
        if (uni.size > MAX_UNI) prune(uni, MAX_UNI)
        if (bi.size > MAX_BI) prune(bi, MAX_BI)
        val sb = StringBuilder()
        for ((k, v) in uni) sb.append("U\t").append(k).append('\t').append(v).append('\n')
        for ((k, v) in bi) {
            val sp = k.indexOf(' ')
            sb.append("B\t").append(k, 0, sp).append('\t').append(k, sp + 1, k.length).append('\t').append(v).append('\n')
        }
        for (r in rej) sb.append("R\t").append(r).append('\n')
        store.put(KEY, sb.toString().trimEnd('\n'))
    }

    fun clear() {
        uni.clear(); bi.clear(); rej.clear(); dirty = 0
        store.put(KEY, "")
    }

    private fun prune(m: HashMap<String, Int>, keep: Int) {
        val cut = m.values.sorted()[m.size - keep]
        val it = m.entries.iterator()
        var over = m.size - keep
        while (it.hasNext() && over > 0) {
            if (it.next().value <= cut) { it.remove(); over-- }
        }
    }

    private companion object {
        const val KEY = "ac_model"
        const val MAX_UNI = 6000
        const val MAX_BI = 9000
        const val MAX_REJ = 1000
    }
}

object AutoCorrect {

    /** What came before the word being typed. */
    class Context(val prev: String?, val sentenceStart: Boolean) {
        companion object { val NONE = Context(null, false) }
    }

    class Result(
        val typed: String,
        /** Best replacement (with the typed capitalisation), or null if nothing plausible. */
        val best: String?,
        /** Other plausible replacements, best first. */
        val others: List<String>,
        /** True when pressing Space should replace [typed] by [best]. */
        val autoCorrect: Boolean,
        /** [typed] is an existing English or personal word. */
        val known: Boolean,
        /** A real-looking word the keyboard has never seen and has no plausible fix for. */
        val isNewWord: Boolean,
        val margin: Float,
        /** Plausible fixes with their scores (higher is better), best first. */
        val ranked: List<Pair<String, Float>> = emptyList()
    )

    // ---------------------------------------------------------------- tuning
    private const val SIGMA = 0.5f            // touch noise, in key widths
    private const val UNKNOWN_COST = 12.5f    // how unlikely an unknown typed word is
    private const val COMPLETE_BONUS = 1.0f   // while a word is half typed, finishing it beats chopping a letter off
    private const val PERSONAL_COST = 4.5f    // a word the user taught the keyboard
    private const val TRANS = 2.0f
    private const val FIRST_LETTER = 1.5f     // first letters are rarely wrong
    private val LEVEL_MARGIN = floatArrayOf(4.2f, 3.2f, 2.2f)
    private val LEVEL_GAP = floatArrayOf(0.9f, 0.5f, 0.25f)

    // ---------------------------------------------------------------- lexicon (trie)
    private class Trie(val chars: CharArray, val kids: Array<Trie>, val word: String?, val rank: Int)

    private val ranks: Map<String, Int> by lazy { Words.lexiconRanks() }
    private val extraStart: Int by lazy { Words.extraStart() }
    private const val EXTRA_PENALTY = 2.0f

    private val trie: Trie by lazy {
        val ws = ranks.keys.filter { it.isNotEmpty() && it.length <= 24 }.sorted().toTypedArray()
        build(ws, 0, ws.size, 0)
    }

    private fun build(w: Array<String>, lo: Int, hi: Int, depth: Int): Trie {
        var word: String? = null
        var start = lo
        if (w[lo].length == depth) { word = w[lo]; start = lo + 1 }
        val cs = ArrayList<Char>()
        val ks = ArrayList<Trie>()
        var i = start
        while (i < hi) {
            val c = w[i][depth]
            var j = i + 1
            while (j < hi && w[j][depth] == c) j++
            cs.add(c); ks.add(build(w, i, j, depth + 1))
            i = j
        }
        return Trie(cs.toCharArray(), ks.toTypedArray(), word, if (word != null) (ranks[word] ?: 0) else 0)
    }

    /** Call once from a background thread so the first word is not slow. */
    fun warmUp() { trie.hashCode(); BigramTable.hashCode() }

    fun inLexicon(lower: String) = ranks.containsKey(lower)

    /** Cost (negative log probability, roughly) of a dictionary word. Smaller = more common. */
    private fun wordCost(rank: Int): Float =
        (if (rank < 600) ln(rank + 30f)
        else ln(630f) + 0.3f * ln(1f + (rank - 600) / 300f)) +
            (if (rank >= extraStart) EXTRA_PENALTY else 0f)   // rare words / names from the add-on list

    // ---------------------------------------------------------------- touch + edit costs
    private fun confusion(a: Char, b: Char): Float {
        if (a in VOWELS && b in VOWELS) return 2.4f
        if ((a == 'c' && (b == 's' || b == 'k')) || (b == 'c' && (a == 's' || a == 'k'))) return 2.6f
        if ((a == 's' && b == 'z') || (a == 'z' && b == 's')) return 2.6f
        return 99f
    }

    private const val VOWELS = "aeiou"

    /** Cost of reading the tap at ([tx],[ty]) (typed as [typed]) as the letter [cand]. */
    private fun subCost(cand: Char, typed: Char, tx: Float, ty: Float): Float {
        if (!KeyGeometry.isLetter(cand) || !KeyGeometry.isLetter(typed)) return if (cand == typed) 0f else 3.5f
        val dx = tx - KeyGeometry.x(cand)
        val dy = ty - KeyGeometry.y(cand)
        var c = 0.5f * (dx * dx + dy * dy) / (SIGMA * SIGMA)
        if (c > 6f) c = 6f
        if (cand != typed) c = min(c, confusion(cand, typed))
        return c
    }

    private class Searcher(val t: String, val taps: Taps?, val budget: Float) {
        val m = t.length
        val tx = FloatArray(m)
        val ty = FloatArray(m)
        val delC = FloatArray(m)
        val outWords = ArrayList<String>()
        val outCosts = ArrayList<Float>()

        init {
            for (j in 0 until m) {
                val c = t[j]
                if (taps != null && taps.x.size == m && KeyGeometry.isLetter(c)) {
                    tx[j] = taps.x[j]; ty[j] = taps.y[j]
                } else if (KeyGeometry.isLetter(c)) {
                    tx[j] = KeyGeometry.x(c); ty[j] = KeyGeometry.y(c)
                }
                // an extra typed letter: cheaper when it doubles the one before
                delC[j] = when {
                    c == '\'' -> 1.0f
                    j > 0 && t[j - 1] == c -> 1.8f
                    j == 0 -> 2.8f + FIRST_LETTER
                    else -> 2.8f
                }
            }
        }

        fun ins(ch: Char, last: Char, depth: Int): Float = when {
            ch == '\'' -> 1.0f                       // people skip apostrophes
            ch == last -> 1.3f                       // missing double letter (helo -> hello)
            depth == 0 -> 3.0f + FIRST_LETTER
            else -> 3.0f
        }

        fun rootRow(): FloatArray {
            val r = FloatArray(m + 1)
            for (j in 1..m) r[j] = r[j - 1] + delC[j - 1]
            return r
        }

        /** One more candidate letter [ch]; [row] = parent row, [prevRow] = grandparent row. */
        fun step(row: FloatArray, prevRow: FloatArray?, ch: Char, last: Char, depth: Int): FloatArray {
            val nr = FloatArray(m + 1)
            val insC = ins(ch, last, depth)
            nr[0] = row[0] + insC
            for (j in 1..m) {
                var s = subCost(ch, t[j - 1], tx[j - 1], ty[j - 1])
                if (depth == 0 && ch != t[j - 1]) s += FIRST_LETTER
                var v = row[j - 1] + s
                val a = row[j] + insC
                if (a < v) v = a
                val d = nr[j - 1] + delC[j - 1]
                if (d < v) v = d
                if (prevRow != null && j > 1 && t[j - 1] == last && t[j - 2] == ch && ch != last) {
                    val tr = prevRow[j - 2] + TRANS + (if (depth == 1) 1.0f else 0f)
                    if (tr < v) v = tr
                }
                nr[j] = v
            }
            return nr
        }

        fun visit(node: Trie, depth: Int, row: FloatArray, prevRow: FloatArray?, last: Char) {
            if (node.word != null && depth > 0 && row[m] <= budget) {
                outWords.add(node.word); outCosts.add(row[m])
            }
            var rowMin = Float.MAX_VALUE
            for (v in row) if (v < rowMin) rowMin = v
            for (k in node.chars.indices) {
                val ch = node.chars[k]
                val nr = step(row, prevRow, ch, last, depth)
                var mn = Float.MAX_VALUE
                for (v in nr) if (v < mn) mn = v
                // children can still be reached through a later letter swap, which costs at least TRANS
                if (min(mn, rowMin + TRANS) <= budget) visit(node.kids[k], depth + 1, nr, row, ch)
            }
        }

        /** Edit cost to turn exactly [cand] into the typed text (used for personal words). */
        fun cost(cand: String): Float {
            var row = rootRow()
            var prev: FloatArray? = null
            var last = '\u0000'
            for (d in cand.indices) {
                val nr = step(row, prev, cand[d], last, d)
                prev = row; row = nr; last = cand[d]
            }
            return row[m]
        }
    }

    // ---------------------------------------------------------------- helpers
    fun preserveCase(source: String, replacement: String): String = when {
        source.length > 1 && source.all { !it.isLetter() || it.isUpperCase() } -> replacement.uppercase(Locale.ROOT)
        source.firstOrNull()?.isUpperCase() == true -> replacement.replaceFirstChar { it.uppercase() }
        else -> replacement
    }

    /** Work out the context (previous word, start of sentence) from the text before the cursor. */
    fun contextFrom(before: String, typedLen: Int): Context {
        val rest = before.substring(0, (before.length - typedLen).coerceAtLeast(0))
        if (rest.isEmpty()) return Context(null, true)
        val trimmed = rest.trimEnd(' ')
        if (trimmed.isEmpty() || trimmed.last() == '\n' || trimmed.last() in ".!?") return Context(null, true)
        if (trimmed.length == rest.length) return Context(null, false)   // glued to punctuation such as "("
        val prev = trimmed.takeLastWhile { it.isLetter() || it == '\'' }.lowercase(Locale.ROOT)
        return Context(if (prev.isEmpty()) null else prev, false)
    }

    private fun contextBonus(prev: String?, w: String, user: UserModel?): Float {
        if (prev == null) return 0f
        var b = 0f
        val i = BigramTable.followers(prev).indexOf(w)
        if (i >= 0) b += maxOf(0.8f, 2.5f - 0.12f * i)
        if (user != null) {
            val c = user.bigram(prev, w)
            if (c > 0) b += min(3.0f, 1.0f + 0.9f * ln(c.toFloat()))
        }
        return b
    }

    private fun userBoost(w: String, user: UserModel?): Float {
        if (user == null) return 0f
        val c = user.unigram(w)
        return if (c > 0) min(2.5f, 0.8f * ln(1f + c)) else 0f
    }

    private fun lowerSet(s: Set<String>): Set<String> =
        if (s.all { it == it.lowercase(Locale.ROOT) }) s else s.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }

    // ---------------------------------------------------------------- main entry
    /**
     * Decide what to do with the word [typed] (letters and apostrophes only).
     * @param level 0 modest, 1 default, 2 aggressive.
     */
    fun analyze(
        typed: String,
        ctx: Context = Context.NONE,
        taps: Taps? = null,
        personalRaw: Set<String> = emptySet(),
        user: UserModel? = null,
        level: Int = 1
    ): Result {
        val none = Result(typed, null, emptyList(), false, true, false, 0f)
        if (typed.isEmpty() || typed.length > 24 || typed.any { !it.isLetter() && it != '\'' }) return none
        val lower = typed.lowercase(Locale.ROOT)
        val personal = lowerSet(personalRaw)
        val lvl = level.coerceIn(0, 2)

        // Always-fix list: contractions, "i" -> "I" and a few famous typos.
        Words.fixedFix(lower)?.let { fix ->
            if (lower !in personal && !(user?.isRejected(lower) ?: false)) {
                val rep = if (fix[0].isUpperCase()) fix else preserveCase(typed, fix)
                if (rep != typed) return Result(typed, rep, emptyList(), true, false, false, 99f)
            }
        }

        val known = inLexicon(lower) || lower in personal
        val rejected = user?.isRejected(lower) ?: false

        // ---- candidates
        val budget = when { lower.length <= 3 -> 3.4f; lower.length <= 5 -> 4.8f; else -> 6.0f }
        val s = Searcher(lower, taps, budget)
        val best = HashMap<String, Float>()   // word -> score (higher is better)
        val costOf = HashMap<String, Float>()
        if (lower.length >= 2) s.visit(trie, 0, s.rootRow(), null, '\u0000')
        for (i in s.outWords.indices) {
            val w = s.outWords[i]
            val c = s.outCosts[i]
            if (w == lower) continue
            val r = ranks[w] ?: continue
            val sc = -c - wordCost(r) + contextBonus(ctx.prev, w, user) + userBoost(w, user)
            best[w] = sc; costOf[w] = c
        }
        for (p in personal) {
            if (p == lower || p.length < 3 || kotlin.math.abs(p.length - lower.length) > 2) continue
            if (p.startsWith(lower)) continue                 // half-typed personal word
            val c = s.cost(p)
            if (c > budget) continue
            val sc = -c - PERSONAL_COST + contextBonus(ctx.prev, p, user) + userBoost(p, user)
            if (sc > (best[p] ?: -1e9f)) { best[p] = sc; costOf[p] = c }
        }

        val ranked = best.entries.sortedByDescending { it.value }

        // ---- score of what was typed
        val litScore: Float = if (known) {
            val r = ranks[lower]
            -s.cost(lower) - (if (r != null) wordCost(r) else PERSONAL_COST) +
                contextBonus(ctx.prev, lower, user) + userBoost(lower, user)
        } else -s.cost(lower) - UNKNOWN_COST

        val top = ranked.firstOrNull()
        val margin = if (top != null) top.value - litScore else 0f
        val others = ranked.drop(1).filter { it.value - litScore > 0f }.take(2).map { preserveCase(typed, it.key) }
        val bestCased = if (top != null && margin > 0f) preserveCase(typed, top.key) else null

        // ---- decision
        var auto = false
        if (!known && !rejected && top != null && lower.length >= 3) {
            val second = ranked.getOrNull(1)
            val gapOk = second == null || top.value - second.value >= LEVEL_GAP[lvl]
            val allCaps = typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() }
            val mixedCase = typed.drop(1).any { it.isUpperCase() } && !allCaps
            val properNoun = typed[0].isUpperCase() && !ctx.sentenceStart
            auto = margin >= LEVEL_MARGIN[lvl] && gapOk && !allCaps && !mixedCase && !properNoun
        }

        val isNew = !known && lower.length >= 3 && margin < 0.5f
        return Result(typed, bestCased, others, auto, known, isNew, margin,
            ranked.take(6).map { preserveCase(typed, it.key) to it.value })
    }

    // ---------------------------------------------------------------- strip suggestions
    /**
     * Up to three words for the suggestion strip, Gboard style: whole-word predictions for a half-typed
     * word (completions), plus spelling fixes. When Space would auto-correct, the fix comes first.
     */
    fun suggest(
        typed: String,
        ctx: Context = Context.NONE,
        taps: Taps? = null,
        personalRaw: Set<String> = emptySet(),
        user: UserModel? = null,
        level: Int = 1,
        autoCorrectOn: Boolean = true
    ): List<String> {
        if (typed.isBlank()) return emptyList()
        val r = analyze(typed, ctx, taps, personalRaw, user, level)
        val lower = typed.lowercase(Locale.ROOT)
        val personal = lowerSet(personalRaw)
        val comps = completionPool(lower, ctx, personal, user, 8)
        val out = ArrayList<String>()

        if (r.known) {
            // A real word: keep it first, then the longer words it could become, then look-alikes.
            out += typed
            comps.forEach { out += preserveCase(typed, it.first) }
            out += r.others
        } else {
            val pool = HashMap<String, Pair<String, Float>>()
            for ((w, sc) in r.ranked) pool[w.lowercase(Locale.ROOT)] = w to sc
            for ((w, sc) in comps) {
                val old = pool[w]
                if (old == null || sc > old.second) pool[w] = preserveCase(typed, w) to sc
            }
            val cand = pool.values.sortedByDescending { it.second }.map { it.first }
            if (autoCorrectOn && r.autoCorrect && r.best != null) {
                out += r.best; out += typed
                cand.forEach { if (!it.equals(r.best, ignoreCase = true)) out += it }
            } else {
                if (comps.isEmpty()) {
                    // Nothing to finish: keep what was typed (a name, slang) in front of the look-alikes.
                    out += typed
                    cand.forEach { out += it }
                } else {
                    // Half-typed word: best whole word in the middle, what you typed on the left.
                    out += cand.firstOrNull() ?: typed
                    out += typed
                    cand.drop(1).forEach { out += it }
                }
            }
        }
        return out.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) + "\u0000" + it }.take(3)
    }

    /** Whole words that start with [prefix], scored by frequency, the previous word and what the user types. */
    private fun completionPool(
        prefix: String, ctx: Context, personal: Set<String>, user: UserModel?, n: Int
    ): List<Pair<String, Float>> {
        val found = HashMap<String, Float>()
        fun add(w: String, base: Float) {
            val extra = w.length - prefix.length
            val sc = base + COMPLETE_BONUS - 0.15f * extra + contextBonus(ctx.prev, w, user) + userBoost(w, user)
            if (sc > (found[w] ?: -1e9f)) found[w] = sc
        }
        var node: Trie? = trie
        for (c in prefix) {
            val cur = node ?: break
            val i = cur.chars.indexOf(c)
            node = if (i < 0) null else cur.kids[i]
        }
        fun walk(t: Trie) {
            val w = t.word
            // Rare add-on words and surnames only complete once the prefix is long enough to be sure.
            if (w != null && w != prefix && (t.rank < extraStart || prefix.length >= 5)) add(w, -wordCost(t.rank))
            for (k in t.kids) walk(k)
        }
        node?.let { walk(it) }
        for (p in personal) if (p.length > prefix.length && p.startsWith(prefix)) add(p, -PERSONAL_COST)
        return found.entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }
    }

    // ---------------------------------------------------------------- next word
    /**
     * Words likely to come next, like Gboard's next-word suggestions.
     * [prev] is the word before the cursor (null at the start of a sentence).
     * Your own habits come first, then a built-in table, then a rule-of-thumb fallback.
     */
    fun nextWords(prev: String?, user: UserModel? = null, sentenceStart: Boolean = false): List<String> {
        val out = LinkedHashSet<String>()
        if (prev != null) {
            val p = prev.lowercase(Locale.ROOT)
            user?.followers(p)?.forEach { out += it }
            BigramTable.followers(p).forEach { out += it }
            if (out.size < 3) BigramTable.fallback(p).forEach { out += it }
        } else if (sentenceStart) {
            BigramTable.starters.forEach { out += it }
        }
        return out.asSequence()
            .filter { it.isNotEmpty() }
            .map { w ->
                when {
                    w == "i" -> "I"
                    w.startsWith("i'") -> "I" + w.substring(1)
                    sentenceStart -> w.replaceFirstChar { it.uppercaseChar() }
                    else -> w
                }
            }
            .distinct()
            .take(3).toList()
    }
}

/** A small built-in table of very common word pairs, ordered by how often the second word follows. */
object BigramTable {
    private const val DATA = """
i: am have think will was don't just can would want love know need
i'm: not going sure sorry so just
you: are can have know want will need should
the: best first same most other only way
a: lot few little good great new
to: be do get go see have make
and: i the then we it so
of: the course a my
in: the a my case order
is: a the not it there
it: is was will would
that: is i was you
this: is i was
we: are can have will need
they: are have were will
he: is was has will
she: is was has will
my: name friend life favorite
your: name favorite friend
do: you not it we
don't: know think have want
can: you i we be
will: be you have
would: be you like love
could: you be have
should: be i we
have: a to been you
has: been a to
had: a to been
be: a able the there
been: a to there
are: you we there the
was: a the not
were: you not
going: to be on
want: to a you
need: to a you
like: to a it
how: are to do about
what: is are do you
where: are is do
when: i you we
why: are do is
thank: you
thanks: for a so
good: morning night afternoon evening luck
happy: birthday new
see: you the what
let: me us
tell: me you
give: me you
call: me you
no: problem way one
not: sure a the
very: much good well
so: much i good
just: a to want
if: you i it
but: i it the
because: of i it
for: the a you
with: the a you
at: the least home
on: the my
about: the it
from: the a
by: the
as: a well soon
what's: up
who: is are
which: is one
there: is are was
here: is are
please: let help
sorry: for about
"""

    private val table: Map<String, List<String>> by lazy {
        val m = HashMap<String, List<String>>()
        for (line in (DATA + "\n" + BigramMore.DATA).lines()) {
            val i = line.indexOf(':')
            if (i <= 0) continue
            val key = line.substring(0, i).trim()
            val words = line.substring(i + 1).trim().split(' ').filter { it.isNotEmpty() }
            m[key] = ((m[key] ?: emptyList()) + words).distinct()
        }
        m
    }

    fun followers(prev: String): List<String> = table[prev] ?: emptyList()

    /** Words that often start a sentence. */
    val starters = listOf("i", "the", "thanks", "hi", "hey", "ok", "yes", "no", "what", "how", "so", "but")

    private val prepositions = setOf("of", "in", "on", "at", "for", "with", "from", "by", "about", "into", "over",
        "after", "before", "under", "between", "through", "during", "without", "within", "like", "than")

    /** A guess for words the table has never heard of, based on how the previous word ends. */
    fun fallback(prev: String): List<String> = when {
        prev in prepositions -> listOf("the", "a", "my")
        prev.endsWith("ing") -> listOf("to", "the", "a")
        prev.endsWith("ly") -> listOf("and", "to", "the")
        prev.endsWith("ed") -> listOf("to", "the", "a")
        prev.endsWith("s") -> listOf("and", "are", "the")
        else -> listOf("and", "the", "to")
    }
}
