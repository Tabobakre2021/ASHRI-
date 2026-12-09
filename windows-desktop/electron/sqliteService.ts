import Database from 'better-sqlite3';
import crypto from 'crypto';
import fs from 'fs';
import path from 'path';
import type {
  ActivityLog,
  AppPermission,
  AppSnapshot,
  CashMovement,
  CashMovementType,
  CashShift,
  Category,
  CheckoutPayload,
  Customer,
  Expense,
  Product,
  PurchaseInvoice,
  PurchasePayload,
  ReturnPayload,
  ReturnRecord,
  SaleInvoice,
  StockMovement,
  StoreSettings,
  Supplier,
  UserAccount,
  UserRole
} from './types';

function hashPassword(password: string): string {
  const salt = crypto.randomBytes(16).toString('base64');
  const hash = crypto.createHash('sha256').update(`${salt}:${password}`).digest('hex');
  return `${salt}$${hash}`;
}

function verifyPassword(password: string, stored: string): boolean {
  const [salt, expected] = stored.split('$');
  if (!salt || !expected) return false;
  const actual = crypto.createHash('sha256').update(`${salt}:${password}`).digest('hex');
  return actual === expected;
}

function defaultPermissions(role: UserRole): AppPermission[] {
  if (role === 'ADMIN') {
    return ['SALES', 'PRODUCTS', 'INVENTORY', 'PURCHASES', 'EXPENSES', 'REPORTS', 'PROFIT_VISIBILITY', 'USER_MANAGEMENT', 'SETTINGS'];
  }
  if (role === 'MANAGER') {
    return ['SALES', 'PRODUCTS', 'INVENTORY', 'PURCHASES', 'EXPENSES', 'REPORTS', 'PROFIT_VISIBILITY'];
  }
  return ['SALES'];
}

export class SqliteService {
  private db: Database.Database;
  private dbPath: string;
  private backupsDir: string;

  constructor(baseAppDir: string) {
    const dbDir = path.join(baseAppDir, 'database');
    this.backupsDir = path.join(baseAppDir, 'backups');
    for (const dir of [dbDir, this.backupsDir, path.join(baseAppDir, 'images'), path.join(baseAppDir, 'invoices'), path.join(baseAppDir, 'reports'), path.join(baseAppDir, 'logs')]) {
      fs.mkdirSync(dir, { recursive: true });
    }
    this.dbPath = path.join(dbDir, 'ashri.db');
    this.db = new Database(this.dbPath);
    this.db.pragma('journal_mode = WAL');
    this.db.pragma('foreign_keys = ON');
    this.runMigrations();
  }

  private runMigrations(): void {
    const currentVersion = this.db.pragma('user_version', { simple: true }) as number;
    if (currentVersion < 1) {
      this.db.exec(`
        CREATE TABLE IF NOT EXISTS categories (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          nameAr TEXT NOT NULL,
          nameEn TEXT NOT NULL,
          iconKey TEXT NOT NULL DEFAULT 'spa',
          isArchived INTEGER NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS products (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          name TEXT NOT NULL,
          nameEn TEXT NOT NULL DEFAULT '',
          sku TEXT NOT NULL,
          barcode TEXT NOT NULL UNIQUE,
          categoryId INTEGER NOT NULL,
          brand TEXT NOT NULL DEFAULT '',
          purchasePrice REAL NOT NULL,
          sellingPrice REAL NOT NULL,
          quantity INTEGER NOT NULL,
          minStock INTEGER NOT NULL DEFAULT 5,
          expirationDate INTEGER,
          description TEXT NOT NULL DEFAULT '',
          imageUri TEXT NOT NULL DEFAULT '',
          isArchived INTEGER NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS suppliers (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          name TEXT NOT NULL,
          phone TEXT NOT NULL,
          address TEXT NOT NULL DEFAULT '',
          notes TEXT NOT NULL DEFAULT '',
          totalSupplied REAL NOT NULL DEFAULT 0,
          balanceDue REAL NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS customers (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          name TEXT NOT NULL,
          phone TEXT NOT NULL,
          address TEXT NOT NULL DEFAULT '',
          totalPurchases REAL NOT NULL DEFAULT 0,
          outstandingBalance REAL NOT NULL DEFAULT 0,
          storeCredit REAL NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS sale_invoices (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          invoiceNumber TEXT NOT NULL UNIQUE,
          customerId INTEGER,
          customerName TEXT NOT NULL,
          cashierId INTEGER NOT NULL,
          cashierName TEXT NOT NULL,
          subtotal REAL NOT NULL,
          discount REAL NOT NULL DEFAULT 0,
          totalAmount REAL NOT NULL,
          paidAmount REAL NOT NULL,
          remainingBalance REAL NOT NULL DEFAULT 0,
          cashAmount REAL NOT NULL DEFAULT 0,
          bankAmount REAL NOT NULL DEFAULT 0,
          changeGiven REAL NOT NULL DEFAULT 0,
          paymentMethod TEXT NOT NULL,
          isCreditSale INTEGER NOT NULL DEFAULT 0,
          status TEXT NOT NULL DEFAULT 'COMPLETED',
          notes TEXT NOT NULL DEFAULT '',
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS sale_items (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          invoiceId INTEGER NOT NULL,
          productId INTEGER NOT NULL,
          productName TEXT NOT NULL,
          sku TEXT NOT NULL,
          quantity INTEGER NOT NULL,
          returnedQuantity INTEGER NOT NULL DEFAULT 0,
          unitPrice REAL NOT NULL,
          historicalCost REAL NOT NULL,
          discount REAL NOT NULL DEFAULT 0,
          lineTotal REAL NOT NULL
        );
        CREATE TABLE IF NOT EXISTS purchase_invoices (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          invoiceNumber TEXT NOT NULL UNIQUE,
          supplierId INTEGER NOT NULL,
          supplierName TEXT NOT NULL,
          totalAmount REAL NOT NULL,
          paidAmount REAL NOT NULL,
          remainingBalance REAL NOT NULL,
          notes TEXT NOT NULL DEFAULT '',
          userId INTEGER NOT NULL,
          userName TEXT NOT NULL,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS purchase_items (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          purchaseId INTEGER NOT NULL,
          productId INTEGER NOT NULL,
          productName TEXT NOT NULL,
          quantity INTEGER NOT NULL,
          unitCost REAL NOT NULL,
          lineTotal REAL NOT NULL
        );
        CREATE TABLE IF NOT EXISTS stock_movements (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          productId INTEGER NOT NULL,
          productName TEXT NOT NULL,
          movementType TEXT NOT NULL,
          quantityDelta INTEGER NOT NULL,
          previousQty INTEGER NOT NULL,
          newQty INTEGER NOT NULL,
          reason TEXT NOT NULL,
          referenceId TEXT NOT NULL DEFAULT '',
          userId INTEGER NOT NULL,
          userName TEXT NOT NULL,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS return_records (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          returnNumber TEXT NOT NULL,
          originalInvoiceId INTEGER NOT NULL,
          originalInvoiceNumber TEXT NOT NULL,
          customerId INTEGER,
          customerName TEXT NOT NULL DEFAULT '',
          refundMethod TEXT NOT NULL,
          totalRefund REAL NOT NULL,
          reason TEXT NOT NULL,
          restockAccepted INTEGER NOT NULL,
          exchangeProductId INTEGER,
          exchangeProductName TEXT,
          exchangeDifference REAL NOT NULL DEFAULT 0,
          userId INTEGER NOT NULL,
          userName TEXT NOT NULL,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS expenses (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          category TEXT NOT NULL,
          amount REAL NOT NULL,
          description TEXT NOT NULL,
          paidFromCashDrawer INTEGER NOT NULL DEFAULT 1,
          expenseDate INTEGER NOT NULL,
          userId INTEGER NOT NULL,
          userName TEXT NOT NULL,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS cash_shifts (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          openedByUserId INTEGER NOT NULL,
          openedByName TEXT NOT NULL,
          closedByUserId INTEGER,
          closedByName TEXT,
          openingBalance REAL NOT NULL,
          cashSales REAL NOT NULL DEFAULT 0,
          bankTransfers REAL NOT NULL DEFAULT 0,
          cashExpenses REAL NOT NULL DEFAULT 0,
          cashDeposits REAL NOT NULL DEFAULT 0,
          cashWithdrawals REAL NOT NULL DEFAULT 0,
          cashRefunds REAL NOT NULL DEFAULT 0,
          expectedClosingBalance REAL NOT NULL,
          actualClosingBalance REAL,
          difference REAL NOT NULL DEFAULT 0,
          status TEXT NOT NULL DEFAULT 'OPEN',
          notes TEXT NOT NULL DEFAULT '',
          isDemo INTEGER NOT NULL DEFAULT 0,
          openedAt INTEGER NOT NULL,
          closedAt INTEGER
        );
        CREATE TABLE IF NOT EXISTS cash_movements (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          shiftId INTEGER NOT NULL,
          type TEXT NOT NULL,
          amount REAL NOT NULL,
          reason TEXT NOT NULL,
          userId INTEGER NOT NULL,
          userName TEXT NOT NULL,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS users (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          username TEXT NOT NULL UNIQUE,
          fullName TEXT NOT NULL,
          passwordHash TEXT NOT NULL,
          role TEXT NOT NULL,
          permissionsCsv TEXT NOT NULL,
          isActive INTEGER NOT NULL DEFAULT 1,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS activity_logs (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          userId INTEGER NOT NULL,
          userName TEXT NOT NULL,
          action TEXT NOT NULL,
          details TEXT NOT NULL,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS store_settings (
          id INTEGER PRIMARY KEY CHECK (id = 1),
          storeNameAr TEXT NOT NULL,
          storeNameEn TEXT NOT NULL,
          address TEXT NOT NULL,
          phone TEXT NOT NULL,
          currencyCode TEXT NOT NULL,
          dateFormat TEXT NOT NULL,
          language TEXT NOT NULL,
          isDarkMode INTEGER NOT NULL,
          printerFormat TEXT NOT NULL,
          receiptFooter TEXT NOT NULL,
          barcodePrefix TEXT NOT NULL,
          allowNegativeStock INTEGER NOT NULL,
          autoBackupEnabled INTEGER NOT NULL,
          lastBackupAt INTEGER,
          demoModeEnabled INTEGER NOT NULL
        );
        PRAGMA user_version = 1;
      `);
    }
  }

