package com.example.domain

import com.example.model.ReviewRating
import com.example.model.VocabWord
import kotlin.math.max
import kotlin.math.roundToInt

data class SrsUpdateResult(
    val intervalDays: Int,
    val easeFactor: Double,
    val repetitions: Int,
    val lapses: Int,
    val nextReviewAtMillis: Long,
    val lastReviewedAtMillis: Long
)

/**
 * Simplified SM-2 spaced repetition scheduler tuned for vocabulary flashcards (Anki-style).
 */
object SrsEngine {
    private const val MIN_EASE = 1.3
    private const val MAX_EASE = 4.0
    private const val MAX_INTERVAL_DAYS = 36500
    private const val MINUTE_MS = 60_000L
    private const val DAY_MS = 86_400_000L

    fun calculateNext(
        word: VocabWord,
        rating: ReviewRating,
        nowMillis: Long = System.currentTimeMillis()
    ): SrsUpdateResult {
        var ease = word.easeFactor.coerceIn(MIN_EASE, MAX_EASE)
        var reps = word.repetitions.coerceAtLeast(0)
        var lapses = word.lapses.coerceAtLeast(0)
        val currentInterval = word.intervalDays.coerceAtLeast(0)

        val (newIntervalDays, delayMillis) = when (rating) {
            ReviewRating.AGAIN -> {
                reps = 0
                lapses = (lapses + 1).coerceAtMost(100_000)
                ease = (ease - 0.2).coerceIn(MIN_EASE, MAX_EASE)
                0 to (10 * MINUTE_MS)
            }

            ReviewRating.HARD -> {
                ease = (ease - 0.15).coerceIn(MIN_EASE, MAX_EASE)
                val nextDays = when {
                    reps == 0 -> 1
                    currentInterval <= 1 -> 2
                    else -> max(currentInterval + 1, (currentInterval * 1.2).roundToInt())
                }.coerceIn(1, MAX_INTERVAL_DAYS)
                reps = (reps + 1).coerceAtMost(100_000)
                nextDays to (nextDays * DAY_MS)
            }

            ReviewRating.GOOD -> {
                val nextDays = when (reps) {
                    0 -> 1
                    1 -> 6
                    else -> max(currentInterval + 1, (currentInterval * ease).roundToInt())
                }.coerceIn(1, MAX_INTERVAL_DAYS)
                reps = (reps + 1).coerceAtMost(100_000)
                nextDays to (nextDays * DAY_MS)
            }

            ReviewRating.EASY -> {
                ease = (ease + 0.15).coerceIn(MIN_EASE, MAX_EASE)
                val nextDays = when (reps) {
                    0 -> 4
                    1 -> 10
                    else -> max(currentInterval + 2, (currentInterval * ease * 1.3).roundToInt())
                }.coerceIn(1, MAX_INTERVAL_DAYS)
                reps = (reps + 1).coerceAtMost(100_000)
                nextDays to (nextDays * DAY_MS)
            }
        }

        return SrsUpdateResult(
            intervalDays = newIntervalDays,
            easeFactor = ((ease * 100.0).roundToInt() / 100.0).coerceIn(MIN_EASE, MAX_EASE),
            repetitions = reps,
            lapses = lapses,
            nextReviewAtMillis = (nowMillis + delayMillis).coerceAtLeast(0L),
            lastReviewedAtMillis = nowMillis.coerceAtLeast(0L)
        )
    }

    fun previewIntervalLabel(word: VocabWord, rating: ReviewRating): String {
        val result = calculateNext(word, rating, nowMillis = 0L)
        return when {
            rating == ReviewRating.AGAIN -> "10 phút"
            result.intervalDays <= 1 -> "1 ngày"
            result.intervalDays < 30 -> "${result.intervalDays} ngày"
            result.intervalDays < 365 -> {
                val months = (result.intervalDays / 30.0).roundToInt().coerceAtLeast(1)
                "$months tháng"
            }
            else -> {
                val years = (result.intervalDays / 365.0).roundToInt().coerceAtLeast(1)
                "$years năm"
            }
        }
    }

    fun formatIntervalShort(days: Int): String = when {
        days <= 0 -> "Mới"
        days == 1 -> "1 ngày"
        days < 30 -> "$days ngày"
        days < 365 -> "${(days / 30.0).roundToInt().coerceAtLeast(1)} tháng"
        else -> "${(days / 365.0).roundToInt().coerceAtLeast(1)} năm"
    }

    fun isDue(word: VocabWord, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return word.nextReviewAtMillis <= nowMillis
    }
}
