package com.tachionx.orma.core

/** Categories known from the start. Each has the words that point to it, in both languages. */
class CatSeed(val id: String, val it: String, val en: String, val icon: String, val fixed: Boolean, val words: String)

object Cats {
    const val INCOME = "entrata"
    val seed = listOf(
        CatSeed("alimentari", "Alimentari e casa", "Groceries", "cart", false, "supermercato spesa alimentari conad coop ipercoop esselunga lidl eurospin carrefour despar famila aldi bennet penny md mercato macelleria panetteria salumeria frutta verdura pane latte acqua detersivi detersivo groceries grocery supermarket market bakery butcher food"),
        CatSeed("bar", "Bar e ristoranti", "Eating out", "restaurant", false, "bar caffe cappuccino cornetto colazione pranzo cena aperitivo ristorante pizzeria pizza sushi trattoria mensa gelato gelateria birra spritz kebab mcdonald coffee breakfast lunch dinner restaurant pub drinks takeaway"),
        CatSeed("carburante", "Carburante", "Fuel", "fuel", false, "benzina diesel gasolio metano gpl carburante pieno rifornimento distributore petrol fuel gasoline diesel"),
        CatSeed("trasporti", "Trasporti", "Transport", "bus", false, "treno autobus bus metro taxi biglietto pullman parcheggio autostrada pedaggio telepass aereo volo uber train parking flight toll ticket tram"),
        CatSeed("auto", "Manutenzione auto", "Car upkeep", "car", false, "meccanico officina tagliando gomme pneumatici revisione freni carrozzeria carrozziere autolavaggio lavaggio mechanic tyres tires car"),
        CatSeed("salute", "Salute e farmacia", "Health", "pharmacy", false, "farmacia farmaci farmaco medicina medicine medico dentista visita analisi ottico occhiali fisioterapista pharmacy doctor dentist medicines glasses"),
        CatSeed("casa", "Casa, manutenzione", "Home upkeep", "tools", false, "ikea ferramenta idraulico elettricista imbianchino caldaia mobili brico leroy riparazione furniture plumber electrician repair hardware"),
        CatSeed("vestiti", "Abbigliamento e calzature", "Clothes and shoes", "clothes", false, "scarpe vestiti maglia maglione pantaloni giacca giubbotto camicia intimo abbigliamento zalando clothes shoes jacket shirt trousers"),
        CatSeed("figli", "Figli", "Children", "child", false, "figli figlio figlia scuola zaino quaderni cartoleria gita scolastico asilo kids school nursery"),
        CatSeed("animali", "Animali", "Pets", "pets", false, "cane gatto veterinario crocchette toelettatura antiparassitario pet dog cat vet"),
        CatSeed("regali", "Regali e ricorrenze", "Gifts", "gift", false, "regalo regali compleanno natale matrimonio battesimo comunione anniversario gift gifts birthday christmas wedding present"),
        CatSeed("personale", "Personali e svago", "Personal and leisure", "person", false, "parrucchiere barbiere libro libri cinema hobby tabacchi sigarette concerto teatro museo corso hotel vacanza viaggio hairdresser barber book books movie concert museum holiday trip"),
        CatSeed("casa_fissa", "Affitto e mutuo", "Rent and mortgage", "home", true, "affitto mutuo condominio rent mortgage"),
        CatSeed("utenze", "Utenze", "Utilities", "bulb", true, "bolletta bollette luce gas elettricita enel internet fibra telefono cellulare ricarica fastweb iliad tim vodafone wind rifiuti electricity phone bill utilities broadband"),
        CatSeed("abbonamenti", "Abbonamenti", "Subscriptions", "subscriptions", true, "abbonamento abbonamenti netflix spotify dazn disney sky prime icloud software palestra piscina subscription gym membership"),
        CatSeed("tasse", "Assicurazioni e tasse", "Insurance and tax", "shield", true, "assicurazione polizza tasse tassa bollo imu tari f24 insurance tax taxes"),
        CatSeed("altro", "Altro", "Other", "more", false, ""),
    )
    // Fixed costs win a shared word ("palestra" is a subscription), as in the reference engine.
    private val order = seed.sortedBy { if (it.fixed) 0 else 1 }
    private val words = LinkedHashMap<String, String>().apply { order.forEach { c -> c.words.split(' ').filter { it.isNotEmpty() }.forEach { putIfAbsent(it, c.id) } } }
    private val END = Regex("[aeious]+$")
    private val stems = LinkedHashMap<String, String>().apply { words.forEach { (w, c) -> if (w.length > 4) putIfAbsent(w.replace(END, ""), c) } }
    private val SPLIT = Regex("[^a-z0-9]+")

    fun of(text: String, learned: Map<String, String>, foods: FoodBook): String {
        val w = Txt.norm(text).split(SPLIT).filter { it.isNotEmpty() }
        w.forEach { x -> learned[x]?.let { return it } }
        var last: String? = null
        for (x in w) { val c = words[x]; if (c != null && (last == null || last == "alimentari")) last = c }
        if (last == null) for (x in w) if (x.length > 4) { val c = stems[x.replace(END, "")]; if (c != null) { last = c; break } }
        if (last == null && w.any { it.length > 3 && (foods.find(it, "it") ?: foods.find(it, "en")) != null }) last = "alimentari"
        return last ?: "altro"
    }
}
