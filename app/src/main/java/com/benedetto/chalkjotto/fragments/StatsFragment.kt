package com.benedetto.chalkjotto.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import com.benedetto.chalkjotto.R
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.BuildConfig
import com.benedetto.chalkjotto.databinding.FragmentStatsBinding
import com.benedetto.chalkjotto.database.gamerecord.GameMode
import com.benedetto.chalkjotto.database.gamerecord.GameRecord
import com.benedetto.chalkjotto.database.gamerecord.GuessHistogramEntry
import androidx.annotation.ColorRes
import com.benedetto.chalkjotto.definitions.ScaleOnTouch
import com.benedetto.chalkjotto.definitions.Sound.tapSound
import com.benedetto.chalkjotto.definitions.getThemeFont
import com.benedetto.chalkjotto.definitions.secondsToTimeDisplay
import com.patrykandpatrick.vico.views.cartesian.CartesianChart
import com.patrykandpatrick.vico.views.cartesian.CartesianChartView
import com.patrykandpatrick.vico.views.cartesian.ScrollHandler
import com.patrykandpatrick.vico.views.cartesian.Zoom
import com.patrykandpatrick.vico.views.cartesian.ZoomHandler
import com.patrykandpatrick.vico.views.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.views.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.views.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.views.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.views.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.views.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.views.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.views.cartesian.data.columnModel
import com.patrykandpatrick.vico.views.cartesian.data.lineModel
import com.patrykandpatrick.vico.views.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.views.common.Fill
import com.patrykandpatrick.vico.views.common.component.LineComponent
import com.patrykandpatrick.vico.views.common.component.ShapeComponent
import com.patrykandpatrick.vico.views.common.component.TextComponent
import com.patrykandpatrick.vico.views.common.data.ExtraStore
import com.patrykandpatrick.vico.views.common.shape.CorneredShape
import kotlinx.coroutines.launch

private val xLabelsKey = ExtraStore.Key<List<String>>()
private val winFlagsKey = ExtraStore.Key<List<Boolean>>()

class StatsFragment : Fragment() {

    private fun color(@ColorRes id: Int) = lazy { ContextCompat.getColor(requireContext(), id) }

    private val chartWhite by color(R.color.white)
    private val chartWhiteFaint by color(R.color.whiteFaint)
    private val colorWin by color(R.color.colorLetterYes)
    private val colorLoss by color(R.color.colorLetterNo)

    private lateinit var binding: FragmentStatsBinding
    private val viewModel: StatsViewModel by viewModels()

    private val histogramProducer = CartesianChartModelProducer()
    private val guessesProducer = CartesianChartModelProducer()
    private val timeProducer = CartesianChartModelProducer()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentStatsBinding.inflate(layoutInflater, container, false)

        setupFilterChips()
        setupCharts()
        val filters = viewModel.filters.value
        updateHighlight(diffChips, filters.difficulty)
        updateHighlight(lenChips, filters.wordLength)
        updateModeHighlight(filters.mode)
        binding.chipHideLosses.alpha = if (filters.hideLosses) 1.0f else 0.5f

        if (BuildConfig.DEBUG) {
            binding.tvTitle.setOnLongClickListener {
                viewModel.seedTestData()
                true
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                binding.tvTotalGames.text = state.totalGames.toString()
                binding.tvWinRate.text = "${state.winRatePct}%"
                binding.tvAvgGuesses.text = state.avgGuesses?.let { "%.1f".format(it) } ?: "—"
                binding.tvAvgTime.text =
                    state.avgSeconds?.let { secondsToTimeDisplay(it.toLong()) } ?: "—"
                updateHistogramChart(state.guessHistogram)
                updateTrendChart(binding.lineChartGuesses, binding.tvNoDataGuesses, guessesProducer, state.trendRecords, state.guessesTrend) { it.numGuesses }
                updateTrendChart(binding.lineChartTime, binding.tvNoDataTime, timeProducer, state.trendRecords, state.timeTrend) { it.numSeconds }
            }
        }

