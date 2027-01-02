package dev.patrickgold.florisboard.dictate.typing

/**
 * Tap suggestions only. Keep the original, lower-case Czech keys in the shared dictionary:
 * collapsing byt and být there would affect spell checking, learning and corrections on Space.
 * The three-letter buckets bound the search without building a trie for every prefix.
 */
class CzechSuggestions(private val frequencies: Map<String, Int>) {
    private val buckets = HashMap<String, MutableList<String>>()

    init {
        for (word in frequencies.keys) {
            if (word.length >= MIN_LENGTH && word.all { it in 'a'..'z' || it in MARKED }) {
                buckets.getOrPut(key(word)) { ArrayList() }.add(word)
            }
        }
    }

    private fun matches(prefix: String, word: String): Boolean =
        prefix.length <= word.length && prefix.indices.all { i ->
            // Compare against the plain spelling only where the user omitted an accent.
            prefix[i] == word[i] || prefix[i] == plain(word[i])
        }

    private fun context(previous: String?): String? {
        if (previous == null || previous in frequencies || previous.length < MIN_LENGTH) return previous
        // Never guess between two possible spellings of a previous word.
        return buckets[key(previous)]?.singleOrNull {
            it.length == previous.length && matches(previous, it)
        } ?: previous
    }

    /** Returns lower-case dictionary keys. Empty means the normal strip should be used. */
    fun suggest(typed: String, previous: String?, limit: Int, count: (String) -> Long): List<String> {
        if (limit <= 0 || !accepts(typed)) return emptyList()
        val prefix = typed.lowercase()
        val forms = buckets[key(prefix)]?.filter { matches(prefix, it) } ?: return emptyList()
        if (forms.none { !it.startsWith(prefix) }) return emptyList()

        val prev = context(previous)
        val peak = forms.maxOf { frequencies.getValue(it) }
        // Each form is weighed once and then sorted: `pri` and `pre` begin more than a thousand words, and this
        // runs on every key.
        return forms.map {
            val frequency = frequencies.getValue(it)
            // Prefer a short completion, and the formal -uji over a near-tied -uju.
            val informal = it.endsWith("uju") && it.dropLast(1) + "i" in frequencies
            Weighed(
                word = it,
                // Prefer a complete word unless it is a rare stem competing with common completions.
                whole = it.length == prefix.length && (prefix in frequencies || frequency >= peak - 35),
                count = if (prev == null) 0L else count("$prev $it").let { n -> if (n >= 3) n else 0L },
                asTyped = it == prefix,
                score = frequency - 6 * (it.length - prefix.length) - (if (informal) 8 else 0),
            )
        }.sortedWith(
            compareByDescending<Weighed> { it.whole }
                .thenByDescending { it.count }
                .thenByDescending { it.asTyped }
                .thenByDescending { it.score }
                .thenBy { it.word }
        ).take(limit).map { it.word }
    }

    private class Weighed(
        val word: String, val whole: Boolean, val count: Long, val asTyped: Boolean, val score: Int,
    )

    companion object {
        private const val MIN_LENGTH = 3
        private const val LEADING_FORMS = 2
        private const val MARKED = "áčďéěíňóřšťúůýž"
        private const val PLAIN = "acdeeinorstuuyz"

        private fun plain(ch: Char): Char {
            val pos = MARKED.indexOf(ch)
            return if (pos < 0) ch else PLAIN[pos]
        }

        private fun key(word: String) = buildString(MIN_LENGTH) {
            repeat(MIN_LENGTH) { append(plain(word[it])) }
        }

        /**
         * The strip's order, in lower-case keys: what stands behind a shortcut, the best two Czech [forms], the
         * words to [keep] in sight, and then the rest of both. [strip] is what the strip would hold without them.
         *
         * The user's own words are kept in sight and never replace the Czech ones: Space keeps a word as typed, so
         * whoever leaves the accents off has taught the keyboard `posli` by the second time, and still wants `pošli`.
         */
        fun order(
            forms: List<String>, strip: Collection<String>, first: Set<String>, keep: Set<String>, limit: Int,
        ): List<String> =
            (strip.filter { it in first } + forms.take(LEADING_FORMS) + strip.filter { it in keep } + forms + strip)
                .distinct().take(limit)

        /** In capitals from four letters on: three are more likely an acronym. */
        fun accepts(word: String): Boolean = word.length in MIN_LENGTH..48 &&
            word.all { it.lowercaseChar() in 'a'..'z' || it.lowercaseChar() in MARKED } &&
            (word.drop(1).none { it.isUpperCase() } || word.length > MIN_LENGTH && word.none { it.isLowerCase() })
    }
}
