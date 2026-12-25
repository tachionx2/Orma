package com.tachionx.orma

import com.tachionx.orma.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PlanTest {
    private val today = LocalDate.of(2026, 12, 23)          // a Wednesday
    private fun say(s: String, now: Int = 11 * 60): String = Remind.parse(s, today, now)?.let { "${it.text} | ${it.day} | %d:%02d".format(it.minute / 60, it.minute % 60) + (if (it.every > 0) " | ${it.every}" else "") + (if (it.days > 0) " | d${it.days}" else "") + (if (it.until > 0) " | u${LocalDate.ofEpochDay(it.until)}" else "") + (if (it.step > 1) " | x${it.step}" else "") + (if (it.nth > 0) " | n${it.nth}" else "") + (if (it.skips.isNotEmpty()) " | s" + it.skips.joinToString(",") { d -> LocalDate.ofEpochDay(d).toString() } else "") } ?: "-"
    private fun check(vararg p: Pair<String, String>) { val bad = p.mapNotNull { (s, w) -> val g = say(s); if (g == w) null else "$s -> $g (wanted $w)" }; assertTrue(bad.joinToString("\n"), bad.isEmpty()) }

    @Test fun remindersInItalian() = check(
        "ricordami di chiamare il medico domani alle 10" to "Chiamare il medico | 2026-12-24 | 10:00",
        "Ricordami domani alle 17:30 di comprare il latte" to "Comprare il latte | 2026-12-24 | 17:30",
        "ricordami tra 2 ore di spegnere il forno" to "Spegnere il forno | 2026-12-23 | 13:00",
        "ricordami tra mezz'ora di girare l'arrosto" to "Girare l'arrosto | 2026-12-23 | 11:30",
        "ricordami di prendere il pane" to "Prendere il pane | 2026-12-23 | 12:00",
        "ricordami venerdì di pagare l'affitto" to "Pagare l'affitto | 2026-12-25 | 9:00",
        "ricordami stasera alle 9 di chiamare Luca" to "Chiamare Luca | 2026-12-23 | 21:00",
        "ricordami alle 8 di buttare la spazzatura" to "Buttare la spazzatura | 2026-12-23 | 20:00",
        "ricordami alle 10 di telefonare" to "Telefonare | 2026-12-23 | 22:00",
        "ricordami il 15 gennaio di rinnovare il bollo" to "Rinnovare il bollo | 2027-01-15 | 9:00",
        "ricordami dopodomani mattina la riunione" to "La riunione | 2026-12-25 | 9:00",
        "ricordami il dentista lunedì alle 3 del pomeriggio" to "Il dentista | 2026-12-28 | 15:00",
        "promemoria: bolletta della luce domani" to "Bolletta della luce | 2026-12-24 | 9:00",
        "ricordami di chiamare la banca domani alle 9 e mezza" to "Chiamare la banca | 2026-12-24 | 9:30",
        "ricordami domani sera di innaffiare le piante" to "Innaffiare le piante | 2026-12-24 | 20:00",
        "ricordami a mezzogiorno di mangiare" to "Mangiare | 2026-12-23 | 12:00",
        "ho speso 12 euro di benzina" to "-", "lavoro dalle 9 alle 12" to "-")

    @Test fun otherWordsThatMeanRemember() = check(
        "appuntamento dal dentista domani alle 10" to "Appuntamento dal dentista | 2026-12-24 | 10:00",
        "nuovo appuntamento: commercialista venerdì alle 15" to "Appuntamento commercialista | 2026-12-25 | 15:00",
        "impegno ogni lunedì alle 9 riunione di reparto" to "Impegno riunione di reparto | 2026-12-28 | 9:00 | 7",
        "scadenza bollo auto il 15 gennaio" to "Scadenza bollo auto | 2027-01-15 | 9:00",
        "evento cena di classe sabato alle 20:30" to "Evento cena di classe | 2026-12-26 | 20:30",
        "avvisami tra 20 minuti di togliere la torta" to "Togliere la torta | 2026-12-23 | 11:20",
        "non dimenticare di chiamare la nonna stasera" to "Chiamare la nonna | 2026-12-23 | 20:00",
        "devo ricordarmi di pagare la bolletta domani" to "Pagare la bolletta | 2026-12-24 | 9:00",
        "aggiungi un promemoria per domani alle 8 portare i documenti" to "Portare i documenti | 2026-12-24 | 8:00",
        "appointment with the lawyer tomorrow at 3 pm" to "Appointment with the lawyer | 2026-12-24 | 15:00",
        "set a reminder for tomorrow at 9 to call John" to "Call John | 2026-12-24 | 9:00",
        "don't forget to buy bread" to "Buy bread | 2026-12-23 | 12:00",
        "event: team dinner on friday at 8 pm" to "Event team dinner | 2026-12-25 | 20:00",
        "deadline tax return on january 31" to "Deadline tax return | 2027-01-31 | 9:00",
        "alert me in 10 minutes to move the car" to "Move the car | 2026-12-23 | 11:10",
        "appuntamento parrucchiere 30 euro" to "-", "evento 25 € biglietto" to "-", "riunione dalle 9 alle 12" to "-", "visita medica 50 euro" to "-")

    @Test fun remindersInEnglish() = check(
        "remind me to call mom tomorrow at 9" to "Call mom | 2026-12-24 | 9:00",
        "remind me in half an hour to check the oven" to "Check the oven | 2026-12-23 | 11:30",
        "remind me to pay rent on friday at 6 pm" to "Pay rent | 2026-12-25 | 18:00",
        "remind me in 3 days to renew the pass" to "Renew the pass | 2026-12-26 | 9:00",
        "remind me at 4:15 pm to leave" to "Leave | 2026-12-23 | 16:15",
        "spent 12 euros on petrol" to "-")

    @Test fun remindersThatComeBack() { check(
        "ricordami ogni mercoledì alle 5 del pomeriggio la lezione di piano" to "La lezione di piano | 2026-12-23 | 17:00 | 7",
        "ricordami ogni mercoledì alle 9 la riunione" to "La riunione | 2026-12-30 | 9:00 | 7",
        "ricordami ogni giorno alle 8 di prendere la pastiglia" to "Prendere la pastiglia | 2026-12-24 | 8:00 | 1",
        "ricordami tutti i lunedì di portare fuori la carta" to "Portare fuori la carta | 2026-12-28 | 9:00 | 7",
        "ricordami ogni mese il 5 di pagare l'affitto" to "Pagare l'affitto | 2027-01-05 | 9:00 | 30",
        "ricordami ogni 27 del mese di controllare lo stipendio" to "Controllare lo stipendio | 2026-12-27 | 9:00 | 30",
        "ricordami ogni sera di chiudere il gas" to "Chiudere il gas | 2026-12-23 | 20:00 | 1",
        "ricordami ogni anno il 3 marzo il compleanno di Anna" to "Il compleanno di Anna | 2027-03-03 | 9:00 | 365",
        "ricordami dal lunedì al venerdì alle 7 la sveglia" to "La sveglia | 2026-12-24 | 7:00 | 5",
        "ricordami ogni settimana di fare la spesa" to "Fare la spesa | 2026-12-24 | 9:00 | 7",
        "remind me every weekday at 7 am to stretch" to "Stretch | 2026-12-24 | 7:00 | 5",
        "remind me every friday at 6 pm to call dad" to "Call dad | 2026-12-25 | 18:00 | 7",
        "remind me on mondays at 10 to send the report" to "Send the report | 2026-12-28 | 10:00 | 7",
        "remind me every day at 9 pm to read" to "Read | 2026-12-23 | 21:00 | 1")
        check(
        "ricordami ogni lunedì e giovedì alle 18 la palestra" to "La palestra | 2026-12-24 | 18:00 | 7 | d9",
        "ricordami tutti i lunedì, mercoledì e venerdì alle 7 di correre" to "Correre | 2026-12-25 | 7:00 | 7 | d21",
        "ricordami ogni due settimane il martedì alle 10 la fisioterapia" to "La fisioterapia | 2026-12-29 | 10:00 | 7 | x2",
        "ricordami ogni due lunedì di cambiare le lenzuola" to "Cambiare le lenzuola | 2026-12-28 | 9:00 | 7 | x2",
        "ricordami ogni giorno alle 8 l'antibiotico per 10 giorni" to "L'antibiotico | 2026-12-24 | 8:00 | 1 | u2027-01-02",
        "ricordami ogni venerdì alle 17 il corso di inglese fino al 30 giugno" to "Il corso di inglese | 2026-12-25 | 17:00 | 7 | u2027-06-30",
        "ricordami ogni lunedì e giovedì alle 18 la palestra per 3 mesi" to "La palestra | 2026-12-24 | 18:00 | 7 | d9 | u2027-03-23",
        "remind me every monday, wednesday and friday at 7 am to run until march" to "Run | 2026-12-25 | 7:00 | 7 | d21 | u2027-03-31",
        "remind me every other week on thursday at 9 the team meeting" to "The team meeting | 2026-12-24 | 9:00 | 7 | x2",
        "remind me on tuesdays and thursdays at 6 pm to water the plants" to "Water the plants | 2026-12-24 | 18:00 | 7 | d10",
        "remind me every day at 8 am to take the pill for 2 weeks" to "Take the pill | 2026-12-24 | 8:00 | 1 | u2027-01-06")
        check(
        "ricordami ogni 3 settimane il venerdì alle 15 il parrucchiere" to "Il parrucchiere | 2026-12-25 | 15:00 | 7 | x3",
        "ricordami ogni 2 giorni alle 9 di annaffiare" to "Annaffiare | 2026-12-24 | 9:00 | 1 | x2",
        "ricordami ogni 6 mesi il dentista" to "Il dentista | 2026-12-24 | 9:00 | 30 | x6",
        "ricordami il primo lunedì del mese alle 9 la riunione di condominio" to "La riunione di condominio | 2027-01-04 | 9:00 | 30 | n1",
        "ricordami l'ultimo venerdì di ogni mese alle 16 di inviare il report" to "Inviare il report | 2026-12-25 | 16:00 | 30 | n5",
        "ricordami ogni primo sabato del mese il mercatino" to "Il mercatino | 2027-01-02 | 9:00 | 30 | n1",
        "ricordami il dentista il primo lunedì alle 9" to "Il dentista il primo | 2026-12-28 | 9:00",
        "remind me on the second tuesday of every month at 10 the board call" to "The board call | 2027-01-12 | 10:00 | 30 | n2",
        "remind me every 3 months to check the smoke alarm" to "Check the smoke alarm | 2026-12-24 | 9:00 | 30 | x3",
        "remind me every other day at 8 pm to stretch" to "Stretch | 2026-12-23 | 20:00 | 1 | x2",
        "remind me every 2 weeks on monday and friday at 9 the standup until june" to "The standup | 2026-12-25 | 9:00 | 7 | d17 | u2027-06-30 | x2")
        check(
        "ricordami ogni mercoledì alle 18 il corso tranne il 30 dicembre" to "Il corso | 2026-12-23 | 18:00 | 7 | s2026-12-30",
        "ricordami ogni mercoledì alle 18 il corso tranne il 30 dicembre e il 6 gennaio" to "Il corso | 2026-12-23 | 18:00 | 7 | s2026-12-30,2027-01-06",
        "ricordami ogni giorno alle 8 la colazione escluso il 25 dicembre, il 26 dicembre e il 1 gennaio fino al 10 gennaio" to "La colazione | 2026-12-24 | 8:00 | 1 | u2027-01-10 | s2026-12-25,2026-12-26,2027-01-01",
        "remind me every friday at 5 pm yoga except december 25" to "Yoga | 2027-01-01 | 17:00 | 7 | s2026-12-25",
        "remind me every monday at 9 the sync but not on 28/12" to "The sync | 2027-01-04 | 9:00 | 7 | s2026-12-28")
        assertEquals(LocalDate.of(2027, 2, 1), Plan.after(LocalDate.of(2027, 1, 4), 30, 0, 1, 1)); assertEquals(LocalDate.of(2027, 1, 29), Plan.after(LocalDate.of(2026, 12, 25), 30, 0, 1, 5))
        assertEquals(LocalDate.of(2027, 1, 14), Plan.after(LocalDate.of(2026, 12, 24), 7, 0, 3)); assertEquals(LocalDate.of(2026, 12, 26), Plan.after(LocalDate.of(2026, 12, 24), 1, 0, 2))
        assertEquals(LocalDate.of(2027, 1, 11), Plan.after(LocalDate.of(2026, 12, 24), 7, 9, 3)); assertEquals(LocalDate.of(2027, 6, 24), Plan.after(LocalDate.of(2026, 12, 24), 30, 0, 6))
        assertEquals(5, Plan.nthOf(LocalDate.of(2026, 12, 29))); assertEquals(4, Plan.nthOf(LocalDate.of(2026, 12, 25))); assertEquals(5, Plan.nthOf(LocalDate.of(2026, 12, 25), true)); assertEquals(1, Plan.nthOf(LocalDate.of(2027, 1, 4)))
        val thu = LocalDate.of(2026, 12, 24); assertEquals(LocalDate.of(2026, 12, 28), Plan.after(thu, 7, 9)); assertEquals(LocalDate.of(2026, 12, 31), Plan.after(LocalDate.of(2026, 12, 28), 7, 9))
        assertEquals(LocalDate.of(2027, 1, 4), Plan.after(thu, 14, 9)); assertEquals(LocalDate.of(2027, 1, 7), Plan.after(LocalDate.of(2027, 1, 4), 14, 9)); assertEquals(LocalDate.of(2027, 1, 7), Plan.after(thu, 14))
        val fri = LocalDate.of(2026, 12, 25); assertEquals(LocalDate.of(2026, 12, 28), Plan.after(fri, 5)); assertEquals(LocalDate.of(2027, 1, 1), Plan.after(fri, 7)); assertEquals(LocalDate.of(2026, 12, 26), Plan.after(fri, 1))
        assertEquals(LocalDate.of(2027, 1, 25), Plan.after(fri, 30)); assertEquals(LocalDate.of(2027, 12, 25), Plan.after(fri, 365))
    }

    @Test fun repeatedCostsAreWrittenOnceEach() {
        val r = Repeat("a", "Netflix", -1299, "abbonamenti", 5, 1, LocalDate.of(2026, 10, 5).toEpochDay())
        val (days, next) = Plan.due(r, today); assertEquals(listOf(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 11, 5), LocalDate.of(2026, 12, 5)), days); assertEquals(LocalDate.of(2027, 1, 5), next)
        val (none, same) = Plan.due(r.copy(next = next.toEpochDay()), today); assertTrue(none.isEmpty()); assertEquals(next, same)
        val y = Plan.due(Repeat("b", "Bollo", -20000, "auto", 20, 12, LocalDate.of(2026, 12, 20).toEpochDay()), today); assertEquals(1, y.first.size); assertEquals(LocalDate.of(2027, 12, 20), y.second)
        assertEquals(LocalDate.of(2026, 12, 28), Plan.first(31, today)); assertEquals(LocalDate.of(2027, 1, 5), Plan.first(5, today)); assertEquals(today, Plan.first(23, today))
        assertEquals(1299L + 20000 / 12, Plan.perMonth(listOf(r, Repeat("b", "Bollo", -20000, "auto", 20, 12), Repeat("c", "Stipendio", 250000, "", 27), r.copy(id = "d", on = false))))
    }

    @Test fun goalsSayWhatToPutAside() {
        assertEquals(12858L, Plan.monthly(Goal("g", "Vacanza", 150000, 60000, LocalDate.of(2027, 6, 15).toEpochDay()), today))
        assertEquals(0L, Plan.monthly(Goal("g", "Vacanza", 150000, 150000, LocalDate.of(2027, 6, 15).toEpochDay()), today)); assertEquals(0L, Plan.monthly(Goal("g", "Vacanza", 150000, 0), today))
        assertEquals(90000L, Plan.monthly(Goal("g", "Vacanza", 150000, 60000, LocalDate.of(2026, 11, 1).toEpochDay()), today))
    }
}
