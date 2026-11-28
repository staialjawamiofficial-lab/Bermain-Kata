package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.GameRepository
import com.example.data.model.GameSession
import com.example.data.model.PlayerProfile
import com.example.data.model.UiState
import com.example.data.wordbank.AdventureLevel
import com.example.data.wordbank.BlitzPuzzle
import com.example.data.wordbank.IndonesianWordBank
import com.example.data.wordbank.WordEntry
import com.example.ui.components.KatlaLetterStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdventureUiState(
    val level: AdventureLevel = IndonesianWordBank.adventureLevels.first(),
    val rackLetters: List<Char> = IndonesianWordBank.adventureLevels.first().letters.shuffled(),
    val selectedIndices: List<Int> = emptyList(),
    val solvedWords: Set<String> = emptySet(),
    val revealedHints: Map<String, Set<Int>> = emptyMap(),
    val bonusWords: Set<String> = emptySet(),
    val streak: Int = 0,
    val roundScore: Int = 0,
    val feedbackMessage: String? = null,
    val isFeedbackPositive: Boolean = true,
    val isLevelCompleted: Boolean = false
) {
    val activeWord: String
        get() = selectedIndices.mapNotNull { rackLetters.getOrNull(it) }.joinToString("")
}

enum class BlitzPhase { READY, PLAYING, FINISHED }

data class BlitzUiState(
    val phase: BlitzPhase = BlitzPhase.READY,
    val secondsLeft: Int = 60,
    val currentPuzzle: BlitzPuzzle = IndonesianWordBank.blitzPuzzles.first(),
    val rackLetters: List<Char> = emptyList(),
    val selectedIndices: List<Int> = emptyList(),
    val score: Int = 0,
    val wordsSolvedCount: Int = 0,
    val streak: Int = 0,
    val feedbackMessage: String? = null,
    val isFeedbackPositive: Boolean = true,
    val solvedHistory: List<String> = emptyList()
) {
    val activeWord: String
        get() = selectedIndices.mapNotNull { rackLetters.getOrNull(it) }.joinToString("")
}

data class KatlaRow(
    val letters: String = "",
    val statuses: List<KatlaLetterStatus> = List(5) { KatlaLetterStatus.EMPTY }
)

data class KatlaUiState(
    val targetEntry: WordEntry = IndonesianWordBank.katlaTargets.first(),
    val rows: List<KatlaRow> = List(6) { KatlaRow() },
    val currentRow: Int = 0,
    val currentGuess: String = "",
    val keyStatuses: Map<Char, KatlaLetterStatus> = emptyMap(),
    val isFinished: Boolean = false,
    val isWon: Boolean = false,
    val showClue: Boolean = false,
    val feedbackMessage: String? = null
)