  private ensureDefaults(): void {
    const now = Date.now();
    const settingsRow = this.db.prepare('SELECT id FROM store_settings WHERE id = 1').get();
    if (!settingsRow) {
      this.db.prepare(`
        INSERT INTO store_settings (id, storeNameAr, storeNameEn, address, phone, currencyCode, dateFormat, language, isDarkMode, printerFormat, receiptFooter, barcodePrefix, allowNegativeStock, autoBackupEnabled, lastBackupAt, demoModeEnabled)
        VALUES (1, 'أشري بوتيك', 'ASHRI BOUTIQUE', 'الخرطوم - شارع المشتل، مجمع الياسمين التجاري', '+249 91 234 5678', 'SDG', 'dd/MM/yyyy', 'ar', 0, 'THERMAL_80MM', 'شكراً لتسوقكم من أشري بوتيك - جمال في كل تفصيله', 'ASH', 0, 1, NULL, 1)
      `).run();
    }
    const userCount = (this.db.prepare('SELECT COUNT(*) as c FROM users').get() as { c: number }).c;
    if (userCount === 0) {
      const insertUser = this.db.prepare('INSERT INTO users (username, fullName, passwordHash, role, permissionsCsv, isActive, createdAt) VALUES (?, ?, ?, ?, ?, 1, ?)');
      insertUser.run('admin', 'أمل الهادي (المدير العام)', hashPassword('admin123'), 'ADMIN', defaultPermissions('ADMIN').join(','), now);
      insertUser.run('manager', 'سارة مصطفى (مشرفة المتجر)', hashPassword('manager123'), 'MANAGER', defaultPermissions('MANAGER').join(','), now);
      insertUser.run('cashier', 'رغد عمر (كاشير)', hashPassword('cashier123'), 'CASHIER', defaultPermissions('CASHIER').join(','), now);
    }
    const catCount = (this.db.prepare('SELECT COUNT(*) as c FROM categories').get() as { c: number }).c;
    if (catCount === 0) {
      const defaults: Array<[string, string, string]> = [
        ['العناية بالبشرة', 'Skincare', 'skincare'],
        ['العناية بالشعر', 'Haircare', 'haircare'],
        ['مستحضرات التجميل', 'Cosmetics', 'cosmetics'],
        ['العطور', 'Perfumes', 'perfume'],
        ['لوشن وكريمات الجسم', 'Body Lotions & Creams', 'lotion'],
        ['الصابون والغسول', 'Soaps & Cleansers', 'soap'],
        ['منتجات العناية اليومية', 'Daily Care', 'daily'],
        ['إكسسوارات التجميل', 'Beauty Accessories', 'accessories'],
        ['منتجات أخرى', 'Other Products', 'other']
      ];
      const ins = this.db.prepare('INSERT INTO categories (nameAr, nameEn, iconKey, isArchived, isDemo, createdAt) VALUES (?, ?, ?, 0, 0, ?)');
      for (const [ar, en, key] of defaults) ins.run(ar, en, key, now);
    }
  }

  public initialize(): AppSnapshot {
    this.ensureDefaults();
    const prodCount = (this.db.prepare('SELECT COUNT(*) as c FROM products').get() as { c: number }).c;
    const settings = this.getSettings();
    if (prodCount === 0 && settings.demoModeEnabled) {
      this.seedDemoData();
    }
    return this.getSnapshot();
  }

  private getSettings(): StoreSettings {
    const r = this.db.prepare('SELECT * FROM store_settings WHERE id = 1').get() as Record<string, unknown>;
    return {
      id: 1,
      storeNameAr: String(r.storeNameAr),
      storeNameEn: String(r.storeNameEn),
      address: String(r.address),
      phone: String(r.phone),
      currencyCode: String(r.currencyCode),
      dateFormat: String(r.dateFormat),
      language: r.language === 'en' ? 'en' : 'ar',
      isDarkMode: Boolean(r.isDarkMode),
      printerFormat: r.printerFormat as StoreSettings['printerFormat'],
      receiptFooter: String(r.receiptFooter),
      barcodePrefix: String(r.barcodePrefix),
      allowNegativeStock: Boolean(r.allowNegativeStock),
      autoBackupEnabled: Boolean(r.autoBackupEnabled),
      lastBackupAt: r.lastBackupAt == null ? null : Number(r.lastBackupAt),
      demoModeEnabled: Boolean(r.demoModeEnabled)
    };
  }

