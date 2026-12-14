package com.benedetto.chalkjotto.fragments

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.gamerecord.GameMode
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.database.gamerecord.GuessHistogramEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class LinearTrend(val x0: Double, val y0: Double, val x1: Double, val y1: Double)

data class StatsUiState(
    val totalGames: Int = 0,
    val winRatePct: Int = 0,
    val avgGuesses: Float? = null,
    val avgSeconds: Float? = null,
    val guessHistogram: List<GuessHistogramEntry> = emptyList(),
    val trendRecords: List<GameRecord> = emptyList(),
    val guessesTrend: LinearTrend? = null,
    val timeTrend: LinearTrend? = null,
)

fun linearTrend(values: List<Double>): LinearTrend? {
    if (values.size < 2) return null
    val n = values.size.toDouble()
    val xMean = (values.indices.sumOf { it.toDouble() }) / n
    val yMean = values.sum() / n
    val num = values.indices.sumOf { (it - xMean) * (values[it] - yMean) }
    val den = values.indices.sumOf { (it - xMean) * (it - xMean) }
    if (den == 0.0) return null
    val slope = num / den
    val intercept = yMean - slope * xMean
    val x0 = 0.0
    val x1 = values.size - 1.0
    return LinearTrend(x0, intercept + slope * x0, x1, intercept + slope * x1)
}

class StatsViewModel(application: Application) : AndroidViewModel(application) {

    data class Filters(
        val difficulty: Int? = null,
        val wordLength: Int? = null,
        val mode: Int = GameMode.CLASSIC,
        /** Trend charts only: totals, win rate and averages always cover every game. */
        val hideLosses: Boolean = false,
    )

    private val dao = AppDatabase.getInstance(application).gameRecordDao()

    private val _filters = MutableStateFlow(Filters())
    val filters: StateFlow<Filters> = _filters
    private val refreshTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<StatsUiState> = combine(_filters, refreshTrigger) { f, _ -> f }
        .mapLatest(::load)
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, StatsUiState())

    fun updateFilters(transform: (Filters) -> Filters) = _filters.update(transform)

    private suspend fun load(f: Filters): StatsUiState {
        val summary = dao.getSummary(f.difficulty, f.wordLength, f.mode)
        val histogram = dao.getGuessHistogram(f.difficulty, f.wordLength, f.mode)
        val trend = dao.getRecentRecords(f.difficulty, f.wordLength, f.mode, f.hideLosses).reversed()
        val winRatePct =
            if (summary.totalGames > 0) (summary.wins * 100) / summary.totalGames else 0
        return StatsUiState(
            totalGames = summary.totalGames,
            winRatePct = winRatePct,
            avgGuesses = summary.avgGuesses,
            avgSeconds = summary.avgSeconds,
            guessHistogram = histogram,
            trendRecords = trend,
            guessesTrend = linearTrend(trend.map { it.numGuesses.toDouble() }),
            timeTrend = linearTrend(trend.map { it.numSeconds.toDouble() }),
        )
    }

    fun seedTestData() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val dayMs = 24 * 60 * 60 * 1000L
            repeat(50) { i ->
                dao.insert(
                    GameRecord(
                        timestamp = now - i * dayMs / 3, // progressively older data
                        difficulty = Random.nextInt(3),
                        wordLength = Random.nextInt(4, 8),
                        numGuesses = randomLongBinomial(3, 30L + i),
                        numSeconds = randomLongBinomial(30, 60L + (i * 5)),
                        didWin = Random.nextFloat() > 0.3f
                    )
                )
            }
            refreshTrigger.update { it + 1 }
        }
    }

    private fun randomLongBinomial(start: Long, end: Long): Long {
        val s = start / 3
        val e = end / 3
        return Random.nextLong(s, e) + Random.nextLong(s, e) + Random.nextLong(s, e)
    }
}
