package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.Review
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface ReviewRepository {
    fun observeReviews(sessionId: String? = null): Flow<List<Review>>
    fun observeDailyReview(date: LocalDate): Flow<Review?>
    suspend fun upsertReview(review: Review)
    suspend fun deleteReview(reviewId: String)
}
