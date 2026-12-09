@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.max

/**
 * Висота шапки, у якій під назвою ще рядок підпису (мова джерела, кількість книжок тощо).
 * Звичайні 64 dp розраховані на шрифт стандартного розміру: зі збільшеним системним шрифтом два рядки
 * в них не влазять, і підпис обрізається знизу. Тоді шапка стає вищою рівно настільки, скільки треба.
 *
 * @param title стиль назви (у шапках Material — titleLarge)
 */
@Composable
fun twoLineBarHeight(title: TextStyle = MaterialTheme.typography.titleLarge): Dp {
    val subtitle = MaterialTheme.typography.labelMedium
    val lines = with(LocalDensity.current) { lineOf(title).toDp() + lineOf(subtitle).toDp() }
    return max(TopAppBarDefaults.TopAppBarExpandedHeight, lines + 12.dp)
}

/** Висота рядка тексту; якщо її не задано — із запасом від розміру шрифту. */
private fun lineOf(style: TextStyle): TextUnit =
    if (style.lineHeight.isSpecified) style.lineHeight else style.fontSize * 1.25f
