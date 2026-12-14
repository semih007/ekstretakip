package com.semih007.ekstretakip.logic

import com.semih007.ekstretakip.model.Card
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hafta sonuna bitişik resmî tatiller ve yarım gün tatil için öteleme senaryoları.
 * Kesim ve son ödeme birlikte ötelenir, iki tarih arasındaki gün sayısı korunur.
 * Kısaltmalar: wk = hafta sonu, hol = resmî tatil, half = yarım gün.
 */
class HolidayAdjacencyTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun card(day: Int, wk: Boolean, hol: Boolean, half: Boolean, offset: Int = 10) =
        Card("A", "A", day, offset, wk, hol, half)
    private fun stmt(day: Int, ym: String, wk: Boolean, hol: Boolean, half: Boolean) =
        CardSelector.cycleFor(card(day, wk, hol, half), YearMonth.parse(ym)).statement

    // ---- Cuma günü tatil (sonrasında hafta sonu) ----
    @Test fun fridayHoliday_1Mayis2026() {
        assertEquals(d("2026-05-04"), stmt(1, "2026-05", true, true, false))   // Cum → Pzt
        assertEquals(d("2026-05-01"), stmt(1, "2026-05", true, false, false))  // yalnız hafta sonu: tatil engellemez
        assertEquals(d("2026-05-02"), stmt(1, "2026-05", false, true, false))  // yalnız tatil: Cumartesi açık sayılır
    }

    @Test fun fridayHoliday_1Ocak2027_and_23Nisan2027() {
        assertEquals(d("2027-01-04"), stmt(1, "2027-01", true, true, false))
        assertEquals(d("2027-01-02"), stmt(1, "2027-01", false, true, false))
        assertEquals(d("2027-04-26"), stmt(23, "2027-04", true, true, false))
        assertEquals(d("2027-04-24"), stmt(23, "2027-04", false, true, false))
    }

    @Test fun fridayHolidayCrossesMonth_30Agustos2030() {
        val c = card(30, true, true, false)
        assertEquals(d("2030-09-02"), CardSelector.cycleFor(c, YearMonth.parse("2030-08")).statement)
        assertEquals(d("2030-09-02"), CardSelector.nextCycle(c, d("2030-08-31")).statement)
        assertEquals(3L, CardSelector.daysUntilStatement(c, d("2030-08-30")))
        // Ağustos takviminde kesim yok, Eylül'de iki kesim var
        assertTrue(CardSelector.markers(listOf(c), YearMonth.parse("2030-08")).statements.isEmpty())
        val sep = CardSelector.markers(listOf(c), YearMonth.parse("2030-09")).statements.keys
        assertEquals(setOf(d("2030-09-02"), d("2030-09-30")), sep)
    }

    // ---- Pazartesi günü tatil (öncesinde hafta sonu) ----
    @Test fun mondayHoliday_19Mayis2025_1Mayis2028_15Temmuz2030() {
        assertEquals(d("2025-05-20"), stmt(19, "2025-05", true, true, false))
        assertEquals(d("2025-05-19"), stmt(19, "2025-05", true, false, false))
        assertEquals(d("2028-05-02"), stmt(1, "2028-05", true, true, false))
        assertEquals(d("2030-07-16"), stmt(15, "2030-07", true, true, false))
    }

    @Test fun saturdayStatementRollsOverSundayAndMondayHoliday() {
        // 29.04.2028 Cmt → Paz → 1 Mayıs Pzt tatil → 2 Mayıs Sal
        assertEquals(d("2028-05-02"), stmt(29, "2028-04", true, true, false))
        assertEquals(d("2028-05-01"), stmt(29, "2028-04", true, false, false))
        assertEquals(d("2028-05-02"), CardSelector.nextCycle(card(29, true, true, false), d("2028-04-30")).statement)
    }

    // ---- Tatil hafta sonuna denk geliyor ----
    @Test fun saturdayAndSundayHolidays() {
        assertEquals(d("2025-09-01"), stmt(30, "2025-08", true, true, false)) // 30 Ağustos Cmt
        assertEquals(d("2025-08-31"), stmt(30, "2025-08", false, true, false))
        assertEquals(d("2028-04-24"), stmt(23, "2028-04", true, true, false)) // 23 Nisan Paz
        assertEquals(d("2028-04-24"), stmt(23, "2028-04", false, true, false))
        assertEquals(d("2028-07-17"), stmt(15, "2028-07", true, true, false)) // 15 Temmuz Cmt
    }

    // ---- 28 Ekim yarım gün + 29 Ekim + hafta sonu ----
    @Test fun halfDayThursdayThenFridayHolidayThenWeekend_2027() {
        assertEquals(d("2027-11-01"), stmt(28, "2027-10", true, true, true))
        // Yarım gün kapalı olsa bile 7 Kasım Pazar günkü ödeme kesimi de öteler.
        assertEquals(d("2027-11-01"), stmt(28, "2027-10", true, true, false))
        assertEquals(d("2027-10-29"), stmt(28, "2027-10", false, false, true))
    }

    @Test fun halfDayOnSaturday_2028() {
        assertEquals(d("2028-10-30"), stmt(28, "2028-10", true, true, false))
        assertEquals(d("2028-10-28"), stmt(28, "2028-10", false, true, false))  // Cmt, hafta sonu kapalı
        assertEquals(d("2028-10-29"), stmt(28, "2028-10", false, false, true))  // yarım gün → Paz
        assertEquals(d("2028-10-30"), stmt(29, "2028-10", true, true, true))
    }

    @Test fun halfDayOnSunday_2029() {
        assertEquals(d("2029-10-30"), stmt(28, "2029-10", true, true, false)) // Paz → 29 Pzt tatil → Sal
        assertEquals(d("2029-10-29"), stmt(28, "2029-10", true, false, false))
        assertEquals(d("2029-10-28"), stmt(28, "2029-10", false, true, false))
    }

    // ---- Yıl geçişi ----
    @Test fun dec31SundayRollsPastNewYearMonday_2028() {
        val c = card(31, true, true, false)
        assertEquals(d("2029-01-02"), CardSelector.cycleFor(c, YearMonth.parse("2028-12")).statement)
        assertEquals(d("2029-01-01"), stmt(31, "2028-12", true, false, false))
        assertEquals(d("2029-01-02"), CardSelector.nextCycle(c, d("2029-01-01")).statement)
        // Kasım kesimi, 10 Aralık Pazar günkü ödeme nedeniyle 1 Aralık'a taşınır.
        assertEquals(setOf(d("2028-12-01")),
            CardSelector.markers(listOf(c), YearMonth.parse("2028-12")).statements.keys)
        assertEquals(setOf(d("2029-01-02")),
            CardSelector.markers(listOf(c), YearMonth.parse("2029-01")).statements.keys)
        assertEquals(Cycle(d("2029-02-02"), d("2029-02-12")), CardSelector.nextCycle(c, d("2029-02-01")))
    }

    // ---- Son ödeme tatile/hafta sonuna denk geliyor ----
    @Test fun dueOnSaturdayHoliday_1Mayis2027() {
        val c = card(21, true, true, false, offset = 10)
        // 3 Mayıs için kesim 23 Nisan'a gelir. Ardından hafta sonu da atlanır.
        val expected = Cycle(d("2027-04-26"), d("2027-05-06"))
        assertEquals(expected, CardSelector.cycleFor(c, YearMonth.parse("2027-04")))
        assertEquals(Cycle(d("2027-04-22"), d("2027-05-02")),
            CardSelector.cycleFor(card(21, false, true, false), YearMonth.parse("2027-04")))
        assertEquals(expected.due, CardSelector.nextDueDate(c, d("2027-05-01")))
        assertTrue(expected.due in CardSelector.markers(listOf(c), YearMonth.parse("2027-05")).payments.keys)
    }

    @Test fun dueOnNewYearSaturday_2028() {
        val c = card(22, true, true, false, offset = 10)
        assertEquals(d("2028-01-03"), CardSelector.cycleFor(c, YearMonth.parse("2027-12")).due)
        assertEquals(d("2028-01-03"), CardSelector.nextDueDate(c, d("2028-01-01")))
    }
}
