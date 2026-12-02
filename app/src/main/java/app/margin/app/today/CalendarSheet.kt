package app.margin.app.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.margin.app.R
import app.margin.core.design.components.SecondaryButton
import app.margin.core.design.theme.Palette
import app.margin.core.design.theme.Spacing
import app.margin.core.design.theme.TypeRamp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarSheet(
    selectedEpochDay: Long,
    todayEpochDay: Long,
    recoveryByDay: Map<Long, Int>,
    onSelectDate: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = LocalDate.ofEpochDay(todayEpochDay)
    val initialMonth = YearMonth.from(LocalDate.ofEpochDay(selectedEpochDay.takeIf { it > 0L } ?: todayEpochDay))
    var month by remember { mutableStateOf(initialMonth) }
    val locale = LocalLocale.current.platformLocale
    val monthTitle = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Double, vertical = Spacing.Base),
            verticalArrangement = Arrangement.spacedBy(Spacing.OneHalf),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SecondaryButton(text = "\u2039", onClick = { month = month.minusMonths(1) }, fillWidth = false)
                Text(text = monthTitle.uppercase(), style = TypeRamp.CardTitle, color = Palette.OnCanvasHigh)
                SecondaryButton(
                    text = "\u203A",
                    onClick = { month = month.plusMonths(1) },
                    enabled = month.isBefore(YearMonth.from(today)),
                    fillWidth = false,
                )
            }
            WeekdayHeaderRow()
            MonthGrid(
                month = month,
                selectedEpochDay = selectedEpochDay,
                todayEpochDay = todayEpochDay,
                recoveryByDay = recoveryByDay,
                onSelectDate = { epochDay ->
                    onSelectDate(epochDay)
                    onDismiss()
                },
            )
            Spacer(modifier = Modifier.height(Spacing.Triple))
        }
    }
}

@Composable
private fun WeekdayHeaderRow() {
    val locale = LocalLocale.current.platformLocale
    Row(modifier = Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach { dow ->
            Text(
                text = dow.getDisplayName(TextStyle.SHORT, locale).take(2).uppercase(),
                style = TypeRamp.MicroLabel,
                color = Palette.OnCanvasMid,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    selectedEpochDay: Long,
    todayEpochDay: Long,
    recoveryByDay: Map<Long, Int>,
    onSelectDate: (Long) -> Unit,
) {
    val firstDayOffset = month.atDay(1).dayOfWeek.value - 1
    val totalDays = month.lengthOfMonth()
    val cells = firstDayOffset + totalDays
    val rows = (cells + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Base)) {
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until DAYS_PER_WEEK) {
                    val dayNum = row * DAYS_PER_WEEK + col - firstDayOffset + 1
                    if (dayNum in 1..totalDays) {
                        val epochDay = month.atDay(dayNum).toEpochDay()
                        CalendarDayCell(
                            dayNumber = dayNum,
                            selected = epochDay == selectedEpochDay,
                            enabled = epochDay <= todayEpochDay,
                            recoveryScore = recoveryByDay[epochDay],
                            onClick = { onSelectDate(epochDay) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    selected: Boolean,
    enabled: Boolean,
    recoveryScore: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dotColor =
        when {
            recoveryScore == null -> Color.Transparent
            recoveryScore >= RECOVERY_HIGH -> Palette.RecoveryHigh
            recoveryScore >= RECOVERY_MED -> Palette.RecoveryMedium
            else -> Palette.RecoveryLow
        }
    Column(
        modifier =
            modifier
                .clip(CircleShape)
                .then(if (selected) Modifier.border(1.5.dp, Palette.OnCanvasHigh, CircleShape) else Modifier)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(vertical = Spacing.Base),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Hair),
    ) {
        Text(
            text = dayNumber.toString(),
            style = TypeRamp.MetricValueSmall,
            color = if (enabled) Palette.OnCanvasHigh else Palette.OnCanvasFaint,
        )
        Box(modifier = Modifier.size(DOT_SIZE).clip(CircleShape).background(dotColor))
    }
}

private const val DAYS_PER_WEEK = 7
private const val RECOVERY_HIGH = 67
private const val RECOVERY_MED = 34
private val DOT_SIZE = 6.dp
