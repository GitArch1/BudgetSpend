package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards the design rules in source: screens use the theme's tokens, never their own sizes. */
class UiTokensTest {
    // Gradle runs unit tests from the module directory
    private fun uiSources(): Map<String, String> =
        File("src/main/java/com/localledger/spending/ui").listFiles { f -> f.extension == "kt" }!!.associate { it.name to it.readText() }

    @Test fun noRawFontSizesOutsideTheme() {
        val bad = uiSources().filterKeys { it != "Theme.kt" }
            .flatMap { (f, s) -> Regex("""fontSize\s*=\s*\d+(\.\d+)?\.sp""").findAll(s).map { "$f: ${it.value}" } }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun screensUseScreenHeader() {
        val bad = uiSources().filterKeys { it != "Components.kt" }.filterValues { Regex("""\bTitle\(""").containsMatchIn(it) }.keys
        assertEquals(emptySet<String>(), bad)
        assertTrue(!uiSources().getValue("Home.kt").contains("\"CATEGORY BUDGETS\""))
    }

    @Test fun noGlyphIconsOrAdHocEmptyText() {
        val glyphs = uiSources().flatMap { (f, s) -> listOf("✓", "○").filter { it in s }.map { "$f: $it" } }
        assertEquals(emptyList<String>(), glyphs)
        val empty = uiSources().filterKeys { it != "Components.kt" }.filterValues { "No transactions in your sheet yet" in it }.keys
        assertEquals(emptySet<String>(), empty)
    }

    @Test fun onlyTokenCornerRadii() {
        val bad = uiSources().filterKeys { it != "Theme.kt" }
            .flatMap { (f, s) -> Regex("""RoundedCornerShape\(\d+\.dp\)""").findAll(s).map { "$f: ${it.value}" } }
        assertEquals(emptyList<String>(), bad)
    }
}
