package com.localledger.spending.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import com.localledger.spending.data.Look

/** Pickable icons for categories and goals (24×24 stroke paths, same set as the mockup). */
object CatIcons {
    val PATHS: Map<String, String> = linkedMapOf(
        "food" to "M7 3v8M5 3v5a2 2 0 0 0 4 0V3M7 11v10M17 21V3c-2 0-3 2-3 6s1 4 3 4",
        "cart" to "M3 4h2l2 11h11l2-8H6M10 20a1 1 0 1 1-2 0 1 1 0 0 1 2 0zM18 20a1 1 0 1 1-2 0 1 1 0 0 1 2 0z",
        "sparkle" to "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 16l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z",
        "people" to "M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM2 21v-1a6 6 0 0 1 12 0v1M16 3.5a4 4 0 0 1 0 7M18 14a6 6 0 0 1 4 6v1",
        "receipt" to "M5 3h14v18l-3-2-2 2-2-2-2 2-2-2-3 2zM9 8h6M9 12h6M9 16h4",
        "bolt" to "M13 2L4 14h7l-1 8 9-12h-7z",
        "wifi" to "M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01",
        "fuel" to "M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16M3 21h12M4 10h10M14 8l3 3v6a1.5 1.5 0 0 0 3 0V7l-3-3",
        "parking" to "M5 3h14v18H5zM10 17V7h3a3 3 0 0 1 0 6h-3",
        "tag" to "M3 12V3h9l9 9-9 9zM7.5 7.5h.01",
        "film" to "M3 4h18v16H3zM7 4v16M17 4v16M3 9h4M3 15h4M17 9h4M17 15h4",
        "dumbbell" to "M6 7v10M3 9v6M18 7v10M21 9v6M6 12h12",
        "coins" to "M4 7c0-1.7 3.6-3 8-3s8 1.3 8 3-3.6 3-8 3-8-1.3-8-3zM4 7v5c0 1.7 3.6 3 8 3s8-1.3 8-3V7M4 12v5c0 1.7 3.6 3 8 3s8-1.3 8-3v-5",
        "shield" to "M12 3l8 3v6c0 4.5-3.5 7.5-8 9-4.5-1.5-8-4.5-8-9V6z",
        "home" to "M3 10.5L12 3l9 7.5V21H3zM9 21v-6h6v6",
        "car" to "M5 17h14v-5l-2-5H7l-2 5zM5 12h14M7 17v2M17 17v2M7.5 14.5h.01M16.5 14.5h.01",
        "travel" to "M3 12l18-8-6 18-3-7zM12 15l9-11",
        "laptop" to "M5 5h14v10H5zM2 19h20",
        "phone" to "M8 2h8v20H8zM11 18h2",
        "gift" to "M3 9h18v4H3zM5 13h14v8H5zM12 9v12M12 9c-2-4-6-4-6-1s6 1 6 1c2-4 6-4 6-1s-6 1-6 1",
        "heart" to "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z",
        "school" to "M2 9l10-5 10 5-10 5zM6 11v5c3 2 9 2 12 0v-5",
        "ring" to "M12 8l-3-4h6zM18 15a6 6 0 1 1-12 0 6 6 0 0 1 12 0z",
        "wallet" to "M4 7h16v13H4zM4 7l12-3.5 1 3.5M16 13.5h.01",
        "growth" to "M3 17l6-6 4 4 8-8M15 7h6v6",
        "umbrella" to "M12 3a9 9 0 0 1 9 9H3a9 9 0 0 1 9-9zM12 12v7a2 2 0 0 0 4 0",
        "health" to "M9 3h6v6h6v6h-6v6H9v-6H3V9h6z",
        "camera" to "M3 8h4l2-3h6l2 3h4v12H3zM15.5 13.5a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0z",
        "music" to "M9 18V5l12-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM21 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z",
        "game" to "M6 8h12a4 4 0 0 1 4 4v2a3 3 0 0 1-5.5 1.7L15 14H9l-1.5 1.7A3 3 0 0 1 2 14v-2a4 4 0 0 1 4-4zM7 11v3M5.5 12.5h3M16 12h.01M18 13h.01",
        "bike" to "M9 17a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM23 17a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM5 17l4-8h6l4 8M9 9l3 8M13 5h3",
        "watch" to "M7 7h10v10H7zM9 7l1-4h4l1 4M9 17l1 4h4l1-4M12 10v2l1.5 1",
        "sofa" to "M4 11V8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v3M2 12h20v5H2zM4 17v2M20 17v2",
        "star" to "M12 3l2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9z",
        "target" to "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0zM17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0zM12.5 12a.5.5 0 1 1-1 0 .5.5 0 0 1 1 0z",
        "book" to "M4 4h7a2 2 0 0 1 2 2v14a2 2 0 0 0-2-2H4zM13 6a2 2 0 0 1 2-2h5v14h-5a2 2 0 0 0-2 2",
        "work" to "M3 7h18v13H3zM8 7V4h8v3M3 12h18",
        "leaf" to "M5 19c0-9 6-14 15-14 0 9-5 15-14 15zM5 19l8-8",
        "coffee" to "M4 8h13v6a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5zM17 10h2a2 2 0 0 1 0 4h-2M8 2v3M12 2v3",
        "shopping" to "M5 7h14l-1 14H6zM9 7a3 3 0 0 1 6 0",
        "globe" to "M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0zM3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18",
        "baby" to "M15 5a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM7 21l1-8h8l1 8M5 12l3-3h8l3 3",
        "tooth" to "M7 3c-3 0-4 3-3 6l2 11c.3 1.5 2.5 1.5 3 0l1-5c.3-1.3 3.7-1.3 4 0l1 5c.5 1.5 2.7 1.5 3 0l2-11c1-3 0-6-3-6-2 0-3 1-5 1S9 3 7 3z",
        "paw" to "M12 13c-3 0-6 3-6 5.5 0 2 2 2.5 3.5 2 1-.3 1.7-.5 2.5-.5s1.5.2 2.5.5c1.5.5 3.5 0 3.5-2C18 16 15 13 12 13zM6 9.5a1.5 2 0 1 1-3 0 1.5 2 0 0 1 3 0zM10.5 5.5a1.5 2 0 1 1-3 0 1.5 2 0 0 1 3 0zM16.5 5.5a1.5 2 0 1 1-3 0 1.5 2 0 0 1 3 0zM21 9.5a1.5 2 0 1 1-3 0 1.5 2 0 0 1 3 0z",
    )
    /** Goals pick from the general set (the first 12 are spending-specific). */
    val GOAL: List<String> = PATHS.keys.drop(12)
    // the same 8 validated category colours as LL.Series (same order), plus Other
    val PALETTE = listOf("#338CED", "#E76624", "#00A888", "#D28E05", "#E24D8B", "#0AAC23", "#9887EF", "#EB6263", "#7C8594")
    private val DEF = mapOf(
        "Food & Drink" to "food", "Meals" to "food", "Coffee & dessert" to "coffee", "Coffee" to "coffee", "Shopping" to "shopping",
        "Online" to "phone", "In store" to "shopping", "E-wallet Top-up" to "wallet", "Personal Care" to "sparkle", "Groceries" to "cart",
        "Transport" to "car", "Motorbike" to "bike", "Parking" to "parking", "Transfer to People" to "people", "Investment" to "growth", "Savings" to "wallet",
    )
    private val cache = HashMap<String, ImageVector>()