  public getSnapshot(): AppSnapshot {
    const categories = (this.db.prepare('SELECT * FROM categories ORDER BY id ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), nameAr: String(r.nameAr), nameEn: String(r.nameEn), iconKey: String(r.iconKey),
      isArchived: Boolean(r.isArchived), isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const products = (this.db.prepare('SELECT * FROM products ORDER BY isArchived ASC, createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), name: String(r.name), nameEn: String(r.nameEn), sku: String(r.sku), barcode: String(r.barcode),
      categoryId: Number(r.categoryId), brand: String(r.brand), purchasePrice: Number(r.purchasePrice), sellingPrice: Number(r.sellingPrice),
      quantity: Number(r.quantity), minStock: Number(r.minStock), expirationDate: r.expirationDate == null ? null : Number(r.expirationDate),
      description: String(r.description), imageUri: String(r.imageUri), isArchived: Boolean(r.isArchived), isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const suppliers = (this.db.prepare('SELECT * FROM suppliers ORDER BY name ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), name: String(r.name), phone: String(r.phone), address: String(r.address), notes: String(r.notes),
      totalSupplied: Number(r.totalSupplied), balanceDue: Number(r.balanceDue), isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const customers = (this.db.prepare('SELECT * FROM customers ORDER BY name ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), name: String(r.name), phone: String(r.phone), address: String(r.address),
      totalPurchases: Number(r.totalPurchases), outstandingBalance: Number(r.outstandingBalance), storeCredit: Number(r.storeCredit),
      isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const saleInvoices = (this.db.prepare('SELECT * FROM sale_invoices ORDER BY createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), invoiceNumber: String(r.invoiceNumber), customerId: r.customerId == null ? null : Number(r.customerId),
      customerName: String(r.customerName), cashierId: Number(r.cashierId), cashierName: String(r.cashierName),
      subtotal: Number(r.subtotal), discount: Number(r.discount), totalAmount: Number(r.totalAmount), paidAmount: Number(r.paidAmount),
      remainingBalance: Number(r.remainingBalance), cashAmount: Number(r.cashAmount), bankAmount: Number(r.bankAmount),
      changeGiven: Number(r.changeGiven), paymentMethod: r.paymentMethod as SaleInvoice['paymentMethod'],
      isCreditSale: Boolean(r.isCreditSale), status: r.status as SaleInvoice['status'], notes: String(r.notes),
      isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const saleItems = this.db.prepare('SELECT * FROM sale_items ORDER BY id ASC').all() as AppSnapshot['saleItems'];
    const purchaseInvoices = (this.db.prepare('SELECT * FROM purchase_invoices ORDER BY createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), invoiceNumber: String(r.invoiceNumber), supplierId: Number(r.supplierId), supplierName: String(r.supplierName),
      totalAmount: Number(r.totalAmount), paidAmount: Number(r.paidAmount), remainingBalance: Number(r.remainingBalance),
      notes: String(r.notes), userId: Number(r.userId), userName: String(r.userName), isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const purchaseItems = this.db.prepare('SELECT * FROM purchase_items').all() as AppSnapshot['purchaseItems'];
    const stockMovements = (this.db.prepare('SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 500').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), productId: Number(r.productId), productName: String(r.productName), movementType: r.movementType as StockMovement['movementType'],
      quantityDelta: Number(r.quantityDelta), previousQty: Number(r.previousQty), newQty: Number(r.newQty),
      reason: String(r.reason), referenceId: String(r.referenceId), userId: Number(r.userId), userName: String(r.userName),
      isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const returnRecords = (this.db.prepare('SELECT * FROM return_records ORDER BY createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), returnNumber: String(r.returnNumber), originalInvoiceId: Number(r.originalInvoiceId),
      originalInvoiceNumber: String(r.originalInvoiceNumber), customerId: r.customerId == null ? null : Number(r.customerId),
      customerName: String(r.customerName), refundMethod: r.refundMethod as ReturnRecord['refundMethod'],
      totalRefund: Number(r.totalRefund), reason: String(r.reason), restockAccepted: Boolean(r.restockAccepted),
      exchangeProductId: r.exchangeProductId == null ? null : Number(r.exchangeProductId),
      exchangeProductName: r.exchangeProductName == null ? null : String(r.exchangeProductName),
      exchangeDifference: Number(r.exchangeDifference), userId: Number(r.userId), userName: String(r.userName),
      isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const expenses = (this.db.prepare('SELECT * FROM expenses ORDER BY expenseDate DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), category: r.category as Expense['category'], amount: Number(r.amount), description: String(r.description),
      paidFromCashDrawer: Boolean(r.paidFromCashDrawer), expenseDate: Number(r.expenseDate),
      userId: Number(r.userId), userName: String(r.userName), isDemo: Boolean(r.isDemo), createdAt: Number(r.createdAt)
    }));
    const cashShifts = (this.db.prepare('SELECT * FROM cash_shifts ORDER BY openedAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), openedByUserId: Number(r.openedByUserId), openedByName: String(r.openedByName),
      closedByUserId: r.closedByUserId == null ? null : Number(r.closedByUserId),
      closedByName: r.closedByName == null ? null : String(r.closedByName),
      openingBalance: Number(r.openingBalance), cashSales: Number(r.cashSales), bankTransfers: Number(r.bankTransfers),
      cashExpenses: Number(r.cashExpenses), cashDeposits: Number(r.cashDeposits), cashWithdrawals: Number(r.cashWithdrawals),
      cashRefunds: Number(r.cashRefunds), expectedClosingBalance: Number(r.expectedClosingBalance),
      actualClosingBalance: r.actualClosingBalance == null ? null : Number(r.actualClosingBalance),
      difference: Number(r.difference), status: r.status as CashShift['status'], notes: String(r.notes),
      isDemo: Boolean(r.isDemo), openedAt: Number(r.openedAt), closedAt: r.closedAt == null ? null : Number(r.closedAt)
    }));
    const cashMovements = this.db.prepare('SELECT * FROM cash_movements ORDER BY createdAt DESC').all() as CashMovement[];
    const users = (this.db.prepare('SELECT * FROM users ORDER BY id ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id), username: String(r.username), fullName: String(r.fullName), passwordHash: String(r.passwordHash),
      role: r.role as UserRole, permissions: String(r.permissionsCsv).split(',').filter(Boolean) as AppPermission[],
      isActive: Boolean(r.isActive), createdAt: Number(r.createdAt)
    }));
    const activityLogs = this.db.prepare('SELECT * FROM activity_logs ORDER BY createdAt DESC LIMIT 200').all() as ActivityLog[];

    return {
      categories, products, suppliers, customers, saleInvoices, saleItems,
      purchaseInvoices, purchaseItems, stockMovements, returnRecords,
      expenses, cashShifts, cashMovements, users, activityLogs, settings: this.getSettings()
    };
  }

  private getUserName(userId: number): string {
    const u = this.db.prepare('SELECT fullName FROM users WHERE id = ?').get(userId) as { fullName: string } | undefined;
    return u?.fullName ?? 'المستخدم';
  }

  private log(userId: number, action: string, details: string): void {
    this.db.prepare('INSERT INTO activity_logs (userId, userName, action, details, createdAt) VALUES (?, ?, ?, ?, ?)')
      .run(userId, this.getUserName(userId), action, details, Date.now());
  }

  public saveProduct(product: Omit<Product, 'id' | 'createdAt'> & { id?: number }, userId: number): Product {
    const tx = this.db.transaction(() => {
      const barcode = product.barcode.trim();
      const dup = this.db.prepare('SELECT id, name FROM products WHERE barcode = ?').get(barcode) as { id: number; name: string } | undefined;
      if (dup && dup.id !== product.id) {
        throw new Error(`الباركود مسجل مسبقاً للمنتج: ${dup.name}`);
      }
      const now = Date.now();
      if (!product.id) {
        const res = this.db.prepare(`
          INSERT INTO products (name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, expirationDate, description, imageUri, isArchived, isDemo, createdAt)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        `).run(product.name, product.nameEn, product.sku, barcode, product.categoryId, product.brand, product.purchasePrice, product.sellingPrice, product.quantity, product.minStock, product.expirationDate, product.description, product.imageUri, product.isArchived ? 1 : 0, product.isDemo ? 1 : 0, now);
        const newId = Number(res.lastInsertRowid);
        this.db.prepare('INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)')
          .run(newId, product.name, 'INITIAL', product.quantity, 0, product.quantity, 'إضافة منتج جديد', `PROD-${newId}`, userId, this.getUserName(userId), now);
        this.log(userId, 'ADD_PRODUCT', `${product.name} (${barcode})`);
        return { ...product, id: newId, createdAt: now };
      } else {
        const prev = this.db.prepare('SELECT quantity FROM products WHERE id = ?').get(product.id) as { quantity: number } | undefined;
        this.db.prepare(`
          UPDATE products SET name=?, nameEn=?, sku=?, barcode=?, categoryId=?, brand=?, purchasePrice=?, sellingPrice=?, quantity=?, minStock=?, expirationDate=?, description=?, imageUri=?, isArchived=? WHERE id=?
        `).run(product.name, product.nameEn, product.sku, barcode, product.categoryId, product.brand, product.purchasePrice, product.sellingPrice, product.quantity, product.minStock, product.expirationDate, product.description, product.imageUri, product.isArchived ? 1 : 0, product.id);
        if (prev && prev.quantity !== product.quantity) {
          this.db.prepare('INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)')
            .run(product.id, product.name, 'ADJUSTMENT', product.quantity - prev.quantity, prev.quantity, product.quantity, 'تعديل من بطاقة المنتج', `EDIT-${product.id}`, userId, this.getUserName(userId), now);
        }
        this.log(userId, 'UPDATE_PRODUCT', product.name);
        return { ...product, id: product.id, createdAt: now };
      }
    });
    return tx();
  }

  public adjustStock(productId: number, newQty: number, reason: string, userId: number): void {
    this.db.transaction(() => {
      const p = this.db.prepare('SELECT id, name, quantity FROM products WHERE id = ?').get(productId) as { id: number; name: string; quantity: number } | undefined;
      if (!p) throw new Error('المنتج غير موجود');
      this.db.prepare('UPDATE products SET quantity = ? WHERE id = ?').run(newQty, productId);
      this.db.prepare('INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)')
        .run(p.id, p.name, 'ADJUSTMENT', newQty - p.quantity, p.quantity, newQty, reason, `ADJ-${Date.now() % 100000}`, userId, this.getUserName(userId), Date.now());
      this.log(userId, 'STOCK_ADJUSTMENT', `${p.name}: ${p.quantity} -> ${newQty}`);
    })();
  }

  public completeSale(payload: CheckoutPayload): SaleInvoice {
    return this.db.transaction(() => {
      if (payload.lines.length === 0) throw new Error('السلة فارغة');
      const settings = this.getSettings();
      const now = Date.now();
      const invNum = `INV-${String(now).slice(-8)}`;
      let subtotal = 0;

      const resolved = payload.lines.map((ln) => {
        const p = this.db.prepare('SELECT * FROM products WHERE id = ?').get(ln.productId) as Record<string, unknown> | undefined;
        if (!p) throw new Error('المنتج غير موجود');
        const qtyAvail = Number(p.quantity);
        if (!settings.allowNegativeStock && qtyAvail < ln.quantity) {
          throw new Error(`المخزون غير كافٍ: ${String(p.name)}`);
        }
        const unitPrice = Number(p.sellingPrice);
        const lineTotal = Math.max(0, unitPrice * ln.quantity - ln.lineDiscount);
        subtotal += lineTotal;
        return { p, ln, lineTotal };
      });

      const totalAmount = Math.max(0, subtotal - payload.invoiceDiscount);
      const rawCash = payload.paymentMethod === 'CASH' || payload.paymentMethod === 'MIXED' ? Math.max(0, payload.cashAmount) : 0;
      const rawBank = payload.paymentMethod === 'BANK_TRANSFER' || payload.paymentMethod === 'MIXED' ? Math.max(0, payload.bankAmount) : 0;
      const tendered = rawCash + rawBank;

      if (!payload.isCreditSale && tendered < totalAmount - 0.01) {
        throw new Error('المبلغ المدفوع أقل من إجمالي الفاتورة');
      }
      const changeGiven = rawCash > 0 && tendered > totalAmount ? Math.min(rawCash, tendered - totalAmount) : 0;
      const netCash = Math.max(0, rawCash - changeGiven);
      const paidAmount = Math.min(totalAmount, netCash + rawBank);
      const remainingBalance = Math.max(0, totalAmount - paidAmount);
      if (remainingBalance > 0.01 && !payload.customerId) {
        throw new Error('البيع الآجل يتطلب اختيار عميل');
      }

      const cust = payload.customerId ? (this.db.prepare('SELECT * FROM customers WHERE id = ?').get(payload.customerId) as Record<string, unknown> | undefined) : undefined;
      const customerName = cust ? String(cust.name) : 'عميل نقدي';
      const cashierName = this.getUserName(payload.cashierId);
      const finalMethod = payload.isCreditSale && paidAmount === 0 ? 'CREDIT' : payload.paymentMethod;

      const res = this.db.prepare(`
        INSERT INTO sale_invoices (invoiceNumber, customerId, customerName, cashierId, cashierName, subtotal, discount, totalAmount, paidAmount, remainingBalance, cashAmount, bankAmount, changeGiven, paymentMethod, isCreditSale, status, notes, isDemo, createdAt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, 0, ?)
      `).run(invNum, payload.customerId, customerName, payload.cashierId, cashierName, subtotal, payload.invoiceDiscount, totalAmount, paidAmount, remainingBalance, netCash, rawBank, changeGiven, finalMethod, payload.isCreditSale || remainingBalance > 0 ? 1 : 0, payload.notes, now);
      const invoiceId = Number(res.lastInsertRowid);

      const insItem = this.db.prepare('INSERT INTO sale_items (invoiceId, productId, productName, sku, quantity, returnedQuantity, unitPrice, historicalCost, discount, lineTotal) VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?, ?)');
      const updProd = this.db.prepare('UPDATE products SET quantity = ? WHERE id = ?');
      const insMov = this.db.prepare('INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)');

      for (const { p, ln, lineTotal } of resolved) {
        const pid = Number(p.id);
        const oldQty = Number(p.quantity);
        const newQty = oldQty - ln.quantity;
        updProd.run(newQty, pid);
        insMov.run(pid, String(p.name), 'SALE', -ln.quantity, oldQty, newQty, `فاتورة ${invNum}`, invNum, payload.cashierId, cashierName, now);
        insItem.run(invoiceId, pid, String(p.name), String(p.sku), ln.quantity, Number(p.sellingPrice), Number(p.purchasePrice), ln.lineDiscount, lineTotal);
      }

      if (cust) {
        this.db.prepare('UPDATE customers SET totalPurchases = totalPurchases + ?, outstandingBalance = outstandingBalance + ? WHERE id = ?')
          .run(totalAmount, remainingBalance, Number(cust.id));
      }

      const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (openShift) {
        const newCashSales = Number(openShift.cashSales) + netCash;
        const newBank = Number(openShift.bankTransfers) + rawBank;
        const expected = Number(openShift.openingBalance) + newCashSales + Number(openShift.cashDeposits) - Number(openShift.cashExpenses) - Number(openShift.cashWithdrawals) - Number(openShift.cashRefunds);
        this.db.prepare('UPDATE cash_shifts SET cashSales = ?, bankTransfers = ?, expectedClosingBalance = ? WHERE id = ?')
          .run(newCashSales, newBank, expected, Number(openShift.id));
      }

      this.log(payload.cashierId, 'SALE_CHECKOUT', `${invNum}: ${totalAmount}`);
      return {
        id: invoiceId, invoiceNumber: invNum, customerId: payload.customerId, customerName,
        cashierId: payload.cashierId, cashierName, subtotal, discount: payload.invoiceDiscount,
        totalAmount, paidAmount, remainingBalance, cashAmount: netCash, bankAmount: rawBank,
        changeGiven, paymentMethod: finalMethod, isCreditSale: payload.isCreditSale || remainingBalance > 0,
        status: 'COMPLETED' as const, notes: payload.notes, isDemo: false, createdAt: now
      };
    })();
  }

  public confirmPurchase(payload: PurchasePayload): PurchaseInvoice {
    return this.db.transaction(() => {
      const sup = this.db.prepare('SELECT * FROM suppliers WHERE id = ?').get(payload.supplierId) as Record<string, unknown> | undefined;
      if (!sup) throw new Error('المورد غير موجود');
      const now = Date.now();
      const total = payload.lines.reduce((s, l) => s + l.quantity * l.unitCost, 0);
      const remaining = Math.max(0, total - payload.paidAmount);
      const userName = this.getUserName(payload.userId);
      const res = this.db.prepare(`
        INSERT INTO purchase_invoices (invoiceNumber, supplierId, supplierName, totalAmount, paidAmount, remainingBalance, notes, userId, userName, isDemo, createdAt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)
      `).run(payload.invoiceNumber, payload.supplierId, String(sup.name), total, payload.paidAmount, remaining, payload.notes, payload.userId, userName, now);
      const purchaseId = Number(res.lastInsertRowid);

      for (const ln of payload.lines) {
        const p = this.db.prepare('SELECT * FROM products WHERE id = ?').get(ln.productId) as Record<string, unknown>;
        const oldQty = Number(p.quantity);
        const newQty = oldQty + ln.quantity;
        this.db.prepare('UPDATE products SET quantity = ?, purchasePrice = ? WHERE id = ?').run(newQty, ln.unitCost, ln.productId);
        this.db.prepare('INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)')
          .run(ln.productId, String(p.name), 'PURCHASE', ln.quantity, oldQty, newQty, `شراء ${payload.invoiceNumber}`, payload.invoiceNumber, payload.userId, userName, now);
        this.db.prepare('INSERT INTO purchase_items (purchaseId, productId, productName, quantity, unitCost, lineTotal) VALUES (?, ?, ?, ?, ?, ?)')
          .run(purchaseId, ln.productId, String(p.name), ln.quantity, ln.unitCost, ln.quantity * ln.unitCost);
      }

      this.db.prepare('UPDATE suppliers SET totalSupplied = totalSupplied + ?, balanceDue = balanceDue + ? WHERE id = ?')
        .run(total, remaining, payload.supplierId);
      this.log(payload.userId, 'PURCHASE', `${payload.invoiceNumber}: ${total}`);
      return {
        id: purchaseId, invoiceNumber: payload.invoiceNumber, supplierId: payload.supplierId, supplierName: String(sup.name),
        totalAmount: total, paidAmount: payload.paidAmount, remainingBalance: remaining, notes: payload.notes,
        userId: payload.userId, userName, isDemo: false, createdAt: now
      };
    })();
  }

  public processReturn(payload: ReturnPayload): ReturnRecord {
    return this.db.transaction(() => {
      const inv = this.db.prepare('SELECT * FROM sale_invoices WHERE id = ?').get(payload.invoiceId) as Record<string, unknown> | undefined;
      if (!inv) throw new Error('الفاتورة غير موجودة');
      const now = Date.now();
      const userName = this.getUserName(payload.userId);
      let totalRefund = 0;

      for (const ln of payload.lines.filter((x) => x.quantity > 0)) {
        const si = this.db.prepare('SELECT * FROM sale_items WHERE id = ?').get(ln.saleItemId) as Record<string, unknown> | undefined;
        if (!si) throw new Error('صنف الفاتورة غير موجود');
        const avail = Number(si.quantity) - Number(si.returnedQuantity);
        if (ln.quantity > avail) throw new Error('الكمية المرتجعة تتجاوز المتاح');
        const unitEff = Number(si.lineTotal) / Math.max(1, Number(si.quantity));
        totalRefund += unitEff * ln.quantity;
        this.db.prepare('UPDATE sale_items SET returnedQuantity = returnedQuantity + ? WHERE id = ?').run(ln.quantity, ln.saleItemId);
        if (payload.restockAccepted) {
          const p = this.db.prepare('SELECT id, name, quantity FROM products WHERE id = ?').get(Number(si.productId)) as { id: number; name: string; quantity: number };
          const newQty = p.quantity + ln.quantity;
          this.db.prepare('UPDATE products SET quantity = ? WHERE id = ?').run(newQty, p.id);
          this.db.prepare('INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)')
            .run(p.id, p.name, 'RETURN', ln.quantity, p.quantity, newQty, `مرتجع ${String(inv.invoiceNumber)}`, String(inv.invoiceNumber), payload.userId, userName, now);
        }
      }

      const items = this.db.prepare('SELECT quantity, returnedQuantity FROM sale_items WHERE invoiceId = ?').all(payload.invoiceId) as Array<{ quantity: number; returnedQuantity: number }>;
      const allRet = items.every((i) => i.returnedQuantity >= i.quantity);
      this.db.prepare('UPDATE sale_invoices SET status = ? WHERE id = ?').run(allRet ? 'RETURNED' : 'PARTIAL_RETURN', payload.invoiceId);

      const retNum = `RET-${String(now).slice(-7)}`;
      const res = this.db.prepare(`
        INSERT INTO return_records (returnNumber, originalInvoiceId, originalInvoiceNumber, customerId, customerName, refundMethod, totalRefund, reason, restockAccepted, exchangeProductId, exchangeProductName, exchangeDifference, userId, userName, isDemo, createdAt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, 0, ?, ?, 0, ?)
      `).run(retNum, payload.invoiceId, String(inv.invoiceNumber), inv.customerId, String(inv.customerName), payload.refundMethod, totalRefund, payload.reason, payload.restockAccepted ? 1 : 0, payload.exchangeProductId, payload.userId, userName, now);

      if (payload.refundMethod === 'CASH') {
        const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
        if (openShift) {
          const newRef = Number(openShift.cashRefunds) + totalRefund;
          const exp = Number(openShift.openingBalance) + Number(openShift.cashSales) + Number(openShift.cashDeposits) - Number(openShift.cashExpenses) - Number(openShift.cashWithdrawals) - newRef;
          this.db.prepare('UPDATE cash_shifts SET cashRefunds = ?, expectedClosingBalance = ? WHERE id = ?').run(newRef, exp, Number(openShift.id));
        }
      } else if (payload.refundMethod === 'STORE_CREDIT' && inv.customerId != null) {
        this.db.prepare('UPDATE customers SET storeCredit = storeCredit + ? WHERE id = ?').run(totalRefund, Number(inv.customerId));
      }

      this.log(payload.userId, 'RETURN', `${retNum}: ${totalRefund}`);
      return {
        id: Number(res.lastInsertRowid), returnNumber: retNum, originalInvoiceId: payload.invoiceId,
        originalInvoiceNumber: String(inv.invoiceNumber), customerId: inv.customerId == null ? null : Number(inv.customerId),
        customerName: String(inv.customerName), refundMethod: payload.refundMethod, totalRefund,
        reason: payload.reason, restockAccepted: payload.restockAccepted, exchangeProductId: payload.exchangeProductId,
        exchangeProductName: null, exchangeDifference: 0, userId: payload.userId, userName, isDemo: false, createdAt: now
      };
    })();
  }

  public addExpense(exp: Omit<Expense, 'id' | 'createdAt'>): Expense {
    return this.db.transaction(() => {
      const now = Date.now();
      const res = this.db.prepare('INSERT INTO expenses (category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)')
        .run(exp.category, exp.amount, exp.description, exp.paidFromCashDrawer ? 1 : 0, exp.expenseDate, exp.userId, exp.userName, now);
      if (exp.paidFromCashDrawer) {
        const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
        if (openShift) {
          const newExp = Number(openShift.cashExpenses) + exp.amount;
          const expected = Number(openShift.openingBalance) + Number(openShift.cashSales) + Number(openShift.cashDeposits) - newExp - Number(openShift.cashWithdrawals) - Number(openShift.cashRefunds);
          this.db.prepare('UPDATE cash_shifts SET cashExpenses = ?, expectedClosingBalance = ? WHERE id = ?').run(newExp, expected, Number(openShift.id));
        }
      }
      return { ...exp, id: Number(res.lastInsertRowid), createdAt: now };
    })();
  }

  public openCashShift(openingBalance: number, notes: string, userId: number): CashShift {
    const existing = this.db.prepare("SELECT id FROM cash_shifts WHERE status = 'OPEN'").get();
    if (existing) throw new Error('توجد وردية مفتوحة بالفعل');
    const now = Date.now();
    const userName = this.getUserName(userId);
    const res = this.db.prepare('INSERT INTO cash_shifts (openedByUserId, openedByName, openingBalance, expectedClosingBalance, status, notes, isDemo, openedAt) VALUES (?, ?, ?, ?, ?, ?, 0, ?)')
      .run(userId, userName, openingBalance, openingBalance, 'OPEN', notes, now);
    return {
      id: Number(res.lastInsertRowid), openedByUserId: userId, openedByName: userName, closedByUserId: null, closedByName: null,
      openingBalance, cashSales: 0, bankTransfers: 0, cashExpenses: 0, cashDeposits: 0, cashWithdrawals: 0, cashRefunds: 0,
      expectedClosingBalance: openingBalance, actualClosingBalance: null, difference: 0, status: 'OPEN', notes, isDemo: false, openedAt: now, closedAt: null
    };
  }

  public addCashMovement(type: CashMovementType, amount: number, reason: string, userId: number): void {
    this.db.transaction(() => {
      const sh = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (!sh) throw new Error('لا توجد وردية مفتوحة');
      const now = Date.now();
      this.db.prepare('INSERT INTO cash_movements (shiftId, type, amount, reason, userId, userName, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)')
        .run(Number(sh.id), type, amount, reason, userId, this.getUserName(userId), now);
      const dep = Number(sh.cashDeposits) + (type === 'DEPOSIT' ? amount : 0);
      const wdr = Number(sh.cashWithdrawals) + (type === 'WITHDRAWAL' ? amount : 0);
      const exp = Number(sh.openingBalance) + Number(sh.cashSales) + dep - Number(sh.cashExpenses) - wdr - Number(sh.cashRefunds);
      this.db.prepare('UPDATE cash_shifts SET cashDeposits = ?, cashWithdrawals = ?, expectedClosingBalance = ? WHERE id = ?').run(dep, wdr, exp, Number(sh.id));
    })();
  }

  public closeCashShift(actualBalance: number, notes: string, userId: number): CashShift {
    return this.db.transaction(() => {
      const sh = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (!sh) throw new Error('لا توجد وردية مفتوحة');
      const expected = Number(sh.openingBalance) + Number(sh.cashSales) + Number(sh.cashDeposits) - Number(sh.cashExpenses) - Number(sh.cashWithdrawals) - Number(sh.cashRefunds);
      const diff = actualBalance - expected;
      const now = Date.now();
      const closedName = this.getUserName(userId);
      this.db.prepare("UPDATE cash_shifts SET closedByUserId=?, closedByName=?, expectedClosingBalance=?, actualClosingBalance=?, difference=?, status='CLOSED', notes=?, closedAt=? WHERE id=?")
        .run(userId, closedName, expected, actualBalance, diff, notes || String(sh.notes), now, Number(sh.id));
      return {
        id: Number(sh.id), openedByUserId: Number(sh.openedByUserId), openedByName: String(sh.openedByName),
        closedByUserId: userId, closedByName: closedName, openingBalance: Number(sh.openingBalance),
        cashSales: Number(sh.cashSales), bankTransfers: Number(sh.bankTransfers), cashExpenses: Number(sh.cashExpenses),
        cashDeposits: Number(sh.cashDeposits), cashWithdrawals: Number(sh.cashWithdrawals), cashRefunds: Number(sh.cashRefunds),
        expectedClosingBalance: expected, actualClosingBalance: actualBalance, difference: diff, status: 'CLOSED' as const,
        notes: notes || String(sh.notes), isDemo: false, openedAt: Number(sh.openedAt), closedAt: now
      };
    })();
  }

  public toggleArchiveProduct(productId: number, userId: number): void {
    const row = this.db.prepare('SELECT id, name, isArchived FROM products WHERE id = ?').get(productId) as { id: number; name: string; isArchived: number } | undefined;
    if (!row) return;
    const next = row.isArchived ? 0 : 1;
    this.db.prepare('UPDATE products SET isArchived = ? WHERE id = ?').run(next, productId);
    this.log(userId, next ? 'ARCHIVE_PRODUCT' : 'RESTORE_PRODUCT', row.name);
  }

  public saveCategory(category: Omit<Category, 'id' | 'createdAt'> & { id?: number }): Category {
    const now = Date.now();
    if (!category.id) {
      const res = this.db.prepare('INSERT INTO categories (nameAr, nameEn, iconKey, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?)')
        .run(category.nameAr, category.nameEn, category.iconKey, category.isArchived ? 1 : 0, category.isDemo ? 1 : 0, now);
      return { ...category, id: Number(res.lastInsertRowid), createdAt: now };
    }
    this.db.prepare('UPDATE categories SET nameAr=?, nameEn=?, iconKey=?, isArchived=? WHERE id=?')
      .run(category.nameAr, category.nameEn, category.iconKey, category.isArchived ? 1 : 0, category.id);
    return { ...category, id: category.id, createdAt: now };
  }

  public toggleArchiveCategory(categoryId: number): void {
    const row = this.db.prepare('SELECT isArchived FROM categories WHERE id = ?').get(categoryId) as { isArchived: number } | undefined;
    if (!row) return;
    this.db.prepare('UPDATE categories SET isArchived = ? WHERE id = ?').run(row.isArchived ? 0 : 1, categoryId);
  }

  public saveSupplier(supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }): Supplier {
    const now = Date.now();
    if (!supplier.id) {
      const res = this.db.prepare('INSERT INTO suppliers (name, phone, address, notes, totalSupplied, balanceDue, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?)')
        .run(supplier.name, supplier.phone, supplier.address, supplier.notes, supplier.totalSupplied, supplier.balanceDue, supplier.isDemo ? 1 : 0, now);
      return { ...supplier, id: Number(res.lastInsertRowid), createdAt: now };
    }
    this.db.prepare('UPDATE suppliers SET name=?, phone=?, address=?, notes=?, totalSupplied=?, balanceDue=? WHERE id=?')
      .run(supplier.name, supplier.phone, supplier.address, supplier.notes, supplier.totalSupplied, supplier.balanceDue, supplier.id);
    return { ...supplier, id: supplier.id, createdAt: now };
  }

  public saveCustomer(customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }): Customer {
    const now = Date.now();
    if (!customer.id) {
      const res = this.db.prepare('INSERT INTO customers (name, phone, address, totalPurchases, outstandingBalance, storeCredit, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?)')
        .run(customer.name, customer.phone, customer.address, customer.totalPurchases, customer.outstandingBalance, customer.storeCredit, customer.isDemo ? 1 : 0, now);
      return { ...customer, id: Number(res.lastInsertRowid), createdAt: now };
    }
    this.db.prepare('UPDATE customers SET name=?, phone=?, address=?, totalPurchases=?, outstandingBalance=?, storeCredit=? WHERE id=?')
      .run(customer.name, customer.phone, customer.address, customer.totalPurchases, customer.outstandingBalance, customer.storeCredit, customer.id);
    return { ...customer, id: customer.id, createdAt: now };
  }

  public settleCustomerBalance(customerId: number, amount: number, userId: number): void {
    this.db.transaction(() => {
      const c = this.db.prepare('SELECT id, name, outstandingBalance FROM customers WHERE id = ?').get(customerId) as { id: number; name: string; outstandingBalance: number } | undefined;
      if (!c) throw new Error('العميل غير موجود');
      const nextBal = Math.max(0, c.outstandingBalance - amount);
      this.db.prepare('UPDATE customers SET outstandingBalance = ? WHERE id = ?').run(nextBal, customerId);
      const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (openShift) {
        const dep = Number(openShift.cashDeposits) + amount;
        const exp = Number(openShift.openingBalance) + Number(openShift.cashSales) + dep - Number(openShift.cashExpenses) - Number(openShift.cashWithdrawals) - Number(openShift.cashRefunds);
        this.db.prepare('UPDATE cash_shifts SET cashDeposits = ?, expectedClosingBalance = ? WHERE id = ?').run(dep, exp, Number(openShift.id));
      }
      this.log(userId, 'SETTLE_CUSTOMER', `${c.name}: ${amount}`);
    })();
  }

  public saveUser(user: Omit<UserAccount, 'id' | 'createdAt' | 'passwordHash'> & { id?: number; plainPassword?: string }, actorId: number): UserAccount {
    const now = Date.now();
    const permsCsv = user.permissions.join(',');
    if (!user.id) {
      const pwHash = hashPassword(user.plainPassword && user.plainPassword.length > 0 ? user.plainPassword : '123456');
      const res = this.db.prepare('INSERT INTO users (username, fullName, passwordHash, role, permissionsCsv, isActive, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)')
        .run(user.username.trim(), user.fullName, pwHash, user.role, permsCsv, user.isActive ? 1 : 0, now);
      this.log(actorId, 'CREATE_USER', user.username);
      return {
        id: Number(res.lastInsertRowid),
        username: user.username.trim(),
        fullName: user.fullName,
        passwordHash: pwHash,
        role: user.role,
        permissions: user.permissions,
        isActive: user.isActive,
        createdAt: now
      };
    }
    const existing = this.db.prepare('SELECT passwordHash, createdAt FROM users WHERE id = ?').get(user.id) as { passwordHash: string; createdAt: number } | undefined;
    const pwHash = user.plainPassword && user.plainPassword.length > 0 ? hashPassword(user.plainPassword) : (existing?.passwordHash ?? hashPassword('123456'));
    this.db.prepare('UPDATE users SET username=?, fullName=?, passwordHash=?, role=?, permissionsCsv=?, isActive=? WHERE id=?')
      .run(user.username.trim(), user.fullName, pwHash, user.role, permsCsv, user.isActive ? 1 : 0, user.id);
    this.log(actorId, 'UPDATE_USER', user.username);
    return {
      id: user.id,
      username: user.username.trim(),
      fullName: user.fullName,
      passwordHash: pwHash,
      role: user.role,
      permissions: user.permissions,
      isActive: user.isActive,
      createdAt: existing?.createdAt ?? now
    };
  }

  public authenticateUser(username: string, password: string): UserAccount | null {
    const r = this.db.prepare('SELECT * FROM users WHERE username = ? AND isActive = 1').get(username.trim()) as Record<string, unknown> | undefined;
    if (!r) return null;
    if (!verifyPassword(password, String(r.passwordHash))) return null;
    return {
      id: Number(r.id), username: String(r.username), fullName: String(r.fullName), passwordHash: String(r.passwordHash),
      role: r.role as UserRole, permissions: String(r.permissionsCsv).split(',').filter(Boolean) as AppPermission[],
      isActive: Boolean(r.isActive), createdAt: Number(r.createdAt)
    };
  }

  public updateSettings(settings: StoreSettings, actorId: number): StoreSettings {
    this.db.prepare(`
      UPDATE store_settings SET storeNameAr=?, storeNameEn=?, address=?, phone=?, currencyCode=?, dateFormat=?, language=?, isDarkMode=?, printerFormat=?, receiptFooter=?, barcodePrefix=?, allowNegativeStock=?, autoBackupEnabled=?, demoModeEnabled=? WHERE id=1
    `).run(settings.storeNameAr, settings.storeNameEn, settings.address, settings.phone, settings.currencyCode, settings.dateFormat, settings.language, settings.isDarkMode ? 1 : 0, settings.printerFormat, settings.receiptFooter, settings.barcodePrefix, settings.allowNegativeStock ? 1 : 0, settings.autoBackupEnabled ? 1 : 0, settings.demoModeEnabled ? 1 : 0);
    this.log(actorId, 'UPDATE_SETTINGS', 'تحديث الإعدادات');
    return this.getSettings();
  }

  public exportBackupJson(): string {
    const snapshot = this.getSnapshot();
    const raw = JSON.stringify(snapshot);
    const checksum = crypto.createHash('sha256').update(raw).digest('hex');
    const out = JSON.stringify({ checksum, payload: snapshot }, null, 2);
    const autoFile = path.join(this.backupsDir, `ashri-backup-${Date.now()}.json`);
    fs.writeFileSync(autoFile, out, 'utf8');
    this.db.prepare('UPDATE store_settings SET lastBackupAt = ? WHERE id = 1').run(Date.now());
    return out;
  }

  public restoreBackupJson(json: string, actorId: number): AppSnapshot {
    const parsed = JSON.parse(json) as { checksum: string; payload: AppSnapshot };
    const actualChecksum = crypto.createHash('sha256').update(JSON.stringify(parsed.payload)).digest('hex');
    if (actualChecksum !== parsed.checksum) throw new Error('فشل التحقق من سلامة النسخة الاحتياطية');
    const p = parsed.payload;
    this.db.transaction(() => {
      this.db.exec('DELETE FROM products; DELETE FROM categories; DELETE FROM suppliers; DELETE FROM customers; DELETE FROM expenses;');
      for (const c of p.categories) {
        this.db.prepare('INSERT INTO categories (id, nameAr, nameEn, iconKey, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)').run(c.id, c.nameAr, c.nameEn, c.iconKey, c.isArchived ? 1 : 0, c.isDemo ? 1 : 0, c.createdAt);
      }
      for (const pr of p.products) {
        this.db.prepare('INSERT INTO products (id, name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, expirationDate, description, imageUri, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)')
          .run(pr.id, pr.name, pr.nameEn, pr.sku, pr.barcode, pr.categoryId, pr.brand, pr.purchasePrice, pr.sellingPrice, pr.quantity, pr.minStock, pr.expirationDate, pr.description, pr.imageUri, pr.isArchived ? 1 : 0, pr.isDemo ? 1 : 0, pr.createdAt);
      }
      for (const s of p.suppliers) {
        this.db.prepare('INSERT INTO suppliers (id, name, phone, address, notes, totalSupplied, balanceDue, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)').run(s.id, s.name, s.phone, s.address, s.notes, s.totalSupplied, s.balanceDue, s.isDemo ? 1 : 0, s.createdAt);
      }
      for (const cu of p.customers) {
        this.db.prepare('INSERT INTO customers (id, name, phone, address, totalPurchases, outstandingBalance, storeCredit, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)').run(cu.id, cu.name, cu.phone, cu.address, cu.totalPurchases, cu.outstandingBalance, cu.storeCredit, cu.isDemo ? 1 : 0, cu.createdAt);
      }
      for (const e of p.expenses) {
        this.db.prepare('INSERT INTO expenses (id, category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)').run(e.id, e.category, e.amount, e.description, e.paidFromCashDrawer ? 1 : 0, e.expenseDate, e.userId, e.userName, e.isDemo ? 1 : 0, e.createdAt);
      }
      this.log(actorId, 'RESTORE_BACKUP', `تمت الاستعادة (${p.products.length} منتج)`);
    })();
    return this.getSnapshot();
  }

  public clearDemoData(): AppSnapshot {
    this.db.transaction(() => {
      this.db.exec(`
        DELETE FROM sale_items WHERE invoiceId IN (SELECT id FROM sale_invoices WHERE isDemo = 1);
        DELETE FROM sale_invoices WHERE isDemo = 1;
        DELETE FROM purchase_items WHERE purchaseId IN (SELECT id FROM purchase_invoices WHERE isDemo = 1);
        DELETE FROM purchase_invoices WHERE isDemo = 1;
        DELETE FROM return_records WHERE isDemo = 1;
        DELETE FROM stock_movements WHERE isDemo = 1;
        DELETE FROM products WHERE isDemo = 1;
        DELETE FROM suppliers WHERE isDemo = 1;
        DELETE FROM customers WHERE isDemo = 1;
        DELETE FROM expenses WHERE isDemo = 1;
        DELETE FROM cash_shifts WHERE isDemo = 1;
        UPDATE store_settings SET demoModeEnabled = 0 WHERE id = 1;
      `);
    })();
    return this.getSnapshot();
  }

  public resetDemoData(): AppSnapshot {
    this.clearDemoData();
    this.seedDemoData();
    this.db.prepare('UPDATE store_settings SET demoModeEnabled = 1 WHERE id = 1').run();
    return this.getSnapshot();
  }

  private seedDemoData(): void {
    const now = Date.now();
    const DAY = 86_400_000;
    const cats = this.db.prepare('SELECT id, nameAr FROM categories').all() as Array<{ id: number; nameAr: string }>;
    const catId = (name: string) => cats.find((c) => c.nameAr === name)?.id ?? cats[0]?.id ?? 1;

    const samples: Array<[string, string, string, string, string, string, number, number, number, number]> = [
      ['سيروم فيتامين سي للوجه 30مل', 'Vitamin C Glow Serum', 'ASH-SKN-001', '6221001000011', 'العناية بالبشرة', 'La Roche Beauty', 18500, 27000, 24, 6],
      ['كريم حمض الهيالورونيك المرطب', 'Hyaluronic Cream', 'ASH-SKN-002', '6221001000028', 'العناية بالبشرة', 'CeraGlow', 14000, 21500, 18, 5],
      ['واقي شمس شفاف SPF 50+', 'Sunscreen SPF50+', 'ASH-SKN-003', '6221001000035', 'العناية بالبشرة', 'SunVelvet', 16000, 24000, 3, 8],
      ['شامبو الأرغان المغربي', 'Moroccan Argan Shampoo', 'ASH-HAR-001', '6221002000018', 'العناية بالشعر', 'Argan Royal', 13500, 20000, 22, 6],
      ['أحمر شفاه مخملي - برغندي', 'Velvet Matte Lipstick', 'ASH-COS-001', '6221003000015', 'مستحضرات التجميل', 'Ashri Velvet', 8500, 14000, 30, 8],
      ['عطر عود الورد الفاخر 100مل', 'Rose Oud EDP 100ml', 'ASH-PRF-001', '6221004000012', 'العطور', 'Ashri Privé', 38000, 58000, 14, 4],
      ['عطر مسك الحرير 50مل', 'Silk Musk Parfum', 'ASH-PRF-002', '6221004000029', 'العطور', 'Aurelia Paris', 29000, 44000, 11, 4],
      ['لوشن الجسم بزبدة الكاكاو', 'Golden Cocoa Lotion', 'ASH-LOT-001', '6221005000019', 'لوشن وكريمات الجسم', 'Silky Body', 10500, 16500, 21, 6],
      ['غسول الوجه بالبابونج', 'Chamomile Cleanser', 'ASH-SOP-001', '6221006000016', 'الصابون والغسول', 'CeraGlow', 9500, 15000, 18, 6],
      ['مزيل مكياج بماء الورد', 'Micellar Rose Water', 'ASH-DLY-001', '6221007000013', 'منتجات العناية اليومية', 'Garnier Rose', 7800, 12500, 22, 6],
      ['طقم فرش مكياج ذهبي 10 قطع', 'Gold Brush Set 10pc', 'ASH-ACC-001', '6221008000010', 'إكسسوارات التجميل', 'Ashri Studio', 15000, 24000, 12, 4],
      ['صندوق هدايا أشري الفاخر', 'Ashri Luxury Gift Box', 'ASH-OTH-001', '6221009000017', 'منتجات أخرى', 'ASHRI BOUTIQUE', 3000, 6000, 25, 5]
    ];

    const insP = this.db.prepare('INSERT INTO products (name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, expirationDate, description, imageUri, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 1, ?)');
    const prodIds: number[] = [];
    for (const [n, en, sku, bc, cat, brand, cost, price, qty, min] of samples) {
      const r = insP.run(n, en, sku, bc, catId(cat), brand, cost, price, qty, min, now + 365 * DAY, '', '', now);
      prodIds.push(Number(r.lastInsertRowid));
    }

    this.db.prepare('INSERT INTO suppliers (name, phone, address, notes, totalSupplied, balanceDue, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, 1, ?)')
      .run('شركة النخبة للتجميل والعطور', '+249 91 555 1010', 'الخرطوم', 'مورد عطور', 420000, 45000, now);
    this.db.prepare('INSERT INTO customers (name, phone, address, totalPurchases, outstandingBalance, storeCredit, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, 0, 1, ?)')
      .run('ندى عبد الرحمن', '+249 91 200 1122', 'الرياض - الخرطوم', 148000, 0, now);
    this.db.prepare('INSERT INTO expenses (category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, 1, ?, 1, ?, 1, ?)')
      .run('MAINTENANCE', 4500, 'مستلزمات تغليف للمعرض', now, 'أمل الهادي', now);
    this.db.prepare("INSERT INTO cash_shifts (openedByUserId, openedByName, openingBalance, cashSales, bankTransfers, cashExpenses, expectedClosingBalance, status, notes, isDemo, openedAt) VALUES (1, 'أمل الهادي', 50000, 58000, 27000, 4500, 103500, 'OPEN', 'وردية تجريبية', 1, ?)")
      .run(now - 7200_000);
  }

  public getRawDb(): Database.Database {
    return this.db;
  }
}
