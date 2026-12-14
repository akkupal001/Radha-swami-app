package com.example.util

import com.example.data.local.ProductEntity
import java.util.Locale

data class ParsedCustomerVoice(
    val name: String,
    val phone: String
)

sealed interface StockVoiceCommand {
    data class AddStock(val product: ProductEntity, val deltaQty: Double) : StockVoiceCommand
    data class SetOutOfStock(val product: ProductEntity) : StockVoiceCommand
    data class AddNewProduct(
        val name: String,
        val qty: Double,
        val unit: String,
        val sellingPrice: Double
    ) : StockVoiceCommand
    data class Unmatched(val rawText: String) : StockVoiceCommand
}

data class ParsedBillVoiceItem(
    val product: ProductEntity?,
    val spokenName: String,
    val quantity: Double,
    val unit: String
)

object VoiceAssistantParser {

    private val numberWords = mapOf(
        "zero" to "0", "shunya" to "0", "sunya" to "0", "शून्य" to "0", "जीरो" to "0",
        "one" to "1", "ek" to "1", "एक" to "1",
        "two" to "2", "do" to "2", "दो" to "2",
        "three" to "3", "teen" to "3", "तीन" to "3",
        "four" to "4", "char" to "4", "chaar" to "4", "चार" to "4",
        "five" to "5", "panch" to "5", "paanch" to "5", "पांच" to "5", "पाँच" to "5",
        "six" to "6", "chhe" to "6", "che" to "6", "छह" to "6", "छे" to "6",
        "seven" to "7", "saat" to "7", "सात" to "7",
        "eight" to "8", "aath" to "8", "आठ" to "8",
        "nine" to "9", "nau" to "9", "नौ" to "9",
        "ten" to "10", "das" to "10", "दस" to "10",
        "eleven" to "11", "gyarah" to "11", "ग्यारह" to "11",
        "twelve" to "12", "barah" to "12", "बारह" to "12",
        "fifteen" to "15", "pandrah" to "15", "पंद्रह" to "15",
        "twenty" to "20", "bees" to "20", "बीस" to "20",
        "twenty five" to "25", "pachis" to "25", "पच्चीस" to "25",
        "thirty" to "30", "tees" to "30", "तीस" to "30",
        "forty" to "40", "chalis" to "40", "चालीस" to "40",
        "fifty" to "50", "pachas" to "50", "पचास" to "50",
        "hundred" to "100", "sau" to "100", "सौ" to "100",
        "half" to "0.5", "aadha" to "0.5", "आधा" to "0.5"
    )

    private val hindiProductSynonyms = mapOf(
        "आटा" to "atta", "aata" to "atta", "aashirvaad" to "atta",
        "चीनी" to "sugar", "cheeni" to "sugar", "chini" to "sugar", "shakkar" to "sugar",
        "नमक" to "salt", "namak" to "salt", "tata" to "salt",
        "तेल" to "oil", "tel" to "oil", "sarson" to "mustard oil", "mustard" to "mustard oil", "fortune" to "fortune",
        "दाल" to "dal", "daal" to "dal", "arhar" to "toor dal", "toor" to "toor dal",
        "चावल" to "rice", "chawal" to "rice", "basmati" to "rice", "india gate" to "rice",
        "मसाला" to "masala", "garam" to "masala", "everest" to "masala",
        "बिस्कुट" to "parle", "biscuit" to "parle", "parle" to "parle", "parle g" to "parle",
        "सर्फ" to "surf", "surf" to "surf", "detergent" to "surf",
        "दूध" to "milk", "doodh" to "milk", "amul" to "milk"
    )

    private val unitMap = mapOf(
        "kg" to "kg", "kilo" to "kg", "kilogram" to "kg", "किलो" to "kg",
        "g" to "g", "gm" to "g", "gram" to "g", "ग्राम" to "g",
        "l" to "litre", "ltr" to "litre", "litre" to "litre", "liter" to "litre", "लीटर" to "litre",
        "pcs" to "pcs", "pc" to "pcs", "piece" to "pcs", "पीस" to "pcs",
        "pkt" to "packet", "packet" to "packet", "packets" to "packet", "पैकेट" to "packet",
        "bag" to "bag", "bags" to "bag", "bori" to "bag", "बोरी" to "bag", "बैग" to "bag"
    )

