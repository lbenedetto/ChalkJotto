package com.benedetto.chalkjotto.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.benedetto.chalkjotto.BuildConfig
import com.benedetto.chalkjotto.R
import com.benedetto.chalkjotto.database.AppDatabase
import com.benedetto.chalkjotto.database.achievement.Achievement
import com.benedetto.chalkjotto.database.achievement.AchievementId
import com.benedetto.chalkjotto.database.gamerecord.GameMode
import com.benedetto.chalkjotto.definitions.AchievementCell
import com.benedetto.chalkjotto.definitions.AchievementPopup
import com.benedetto.chalkjotto.definitions.ChalkStars
import com.benedetto.chalkjotto.definitions.Difficulty
import com.benedetto.chalkjotto.definitions.getThemeFont
import com.benedetto.chalkjotto.definitions.secondsToTimeDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val lengths = listOf(4, 5, 6, 7)

private data class SelectedAchievement(val id: AchievementId, val difficulty: Int = -1, val length: Int = -1)

class AchievementsFragment : Fragment() {


    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val composeView = ComposeView(requireContext())

        var unlocked by mutableStateOf(emptySet<Achievement>())

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val result = AppDatabase.getInstance(requireContext())
                .achievementDao()
                .getAll()
                .toSet()
            launch(Dispatchers.Main) { unlocked = result }
        }

        val themeFontFamily = FontFamily(getThemeFont(requireContext()))

        composeView.setContent {
            AchievementsScreen(unlocked, themeFontFamily)
        }

        return composeView
    }
}

@Composable
private fun AchievementsScreen(unlocked: Set<Achievement>, fontFamily: FontFamily) {
    var selected by remember { mutableStateOf<SelectedAchievement?>(null) }
    selected?.let {
        AchievementDetailsDialog(it, unlocked, fontFamily, onDismiss = { selected = null })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.achievements_title),
            fontSize = 24.sp,
            fontFamily = fontFamily,
            color = colorResource(R.color.white),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        )

        SectionHeader(R.string.special, fontFamily)
        SpecialGrid(unlocked, fontFamily, onSelect = { selected = it })

        AchievementId.entries.filter { !it.isUnique }.forEach { achievementId ->
            SectionHeader(achievementId.sectionTitle, fontFamily)
            AchievementGrid(achievementId, unlocked, fontFamily, onSelect = { selected = it })
        }
    }
}

@Composable
private fun SectionHeader(text: Int, fontFamily: FontFamily) {
    Text(
        text = stringResource(text),
        fontSize = 16.sp,
        fontFamily = fontFamily,
        color = colorResource(R.color.white),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp)
    )
}

/**
 * Grid layout:
 *
 *         [  4  ][  5  ][  6  ][  7  ]
 * Normal  [ icon][ icon][ icon][ icon]
 * Hard    [ icon][ icon][ icon][ icon]
 * Insane  [ icon][ icon][ icon][ icon]
 */
@Composable
private fun AchievementGrid(
    tier: AchievementId,
    unlocked: Set<Achievement>,
    fontFamily: FontFamily,
    onSelect: (SelectedAchievement) -> Unit,
) {
    val labelWidth = 64.dp

    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        // Header row: blank corner + length labels
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(labelWidth))
            for (len in lengths) {
                Text(
                    text = len.toString(),
                    fontSize = 13.sp,
                    fontFamily = fontFamily,
                    color = colorResource(R.color.white),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Difficulty.entries.forEach { difficulty ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(difficulty.displayName),
                    fontSize = 13.sp,
                    fontFamily = fontFamily,
                    color = colorResource(R.color.white),
                    modifier = Modifier.width(labelWidth)
                )
                for (len in lengths) {
                    val all = if (tier.isTiered) {
                        AchievementId.TIERS.map { Achievement(tier, difficulty.ordinal, len, it) }
                    } else {
                        listOf(Achievement(tier, difficulty.ordinal, len))
                    }
                    val best = all.lastOrNull { unlocked.contains(it) }
                    AchievementCell(
                        achievementId = tier,
                        difficulty = difficulty.ordinal,
                        length = len,
                        isUnlocked = best != null,
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                        tier = best?.tier ?: -1,
                        onClick = { onSelect(SelectedAchievement(tier, difficulty.ordinal, len)) },
                        onLongPress = if (BuildConfig.DEBUG) {
                            { AchievementPopup.enqueue(all) }
                        } else null
                    )
                }
            }
        }
    }
}

private const val SPECIAL_COLUMNS = 4

/** Unique achievements, wrapped into rows as wide as the length columns of the grids below. */
@Composable
private fun SpecialGrid(
    unlocked: Set<Achievement>,
    fontFamily: FontFamily,
    onSelect: (SelectedAchievement) -> Unit,
) {
    val rows = AchievementId.entries.filter { it.isUnique }
        .map { Achievement(it) }
        .chunked(SPECIAL_COLUMNS)

    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        rows.forEach { row ->
            SpecialRow(row, unlocked, fontFamily, onSelect)
        }
    }
}