        return binding.root
    }

    private val diffChips by lazy {
        listOf(
            binding.chipDiffAll to null,
            binding.chipDiffNormal to 0,
            binding.chipDiffHard to 1,
            binding.chipDiffInsane to 2
        )
    }
    private val lenChips by lazy {
        listOf(
            binding.chipLenAll to null,
            binding.chipLen4 to 4,
            binding.chipLen5 to 5,
            binding.chipLen6 to 6,
            binding.chipLen7 to 7
        )
    }

    private val modeChips by lazy {
        listOf(
            binding.chipModeClassic to GameMode.CLASSIC,
            binding.chipModeChallenge to GameMode.CHALLENGE
        )
    }

    /** Challenge boards block new guesses, so their guess counts are wrong attempts. */
    private fun updateModeHighlight(selected: Int) {
        updateHighlight(modeChips, selected)
        val challenge = selected == GameMode.CHALLENGE
        binding.tvLabelAvgGuesses.setText(if (challenge) R.string.stats_avg_wrong_guesses else R.string.stats_avg_guesses)
        binding.tvGuessesChartTitle.setText(if (challenge) R.string.stats_wrong_guesses_chart_title else R.string.stats_guesses_chart_title)
        binding.tvGuessesHistogramTitle.setText(if (challenge) R.string.stats_wrong_guesses_histogram else R.string.stats_chart_histogram)
    }

    private fun updateHighlight(chips: List<Pair<View, Any?>>, selected: Any?) {
        chips.forEach { [chip, value] -> chip.alpha = if (value == selected) 1.0f else 0.5f }
    }

    private fun <T> setupChips(chips: List<Pair<View, T>>, onSelect: (T) -> Unit) {
        chips.forEach { [chip, value] ->
            chip.setOnTouchListener(ScaleOnTouch)
            chip.setOnClickListener {
                tapSound()
                onSelect(value)
            }
        }
    }

    private fun setupFilterChips() {
        binding.chipHideLosses.setOnTouchListener(ScaleOnTouch)
        binding.chipHideLosses.setOnClickListener {
            tapSound()
            val hide = !viewModel.filters.value.hideLosses
            viewModel.updateFilters { it.copy(hideLosses = hide) }
            binding.chipHideLosses.alpha = if (hide) 1.0f else 0.5f
        }

        setupChips(modeChips) { value ->
            viewModel.updateFilters { it.copy(mode = value) }
            updateModeHighlight(value)
        }
        setupChips(diffChips) { value ->
            viewModel.updateFilters { it.copy(difficulty = value) }
            updateHighlight(diffChips, value)
        }
        setupChips(lenChips) { value ->
            viewModel.updateFilters { it.copy(wordLength = value) }
            updateHighlight(lenChips, value)
        }
    }

    private fun axisLabel(): TextComponent {
        return TextComponent(
            color = chartWhite,
            typeface = getThemeFont(requireContext())
        )
    }

    // PointProvider that colors each point green (win) or red (loss) via ExtraStore
    private fun winLossPointProvider() = object : LineCartesianLayer.PointProvider {
        private val winPoint = LineCartesianLayer.Point(
            ShapeComponent(fill = Fill(colorWin), shape = CorneredShape.rounded(allPercent = 100)),
            sizeDp = 10f,
        )
        private val lossPoint = LineCartesianLayer.Point(
            ShapeComponent(fill = Fill(colorLoss), shape = CorneredShape.rounded(allPercent = 100)),
            sizeDp = 10f,
        )

        override fun getPoint(
            entry: LineCartesianLayerModel.Entry,
            seriesIndex: Int,
            extraStore: ExtraStore,
        ): LineCartesianLayer.Point? {
            val isWin = extraStore.getOrNull(winFlagsKey)?.getOrNull(entry.x.toInt()) ?: true
            return if (isWin) winPoint else lossPoint
        }

        override fun getLargestPoint(extraStore: ExtraStore) = winPoint
    }

    private fun setupCharts() {
        val xLabelFormatter = CartesianValueFormatter { context, x, _ ->
            context.model.extraStore.getOrNull(xLabelsKey)?.getOrNull(x.toInt()) ?: x.toInt()
                .toString()
        }
        val timeLabelFormatter = CartesianValueFormatter { _, x, _ ->
            secondsToTimeDisplay(x.toLong())
        }

        val axisLine = LineComponent(fill = Fill(chartWhite), thicknessDp = 1.5f)
        val axisTick = LineComponent(fill = Fill(chartWhite), thicknessDp = 1.5f)
        val guideline = LineComponent(fill = Fill(chartWhiteFaint), thicknessDp = 1f)
        val noScrollZoom = ZoomHandler(
            zoomEnabled = false,
            initialZoom = Zoom.Content,
            minZoom = Zoom.Content,
            maxZoom = Zoom.Content
        )

        fun startAxis(valueFormatter: CartesianValueFormatter = CartesianValueFormatter.decimal()) =
            VerticalAxis.start(
                label = axisLabel(),
                line = axisLine,
                tick = axisTick,
                tickLengthDp = 4f,
                guideline = guideline,
                valueFormatter = valueFormatter,
            )

        fun CartesianChartView.setup(chart: CartesianChart, producer: CartesianChartModelProducer) {
            this.chart = chart
            modelProducer = producer
            scrollHandler = ScrollHandler(scrollEnabled = false)
            zoomHandler = noScrollZoom
        }

        binding.barChartGuesses.setup(
            CartesianChart(
                ColumnCartesianLayer(
                    ColumnCartesianLayer.ColumnProvider.series(
                        LineComponent(
                            fill = Fill(chartWhite),
                            thicknessDp = 16f,
                            shape = CorneredShape.rounded(allPercent = 20),
                            strokeFill = Fill(chartWhiteFaint),
                            strokeThicknessDp = 2f,
                        )
                    )
                ),
                startAxis = startAxis(),
                bottomAxis = HorizontalAxis.bottom(
                    label = axisLabel(),
                    line = axisLine,
                    tick = axisTick,
                    tickLengthDp = 4f,
                    valueFormatter = xLabelFormatter,
                ),
            ),
            histogramProducer,
        )

        val dataLine = LineCartesianLayer.Line(
            fill = LineCartesianLayer.LineFill.single(Fill(chartWhiteFaint)),
            stroke = LineCartesianLayer.LineStroke.Dashed(
                thicknessDp = 1f,
                dashLengthDp = 8f,
                gapLengthDp = 4f
            ),
            pointProvider = winLossPointProvider(),
        )
        val regressionLine = LineCartesianLayer.Line(
            fill = LineCartesianLayer.LineFill.single(Fill(chartWhite)),
            stroke = LineCartesianLayer.LineStroke.Continuous(thicknessDp = 2f),
        )

        binding.lineChartGuesses.setup(
            CartesianChart(
                LineCartesianLayer(LineCartesianLayer.LineProvider.series(dataLine, regressionLine)),
                startAxis = startAxis(),
            ),
            guessesProducer,
        )
        binding.lineChartTime.setup(
            CartesianChart(
                LineCartesianLayer(LineCartesianLayer.LineProvider.series(dataLine, regressionLine)),
                startAxis = startAxis(timeLabelFormatter),
            ),
            timeProducer,
        )
    }

    private fun updateHistogramChart(histogram: List<GuessHistogramEntry>) {
        showChart(binding.barChartGuesses, binding.tvNoDataHistogram, histogram.isNotEmpty())
        if (histogram.isEmpty()) return
        viewLifecycleOwner.lifecycleScope.launch {
            histogramProducer.runTransaction {
                columnModel {
                    series(
                        x = histogram.map { it.numGuesses },
                        y = histogram.map { it.count })
                }
                extras { it[xLabelsKey] = histogram.map { e -> e.numGuesses.toString() } }
            }
        }
    }

    /** An empty model can't be drawn, so an empty chart is swapped for a "no data" label instead of keeping stale points. */
    private fun showChart(chart: View, noData: View, hasData: Boolean) {
        chart.visibility = if (hasData) View.VISIBLE else View.INVISIBLE
        noData.visibility = if (hasData) View.GONE else View.VISIBLE
    }

    private fun updateTrendChart(
        chart: View,
        noData: View,
        producer: CartesianChartModelProducer,
        records: List<GameRecord>,
        trend: LinearTrend?,
        y: (GameRecord) -> Number,
    ) {
        showChart(chart, noData, records.isNotEmpty())
        if (records.isEmpty()) return
        viewLifecycleOwner.lifecycleScope.launch {
            producer.runTransaction {
                lineModel {
                    series(y = records.map(y))
                    if (trend != null) series(
                        x = listOf(trend.x0, trend.x1),
                        y = listOf(trend.y0, trend.y1)
                    )
                }
                extras { it[winFlagsKey] = records.map { r -> r.didWin } }
            }
        }
    }
}
