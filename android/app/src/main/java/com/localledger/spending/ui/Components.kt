package com.localledger.spending.ui

import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** LocalLedger card: LL.Card with a hairline border. */
fun Modifier.card(): Modifier = this
    .clip(LLShape.Card)
    .background(LLGlass.Fill)
    .border(1.dp, LLGlass.Edge, LLShape.Card)

@Composable
fun Label(text: String, color: Color = LL.Muted) =
    Text(text, style = LLType.Small, fontWeight = FontWeight.SemiBold, color = if (color == LL.Muted) LL.Text2 else color)

@Composable
fun Title(text: String) = Text(text, style = LLType.Title, color = LL.Text)

/** Sheet and detail-page titles. */
@Composable
fun Headline(text: String, modifier: Modifier = Modifier) =
    Text(text, style = LLType.Headline, color = LL.Text, modifier = modifier, maxLines = 2, overflow = TextOverflow.Ellipsis)

@Composable
fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, style = LLType.CardTitle, color = LL.Text, modifier = modifier)

/** Secondary text. [size] snaps to the scale: 12 = caption (default), 13 = small, 14–15 = body. */
@Composable
fun Muted(text: String, size: Int = 12, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(text, style = when { size <= 12 -> LLType.Caption; size <= 14 -> LLType.Small; else -> LLType.Body },
        color = LL.Muted, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
fun Lead(text: String, color: Color = LL.Text) =
    Text(text, style = LLType.Lead, color = color, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp), maxLines = 1)

@Composable
fun Bar(fraction: Float, color: Color, height: Int = 4, reserved: Float = 0f) {
    // fills with a spring from wherever it is now, so a changed filter or month glides instead of jumping
    val f by androidx.compose.animation.core.animateFloatAsState(if (fraction > 0f) fraction.coerceIn(0.02f, 1f) else 0f, llSpring(), label = "bar")
    Box(Modifier.fillMaxWidth().height(height.dp).clip(LLShape.Tiny).background(LL.Sub)) {
        // grey stretch after the fill: money already promised (bills, goals) but not spent yet
        if (reserved > 0f) Box(Modifier.fillMaxWidth((f + reserved).coerceIn(0.02f, 1f)).height(height.dp).clip(LLShape.Tiny).background(LL.Muted.copy(alpha = .45f)))
        if (f > 0f) Box(Modifier.fillMaxWidth(f).height(height.dp).clip(LLShape.Tiny).background(color))
    }
}

@Composable
fun Dot(color: Color, size: Int = 8) = Box(Modifier.size(size.dp).clip(LLShape.Tiny).background(color))

@Composable
fun Pill(text: String, color: Color) = Text(
    text, color = color, fontWeight = FontWeight.SemiBold, style = LLType.Caption,
    modifier = Modifier.clip(LLShape.Pill).background(color.copy(alpha = .16f)).padding(horizontal = 12.dp, vertical = 4.dp),
)

/** LocalLedger's segmented control: grey track, the chosen option raised and neutral (never coral). */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Int = 48) {
    Row(modifier.clip(LLShape.Card).background(LL.Sub).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).height(height.dp).clip(LLShape.Small)
                    .background(androidx.compose.animation.animateColorAsState(if (on) LL.Card else Color.Transparent, llTween(160), label = "seg").value)
                    .semantics { this.selected = on; role = Role.Tab }.tappable { onSelect(o) },
                contentAlignment = Alignment.Center,
            ) { Text(label(o), style = LLType.Small, fontWeight = FontWeight.SemiBold, color = if (on) LL.Text else LL.Muted, maxLines = 1) }
        }
    }
}

/** A tappable option chip; selected = light outline (LocalLedger's neutral selected state). */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, dot: Color? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 48.dp).clip(LLShape.Small)
            .background(if (selected) LL.Text else Color.Transparent)
            .border(1.dp, if (selected) LL.Text else LL.Track, LLShape.Small)
            .semantics { this.selected = selected }.tappable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        dot?.let { Dot(it) }
        Text(text, color = if (selected) LL.Bg else LL.Text2, fontWeight = FontWeight.Medium, style = LLType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Button(onClick, modifier.height(52.dp).pressScale(src, enabled), enabled = enabled, shape = LLShape.Button, interactionSource = src,
        colors = ButtonDefaults.buttonColors(containerColor = LL.Coral, contentColor = LL.OnCoral, disabledContainerColor = LL.Border, disabledContentColor = LL.Muted),
    ) { Text(text, style = LLType.BodyStrong) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Button(onClick, modifier.height(52.dp).pressScale(src).border(1.dp, LL.Track, LLShape.Button), shape = LLShape.Button, interactionSource = src,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = LL.Text)) { Text(text, style = LLType.BodyStrong) }
}

