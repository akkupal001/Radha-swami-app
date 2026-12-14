package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject

object SeedData {
    suspend fun populateInitialData(dao: KiranaDao) {
        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val day = 24 * hour

        // Seed Customers & Suppliers
        val c1 = dao.insertParty(
            PartyEntity(
                name = "Ramesh Verma",
                phone = "9837412560",
                address = "Near Shiv Mandir, Hasayan",
                partyType = PartyType.CUSTOMER.name,
                createdAt = now - 15 * day,
                lastAppLoginAt = now - 45 * 60_000L
            )
        )
        val c2 = dao.insertParty(
            PartyEntity(
                name = "Sunita Devi",
                phone = "9719283745",
                address = "Rati ka Nagla, Hathras",
                partyType = PartyType.CUSTOMER.name,
                createdAt = now - 12 * day
            )
        )
        val c3 = dao.insertParty(
            PartyEntity(
                name = "Manoj Kumar Gupta",
                phone = "9412567890",
                address = "Main Bazar, Hasayan",
                partyType = PartyType.CUSTOMER.name,
                createdAt = now - 10 * day
            )
        )
        val c4 = dao.insertParty(
            PartyEntity(
                name = "Rajesh Sweet House",
                phone = "9927114455",
                address = "Bus Stand Road, Hathras",
                partyType = PartyType.CUSTOMER.name,
                createdAt = now - 8 * day
            )
        )
        val s1 = dao.insertParty(
            PartyEntity(
                name = "Hathras Agro Wholesale",
                phone = "9897001122",
                address = "Mandi Samiti, Hathras",
                partyType = PartyType.SUPPLIER.name,
                createdAt = now - 20 * day
            )
        )

        // Seed Ledger Transactions
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = c1,
                type = TransactionType.UDHAR.name,
                amount = 1850.0,
                note = "Monthly Ration (Atta, Oil, Dal)",
                billNumber = "RSK-1001",
                timestamp = now - 5 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = c1,
                type = TransactionType.JAMA.name,
                amount = 600.0,
                note = "Cash part payment received",
                timestamp = now - 2 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = c2,
                type = TransactionType.UDHAR.name,
                amount = 740.0,
                note = "Sugar 5kg, Tea, Mustard Oil",
                billNumber = "RSK-1002",
                timestamp = now - 3 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = c3,
                type = TransactionType.UDHAR.name,
                amount = 1200.0,
                note = "Basmati Rice & Spices",
                timestamp = now - 6 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = c3,
                type = TransactionType.JAMA.name,
                amount = 1200.0,
                note = "UPI Full Settlement",
                timestamp = now - 1 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = c4,
                type = TransactionType.UDHAR.name,
                amount = 3450.0,
                note = "Refined Oil Tin & Besan 20kg",
                billNumber = "RSK-1003",
                timestamp = now - 1 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = s1,
                type = TransactionType.JAMA.name,
                amount = 12000.0,
                note = "Stock Invoice Paid via Bank",
                timestamp = now - 4 * day
            )
        )
        dao.insertTransaction(
            LedgerTransactionEntity(
                partyId = s1,
                type = TransactionType.UDHAR.name,
                amount = 9500.0,
                note = "Atta & Oil Lot Purchased",
                timestamp = now - 2 * day
            )
        )

        // Seed Kirana Products with Barcodes
        val p1 = dao.insertProduct(
            ProductEntity(
                name = "Aashirvaad Shudh Atta 10kg",
                category = "Atta & Grains",
                unit = "bag",
                purchasePrice = 395.0,
                sellingPrice = 440.0,
                stockQty = 14.0,
                lowStockThreshold = 5.0,
                barcode = "8901725121104"
            )
        )
        val p2 = dao.insertProduct(
            ProductEntity(
                name = "Fortune Mustard Oil 1L",
                category = "Oil & Ghee",
                unit = "litre",
                purchasePrice = 148.0,
                sellingPrice = 168.0,
                stockQty = 3.0,
                lowStockThreshold = 5.0,
                barcode = "8901425001122"
            )
        )
        val p3 = dao.insertProduct(
            ProductEntity(
                name = "Arhar / Toor Dal Desi",
                category = "Dal & Pulses",
                unit = "kg",
                purchasePrice = 135.0,
                sellingPrice = 158.0,
                stockQty = 22.0,
                lowStockThreshold = 5.0,
                barcode = "8904000100031"
            )
        )
        val p4 = dao.insertProduct(
            ProductEntity(
                name = "India Gate Basmati Rice",
                category = "Atta & Grains",
                unit = "kg",
                purchasePrice = 98.0,
                sellingPrice = 120.0,
                stockQty = 4.0,
                lowStockThreshold = 6.0,
                barcode = "8901537011108"
            )
        )
        val p5 = dao.insertProduct(
            ProductEntity(
                name = "Tata Salt Iodized 1kg",
                category = "Spices & Masala",
                unit = "packet",
                purchasePrice = 24.0,
                sellingPrice = 28.0,
                stockQty = 36.0,
                lowStockThreshold = 10.0,
                barcode = "8904043901015"
            )
        )
        val p6 = dao.insertProduct(
            ProductEntity(
                name = "Everest Garam Masala 100g",
                category = "Spices & Masala",
                unit = "packet",
                purchasePrice = 74.0,
                sellingPrice = 88.0,
                stockQty = 2.0,
                lowStockThreshold = 5.0,
                barcode = "8901786101009"
            )
        )
        val p7 = dao.insertProduct(
            ProductEntity(
                name = "Desi Sugar (Cheeni)",
                category = "Atta & Grains",
                unit = "kg",
                purchasePrice = 41.0,
                sellingPrice = 46.0,
                stockQty = 45.0,
                lowStockThreshold = 10.0,
                barcode = "8904000100079"
            )
        )
        val p8 = dao.insertProduct(
            ProductEntity(
                name = "Parle-G Family Pack",
                category = "FMCG & Snacks",
                unit = "packet",
                purchasePrice = 68.0,
                sellingPrice = 80.0,
                stockQty = 18.0,
                lowStockThreshold = 5.0,
                barcode = "8901719110016"
            )
        )
        val p9 = dao.insertProduct(
            ProductEntity(
                name = "Surf Excel Easy Wash 1kg",
                category = "FMCG & Snacks",
                unit = "packet",
                purchasePrice = 118.0,
                sellingPrice = 138.0,
                stockQty = 11.0,
                lowStockThreshold = 4.0,
                barcode = "8901030812347"
            )
        )
        val p10 = dao.insertProduct(
            ProductEntity(
                name = "Amul Taaza Milk 500ml",
                category = "Dairy & Drinks",
                unit = "packet",
                purchasePrice = 26.0,
                sellingPrice = 29.0,
                stockQty = 4.0,
                lowStockThreshold = 6.0,
                barcode = "8901262010016"
            )
        )

        // Seed Sample Bills (including today's sales)
        val bill1Items = JSONArray().apply {
            put(JSONObject().apply {
                put("productId", p1); put("name", "Aashirvaad Shudh Atta 10kg")
                put("unit", "bag"); put("quantity", 2.0); put("unitPrice", 440.0)
            })
            put(JSONObject().apply {
                put("productId", p5); put("name", "Tata Salt Iodized 1kg")
                put("unit", "packet"); put("quantity", 2.0); put("unitPrice", 28.0)
            })
        }
        dao.insertBill(
            BillEntity(
                billNumber = "RSK-1004",
                billType = BillType.KACHA.name,
                customerId = null,
                customerName = "Vikas Sharma",
                customerPhone = "9837112233",
                itemsJson = bill1Items.toString(),
                subtotal = 936.0,
                discountAmount = 16.0,
                gstAmount = 0.0,
                grandTotal = 920.0,
                paymentMode = PaymentMode.UPI_PAID.name,
                timestamp = now - 2 * hour
            )
        )

        val bill2Items = JSONArray().apply {
            put(JSONObject().apply {
                put("productId", p3); put("name", "Arhar / Toor Dal Desi")
                put("unit", "kg"); put("quantity", 3.0); put("unitPrice", 158.0)
            })
            put(JSONObject().apply {
                put("productId", p7); put("name", "Desi Sugar (Cheeni)")
                put("unit", "kg"); put("quantity", 5.0); put("unitPrice", 46.0)
            })
        }
        dao.insertBill(
            BillEntity(
                billNumber = "RSK-1005",
                billType = BillType.PAKKA.name,
                customerId = c2,
                customerName = "Sunita Devi",
                customerPhone = "9719283745",
                itemsJson = bill2Items.toString(),
                subtotal = 704.0,
                discountAmount = 0.0,
                gstAmount = 35.2,
                grandTotal = 739.2,
                paymentMode = PaymentMode.CASH_PAID.name,
                timestamp = now - 30 * 60_000L
            )
        )

        // Seed Owner Sticky Notes (Customer Orders & Mandi Restock)
        dao.insertStickyNote(
            StickyNoteEntity(
                title = "Evening Home Delivery Order",
                customerName = "Ramesh Verma",
                customerPhone = "9837412560",
                itemsText = "• Aashirvaad Shudh Atta 10kg x 1 bag\n• Desi Sugar (Cheeni) x 3 kg\n• Tata Salt Iodized 1kg x 2 packet",
                expectedTime = "Today 6:30 PM",
                priorityColor = StickyColor.AMBER.name,
                status = StickyStatus.PACKED.name,
                pinned = true,
                updatedBy = "Owner (Arjun Singh)",
                updatedAt = now - 45 * 60_000L
            )
        )
        dao.insertStickyNote(
            StickyNoteEntity(
                title = "Shop Restock List - Mandi",
                customerName = "Hathras Agro Wholesale",
                customerPhone = "9897001122",
                itemsText = "• Fortune Mustard Oil 1L x 24 litre\n• India Gate Basmati Rice x 50 kg\n• Everest Garam Masala 100g x 20 packet",
                expectedTime = "Tomorrow 10:00 AM",
                priorityColor = StickyColor.MINT.name,
                status = StickyStatus.PENDING.name,
                pinned = false,
                updatedBy = "Owner (Arjun Singh)",
                updatedAt = now - 3 * hour
            )
        )
    }
}
