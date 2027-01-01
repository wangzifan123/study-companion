package com.yanwenzi.peixue.domain.memory

import kotlin.math.sqrt

data class RankedId(val id: String, val score: Double)

/** Reciprocal Rank Fusion and Maximal Marginal Relevance helpers. */
object RankFusion {
    fun rrf(rankedLists: List<List<String>>, k: Int = 60, limit: Int = 8): List<RankedId> {
        val scores = LinkedHashMap<String, Double>()
        for (list in rankedLists) {
            list.forEachIndexed { index, id ->
                val contribution = 1.0 / (k + index + 1)
                scores[id] = (scores[id] ?: 0.0) + contribution
            }
        }
        return scores.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { RankedId(it.key, it.value) }
    }

    fun cosine(a: FloatArray, b: FloatArray): Double {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        if (normA == 0.0 || normB == 0.0) return 0.0
        return dot / (sqrt(normA) * sqrt(normB))
    }

    /**
     * MMR selection. [relevance] maps candidate id to its fused relevance score (higher is better),
     * [vectors] holds optional embeddings for diversity; candidates without vectors only use relevance.
     */
    fun mmr(
        candidates: List<RankedId>,
        vectors: Map<String, FloatArray>,
        limit: Int,
        lambda: Double = 0.7,
    ): List<String> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val maxScore = candidates.maxOf { it.score }.coerceAtLeast(1e-9)
        val remaining = candidates.map { it.id to (it.score / maxScore) }.toMutableList()
        val selected = ArrayList<String>()
        while (selected.size < limit && remaining.isNotEmpty()) {
            var bestIndex = 0
            var bestValue = Double.NEGATIVE_INFINITY
            for ((index, candidate) in remaining.withIndex()) {
                val id = candidate.first
                val relevance = candidate.second
                val vector = vectors[id]
                val maxSimilarity = if (vector == null) {
                    0.0
                } else {
                    selected.mapNotNull { vectors[it] }
                        .maxOfOrNull { cosine(vector, it).coerceAtLeast(0.0) } ?: 0.0
                }
                val value = lambda * relevance - (1.0 - lambda) * maxSimilarity
                if (value > bestValue) {
                    bestValue = value
                    bestIndex = index
                }
            }
            val chosen = remaining.removeAt(bestIndex).first
            selected += chosen
        }
        return selected
    }
}
