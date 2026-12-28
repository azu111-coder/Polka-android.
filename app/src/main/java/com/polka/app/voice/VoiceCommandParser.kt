package com.polka.app.voice

data class ParsedAddCommand(
    val itemName: String,
    val quantity: Double,
    val unit: String,
    val zone: String?,
    val totalPrice: Double? = null,
    val action: String = "ADD",
    val sourceZone: String? = null,
    val destinationZone: String? = null
)

object VoiceCommandParser {
    private val numberWords = mapOf(
        "один" to 1.0, "одна" to 1.0, "одно" to 1.0, "одну" to 1.0,
        "два" to 2.0, "две" to 2.0, "три" to 3.0,
        "четыре" to 4.0, "пять" to 5.0, "шесть" to 6.0,
        "семь" to 7.0, "восемь" to 8.0, "девять" to 9.0,
        "десять" to 10.0
    )
    private val spokenPrices = mapOf(
        "сто" to 100.0, "двести" to 200.0, "триста" to 300.0, "четыреста" to 400.0,
        "пятьсот" to 500.0, "шестьсот" to 600.0, "семьсот" to 700.0,
        "восемьсот" to 800.0, "девятьсот" to 900.0,
        "тысяча" to 1000.0, "тысячу" to 1000.0, "тысячи" to 2000.0
    )
    private val units = setOf(
        "шт", "штука", "штуки", "штук", "штуку", "упаковка", "упаковки", "упаковок", "упаковку",
        "бутылка", "бутылки", "бутылок", "бутылку", "банка", "банки", "банок", "банку",
        "пачка", "пачки", "пачек", "пачку", "кг", "килограмм", "килограмма",
        "г", "грамм", "л", "литр", "литра", "мл"
    )

    private val zones = mapOf(
        "холодильник" to "Холодильник", "холодильнике" to "Холодильник", "холодильника" to "Холодильник",
        "аптечку" to "Аптечка", "аптечка" to "Аптечка", "аптечке" to "Аптечка",
        "ванную" to "Ванная", "ванная" to "Ванная", "ванной" to "Ванная",
        "гараж" to "Гараж", "гараже" to "Гараж", "гаража" to "Гараж"
    )

    fun parseAddCommand(recognizedText: String): ParsedAddCommand? {
        var text = normalize(recognizedText)
        if (text.startsWith("полка ")) text = text.removePrefix("полка ").trim()

        val transfer = Regex("^(?:перенеси|перемести)\\s+(.+?)\\s+из\\s+(холодильника|аптечки|ванной|гаража|гараже)\\s+в\\s+(холодильник|аптечку|ванную|гараж)$").matchEntire(text)
        if (transfer != null) {
            val parsed = parseQuantityAndItem(transfer.groupValues[1]) ?: return null
            val from = zoneFor(transfer.groupValues[2]) ?: return null
            val to = zoneFor(transfer.groupValues[3]) ?: return null
            return parsed.copy(zone = from, action = "TRANSFER", sourceZone = from, destinationZone = to)
        }

        val consumePrefix = listOf("использовал ", "использовала ", "израсходовал ", "израсходовала ", "спиши ", "убери ")
            .firstOrNull { text.startsWith(it) }
        if (consumePrefix != null) {
            var rest = text.removePrefix(consumePrefix).trim()
            val zoneMatch = Regex("\\s+в\\s+(холодильнике|аптечке|ванной|гараже)$").find(rest)
            val zone = zoneMatch?.groupValues?.get(1)?.let { zoneFor(it) }
            if (zoneMatch != null) rest = rest.substring(0, zoneMatch.range.first).trim()
            val parsed = parseQuantityAndItem(rest) ?: return null
            return parsed.copy(zone = zone, action = "CONSUME", sourceZone = zone)
        }

        if (text.startsWith("сколько ") && text.endsWith(" осталось")) {
            val phrase = text.removePrefix("сколько ").removeSuffix(" осталось").trim()
            val parsed = parseQuantityAndItem(phrase)
                ?: ParsedAddCommand(normalizeItemName(phrase), 1.0, "шт.", null)
            return parsed.copy(action = "QUERY")
        }

        if (text.startsWith("добавь ") && text.endsWith(" в список покупок")) {
            val phrase = text.removePrefix("добавь ").removeSuffix(" в список покупок").trim()
            val shoppingItem = parseQuantityAndItem(phrase) ?: return null
            return shoppingItem.copy(action = "SHOPPING")
        }

        if (!text.startsWith("добавь ")) return null
        text = text.removePrefix("добавь ").trim()

        val zoneMatch = Regex("\\s+в\\s+(холодильник|аптечку|ванную|гараж)$").find(text)
        val zone = zoneMatch?.groupValues?.get(1)?.let { zoneFor(it) }
        if (zoneMatch != null) text = text.substring(0, zoneMatch.range.first).trim()

        var price: Double? = null
        val priceMatch = Regex("(?:,?\\s*)(?:за\\s+)?([0-9]+(?:[,.][0-9]{1,2})?|сто|двести|триста|четыреста|пятьсот|шестьсот|семьсот|восемьсот|девятьсот|тысяча|тысячу|тысячи)\\s*(?:рублей|рубля|рубль|руб|р)\\s*$").find(text)
        if (priceMatch != null) {
            val token = priceMatch.groupValues[1]
            price = spokenPrices[token] ?: token.replace(',', '.').toDoubleOrNull()
            if (price == null || price < 0.0) return null
            text = text.substring(0, priceMatch.range.first).trim().trimEnd(',', ' ')
        }

        val parsed = parseQuantityAndItem(text) ?: return null
        return parsed.copy(zone = zone, totalPrice = price, action = "ADD")
    }

