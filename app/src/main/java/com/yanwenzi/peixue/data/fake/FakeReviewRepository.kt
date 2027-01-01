package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.ReviewRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

class FakeReviewRepository(private val store: FakeStore) : ReviewRepository {
    override fun observeReviews(sessionId: String?): Flow<List<Review>> =
        store.reviews.map { reviews ->
            reviews.filter { sessionId == null || it.sessionId == sessionId }.sortedByDescending(Review::createdAt)
        }

    override fun observeDailyReview(date: LocalDate): Flow<Review?> =
        store.reviews.map { reviews ->
            reviews.firstOrNull {
                it.kind == ReviewKind.DAILY_SUMMARY && it.createdAt.atZone(ZoneId.systemDefault()).toLocalDate() == date
            }
        }

    override suspend fun upsertReview(review: Review) {
        store.reviews.value = store.reviews.value.filterNot { it.id == review.id } + review
    }

    override suspend fun deleteReview(reviewId: String) {
        store.reviews.value = store.reviews.value.filterNot { it.id == reviewId }
    }
}
