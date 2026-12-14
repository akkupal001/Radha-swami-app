package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class BarcodeLookupResult(
    val barcode: String,
    val name: String,
    val category: String,
    val unit: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val sourceLabel: String,
    val foundMatch: Boolean
)

object BarcodeCatalogLookup {

    private data class CatalogEntry(
        val name: String,
        val category: String,
        val unit: String,
        val purchasePrice: Double,
        val sellingPrice: Double
    )

    // Built-in Indian Kirana & FMCG barcode catalog (EAN-13) with realistic wholesale & retail INR prices
    private val indianKiranaCatalog: Map<String, CatalogEntry> = mapOf(
        "8901058852424" to CatalogEntry("Maggi 2-Minute Masala Noodles 70g", "FMCG & Snacks", "packet", 12.0, 14.0),
        "8901058000290" to CatalogEntry("Maggi Masala Noodles Family Pack", "FMCG & Snacks", "packet", 72.0, 84.0),
        "8901314010025" to CatalogEntry("Colgate Strong Teeth Toothpaste 100g", "FMCG & Snacks", "pcs", 54.0, 65.0),
        "8901030610127" to CatalogEntry("Lifebuoy Total 10 Soap 125g", "FMCG & Snacks", "pcs", 30.0, 36.0),
        "8901030704000" to CatalogEntry("Surf Excel Quick Wash 500g", "FMCG & Snacks", "packet", 60.0, 70.0),
        "8901063093065" to CatalogEntry("Britannia Good Day Butter 100g", "FMCG & Snacks", "packet", 17.0, 20.0),
        "8901063162204" to CatalogEntry("Britannia Marie Gold Biscuit 250g", "FMCG & Snacks", "packet", 30.0, 35.0),
        "8901719110016" to CatalogEntry("Parle-G Family Pack", "FMCG & Snacks", "packet", 68.0, 80.0),
        "8901719101113" to CatalogEntry("Parle-G Gold Biscuit 100g", "FMCG & Snacks", "packet", 8.5, 10.0),
        "8901491101837" to CatalogEntry("Lay's Classic Salted Chips 50g", "FMCG & Snacks", "packet", 17.0, 20.0),
        "8901491103046" to CatalogEntry("Kurkure Masala Munch 75g", "FMCG & Snacks", "packet", 17.0, 20.0),
        "8904004400182" to CatalogEntry("Haldiram Aloo Bhujia 200g", "FMCG & Snacks", "packet", 45.0, 55.0),
        "8901030574443" to CatalogEntry("Brooke Bond Red Label Tea 250g", "Dairy & Drinks", "packet", 122.0, 140.0),
        "8904043901015" to CatalogEntry("Tata Salt Iodized 1kg", "Spices & Masala", "packet", 24.0, 28.0),
        "8901052010202" to CatalogEntry("Tata Tea Gold 250g", "Dairy & Drinks", "packet", 132.0, 150.0),
        "8901262150118" to CatalogEntry("Amul Butter Pasteurised 100g", "Dairy & Drinks", "packet", 52.0, 58.0),
        "8901262010016" to CatalogEntry("Amul Taaza Milk 500ml", "Dairy & Drinks", "packet", 26.0, 29.0),
        "8901262070119" to CatalogEntry("Amul Pure Ghee 500ml", "Oil & Ghee", "litre", 295.0, 325.0),
        "8901725121104" to CatalogEntry("Aashirvaad Shudh Atta 10kg", "Atta & Grains", "bag", 395.0, 440.0),
        "8901725121012" to CatalogEntry("Aashirvaad Shudh Atta 5kg", "Atta & Grains", "bag", 215.0, 240.0),
        "8901425001122" to CatalogEntry("Fortune Mustard Oil 1L", "Oil & Ghee", "litre", 148.0, 168.0),
        "8901425001054" to CatalogEntry("Fortune Sunlite Refined Oil 1L", "Oil & Ghee", "litre", 125.0, 142.0),
        "8901537011108" to CatalogEntry("India Gate Basmati Rice", "Atta & Grains", "kg", 98.0, 120.0),
        "8901786101009" to CatalogEntry("Everest Garam Masala 100g", "Spices & Masala", "packet", 74.0, 88.0),
        "8901786061006" to CatalogEntry("Everest Haldi Powder 200g", "Spices & Masala", "packet", 56.0, 68.0),
        "8902979001012" to CatalogEntry("MDH Deggi Mirch 100g", "Spices & Masala", "packet", 82.0, 96.0),
        "8901396311003" to CatalogEntry("Dettol Antiseptic Liquid 250ml", "FMCG & Snacks", "pcs", 118.0, 138.0),
        "8901088071055" to CatalogEntry("Parachute Coconut Oil 200ml", "Oil & Ghee", "pcs", 78.0, 92.0),
        "8901764012273" to CatalogEntry("Coca-Cola Soft Drink 750ml", "Dairy & Drinks", "pcs", 35.0, 40.0),
        "8901058847352" to CatalogEntry("Nescafe Classic Coffee 50g", "Dairy & Drinks", "pcs", 155.0, 180.0),
        "8901233010120" to CatalogEntry("Cadbury Bournvita 500g", "Dairy & Drinks", "packet", 210.0, 240.0)
    )

