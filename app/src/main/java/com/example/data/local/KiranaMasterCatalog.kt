package com.example.data.local

data class MasterKiranaItem(
    val name: String,
    val category: String,
    val unit: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val defaultStock: Double,
    val lowStockThreshold: Double = 5.0,
    val barcode: String = ""
)

object KiranaMasterCatalog {
    val allItems: List<MasterKiranaItem> = listOf(
        // Atta & Grains
        MasterKiranaItem("Aashirvaad Shudh Atta 10kg", "Atta & Grains", "bag", 395.0, 440.0, 14.0, 5.0, "8901725121104"),
        MasterKiranaItem("Aashirvaad Shudh Atta 5kg", "Atta & Grains", "bag", 210.0, 240.0, 16.0, 5.0, "8901725121111"),
        MasterKiranaItem("Fortune Chakki Fresh Atta 5kg", "Atta & Grains", "bag", 200.0, 228.0, 12.0, 4.0, "8901425001504"),
        MasterKiranaItem("India Gate Basmati Rice", "Atta & Grains", "kg", 98.0, 120.0, 25.0, 6.0, "8901537011108"),
        MasterKiranaItem("Sella Golden Rice", "Atta & Grains", "kg", 58.0, 72.0, 40.0, 10.0),
        MasterKiranaItem("Normal Steam Rice", "Atta & Grains", "kg", 38.0, 46.0, 50.0, 10.0),
        MasterKiranaItem("Desi Sugar (Cheeni)", "Atta & Grains", "kg", 41.0, 46.0, 45.0, 10.0, "8904000100079"),
        MasterKiranaItem("Desi Jaggery (Gud)", "Atta & Grains", "kg", 46.0, 56.0, 20.0, 5.0),
        MasterKiranaItem("Rajdhani Besan 500g", "Atta & Grains", "packet", 48.0, 58.0, 20.0, 5.0, "8901719200014"),
        MasterKiranaItem("Rajdhani Maida 1kg", "Atta & Grains", "packet", 38.0, 46.0, 18.0, 5.0),
        MasterKiranaItem("Rajdhani Sooji (Rava) 500g", "Atta & Grains", "packet", 28.0, 35.0, 18.0, 5.0),
        MasterKiranaItem("Daliya (Broken Wheat) 500g", "Atta & Grains", "packet", 32.0, 40.0, 15.0, 5.0),
        MasterKiranaItem("Thick Poha (Chiwda) 500g", "Atta & Grains", "packet", 30.0, 38.0, 16.0, 5.0),
        MasterKiranaItem("Sabudana (Sago) 500g", "Atta & Grains", "packet", 48.0, 58.0, 12.0, 4.0),
        MasterKiranaItem("Saffola Oats 500g", "Atta & Grains", "packet", 86.0, 102.0, 10.0, 4.0),

        // Dal & Pulses
        MasterKiranaItem("Arhar / Toor Dal Desi", "Dal & Pulses", "kg", 135.0, 158.0, 22.0, 5.0, "8904000100031"),
        MasterKiranaItem("Moong Dal Yellow (Dhuli)", "Dal & Pulses", "kg", 104.0, 122.0, 18.0, 5.0),
        MasterKiranaItem("Moong Sabut (Green Gram)", "Dal & Pulses", "kg", 98.0, 116.0, 15.0, 5.0),
        MasterKiranaItem("Masoor Dal Red", "Dal & Pulses", "kg", 78.0, 94.0, 20.0, 5.0),
        MasterKiranaItem("Urad Dal White (Dhuli)", "Dal & Pulses", "kg", 118.0, 138.0, 15.0, 5.0),
        MasterKiranaItem("Urad Dal Black (Sabut)", "Dal & Pulses", "kg", 110.0, 130.0, 15.0, 5.0),
        MasterKiranaItem("Chana Dal", "Dal & Pulses", "kg", 76.0, 92.0, 25.0, 6.0),
        MasterKiranaItem("Kabuli Chana (White)", "Dal & Pulses", "kg", 112.0, 134.0, 14.0, 4.0),
        MasterKiranaItem("Desi Kala Chana", "Dal & Pulses", "kg", 74.0, 88.0, 20.0, 5.0),
        MasterKiranaItem("Rajma Chitra", "Dal & Pulses", "kg", 122.0, 146.0, 14.0, 4.0),
        MasterKiranaItem("Lobia (Black Eyed Peas)", "Dal & Pulses", "kg", 88.0, 108.0, 12.0, 4.0),
        MasterKiranaItem("Nutrela Soyabean Chunks 200g", "Dal & Pulses", "packet", 42.0, 52.0, 22.0, 6.0),
        MasterKiranaItem("Peanuts (Moongfali Dana)", "Dal & Pulses", "kg", 102.0, 124.0, 14.0, 4.0),

        // Oil & Ghee
        MasterKiranaItem("Fortune Mustard Oil 1L", "Oil & Ghee", "litre", 148.0, 168.0, 18.0, 5.0, "8901425001122"),
        MasterKiranaItem("Fortune Mustard Oil 5L Jar", "Oil & Ghee", "jar", 720.0, 795.0, 6.0, 2.0),
        MasterKiranaItem("Fortune Soyabean Oil 1L", "Oil & Ghee", "litre", 118.0, 136.0, 20.0, 5.0, "8901425001153"),
        MasterKiranaItem("Fortune Sunlite Sunflower 1L", "Oil & Ghee", "litre", 128.0, 148.0, 16.0, 5.0),
        MasterKiranaItem("Saffola Gold Oil 1L", "Oil & Ghee", "litre", 162.0, 185.0, 12.0, 4.0),
        MasterKiranaItem("Amul Pure Desi Ghee 500ml", "Oil & Ghee", "tin", 310.0, 345.0, 10.0, 3.0, "8901262150118"),
        MasterKiranaItem("Amul Pure Desi Ghee 1L", "Oil & Ghee", "tin", 610.0, 665.0, 6.0, 2.0),
        MasterKiranaItem("Patanjali Cow Ghee 500ml", "Oil & Ghee", "jar", 300.0, 335.0, 8.0, 3.0),
        MasterKiranaItem("Dalda Vanaspati Ghee 500ml", "Oil & Ghee", "packet", 68.0, 80.0, 15.0, 4.0),

        // Spices & Masala
        MasterKiranaItem("Tata Salt Iodized 1kg", "Spices & Masala", "packet", 24.0, 28.0, 36.0, 10.0, "8904043901015"),
        MasterKiranaItem("Sendha Namak (Rock Salt) 1kg", "Spices & Masala", "packet", 34.0, 44.0, 15.0, 5.0),
        MasterKiranaItem("Everest Garam Masala 100g", "Spices & Masala", "packet", 74.0, 88.0, 18.0, 5.0, "8901786101009"),
        MasterKiranaItem("MDH Haldi Powder 200g", "Spices & Masala", "packet", 62.0, 74.0, 20.0, 5.0, "8902167001012"),
        MasterKiranaItem("MDH Red Chilli Powder 200g", "Spices & Masala", "packet", 78.0, 94.0, 20.0, 5.0),
        MasterKiranaItem("MDH Dhaniya Powder 200g", "Spices & Masala", "packet", 54.0, 66.0, 20.0, 5.0),
        MasterKiranaItem("Everest Kitchen King 100g", "Spices & Masala", "packet", 68.0, 82.0, 16.0, 5.0),
        MasterKiranaItem("Everest Chaat Masala 100g", "Spices & Masala", "packet", 62.0, 76.0, 15.0, 4.0),
        MasterKiranaItem("Maggi Masala-ae-Magic (Pack)", "Spices & Masala", "packet", 4.0, 5.0, 60.0, 15.0),
        MasterKiranaItem("Jeera (Cumin Seeds) 100g", "Spices & Masala", "packet", 48.0, 62.0, 24.0, 6.0),
        MasterKiranaItem("Rai (Mustard Seeds) 100g", "Spices & Masala", "packet", 18.0, 24.0, 20.0, 5.0),
        MasterKiranaItem("Ajwain (Carom Seeds) 100g", "Spices & Masala", "packet", 28.0, 38.0, 16.0, 4.0),
        MasterKiranaItem("Saunf (Fennel Seeds) 100g", "Spices & Masala", "packet", 32.0, 42.0, 16.0, 4.0),
        MasterKiranaItem("Kali Mirch (Black Pepper) 50g", "Spices & Masala", "packet", 44.0, 56.0, 16.0, 4.0),
        MasterKiranaItem("Everest Hing (Asafoetida) 25g", "Spices & Masala", "box", 54.0, 68.0, 14.0, 4.0),
        MasterKiranaItem("Kissan Tomato Ketchup 500g", "Spices & Masala", "bottle", 92.0, 110.0, 12.0, 4.0),

        // Tea & Beverages
        MasterKiranaItem("Brooke Bond Red Label Tea 250g", "Tea & Beverages", "packet", 118.0, 138.0, 18.0, 5.0, "8901030702105"),
        MasterKiranaItem("Tata Tea Gold 250g", "Tea & Beverages", "packet", 128.0, 150.0, 16.0, 5.0, "8901052010256"),
        MasterKiranaItem("Taj Mahal Tea 250g", "Tea & Beverages", "box", 155.0, 180.0, 12.0, 4.0),
        MasterKiranaItem("Nescafe Classic Coffee 50g", "Tea & Beverages", "jar", 152.0, 178.0, 12.0, 4.0),
        MasterKiranaItem("Bru Instant Coffee 50g", "Tea & Beverages", "jar", 115.0, 135.0, 12.0, 4.0),
        MasterKiranaItem("Cadbury Bournvita 500g", "Tea & Beverages", "jar", 205.0, 238.0, 10.0, 3.0),
        MasterKiranaItem("Horlicks Classic 500g", "Tea & Beverages", "jar", 222.0, 255.0, 10.0, 3.0),
        MasterKiranaItem("Hamdard Rooh Afza 750ml", "Tea & Beverages", "bottle", 150.0, 175.0, 12.0, 3.0),
        MasterKiranaItem("Bisleri Water Bottle 1L", "Tea & Beverages", "bottle", 14.0, 20.0, 36.0, 10.0),
        MasterKiranaItem("Frooti Mango Drink 160ml", "Tea & Beverages", "pcs", 8.0, 10.0, 48.0, 12.0),

        // Biscuits & Snacks
        MasterKiranaItem("Parle-G Family Pack", "FMCG & Snacks", "packet", 68.0, 80.0, 18.0, 5.0, "8901719110016"),
        MasterKiranaItem("Parle-G Small Pack", "FMCG & Snacks", "packet", 8.0, 10.0, 50.0, 12.0),
        MasterKiranaItem("Britannia Good Day Butter", "FMCG & Snacks", "packet", 24.0, 30.0, 30.0, 8.0, "8901063015012"),
        MasterKiranaItem("Britannia Marie Gold", "FMCG & Snacks", "packet", 28.0, 35.0, 24.0, 6.0),
        MasterKiranaItem("Cadbury Oreo Chocolate", "FMCG & Snacks", "packet", 28.0, 35.0, 22.0, 6.0),
        MasterKiranaItem("Maggi 2-Min Noodles 70g", "FMCG & Snacks", "packet", 11.5, 14.0, 48.0, 12.0, "8901058852427"),
        MasterKiranaItem("Maggi Family Pack 4-in-1", "FMCG & Snacks", "packet", 46.0, 56.0, 20.0, 5.0),
        MasterKiranaItem("Sunfeast Yippee Noodles", "FMCG & Snacks", "packet", 11.0, 14.0, 30.0, 8.0),
        MasterKiranaItem("Haldiram Aloo Bhujia 200g", "FMCG & Snacks", "packet", 44.0, 54.0, 20.0, 5.0),
        MasterKiranaItem("Kurkure Masala Munch", "FMCG & Snacks", "packet", 16.0, 20.0, 30.0, 8.0),
        MasterKiranaItem("Lays Magic Masala", "FMCG & Snacks", "packet", 16.0, 20.0, 30.0, 8.0),

        // Dairy & Bakery
        MasterKiranaItem("Amul Taaza Milk 500ml", "Dairy & Drinks", "packet", 26.0, 29.0, 20.0, 6.0, "8901262010016"),
        MasterKiranaItem("Amul Butter 100g", "Dairy & Drinks", "packet", 52.0, 60.0, 14.0, 4.0, "8901262010108"),
        MasterKiranaItem("Amul Paneer 200g", "Dairy & Drinks", "packet", 78.0, 92.0, 10.0, 3.0),
        MasterKiranaItem("Amul Dahi (Curd) 400g", "Dairy & Drinks", "packet", 30.0, 36.0, 12.0, 4.0),
        MasterKiranaItem("Fresh Bread Loaf", "Dairy & Drinks", "packet", 32.0, 40.0, 12.0, 3.0),
        MasterKiranaItem("Tea Rusk Toast Pack", "Dairy & Drinks", "packet", 28.0, 35.0, 16.0, 4.0),

        // Soaps & Personal Care
        MasterKiranaItem("Surf Excel Easy Wash 1kg", "Soaps & Cleaning", "packet", 118.0, 138.0, 16.0, 4.0, "8901030812347"),
        MasterKiranaItem("Tide Plus Detergent 1kg", "Soaps & Cleaning", "packet", 104.0, 122.0, 16.0, 4.0),
        MasterKiranaItem("Rin Detergent Bar 250g", "Soaps & Cleaning", "pcs", 16.0, 20.0, 32.0, 8.0),
        MasterKiranaItem("Vim Dishwash Bar 200g", "Soaps & Cleaning", "pcs", 16.0, 20.0, 30.0, 8.0),
        MasterKiranaItem("Vim Dishwash Liquid 500ml", "Soaps & Cleaning", "bottle", 96.0, 115.0, 14.0, 4.0),
        MasterKiranaItem("Harpic Toilet Cleaner 500ml", "Soaps & Cleaning", "bottle", 86.0, 104.0, 14.0, 4.0),
        MasterKiranaItem("Lizol Floor Cleaner 500ml", "Soaps & Cleaning", "bottle", 94.0, 112.0, 12.0, 4.0),
        MasterKiranaItem("Dettol Original Soap 125g", "Soaps & Cleaning", "pcs", 38.0, 46.0, 24.0, 6.0),
        MasterKiranaItem("Lifebuoy Soap 125g", "Soaps & Cleaning", "pcs", 24.0, 30.0, 30.0, 8.0),
        MasterKiranaItem("Lux Soft Glow Soap 150g", "Soaps & Cleaning", "pcs", 34.0, 42.0, 24.0, 6.0),
        MasterKiranaItem("Dove Cream Beauty Bar 100g", "Soaps & Cleaning", "pcs", 52.0, 64.0, 18.0, 5.0),
        MasterKiranaItem("Colgate Strong Teeth 200g", "Soaps & Cleaning", "box", 102.0, 120.0, 18.0, 5.0, "8901314010018"),
        MasterKiranaItem("Dabur Red Toothpaste 200g", "Soaps & Cleaning", "box", 108.0, 128.0, 16.0, 4.0),
        MasterKiranaItem("Clinic Plus Shampoo Bottle", "Soaps & Cleaning", "bottle", 112.0, 134.0, 12.0, 4.0),
        MasterKiranaItem("Parachute Coconut Oil 200ml", "Soaps & Cleaning", "bottle", 76.0, 92.0, 16.0, 4.0),

        // Pooja & Home Needs
        MasterKiranaItem("Mangaldeep Agarbatti Pack", "Pooja & Home", "packet", 18.0, 25.0, 28.0, 6.0),
        MasterKiranaItem("Camphor (Kapoor) 50g", "Pooja & Home", "box", 42.0, 55.0, 18.0, 5.0),
        MasterKiranaItem("Matchbox (Machis Bundle)", "Pooja & Home", "packet", 8.0, 12.0, 30.0, 8.0),
        MasterKiranaItem("Cotton Diya Wicks (Batti)", "Pooja & Home", "packet", 12.0, 20.0, 25.0, 6.0),
        MasterKiranaItem("Pooja Til Oil 500ml", "Pooja & Home", "bottle", 82.0, 98.0, 14.0, 4.0),
        MasterKiranaItem("Candle Pack (6 pcs)", "Pooja & Home", "packet", 24.0, 35.0, 20.0, 5.0),
        MasterKiranaItem("Aluminum Foil Roll 9m", "Pooja & Home", "pcs", 62.0, 78.0, 14.0, 4.0),
        MasterKiranaItem("Garbage Bags Roll (Medium)", "Pooja & Home", "pcs", 42.0, 55.0, 16.0, 4.0)
    )

    suspend fun mergeMissingItemsIntoDao(dao: KiranaDao): Int {
        val existingNames = dao.getAllProductsOnce()
            .map { it.name.trim().lowercase() }
            .toSet()
        var added = 0
        for (item in allItems) {
            if (item.name.trim().lowercase() !in existingNames) {
                dao.insertProduct(
                    ProductEntity(
                        name = item.name,
                        category = item.category,
                        unit = item.unit,
                        purchasePrice = item.purchasePrice,
                        sellingPrice = item.sellingPrice,
                        stockQty = item.defaultStock,
                        lowStockThreshold = item.lowStockThreshold,
                        barcode = item.barcode
                    )
                )
                added++
            }
        }
        return added
    }
}
