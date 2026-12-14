package com.semih007.ekstretakip.logic

import com.semih007.ekstretakip.model.Card
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardSelectorTest {
    private fun card(name: String, day: Int, offset: Int = 10, adjust: Boolean = false) =
        Card(name, name, day, offset, adjust, adjust, false)

    @Test
    fun twoCardsAcrossNovemberAndYearEnd() {
        val a = card("A", 16)
        val b = card("B", 29)
        val cards = listOf(a, b)
        for (day in 1..30) {
            val today = LocalDate.of(2026, 11, day)
            assertEquals(today.toString(), if (day in 17..29) a else b, CardSelector.pickBest(cards, today))
        }
        assertEquals(b, CardSelector.pickBest(cards, LocalDate.parse("2026-12-31")))
    }

    @Test
    fun threeCardsAcrossNovemberAndYearEnd() {
        val a = card("A", 5)
        val b = card("B", 16)
        val c = card("C", 27)
        val cards = listOf(a, b, c)
        for (day in 1..30) {
            val today = LocalDate.of(2026, 11, day)
            val expected = when (day) {
                in 6..16 -> a
                in 17..27 -> b
                else -> c
            }
            assertEquals(today.toString(), expected, CardSelector.pickBest(cards, today))
        }
        assertEquals(c, CardSelector.pickBest(cards, LocalDate.parse("2026-12-31")))
    }

    @Test
    fun monthEndCards() {
        val x = card("X", 31)
        val y = card("Y", 15)
        for ((date, expected) in listOf("2026-11-15" to x, "2026-11-16" to y,
            "2026-11-30" to y, "2026-12-01" to x, "2027-02-28" to y)) {
            assertEquals(date, expected, CardSelector.pickBest(listOf(x, y), LocalDate.parse(date)))
        }
    }

    @Test
    fun nextStatementIncludesTodayAndClampsShortMonths() {
        for ((today, day, expected) in listOf(
            Triple("2028-02-29", 30, "2028-02-29"),
            Triple("2027-02-28", 29, "2027-02-28"),
            Triple("2027-03-01", 31, "2027-03-31"),
            Triple("2026-12-20", 5, "2027-01-05")
        )) {
            assertEquals(today, LocalDate.parse(expected), CardSelector.nextCycle(card("A", day), LocalDate.parse(today)).statement)
        }
    }

    @Test
    fun tiesFollowInsertionOrderEvenWhenPaymentOffsetsDiffer() {
        val a = card("A", 16, offset = 10)
        val b = card("B", 16, offset = 20)
        for (day in 1..365) {
            val today = LocalDate.ofYearDay(2026, day)
            assertEquals(a, CardSelector.pickBest(listOf(a, b), today))
            assertEquals(b, CardSelector.pickBest(listOf(b, a), today))
        }
    }

    @Test
    fun emptyAndSingleCard() {
        val only = card("A", 31)
        for (day in 1..365) {
            val today = LocalDate.ofYearDay(2026, day)
            assertNull(CardSelector.pickBest(emptyList(), today))
            assertEquals(only, CardSelector.pickBest(listOf(only), today))
        }
    }

    @Test
    fun longerPaymentOffsetDoesNotDetermineRecommendation() {
        val a = card("A", 20, offset = 1)
        val b = card("B", 12, offset = 60)
        val today = LocalDate.parse("2026-11-05")
        assertEquals(15L, CardSelector.daysUntilStatement(a, today))
        assertEquals(7L, CardSelector.daysUntilStatement(b, today))
        assertEquals(a, CardSelector.pickBest(listOf(a, b), today))
    }

    @Test
    fun adjustedStatementCanChangeRecommendation() {
        val a = card("A", 14, offset = 10, adjust = true)
        val b = card("B", 15, offset = 10)
        val today = LocalDate.parse("2026-11-14")
        assertEquals(2L, CardSelector.daysUntilStatement(a, today))
        assertEquals(1L, CardSelector.daysUntilStatement(b, today))
        assertEquals(a, CardSelector.pickBest(listOf(a, b), today))
        assertEquals(b, CardSelector.pickBest(listOf(a.copy(shiftOnWeekend = false, shiftOnHoliday = false), b), today))
    }

    @Test
    fun sundayPaymentMovesBothDatesAndChangesRecommendation() {
        val month = YearMonth.of(2027, 1)
        val original = card("A", 7)
        val shifted = original.copy(shiftOnWeekend = true)
        val seventh = month.atDay(7)
        val expected = Cycle(month.atDay(8), month.atDay(18))

        assertEquals(Cycle(seventh, month.atDay(17)), CardSelector.cycleFor(original, month))
        assertEquals(expected, CardSelector.cycleFor(shifted, month))
        assertEquals(expected, CardSelector.nextCycle(shifted, month.atDay(8)))
        assertEquals(expected.due, CardSelector.nextDueDate(shifted, month.atDay(18)))
        assertEquals(shifted, CardSelector.pickBest(listOf(card("B", 7), shifted), seventh))

        val markers = CardSelector.markers(listOf(shifted), month)
        assertEquals(setOf(expected.statement), markers.statements.keys)
        assertEquals(setOf(expected.due), markers.payments.keys)
    }

    @Test
    fun weekendPaymentCanMoveAWeekdayStatementIntoNextMonth() {
        val a = card("A", 31, offset = 5, adjust = true)
        val september = YearMonth.of(2026, 9)
        val expected = Cycle(september.atDay(2), september.atDay(7))
        assertEquals(expected, CardSelector.cycleFor(a, september.minusMonths(1)))
        assertEquals(expected, CardSelector.nextCycle(a, september.atDay(1)))
        assertEquals(expected.due, CardSelector.nextDueDate(a, september.atDay(7)))
        val markers = CardSelector.markers(listOf(a), september)
        assertEquals(setOf(expected.statement, september.atDay(30)), markers.statements.keys)
        assertEquals(setOf(expected.due), markers.payments.keys)
    }

    @Test
    fun paymentOnFullHolidayMovesBothDatesWithOnlyHolidayEnabled() {
        val a = card("A", 13).copy(shiftOnHoliday = true)
        val april = YearMonth.of(2027, 4)
        assertEquals(Cycle(april.atDay(14), april.atDay(24)), CardSelector.cycleFor(a, april))
    }

    @Test
    fun datesMoveForwardAcrossConsecutiveHolidaysAndWeekend() {
        val a = card("A", 29, offset = 5, adjust = true)
        // 1 ve 2 Kasım kesimlerinde beş gün sonraki ödeme hafta sonuna denk gelir.
        val statement = LocalDate.parse("2027-11-03")
        val due = LocalDate.parse("2027-11-08")
        assertEquals(Cycle(statement, due), CardSelector.cycleFor(a, YearMonth.of(2027, 10)))
        assertEquals(statement, CardSelector.nextCycle(a, statement).statement)
        assertEquals(due, CardSelector.nextDueDate(a, LocalDate.parse("2027-11-02")))

        val markers = CardSelector.markers(listOf(a), YearMonth.of(2027, 11))
        assertEquals(listOf(a), markers.statements[statement])
        assertEquals(listOf(a), markers.payments[due])
    }

    @Test
    fun markersIncludePaymentsForEarlierStatements() {
        val legacy = card("Eski", 1)
        val a = card("A", 4, offset = 60, adjust = true)
        val day = LocalDate.parse("2027-01-04")
        val markers = CardSelector.markers(listOf(legacy, a), YearMonth.from(day))
        assertEquals(listOf(legacy), markers.statements[LocalDate.parse("2027-01-01")])
        assertEquals(listOf(a), markers.statements[day])
        assertEquals(listOf(a), markers.payments[day])
        assertEquals(LocalDate.parse("2027-01-11"), CardSelector.nextDueDate(legacy, day))
    }

    @Test
    fun holidayAndHalfDayFlagsDoNotBlockSaturday() {
        val month = YearMonth.parse("2026-11")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 7, 10, weekend, holiday, halfDay), month)
        assertEquals(LocalDate.parse("2026-11-07"), cycle(false, true, true).statement)
        assertEquals(LocalDate.parse("2026-11-09"), cycle(true, true, true).statement)
    }

    @Test
    fun weekendFlagIndependentlyBlocksSaturday() {
        val month = YearMonth.parse("2026-11")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 14, 10, weekend, holiday, halfDay), month)
        assertEquals(LocalDate.parse("2026-11-16"), cycle(true, false, false).statement)
        assertEquals(LocalDate.parse("2026-11-14"), cycle(false, true, false).statement)
    }

    @Test
    fun octoberHalfDayCanRollIntoFullHoliday() {
        val month = YearMonth.parse("2026-10")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 28, 10, weekend, holiday, halfDay), month)
        assertEquals(LocalDate.parse("2026-10-28"), cycle(false, false, false).statement)
        assertEquals(LocalDate.parse("2026-10-28"), cycle(false, true, false).statement)
        assertEquals(LocalDate.parse("2026-10-29"), cycle(false, false, true).statement)
        assertEquals(LocalDate.parse("2026-10-30"), cycle(false, true, true).statement)
    }

    @Test
    fun fridayHolidayCanStopOnSaturday() {
        val month = YearMonth.parse("2027-10")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 29, 10, weekend, holiday, halfDay), month)
        assertEquals(LocalDate.parse("2027-10-30"), cycle(false, true, false).statement)
        assertEquals(LocalDate.parse("2027-11-01"), cycle(true, true, false).statement)
    }

    @Test
    fun sundayCanRollIntoMondayHoliday() {
        val month = YearMonth.parse("2025-05")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 18, 10, weekend, holiday, halfDay), month)
        assertEquals(LocalDate.parse("2025-05-18"), cycle(false, false, false).statement)
        assertEquals(LocalDate.parse("2025-05-19"), cycle(true, false, false).statement)
        assertEquals(LocalDate.parse("2025-05-20"), cycle(true, true, false).statement)
    }

    @Test
    fun paymentOnSaturdayUsesWeekendFlag() {
        val month = YearMonth.parse("2026-11")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 16, 12, weekend, holiday, halfDay), month)
        assertEquals(Cycle(month.atDay(16), month.atDay(28)), cycle(false, true, true))
        assertEquals(Cycle(month.atDay(18), month.atDay(30)), cycle(true, false, false))
    }

    @Test
    fun paymentOnHalfDayUsesEnabledFlags() {
        val month = YearMonth.parse("2026-10")
        fun cycle(weekend: Boolean, holiday: Boolean, halfDay: Boolean) =
            CardSelector.cycleFor(Card("A", "A", 19, 9, weekend, holiday, halfDay), month)
        assertEquals(Cycle(month.atDay(21), month.atDay(30)), cycle(true, true, true))
        assertEquals(Cycle(month.atDay(20), month.atDay(29)), cycle(false, false, true))
        assertEquals(Cycle(month.atDay(19), month.atDay(28)), cycle(false, false, false))
    }

    @Test
    fun allThreeFlagsCanChangeBestCard() {
        val a = Card("A", "A", 7, 10, true, true, true)
        val b = card("B", 8)
        val today = LocalDate.parse("2026-11-07")
        assertEquals(a, CardSelector.pickBest(listOf(a, b), today))
        assertEquals(b, CardSelector.pickBest(listOf(card("A", 7), b), today))
    }
}