    val quickCatalogSamples: List<Pair<String, String>> = listOf(
        "Maggi 70g" to "8901058852424",
        "Colgate 100g" to "8901314010025",
        "Amul Butter" to "8901262150118",
        "Good Day" to "8901063093065"
    )

    suspend fun lookup(rawBarcode: String): BarcodeLookupResult = withContext(Dispatchers.IO) {
        val code = rawBarcode.trim()
        if (code.isBlank()) {
            return@withContext BarcodeLookupResult(
                barcode = "",
                name = "",
                category = "FMCG & Snacks",
                unit = "pcs",
                purchasePrice = 0.0,
                sellingPrice = 0.0,
                sourceLabel = "",
                foundMatch = false
            )
        }

        // 1. Built-in Indian Kirana Catalog (instant with exact INR buy & sell prices)
        indianKiranaCatalog[code]?.let { entry ->
            return@withContext BarcodeLookupResult(
                barcode = code,
                name = entry.name,
                category = entry.category,
                unit = entry.unit,
                purchasePrice = entry.purchasePrice,
                sellingPrice = entry.sellingPrice,
                sourceLabel = "Indian Kirana Barcode Catalog",
                foundMatch = true
            )
        }

        // 2. Open Food Facts live REST API (free, no API key required)
        queryOpenFoodFacts(code)?.let { return@withContext it }

        // 3. UPCitemdb trial API fallback (returns title and sometimes retail price)
        queryUpcItemDb(code)?.let { return@withContext it }

        // 4. Not found in local or online catalogs
        BarcodeLookupResult(
            barcode = code,
            name = "",
            category = "FMCG & Snacks",
            unit = "packet",
            purchasePrice = 0.0,
            sellingPrice = 0.0,
            sourceLabel = "New Barcode (enter name & price once to save)",
            foundMatch = false
        )
    }

