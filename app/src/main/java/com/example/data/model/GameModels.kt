package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    val userId: String = "",
    val displayName: String = "Pemain Kata",
    val totalScore: Long = 0L,
    val coins: Long = 50L,
    val highestLevel: Long = 1L,
    val completedLevels: List<Long> = emptyList(),
    val blitzBestScore: Long = 0L,
    val katlaWins: Long = 0L,
    val wordsSolved: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = "ADVENTURE",
    val score: Long = 0L,
    val wordsCount: Long = 0L,
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class GameMode(val wireName: String, val labelId: String) {
    ADVENTURE("ADVENTURE", "Petualangan"),
    BLITZ("BLITZ", "Tantangan Kilat"),
    KATLA("KATLA", "Tebak Kata");

    companion object {
        fun fromWire(raw: String): GameMode =
            entries.firstOrNull { it.wireName == raw } ?: ADVENTURE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