/** Shows 1500000 as 1,500,000 while typing; the value itself stays plain digits. */
internal object Thousands : androidx.compose.ui.text.input.VisualTransformation {
    fun format(raw: String): String {
        val n = raw.indexOfFirst { !it.isDigit() }.let { if (it < 0) raw.length else it }
        return buildString { raw.forEachIndexed { i, c -> if (i in 1 until n && (n - i) % 3 == 0) append(','); append(c) } }
    }
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val raw = text.text
        val n = raw.indexOfFirst { !it.isDigit() }.let { if (it < 0) raw.length else it }
        fun toOut(o: Int) = o + (1 until minOf(o, n)).count { (n - it) % 3 == 0 }
        val map = object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int) = toOut(offset)
            override fun transformedToOriginal(offset: Int) = (raw.length downTo 0).first { toOut(it) <= offset }
        }
        return androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(format(raw)), map)
    }
}

@Composable
fun LLField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, number: Boolean = false, label: String? = null) =
    OutlinedTextField(
        value, onChange, modifier, singleLine = true,
        label = label?.let { { Text(it) } },
        placeholder = { Text(placeholder) },
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        visualTransformation = if (number) Thousands else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = LLShape.Card,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = LL.Sub, unfocusedContainerColor = LL.Sub,
            focusedBorderColor = LL.Muted, unfocusedBorderColor = Color.Transparent,
            focusedTextColor = LL.Text, unfocusedTextColor = LL.Text, cursorColor = LL.Coral,
        ),
    )

/** A full-width row with a label, hint and an on/off switch. */
@Composable
fun SwitchRow(title: String, hint: String, checked: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        icon?.let { IconTile(it) }
        Column(Modifier.weight(1f)) {
            Text(title, color = LL.Text, fontWeight = FontWeight.Medium, style = LLType.Body)
            if (hint.isNotBlank()) Muted(hint)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = LL.Pos, checkedThumbColor = LL.Text, uncheckedTrackColor = LL.Track, uncheckedBorderColor = Color.Transparent))
    }
}

/** A row that opens something: optional amber count badge, title, hint, chevron. */
@Composable
fun LinkRow(title: String, hint: String, onClick: () -> Unit, badge: String? = null, badgeColor: Color = LL.Amber, icon: ImageVector? = null) {
    Row(Modifier.fillMaxWidth().tappable(onClick = onClick).card().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        badge?.let {
            Box(Modifier.size(40.dp).clip(CircleShape).background(badgeColor.copy(alpha = .22f)), contentAlignment = Alignment.Center) {
                Text(it, color = badgeColor, style = LLType.CardTitle, fontWeight = FontWeight.SemiBold)
            }
        }
        if (badge == null) icon?.let { IconTile(it, badgeColor) }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = LL.Text)
            if (hint.isNotBlank()) Muted(hint)
        }
        Glyph(LLIcons.ChevronRight)
    }
}

/** Centered icon + one short line, for empty lists. */
@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, LL.Muted, 48)
        Text(text, style = LLType.Body, color = LL.Muted)
    }

/** The one "sheet has no transactions" message, so every screen says it the same way. */
@Composable
fun NoTransactions() = Box(Modifier.fillMaxWidth().card()) { EmptyState(LLIcons.List, "No transactions in your sheet yet") }

/** A small tinted square holding an icon, at the start of a row (settings-list style). */
@Composable
fun IconTile(icon: ImageVector, tint: Color = LL.Muted, size: Int = 34) =
    Box(Modifier.size(size.dp).clip(LLShape.Small).background(tint.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
        Glyph(icon, tint, size * 11 / 20)
    }

/** Card section with hairline-separated rows. */
@Composable
fun ListCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().card()) { content() }
}

@Composable
fun RowScope.Spacer1() = androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

/** One of [LLIcons] at a given size; decorative unless [description] is set. */
@Composable
fun Glyph(icon: ImageVector, tint: Color = LL.Muted, size: Int = 20, description: String? = null, modifier: Modifier = Modifier) =
    androidx.compose.material3.Icon(icon, description, modifier.size(size.dp), tint = tint)

