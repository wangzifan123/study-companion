package com.yanwenzi.peixue.domain.memory

import kotlin.math.ln

data class Bm25Document(val id: String, val text: String)
data class Bm25Hit(val id: String, val score: Double)

/** Okapi BM25 over [TextTokenizer] tokens. Pure Kotlin so it can be unit tested on the JVM. */
class Bm25Index(
    documents: List<Bm25Document>,
    private val k1: Double = 1.5,
    private val b: Double = 0.75,
) {
    private val docIds: List<String>
    private val docLengths: IntArray
    private val termFrequencies: List<Map<String, Int>>
    private val documentFrequency: Map<String, Int>
    private val averageLength: Double

    init {
        docIds = documents.map { it.id }
        termFrequencies = documents.map { doc ->
            val tokens = TextTokenizer.tokenize(doc.text)
            val counts = HashMap<String, Int>()
            for (token in tokens) counts[token] = (counts[token] ?: 0) + 1
            counts
        }
        docLengths = IntArray(documents.size) { index ->
            termFrequencies[index].values.sum()
        }
        val df = HashMap<String, Int>()
        for (counts in termFrequencies) {
            for (token in counts.keys) df[token] = (df[token] ?: 0) + 1
        }
        documentFrequency = df
        averageLength = if (documents.isEmpty()) 0.0 else docLengths.average()
    }

    fun score(query: String): List<Bm25Hit> = scoreTokens(TextTokenizer.tokenize(query).distinct())

    fun scoreTokens(queryTokens: List<String>): List<Bm25Hit> {
        if (docIds.isEmpty() || queryTokens.isEmpty()) return emptyList()
        val n = docIds.size
        val hits = ArrayList<Bm25Hit>()
        for (index in docIds.indices) {
            val counts = termFrequencies[index]
            val length = docLengths[index]
            var score = 0.0
            for (term in queryTokens) {
                val tf = counts[term] ?: continue
                val df = documentFrequency[term] ?: 0
                if (df == 0) continue
                val idf = ln(1.0 + (n - df + 0.5) / (df + 0.5))
                val denominator = tf + k1 * (1.0 - b + b * length / averageLength.coerceAtLeast(1.0))
                score += idf * (tf * (k1 + 1.0)) / denominator
            }
            if (score > 0.0) hits += Bm25Hit(docIds[index], score)
        }
        return hits.sortedWith(compareByDescending<Bm25Hit> { it.score }.thenBy { it.id })
    }
}
