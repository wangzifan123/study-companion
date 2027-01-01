package com.yanwenzi.peixue.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.yanwenzi.peixue.domain.model.EmotionLog
import com.yanwenzi.peixue.domain.model.PomodoroRecord
import com.yanwenzi.peixue.ui.util.formatDate
import java.time.LocalDate
import java.time.ZoneId

/** 关系三轴：数值 / 100，另标注今日已增长与每日上限（仅展示，不锁功能）。 */
@Composable
fun RelationshipAxis(
    label: String,
    value: Double,
    dailyGain: Double,
    dailyCap: Double,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(40.dp))
            androidx.compose.material3.LinearProgressIndicator(
                progress = { (value / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.weight(1f).height(8.dp).clip(MaterialTheme.shapes.extraSmall),
            )
            Text(
                value.toInt().toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 8.dp).width(28.dp),
            )
        }
        Text(
            "今日 +${"%.1f".format(dailyGain)} / 上限 ${"%.1f".format(dailyCap)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 40.dp),
        )
    }
}

/** 情绪曲线：valence ∈ [-1, 1]，中线为 0。 */
@Composable
fun EmotionCurve(logs: List<EmotionLog>, modifier: Modifier = Modifier) {
    if (logs.isEmpty()) {
        Text(
            "还没有情绪记录。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    val lineColor = MaterialTheme.colorScheme.primary
    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    val pointColor = MaterialTheme.colorScheme.primaryContainer
    val sorted = logs.sortedBy(EmotionLog::at)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
            val paddingY = 10.dp.toPx()
            val usableHeight = size.height - paddingY * 2
            val baselineY = paddingY + usableHeight / 2f
            drawLine(
                color = baselineColor,
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 1.dp.toPx(),
            )
            val stepX = if (sorted.size == 1) 0f else size.width / (sorted.size - 1).toFloat()
            val points = sorted.mapIndexed { index, log ->
                val x = if (sorted.size == 1) size.width / 2f else index * stepX
                val y = paddingY + usableHeight * (1f - (log.valence.coerceIn(-1f, 1f) + 1f) / 2f)
                Offset(x, y)
            }
            if (points.size > 1) {
                val path = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, color = lineColor, style = Stroke(width = 2.dp.toPx()))
            }
            points.forEach { point ->
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = point)
                drawCircle(color = pointColor, radius = 2.dp.toPx(), center = point)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                formatDate(sorted.first().at.atZone(ZoneId.systemDefault()).toLocalDate()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "最近 ${sorted.size} 次",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatDate(sorted.last().at.atZone(ZoneId.systemDefault()).toLocalDate()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 近 7 天专注时长柱状图（数据来自番茄ToDo 记录）。 */
@Composable
fun WeeklyMinutesChart(
    records: List<PomodoroRecord>,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val zone = ZoneId.systemDefault()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val minutesByDay = days.associateWith { day ->
        records.filter { it.startDate.atZone(zone).toLocalDate() == day }.sumOf(PomodoroRecord::minutes)
    }
    val maxMinutes = (minutesByDay.values.maxOrNull() ?: 0).coerceAtLeast(30)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(110.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            days.forEach { day ->
                val minutes = minutesByDay[day] ?: 0
                val ratio = minutes.toFloat() / maxMinutes.toFloat()
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        if (minutes > 0) "$minutes" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((6 + 80 * ratio).dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .then(
                                if (day == today) {
                                    Modifier.background(MaterialTheme.colorScheme.primary)
                                } else {
                                    Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                                },
                            ),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            days.forEach { day ->
                Text(
                    if (day == today) "今天" else "${day.monthValue}/${day.dayOfMonth}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun LegendDot(color: androidx.compose.ui.graphics.Color, label: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