/** Shown at the top of a tab until the sheet has been read; false = carry on with the screen. */
@Composable
fun NotLoaded(state: com.localledger.spending.UiState): Boolean {
    if (state.loaded) return false
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardTitle(if (state.error != null) "Couldn't read your sheet" else "Loading your sheet…")
        Muted(if (state.error != null) "${state.error}" else "Loading…", 14)
    }
    return true
}

/**
 * The one page header: "‹ Back" (only on pages opened over a tab), then the title with [trailing]
 * (usually the month stepper) at its right. Wraps the trailing part under the title when it doesn't fit.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Column(modifier) {
        if (onBack != null) BackButton("Back", onBack)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(LLSpace.s)) {
            Box(Modifier.align(Alignment.CenterVertically)) { Title(title) }
            if (trailing != null) Box(Modifier.align(Alignment.CenterVertically)) { trailing() }
        }
    }
}

/**
 * Swipe sideways on a header to step: right = back ([onPrev]), left = forward ([onNext]), like turning pages; null = nothing that way.
 * The header follows the finger with resistance, then springs home; a far drag or a quick flick both count.
 */
@Composable
fun Modifier.swipeSteps(onPrev: (() -> Unit)?, onNext: (() -> Unit)?): Modifier {
    val prev by androidx.compose.runtime.rememberUpdatedState(onPrev)
    val next by androidx.compose.runtime.rememberUpdatedState(onNext)
    val haptics = rememberHaptics()
    val off = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return pointerInput(Unit) {
        var total = 0f
        val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { total = 0f; tracker.resetTracking(); scope.launch { off.stop() } },
            onDragCancel = { scope.launch { off.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)) } },
            onDragEnd = {
                val v = tracker.calculateVelocity().x
                val step = 56.dp.toPx(); val flick = 700.dp.toPx(); val nudge = 12.dp.toPx()
                val dir = when { total > step || (v > flick && total > nudge) -> 1; total < -step || (v < -flick && total < -nudge) -> -1; else -> 0 }
                val go = when (dir) { 1 -> prev; -1 -> next; else -> null }
                if (go != null) { haptics.tick(); go() } else if (dir != 0) haptics.reject()
                // home again, carrying the release speed so there is no seam
                scope.launch { off.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), v) }
            },
        ) { change, dx ->
            change.consume(); total += dx
            tracker.addPosition(change.uptimeMillis, change.position)
            scope.launch { off.snapTo(rubberband(total, size.width.toFloat().coerceAtLeast(1f), 0.35f)) }
        }
    }.graphicsLayer { translationX = off.value }
}

/** "‹ Back"-style link at the top of overlay screens: chevron + label, 48 dp tall. */
@Composable
fun BackButton(label: String, onClick: () -> Unit) {
    Row(Modifier.heightIn(min = 48.dp).clip(LLShape.Card).clickable(onClick = onClick).padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Glyph(LLIcons.ChevronLeft, LL.Muted, 20)
        Text(label, style = LLType.Body, color = LL.Muted)
    }
}

// ---------- small icons in LocalLedger's stroke style ----------

private fun strokeIcon(name: String, build: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
        fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round, strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        pathBuilder = build,
    ).build()

