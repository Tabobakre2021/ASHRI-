package com.example.data.repository

import com.example.data.entity.CategoryEntity
import com.example.data.entity.CustomerEntity
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.ProductEntity
import com.example.data.entity.PrinterFormat
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.SupplierEntity
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val categories: List<CategoryEntity>,
    val products: List<ProductEntity>,
    val suppliers: List<SupplierEntity>,
    val customers: List<CustomerEntity>,
    val expenses: List<ExpenseEntity>,
    val settings: StoreSettingsEntity
)

object BackupManager {
    fun serializeSnapshot(payload: BackupPayload): String {
        val dataObj = JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("categories", JSONArray().apply {
                payload.categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("nameAr", c.nameAr)
                        put("nameEn", c.nameEn)
                        put("iconKey", c.iconKey)
                        put("isArchived", c.isArchived)
                        put("isDemo", c.isDemo)
                    })
                }
            })
            put("products", JSONArray().apply {
                payload.products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("nameEn", p.nameEn)
                        put("sku", p.sku)
                        put("barcode", p.barcode)
                        put("categoryId", p.categoryId)
                        put("brand", p.brand)
                        put("purchasePrice", p.purchasePrice)
                        put("sellingPrice", p.sellingPrice)
                        put("quantity", p.quantity)
                        put("minStock", p.minStock)
                        put("expirationDate", p.expirationDate ?: JSONObject.NULL)
                        put("description", p.description)
                        put("isArchived", p.isArchived)
                        put("isDemo", p.isDemo)
                    })
                }
            })
            put("suppliers", JSONArray().apply {
                payload.suppliers.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("phone", s.phone)
                        put("address", s.address)
                        put("notes", s.notes)
                        put("totalSupplied", s.totalSupplied)
                        put("balanceDue", s.balanceDue)
                        put("isDemo", s.isDemo)
                    })
                }
            })
            put("customers", JSONArray().apply {
                payload.customers.forEach { cu ->
                    put(JSONObject().apply {
                        put("id", cu.id)
                        put("name", cu.name)
                        put("phone", cu.phone)
                        put("address", cu.address)
                        put("totalPurchases", cu.totalPurchases)
                        put("outstandingBalance", cu.outstandingBalance)
                        put("storeCredit", cu.storeCredit)
                        put("isDemo", cu.isDemo)
                    })
                }
            })
            put("expenses", JSONArray().apply {
                payload.expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("category", e.category.name)
                        put("amount", e.amount)
                        put("description", e.description)
                        put("paidFromCashDrawer", e.paidFromCashDrawer)
                        put("expenseDate", e.expenseDate)
                        put("userId", e.userId)
                        put("userName", e.userName)
                        put("isDemo", e.isDemo)
                    })
                }
            })
            put("settings", JSONObject().apply {
                val st = payload.settings
                put("storeNameAr", st.storeNameAr)
                put("storeNameEn", st.storeNameEn)
                put("address", st.address)
                put("phone", st.phone)
                put("currencyCode", st.currencyCode)
                put("dateFormat", st.dateFormat)
                put("language", st.language)
                put("isDarkMode", st.isDarkMode)
                put("printerFormat", st.printerFormat.name)
                put("receiptFooter", st.receiptFooter)
                put("barcodePrefix", st.barcodePrefix)
                put("allowNegativeStock", st.allowNegativeStock)
                put("demoModeEnabled", st.demoModeEnabled)
            })
        }
        val rawData = dataObj.toString()
        val checksum = SecurityUtils.sha256(rawData)
        return JSONObject().apply {
            put("checksum", checksum)
            put("payload", dataObj)
        }.toString(2)
    }

    fun parseAndVerifySnapshot(jsonText: String): Result<BackupPayload> = runCatching {
        val root = JSONObject(jsonText)
        val expectedChecksum = root.getString("checksum")
        val dataObj = root.getJSONObject("payload")
        val actualChecksum = SecurityUtils.sha256(dataObj.toString())
        require(expectedChecksum == actualChecksum) { "Backup integrity verification failed: checksum mismatch" }

        val catsArr = dataObj.getJSONArray("categories")
        val categories = (0 until catsArr.length()).map { i ->
            val o = catsArr.getJSONObject(i)
            CategoryEntity(
                id = o.getLong("id"),
                nameAr = o.getString("nameAr"),
                nameEn = o.getString("nameEn"),
                iconKey = o.optString("iconKey", "spa"),
                isArchived = o.optBoolean("isArchived", false),
                isDemo = o.optBoolean("isDemo", false)
            )
        }
        val prodArr = dataObj.getJSONArray("products")
        val products = (0 until prodArr.length()).map { i ->
            val o = prodArr.getJSONObject(i)
            ProductEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                nameEn = o.optString("nameEn", ""),
                sku = o.getString("sku"),
                barcode = o.getString("barcode"),
                categoryId = o.getLong("categoryId"),
                brand = o.optString("brand", ""),
                purchasePrice = o.getDouble("purchasePrice"),
                sellingPrice = o.getDouble("sellingPrice"),
                quantity = o.getInt("quantity"),
                minStock = o.optInt("minStock", 5),
                expirationDate = if (o.isNull("expirationDate")) null else o.getLong("expirationDate"),
                description = o.optString("description", ""),
                isArchived = o.optBoolean("isArchived", false),
                isDemo = o.optBoolean("isDemo", false)
            )
        }
        val supArr = dataObj.getJSONArray("suppliers")
        val suppliers = (0 until supArr.length()).map { i ->
            val o = supArr.getJSONObject(i)
            SupplierEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                phone = o.getString("phone"),
                address = o.optString("address", ""),
                notes = o.optString("notes", ""),
                totalSupplied = o.optDouble("totalSupplied", 0.0),
                balanceDue = o.optDouble("balanceDue", 0.0),
                isDemo = o.optBoolean("isDemo", false)
            )
        }
        val custArr = dataObj.getJSONArray("customers")
        val customers = (0 until custArr.length()).map { i ->
            val o = custArr.getJSONObject(i)
            CustomerEntity(
                id = o.getLong("id"),
                name = o.getString("name"),
                phone = o.getString("phone"),
                address = o.optString("address", ""),
                totalPurchases = o.optDouble("totalPurchases", 0.0),
                outstandingBalance = o.optDouble("outstandingBalance", 0.0),
                storeCredit = o.optDouble("storeCredit", 0.0),
                isDemo = o.optBoolean("isDemo", false)
            )
        }
        val expArr = dataObj.getJSONArray("expenses")
        val expenses = (0 until expArr.length()).map { i ->
            val o = expArr.getJSONObject(i)
            ExpenseEntity(
                id = o.getLong("id"),
                category = ExpenseCategory.valueOf(o.getString("category")),
                amount = o.getDouble("amount"),
                description = o.getString("description"),
                paidFromCashDrawer = o.optBoolean("paidFromCashDrawer", true),
                expenseDate = o.getLong("expenseDate"),
                userId = o.optLong("userId", 1L),
                userName = o.optString("userName", "Admin"),
                isDemo = o.optBoolean("isDemo", false)
            )
        }
        val sObj = dataObj.getJSONObject("settings")
        val settings = StoreSettingsEntity(
            id = 1,
            storeNameAr = sObj.optString("storeNameAr", "أشري بوتيك"),
            storeNameEn = sObj.optString("storeNameEn", "ASHRI BOUTIQUE"),
            address = sObj.optString("address", ""),
            phone = sObj.optString("phone", ""),
            currencyCode = sObj.optString("currencyCode", "SDG"),
            dateFormat = sObj.optString("dateFormat", "dd/MM/yyyy"),
            language = sObj.optString("language", "ar"),
            isDarkMode = sObj.optBoolean("isDarkMode", false),
            printerFormat = runCatching { PrinterFormat.valueOf(sObj.optString("printerFormat", "THERMAL_80MM")) }
                .getOrDefault(PrinterFormat.THERMAL_80MM),
            receiptFooter = sObj.optString("receiptFooter", ""),
            barcodePrefix = sObj.optString("barcodePrefix", "ASH"),
            allowNegativeStock = sObj.optBoolean("allowNegativeStock", false),
            demoModeEnabled = sObj.optBoolean("demoModeEnabled", false)
        )
        BackupPayload(categories, products, suppliers, customers, expenses, settings)
    }

    fun productsToCsv(products: List<ProductEntity>, categories: Map<Long, String>): String {
        val sb = StringBuilder("\uFEFF") // UTF-8 BOM for Excel Arabic support
        sb.appendLine("ID,Name,NameEn,SKU,Barcode,Category,Brand,PurchasePrice,SellingPrice,Quantity,MinStock")
        products.forEach { p ->
            val cat = categories[p.categoryId] ?: ""
            sb.appendLine(
                listOf(
                    p.id.toString(),
                    csvEscape(p.name),
                    csvEscape(p.nameEn),
                    csvEscape(p.sku),
                    csvEscape(p.barcode),
                    csvEscape(cat),
                    csvEscape(p.brand),
                    p.purchasePrice.toString(),
                    p.sellingPrice.toString(),
                    p.quantity.toString(),
                    p.minStock.toString()
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }
}
