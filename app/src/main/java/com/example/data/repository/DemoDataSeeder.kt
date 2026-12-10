package com.example.data.repository

import com.example.data.dao.CatalogDao
import com.example.data.dao.FinanceDao
import com.example.data.dao.TradeDao
import com.example.data.entity.CategoryEntity
import com.example.data.entity.CustomerEntity
import com.example.data.entity.ExpenseCategory
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.MovementType
import com.example.data.entity.PaymentMethod
import com.example.data.entity.ProductEntity
import com.example.data.entity.PurchaseInvoiceEntity
import com.example.data.entity.PurchaseItemEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.CashShiftEntity
import com.example.data.entity.ShiftStatus
import com.example.data.entity.StockMovementEntity
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.SupplierEntity
import com.example.data.entity.UserEntity
import com.example.data.entity.UserRole

object DemoDataSeeder {
    private const val DAY_MS = 86_400_000L

    suspend fun ensureDefaultCategoriesAndAdmin(
        catalogDao: CatalogDao,
        financeDao: FinanceDao
    ) {
        if (financeDao.getSettings() == null) {
            financeDao.saveSettings(StoreSettingsEntity())
        }
        if (financeDao.getAllUsersList().isEmpty()) {
            financeDao.insertUser(
                UserEntity(
                    username = "admin",
                    fullName = "أمل الهادي (المدير العام)",
                    passwordHash = SecurityUtils.hashPassword("admin123"),
                    role = UserRole.ADMIN,
                    permissionsCsv = SecurityUtils.encodePermissions(SecurityUtils.defaultPermissionsForRole(UserRole.ADMIN)),
                    employeeTitle = "المدير العام",
                    department = "الإدارة العليا",
                    phone = "+249 91 234 5678",
                    hireDate = "2024-01-10",
                    salary = 450000.0,
                    notes = "حساب المدير الرئيسي للنظام"
                )
            )
            financeDao.insertUser(
                UserEntity(
                    username = "manager",
                    fullName = "سارة مصطفى (مشرفة المتجر)",
                    passwordHash = SecurityUtils.hashPassword("manager123"),
                    role = UserRole.MANAGER,
                    permissionsCsv = SecurityUtils.encodePermissions(SecurityUtils.defaultPermissionsForRole(UserRole.MANAGER)),
                    employeeTitle = "مشرفة المتجر",
                    department = "العمليات والمبيعات",
                    phone = "+249 91 555 2020",
                    hireDate = "2024-05-01",
                    salary = 280000.0
                )
            )
            financeDao.insertUser(
                UserEntity(
                    username = "cashier",
                    fullName = "رغد عمر (كاشير)",
                    passwordHash = SecurityUtils.hashPassword("cashier123"),
                    role = UserRole.CASHIER,
                    permissionsCsv = SecurityUtils.encodePermissions(SecurityUtils.defaultPermissionsForRole(UserRole.CASHIER)),
                    employeeTitle = "كاشير نقطة البيع",
                    department = "المبيعات",
                    phone = "+249 92 666 3030",
                    hireDate = "2025-02-15",
                    salary = 150000.0
                )
            )
            financeDao.insertUser(
                UserEntity(
                    username = "accountant",
                    fullName = "منى خالد (المحاسبة)",
                    passwordHash = SecurityUtils.hashPassword("accountant123"),
                    role = UserRole.ACCOUNTANT,
                    permissionsCsv = SecurityUtils.encodePermissions(SecurityUtils.defaultPermissionsForRole(UserRole.ACCOUNTANT)),
                    employeeTitle = "محاسبة مالية",
                    department = "الحسابات والمالية",
                    phone = "+249 91 777 4040",
                    hireDate = "2024-09-01",
                    salary = 260000.0
                )
            )
            financeDao.insertUser(
                UserEntity(
                    username = "employee",
                    fullName = "داليا يوسف (موظفة المخزن)",
                    passwordHash = SecurityUtils.hashPassword("employee123"),
                    role = UserRole.EMPLOYEE,
                    permissionsCsv = SecurityUtils.encodePermissions(SecurityUtils.defaultPermissionsForRole(UserRole.EMPLOYEE)),
                    employeeTitle = "أمينة مخزن",
                    department = "المستودع والتجهيز",
                    phone = "+249 90 888 5050",
                    hireDate = "2025-04-01",
                    salary = 135000.0
                )
            )
        }
        if (catalogDao.getAllCategoriesList().isEmpty()) {
            insertDefaultCategories(catalogDao, isDemo = false)
        }
    }

