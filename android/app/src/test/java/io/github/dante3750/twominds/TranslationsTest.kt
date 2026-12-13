package io.github.dante3750.twominds

import io.github.dante3750.twominds.ui.*
import org.junit.Assert.*
import org.junit.Test

/** Every Hindi and Malayalam string keeps the same {0} {1} placeholders as the English one, or the app would show raw braces or drop names. */
class TranslationsTest {
    private val ph = Regex("\\{\\d}")
    private fun check(name: String, map: Map<String, String>) {
        val bad = map.filter { (en, t) -> ph.findAll(en).map { it.value }.toSet() != ph.findAll(t).map { it.value }.toSet() }
        assertTrue("$name: placeholders differ in ${bad.size} strings, e.g. ${bad.entries.take(5)}", bad.isEmpty())
    }
    @Test fun hindiPlaceholders() = check("Hindi", HI)
    @Test fun malayalamPlaceholders() = check("Malayalam", ML)
    /** the language picker shows each language in its own name, so these must never be translated */
    @Test fun languageNamesStayAsTheyAre() {
        listOf("English", "हिन्दी", "മലയാളം").forEach { assertTrue("$it is translated", it !in HI && it !in ML) }
    }
    @Test fun noEmptyTranslations() {
        assertTrue(HI.filter { it.value.isBlank() }.keys.toString(), HI.values.none { it.isBlank() })
        assertTrue(ML.filter { it.value.isBlank() }.keys.toString(), ML.values.none { it.isBlank() })
    }
}
