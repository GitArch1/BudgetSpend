package com.localledger.spending.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background

/** "Ledger" tokens (2026-12-07 overhaul): slate ink, hairlines, steel = spent, jade = free, brass = needs you, ivory = the one main action. */
object LL {
    val Bg = Color(0xFF0F1216)
    val Card = Color(0xFF161A20)
    val Border = Color(0xFF252B34)
    val Sub = Color(0xFF1D222A)
    val Text = Color(0xFFE9EBEE)
    val Muted = Color(0xFF959CA8)
    /** The one main action. Was coral; now ivory, so only the button you want stands out. */
    val Coral = Color(0xFFE9EBEE)
    val OnCoral = Color(0xFF0F1216)
    val Amber = Color(0xFFD4A65A)
    val Pos = Color(0xFF5FB89A)
    val Neg = Color(0xFFC48A9A)
    /** Money spent, in charts and rings: calm steel, never an alarm colour. */
    val Spent = Color(0xFF9DAAC0)
    /** Money held back for unpaid bills. */
    val Held = Color(0xFF4A5262)

    /** Secondary text on cards (chips, legends): between Text and Muted. */
    val Text2 = Color(0xFFC3C8D0)
    /** Raised fill inside a card: chips, list items in sheets, table header. */
    val Fill = Color(0xFF1D222A)
    /** Nested rows (subcategories) inside a card. */
    val Nested = Color(0xFF12151A)
    /** Inactive bars, switch tracks, the sheet handle. */
    val Track = Color(0xFF2E3540)
    /** Disabled controls only (never readable text). */
    val Disabled = Color(0xFF4B525D)
    /** Hairline between rows. */
    val Line = Color(0xFF20252D)

    /**
     * The 8 category colours, in a fixed order validated for the dark card (#161A20): every adjacent pair stays apart for
     * colour-blind and full-colour vision (dataviz validate_palette: CVD ΔE ≥ 10, normal ΔE ≥ 21). None of them is a
     * status colour (spent steel, free jade, needs-you brass), so a chart never reads as a warning.
     */
    val Series = listOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263).map { Color(it) }
    /** All spending added up (totals, trend lines, the calendar heat): its own indigo, so it never reads as one category. */
    val Total = Color(0xFF6E6BFF)
    /** Categories past the 8th, and anything uncategorised. */
    val Other = Color(0xFF7C8594)
    // the owner's categories keep the same slot every time; a colour follows the category, never its rank
    private val fixed = mapOf(
        "Food & Drink" to 0, "Shopping" to 1, "Groceries" to 2, "E-wallet Top-up" to 3,
        "Personal Care" to 4, "Investment" to 5, "Transfer to People" to 6, "Transport" to 7,
    )
    private val assigned = androidx.compose.runtime.mutableStateMapOf<String, Color>()
    /** Gives each root category its own slot: fixed ones keep theirs, the rest take free slots in [roots] order, then [Other]. */
    fun assign(roots: List<String>) {
        val used = roots.mapNotNull { fixed[it] }.toMutableSet()
        val free = Series.indices.filter { it !in used }.iterator()
        assigned.clear()
        roots.distinct().forEach { r -> assigned[r] = fixed[r]?.let { Series[it] } ?: if (free.hasNext()) Series[free.next()] else Other }
    }
    /** Colours picked in Plan (root category → colour); App keeps it in step with the sheet's Looks tab. */
    val custom = androidx.compose.runtime.mutableStateMapOf<String, Color>()
    fun category(name: String): Color = custom[name] ?: assigned[name] ?: fixed[name]?.let { Series[it] } ?: Other
}