    private suspend fun insertDefaultCategories(catalogDao: CatalogDao, isDemo: Boolean): List<CategoryEntity> {
        val defaults = listOf(
            CategoryEntity(nameAr = "العناية بالبشرة", nameEn = "Skincare", iconKey = "skincare", isDemo = isDemo),
            CategoryEntity(nameAr = "العناية بالشعر", nameEn = "Haircare", iconKey = "haircare", isDemo = isDemo),
            CategoryEntity(nameAr = "مستحضرات التجميل", nameEn = "Cosmetics", iconKey = "cosmetics", isDemo = isDemo),
            CategoryEntity(nameAr = "العطور", nameEn = "Perfumes", iconKey = "perfume", isDemo = isDemo),
            CategoryEntity(nameAr = "لوشن وكريمات الجسم", nameEn = "Body Lotions & Creams", iconKey = "lotion", isDemo = isDemo),
            CategoryEntity(nameAr = "الصابون والغسول", nameEn = "Soaps & Cleansers", iconKey = "soap", isDemo = isDemo),
            CategoryEntity(nameAr = "منتجات العناية اليومية", nameEn = "Daily Care", iconKey = "daily", isDemo = isDemo),
            CategoryEntity(nameAr = "إكسسوارات التجميل", nameEn = "Beauty Accessories", iconKey = "accessories", isDemo = isDemo),
            CategoryEntity(nameAr = "منتجات أخرى", nameEn = "Other Products", iconKey = "other", isDemo = isDemo)
        )
        defaults.forEach { catalogDao.insertCategory(it) }
        return catalogDao.getAllCategoriesList()
    }

