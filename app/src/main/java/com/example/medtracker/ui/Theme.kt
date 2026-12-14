package com.example.medtracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.medtracker.R
import com.example.medtracker.data.ExpiryStatus

/** Палитра тёмной темы */
object Palette {
    val Plum = Color(0xFF4C4456)      // карточки
    val NavyDark = Color(0xFF222C54)  // фон
    val Navy = Color(0xFF2A3460)      // панели, диалоги
    val Blue = Color(0xFF4266BB)      // акцент
    val Lavender = Color(0xFF9283A8)  // контуры
}

/** Палитра светлой темы (основной цвет — светлый #BAC0D1) */
object LightPalette {
    val Ink = Color(0xFF102A52)     // текст
    val Navy = Color(0xFF144073)    // акцент: кнопки, контуры, выбранные элементы
    val Sky = Color(0xFF659CC9)
    val Powder = Color(0xFF7EA8D0)  // панели
    val Mist = Color(0xFFBAC0D1)    // фон (основной цвет)
    val Card = Color(0xFFE4E7EE)    // светлый оттенок #BAC0D1 для карточек: на нём читаются цветные статусы
}

/** Цвета, которых нет в схеме Material: панели, карточки, статусы (акцент и цвет текста). */
@Immutable
class AppColors(
    val bar: Color,
    val card: Color,
    val green: Color, val amber: Color, val red: Color,
    val greenText: Color, val amberText: Color, val redText: Color,
)

private val DarkAppColors = AppColors(
    bar = Palette.Navy, card = Palette.Plum,
    green = Color(0xFF66BB6A), amber = Color(0xFFFFB300), red = Color(0xFFEF5350),
    greenText = Color(0xFF66BB6A), amberText = Color(0xFFFFB300), redText = Color(0xFFEF5350),
)

private val LightAppColors = AppColors(
    bar = LightPalette.Powder, card = LightPalette.Card,
    green = Color(0xFF2E9E4F), amber = Color(0xFFF2A000), red = Color(0xFFD32F2F),
    greenText = Color(0xFF1B6B34), amberText = Color(0xFF8F5700), redText = Color(0xFFB71C1C),
)

val LocalAppColors = staticCompositionLocalOf { DarkAppColors }

// Зависят от текущей темы
val TextPrimary: Color @Composable get() = MaterialTheme.colorScheme.onSurface
val TextSecondary: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val OutlineColor: Color @Composable get() = MaterialTheme.colorScheme.outline
val CardColor: Color @Composable get() = LocalAppColors.current.card
val BarColor: Color @Composable get() = LocalAppColors.current.bar
val StatusRed: Color @Composable get() = LocalAppColors.current.redText

/** Цвет рамки, подсветки и точки */
@Composable
fun ExpiryStatus.color(): Color {
    val c = LocalAppColors.current
    return when (this) {
        ExpiryStatus.GOOD -> c.green
        ExpiryStatus.SOON -> c.amber
        ExpiryStatus.EXPIRED -> c.red
    }
}

/** Цвет текста статуса (в светлой теме темнее, чтобы читался) */
@Composable
fun ExpiryStatus.textColor(): Color {
    val c = LocalAppColors.current
    return when (this) {
        ExpiryStatus.GOOD -> c.greenText
        ExpiryStatus.SOON -> c.amberText
        ExpiryStatus.EXPIRED -> c.redText
    }
}

fun ExpiryStatus.label() = when (this) {
    ExpiryStatus.GOOD -> "Годен"
    ExpiryStatus.SOON -> "Скоро истекает"
    ExpiryStatus.EXPIRED -> "Просрочен"
}

private val DarkScheme = darkColorScheme(
    primary = Palette.Blue,
    onPrimary = Color.White,
    primaryContainer = Palette.Blue,
    onPrimaryContainer = Color.White,
    secondary = Palette.Lavender,
    onSecondary = Palette.NavyDark,
    secondaryContainer = Palette.Blue,
    onSecondaryContainer = Color.White,
    background = Palette.NavyDark,
    onBackground = Color(0xFFF2EFF7),
    surface = Palette.NavyDark,
    onSurface = Color(0xFFF2EFF7),
    surfaceVariant = Palette.Plum,
    onSurfaceVariant = Color(0xFFC9C0D6),
    surfaceContainerLowest = Palette.NavyDark,
    surfaceContainerLow = Palette.Navy,
    surfaceContainer = Palette.Navy,
    surfaceContainerHigh = Palette.Navy,
    surfaceContainerHighest = Palette.Plum,
    outline = Palette.Lavender,
    outlineVariant = Palette.Lavender,
    error = Color(0xFFEF5350),
    onError = Color.White,
)