@Composable
private fun SpecialRow(
    achievements: List<Achievement>,
    unlocked: Set<Achievement>,
    fontFamily: FontFamily,
    onSelect: (SelectedAchievement) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        achievements.forEach { achievement ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AchievementCell(
                    achievementId = achievement.id,
                    difficulty = -1,
                    length = -1,
                    isUnlocked = unlocked.contains(achievement),
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    onClick = { onSelect(SelectedAchievement(achievement.id)) },
                    onLongPress = if (BuildConfig.DEBUG) {
                        { AchievementPopup.enqueue(listOf(achievement)) }
                    } else null
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(achievement.id.shortDescription),
                    fontSize = 12.sp,
                    fontFamily = fontFamily,
                    color = colorResource(R.color.white),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(4.dp)
                )
            }
        }
        // keep cells the same width on a short last row
        repeat(SPECIAL_COLUMNS - achievements.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}


@Composable
private fun AchievementDetailsDialog(
    selected: SelectedAchievement,
    unlocked: Set<Achievement>,
    fontFamily: FontFamily,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val id = selected.id
    val untiered = Achievement(id, selected.difficulty, selected.length)
    val levels = if (id.isTiered) {
        AchievementId.TIERS.map { Achievement(id, selected.difficulty, selected.length, it) }
    } else {
        listOf(untiered)
    }
    val best = levels.lastOrNull { unlocked.contains(it) }
    val white = colorResource(R.color.white)
    val shape = RoundedCornerShape(7.dp)

    val personalBest by produceState<MonoText?>(null, selected, resources) {
        value = withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(context).gameRecordDao()
            when (id) {
                AchievementId.FAST -> dao.getFastestTime(selected.difficulty, selected.length, GameMode.CLASSIC)
                    ?.let { secondsToTimeDisplay(it) }
                    ?.let { MonoText(resources.getString(R.string.achievement_best_time, it), it) }
                AchievementId.EFFICIENT -> dao.getFewestGuesses(selected.difficulty, selected.length, GameMode.CLASSIC)
                    ?.let { MonoText(resources.getString(R.string.achievement_best_guesses, it)) }
                AchievementId.CHALLENGE -> AppDatabase.getInstance(context).solvedChallengeDao()
                    .solvedTargets(selected.length, selected.difficulty).size
                    .let { MonoText(resources.getString(R.string.achievement_challenges_solved, it)) }
                else -> null
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(3.dp, white, shape)
        ) {
            Image(
                painter = painterResource(R.drawable.green_chalkboard),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AchievementCell(
                    achievementId = id,
                    difficulty = selected.difficulty,
                    length = selected.length,
                    isUnlocked = best != null,
                    modifier = Modifier.size(72.dp),
                    tier = best?.tier ?: -1
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = untiered.shortDescription(context),
                    fontSize = 20.sp,
                    fontFamily = fontFamily,
                    color = white,
                    textAlign = TextAlign.Center
                )
                if (best == null) {
                    Text(
                        text = stringResource(R.string.achievement_locked),
                        fontSize = 12.sp,
                        fontFamily = fontFamily,
                        color = white,
                        modifier = Modifier.alpha(0.6f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                when {
                    id.isUnique -> {
                        DetailText(stringResource(id.requirement))
                        if (best != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            DetailText(stringResource(id.longDescription), fontSize = 13, alpha = 0.7f)
                        }
                    }
                    id.isTiered -> levels.forEach { level ->
                        val alpha = if (unlocked.contains(level)) 0.4f else 1f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .alpha(alpha),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChalkStars(
                                count = level.tier + 1,
                                starSize = 14.dp,
                                modifier = Modifier.width(48.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            DetailText(
                                level.longDescription(context),
                                monospaced = level.thresholdTime,
                                textAlign = TextAlign.Start,
                                textDecoration = if (unlocked.contains(level)) TextDecoration.LineThrough else null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> DetailText(untiered.longDescription(context))
                }

                personalBest?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    DetailText(it.text, fontSize = 13, monospaced = it.monospaced)
                }
            }
        }
    }
}

private data class MonoText(val text: String, val monospaced: String? = null)

private fun withMonospaced(text: String, monospaced: String?) = buildAnnotatedString {
    append(text)
    val start = monospaced?.let { text.indexOf(it) } ?: -1
    if (start >= 0) addStyle(SpanStyle(fontFamily = FontFamily.Monospace), start, start + monospaced!!.length)
}

private val readableFontFamily = FontFamily(Font(R.font.architects_daughter))

@Composable
private fun DetailText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    alpha: Float = 1f,
    textAlign: TextAlign = TextAlign.Center,
    textDecoration: TextDecoration? = null,
    monospaced: String? = null,
) {
    Text(
        text = withMonospaced(text, monospaced),
        fontSize = fontSize.sp,
        fontFamily = readableFontFamily,
        color = colorResource(R.color.white),
        textAlign = textAlign,
        textDecoration = textDecoration,
        modifier = modifier.alpha(alpha)
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF212121)
@Composable
private fun AchievementsScreenPreview() {
    val unlocked = setOf(
        Achievement(AchievementId.WIN, difficulty = 0, length = 4),
        Achievement(AchievementId.WIN, difficulty = 0, length = 5),
        Achievement(AchievementId.EFFICIENT, difficulty = 1, length = 6, tier = 1),
        Achievement(AchievementId.FAST, difficulty = 2, length = 7, tier = 2),
        Achievement(AchievementId.READ_TUTORIAL),
        Achievement(AchievementId.COMPLETE_LESSON_1)
    )
    AchievementsScreen(unlocked, FontFamily(Font(R.font.architects_daughter)))
}