object LLIcons {
    val Home = strokeIcon("home") { moveTo(3f, 10.5f); lineTo(12f, 3f); lineTo(21f, 10.5f); lineTo(21f, 21f); lineTo(3f, 21f); close() }
    val Review = strokeIcon("review") {
        moveTo(9f, 11f); lineTo(12f, 14f); lineTo(20f, 6f)
        moveTo(20f, 12f); lineTo(20f, 19f); arcTo(2f, 2f, 0f, false, true, 18f, 21f); lineTo(6f, 21f)
        arcTo(2f, 2f, 0f, false, true, 4f, 19f); lineTo(4f, 5f); arcTo(2f, 2f, 0f, false, true, 6f, 3f); lineTo(15f, 3f)
    }
    val Plan = strokeIcon("plan") {
        moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 3f, 12f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        moveTo(17f, 12f); arcTo(5f, 5f, 0f, true, true, 7f, 12f); arcTo(5f, 5f, 0f, true, true, 17f, 12f)
        moveTo(12.5f, 12f); arcTo(0.5f, 0.5f, 0f, true, true, 11.5f, 12f); arcTo(0.5f, 0.5f, 0f, true, true, 12.5f, 12f)
    }
    val Eye = strokeIcon("eye") {
        moveTo(2f, 12f); curveTo(4.5f, 7f, 8f, 5f, 12f, 5f); curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
        curveTo(19.5f, 17f, 16f, 19f, 12f, 19f); curveTo(8f, 19f, 4.5f, 17f, 2f, 12f); close()
        moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 9f, 12f); arcTo(3f, 3f, 0f, true, true, 15f, 12f)
    }
    val EyeOff = strokeIcon("eye-off") {
        moveTo(2f, 12f); curveTo(4.5f, 7f, 8f, 5f, 12f, 5f); curveTo(16f, 5f, 19.5f, 7f, 22f, 12f)
        curveTo(19.5f, 17f, 16f, 19f, 12f, 19f); curveTo(8f, 19f, 4.5f, 17f, 2f, 12f); close()
        moveTo(3f, 3f); lineTo(21f, 21f)
    }
    // small UI icons, same 1.8 stroke as the tab icons (instead of ‹ › ▲ ✕ characters, which sit on the text baseline)
    val ChevronLeft = strokeIcon("chevron-left") { moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f) }
    val ChevronRight = strokeIcon("chevron-right") { moveTo(9f, 18f); lineTo(15f, 12f); lineTo(9f, 6f) }
    val ChevronUp = strokeIcon("chevron-up") { moveTo(6f, 15f); lineTo(12f, 9f); lineTo(18f, 15f) }
    val ChevronDown = strokeIcon("chevron-down") { moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f) }
    val ArrowUp = strokeIcon("arrow-up") { moveTo(12f, 19f); lineTo(12f, 5f); moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f) }
    val ArrowDown = strokeIcon("arrow-down") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(6f, 13f); lineTo(12f, 19f); lineTo(18f, 13f) }
    val Close = strokeIcon("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Refresh = strokeIcon("refresh") {
        moveTo(20f, 11f); arcTo(8f, 8f, 0f, false, false, 6.3f, 6.3f); lineTo(4f, 8.5f)
        moveTo(4f, 4f); lineTo(4f, 8.5f); lineTo(8.5f, 8.5f)
        moveTo(4f, 13f); arcTo(8f, 8f, 0f, false, false, 17.7f, 17.7f); lineTo(20f, 15.5f)
        moveTo(20f, 20f); lineTo(20f, 15.5f); lineTo(15.5f, 15.5f)
    }
    val Check = strokeIcon("check") { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
    /** An empty ring: a to-do not done yet (pairs with [Check]). */
    val Circle = strokeIcon("circle") { moveTo(19f, 12f); arcToRelative(7f, 7f, 0f, true, true, -14f, 0f); arcToRelative(7f, 7f, 0f, true, true, 14f, 0f) }
    val Minus = strokeIcon("minus") { moveTo(5f, 12f); lineTo(19f, 12f) }
    val Plus = strokeIcon("plus") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    val Trash = strokeIcon("trash") {
        moveTo(4f, 7f); lineTo(20f, 7f); moveTo(10f, 11f); lineTo(10f, 17f); moveTo(14f, 11f); lineTo(14f, 17f)
        moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f); moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
    }
    val Grip = strokeIcon("grip") {
        moveTo(9f, 6f); lineTo(9.01f, 6f); moveTo(15f, 6f); lineTo(15.01f, 6f); moveTo(9f, 12f); lineTo(9.01f, 12f)
        moveTo(15f, 12f); lineTo(15.01f, 12f); moveTo(9f, 18f); lineTo(9.01f, 18f); moveTo(15f, 18f); lineTo(15.01f, 18f)
    }
    // three sliders, a common "settings" sign
    val Settings = strokeIcon("settings") {
        moveTo(4f, 6f); lineTo(20f, 6f); moveTo(4f, 12f); lineTo(20f, 12f); moveTo(4f, 18f); lineTo(20f, 18f)
        moveTo(11f, 6f); arcTo(2f, 2f, 0f, true, true, 7f, 6f); arcTo(2f, 2f, 0f, true, true, 11f, 6f)
        moveTo(17f, 12f); arcTo(2f, 2f, 0f, true, true, 13f, 12f); arcTo(2f, 2f, 0f, true, true, 17f, 12f)
        moveTo(10f, 18f); arcTo(2f, 2f, 0f, true, true, 6f, 18f); arcTo(2f, 2f, 0f, true, true, 10f, 18f)
    }
    val Reports = strokeIcon("reports") { moveTo(4f, 20f); lineTo(4f, 10f); moveTo(10f, 20f); lineTo(10f, 4f); moveTo(16f, 20f); lineTo(16f, 13f); moveTo(22f, 20f); lineTo(2f, 20f) }
    val List = strokeIcon("list") {
        moveTo(8f, 6f); lineTo(21f, 6f); moveTo(8f, 12f); lineTo(21f, 12f); moveTo(8f, 18f); lineTo(21f, 18f)
        moveTo(3f, 6f); lineTo(3.01f, 6f); moveTo(3f, 12f); lineTo(3.01f, 12f); moveTo(3f, 18f); lineTo(3.01f, 18f)
    }
    val Edit = strokeIcon("edit") {
        moveTo(4f, 20f); lineTo(8f, 19f); lineTo(19f, 8f); lineTo(16f, 5f); lineTo(5f, 16f); close(); moveTo(14f, 7f); lineTo(17f, 10f)
    }
    val Bell = strokeIcon("bell") {
        moveTo(6f, 16f); lineTo(6f, 11f); arcTo(6f, 6f, 0f, false, true, 18f, 11f); lineTo(18f, 16f); lineTo(20f, 18f); lineTo(4f, 18f); close()
        moveTo(10f, 21f); lineTo(14f, 21f)
    }
    val Lock = strokeIcon("lock") {
        moveTo(5f, 11f); lineTo(19f, 11f); lineTo(19f, 21f); lineTo(5f, 21f); close()
        moveTo(8f, 11f); lineTo(8f, 7f); arcTo(4f, 4f, 0f, false, true, 16f, 7f); lineTo(16f, 11f)
    }
    val Sheet = strokeIcon("sheet") {
        moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(4f, 10f); lineTo(20f, 10f); moveTo(4f, 15f); lineTo(20f, 15f); moveTo(10f, 4f); lineTo(10f, 20f)
    }
    val External = strokeIcon("external") {
        moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); moveTo(20f, 4f); lineTo(11f, 13f)
        moveTo(18f, 14f); lineTo(18f, 20f); lineTo(4f, 20f); lineTo(4f, 6f); lineTo(10f, 6f)
    }
    val Swap = strokeIcon("swap") {
        moveTo(4f, 8f); lineTo(20f, 8f); moveTo(16f, 4f); lineTo(20f, 8f); lineTo(16f, 12f)
        moveTo(20f, 16f); lineTo(4f, 16f); moveTo(8f, 12f); lineTo(4f, 16f); lineTo(8f, 20f)
    }
    val Shield = strokeIcon("shield") {
        moveTo(12f, 3f); lineTo(20f, 6f); lineTo(20f, 12f); curveTo(20f, 16.5f, 16.5f, 19.5f, 12f, 21f); curveTo(7.5f, 19.5f, 4f, 16.5f, 4f, 12f); lineTo(4f, 6f); close()
    }
    val Logout = strokeIcon("logout") {
        moveTo(10f, 4f); lineTo(4f, 4f); lineTo(4f, 20f); lineTo(10f, 20f)
        moveTo(9f, 12f); lineTo(21f, 12f); moveTo(17f, 8f); lineTo(21f, 12f); lineTo(17f, 16f)
    }
    val Calendar = strokeIcon("calendar") {
        moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(4f, 10f); lineTo(20f, 10f); moveTo(8f, 3f); lineTo(8f, 7f); moveTo(16f, 3f); lineTo(16f, 7f)
    }
    val Info = strokeIcon("info") {
        moveTo(21f, 12f); arcTo(9f, 9f, 0f, true, true, 3f, 12f); arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        moveTo(12f, 11f); lineTo(12f, 16f); moveTo(12f, 8f); lineTo(12.01f, 8f)
    }
    val Repeat = strokeIcon("repeat") {
        moveTo(4f, 11f); lineTo(4f, 9f); arcTo(3f, 3f, 0f, false, true, 7f, 6f); lineTo(20f, 6f); moveTo(17f, 3f); lineTo(20f, 6f); lineTo(17f, 9f)
        moveTo(20f, 13f); lineTo(20f, 15f); arcTo(3f, 3f, 0f, false, true, 17f, 18f); lineTo(4f, 18f); moveTo(7f, 21f); lineTo(4f, 18f); lineTo(7f, 15f)
    }
    val Wallet = strokeIcon("wallet") {
        moveTo(4f, 7f); lineTo(20f, 7f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(4f, 7f); lineTo(16f, 3.5f); lineTo(17f, 7f); moveTo(16f, 13.5f); lineTo(16.01f, 13.5f)
    }
}

/** The b/s brand mark (res/drawable/ic_mark.xml), sized by height; 36:23 aspect. */
@Composable
fun BrandMark(height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(com.localledger.spending.R.drawable.ic_mark), "BudgetSpend",
        modifier.height(height).width(height * 36f / 23f),
    )
