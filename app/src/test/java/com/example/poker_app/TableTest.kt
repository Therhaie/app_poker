package com.example.poker_app

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class TableTest {
    @Test fun amountsKeepDisplayUnitsAndSeparators() {
        assertThat(amount("Pot 12,5 BB")).isEqualTo("12,5 BB")
        assertThat(amount("$1,200.50")).isEqualTo("1,200.50")
        assertThat(amount("2.7k")).isEqualTo("2.7k")
        assertThat(amount("Player33")).isNull()
        assertThat(amount("all in")).isNull()
    }

    @Test fun acceptsCommonCardNotation() {
        assertThat(cardCode("10♥")).isEqualTo("Th")
        assertThat(cardCode("aS")).isEqualTo("As")
        assertThat(cardCode("Q")).isEqualTo("Q")
        assertThat(cardCode("1s")).isNull()
    }

    @Test fun incompleteAndDuplicateCardsDoNotEnterRange() {
        assertThat(rangeKey("A K")).isNull()
        assertThat(rangeKey("Ac Ac")).isNull()
        assertThat(rangeKey("Jh")).isNull()
        assertThat(rangeKey("Qc Kd Ah")).isNull()
    }

    @Test fun allDeckPairsMapTo169RangeClasses() {
        val deck = ranks.flatMap { rank -> "shdc".map { suit -> "$rank$suit" } }
        val combos = deck.flatMapIndexed { i, a -> deck.drop(i + 1).map { b ->
            val key = requireNotNull(rangeKey("$a $b"))
            assertThat(rangeKey("$b $a")).isEqualTo(key)
            key
        } }.groupingBy { it }.eachCount()
        assertThat(combos).hasSize(169)
        assertThat(combos["AA"]).isEqualTo(6)
        assertThat(combos["AKs"]).isEqualTo(4)
        assertThat(combos["AKo"]).isEqualTo(12)
    }

    @Test fun autoPlacementUsesOneWordOnce() {
        val regions = Profile("test").regions
        val moved = calibrate(regions, listOf(Word("25", Box(.51f, .88f, .04f, .03f))))
        assertThat(moved.getValue(Slot.HERO).x).isEqualTo(.51f)
        assertThat(slots.count { moved[it] != regions[it] }).isEqualTo(1)
        assertThat(calibrate(regions, emptyList())).isEqualTo(regions)
    }

    @Test fun wholeTableSelectionScalesCoordinates() {
        val center = Slot.FLOP3.initial.inside(Box(.7f, .3f, .4f, .5f))
        assertThat(center.x).isWithin(.0001f).of(.7f)
        assertThat(center.y).isWithin(.0001f).of(.3f)
        assertThat(center.h).isWithin(.0001f).of(.07f)
        assertThat(Box(-1f, 4f, .2f, .4f).fit()).isEqualTo(Box(.1f, .8f, .2f, .4f))
    }

    @Test fun timelineHasBoundedWorkAndValidTimestamps() {
        assertThat(sampleTimes(0)).containsExactly(0L)
        assertThat(sampleTimes(5100)).containsExactly(0L, 2000L, 4000L).inOrder()
        val longClip = sampleTimes(3600000)
        assertThat(longClip.size).isAtMost(240)
        assertThat(longClip.last()).isLessThan(3600000L)
    }
}