class GameViewModel(
    private val repository: GameRepository,
    private val currentUserId: String,
    private val initialDisplayName: String
) : ViewModel() {

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    val profileState: StateFlow<UiState<PlayerProfile?>> = repository.observeProfile(currentUserId)
        .map<PlayerProfile?, UiState<PlayerProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing profile", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat profil pemain"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val sessionsState: StateFlow<UiState<List<GameSession>>> = repository.observeSessions(currentUserId)
        .map<List<GameSession>, UiState<List<GameSession>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing sessions", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat bermain"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _adventureState = MutableStateFlow(createAdventureState(1))
    val adventureState: StateFlow<AdventureUiState> = _adventureState.asStateFlow()

    private val _blitzState = MutableStateFlow(BlitzUiState())
    val blitzState: StateFlow<BlitzUiState> = _blitzState.asStateFlow()

    private val _katlaState = MutableStateFlow(createKatlaState())
    val katlaState: StateFlow<KatlaUiState> = _katlaState.asStateFlow()

    private var blitzTimerJob: Job? = null
    private var blitzDeck: MutableList<BlitzPuzzle> = mutableListOf()
    private var katlaDeckIndex = 0
    private val shuffledKatlaTargets = IndonesianWordBank.katlaTargets.shuffled()

    init {
        viewModelScope.launch {
            val res = repository.ensureProfileExists(initialDisplayName)
            res.onFailure { err ->
                _syncError.value = err.localizedMessage ?: "Gagal membuat profil cloud."
            }
        }
        _katlaState.value = createKatlaState()
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    private fun currentProfileOrDefault(): PlayerProfile {
        val current = (profileState.value as? UiState.Success)?.data
        return current ?: PlayerProfile(
            userId = currentUserId,
            displayName = initialDisplayName.ifBlank { "Pemain Kata" }
        )
    }

    // ==================== ADVENTURE MODE ====================

    private fun createAdventureState(levelNumber: Int): AdventureUiState {
        val level = IndonesianWordBank.adventureLevels.firstOrNull { it.number == levelNumber }
            ?: IndonesianWordBank.adventureLevels.first()
        return AdventureUiState(
            level = level,
            rackLetters = level.letters.shuffled()
        )
    }

    fun startAdventureLevel(levelNumber: Int) {
        _adventureState.value = createAdventureState(levelNumber)
    }

    fun tapAdventureLetter(index: Int) {
        _adventureState.update { state ->
            if (state.isLevelCompleted || index in state.selectedIndices || index !in state.rackLetters.indices) {
                state
            } else {
                state.copy(
                    selectedIndices = state.selectedIndices + index,
                    feedbackMessage = null
                )
            }
        }
    }

    fun backspaceAdventure() {
        _adventureState.update { state ->
            if (state.selectedIndices.isEmpty()) state
            else state.copy(selectedIndices = state.selectedIndices.dropLast(1), feedbackMessage = null)
        }
    }

    fun clearAdventureWord() {
        _adventureState.update { it.copy(selectedIndices = emptyList(), feedbackMessage = null) }
    }

    fun shuffleAdventureRack() {
        _adventureState.update { state ->
            state.copy(
                rackLetters = state.rackLetters.shuffled(),
                selectedIndices = emptyList(),
                feedbackMessage = null
            )
        }
    }

    fun submitAdventureWord() {
        val state = _adventureState.value
        if (state.isLevelCompleted) return
        val candidate = state.activeWord.uppercase()
        if (candidate.length < 3) {
            _adventureState.update {
                it.copy(
                    selectedIndices = emptyList(),
                    feedbackMessage = "Minimal 3 huruf untuk membentuk kata.",
                    isFeedbackPositive = false
                )
            }
            return
        }

        val targetWords = state.level.targets.map { it.word }.toSet()
        when {
            candidate in state.solvedWords -> {
                _adventureState.update {
                    it.copy(
                        selectedIndices = emptyList(),
                        feedbackMessage = "Kata $candidate sudah ditemukan!",
                        isFeedbackPositive = false
                    )
                }
            }
            candidate in targetWords -> {
                val nextSolved = state.solvedWords + candidate
                val nextStreak = state.streak + 1
                val points = candidate.length * 15 + (nextStreak - 1) * 5
                val nextScore = state.roundScore + points
                val allSolved = nextSolved.size == targetWords.size

                _adventureState.update {
                    it.copy(
                        selectedIndices = emptyList(),
                        solvedWords = nextSolved,
                        streak = nextStreak,
                        roundScore = nextScore,
                        isLevelCompleted = allSolved,
                        feedbackMessage = if (allSolved) {
                            "Hebat! Semua kata di Level ${state.level.number} selesai!"
                        } else {
                            "Tepat! +$points poin ($candidate)"
                        },
                        isFeedbackPositive = true
                    )
                }

                if (allSolved) {
                    val bonusCoins = 20L + (state.bonusWords.size * 5L)
                    val totalLevelScore = nextScore.toLong() + (state.bonusWords.size * 10L)
                    val profile = currentProfileOrDefault()
                    viewModelScope.launch {
                        val result = repository.recordAdventureCompletion(
                            profile = profile,
                            levelNumber = state.level.number,
                            levelTitle = state.level.title,
                            earnedScore = totalLevelScore,
                            earnedCoins = bonusCoins,
                            wordsCount = (nextSolved.size + state.bonusWords.size).toLong(),
                            maxAvailableLevel = IndonesianWordBank.adventureLevels.size
                        )
                        result.onFailure { err ->
                            _syncError.value = err.localizedMessage ?: "Gagal menyimpan progres level."
                        }
                    }
                }
            }
            candidate in IndonesianWordBank.bonusAndValidWords &&
                IndonesianWordBank.canFormWord(candidate, state.level.letters) -> {
                if (candidate in state.bonusWords) {
                    _adventureState.update {
                        it.copy(
                            selectedIndices = emptyList(),
                            feedbackMessage = "Kata bonus $candidate sudah tercatat.",
                            isFeedbackPositive = false
                        )
                    }
                } else {
                    _adventureState.update {
                        it.copy(
                            selectedIndices = emptyList(),
                            bonusWords = it.bonusWords + candidate,
                            roundScore = it.roundScore + 10,
                            feedbackMessage = "Kata Bonus! $candidate (+10 poin & +5 koin)",
                            isFeedbackPositive = true
                        )
                    }
                }
            }
            else -> {
                _adventureState.update {
                    it.copy(
                        selectedIndices = emptyList(),
                        streak = 0,
                        feedbackMessage = "Kata \"$candidate\" belum terdaftar di level ini.",
                        isFeedbackPositive = false
                    )
                }
            }
        }
    }

    fun useAdventureHint() {
        val state = _adventureState.value
        if (state.isLevelCompleted) return
        val profile = currentProfileOrDefault()
        val hintCost = 20L
        if (profile.coins < hintCost) {
            _adventureState.update {
                it.copy(
                    feedbackMessage = "Koin tidak cukup (butuh $hintCost koin). Selesaikan kata bonus atau mode lain!",
                    isFeedbackPositive = false
                )
            }
            return
        }

        val unrevealedTarget = state.level.targets.firstOrNull { entry ->
            if (entry.word in state.solvedWords) false
            else {
                val revealed = state.revealedHints[entry.word] ?: emptySet()
                revealed.size < entry.word.length
            }
        } ?: return

        val currentRevealed = state.revealedHints[unrevealedTarget.word] ?: emptySet()
        val nextIndex = (unrevealedTarget.word.indices).firstOrNull { it !in currentRevealed } ?: return
        val updatedMap = state.revealedHints.toMutableMap()
        updatedMap[unrevealedTarget.word] = currentRevealed + nextIndex

        _adventureState.update {
            it.copy(
                revealedHints = updatedMap,
                feedbackMessage = "Petunjuk dibuka: huruf ke-${nextIndex + 1} adalah '${unrevealedTarget.word[nextIndex]}'",
                isFeedbackPositive = true
            )
        }

        viewModelScope.launch {
            val result = repository.spendCoins(profile.coins, hintCost)
            result.onFailure { err ->
                _syncError.value = err.localizedMessage ?: "Gagal memperbarui koin petunjuk."
            }
        }
    }

    // ==================== BLITZ 60-SECOND MODE ====================

    fun startBlitzRound() {
        blitzTimerJob?.cancel()
        blitzDeck = IndonesianWordBank.blitzPuzzles.shuffled().toMutableList()
        val first = blitzDeck.removeAt(0)
        _blitzState.value = BlitzUiState(
            phase = BlitzPhase.PLAYING,
            secondsLeft = 60,
            currentPuzzle = first,
            rackLetters = first.word.toList().shuffled()
        )
        blitzTimerJob = viewModelScope.launch {
            while (_blitzState.value.secondsLeft > 0 && _blitzState.value.phase == BlitzPhase.PLAYING) {
                delay(1000L)
                _blitzState.update { st ->
                    val next = (st.secondsLeft - 1).coerceAtLeast(0)
                    st.copy(secondsLeft = next)
                }
            }
            if (_blitzState.value.phase == BlitzPhase.PLAYING) {
                finishBlitzRound()
            }
        }
    }

    fun tapBlitzLetter(index: Int) {
        _blitzState.update { state ->
            if (state.phase != BlitzPhase.PLAYING || index in state.selectedIndices || index !in state.rackLetters.indices) {
                state
            } else {
                val nextIndices = state.selectedIndices + index
                val formed = nextIndices.mapNotNull { state.rackLetters.getOrNull(it) }.joinToString("")
                if (formed.length == state.currentPuzzle.word.length) {
                    evaluateBlitzAttempt(state.copy(selectedIndices = nextIndices))
                } else {
                    state.copy(selectedIndices = nextIndices, feedbackMessage = null)
                }
            }
        }
    }

    fun backspaceBlitz() {
        _blitzState.update { state ->
            if (state.selectedIndices.isEmpty() || state.phase != BlitzPhase.PLAYING) state
            else state.copy(selectedIndices = state.selectedIndices.dropLast(1), feedbackMessage = null)
        }
    }

    fun skipBlitzPuzzle() {
        _blitzState.update { state ->
            if (state.phase != BlitzPhase.PLAYING) return@update state
            val nextPuzzle = drawNextBlitzPuzzle()
            state.copy(
                currentPuzzle = nextPuzzle,
                rackLetters = nextPuzzle.word.toList().shuffled(),
                selectedIndices = emptyList(),
                streak = 0,
                feedbackMessage = "Dilewati! Kata sebelumnya: ${state.currentPuzzle.word}",
                isFeedbackPositive = false
            )
        }
    }

    private fun evaluateBlitzAttempt(state: BlitzUiState): BlitzUiState {
        val candidate = state.activeWord
        val target = state.currentPuzzle.word
        val isMatch = candidate == target ||
            (candidate in IndonesianWordBank.bonusAndValidWords &&
                candidate.length == target.length &&
                IndonesianWordBank.canFormWord(candidate, state.rackLetters))
        return if (isMatch) {
            val nextStreak = state.streak + 1
            val points = candidate.length * 20 + (nextStreak - 1) * 10
            val nextPuzzle = drawNextBlitzPuzzle()
            state.copy(
                currentPuzzle = nextPuzzle,
                rackLetters = nextPuzzle.word.toList().shuffled(),
                selectedIndices = emptyList(),
                score = state.score + points,
                wordsSolvedCount = state.wordsSolvedCount + 1,
                streak = nextStreak,
                solvedHistory = state.solvedHistory + candidate,
                feedbackMessage = "Benar! $candidate (+$points poin)",
                isFeedbackPositive = true
            )
        } else {
            state.copy(
                selectedIndices = emptyList(),
                streak = 0,
                feedbackMessage = "Kurang tepat ($candidate), coba susun lagi!",
                isFeedbackPositive = false
            )
        }
    }

    private fun drawNextBlitzPuzzle(): BlitzPuzzle {
        if (blitzDeck.isEmpty()) {
            blitzDeck = IndonesianWordBank.blitzPuzzles.shuffled().toMutableList()
        }
        return blitzDeck.removeAt(0)
    }

    private fun finishBlitzRound() {
        blitzTimerJob?.cancel()
        val finalState = _blitzState.value
        _blitzState.update { it.copy(phase = BlitzPhase.FINISHED, selectedIndices = emptyList()) }
        val profile = currentProfileOrDefault()
        val earnedCoins = (finalState.wordsSolvedCount * 4L).coerceAtLeast(5L)
        viewModelScope.launch {
            val res = repository.recordBlitzSession(
                profile = profile,
                roundScore = finalState.score.toLong(),
                wordsFound = finalState.wordsSolvedCount.toLong(),
                earnedCoins = earnedCoins
            )
            res.onFailure { err ->
                _syncError.value = err.localizedMessage ?: "Gagal menyimpan skor Tantangan Kilat."
            }
        }
    }

    fun resetBlitzToReady() {
        blitzTimerJob?.cancel()
        _blitzState.value = BlitzUiState(phase = BlitzPhase.READY)
    }

    // ==================== KATLA (5-HURUF) MODE ====================

    private fun createKatlaState(): KatlaUiState {
        val target = shuffledKatlaTargets[katlaDeckIndex % shuffledKatlaTargets.size]
        katlaDeckIndex++
        return KatlaUiState(targetEntry = target)
    }

    fun startNewKatlaGame() {
        _katlaState.value = createKatlaState()
    }

    fun toggleKatlaClue() {
        _katlaState.update { it.copy(showClue = !it.showClue) }
    }

    fun tapKatlaKey(letter: Char) {
        _katlaState.update { state ->
            if (state.isFinished || state.currentGuess.length >= 5) return@update state
            val updatedGuess = state.currentGuess + letter.uppercaseChar()
            val updatedRows = state.rows.toMutableList()
            val statuses = List(5) { idx ->
                if (idx < updatedGuess.length) KatlaLetterStatus.TYPING else KatlaLetterStatus.EMPTY
            }
            updatedRows[state.currentRow] = KatlaRow(letters = updatedGuess, statuses = statuses)
            state.copy(currentGuess = updatedGuess, rows = updatedRows, feedbackMessage = null)
        }
    }

    fun backspaceKatla() {
        _katlaState.update { state ->
            if (state.isFinished || state.currentGuess.isEmpty()) return@update state
            val updatedGuess = state.currentGuess.dropLast(1)
            val updatedRows = state.rows.toMutableList()
            val statuses = List(5) { idx ->
                if (idx < updatedGuess.length) KatlaLetterStatus.TYPING else KatlaLetterStatus.EMPTY
            }
            updatedRows[state.currentRow] = KatlaRow(letters = updatedGuess, statuses = statuses)
            state.copy(currentGuess = updatedGuess, rows = updatedRows, feedbackMessage = null)
        }
    }

    fun submitKatlaGuess() {
        val state = _katlaState.value
        if (state.isFinished) return
        val guess = state.currentGuess.uppercase()
        if (guess.length < 5) {
            _katlaState.update { it.copy(feedbackMessage = "Masukkan 5 huruf terlebih dahulu.") }
            return
        }
        if (guess !in IndonesianWordBank.bonusAndValidWords) {
            _katlaState.update {
                it.copy(feedbackMessage = "Kata \"$guess\" tidak ada di kamus 5 huruf.")
            }
            return
        }

        val target = state.targetEntry.word.uppercase()
        val cellStatuses = evaluateKatlaRow(guess, target)
        val updatedRows = state.rows.toMutableList()
        updatedRows[state.currentRow] = KatlaRow(letters = guess, statuses = cellStatuses)

        val updatedKeys = state.keyStatuses.toMutableMap()
        guess.forEachIndexed { idx, ch ->
            val incomingStatus = cellStatuses[idx]
            val existingStatus = updatedKeys[ch]
            if (priorityOf(incomingStatus) > priorityOf(existingStatus)) {
                updatedKeys[ch] = incomingStatus
            }
        }

        val won = guess == target
        val outOfTries = !won && state.currentRow >= 5
        val finished = won || outOfTries

        _katlaState.value = state.copy(
            rows = updatedRows,
            currentRow = if (finished) state.currentRow else state.currentRow + 1,
            currentGuess = "",
            keyStatuses = updatedKeys,
            isFinished = finished,
            isWon = won,
            feedbackMessage = when {
                won -> "Luar biasa! Kamu menebak $target dalam ${state.currentRow + 1} percobaan!"
                outOfTries -> "Kesempatan habis. Kata yang dicari adalah $target."
                else -> null
            }
        )

        if (finished) {
            val attemptsUsed = state.currentRow + 1
            val earnedScore = if (won) ((7 - attemptsUsed) * 35L) else 10L
            val earnedCoins = if (won) 15L else 3L
            val profile = currentProfileOrDefault()
            viewModelScope.launch {
                val res = repository.recordKatlaResult(
                    profile = profile,
                    won = won,
                    earnedScore = earnedScore,
                    earnedCoins = earnedCoins,
                    targetWord = target,
                    attempts = attemptsUsed
                )
                res.onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Gagal menyimpan hasil Tebak Kata."
                }
            }
        }
    }

    private fun priorityOf(status: KatlaLetterStatus?): Int = when (status) {
        KatlaLetterStatus.CORRECT -> 4
        KatlaLetterStatus.PRESENT -> 3
        KatlaLetterStatus.ABSENT -> 2
        KatlaLetterStatus.TYPING -> 1
        KatlaLetterStatus.EMPTY, null -> 0
    }

    private fun evaluateKatlaRow(guess: String, target: String): List<KatlaLetterStatus> {
        val result = MutableList(5) { KatlaLetterStatus.ABSENT }
        val remainingTargetCounts = mutableMapOf<Char, Int>()
        for (i in 0 until 5) {
            if (guess[i] == target[i]) {
                result[i] = KatlaLetterStatus.CORRECT
            } else {
                val tc = target[i]
                remainingTargetCounts[tc] = (remainingTargetCounts[tc] ?: 0) + 1
            }
        }
        for (i in 0 until 5) {
            if (result[i] == KatlaLetterStatus.CORRECT) continue
            val gc = guess[i]
            val avail = remainingTargetCounts[gc] ?: 0
            if (avail > 0) {
                result[i] = KatlaLetterStatus.PRESENT
                remainingTargetCounts[gc] = avail - 1
            }
        }
        return result
    }

    override fun onCleared() {
        super.onCleared()
        blitzTimerJob?.cancel()
    }

    private companion object {
        const val TAG = "GameVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