    private fun normalize(value: String): String =
        value.lowercase().replace("ё", "е").replace(Regex("[.!?]"), " ").trim()

    private fun zoneFor(value: String): String? = zones[value]

    private fun parseQuantityAndItem(value: String): ParsedAddCommand? {
        val quantityMatch = Regex("^(\\d+(?:[,.]\\d+)?|один|одна|одно|одну|два|две|три|четыре|пять|шесть|семь|восемь|девять|десять)\\s+(.+)$").matchEntire(value.trim())
        val quantity = if (quantityMatch == null) 1.0 else {
            val token = quantityMatch.groupValues[1]
            if (token in numberWords) numberWords.getValue(token)
            else token.replace(',', '.').toDoubleOrNull() ?: return null
        }
        val phrase = quantityMatch?.groupValues?.get(2) ?: value.trim()
        val words = phrase.trim().split(Regex("\\s+"))
        val unitIndex = words.indexOfFirst { it in units }
        val rawUnit = if (unitIndex >= 0) words[unitIndex] else "шт."
        val unit = mapOf("штуку" to "шт.", "упаковку" to "упаковка", "бутылку" to "бутылка", "банку" to "банка", "пачку" to "пачка").getOrDefault(rawUnit, rawUnit)
        val rawName = if (unitIndex >= 0) {
            (words.take(unitIndex) + words.drop(unitIndex + 1)).joinToString(" ")
        } else phrase.trim()
        val name = normalizeItemName(rawName)
        if (name.isBlank() || quantity <= 0.0) return null
        return ParsedAddCommand(name, quantity, unit, null)
    }

    /**
     * Converts common Russian inflections, colloquial names and likely speech-recognition
     * typos to one stable inventory name. Fuzzy matching is deliberately limited to
     * a small, explicit vocabulary and one edit away to avoid merging unrelated goods.
     */
    internal fun normalizeItemName(value: String): String {
        val aliases = mapOf(
            "молока" to "молоко", "молоки" to "молоко", "молокоф" to "молоко",
            "молочко" to "молоко",
            "воды" to "вода", "водичка" to "вода",
            "гречки" to "гречка", "гречу" to "гречка",
            "батареек" to "батарейки", "батарейка" to "батарейки",
            "таблеток" to "таблетки", "таблетка" to "таблетки",
            "хлеба" to "хлеб", "хлебушек" to "хлеб", "хлебушка" to "хлеб",
            "картошка" to "картофель", "картошки" to "картофель",
            "картошку" to "картофель", "картофан" to "картофель",
            "картофана" to "картофель", "картофану" to "картофель",
            "картофаном" to "картофель", "картофане" to "картофель",
            "картофеля" to "картофель", "картофелю" to "картофель",
            "яиц" to "яйца", "яйцо" to "яйца",
            "масла" to "масло", "сахара" to "сахар",
            "сыра" to "сыр", "соли" to "соль"
        )
        val canonicalWords = setOf("молоко", "вода", "гречка", "батарейки", "таблетки", "хлеб",
            "картофель", "яйца", "масло", "сахар", "сыр", "соль")
        return value.trim().lowercase().replace("ё", "е")
            .split(Regex("\\s+"))
            .joinToString(" ") { word ->
                aliases[word] ?: run {
                    if (word.length >= 5) {
                        val matches = canonicalWords.filter { levenshteinAtMostOne(word, it) }
                        if (matches.size == 1) matches.first() else word
                    } else word
                }
            }
    }

    private fun levenshteinAtMostOne(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                edits++
                if (edits > 1) return false
                if (a.length > b.length) i++
                else if (b.length > a.length) j++
                else { i++; j++ }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits <= 1
    }
}
