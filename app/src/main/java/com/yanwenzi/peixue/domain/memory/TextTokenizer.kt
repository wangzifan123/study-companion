package com.yanwenzi.peixue.domain.memory

/**
 * Tokenizer shared by FTS indexing and BM25 scoring.
 * CJK runs are indexed as overlapping bigrams (single-character runs as unigrams);
 * Latin/digit runs are lower-cased words. This lets SQLite FTS4's unicode61 tokenizer
 * work for Chinese text without loading a third-party dictionary.
 */
object TextTokenizer {
    fun tokenize(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val tokens = ArrayList<String>()
        val latin = StringBuilder()
        val cjk = StringBuilder()

        fun flushLatin() {
            if (latin.isNotEmpty()) {
                val word = latin.toString().lowercase()
                if (word.length <= 32) tokens += word
                latin.setLength(0)
            }
        }

        fun flushCjk() {
            if (cjk.isEmpty()) return
            val run = cjk.toString()
            if (run.length == 1) {
                tokens += run
            } else {
                for (i in 0 until run.length - 1) {
                    tokens += run.substring(i, i + 2)
                }
            }
            cjk.setLength(0)
        }

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            when {
                isCjk(cp) -> {
                    flushLatin()
                    cjk.appendCodePoint(cp)
                }
                Character.isLetterOrDigit(cp) && cp < 0x2E80 -> {
                    flushCjk()
                    latin.appendCodePoint(cp)
                }
                else -> {
                    flushLatin()
                    flushCjk()
                }
            }
            i += charCount
        }
        flushLatin()
        flushCjk()
        return tokens
    }

    /** Space-separated distinct tokens stored in the FTS table. */
    fun segment(text: String): String = tokenize(text).distinct().joinToString(" ")

    /** Safe FTS4 MATCH expression: every token is quoted and joined with OR. */
    fun ftsQuery(text: String): String? {
        val tokens = tokenize(text).distinct()
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" OR ") { "\"${it.replace("\"", "")}\"" }
    }

    private fun isCjk(cp: Int): Boolean =
        cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0xF900..0xFAFF
}
