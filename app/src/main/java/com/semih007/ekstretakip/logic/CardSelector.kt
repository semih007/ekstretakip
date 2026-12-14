package com.semih007.ekstretakip.logic

import com.semih007.ekstretakip.model.Card
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class Cycle(val statement: LocalDate, val due: LocalDate)

data class CalendarMarkers(
    val statements: Map<LocalDate, List<Card>>,
    val payments: Map<LocalDate, List<Card>>
)

object CardSelector {
    private fun clampToMonth(ym: YearMonth, day: Int): LocalDate =
        ym.atDay(minOf(day, ym.lengthOfMonth()))

    private fun Card.isBlocked(date: LocalDate): Boolean =
        TurkishHolidays.isBlocked(date, shiftOnWeekend, shiftOnHoliday, shiftOnHalfDay)

    private fun Card.isCycleBlocked(statement: LocalDate): Boolean =
        isBlocked(statement) || isBlocked(statement.plusDays(dueOffsetDays.toLong()))

    fun cycleFor(card: Card, ym: YearMonth): Cycle {
        var statement = clampToMonth(ym, card.statementDay)
        while (card.isCycleBlocked(statement)) statement = statement.plusDays(1)
        return Cycle(statement, statement.plusDays(card.dueOffsetDays.toLong()))
    }

    fun nextCycle(card: Card, today: LocalDate): Cycle {
        // Önceki ayın kesimi, yalnızca ödeme günü engelli olduğu için de bu aya taşınabilir.
        var earliest = today
        while (card.isCycleBlocked(earliest.minusDays(1))) earliest = earliest.minusDays(1)
        val month = YearMonth.from(earliest)
        val cycle = cycleFor(card, month)
        return if (cycle.statement < today) cycleFor(card, month.plusMonths(1)) else cycle
    }

    fun nextDueDate(card: Card, today: LocalDate): LocalDate =
        nextCycle(card, today.minusDays(card.dueOffsetDays.toLong())).due

    fun daysUntilStatement(card: Card, today: LocalDate): Long =
        ChronoUnit.DAYS.between(today, nextCycle(card, today).statement)

    // En uygun kart: bugünkü harcamanın düşeceği ekstre kesim tarihi
    // (ötelenmişse ötelenmiş hâli) bugünden en uzak olan kart.
    fun pickBest(cards: List<Card>, today: LocalDate): Card? =
        cards.maxByOrNull { daysUntilStatement(it, today) }

    fun markers(cards: List<Card>, month: YearMonth): CalendarMarkers {
        val statements = mutableMapOf<LocalDate, MutableList<Card>>()
        val payments = mutableMapOf<LocalDate, MutableList<Card>>()
        val firstDay = month.atDay(1)
        val lastDay = month.atEndOfMonth()
        for (card in cards) {
            var cycle = nextCycle(card, firstDay)
            while (cycle.statement <= lastDay) {
                statements.getOrPut(cycle.statement) { mutableListOf() }.add(card)
                cycle = nextCycle(card, cycle.statement.plusDays(1))
            }
            var due = nextDueDate(card, firstDay)
            while (due <= lastDay) {
                payments.getOrPut(due) { mutableListOf() }.add(card)
                due = nextDueDate(card, due.plusDays(1))
            }
        }
        return CalendarMarkers(statements, payments)
    }
}
