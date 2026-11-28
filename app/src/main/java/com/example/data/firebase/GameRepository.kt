package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.GameMode
import com.example.data.model.GameSession
import com.example.data.model.PlayerProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google sebelum mengakses Firestore.")
    }

    fun observeProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "UID pengguna tidak sesuai." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PlayerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeSessions(userId: String): Flow<List<GameSession>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "UID pengguna tidak sesuai." }
        val path = "users/$uid/sessions"
        emitAll(
            db.collection("users").document(uid).collection("sessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileExists(rawDisplayName: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = rawDisplayName.trim().ifBlank { "Pemain Kata" }.take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "totalScore" to 0L,
                    "coins" to 50L,
                    "highestLevel" to 1L,
                    "completedLevels" to emptyList<Long>(),
                    "blitzBestScore" to 0L,
                    "katlaWins" to 0L,
                    "wordsSolved" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun spendCoins(currentCoins: Long, cost: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(cost > 0L) { "Biaya koin harus positif." }
            val nextCoins = (currentCoins - cost).coerceAtLeast(0L)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "coins" to nextCoins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAdventureCompletion(
        profile: PlayerProfile,
        levelNumber: Int,
        levelTitle: String,
        earnedScore: Long,
        earnedCoins: Long,
        wordsCount: Long,
        maxAvailableLevel: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeScore = earnedScore.coerceIn(0L, 100_000L)
            val safeWords = wordsCount.coerceIn(0L, 200L)
            val updatedCompleted = (profile.completedLevels + levelNumber.toLong())
                .distinct()
                .sorted()
                .take(50)
            val nextHighest = maxOf(
                profile.highestLevel,
                (levelNumber + 1).coerceAtMost(maxAvailableLevel).toLong()
            ).coerceIn(1L, 100L)

            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "totalScore" to (profile.totalScore + safeScore).coerceAtMost(10_000_000L),
                    "coins" to (profile.coins + earnedCoins).coerceAtMost(1_000_000L),
                    "highestLevel" to nextHighest,
                    "completedLevels" to updatedCompleted,
                    "wordsSolved" to (profile.wordsSolved + safeWords).coerceAtMost(1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val sessionRef = userRef.collection("sessions").document()
            docPath = sessionRef.path
            val safeDetail = "Level $levelNumber • $levelTitle".take(60)
            sessionRef.set(
                mapOf(
                    "userId" to uid,
                    "mode" to GameMode.ADVENTURE.wireName,
                    "score" to safeScore,
                    "wordsCount" to safeWords,
                    "detail" to safeDetail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordBlitzSession(
        profile: PlayerProfile,
        roundScore: Long,
        wordsFound: Long,
        earnedCoins: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeScore = roundScore.coerceIn(0L, 100_000L)
            val safeWords = wordsFound.coerceIn(0L, 200L)
            val newBest = maxOf(profile.blitzBestScore, safeScore).coerceAtMost(1_000_000L)

            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "totalScore" to (profile.totalScore + safeScore).coerceAtMost(10_000_000L),
                    "coins" to (profile.coins + earnedCoins).coerceAtMost(1_000_000L),
                    "blitzBestScore" to newBest,
                    "wordsSolved" to (profile.wordsSolved + safeWords).coerceAtMost(1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val sessionRef = userRef.collection("sessions").document()
            docPath = sessionRef.path
            val safeDetail = "Tantangan Kilat • $safeWords kata".take(60)
            sessionRef.set(
                mapOf(
                    "userId" to uid,
                    "mode" to GameMode.BLITZ.wireName,
                    "score" to safeScore,
                    "wordsCount" to safeWords,
                    "detail" to safeDetail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordKatlaResult(
        profile: PlayerProfile,
        won: Boolean,
        earnedScore: Long,
        earnedCoins: Long,
        targetWord: String,
        attempts: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeScore = earnedScore.coerceIn(0L, 100_000L)
            val wordsDelta = if (won) 1L else 0L
            val winsDelta = if (won) 1L else 0L

            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "totalScore" to (profile.totalScore + safeScore).coerceAtMost(10_000_000L),
                    "coins" to (profile.coins + earnedCoins).coerceAtMost(1_000_000L),
                    "katlaWins" to (profile.katlaWins + winsDelta).coerceAtMost(100_000L),
                    "wordsSolved" to (profile.wordsSolved + wordsDelta).coerceAtMost(1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val sessionRef = userRef.collection("sessions").document()
            docPath = sessionRef.path
            val detailText = if (won) {
                "Katla: $targetWord ($attempts tebakan)"
            } else {
                "Katla: $targetWord (Belum berhasil)"
            }.take(60)
            sessionRef.set(
                mapOf(
                    "userId" to uid,
                    "mode" to GameMode.KATLA.wireName,
                    "score" to safeScore,
                    "wordsCount" to wordsDelta,
                    "detail" to detailText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
