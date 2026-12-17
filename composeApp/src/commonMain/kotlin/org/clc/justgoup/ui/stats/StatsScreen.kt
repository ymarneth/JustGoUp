package org.clc.justgoup.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.clc.justgoup.boulder.toDisplayString
import org.clc.justgoup.climbingSession.GymStats
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.points.ScoringEngine
import org.clc.justgoup.climbingSession.GymTrend
import org.clc.justgoup.points.formatPoints
import org.clc.justgoup.ui.theme.BoulderTheme
import org.clc.justgoup.ui.theme.components.StatBar
import org.koin.compose.koinInject

@Composable
fun StatsScreen() {
    val storage = koinInject<BoulderSessionStorage>()
    val scoringEngine = koinInject<ScoringEngine>()
    val viewModel = remember { StatsViewModel(storage, scoringEngine) }

    val gymStats by viewModel.gymStats.collectAsState()
    val totalPoints by viewModel.totalPoints.collectAsState()
    val theta by viewModel.theta.collectAsState()
    val averageSessionPoints by viewModel.averageSessionPoints.collectAsState()
    val medianSessionPoints by viewModel.medianSessionPoints.collectAsState()
    val gymSuccessStats by viewModel.gymSuccessStats.collectAsState()
    val sessionPoints by viewModel.sessionPoints.collectAsState()
    val p25SessionPoints by viewModel.p25SessionPoints.collectAsState()
    val p75SessionPoints by viewModel.p75SessionPoints.collectAsState()
    val minSessionPoints by viewModel.minSessionPoints.collectAsState()
    val maxSessionPoints by viewModel.maxSessionPoints.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Stats",
            style = BoulderTheme.typography.titleMedium,
            color = BoulderTheme.colors.textPrimary
        )

        if (totalPoints != null || theta != null) {
            Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BoulderTheme.colors.surface, RoundedCornerShape(4.dp))
                    .padding(BoulderTheme.spacing.medium.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                totalPoints?.let { points ->
                    Column {
                        Text(
                            text = formatPoints(points),
                            style = BoulderTheme.typography.titleLarge,
                            color = BoulderTheme.colors.primary
                        )
                        Text(
                            text = "Total points",
                            style = BoulderTheme.typography.label,
                            color = BoulderTheme.colors.textSecondary
                        )
                    }
                }
                theta?.let { value ->
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatPoints(value),
                            style = BoulderTheme.typography.titleLarge,
                            color = BoulderTheme.colors.textPrimary
                        )
                        Text(
                            text = "Theta",
                            style = BoulderTheme.typography.label,
                            color = BoulderTheme.colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(BoulderTheme.spacing.medium.dp))

        when {
            isLoading -> Unit // first frame only; avoids a flash of the empty-state copy before data arrives
            gymStats.isEmpty() -> EmptyStatsMessage()
            else -> LazyColumn(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(BoulderTheme.spacing.medium.dp),
                contentPadding = PaddingValues(bottom = BoulderTheme.spacing.extraLarge.dp)
            ) {
                if (sessionPoints.isNotEmpty()) {
                    item {
                        PointsHistogram(sessionPoints, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
                        Text(
                            text = listOfNotNull(
                                averageSessionPoints?.let { "Mean ${formatPoints(it)}" },
                                medianSessionPoints?.let { "Median ${formatPoints(it)}" },
                                p25SessionPoints?.let { "P25 ${formatPoints(it)}" },
                                p75SessionPoints?.let { "P75 ${formatPoints(it)}" },
                                minSessionPoints?.let { "Min ${formatPoints(it)}" },
                                maxSessionPoints?.let { "Max ${formatPoints(it)}" },
                            ).joinToString("  •  "),
                            style = BoulderTheme.typography.label,
                            color = BoulderTheme.colors.textSecondary,
                        )
                    }
                }
                gymSuccessStats?.let { success ->
                    item {
                        SuccessHistogram(success, modifier = Modifier.fillMaxWidth())
                    }
                }
                items(items = gymStats, key = { it.gym }) { stats ->
                    GymStatsCard(stats = stats, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PointsHistogram(points: List<Double>, modifier: Modifier = Modifier) {
    val bins = pointsHistogramBins(points)
    if (bins.isEmpty()) return
    val maxCount = bins.maxOf { it.count }.coerceAtLeast(1)

    Column(modifier = modifier) {
        bins.forEach { bin ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(BoulderTheme.spacing.small.dp),
            ) {
                Text(
                    text = bin.rangeLabel(),
                    style = BoulderTheme.typography.label,
                    color = BoulderTheme.colors.textSecondary,
                    modifier = Modifier.width(72.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .background(BoulderTheme.colors.background, RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(bin.count.toFloat() / maxCount)
                            .background(BoulderTheme.colors.primary, RoundedCornerShape(4.dp))
                    )
                }
                Text(
                    text = bin.count.toString(),
                    style = BoulderTheme.typography.label,
                    color = BoulderTheme.colors.textPrimary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(32.dp)
                )
            }
            Spacer(Modifier.height(BoulderTheme.spacing.tiny.dp))
        }
    }
}

@Composable
private fun SuccessHistogram(stats: GymSuccessStats, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(BoulderTheme.colors.surface, RoundedCornerShape(4.dp))
            .padding(BoulderTheme.spacing.medium.dp)
    ) {
        Text(
            text = "Send chance at ${stats.gym}",
            style = BoulderTheme.typography.titleMedium,
            color = BoulderTheme.colors.textPrimary
        )
        Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
        stats.grades.forEach { grade ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(BoulderTheme.spacing.small.dp),
            ) {
                Text(
                    text = grade.grade,
                    style = BoulderTheme.typography.label,
                    color = BoulderTheme.colors.textSecondary,
                    modifier = Modifier.width(36.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .background(BoulderTheme.colors.background, RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(grade.probability.toFloat().coerceIn(0f, 1f))
                            .background(BoulderTheme.colors.primary, RoundedCornerShape(4.dp))
                    )
                }
                Text(
                    text = "${(grade.probability * 100).roundToInt()}%",
                    style = BoulderTheme.typography.label,
                    color = BoulderTheme.colors.textPrimary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(48.dp)
                )
            }
            Spacer(Modifier.height(BoulderTheme.spacing.tiny.dp))
        }
    }
}

@Composable
private fun EmptyStatsMessage() {
    Text(
        text = "Log a session to see your stats here.",
        style = BoulderTheme.typography.body,
        color = BoulderTheme.colors.textSecondary
    )
}

@Composable
private fun GymStatsCard(stats: GymStats, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(BoulderTheme.colors.surface, RoundedCornerShape(4.dp))
            .padding(BoulderTheme.spacing.medium.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stats.gym,
                style = BoulderTheme.typography.titleMedium,
                color = BoulderTheme.colors.textPrimary
            )
            stats.trend?.let { TrendBadge(it) }
        }

        Spacer(Modifier.height(BoulderTheme.spacing.tiny.dp))

        Text(
            text = "${stats.sessionCount} sessions • ${stats.boulderCount} boulders" +
                " • avg ${stats.averageBouldersPerSession.roundToInt()}/session",
            style = BoulderTheme.typography.body,
            color = BoulderTheme.colors.textSecondary
        )

        Spacer(Modifier.height(BoulderTheme.spacing.small.dp))

        StatBar(label = "Send rate", ratio = stats.sendRate?.toFloat(), modifier = Modifier.fillMaxWidth())

        Spacer(Modifier.height(BoulderTheme.spacing.small.dp))

        StatBar(label = "Flash rate", ratio = stats.flashRate?.toFloat(), modifier = Modifier.fillMaxWidth())

        if (stats.workingGradeBySystem.isNotEmpty()) {
            Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
            Text(
                text = "Highest consistent send: " + stats.workingGradeBySystem.values.joinToString(" / ") { grade ->
                    grade.toDisplayString()
                },
                style = BoulderTheme.typography.label.copy(color = BoulderTheme.colors.textSecondary)
            )
        }

        if (stats.hardestSentBySystem.isNotEmpty()) {
            Spacer(Modifier.height(BoulderTheme.spacing.tiny.dp))
            Text(
                text = "Hardest sent: " + stats.hardestSentBySystem.values.joinToString(" / ") { grade ->
                    grade.toDisplayString()
                },
                style = BoulderTheme.typography.label.copy(color = BoulderTheme.colors.primary)
            )
        }
    }
}

@Composable
private fun TrendBadge(trend: GymTrend) {
    val (glyph, color) = when (trend) {
        GymTrend.UP -> "▲ improving" to BoulderTheme.colors.success
        GymTrend.DOWN -> "▼ declining" to BoulderTheme.colors.error
        GymTrend.STEADY -> "▬ steady" to BoulderTheme.colors.textSecondary
    }
    Text(text = glyph, style = BoulderTheme.typography.label.copy(color = color))
}