    fun vector(name: String): ImageVector = cache.getOrPut(name) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            addPathNodes(PATHS[name] ?: PATHS.getValue("tag")), fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    /** Own pick, else the usual icon for its name, else its parent's; "tag" when nothing fits. */
    fun iconOf(path: String, looks: Map<String, Look>): String {
        val parts = path.split('/')
        for (k in parts.size downTo 1) {
            looks[parts.take(k).joinToString("/")]?.icon?.takeIf { it.isNotEmpty() }?.let { return it }
            DEF[parts[k - 1]]?.let { return it }
        }
        return "tag"
    }

    fun parse(hex: String): Color? = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull()
}

/** Category icon in its colour (subcategories take their root's colour). */
@Composable
fun CategoryTile(path: String, looks: Map<String, Look>, size: Int = 34) =
    IconTile(CatIcons.vector(CatIcons.iconOf(path, looks)), LL.category(path.substringBefore('/')), size)

/** Icon grid plus (optionally) colour dots; tapping one saves at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookPicker(icons: List<String>, icon: String, color: Color, onIcon: (String) -> Unit, onColor: ((String) -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (onColor != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CatIcons.PALETTE.forEach { hex ->
                val c = CatIcons.parse(hex) ?: return@forEach
                val on = c == color
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(c)
                        .border(if (on) 3.dp else 0.dp, if (on) Color.White else Color.Transparent, CircleShape)
                        .semantics { contentDescription = "Colour $hex"; selected = on }.clickable { onColor(hex) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            icons.forEach { name ->
                val on = name == icon
                Box(
                    Modifier.size(42.dp).clip(LLShape.Card).background(if (on) color.copy(alpha = .22f) else LL.Fill)
                        .border(if (on) 1.5.dp else 0.dp, if (on) color else Color.Transparent, LLShape.Card)
                        .semantics { contentDescription = name; selected = on }.clickable { onIcon(name) },
                    contentAlignment = Alignment.Center,
                ) { Glyph(CatIcons.vector(name), if (on) color else LL.Muted, 22) }
            }
        }
    }
}

/** Category icon inside a ring that fills with the share of budget used; red when over, a "!" badge from 85%. */
@Composable
fun BudgetRing(path: String, looks: Map<String, Look>, used: Float?, size: Int = 46) {
    val color = LL.category(path.substringBefore('/'))
    val over = used != null && used > 1f
    // the arc fades to red when the budget goes over, instead of switching colour in one frame
    val arcColor by androidx.compose.animation.animateColorAsState(if (over) LL.Neg else color, llTween(200), label = "ring")
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(size.dp)) {
            val w = size.dp.toPx() * 0.076f
            val inset = w / 2 + 1f
            val arc = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(LL.Border, 0f, 360f, false, tl, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            if (used != null && used > 0f) drawArc(arcColor, -90f, 360f * used.coerceAtMost(1f), false, tl, arc,
                style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = StrokeCap.Round))
        }
        Glyph(CatIcons.vector(CatIcons.iconOf(path, looks)), color, size * 2 / 5)
        if (used != null && used >= 0.85f) Box(
            Modifier.align(Alignment.TopEnd).size((size * 0.36f).dp).clip(CircleShape).background(LL.Card).padding(4.dp).clip(CircleShape)
                .background(if (over) LL.Neg else LL.Amber),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Text("!", color = LL.OnCoral, fontSize = (size * 0.22f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold) }
    }
}

/** Hexagon shape for goal badges and milestones. */
val HexShape = androidx.compose.foundation.shape.GenericShape { s, _ ->
    moveTo(s.width * .25f, s.height * .03f); lineTo(s.width * .75f, s.height * .03f); lineTo(s.width, s.height / 2)
    lineTo(s.width * .75f, s.height * .97f); lineTo(s.width * .25f, s.height * .97f); lineTo(0f, s.height / 2); close()
}