    suspend fun seedDemoData(
        catalogDao: CatalogDao,
        tradeDao: TradeDao,
        financeDao: FinanceDao
    ) {
        ensureDefaultCategoriesAndAdmin(catalogDao, financeDao)
        val categories = catalogDao.getAllCategoriesList().ifEmpty { insertDefaultCategories(catalogDao, isDemo = false) }
        fun catId(nameAr: String): Long = categories.firstOrNull { it.nameAr == nameAr }?.id ?: categories.first().id

        val now = System.currentTimeMillis()
        val expSoon = now + 20 * DAY_MS
        val expMid = now + 180 * DAY_MS
        val expFar = now + 540 * DAY_MS

        val sampleProducts = listOf(
            // Skincare
            ProductEntity(name = "سيروم فيتامين سي للوجه 30مل", nameEn = "Vitamin C Glow Serum 30ml", sku = "ASH-SKN-001", barcode = "6221001000011", categoryId = catId("العناية بالبشرة"), brand = "La Roche Beauty", purchasePrice = 18500.0, sellingPrice = 27000.0, quantity = 24, minStock = 6, expirationDate = expFar, description = "سيروم مركز لتفتيح ونضارة البشرة", isDemo = true),
            ProductEntity(name = "كريم حمض الهيالورونيك المرطب", nameEn = "Hyaluronic Acid Moisture Cream", sku = "ASH-SKN-002", barcode = "6221001000028", categoryId = catId("العناية بالبشرة"), brand = "CeraGlow", purchasePrice = 14000.0, sellingPrice = 21500.0, quantity = 18, minStock = 5, expirationDate = expMid, description = "ترطيب عميق لمدة 48 ساعة", isDemo = true),
            ProductEntity(name = "واقي شمس شفاف SPF 50+", nameEn = "Invisible Fluid Sunscreen SPF50+", sku = "ASH-SKN-003", barcode = "6221001000035", categoryId = catId("العناية بالبشرة"), brand = "SunVelvet", purchasePrice = 16000.0, sellingPrice = 24000.0, quantity = 3, minStock = 8, expirationDate = expFar, description = "حماية عالية بدون أثر دهني", isDemo = true),
            ProductEntity(name = "تونر النياسيناميد لتقليل المسام", nameEn = "Niacinamide Pore Toner", sku = "ASH-SKN-004", barcode = "6221001000042", categoryId = catId("العناية بالبشرة"), brand = "Ordinary Luxe", purchasePrice = 12000.0, sellingPrice = 18500.0, quantity = 15, minStock = 5, expirationDate = expSoon, description = "ينقي المسام ويوحد لون البشرة", isDemo = true),
            ProductEntity(name = "ماسك الكولاجين الليلي بالورد", nameEn = "Rose Collagen Sleeping Mask", sku = "ASH-SKN-005", barcode = "6221001000059", categoryId = catId("العناية بالبشرة"), brand = "Ashri Care", purchasePrice = 11000.0, sellingPrice = 17500.0, quantity = 0, minStock = 5, expirationDate = expMid, description = "ماسك ليلي مغذي بخلاصة الورد", isDemo = true),

            // Haircare
            ProductEntity(name = "شامبو الأرغان المغربي الخالي من السلفات", nameEn = "Moroccan Argan Sulfate-Free Shampoo", sku = "ASH-HAR-001", barcode = "6221002000018", categoryId = catId("العناية بالشعر"), brand = "Argan Royal", purchasePrice = 13500.0, sellingPrice = 20000.0, quantity = 22, minStock = 6, expirationDate = expFar, description = "تغذية ولمعان للشعر الجاف والمصبوغ", isDemo = true),
            ProductEntity(name = "سيروم الكيراتين لحماية الشعر من الحرارة", nameEn = "Keratin Heat Protect Hair Serum", sku = "ASH-HAR-002", barcode = "6221002000025", categoryId = catId("العناية بالشعر"), brand = "SilkStrand", purchasePrice = 10500.0, sellingPrice = 16500.0, quantity = 14, minStock = 5, expirationDate = expFar, description = "يحمي من التصفيف الحراري ويمنع الهيشان", isDemo = true),
            ProductEntity(name = "حمام كريم بزبدة الشيا والعسل", nameEn = "Shea & Honey Deep Hair Mask", sku = "ASH-HAR-003", barcode = "6221002000032", categoryId = catId("العناية بالشعر"), brand = "Botanica", purchasePrice = 12500.0, sellingPrice = 19000.0, quantity = 4, minStock = 6, expirationDate = expMid, description = "ترميم مكثف للأطراف المتقصفة", isDemo = true),
            ProductEntity(name = "زيت إكليل الجبل لتكثيف الشعر", nameEn = "Rosemary Scalp Strengthening Oil", sku = "ASH-HAR-004", barcode = "6221002000049", categoryId = catId("العناية بالشعر"), brand = "Herbal Essence", purchasePrice = 9000.0, sellingPrice = 14500.0, quantity = 19, minStock = 5, expirationDate = expFar, description = "يحفز نمو الشعر ويقوي البصيلات", isDemo = true),

            // Cosmetics
            ProductEntity(name = "أحمر شفاه مخملي ثابت - درجة برغندي", nameEn = "Velvet Matte Lipstick - Burgundy", sku = "ASH-COS-001", barcode = "6221003000015", categoryId = catId("مستحضرات التجميل"), brand = "Ashri Velvet", purchasePrice = 8500.0, sellingPrice = 14000.0, quantity = 30, minStock = 8, expirationDate = expFar, description = "لون غني مطفي يدوم طوال اليوم", isDemo = true),
            ProductEntity(name = "كريم أساس سائل تغطية كاملة", nameEn = "Silk Touch Liquid Foundation", sku = "ASH-COS-002", barcode = "6221003000022", categoryId = catId("مستحضرات التجميل"), brand = "Flormar Luxe", purchasePrice = 19000.0, sellingPrice = 28500.0, quantity = 16, minStock = 5, expirationDate = expMid, description = "تغطية مخملية طبيعية مقاومة للرطوبة", isDemo = true),
            ProductEntity(name = "ماسكارا تكثيف وتطويل الرموش", nameEn = "Volume Lash Noir Mascara", sku = "ASH-COS-003", barcode = "6221003000039", categoryId = catId("مستحضرات التجميل"), brand = "Bella Rouge", purchasePrice = 7500.0, sellingPrice = 12500.0, quantity = 25, minStock = 6, expirationDate = expMid, description = "رموش كثيفة بدون تكتل", isDemo = true),
            ProductEntity(name = "باليت ظلال عيون 12 لون دافئ", nameEn = "Rose Gold 12-Shade Eyeshadow Palette", sku = "ASH-COS-004", barcode = "6221003000046", categoryId = catId("مستحضرات التجميل"), brand = "Huda Glow", purchasePrice = 22000.0, sellingPrice = 34000.0, quantity = 10, minStock = 4, expirationDate = expFar, description = "ألوان ناعمة بلمعة ذهبية ومطفية", isDemo = true),
            ProductEntity(name = "أحمر خدود كريمي وردي ناعم", nameEn = "Dusty Rose Cream Blush", sku = "ASH-COS-005", barcode = "6221003000053", categoryId = catId("مستحضرات التجميل"), brand = "Ashri Velvet", purchasePrice = 8000.0, sellingPrice = 13500.0, quantity = 2, minStock = 5, expirationDate = expFar, description = "لمسة وردية طبيعية سهلة الدمج", isDemo = true),
            ProductEntity(name = "بودرة تثبيت شفافة حريرية", nameEn = "Translucent Loose Setting Powder", sku = "ASH-COS-006", barcode = "6221003000060", categoryId = catId("مستحضرات التجميل"), brand = "Flormar Luxe", purchasePrice = 13000.0, sellingPrice = 19500.0, quantity = 12, minStock = 4, expirationDate = expFar, description = "تثبيت المكياج والتحكم باللمعان", isDemo = true),

            // Perfumes
            ProductEntity(name = "عطر عود الورد الفاخر 100مل", nameEn = "Rose Oud Eau De Parfum 100ml", sku = "ASH-PRF-001", barcode = "6221004000012", categoryId = catId("العطور"), brand = "Ashri Privé", purchasePrice = 38000.0, sellingPrice = 58000.0, quantity = 14, minStock = 4, expirationDate = expFar, description = "مزيج العود الدافئ مع الورد الدمشقي والفانيليا", isDemo = true),
            ProductEntity(name = "عطر مسك الحرير النسائي 50مل", nameEn = "Silk Musk Parfum 50ml", sku = "ASH-PRF-002", barcode = "6221004000029", categoryId = catId("العطور"), brand = "Aurelia Paris", purchasePrice = 29000.0, sellingPrice = 44000.0, quantity = 11, minStock = 4, expirationDate = expFar, description = "نفحات مسك أبيض وزهور البرتقال", isDemo = true),
            ProductEntity(name = "معطر جسم سبلاش فانيليا كشمير", nameEn = "Cashmere Vanilla Body Mist 250ml", sku = "ASH-PRF-003", barcode = "6221004000036", categoryId = catId("العطور"), brand = "Velvet Mist", purchasePrice = 11500.0, sellingPrice = 18000.0, quantity = 20, minStock = 6, expirationDate = expFar, description = "انتعاش يومي برائحة الفانيليا الدافئة", isDemo = true),
            ProductEntity(name = "مخمريّة الشعر والجسم بالزعفران والعنبر", nameEn = "Amber Saffron Hair & Body Musk", sku = "ASH-PRF-004", barcode = "6221004000043", categoryId = catId("العطور"), brand = "Ashri Privé", purchasePrice = 9500.0, sellingPrice = 15500.0, quantity = 17, minStock = 5, expirationDate = expMid, description = "ثبات عالي مناسب للشعر والنبض", isDemo = true),

            // Body Lotions & Creams
            ProductEntity(name = "لوشن الجسم بزبدة الكاكاو والذهب", nameEn = "Golden Cocoa Body Lotion 400ml", sku = "ASH-LOT-001", barcode = "6221005000019", categoryId = catId("لوشن وكريمات الجسم"), brand = "Silky Body", purchasePrice = 10500.0, sellingPrice = 16500.0, quantity = 21, minStock = 6, expirationDate = expFar, description = "ترطيب حريري ولمعة ناعمة للبشرة", isDemo = true),
            ProductEntity(name = "زبدة الجسم بالمانجو والشيا المخفوقة", nameEn = "Whipped Mango Shea Body Butter", sku = "ASH-LOT-002", barcode = "6221005000026", categoryId = catId("لوشن وكريمات الجسم"), brand = "Botanica", purchasePrice = 12000.0, sellingPrice = 18500.0, quantity = 13, minStock = 5, expirationDate = expMid, description = "تغذية عميقة للبشرة الجافة", isDemo = true),
            ProductEntity(name = "كريم اليدين والأظافر باللوز", nameEn = "Sweet Almond Hand & Nail Cream", sku = "ASH-LOT-003", barcode = "6221005000033", categoryId = catId("لوشن وكريمات الجسم"), brand = "CeraGlow", purchasePrice = 5500.0, sellingPrice = 9000.0, quantity = 28, minStock = 8, expirationDate = expFar, description = "سريع الامتصاص بحجم الحقيبة", isDemo = true),

            // Soaps & Cleansers
            ProductEntity(name = "غسول الوجه اللطيف بالبابونج", nameEn = "Chamomile Gentle Facial Cleanser", sku = "ASH-SOP-001", barcode = "6221006000016", categoryId = catId("الصابون والغسول"), brand = "CeraGlow", purchasePrice = 9500.0, sellingPrice = 15000.0, quantity = 18, minStock = 6, expirationDate = expFar, description = "ينظف البشرة الحساسة دون جفاف", isDemo = true),
            ProductEntity(name = "صابون الغار والعسل الطبيعي", nameEn = "Natural Honey & Olive Luxury Soap", sku = "ASH-SOP-002", barcode = "6221006000023", categoryId = catId("الصابون والغسول"), brand = "Ashri Care", purchasePrice = 4000.0, sellingPrice = 7000.0, quantity = 35, minStock = 10, expirationDate = expFar, description = "صناعة يدوية بزيت الزيتون والعسل", isDemo = true),
            ProductEntity(name = "مقشر السكر بالقهوة وجوز الهند", nameEn = "Coffee & Coconut Sugar Body Scrub", sku = "ASH-SOP-003", barcode = "6221006000030", categoryId = catId("الصابون والغسول"), brand = "Botanica", purchasePrice = 10000.0, sellingPrice = 16000.0, quantity = 0, minStock = 5, expirationDate = expSoon, description = "تقشير وتنعيم فوري للبشرة", isDemo = true),

            // Daily Care
            ProductEntity(name = "مزيل مكياج ميسيلار بماء الورد", nameEn = "Rose Water Micellar Cleansing Water", sku = "ASH-DLY-001", barcode = "6221007000013", categoryId = catId("منتجات العناية اليومية"), brand = "Garnier Rose", purchasePrice = 7800.0, sellingPrice = 12500.0, quantity = 22, minStock = 6, expirationDate = expFar, description = "يزيل المكياج بلطف دون فرك", isDemo = true),
            ProductEntity(name = "مرطب شفاه علاجي بالعسل وزبدة الشيا", nameEn = "Honey Shea Repair Lip Balm", sku = "ASH-DLY-002", barcode = "6221007000020", categoryId = catId("منتجات العناية اليومية"), brand = "Ashri Care", purchasePrice = 3200.0, sellingPrice = 5500.0, quantity = 40, minStock = 10, expirationDate = expFar, description = "ترطيب يومي وحماية من التشقق", isDemo = true),

            // Beauty Accessories
            ProductEntity(name = "طقم فرش مكياج احترافي 10 قطع - ذهبي", nameEn = "Champagne Gold 10-Pc Brush Set", sku = "ASH-ACC-001", barcode = "6221008000010", categoryId = catId("إكسسوارات التجميل"), brand = "Ashri Studio", purchasePrice = 15000.0, sellingPrice = 24000.0, quantity = 12, minStock = 4, expirationDate = null, description = "شعيرات ناعمة مع حقيبة أنيقة", isDemo = true),
            ProductEntity(name = "إسفنجة دمج المكياج الحريرية (قطعتين)", nameEn = "Silky Blending Sponge Duo", sku = "ASH-ACC-002", barcode = "6221008000027", categoryId = catId("إكسسوارات التجميل"), brand = "Ashri Studio", purchasePrice = 3500.0, sellingPrice = 6500.0, quantity = 30, minStock = 8, expirationDate = null, description = "دمج مثالي لكريم الأساس والكونسيلر", isDemo = true),

            // Other
            ProductEntity(name = "صندوق هدايا أشري الفاخر", nameEn = "Ashri Luxury Gift Box & Ribbon", sku = "ASH-OTH-001", barcode = "6221009000017", categoryId = catId("منتجات أخرى"), brand = "ASHRI BOUTIQUE", purchasePrice = 3000.0, sellingPrice = 6000.0, quantity = 25, minStock = 5, expirationDate = null, description = "تغليف هدايا فاخر بشعار أشري بوتيك", isDemo = true)
        )

        val insertedProducts = sampleProducts.map { prod ->
            val id = catalogDao.insertProduct(prod)
            prod.copy(id = id)
        }

        insertedProducts.forEach { prod ->
            catalogDao.insertStockMovement(
                StockMovementEntity(
                    productId = prod.id,
                    productName = prod.name,
                    movementType = MovementType.INITIAL,
                    quantityDelta = prod.quantity,
                    previousQty = 0,
                    newQty = prod.quantity,
                    reason = "رصيد افتتاحي تجريبي",
                    referenceId = "DEMO-INIT",
                    userId = 1,
                    userName = "أمل الهادي",
                    isDemo = true,
                    createdAt = now - 14 * DAY_MS
                )
            )
        }

        val s1Id = tradeDao.insertSupplier(SupplierEntity(name = "شركة النخبة للتجميل والعطور", phone = "+249 91 555 1010", address = "الخرطوم - السوق العربي", notes = "مورد عطور ومستحضرات تجميل أصلية", totalSupplied = 680000.0, balanceDue = 45000.0, isDemo = true))
        val s2Id = tradeDao.insertSupplier(SupplierEntity(name = "مؤسسة نضارة للعناية بالبشرة", phone = "+249 92 444 2020", address = "أم درمان - شارع الوادي", notes = "وكيل منتجات العناية الطبية", totalSupplied = 420000.0, balanceDue = 0.0, isDemo = true))
        val s3Id = tradeDao.insertSupplier(SupplierEntity(name = "دار الشرق للزيوت والعناية", phone = "+249 90 333 3030", address = "بحري - المنطقة الصناعية", notes = "منتجات طبيعية وزبدة شيا", totalSupplied = 215000.0, balanceDue = 25000.0, isDemo = true))

        val c1Id = tradeDao.insertCustomer(CustomerEntity(name = "ندى عبد الرحمن", phone = "+249 91 200 1122", address = "الرياض - الخرطوم", totalPurchases = 148000.0, outstandingBalance = 0.0, isDemo = true))
        val c2Id = tradeDao.insertCustomer(CustomerEntity(name = "مها الطيب", phone = "+249 92 300 2233", address = "المعمورة", totalPurchases = 92500.0, outstandingBalance = 15000.0, isDemo = true))
        val c3Id = tradeDao.insertCustomer(CustomerEntity(name = "تسنيم صلاح", phone = "+249 91 800 3344", address = "الطائف", totalPurchases = 114000.0, outstandingBalance = 0.0, isDemo = true))
        val c4Id = tradeDao.insertCustomer(CustomerEntity(name = "هبة بابكر", phone = "+249 99 700 4455", address = "كافوري", totalPurchases = 64000.0, outstandingBalance = 8000.0, isDemo = true))

        // Historical Purchases
        val p1Id = tradeDao.insertPurchaseInvoice(PurchaseInvoiceEntity(invoiceNumber = "PUR-2026-001", supplierId = s1Id, supplierName = "شركة النخبة للتجميل والعطور", totalAmount = 245000.0, paidAmount = 200000.0, remainingBalance = 45000.0, notes = "توريد عطور وأحمر شفاه", userId = 1, userName = "أمل الهادي", isDemo = true, createdAt = now - 10 * DAY_MS))
        tradeDao.insertPurchaseItems(listOf(
            PurchaseItemEntity(purchaseId = p1Id, productId = insertedProducts[15].id, productName = insertedProducts[15].name, quantity = 5, unitCost = 38000.0, lineTotal = 190000.0),
            PurchaseItemEntity(purchaseId = p1Id, productId = insertedProducts[9].id, productName = insertedProducts[9].name, quantity = 10, unitCost = 5500.0, lineTotal = 55000.0)
        ))
        val p2Id = tradeDao.insertPurchaseInvoice(PurchaseInvoiceEntity(invoiceNumber = "PUR-2026-002", supplierId = s2Id, supplierName = "مؤسسة نضارة للعناية بالبشرة", totalAmount = 165000.0, paidAmount = 165000.0, remainingBalance = 0.0, notes = "دفعة سيرومات وكريمات", userId = 1, userName = "أمل الهادي", isDemo = true, createdAt = now - 5 * DAY_MS))
        tradeDao.insertPurchaseItems(listOf(
            PurchaseItemEntity(purchaseId = p2Id, productId = insertedProducts[0].id, productName = insertedProducts[0].name, quantity = 6, unitCost = 18500.0, lineTotal = 111000.0),
            PurchaseItemEntity(purchaseId = p2Id, productId = insertedProducts[1].id, productName = insertedProducts[1].name, quantity = 4, unitCost = 13500.0, lineTotal = 54000.0)
        ))

        // Sample Sales across last 7 days + Today
        data class DemoSaleSpec(
            val daysAgo: Long,
            val invNum: String,
            val customerId: Long?,
            val customerName: String,
            val method: PaymentMethod,
            val discount: Double,
            val unpaid: Double,
            val items: List<Pair<Int, Int>> // product index to qty
        )

        val saleSpecs = listOf(
            DemoSaleSpec(6, "INV-2026-1001", c1Id, "ندى عبد الرحمن", PaymentMethod.CASH, 0.0, 0.0, listOf(0 to 1, 9 to 2)),
            DemoSaleSpec(5, "INV-2026-1002", c3Id, "تسنيم صلاح", PaymentMethod.BANK_TRANSFER, 2000.0, 0.0, listOf(15 to 1, 17 to 1)),
            DemoSaleSpec(4, "INV-2026-1003", null, "عميل نقدي", PaymentMethod.CASH, 0.0, 0.0, listOf(5 to 1, 6 to 1, 27 to 2)),
            DemoSaleSpec(3, "INV-2026-1004", c2Id, "مها الطيب", PaymentMethod.MIXED, 0.0, 15000.0, listOf(10 to 1, 12 to 1)),
            DemoSaleSpec(2, "INV-2026-1005", c1Id, "ندى عبد الرحمن", PaymentMethod.BANK_TRANSFER, 3000.0, 0.0, listOf(16 to 1, 19 to 2)),
            DemoSaleSpec(1, "INV-2026-1006", c4Id, "هبة بابكر", PaymentMethod.CASH, 0.0, 8000.0, listOf(1 to 2, 22 to 1)),
            DemoSaleSpec(1, "INV-2026-1007", null, "عميل نقدي", PaymentMethod.CASH, 1000.0, 0.0, listOf(11 to 2, 26 to 2)),
            DemoSaleSpec(0, "INV-2026-1008", c3Id, "تسنيم صلاح", PaymentMethod.CASH, 0.0, 0.0, listOf(15 to 1, 28 to 1)),
            DemoSaleSpec(0, "INV-2026-1009", null, "عميل نقدي", PaymentMethod.BANK_TRANSFER, 1500.0, 0.0, listOf(0 to 1, 13 to 1, 25 to 1)),
            DemoSaleSpec(0, "INV-2026-1010", c1Id, "ندى عبد الرحمن", PaymentMethod.MIXED, 0.0, 0.0, listOf(9 to 1, 17 to 1, 21 to 2))
        )

        var todayCashSales = 0.0
        var todayBankSales = 0.0

        saleSpecs.forEach { spec ->
            val ts = now - spec.daysAgo * DAY_MS - (spec.daysAgo * 1_800_000L)
            val subtotal = spec.items.sumOf { (idx, qty) -> insertedProducts[idx].sellingPrice * qty }
            val total = (subtotal - spec.discount).coerceAtLeast(0.0)
            val paid = (total - spec.unpaid).coerceAtLeast(0.0)
            val cashPart = when (spec.method) {
                PaymentMethod.CASH -> paid
                PaymentMethod.BANK_TRANSFER -> 0.0
                PaymentMethod.MIXED -> paid * 0.5
                PaymentMethod.CREDIT -> 0.0
            }
            val bankPart = when (spec.method) {
                PaymentMethod.BANK_TRANSFER -> paid
                PaymentMethod.MIXED -> paid - cashPart
                else -> 0.0
            }
            if (spec.daysAgo == 0L) {
                todayCashSales += cashPart
                todayBankSales += bankPart
            }
            val invId = tradeDao.insertSaleInvoice(
                SaleInvoiceEntity(
                    invoiceNumber = spec.invNum,
                    customerId = spec.customerId,
                    customerName = spec.customerName,
                    cashierId = 1,
                    cashierName = "أمل الهادي",
                    subtotal = subtotal,
                    discount = spec.discount,
                    totalAmount = total,
                    paidAmount = paid,
                    remainingBalance = spec.unpaid,
                    cashAmount = cashPart,
                    bankAmount = bankPart,
                    paymentMethod = spec.method,
                    isCreditSale = spec.unpaid > 0,
                    isDemo = true,
                    createdAt = ts
                )
            )
            val saleItems = spec.items.map { (idx, qty) ->
                val p = insertedProducts[idx]
                SaleItemEntity(
                    invoiceId = invId,
                    productId = p.id,
                    productName = p.name,
                    sku = p.sku,
                    quantity = qty,
                    unitPrice = p.sellingPrice,
                    historicalCost = p.purchasePrice,
                    lineTotal = p.sellingPrice * qty
                )
            }
            tradeDao.insertSaleItems(saleItems)
        }

        // Expenses
        val demoExpenses = listOf(
            ExpenseEntity(category = ExpenseCategory.RENT, amount = 85000.0, description = "إيجار معرض أشري بوتيك - الشهر الحالي", paidFromCashDrawer = false, expenseDate = now - 8 * DAY_MS, userId = 1, userName = "أمل الهادي", isDemo = true),
            ExpenseEntity(category = ExpenseCategory.ELECTRICITY, amount = 14500.0, description = "شحن عداد كهرباء البوتيك", paidFromCashDrawer = true, expenseDate = now - 3 * DAY_MS, userId = 1, userName = "أمل الهادي", isDemo = true),
            ExpenseEntity(category = ExpenseCategory.SALARIES, amount = 65000.0, description = "دفعة رواتب الموظفات", paidFromCashDrawer = false, expenseDate = now - 2 * DAY_MS, userId = 1, userName = "أمل الهادي", isDemo = true),
            ExpenseEntity(category = ExpenseCategory.TRANSPORTATION, amount = 6500.0, description = "توصيل طلبية المورد من السوق العربي", paidFromCashDrawer = true, expenseDate = now, userId = 1, userName = "أمل الهادي", isDemo = true),
            ExpenseEntity(category = ExpenseCategory.MAINTENANCE, amount = 4500.0, description = "مستلزمات تغليف ونظافة للمعرض", paidFromCashDrawer = true, expenseDate = now, userId = 1, userName = "أمل الهادي", isDemo = true)
        )
        financeDao.insertExpenses(demoExpenses)

        val todayCashExpenses = 6500.0 + 4500.0
        val opening = 50000.0
        // Closed historical shift
        financeDao.insertCashShift(
            CashShiftEntity(
                openedByUserId = 1,
                openedByName = "أمل الهادي",
                closedByUserId = 1,
                closedByName = "أمل الهادي",
                openingBalance = 40000.0,
                cashSales = 72000.0,
                bankTransfers = 45000.0,
                cashExpenses = 14500.0,
                expectedClosingBalance = 97500.0,
                actualClosingBalance = 97500.0,
                difference = 0.0,
                status = ShiftStatus.CLOSED,
                notes = "وردية أمس مطابقة تماماً",
                isDemo = true,
                openedAt = now - 1 * DAY_MS - 36_000_000L,
                closedAt = now - 1 * DAY_MS
            )
        )
        // Current OPEN shift
        financeDao.insertCashShift(
            CashShiftEntity(
                openedByUserId = 1,
                openedByName = "أمل الهادي",
                openingBalance = opening,
                cashSales = todayCashSales,
                bankTransfers = todayBankSales,
                cashExpenses = todayCashExpenses,
                expectedClosingBalance = opening + todayCashSales - todayCashExpenses,
                status = ShiftStatus.OPEN,
                notes = "وردية اليوم المفتوحة",
                isDemo = true,
                openedAt = now - 14_400_000L
            )
        )
    }
}
