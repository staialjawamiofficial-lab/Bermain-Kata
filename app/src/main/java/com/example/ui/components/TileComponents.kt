package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KatlaAbsentDark
import com.example.ui.theme.KatlaAbsentLight
import com.example.ui.theme.TileBevelDark
import com.example.ui.theme.TileBevelLight
import com.example.ui.theme.TileFaceDark
import com.example.ui.theme.TileFaceLight

@Composable
fun StaticWordTile(
    letter: Char,
    isHighlighted: Boolean = false,
    tileSize: Dp = 44.dp
) {
    val dark = isSystemInDarkTheme()
    val faceColor = if (isHighlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        if (dark) TileFaceDark else TileFaceLight
    }
    val bevelColor = if (isHighlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    } else {
        if (dark) TileBevelDark else TileBevelLight
    }
    val textColor = if (isHighlighted) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(modifier = Modifier.size(tileSize)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 3.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bevelColor)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(faceColor)
                .border(1.dp, bevelColor, RoundedCornerShape(12.dp))
        ) {
            Text(
                text = letter.toString(),
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (tileSize.value * 0.48f).sp,
                color = textColor
            )
        }
    }
}

@Composable
fun InteractiveLetterTile(
    letter: Char,
    isUsed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tileSize: Dp = 54.dp
) {
    val dark = isSystemInDarkTheme()
    val scale by animateFloatAsState(
        targetValue = if (isUsed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "tileScale"
    )
    val yOffset by animateDpAsState(
        targetValue = if (isUsed) 3.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "tileOffset"
    )
    val faceColor by animateColorAsState(
        targetValue = if (isUsed) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        } else {
            if (dark) TileFaceDark else TileFaceLight
        },
        label = "tileFace"
    )
    val bevelColor = if (dark) TileBevelDark else TileBevelLight

    Box(
        modifier = modifier
            .size(tileSize)
            .scale(scale)
            .semantics { contentDescription = "Huruf $letter" }
    ) {
        if (!isUsed) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(y = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bevelColor)
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .matchParentSize()
                .offset(y = yOffset)
                .clip(RoundedCornerShape(14.dp))
                .background(faceColor)
                .border(
                    width = 1.5.dp,
                    color = if (isUsed) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else bevelColor,
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable(enabled = !isUsed, onClick = onClick)
        ) {
            Text(
                text = letter.toString(),
                fontFamily = FredokaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = if (isUsed) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
fun WordSlotRow(
    word: String,
    isSolved: Boolean,
    revealedIndices: Set<Int>,
    meaning: String,
    modifier: Modifier = Modifier
) {
    val slotSize = when {
        word.length >= 7 -> 34.dp
        word.length == 6 -> 38.dp
        else -> 42.dp
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSolved) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surface
            )
            .border(
                width = 1.dp,
                color = if (isSolved) MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            word.forEachIndexed { idx, ch ->
                val showChar = isSolved || revealedIndices.contains(idx)
                val bg by animateColorAsState(
                    targetValue = when {
                        isSolved -> MaterialTheme.colorScheme.secondary
                        showChar -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "slotBg"
                )
                val fg = when {
                    isSolved -> MaterialTheme.colorScheme.onSecondary
                    showChar -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(slotSize)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(
                            width = 1.dp,
                            color = if (isSolved) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(10.dp)
                        )
                ) {
                    Text(
                        text = if (showChar) ch.toString() else "",
                        fontFamily = FredokaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (slotSize < 38.dp) 16.sp else 18.sp,
                        color = fg
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${word.length} huruf",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isSolved) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = meaning,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun ScoreAndCoinsBar(
    totalScore: Long,
    coins: Long,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = CircleShape
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MonetizationOn,
                    contentDescription = "Koin Kata",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = coins.toString(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stars,
                    contentDescription = "Total Skor",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = totalScore.toString(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

enum class KatlaLetterStatus {
    EMPTY, TYPING, ABSENT, PRESENT, CORRECT
}

@Composable
fun KatlaCell(
    letter: Char?,
    status: KatlaLetterStatus,
    modifier: Modifier = Modifier
) {
    val dark = isSystemInDarkTheme()
    val absentBg = if (dark) KatlaAbsentDark else KatlaAbsentLight
    val bgColor by animateColorAsState(
        targetValue = when (status) {
            KatlaLetterStatus.EMPTY -> MaterialTheme.colorScheme.surface
            KatlaLetterStatus.TYPING -> MaterialTheme.colorScheme.surface
            KatlaLetterStatus.ABSENT -> absentBg
            KatlaLetterStatus.PRESENT -> MaterialTheme.colorScheme.tertiary
            KatlaLetterStatus.CORRECT -> MaterialTheme.colorScheme.secondary
        },
        label = "katlaCellBg"
    )
    val borderColor = when (status) {
        KatlaLetterStatus.EMPTY -> MaterialTheme.colorScheme.outline
        KatlaLetterStatus.TYPING -> MaterialTheme.colorScheme.primary
        KatlaLetterStatus.ABSENT -> absentBg
        KatlaLetterStatus.PRESENT -> MaterialTheme.colorScheme.tertiary
        KatlaLetterStatus.CORRECT -> MaterialTheme.colorScheme.secondary
    }
    val textColor = when (status) {
        KatlaLetterStatus.EMPTY, KatlaLetterStatus.TYPING -> MaterialTheme.colorScheme.onSurface
        KatlaLetterStatus.ABSENT, KatlaLetterStatus.PRESENT, KatlaLetterStatus.CORRECT -> Color.White
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(2.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        Text(
            text = letter?.toString() ?: "",
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = textColor,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun KatlaKeyboard(
    keyStatuses: Map<Char, KatlaLetterStatus>,
    onKeyClick: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = isSystemInDarkTheme()
    val absentBg = if (dark) KatlaAbsentDark else KatlaAbsentLight
    val rows = listOf(
        listOf('Q', 'W', 'E', 'R', 'T', 'Y', 'U', 'I', 'O', 'P'),
        listOf('A', 'S', 'D', 'F', 'G', 'H', 'J', 'K', 'L'),
        listOf('Z', 'X', 'C', 'V', 'B', 'N', 'M')
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        rows.forEachIndexed { rowIndex, rowChars ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (rowIndex == 2) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1.45f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(onClick = onSubmit)
                            .testTag("katla_submit_key")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Kirim Tebakan",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                rowChars.forEach { ch ->
                    val status = keyStatuses[ch] ?: KatlaLetterStatus.EMPTY
                    val bg = when (status) {
                        KatlaLetterStatus.CORRECT -> MaterialTheme.colorScheme.secondary
                        KatlaLetterStatus.PRESENT -> MaterialTheme.colorScheme.tertiary
                        KatlaLetterStatus.ABSENT -> absentBg
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val fg = when (status) {
                        KatlaLetterStatus.CORRECT, KatlaLetterStatus.PRESENT, KatlaLetterStatus.ABSENT -> Color.White
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .clickable { onKeyClick(ch) }
                    ) {
                        Text(
                            text = ch.toString(),
                            fontFamily = FredokaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = fg
                        )
                    }
                }
                if (rowIndex == 2) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1.45f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .clickable(onClick = onBackspace)
                            .testTag("katla_backspace_key")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Hapus Huruf",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}