private val LightScheme = lightColorScheme(
    primary = LightPalette.Navy,
    onPrimary = Color.White,
    primaryContainer = LightPalette.Navy,
    onPrimaryContainer = Color.White,
    secondary = LightPalette.Sky,
    onSecondary = LightPalette.Ink,
    secondaryContainer = LightPalette.Navy,
    onSecondaryContainer = Color.White,
    background = LightPalette.Mist,
    onBackground = LightPalette.Ink,
    surface = LightPalette.Mist,
    onSurface = LightPalette.Ink,
    surfaceVariant = LightPalette.Powder,
    onSurfaceVariant = LightPalette.Navy,
    surfaceContainerLowest = LightPalette.Mist,
    surfaceContainerLow = LightPalette.Card,
    surfaceContainer = LightPalette.Powder,
    surfaceContainerHigh = LightPalette.Card,
    surfaceContainerHighest = LightPalette.Card,
    outline = LightPalette.Navy,
    outlineVariant = LightPalette.Sky,
    error = Color(0xFFC62828),
    onError = Color.White,
)

// ---- "Реализм": шрифт Medical (res/font/medical.ttf) ----

/**
 * Размеры шрифтов в режиме "реализм" (множитель к обычному размеру текста). Подбирать ЗДЕСЬ:
 *  - REALISM_FONT_SCALE_RU — русские буквы и цифры (res/font/medical.ttf)
 *  - REALISM_FONT_SCALE_EN — английские буквы и знаки препинания (res/font/medical_english.ttf)
 */
const val REALISM_FONT_SCALE_RU = 1.5f
const val REALISM_FONT_SCALE_EN = 3f

private fun TextStyle.medical() = copy(
    fontFamily = MedicalFamily,
    fontSize = fontSize * REALISM_FONT_SCALE_RU,
    lineHeight = lineHeight * REALISM_FONT_SCALE_RU,
)

private val MedicalFamily = FontFamily(Font(R.font.medical))
val MedicalEnglishFamily = FontFamily(Font(R.font.medical_english))
private val DefaultTypography = Typography()
private val MedicalTypography = DefaultTypography.let { t ->
    t.copy(
        displayLarge = t.displayLarge.medical(),
        displayMedium = t.displayMedium.medical(),
        displaySmall = t.displaySmall.medical(),
        headlineLarge = t.headlineLarge.medical(),
        headlineMedium = t.headlineMedium.medical(),
        headlineSmall = t.headlineSmall.medical(),
        titleLarge = t.titleLarge.medical(),
        titleMedium = t.titleMedium.medical(),
        titleSmall = t.titleSmall.medical(),
        bodyLarge = t.bodyLarge.medical(),
        bodyMedium = t.bodyMedium.medical(),
        bodySmall = t.bodySmall.medical(),
        labelLarge = t.labelLarge.medical(),
        labelMedium = t.labelMedium.medical(),
        labelSmall = t.labelSmall.medical(),
    )
}

@Composable
fun AppTheme(light: Boolean = false, realism: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalAppColors provides (if (light) LightAppColors else DarkAppColors),
        LocalRealism provides realism,
    ) {
        MaterialTheme(
            colorScheme = if (light) LightScheme else DarkScheme,
            typography = if (realism) MedicalTypography else DefaultTypography,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun appTopBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = BarColor,
    titleContentColor = TextPrimary,
    navigationIconContentColor = TextPrimary,
    actionIconContentColor = TextPrimary,
)

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TextSecondary,
    unfocusedBorderColor = OutlineColor,
    focusedLabelColor = TextSecondary,
    unfocusedLabelColor = TextSecondary,
    focusedPlaceholderColor = TextSecondary.copy(alpha = 0.7f),
    unfocusedPlaceholderColor = TextSecondary.copy(alpha = 0.7f),
    cursorColor = TextPrimary,
)

/** Текстовая кнопка цвета текста (акцентный цвет плохо читается на фоне в тёмной теме) */
@Composable
fun AppTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    TextButton(
        onClick = onClick, modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = TextPrimary),
        content = content,
    )
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick, modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
        border = BorderStroke(1.dp, OutlineColor),
        content = content,
    )
}

/** Цвета вкладок нижней панели: читаются и в тёмной, и в светлой теме. */
@Composable
fun navItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedTextColor = TextPrimary,
    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
    unselectedIconColor = TextSecondary,
    unselectedTextColor = TextSecondary,
)