    private fun queryOpenFoodFacts(barcode: String): BarcodeLookupResult? {
        return try {
            val url = URL("https://world.openfoodfacts.org/api/v2/product/$barcode.json")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "RadhaSwamiKiranaStore/1.0")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            conn.disconnect()

            val root = JSONObject(body)
            if (root.optInt("status", 0) != 1) return null
            val product = root.optJSONObject("product") ?: return null

            val rawName = product.optString("product_name_en")
                .ifBlank { product.optString("product_name") }
                .trim()
            if (rawName.isBlank()) return null

            val brand = product.optString("brands").split(",").firstOrNull()?.trim().orEmpty()
            val qtyLabel = product.optString("quantity").trim()

            val fullName = buildString {
                if (brand.isNotBlank() && !rawName.contains(brand, ignoreCase = true)) {
                    append(brand).append(" ")
                }
                append(rawName)
                if (qtyLabel.isNotBlank() && !rawName.contains(qtyLabel, ignoreCase = true)) {
                    append(" ").append(qtyLabel)
                }
            }.trim().take(64)

            val categoriesStr = product.optString("categories", "").lowercase()
            val mappedCategory = inferCategory("$fullName $categoriesStr")
            val mappedUnit = inferUnit(qtyLabel.ifBlank { fullName })
            val estSell = estimateRetailInrPrice(fullName, qtyLabel, mappedCategory)
            val estBuy = ((estSell * 0.86) * 2.0).toInt() / 2.0

            BarcodeLookupResult(
                barcode = barcode,
                name = fullName,
                category = mappedCategory,
                unit = mappedUnit,
                purchasePrice = estBuy,
                sellingPrice = estSell,
                sourceLabel = "Open Food Facts Online (verify INR price)",
                foundMatch = true
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun queryUpcItemDb(barcode: String): BarcodeLookupResult? {
        return try {
            val url = URL("https://api.upcitemdb.com/prod/trial/lookup?upc=$barcode")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            conn.disconnect()

            val root = JSONObject(body)
            val items = root.optJSONArray("items") ?: return null
            if (items.length() == 0) return null
            val first = items.getJSONObject(0)

            val title = first.optString("title").trim().take(64)
            if (title.isBlank()) return null
            val catRaw = first.optString("category", "").lowercase()
            val category = inferCategory("$title $catRaw")
            val unit = inferUnit(title)

            val highPrice = first.optDouble("highest_recorded_price", 0.0)
            val lowPrice = first.optDouble("lowest_recorded_price", 0.0)
            val rawUsdOrInr = when {
                lowPrice > 0.0 -> lowPrice
                highPrice > 0.0 -> highPrice
                else -> 0.0
            }
            val sellInr = if (rawUsdOrInr in 0.2..25.0) {
                // Trial UPC database prices are typically USD; convert to approximate INR
                ((rawUsdOrInr * 84.0).toInt()).coerceAtLeast(10).toDouble()
            } else if (rawUsdOrInr > 25.0) {
                rawUsdOrInr.toInt().toDouble()
            } else {
                estimateRetailInrPrice(title, "", category)
            }
            val buyInr = ((sellInr * 0.85) * 2.0).toInt() / 2.0

            BarcodeLookupResult(
                barcode = barcode,
                name = title,
                category = category,
                unit = unit,
                purchasePrice = buyInr,
                sellingPrice = sellInr,
                sourceLabel = "Online Barcode Catalog (verify INR price)",
                foundMatch = true
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun inferCategory(text: String): String {
        val t = text.lowercase()
        return when {
            t.contains("atta") || t.contains("flour") || t.contains("rice") || t.contains("grain") || t.contains("sugar") -> "Atta & Grains"
            t.contains("oil") || t.contains("ghee") || t.contains("mustard") -> "Oil & Ghee"
            t.contains("dal") || t.contains("lentil") || t.contains("pulse") || t.contains("besan") -> "Dal & Pulses"
            t.contains("spice") || t.contains("masala") || t.contains("salt") || t.contains("turmeric") || t.contains("mirch") -> "Spices & Masala"
            t.contains("milk") || t.contains("butter") || t.contains("dairy") || t.contains("tea") || t.contains("coffee") || t.contains("drink") || t.contains("juice") || t.contains("cola") -> "Dairy & Drinks"
            else -> "FMCG & Snacks"
        }
    }

    private fun inferUnit(text: String): String {
        val t = text.lowercase()
        return when {
            t.contains("10kg") || t.contains("10 kg") || t.contains("5kg") || t.contains("5 kg") || t.contains("bag") -> "bag"
            t.contains("kg") || t.contains("kilo") -> "kg"
            t.contains("litre") || t.contains("liter") || Regex("\\b\\d+\\s*l\\b").containsMatchIn(t) -> "litre"
            t.contains("soap") || t.contains("paste") || t.contains("bottle") || t.contains("jar") -> "pcs"
            else -> "packet"
        }
    }

    private fun estimateRetailInrPrice(name: String, qtyLabel: String, category: String): Double {
        val text = "$name $qtyLabel".lowercase()
        val kgMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*kg").find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        val gramMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*g\\b").find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        val litreMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:l|litre|liter)\\b").find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        val mlMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*ml\\b").find(text)?.groupValues?.get(1)?.toDoubleOrNull()

        return when {
            kgMatch != null -> when (category) {
                "Oil & Ghee" -> (kgMatch * 165.0).coerceAtLeast(50.0)
                "Dal & Pulses" -> (kgMatch * 150.0).coerceAtLeast(40.0)
                "Atta & Grains" -> (kgMatch * 46.0).coerceAtLeast(30.0)
                else -> (kgMatch * 110.0).coerceAtLeast(25.0)
            }
            litreMatch != null -> (litreMatch * 150.0).coerceAtLeast(35.0)
            mlMatch != null -> ((mlMatch / 1000.0) * 180.0).coerceIn(20.0, 450.0).toInt().toDouble()
            gramMatch != null -> when {
                gramMatch <= 100.0 -> 20.0
                gramMatch <= 250.0 -> 55.0
                gramMatch <= 500.0 -> 95.0
                else -> 140.0
            }
            category == "Oil & Ghee" -> 160.0
            category == "Dal & Pulses" -> 140.0
            category == "Spices & Masala" -> 60.0
            category == "Dairy & Drinks" -> 45.0
            else -> 35.0
        }
    }
}