/** IBM Plex Sans, one variable file; each weight is a named instance of it. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Plex = androidx.compose.ui.text.font.FontFamily(listOf(400, 500, 600, 700).map { w ->
    androidx.compose.ui.text.font.Font(com.localledger.spending.R.font.ibm_plex_sans, FontWeight(w),
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w)))
})

/** One type scale for the whole app. Every style uses tabular figures, so rupiah amounts line up. */
object LLType {
    private fun s(size: Int, weight: FontWeight, tracking: TextUnit = 0.em, line: Float = 1.35f) =
        TextStyle(fontFamily = Plex, fontSize = size.sp, fontWeight = weight, letterSpacing = tracking, lineHeight = (size * line).sp, fontFeatureSettings = "tnum")
    val Lead = s(34, FontWeight.SemiBold, (-0.02).em, 1.1f)     // the one big number on a card
    val Title = s(26, FontWeight.SemiBold, (-0.02).em, 1.15f)   // screen title
    val Headline = s(22, FontWeight.SemiBold, (-0.015).em, 1.2f) // sheet / detail page title
    val CardTitle = s(17, FontWeight.SemiBold, (-0.01).em)      // card heading
    val Body = s(15, FontWeight.Normal)                         // default text
    val BodyStrong = s(15, FontWeight.SemiBold)                 // amounts and names in rows
    val Small = s(13, FontWeight.Normal)                        // dense rows, tables, chips
    val Caption = s(12, FontWeight.Normal, 0.01.em, 1.4f)       // hints and secondary lines
    val Micro = s(11, FontWeight.Medium, 0.01.em)               // chart axis, nav labels
}

/** Kept for callers: Ledger cards are solid, with a hairline edge (no glass). */
object LLGlass {
    val Fill = LL.Card
    val Edge = LL.Border
    val Bar = LL.Bg
}

/** The page background: slate ink, a touch lighter at the top. */
fun androidx.compose.ui.Modifier.ambient(): androidx.compose.ui.Modifier = this.background(
    androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color(0xFF141820), 0.35f to LL.Bg, 1f to LL.Bg))

/** The only corner radii: small controls, cards and sheets, and pills. */
object LLShape {
    /** Bars, legend marks, badges. */
    val Tiny = RoundedCornerShape(2.dp)
    val Small = RoundedCornerShape(8.dp)
    /** Panels inside a card. */
    val Inner = RoundedCornerShape(10.dp)
    /** Buttons. */
    val Button = RoundedCornerShape(12.dp)
    val Card = RoundedCornerShape(14.dp)
    val Pill = RoundedCornerShape(50)
}

/** The only gaps: padding and spacing between things. */
object LLSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

@Composable
fun LocalLedgerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = LL.Bg, surface = LL.Card, surfaceVariant = LL.Sub,
            // dialogs, sheets and menus use these; Material's defaults are purple-grey
            surfaceContainerLowest = LL.Bg, surfaceContainerLow = LL.Card, surfaceContainer = LL.Card,
            surfaceContainerHigh = LL.Card, surfaceContainerHighest = LL.Sub, surfaceTint = Color.Transparent,
            // snackbar
            inverseSurface = LL.Sub, inverseOnSurface = LL.Text, inversePrimary = LL.Coral,
            // text buttons in dialogs and focused field labels: neutral, coral stays for the one main action
            primary = LL.Text, onPrimary = LL.Bg,
            onBackground = LL.Text, onSurface = LL.Text, onSurfaceVariant = LL.Muted,
            outline = LL.Border, error = LL.Neg,
        ),
        // plain Text() picks up bodyLarge: make that LocalLedger's body, with tabular figures, everywhere
        typography = Typography(
            bodyLarge = LLType.Body, bodyMedium = LLType.Small, bodySmall = LLType.Caption,
            titleLarge = LLType.Headline, titleMedium = LLType.CardTitle, titleSmall = LLType.BodyStrong,
            labelLarge = LLType.BodyStrong, labelMedium = LLType.Caption, labelSmall = LLType.Micro,
            headlineSmall = LLType.Headline, headlineMedium = LLType.Title, displaySmall = LLType.Lead,
        ),
        content = content,
    )
}
