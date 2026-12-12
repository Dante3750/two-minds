package io.github.dante3750.twominds

import io.github.dante3750.twominds.data.*
import org.junit.Assert.*
import org.junit.Test

/** Game rules that both phones must agree on: levels, titles, tiers, badges. */
class RulesTest {
    @Test fun levelsStartAtOne() {
        val l = levelOf(0)
        assertEquals(1, l.lv); assertEquals(0, l.into); assertEquals(150, l.need)
    }
    @Test fun levelUpAt150Xp() {
        assertEquals(2, levelOf(150).lv)
        assertEquals(1, levelOf(149).lv)
    }
    @Test fun eachLevelNeedsMoreXp() {
        var prev = 0
        for (lv in 1..30) { val need = levelOf((1 until lv).sumOf { n -> needFor(n) }).need; assertTrue(need >= prev); prev = need }
    }
    private fun needFor(lv: Int): Int { var need = 150; repeat(lv - 1) { need = Math.round(need * 1.18).toInt() }; return need }
    @Test fun negativeXpIsLevelOne() = assertEquals(1, levelOf(-50).lv)
    @Test fun overallLevelIsAThirdOfXp() = assertEquals(levelOf(300).lv, overallLevel(900).lv)
    @Test fun titles() {
        assertEquals("Rookie", titleFor(1)); assertEquals("Quizzer", titleFor(3)); assertEquals("Grandmaster", titleFor(99))
        assertEquals("Expert", titleFor(12, TOPIC_TITLES))
    }
    @Test fun tiers() {
        assertEquals("bronze", tierOf(0).id); assertEquals("silver", tierOf(400).id); assertEquals("diamond", tierOf(100000).id)
    }
    @Test fun badgesHaveUniqueIds() = assertEquals(BADGES.size, BADGES.map { it.id }.toSet().size)
    @Test fun initialsHandleEmojiAndHindi() {
        assertEquals("A", initial("ananya")); assertEquals("?", initial("  ")); assertEquals("अ", initial("अनन्या"))
    }
}
