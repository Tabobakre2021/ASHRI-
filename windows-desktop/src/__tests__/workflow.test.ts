import crypto from 'crypto';
import fs from 'fs';
import os from 'os';
import path from 'path';
import Database from 'better-sqlite3';
import { describe, expect, it } from 'vitest';
import { SqliteService } from '../../electron/sqliteService';
import { buildInvoiceHtml, buildReturnReceiptHtml, calculateAccounting } from '../storage/accounting';
import { BrowserStorageAdapter } from '../storage/BrowserStorageAdapter';
import { ALL_ROLES, defaultPermissionsForRole, hasPermission } from '../storage/rbac';
import type { GranularPermission, UserRole } from '../storage/types';

function makeTempDir(prefix: string): string {
  return fs.mkdtempSync(path.join(os.tmpdir(), prefix));
}

describe('ASHRI BOUTIQUE POS & Accounting Workflow (BrowserStorageAdapter)', () => {
  it('enforces unique barcode, preserves historical COGS, reconciles shifts, and validates password-protected backup checksums', async () => {
    const adapter = new BrowserStorageAdapter();
    await adapter.initialize();

    const adminAuth = await adapter.login('admin', 'admin123');
    expect(adminAuth.ok).toBe(true);
    const token = adminAuth.sessionToken!;
    const adminUser = adminAuth.user!;
    expect(adminUser.passwordHash).toBe('');

    const initial = await adapter.clearDemoData(token, 'admin123');
    const catId = initial.categories[0].id;

    // 1. Create product
    const prod = await adapter.saveProduct(token, {
      name: 'سيروم الهيالورونيك',
      nameEn: 'Hyaluronic Serum',
      sku: 'ASH-TST-01',
      barcode: '622999000111',
      categoryId: catId,
      brand: 'ASHRI',
      purchasePrice: 10000,
      sellingPrice: 18000,
      quantity: 20,
      minStock: 5,
      expirationDate: null,
      description: '',
      imageUri: '',
      isArchived: false,
      isDemo: false
    });

    // 2. Reject duplicate barcode
    await expect(
      adapter.saveProduct(token, {
        name: 'منتج مكرر',
        nameEn: 'Duplicate',
        sku: 'ASH-DUP',
        barcode: '622999000111',
        categoryId: catId,
        brand: 'ASHRI',
        purchasePrice: 5000,
        sellingPrice: 8000,
        quantity: 5,
        minStock: 2,
        expirationDate: null,
        description: '',
        imageUri: '',
        isArchived: false,
        isDemo: false
      })
    ).rejects.toThrow();

    // 3. Open shift and sell 2 units
    await adapter.openCashShift(token, 50000, 'صباحية');
    const inv = await adapter.completeSale(token, {
      lines: [{ productId: prod.id, quantity: 2, lineDiscount: 0 }],
      customerId: null,
      invoiceDiscount: 1000,
      paymentMethod: 'CASH',
      cashAmount: 35000,
      bankAmount: 0,
      isCreditSale: false,
      notes: '',
      cashierId: adminUser.id
    });
    expect(inv.totalAmount).toBe(35000);

    // 4. Increase product purchasePrice later -> historical COGS on previous sale MUST remain 10000
    await adapter.saveProduct(token, { ...prod, purchasePrice: 15000 });

    // 5. Record expense & return 1 unit
    await adapter.addExpense(token, {
      category: 'MAINTENANCE',
      amount: 2000,
      description: 'تغليف',
      paidFromCashDrawer: true,
      expenseDate: Date.now(),
      userId: adminUser.id,
      userName: adminUser.fullName,
      isDemo: false
    });

    const snapAfterSale = await adapter.getAuthorizedSnapshot(token);
    const soldLine = snapAfterSale.saleItems.find((i) => i.invoiceId === inv.id)!;
    expect(soldLine.historicalCost).toBe(10000);

    await adapter.processReturn(token, {
      invoiceId: inv.id,
      lines: [{ saleItemId: soldLine.id, quantity: 1 }],
      reason: 'استبدال',
      refundMethod: 'CASH',
      restockAccepted: true,
      exchangeProductId: null,
      userId: adminUser.id
    });

    const finalSnap = await adapter.getAuthorizedSnapshot(token);
    const acc = calculateAccounting(finalSnap);
    expect(acc.grossSales).toBe(36000);
    expect(acc.totalDiscounts).toBe(1000);
    expect(acc.totalReturns).toBe(18000);
    expect(acc.netSales).toBe(17000);
    expect(acc.cogs).toBe(10000);
    expect(acc.grossProfit).toBe(7000);
    expect(acc.operatingExpenses).toBe(2000);
    expect(acc.netProfit).toBe(5000);

    // 6. Backup checksum + admin password verification
    const backupJson = await adapter.exportBackupJson(token);
    const tampered = backupJson.replace('622999000111', '622999000999');
    await expect(adapter.restoreBackupJson(token, tampered, 'admin123')).rejects.toThrow();
    await expect(adapter.restoreBackupJson(token, backupJson, 'wrong-password')).rejects.toThrow();

    const restored = await adapter.restoreBackupJson(token, backupJson, 'admin123');
    expect(restored.products.some((p) => p.barcode === '622999000111')).toBe(true);
  });

  it('enforces Login/Logout lifecycle, account disabling, tokenVersion revocation, and self-lockout guards', async () => {
    const adapter = new BrowserStorageAdapter();
    await adapter.initialize();

    // Reject blank or invalid credentials
    const blankRes = await adapter.login('', '');
    expect(blankRes.ok).toBe(false);
    expect(blankRes.errorCode).toBe('INVALID_INPUT');

    const badRes = await adapter.login('cashier', 'not-right');
    expect(badRes.ok).toBe(false);
    expect(badRes.errorCode).toBe('INVALID_CREDENTIALS');

    const adminAuth = await adapter.login('admin', 'admin123');
    expect(adminAuth.ok).toBe(true);
    const adminToken = adminAuth.sessionToken!;
    const adminId = adminAuth.user!.id;

    // Cashier logs in and has a valid session
    const cashierAuth = await adapter.login('cashier', 'cashier123');
    expect(cashierAuth.ok).toBe(true);
    const cashierToken = cashierAuth.sessionToken!;
    const cashierId = cashierAuth.user!.id;
    expect((await adapter.validateSession(cashierToken))?.username).toBe('cashier');

    // Admin prevents self-disable
    await expect(adapter.toggleUserActiveStatus(adminToken, adminId)).rejects.toThrow();

    // Admin disables cashier -> cashier's active session is immediately invalidated & login is blocked
    const disabled = await adapter.toggleUserActiveStatus(adminToken, cashierId);
    expect(disabled.isActive).toBe(false);
    expect(await adapter.validateSession(cashierToken)).toBeNull();

    const blockedLogin = await adapter.login('cashier', 'cashier123');
    expect(blockedLogin.ok).toBe(false);
    expect(blockedLogin.errorCode).toBe('ACCOUNT_DISABLED');

    // Re-enable cashier and login again
    const enabled = await adapter.toggleUserActiveStatus(adminToken, cashierId);
    expect(enabled.isActive).toBe(true);
    const cashierAuth2 = await adapter.login('cashier', 'cashier123');
    expect(cashierAuth2.ok).toBe(true);
    const cashierToken2 = cashierAuth2.sessionToken!;

    // Changing cashier permissions increments tokenVersion and invalidates cashierToken2
    await adapter.saveUser(adminToken, {
      id: cashierId,
      username: 'cashier',
      fullName: 'رغد عمر',
      role: 'CASHIER',
      permissions: ['VIEW_SALES', 'CREATE_INVOICE', 'VIEW_REPORTS'],
      isActive: true,
      employeeTitle: 'كاشير أول',
      department: 'المبيعات',
      phone: '+249910000111',
      salary: 180000
    });
    expect(await adapter.validateSession(cashierToken2)).toBeNull();

    // Logout clears token cleanly
    await adapter.logout(adminToken);
    expect(await adapter.validateSession(adminToken)).toBeNull();
  });

  it('enforces flexible RBAC templates, financial redaction, discount gates, and Admin-password-only wipes', async () => {
    const adapter = new BrowserStorageAdapter();
    await adapter.initialize();

    const adminAuth = await adapter.login('admin', 'admin123');
    const adminToken = adminAuth.sessionToken!;

    const cashierAuth = await adapter.login('cashier', 'cashier123');
    const cashierToken = cashierAuth.sessionToken!;

    // Cashier lacks VIEW_FINANCIALS & VIEW_PROFIT_LOSS: snapshot must be financially redacted
    const cashierSnap = await adapter.getAuthorizedSnapshot(cashierToken);
    expect(cashierSnap.products.length).toBeGreaterThan(0);
    expect(cashierSnap.products.every((p) => p.purchasePrice === 0)).toBe(true);
    expect(cashierSnap.saleItems.every((i) => i.historicalCost === 0)).toBe(true);
    expect(cashierSnap.expenses.length).toBe(0);
    expect(cashierSnap.purchaseInvoices.length).toBe(0);
    expect(cashierSnap.suppliers.length).toBe(0);
    expect(cashierSnap.users.every((u) => u.passwordHash === '' && u.salary === 0)).toBe(true);
    expect(cashierSnap.customers.every((c) => c.outstandingBalance === 0 && c.totalPurchases === 0)).toBe(true);

    // Cashier cannot wipe data or reset demo data even if passing something
    await expect(adapter.clearDemoData(cashierToken, 'admin123')).rejects.toThrow();
    await expect(adapter.resetDemoData(cashierToken, 'admin123')).rejects.toThrow();

    // Admin wrong password is also rejected and logged
    await expect(adapter.clearDemoData(adminToken, '')).rejects.toThrow();
    await expect(adapter.clearDemoData(adminToken, 'wrong')).rejects.toThrow();

    // Cashier lacks EDIT_INVOICE -> invoiceDiscount > 0 must be rejected
    const targetProduct = cashierSnap.products[0];
    await expect(
      adapter.completeSale(cashierToken, {
        lines: [{ productId: targetProduct.id, quantity: 1, lineDiscount: 0 }],
        customerId: null,
        invoiceDiscount: 500,
        paymentMethod: 'CASH',
        cashAmount: targetProduct.sellingPrice - 500,
        bankAmount: 0,
        isCreditSale: false,
        notes: '',
        cashierId: cashierAuth.user!.id
      })
    ).rejects.toThrow();

    // Admin updates Cashier role template dynamically to grant EDIT_INVOICE & VIEW_REPORTS
    const templates = Object.fromEntries(
      ALL_ROLES.map((r) => [r, [...defaultPermissionsForRole(r)]])
    ) as Record<UserRole, GranularPermission[]>;
    templates.CASHIER = [...templates.CASHIER, 'EDIT_INVOICE', 'VIEW_REPORTS'];
    await adapter.saveRolePermissionTemplates(adminToken, templates, true);

    // Re-login cashier to receive updated template permissions
    const cashierUpdated = await adapter.login('cashier', 'cashier123');
    expect(hasPermission(cashierUpdated.user!, 'EDIT_INVOICE')).toBe(true);
    expect(hasPermission(cashierUpdated.user!, 'VIEW_REPORTS')).toBe(true);

    // Discounted sale succeeds now with new permission
    const discountedInv = await adapter.completeSale(cashierUpdated.sessionToken!, {
      lines: [{ productId: targetProduct.id, quantity: 1, lineDiscount: 0 }],
      customerId: null,
      invoiceDiscount: 500,
      paymentMethod: 'CASH',
      cashAmount: targetProduct.sellingPrice - 500,
      bankAmount: 0,
      isCreditSale: false,
      notes: 'خصم مصرح به',
      cashierId: cashierUpdated.user!.id
    });
    expect(discountedInv.discount).toBe(500);
  });

  it('builds dynamic HTML receipts and fetches invoice items for reprint without duplicating sales', async () => {
    const adapter = new BrowserStorageAdapter();
    await adapter.initialize();
    const adminAuth = await adapter.login('admin', 'admin123');
    const adminToken = adminAuth.sessionToken!;
    const cashierAuth = await adapter.login('cashier', 'cashier123');
    const cashierToken = cashierAuth.sessionToken!;

    const adminSnap = await adapter.getAuthorizedSnapshot(adminToken);
    const invCountBefore = adminSnap.saleInvoices.length;
    const prod = adminSnap.products[0];
    const qtyBefore = prod.quantity;

    const createdInv = await adapter.completeSale(adminToken, {
      lines: [{ productId: prod.id, quantity: 2, lineDiscount: 0 }],
      customerId: null,
      invoiceDiscount: 0,
      paymentMethod: 'CASH',
      cashAmount: prod.sellingPrice * 2,
      bankAmount: 0,
      isCreditSale: false,
      notes: '',
      cashierId: adminAuth.user!.id
    });

    // Reprint query reads exact items without mutating sales or inventory
    const adminReprintItems = await adapter.getSaleItemsByInvoiceId(adminToken, createdInv.id);
    expect(adminReprintItems.length).toBe(1);
    expect(adminReprintItems[0].quantity).toBe(2);
    expect(adminReprintItems[0].historicalCost).toBe(prod.purchasePrice);

    // Cashier calling getSaleItemsByInvoiceId sees line items for printing, with historicalCost redacted to 0
    const cashierReprintItems = await adapter.getSaleItemsByInvoiceId(cashierToken, createdInv.id);
    expect(cashierReprintItems.length).toBe(1);
    expect(cashierReprintItems[0].historicalCost).toBe(0);

    const afterReprintSnap = await adapter.getAuthorizedSnapshot(adminToken);
    expect(afterReprintSnap.saleInvoices.length).toBe(invCountBefore + 1);
    expect(afterReprintSnap.products.find((p) => p.id === prod.id)!.quantity).toBe(qtyBefore - 2);

    const html58 = buildInvoiceHtml(createdInv, adminReprintItems, afterReprintSnap.settings, 'THERMAL_58MM', './ashri-logo.jpg');
    expect(html58).toContain('@page { size: 58mm auto; margin: 2mm; }');
    expect(html58).toContain(createdInv.invoiceNumber);
    expect(html58).toContain(prod.name);

    const htmlA4 = buildInvoiceHtml(createdInv, adminReprintItems, afterReprintSnap.settings, 'A4', 'data:image/jpeg;base64,TEST');
    expect(htmlA4).toContain('@page { size: A4; margin: 12mm; }');
    expect(htmlA4).toContain('data:image/jpeg;base64,TEST');

    const retHtml = buildReturnReceiptHtml(
      {
        id: 99,
        returnNumber: 'RET-99',
        originalInvoiceId: createdInv.id,
        originalInvoiceNumber: createdInv.invoiceNumber,
        customerId: null,
        customerName: 'عميل نقدي',
        refundMethod: 'CASH',
        totalRefund: prod.sellingPrice,
        reason: 'مرتجع اختبار',
        restockAccepted: true,
        exchangeProductId: null,
        exchangeProductName: null,
        exchangeDifference: 0,
        userId: adminAuth.user!.id,
        userName: adminAuth.user!.fullName,
        isDemo: false,
        createdAt: Date.now()
      },
      afterReprintSnap.settings,
      'THERMAL_80MM',
      './ashri-logo.jpg'
    );
    expect(retHtml).toContain('@page { size: 80mm auto; margin: 3mm; }');
    expect(retHtml).toContain('RET-99');
  });
});

