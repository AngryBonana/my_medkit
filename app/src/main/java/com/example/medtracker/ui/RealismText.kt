package com.example.medtracker.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/** Включён ли режим "реализм" (задаётся в AppTheme). */
val LocalRealism = compositionLocalOf { false }

/** Русские буквы и цифры — шрифт medical.ttf; всё остальное (латиница, знаки) — medical_english.ttf. */
private fun isRussianOrDigit(c: Char) = c in '\u0400'..'\u04FF' || c in '0'..'9'

private fun realismText(text: String, englishSize: TextUnit): AnnotatedString = buildAnnotatedString {
    append(text)
    // Пробелы и переносы наследуют шрифт предыдущего символа, чтобы размер не "прыгал"
    var prevEnglish = false
    var runStart = -1
    for (i in 0..text.length) {
        val english = if (i < text.length) {
            val c = text[i]
            when {
                isRussianOrDigit(c) -> false
                c.isWhitespace() -> prevEnglish
                else -> true
            }
        } else false
        if (english && runStart < 0) runStart = i
        if (!english && runStart >= 0) {
            addStyle(SpanStyle(fontFamily = MedicalEnglishFamily, fontSize = englishSize), runStart, i)
            runStart = -1
        }
        prevEnglish = english
    }
}

/**
 * Заменяет material3.Text во всех экранах (находится в том же пакете, поэтому имеет приоритет).
 * Без реализма — обычный Text; с реализмом английские символы получают свой шрифт и размер.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
) {
    if (!LocalRealism.current) {
        androidx.compose.material3.Text(
            text = text,
            modifier = modifier,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            overflow = overflow,
            maxLines = maxLines,
            style = style,
        )
        return
    }

    // style.fontSize уже умножен на русский множитель; английский = базовый * EN, то есть style * (EN / RU)
    val ratio = REALISM_FONT_SCALE_EN / REALISM_FONT_SCALE_RU
    val base = if (fontSize.isSpecified) fontSize else if (style.fontSize.isSpecified) style.fontSize else 16.sp
    val annotated = remember(text, base) { realismText(text, base * ratio) }
    val hasEnglish = annotated.spanStyles.isNotEmpty()
    androidx.compose.material3.Text(
        text = annotated,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        lineHeight = if (hasEnglish && style.lineHeight.isSpecified) style.lineHeight * ratio else TextUnit.Unspecified,
        overflow = overflow,
        maxLines = maxLines,
        style = style,
    )
}