    fun normalizeSpokenNumbers(input: String): String {
        var text = input.trim()
        // Convert Devanagari numerals to ASCII
        val devanagariDigits = "०१२३४५६७८९"
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val idx = devanagariDigits.indexOf(ch)
            sb.append(if (idx >= 0) ('0' + idx) else ch)
        }
        text = sb.toString().lowercase(Locale.getDefault())

        // Replace multi-word & single-word number tokens
        val tokens = text.split(Regex("\\s+")).map { tok ->
            val clean = tok.trim(',', '.', '।')
            numberWords[clean] ?: tok
        }
        return tokens.joinToString(" ")
    }

    fun extractPhoneDigits(input: String): String {
        val normalized = normalizeSpokenNumbers(input)
        // Collapse spaces between single digits e.g., "9 8 7 6 5 4 3 2 1 0"
        val collapsed = normalized.replace(Regex("(?<=\\d)\\s+(?=\\d)"), "")
        val match10 = Regex("[6-9]\\d{9}").find(collapsed) ?: Regex("\\d{10}").find(collapsed)
        if (match10 != null) return match10.value
        return collapsed.filter { it.isDigit() }.take(10)
    }

    fun parseCustomerDetails(spoken: String): ParsedCustomerVoice {
        val normalized = normalizeSpokenNumbers(spoken)
        val collapsed = normalized.replace(Regex("(?<=\\d)\\s+(?=\\d)"), "")
        val phoneMatch = Regex("[6-9]\\d{9}").find(collapsed) ?: Regex("\\d{7,10}").find(collapsed)
        val phone = phoneMatch?.value ?: ""

        var cleanedName = collapsed
        if (phoneMatch != null) {
            cleanedName = cleanedName.replace(phoneMatch.value, " ")
        }
        val stopWords = setOf(
            "new", "customer", "naya", "grahak", "name", "naam", "number", "mobile", "phone",
            "add", "kijiye", "karo", "jodo", "hai", "is", "ka", "ki",
            "नया", "ग्राहक", "नाम", "नंबर", "मोबाइल", "फोन", "जोड़ो", "है"
        )
        val words = cleanedName.split(Regex("\\s+"))
            .map { it.trim(',', '.', '।', ':') }
            .filter { it.isNotBlank() && it !in stopWords && !it.all { ch -> ch.isDigit() } }
            .map { word -> word.replaceFirstChar { c -> c.uppercase() } }

        return ParsedCustomerVoice(
            name = words.joinToString(" "),
            phone = phone
        )
    }

    fun parseCustomerSearch(spoken: String): String {
        val normalized = normalizeSpokenNumbers(spoken)
        val collapsed = normalized.replace(Regex("(?<=\\d)\\s+(?=\\d)"), "")
        val stopWords = setOf(
            "dikhao", "dikhaye", "kholo", "search", "find", "show", "open", "khata", "ledger", "ka", "ki",
            "दिखाओ", "खोजो", "खोलो", "खाता", "का", "की", "नंबर"
        )
        return collapsed.split(Regex("\\s+"))
            .map { it.trim(',', '.', '।') }
            .filter { it.isNotBlank() && it !in stopWords }
            .joinToString(" ")
    }

    fun parseStockCommand(spoken: String, products: List<ProductEntity>): StockVoiceCommand {
        val normalized = normalizeSpokenNumbers(spoken)

        // 1. Out of stock check
        if (normalized.contains("out of stock") ||
            normalized.contains("0 stock") ||
            normalized.contains("zero stock") ||
            normalized.contains("khatam") ||
            normalized.contains("khali") ||
            normalized.contains("खत्म")
        ) {
            val matched = findBestProduct(normalized, products)
            return if (matched != null) {
                StockVoiceCommand.SetOutOfStock(matched)
            } else {
                StockVoiceCommand.Unmatched(spoken)
            }
        }

        // 2. New item check: e.g. "New item Sugar 50 kg rate 42"
        if (normalized.contains("new item") || normalized.contains("naya item") || normalized.contains("नया आइटम")) {
            val cleaned = normalized
                .replace("new item", "")
                .replace("naya item", "")
                .replace("नया आइटम", "")
                .trim()

            val rateMatch = Regex("(?:rate|price|rs|rupees|रुपये|रेट)\\s*(\\d+(?:\\.\\d+)?)").find(cleaned)
            val rate = rateMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            val withoutRate = if (rateMatch != null) cleaned.removeRange(rateMatch.range).trim() else cleaned

            val qtyMatch = Regex("(\\d+(?:\\.\\d+)?)").find(withoutRate)
            val qty = qtyMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

            val tokens = withoutRate.split(Regex("\\s+")).filter { it.isNotBlank() }
            val detectedUnit = tokens.firstNotNullOfOrNull { unitMap[it] } ?: "kg"
            val nameTokens = tokens.filter { tok ->
                tok.toDoubleOrNull() == null && !unitMap.containsKey(tok)
            }.map { it.replaceFirstChar { c -> c.uppercase() } }

            val itemName = nameTokens.joinToString(" ").ifBlank { "New Kirana Item" }
            return StockVoiceCommand.AddNewProduct(
                name = itemName,
                qty = qty,
                unit = detectedUnit,
                sellingPrice = rate
            )
        }

        // 3. Add quantity to existing stock: e.g. "Add 20 bags Aashirvaad Atta" or "Aashirvaad Atta 20 bag add karo"
        val qtyMatch = Regex("(\\d+(?:\\.\\d+)?)").find(normalized)
        val qty = qtyMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val matchedProduct = findBestProduct(normalized, products)
        return if (matchedProduct != null) {
            StockVoiceCommand.AddStock(matchedProduct, qty)
        } else {
            StockVoiceCommand.Unmatched(spoken)
        }
    }

    fun parseBillingItems(spoken: String, products: List<ProductEntity>): List<ParsedBillVoiceItem> {
        val normalized = normalizeSpokenNumbers(spoken)
        val chunks = normalized.split(Regex("(?:,|\\band\\b|\\baur\\b|\\bplus\\b|&|और)"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val results = mutableListOf<ParsedBillVoiceItem>()
        for (chunk in chunks) {
            val cleanedChunk = chunk
                .replace(Regex("\\b(jodo|add|karo|lagao|banao|de do|दो|जोड़ो|लगाओ)\\b"), " ")
                .trim()

            val qtyMatch = Regex("(\\d+(?:\\.\\d+)?)").find(cleanedChunk)
            val qty = qtyMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

            val tokens = cleanedChunk.split(Regex("\\s+")).filter { it.isNotBlank() }
            val detectedUnit = tokens.firstNotNullOfOrNull { unitMap[it] }
            val nameTokens = tokens.filter { tok ->
                tok.toDoubleOrNull() == null && !unitMap.containsKey(tok)
            }
            val itemQuery = nameTokens.joinToString(" ")
            val matched = findBestProduct(itemQuery.ifBlank { cleanedChunk }, products)
            if (matched != null || itemQuery.isNotBlank()) {
                results.add(
                    ParsedBillVoiceItem(
                        product = matched,
                        spokenName = matched?.name ?: itemQuery.replaceFirstChar { it.uppercase() },
                        quantity = qty,
                        unit = detectedUnit ?: matched?.unit ?: "pcs"
                    )
                )
            }
        }
        return results
    }

    fun findBestProduct(queryText: String, products: List<ProductEntity>): ProductEntity? {
        if (products.isEmpty()) return null
        val lower = queryText.lowercase(Locale.getDefault())
        val rawTokens = lower.split(Regex("\\s+"))
            .map { it.trim(',', '.', '।') }
            .filter { it.length >= 2 }
        val expandedTokens = rawTokens.flatMap { tok ->
            val syn = hindiProductSynonyms[tok]
            if (syn != null) listOf(tok, syn) + syn.split(" ") else listOf(tok)
        }.distinct()

        var bestProduct: ProductEntity? = null
        var bestScore = 0
        for (prod in products) {
            val prodLower = prod.name.lowercase(Locale.getDefault())
            val prodTokens = prodLower.split(Regex("[\\s/\\-]+")).filter { it.length >= 2 }
            var score = 0
            for (tok in expandedTokens) {
                if (prodLower.contains(tok)) score += 3
                if (prodTokens.any { it.startsWith(tok) || tok.startsWith(it) }) score += 2
            }
            if (score > bestScore) {
                bestScore = score
                bestProduct = prod
            }
        }
        return if (bestScore >= 2) bestProduct else null
    }
}