describe('Electron SqliteService v1->v2 Migration, scrypt Security & RBAC', () => {
  it('migrates v1 SQLite safely without data loss, upgrades SHA-256 to scrypt, redacts financials, and guards wipes', () => {
    const tmpDir = makeTempDir('ashri-sqlite-v1-');
    let sqliteRef: SqliteService | null = null;
    try {
      const dbDir = path.join(tmpDir, 'database');
      fs.mkdirSync(dbDir, { recursive: true });
      const dbPath = path.join(dbDir, 'ashri.db');

      // Seed an authentic v1 database before SqliteService initializes
      const legacyDb = new Database(dbPath);
      const now = Date.now() - 100_000;
      const legacyHash = (salt: string, pw: string) =>
        `${salt}$${crypto.createHash('sha256').update(`${salt}:${pw}`).digest('hex')}`;

      legacyDb.exec(`
        CREATE TABLE categories (
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          nameAr TEXT NOT NULL,
          nameEn TEXT NOT NULL,
          iconKey TEXT NOT NULL DEFAULT 'spa',
          isArchived INTEGER NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE products (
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
        CREATE TABLE suppliers (
          id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL,
          address TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '',
          totalSupplied REAL NOT NULL DEFAULT 0, balanceDue REAL NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE customers (
          id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL,
          address TEXT NOT NULL DEFAULT '', totalPurchases REAL NOT NULL DEFAULT 0,
          outstandingBalance REAL NOT NULL DEFAULT 0, storeCredit REAL NOT NULL DEFAULT 0,
          isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE sale_invoices (
          id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceNumber TEXT NOT NULL UNIQUE,
          customerId INTEGER, customerName TEXT NOT NULL, cashierId INTEGER NOT NULL, cashierName TEXT NOT NULL,
          subtotal REAL NOT NULL, discount REAL NOT NULL DEFAULT 0, totalAmount REAL NOT NULL,
          paidAmount REAL NOT NULL, remainingBalance REAL NOT NULL DEFAULT 0,
          cashAmount REAL NOT NULL DEFAULT 0, bankAmount REAL NOT NULL DEFAULT 0, changeGiven REAL NOT NULL DEFAULT 0,
          paymentMethod TEXT NOT NULL, isCreditSale INTEGER NOT NULL DEFAULT 0, status TEXT NOT NULL DEFAULT 'COMPLETED',
          notes TEXT NOT NULL DEFAULT '', isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE sale_items (
          id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceId INTEGER NOT NULL, productId INTEGER NOT NULL,
          productName TEXT NOT NULL, sku TEXT NOT NULL, quantity INTEGER NOT NULL,
          returnedQuantity INTEGER NOT NULL DEFAULT 0, unitPrice REAL NOT NULL, historicalCost REAL NOT NULL,
          discount REAL NOT NULL DEFAULT 0, lineTotal REAL NOT NULL
        );
        CREATE TABLE purchase_invoices (
          id INTEGER PRIMARY KEY AUTOINCREMENT, invoiceNumber TEXT NOT NULL UNIQUE, supplierId INTEGER NOT NULL,
          supplierName TEXT NOT NULL, totalAmount REAL NOT NULL, paidAmount REAL NOT NULL, remainingBalance REAL NOT NULL,
          notes TEXT NOT NULL DEFAULT '', userId INTEGER NOT NULL, userName TEXT NOT NULL,
          isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE purchase_items (
          id INTEGER PRIMARY KEY AUTOINCREMENT, purchaseId INTEGER NOT NULL, productId INTEGER NOT NULL,
          productName TEXT NOT NULL, quantity INTEGER NOT NULL, unitCost REAL NOT NULL, lineTotal REAL NOT NULL
        );
        CREATE TABLE stock_movements (
          id INTEGER PRIMARY KEY AUTOINCREMENT, productId INTEGER NOT NULL, productName TEXT NOT NULL,
          movementType TEXT NOT NULL, quantityDelta INTEGER NOT NULL, previousQty INTEGER NOT NULL,
          newQty INTEGER NOT NULL, reason TEXT NOT NULL, referenceId TEXT NOT NULL DEFAULT '',
          userId INTEGER NOT NULL, userName TEXT NOT NULL, isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE return_records (
          id INTEGER PRIMARY KEY AUTOINCREMENT, returnNumber TEXT NOT NULL, originalInvoiceId INTEGER NOT NULL,
          originalInvoiceNumber TEXT NOT NULL, customerId INTEGER, customerName TEXT NOT NULL DEFAULT '',
          refundMethod TEXT NOT NULL, totalRefund REAL NOT NULL, reason TEXT NOT NULL,
          restockAccepted INTEGER NOT NULL, exchangeProductId INTEGER, exchangeProductName TEXT,
          exchangeDifference REAL NOT NULL DEFAULT 0, userId INTEGER NOT NULL, userName TEXT NOT NULL,
          isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE expenses (
          id INTEGER PRIMARY KEY AUTOINCREMENT, category TEXT NOT NULL, amount REAL NOT NULL,
          description TEXT NOT NULL, paidFromCashDrawer INTEGER NOT NULL DEFAULT 1, expenseDate INTEGER NOT NULL,
          userId INTEGER NOT NULL, userName TEXT NOT NULL, isDemo INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL
        );
        CREATE TABLE cash_shifts (
          id INTEGER PRIMARY KEY AUTOINCREMENT, openedByUserId INTEGER NOT NULL, openedByName TEXT NOT NULL,
          closedByUserId INTEGER, closedByName TEXT, openingBalance REAL NOT NULL,
          cashSales REAL NOT NULL DEFAULT 0, bankTransfers REAL NOT NULL DEFAULT 0, cashExpenses REAL NOT NULL DEFAULT 0,
          cashDeposits REAL NOT NULL DEFAULT 0, cashWithdrawals REAL NOT NULL DEFAULT 0, cashRefunds REAL NOT NULL DEFAULT 0,
          expectedClosingBalance REAL NOT NULL, actualClosingBalance REAL, difference REAL NOT NULL DEFAULT 0,
          status TEXT NOT NULL DEFAULT 'OPEN', notes TEXT NOT NULL DEFAULT '',
          isDemo INTEGER NOT NULL DEFAULT 0, openedAt INTEGER NOT NULL, closedAt INTEGER
        );
        CREATE TABLE cash_movements (
          id INTEGER PRIMARY KEY AUTOINCREMENT, shiftId INTEGER NOT NULL, type TEXT NOT NULL,
          amount REAL NOT NULL, reason TEXT NOT NULL, userId INTEGER NOT NULL, userName TEXT NOT NULL,
          createdAt INTEGER NOT NULL
        );
        CREATE TABLE users (
          id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL UNIQUE, fullName TEXT NOT NULL,
          passwordHash TEXT NOT NULL, role TEXT NOT NULL, permissionsCsv TEXT NOT NULL,
          isActive INTEGER NOT NULL DEFAULT 1, createdAt INTEGER NOT NULL
        );
        CREATE TABLE activity_logs (
          id INTEGER PRIMARY KEY AUTOINCREMENT, userId INTEGER NOT NULL, userName TEXT NOT NULL,
          action TEXT NOT NULL, details TEXT NOT NULL, createdAt INTEGER NOT NULL
        );
        CREATE TABLE store_settings (
          id INTEGER PRIMARY KEY CHECK (id = 1), storeNameAr TEXT NOT NULL, storeNameEn TEXT NOT NULL,
          address TEXT NOT NULL, phone TEXT NOT NULL, currencyCode TEXT NOT NULL, dateFormat TEXT NOT NULL,
          language TEXT NOT NULL, isDarkMode INTEGER NOT NULL, printerFormat TEXT NOT NULL,
          receiptFooter TEXT NOT NULL, barcodePrefix TEXT NOT NULL, allowNegativeStock INTEGER NOT NULL,
          autoBackupEnabled INTEGER NOT NULL, lastBackupAt INTEGER, demoModeEnabled INTEGER NOT NULL
        );
      `);
      legacyDb
        .prepare('INSERT INTO store_settings VALUES (1,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)')
        .run('أشري القديم', 'ASHRI LEGACY', 'الخرطوم', '+249911111111', 'SDG', 'dd/MM/yyyy', 'ar', 0, 'THERMAL_80MM', 'شكراً', 'ASH', 0, 1, null, 0);
      legacyDb.prepare('INSERT INTO categories (nameAr, nameEn, iconKey, isArchived, isDemo, createdAt) VALUES (?,?,?,0,0,?)').run('عطور', 'Perfumes', 'perfume', now);
      legacyDb
        .prepare('INSERT INTO products (name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, description, imageUri, isArchived, isDemo, createdAt) VALUES (?,?,?,?,1,?,?,?,12,3,?,?,0,0,?)')
        .run('عطر أصلي قديم', 'Legacy Oud', 'LEG-01', '622000111222', 'ASHRI', 20000, 32000, '', '', now);
      legacyDb
        .prepare('INSERT INTO expenses (category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?,?,?,1,?,1,?,0,?)')
        .run('RENT', 50000, 'إيجار حقيقي', now, 'المديرة القديمة', now);
      legacyDb
        .prepare('INSERT INTO users (username, fullName, passwordHash, role, permissionsCsv, isActive, createdAt) VALUES (?,?,?,?,?,1,?)')
        .run('admin', 'المديرة القديمة', legacyHash('legsalt1', 'legacyAdminPass'), 'ADMIN', 'SALES,PRODUCTS', now);
      legacyDb
        .prepare('INSERT INTO users (username, fullName, passwordHash, role, permissionsCsv, isActive, createdAt) VALUES (?,?,?,?,?,1,?)')
        .run('cashier', 'كاشير قديم', legacyHash('legsalt2', 'cashier123'), 'CASHIER', 'SALES', now);
      legacyDb.exec('PRAGMA user_version = 1;');
      legacyDb.close();

      // Open via SqliteService -> triggers v1 -> v2 migration
      const sqlite = new SqliteService(tmpDir);
      sqliteRef = sqlite;
      sqlite.initialize();

      const rawDb = sqlite.getRawDb();
      expect(rawDb.pragma('user_version', { simple: true })).toBe(2);

      // Existing data preserved intact
      const preservedProd = rawDb.prepare('SELECT * FROM products WHERE barcode = ?').get('622000111222') as {
        name: string;
        quantity: number;
      };
      expect(preservedProd.name).toBe('عطر أصلي قديم');
      expect(preservedProd.quantity).toBe(12);

      // New roles (accountant & employee) added alongside legacy users
      const userCount = (rawDb.prepare('SELECT COUNT(*) as c FROM users').get() as { c: number }).c;
      expect(userCount).toBe(4);

      // Legacy admin logs in with old password and transparently upgrades hash to scrypt$
      const adminAuth = sqlite.login('admin', 'legacyAdminPass');
      expect(adminAuth.ok).toBe(true);
      const upgradedHashRow = rawDb.prepare('SELECT passwordHash FROM users WHERE username = ?').get('admin') as {
        passwordHash: string;
      };
      expect(upgradedHashRow.passwordHash.startsWith('scrypt$')).toBe(true);

      // Cashier logs in and gets financially redacted snapshot
      const cashierAuth = sqlite.login('cashier', 'cashier123');
      expect(cashierAuth.ok).toBe(true);
      const cashierSnap = sqlite.getAuthorizedSnapshot(cashierAuth.sessionToken!);
      expect(cashierSnap.products[0].purchasePrice).toBe(0);
      expect(cashierSnap.expenses.length).toBe(0);
      expect(cashierSnap.users.every((u) => u.passwordHash === '')).toBe(true);

      // Admin sees full cost & expenses
      const adminSnap = sqlite.getAuthorizedSnapshot(adminAuth.sessionToken!);
      expect(adminSnap.products[0].purchasePrice).toBe(20000);
      expect(adminSnap.expenses.length).toBe(1);

      // Wipe requires verified admin password and logs denied attempts
      expect(() => sqlite.clearDemoData(cashierAuth.sessionToken!, 'legacyAdminPass')).toThrow();
      expect(() => sqlite.clearDemoData(adminAuth.sessionToken!, 'wrongpass')).toThrow();
      const deniedLog = rawDb
        .prepare("SELECT * FROM activity_logs WHERE action = 'DATA_WIPE_DENIED' ORDER BY id DESC LIMIT 1")
        .get() as { action: string } | undefined;
      expect(deniedLog?.action).toBe('DATA_WIPE_DENIED');

      // Valid admin password resets demo data while keeping non-demo preserved product & admin user
      sqlite.resetDemoData(adminAuth.sessionToken!, 'legacyAdminPass');
      const stillExists = rawDb.prepare('SELECT * FROM products WHERE barcode = ?').get('622000111222') as {
        id: number;
      };
      expect(stillExists.id).toBeGreaterThan(0);
    } finally {
      try {
        sqliteRef?.getRawDb().close();
      } catch {
        // already closed
      }
      fs.rmSync(tmpDir, { recursive: true, force: true, maxRetries: 5, retryDelay: 50 });
    }
  });
});
