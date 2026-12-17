package org.clc.justgoup.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.clc.justgoup.boulder.toDisplayString
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.climbingSession.GymTrend
import org.clc.justgoup.points.ScoringEngine
import org.clc.justgoup.points.formatPoints
import org.clc.justgoup.ui.theme.BoulderTheme
import org.clc.justgoup.ui.theme.components.StatBar
import org.koin.compose.koinInject

@Composable
fun StatsScreen() {
    val storage = koinInject<BoulderSessionStorage>()
    val scoringEngine = koinInject<ScoringEngine>()
    val viewModel = remember { StatsViewModel(storage, scoringEngine) }

    val locationStats by viewModel.locationStats.collectAsState()
    val totalPoints by viewModel.totalPoints.collectAsState()
    val theta by viewModel.theta.collectAsState()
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
                            text = "Skill",
                            style = BoulderTheme.typography.label,
                            color = BoulderTheme.colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(BoulderTheme.spacing.medium.dp))

        when {
            isLoading -> Unit
            locationStats.isEmpty() -> EmptyStatsMessage()
            else -> LazyColumn(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(BoulderTheme.spacing.medium.dp),
                contentPadding = PaddingValues(bottom = BoulderTheme.spacing.extraLarge.dp)
            ) {
                items(items = locationStats, key = { it.gym.gym }) { stats ->
                    LocationCard(stats, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun LocationCard(stats: LocationStats, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .background(BoulderTheme.colors.surface, RoundedCornerShape(4.dp))
            .clickable { expanded = !expanded }
            .padding(BoulderTheme.spacing.medium.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stats.gym.gym,
                style = BoulderTheme.typography.titleMedium,
                color = BoulderTheme.colors.textPrimary
            )
            stats.gym.trend?.let { TrendBadge(it) }
        }

        Spacer(Modifier.height(BoulderTheme.spacing.tiny.dp))
        Text(
            text = "${stats.gym.sessionCount} sessions • ${stats.gym.boulderCount} boulders" +
                " • avg ${stats.gym.averageBouldersPerSession.roundToInt()}/session",
            style = BoulderTheme.typography.body,
            color = BoulderTheme.colors.textSecondary
        )

        if (expanded) {
            stats.success?.let { success ->
                Spacer(Modifier.height(BoulderTheme.spacing.medium.dp))
                Text(
                    text = "Send chance",
                    style = BoulderTheme.typography.label,
                    color = BoulderTheme.colors.textSecondary
                )
                Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
                success.grades.forEach { grade ->
                    HistogramRow(
                        label = grade.grade,
                        value = "${(grade.probability * 100).roundToInt()}%",
                        fraction = grade.probability.toFloat(),
                    )
                }
            }

            if (stats.points.isNotEmpty()) {
                Spacer(Modifier.height(BoulderTheme.spacing.medium.dp))
                Text(
                    text = "Session points",
                    style = BoulderTheme.typography.label,
                    color = BoulderTheme.colors.textSecondary
                )
                Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
                PointsHistogram(stats.points)
            }

            Spacer(Modifier.height(BoulderTheme.spacing.medium.dp))
            StatBar(label = "Send rate", ratio = stats.gym.sendRate?.toFloat(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
            StatBar(label = "Flash rate", ratio = stats.gym.flashRate?.toFloat(), modifier = Modifier.fillMaxWidth())

            if (stats.gym.hardestSentBySystem.isNotEmpty()) {
                Spacer(Modifier.height(BoulderTheme.spacing.small.dp))
                Text(
                    text = "Hardest sent: " + stats.gym.hardestSentBySystem.values.joinToString(" / ") {
                        it.toDisplayString()
                    },
                    style = BoulderTheme.typography.label.copy(color = BoulderTheme.colors.primary)
                )
            }
        }
    }
}

@Composable
private fun PointsHistogram(points: List<Double>) {
    val bins = pointsHistogramBins(points).asReversed()
    if (bins.isEmpty()) return
    val maxCount = bins.maxOf { it.count }.coerceAtLeast(1)
    bins.forEach { bin ->
        HistogramRow(
            label = bin.rangeLabel(),
            value = bin.count.toString(),
            fraction = bin.count.toFloat() / maxCount,
        )
    }
}

@Composable
private fun HistogramRow(label: String, value: String, fraction: Float) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BoulderTheme.spacing.small.dp),
    ) {
        Text(
            text = label,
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
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .background(BoulderTheme.colors.primary, RoundedCornerShape(4.dp))
            )
        }
        Text(
            text = value,
            style = BoulderTheme.typography.label,
            color = BoulderTheme.colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(48.dp)
        )
    }
    Spacer(Modifier.height(BoulderTheme.spacing.tiny.dp))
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
private fun TrendBadge(trend: GymTrend) {
    val (glyph, color) = when (trend) {
        GymTrend.UP -> "▲ improving" to BoulderTheme.colors.success
        GymTrend.DOWN -> "▼ declining" to BoulderTheme.colors.error
        GymTrend.STEADY -> "▬ steady" to BoulderTheme.colors.textSecondary
    }
    Text(text = glyph, style = BoulderTheme.typography.label.copy(color = color))
}
