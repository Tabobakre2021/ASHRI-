import Database from 'better-sqlite3';
import crypto from 'crypto';
import fs from 'fs';
import path from 'path';
import {
  ALL_ROLES,
  ASSIGNABLE_PERMISSIONS,
  defaultPermissionsForRole,
  hasPermission,
  normalizePermissions,
  parseRolePermissionsTemplates,
  redactSnapshotForUser,
  sanitizeUserAccount,
  serializeRolePermissionsTemplates,
  validatePasswordStrength,
  validateUsername
} from './rbac';
import type {
  ActivityLog,
  AppPermission,
  AppSnapshot,
  AuthLoginResult,
  CashMovement,
  CashMovementType,
  CashShift,
  Category,
  CheckoutPayload,
  Customer,
  Expense,
  GranularPermission,
  Product,
  PurchaseInvoice,
  PurchasePayload,
  ReturnPayload,
  ReturnRecord,
  SaleInvoice,
  SaleItem,
  StockMovement,
  StoreSettings,
  Supplier,
  UserAccount,
  UserRole,
  UserSaveInput
} from './types';

const SESSION_TTL_MS = 12 * 60 * 60 * 1000;

interface ActiveSession {
  userId: number;
  tokenVersion: number;
  createdAt: number;
  expiresAt: number;
}

function hashPasswordScrypt(password: string): string {
  const saltHex = crypto.randomBytes(16).toString('hex');
  const derivedHex = crypto.scryptSync(password, saltHex, 64).toString('hex');
  return `scrypt$${saltHex}$${derivedHex}`;
}

function constantTimeHexEqual(aHex: string, bHex: string): boolean {
  try {
    const a = Buffer.from(aHex, 'hex');
    const b = Buffer.from(bHex, 'hex');
    if (a.length === 0 || a.length !== b.length) return false;
    return crypto.timingSafeEqual(a, b);
  } catch {
    return false;
  }
}

function verifyPassword(password: string, stored: string): { valid: boolean; needsRehash: boolean } {
  if (!stored) return { valid: false, needsRehash: false };
  const parts = stored.split('$');
  if (parts.length === 3 && parts[0] === 'scrypt') {
    const [, saltHex, expectedHex] = parts;
    if (!saltHex || !expectedHex) return { valid: false, needsRehash: false };
    const actualHex = crypto.scryptSync(password, saltHex, 64).toString('hex');
    return { valid: constantTimeHexEqual(actualHex, expectedHex), needsRehash: false };
  }
  if (parts.length === 2) {
    const [salt, expectedHex] = parts;
    if (!salt || !expectedHex) return { valid: false, needsRehash: false };
    const actualHex = crypto.createHash('sha256').update(`${salt}:${password}`).digest('hex');
    const valid = constantTimeHexEqual(actualHex, expectedHex);
    return { valid, needsRehash: valid };
  }
  return { valid: false, needsRehash: false };
}

export class SqliteService {
  private db: Database.Database;
  private dbPath: string;
  private backupsDir: string;
  private sessions = new Map<string, ActiveSession>();

  constructor(baseAppDir: string) {
    const dbDir = path.join(baseAppDir, 'database');
    this.backupsDir = path.join(baseAppDir, 'backups');
    for (const dir of [
      dbDir,
      this.backupsDir,
      path.join(baseAppDir, 'images'),
      path.join(baseAppDir, 'invoices'),
      path.join(baseAppDir, 'reports'),
      path.join(baseAppDir, 'logs')
    ]) {
      fs.mkdirSync(dir, { recursive: true });
    }
    this.dbPath = path.join(dbDir, 'ashri.db');
    this.db = new Database(this.dbPath);
    this.db.pragma('journal_mode = WAL');
    this.db.pragma('foreign_keys = ON');
    this.runMigrations();
  }

  private getTableColumns(tableName: string): Set<string> {
    const rows = this.db.prepare(`PRAGMA table_info(${tableName})`).all() as Array<{ name: string }>;
    return new Set(rows.map((r) => r.name));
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

    if (currentVersion < 2) {
      const userCols = this.getTableColumns('users');
      const addUserCol = (name: string, ddl: string) => {
        if (!userCols.has(name)) {
          this.db.exec(`ALTER TABLE users ADD COLUMN ${name} ${ddl}`);
        }
      };
      addUserCol('employeeTitle', "TEXT NOT NULL DEFAULT ''");
      addUserCol('department', "TEXT NOT NULL DEFAULT ''");
      addUserCol('phone', "TEXT NOT NULL DEFAULT ''");
      addUserCol('hireDate', 'INTEGER');
      addUserCol('salary', 'REAL NOT NULL DEFAULT 0');
      addUserCol('notes', "TEXT NOT NULL DEFAULT ''");
      addUserCol('tokenVersion', 'INTEGER NOT NULL DEFAULT 1');
      addUserCol('updatedAt', 'INTEGER NOT NULL DEFAULT 0');

      const settingsCols = this.getTableColumns('store_settings');
      if (!settingsCols.has('rolePermissionsJson')) {
        this.db.exec("ALTER TABLE store_settings ADD COLUMN rolePermissionsJson TEXT NOT NULL DEFAULT ''");
      }

      // Normalize existing user permissions & backfill updatedAt without deleting any row
      const existingUsers = this.db.prepare('SELECT id, role, permissionsCsv, createdAt, updatedAt FROM users').all() as Array<{
        id: number;
        role: string;
        permissionsCsv: string;
        createdAt: number;
        updatedAt: number;
      }>;
      const updUser = this.db.prepare('UPDATE users SET permissionsCsv = ?, updatedAt = ? WHERE id = ?');
      for (const u of existingUsers) {
        const normalized =
          u.role === 'ADMIN'
            ? [...ASSIGNABLE_PERMISSIONS]
            : normalizePermissions(String(u.permissionsCsv).split(','));
        const nextCsv =
          normalized.length > 0 ? normalized.join(',') : defaultPermissionsForRole((u.role as UserRole) || 'CASHIER').join(',');
        updUser.run(nextCsv, u.updatedAt || u.createdAt || Date.now(), u.id);
      }

      this.db.exec('PRAGMA user_version = 2;');
    }
  }

  private mapUserRow(r: Record<string, unknown>): UserAccount {
    const role = (ALL_ROLES.includes(r.role as UserRole) ? r.role : 'CASHIER') as UserRole;
    const rawPerms = String(r.permissionsCsv ?? '')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean) as AppPermission[];
    const perms = role === 'ADMIN' ? [...ASSIGNABLE_PERMISSIONS] : normalizePermissions(rawPerms);
    return {
      id: Number(r.id),
      username: String(r.username),
      fullName: String(r.fullName),
      passwordHash: String(r.passwordHash),
      role,
      permissions: perms,
      isActive: Boolean(r.isActive),
      employeeTitle: String(r.employeeTitle ?? ''),
      department: String(r.department ?? ''),
      phone: String(r.phone ?? ''),
      hireDate: r.hireDate == null ? null : Number(r.hireDate),
      salary: Number(r.salary ?? 0),
      notes: String(r.notes ?? ''),
      tokenVersion: Number(r.tokenVersion ?? 1),
      createdAt: Number(r.createdAt),
      updatedAt: Number(r.updatedAt ?? r.createdAt)
    };
  }

  private ensureDefaults(): void {
    const now = Date.now();
    const settingsRow = this.db.prepare('SELECT id FROM store_settings WHERE id = 1').get();
    if (!settingsRow) {
      this.db.prepare(`
        INSERT INTO store_settings (
          id, storeNameAr, storeNameEn, address, phone, currencyCode, dateFormat, language,
          isDarkMode, printerFormat, receiptFooter, barcodePrefix, allowNegativeStock,
          autoBackupEnabled, lastBackupAt, demoModeEnabled, rolePermissionsJson
        )
        VALUES (
          1, 'أشري بوتيك', 'ASHRI BOUTIQUE', 'الخرطوم - شارع المشتل، مجمع الياسمين التجاري',
          '+249 91 234 5678', 'SDG', 'dd/MM/yyyy', 'ar', 0, 'THERMAL_80MM',
          'شكراً لتسوقكم من أشري بوتيك - جمال في كل تفصيله', 'ASH', 0, 1, NULL, 1, ''
        )
      `).run();
    }

    const existingUsernames = new Set(
      (this.db.prepare('SELECT username FROM users').all() as Array<{ username: string }>).map((u) => u.username.toLowerCase())
    );
    const insertUser = this.db.prepare(`
      INSERT INTO users (
        username, fullName, passwordHash, role, permissionsCsv, isActive,
        employeeTitle, department, phone, hireDate, salary, notes, tokenVersion, createdAt, updatedAt
      ) VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?, ?, ?, ?, 1, ?, ?)
    `);

    const seedProfiles: Array<{
      username: string;
      fullName: string;
      pass: string;
      role: UserRole;
      title: string;
      dept: string;
      phone: string;
      salary: number;
    }> = [
      {
        username: 'admin',
        fullName: 'أمل الهادي',
        pass: 'admin123',
        role: 'ADMIN',
        title: 'المدير العام',
        dept: 'الإدارة العليا',
        phone: '+249 91 234 5678',
        salary: 450000
      },
      {
        username: 'manager',
        fullName: 'سارة مصطفى',
        pass: 'manager123',
        role: 'MANAGER',
        title: 'مشرفة المتجر',
        dept: 'إدارة المعرض',
        phone: '+249 91 555 2201',
        salary: 280000
      },
      {
        username: 'cashier',
        fullName: 'رغد عمر',
        pass: 'cashier123',
        role: 'CASHIER',
        title: 'أخصائية مبيعات وكاشير',
        dept: 'المبيعات',
        phone: '+249 91 555 2202',
        salary: 165000
      },
      {
        username: 'accountant',
        fullName: 'مها الفاضل',
        pass: 'accountant123',
        role: 'ACCOUNTANT',
        title: 'المحاسبة المالية',
        dept: 'الحسابات والمراجعة',
        phone: '+249 91 555 2203',
        salary: 240000
      },
      {
        username: 'employee',
        fullName: 'شهد بكري',
        pass: 'employee123',
        role: 'EMPLOYEE',
        title: 'منسقة مخزون ومستحضرات',
        dept: 'المخزون والتنسيق',
        phone: '+249 91 555 2204',
        salary: 140000
      }
    ];

    if (existingUsernames.size === 0) {
      for (const s of seedProfiles) {
        insertUser.run(
          s.username,
          s.fullName,
          hashPasswordScrypt(s.pass),
          s.role,
          defaultPermissionsForRole(s.role).join(','),
          s.title,
          s.dept,
          s.phone,
          now,
          s.salary,
          '',
          now,
          now
        );
      }
    } else {
      // On upgrade, add default accountant & employee if absent without overwriting existing users
      for (const s of seedProfiles.filter((x) => x.role === 'ACCOUNTANT' || x.role === 'EMPLOYEE')) {
        if (!existingUsernames.has(s.username)) {
          insertUser.run(
            s.username,
            s.fullName,
            hashPasswordScrypt(s.pass),
            s.role,
            defaultPermissionsForRole(s.role).join(','),
            s.title,
            s.dept,
            s.phone,
            now,
            s.salary,
            '',
            now,
            now
          );
        }
      }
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

  public initialize(): void {
    this.ensureDefaults();
    const prodCount = (this.db.prepare('SELECT COUNT(*) as c FROM products').get() as { c: number }).c;
    const settings = this.getSettings();
    if (prodCount === 0 && settings.demoModeEnabled) {
      this.seedDemoData();
    }
  }

  public login(username: string, password: string): AuthLoginResult {
    this.ensureDefaults();
    const cleanUser = username.trim();
    if (!cleanUser || !password) {
      return {
        ok: false,
        errorCode: 'INVALID_INPUT',
        errorMessage: 'يرجى إدخال اسم المستخدم وكلمة المرور / Please enter username and password'
      };
    }
    const row = this.db
      .prepare('SELECT * FROM users WHERE LOWER(username) = LOWER(?)')
      .get(cleanUser) as Record<string, unknown> | undefined;
    if (!row) {
      this.logSystem(0, cleanUser, 'LOGIN_FAILED', 'محاولة دخول باسم مستخدم غير موجود');
      return {
        ok: false,
        errorCode: 'INVALID_CREDENTIALS',
        errorMessage: 'اسم المستخدم أو كلمة المرور غير صحيحة / Invalid username or password'
      };
    }

    const user = this.mapUserRow(row);
    const check = verifyPassword(password, user.passwordHash);
    if (!check.valid) {
      this.log(user.id, 'LOGIN_FAILED', 'كلمة مرور غير صحيحة');
      return {
        ok: false,
        errorCode: 'INVALID_CREDENTIALS',
        errorMessage: 'اسم المستخدم أو كلمة المرور غير صحيحة / Invalid username or password'
      };
    }

    if (!user.isActive) {
      this.log(user.id, 'LOGIN_BLOCKED_DISABLED', 'تم رفض دخول حساب معطّل');
      return {
        ok: false,
        errorCode: 'ACCOUNT_DISABLED',
        errorMessage: 'تم تعطيل هذا الحساب. يرجى مراجعة المدير / Account is disabled'
      };
    }

    if (check.needsRehash) {
      const upgradedHash = hashPasswordScrypt(password);
      this.db.prepare('UPDATE users SET passwordHash = ?, updatedAt = ? WHERE id = ?').run(upgradedHash, Date.now(), user.id);
    }

    const token = crypto.randomBytes(32).toString('hex');
    const now = Date.now();
    this.sessions.set(token, {
      userId: user.id,
      tokenVersion: user.tokenVersion,
      createdAt: now,
      expiresAt: now + SESSION_TTL_MS
    });
    this.log(user.id, 'LOGIN_SUCCESS', `${user.username} (${user.role})`);
    return {
      ok: true,
      user: sanitizeUserAccount(user),
      sessionToken: token
    };
  }

  public validateSession(sessionToken: string): UserAccount | null {
    if (!sessionToken) return null;
    const sess = this.sessions.get(sessionToken);
    if (!sess) return null;
    if (Date.now() > sess.expiresAt) {
      this.sessions.delete(sessionToken);
      return null;
    }
    const row = this.db.prepare('SELECT * FROM users WHERE id = ?').get(sess.userId) as Record<string, unknown> | undefined;
    if (!row) {
      this.sessions.delete(sessionToken);
      return null;
    }
    const user = this.mapUserRow(row);
    if (!user.isActive || user.tokenVersion !== sess.tokenVersion) {
      this.sessions.delete(sessionToken);
      return null;
    }
    return sanitizeUserAccount(user);
  }

  public logout(sessionToken: string): void {
    if (!sessionToken) return;
    const sess = this.sessions.get(sessionToken);
    if (sess) {
      this.log(sess.userId, 'LOGOUT', 'تسجيل خروج المستخدم');
      this.sessions.delete(sessionToken);
    }
  }

  private requireActiveActor(sessionToken: string, requiredAny?: AppPermission[]): UserAccount {
    if (!sessionToken) {
      throw new Error('انتهت صلاحية الجلسة، يرجى تسجيل الدخول / Session expired, please sign in');
    }
    const sess = this.sessions.get(sessionToken);
    if (!sess || Date.now() > sess.expiresAt) {
      if (sess) this.sessions.delete(sessionToken);
      throw new Error('انتهت صلاحية الجلسة، يرجى تسجيل الدخول / Session expired, please sign in');
    }
    const row = this.db.prepare('SELECT * FROM users WHERE id = ?').get(sess.userId) as Record<string, unknown> | undefined;
    if (!row) {
      this.sessions.delete(sessionToken);
      throw new Error('الحساب غير موجود / Account not found');
    }
    const actor = this.mapUserRow(row);
    if (!actor.isActive) {
      this.sessions.delete(sessionToken);
      throw new Error('تم تعطيل حسابك / Account is disabled');
    }
    if (actor.tokenVersion !== sess.tokenVersion) {
      this.sessions.delete(sessionToken);
      throw new Error('تم تحديث صلاحيات الحساب، يرجى إعادة تسجيل الدخول / Session invalidated, sign in again');
    }
    if (requiredAny && requiredAny.length > 0) {
      const allowed = requiredAny.some((p) => hasPermission(actor, p));
      if (!allowed) {
        this.log(actor.id, 'PERMISSION_DENIED', `محاولة تنفيذ عملية غير مصرح بها (${requiredAny.join('|')})`);
        throw new Error('ليس لديك صلاحية لتنفيذ هذا الإجراء / Permission denied');
      }
    }
    return actor;
  }

  private verifyAdminWithPassword(sessionToken: string, adminPassword: string, requiredPerm: GranularPermission, denialAction: string): UserAccount {
    const actor = this.requireActiveActor(sessionToken, [requiredPerm]);
    if (actor.role !== 'ADMIN') {
      this.log(actor.id, denialAction, 'رفض العملية: متاحة لمدير النظام فقط');
      throw new Error('هذا الإجراء الحساس متاح لمدير النظام فقط / Admin role required');
    }
    if (!adminPassword || !verifyPassword(adminPassword, actor.passwordHash).valid) {
      this.log(actor.id, denialAction, 'كلمة مرور المدير غير صحيحة');
      throw new Error('كلمة مرور المدير غير صحيحة / Invalid admin password');
    }
    return actor;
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
      demoModeEnabled: Boolean(r.demoModeEnabled),
      rolePermissionsJson: String(r.rolePermissionsJson ?? '')
    };
  }

  private getRawSnapshot(): AppSnapshot {
    const categories = (this.db.prepare('SELECT * FROM categories ORDER BY id ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      nameAr: String(r.nameAr),
      nameEn: String(r.nameEn),
      iconKey: String(r.iconKey),
      isArchived: Boolean(r.isArchived),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const products = (this.db.prepare('SELECT * FROM products ORDER BY isArchived ASC, createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      name: String(r.name),
      nameEn: String(r.nameEn),
      sku: String(r.sku),
      barcode: String(r.barcode),
      categoryId: Number(r.categoryId),
      brand: String(r.brand),
      purchasePrice: Number(r.purchasePrice),
      sellingPrice: Number(r.sellingPrice),
      quantity: Number(r.quantity),
      minStock: Number(r.minStock),
      expirationDate: r.expirationDate == null ? null : Number(r.expirationDate),
      description: String(r.description),
      imageUri: String(r.imageUri),
      isArchived: Boolean(r.isArchived),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const suppliers = (this.db.prepare('SELECT * FROM suppliers ORDER BY name ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      name: String(r.name),
      phone: String(r.phone),
      address: String(r.address),
      notes: String(r.notes),
      totalSupplied: Number(r.totalSupplied),
      balanceDue: Number(r.balanceDue),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const customers = (this.db.prepare('SELECT * FROM customers ORDER BY name ASC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      name: String(r.name),
      phone: String(r.phone),
      address: String(r.address),
      totalPurchases: Number(r.totalPurchases),
      outstandingBalance: Number(r.outstandingBalance),
      storeCredit: Number(r.storeCredit),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const saleInvoices = (this.db.prepare('SELECT * FROM sale_invoices ORDER BY createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      invoiceNumber: String(r.invoiceNumber),
      customerId: r.customerId == null ? null : Number(r.customerId),
      customerName: String(r.customerName),
      cashierId: Number(r.cashierId),
      cashierName: String(r.cashierName),
      subtotal: Number(r.subtotal),
      discount: Number(r.discount),
      totalAmount: Number(r.totalAmount),
      paidAmount: Number(r.paidAmount),
      remainingBalance: Number(r.remainingBalance),
      cashAmount: Number(r.cashAmount),
      bankAmount: Number(r.bankAmount),
      changeGiven: Number(r.changeGiven),
      paymentMethod: r.paymentMethod as SaleInvoice['paymentMethod'],
      isCreditSale: Boolean(r.isCreditSale),
      status: r.status as SaleInvoice['status'],
      notes: String(r.notes),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const saleItems = this.db.prepare('SELECT * FROM sale_items ORDER BY id ASC').all() as AppSnapshot['saleItems'];
    const purchaseInvoices = (this.db.prepare('SELECT * FROM purchase_invoices ORDER BY createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      invoiceNumber: String(r.invoiceNumber),
      supplierId: Number(r.supplierId),
      supplierName: String(r.supplierName),
      totalAmount: Number(r.totalAmount),
      paidAmount: Number(r.paidAmount),
      remainingBalance: Number(r.remainingBalance),
      notes: String(r.notes),
      userId: Number(r.userId),
      userName: String(r.userName),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const purchaseItems = this.db.prepare('SELECT * FROM purchase_items').all() as AppSnapshot['purchaseItems'];
    const stockMovements = (this.db.prepare('SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 500').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      productId: Number(r.productId),
      productName: String(r.productName),
      movementType: r.movementType as StockMovement['movementType'],
      quantityDelta: Number(r.quantityDelta),
      previousQty: Number(r.previousQty),
      newQty: Number(r.newQty),
      reason: String(r.reason),
      referenceId: String(r.referenceId),
      userId: Number(r.userId),
      userName: String(r.userName),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const returnRecords = (this.db.prepare('SELECT * FROM return_records ORDER BY createdAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      returnNumber: String(r.returnNumber),
      originalInvoiceId: Number(r.originalInvoiceId),
      originalInvoiceNumber: String(r.originalInvoiceNumber),
      customerId: r.customerId == null ? null : Number(r.customerId),
      customerName: String(r.customerName),
      refundMethod: r.refundMethod as ReturnRecord['refundMethod'],
      totalRefund: Number(r.totalRefund),
      reason: String(r.reason),
      restockAccepted: Boolean(r.restockAccepted),
      exchangeProductId: r.exchangeProductId == null ? null : Number(r.exchangeProductId),
      exchangeProductName: r.exchangeProductName == null ? null : String(r.exchangeProductName),
      exchangeDifference: Number(r.exchangeDifference),
      userId: Number(r.userId),
      userName: String(r.userName),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const expenses = (this.db.prepare('SELECT * FROM expenses ORDER BY expenseDate DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      category: r.category as Expense['category'],
      amount: Number(r.amount),
      description: String(r.description),
      paidFromCashDrawer: Boolean(r.paidFromCashDrawer),
      expenseDate: Number(r.expenseDate),
      userId: Number(r.userId),
      userName: String(r.userName),
      isDemo: Boolean(r.isDemo),
      createdAt: Number(r.createdAt)
    }));
    const cashShifts = (this.db.prepare('SELECT * FROM cash_shifts ORDER BY openedAt DESC').all() as Array<Record<string, unknown>>).map((r) => ({
      id: Number(r.id),
      openedByUserId: Number(r.openedByUserId),
      openedByName: String(r.openedByName),
      closedByUserId: r.closedByUserId == null ? null : Number(r.closedByUserId),
      closedByName: r.closedByName == null ? null : String(r.closedByName),
      openingBalance: Number(r.openingBalance),
      cashSales: Number(r.cashSales),
      bankTransfers: Number(r.bankTransfers),
      cashExpenses: Number(r.cashExpenses),
      cashDeposits: Number(r.cashDeposits),
      cashWithdrawals: Number(r.cashWithdrawals),
      cashRefunds: Number(r.cashRefunds),
      expectedClosingBalance: Number(r.expectedClosingBalance),
      actualClosingBalance: r.actualClosingBalance == null ? null : Number(r.actualClosingBalance),
      difference: Number(r.difference),
      status: r.status as CashShift['status'],
      notes: String(r.notes),
      isDemo: Boolean(r.isDemo),
      openedAt: Number(r.openedAt),
      closedAt: r.closedAt == null ? null : Number(r.closedAt)
    }));
    const cashMovements = this.db.prepare('SELECT * FROM cash_movements ORDER BY createdAt DESC').all() as CashMovement[];
    const users = (this.db.prepare('SELECT * FROM users ORDER BY id ASC').all() as Array<Record<string, unknown>>).map((r) =>
      this.mapUserRow(r)
    );
    const activityLogs = this.db.prepare('SELECT * FROM activity_logs ORDER BY createdAt DESC LIMIT 200').all() as ActivityLog[];

    return {
      categories,
      products,
      suppliers,
      customers,
      saleInvoices,
      saleItems,
      purchaseInvoices,
      purchaseItems,
      stockMovements,
      returnRecords,
      expenses,
      cashShifts,
      cashMovements,
      users,
      activityLogs,
      settings: this.getSettings()
    };
  }

  public getAuthorizedSnapshot(sessionToken: string): AppSnapshot {
    const actor = this.requireActiveActor(sessionToken);
    return redactSnapshotForUser(this.getRawSnapshot(), actor);
  }

  public getSaleItemsByInvoiceId(sessionToken: string, invoiceId: number): SaleItem[] {
    const actor = this.requireActiveActor(sessionToken, [
      'VIEW_SALES',
      'CREATE_INVOICE',
      'VIEW_REPORTS',
      'VIEW_FINANCIALS',
      'CANCEL_INVOICE'
    ]);
    const rows = this.db.prepare('SELECT * FROM sale_items WHERE invoiceId = ? ORDER BY id ASC').all(invoiceId) as SaleItem[];
    const showCost = hasPermission(actor, 'VIEW_FINANCIALS') || hasPermission(actor, 'VIEW_PROFIT_LOSS');
    return rows.map((r) => ({ ...r, historicalCost: showCost ? r.historicalCost : 0 }));
  }

  private getUserName(userId: number): string {
    const u = this.db.prepare('SELECT fullName FROM users WHERE id = ?').get(userId) as { fullName: string } | undefined;
    return u?.fullName ?? 'المستخدم';
  }

  private logSystem(userId: number, userName: string, action: string, details: string): void {
    this.db.prepare('INSERT INTO activity_logs (userId, userName, action, details, createdAt) VALUES (?, ?, ?, ?, ?)').run(
      userId,
      userName,
      action,
      details,
      Date.now()
    );
  }

  private log(userId: number, action: string, details: string): void {
    this.logSystem(userId, this.getUserName(userId), action, details);
  }

  public saveProduct(sessionToken: string, product: Omit<Product, 'id' | 'createdAt'> & { id?: number }): Product {
    const actor = this.requireActiveActor(sessionToken, [product.id ? 'EDIT_PRODUCT' : 'ADD_PRODUCT']);
    const canSeeCost = hasPermission(actor, 'VIEW_FINANCIALS') || hasPermission(actor, 'VIEW_PROFIT_LOSS');
    const tx = this.db.transaction(() => {
      const barcode = product.barcode.trim();
      const dup = this.db.prepare('SELECT id, name FROM products WHERE barcode = ?').get(barcode) as { id: number; name: string } | undefined;
      if (dup && dup.id !== product.id) {
        throw new Error(`الباركود مسجل مسبقاً للمنتج: ${dup.name}`);
      }
      const now = Date.now();
      if (!product.id) {
        const res = this.db
          .prepare(`
          INSERT INTO products (name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, expirationDate, description, imageUri, isArchived, isDemo, createdAt)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        `)
          .run(
            product.name,
            product.nameEn,
            product.sku,
            barcode,
            product.categoryId,
            product.brand,
            canSeeCost ? product.purchasePrice : 0,
            product.sellingPrice,
            product.quantity,
            product.minStock,
            product.expirationDate,
            product.description,
            product.imageUri,
            product.isArchived ? 1 : 0,
            product.isDemo ? 1 : 0,
            now
          );
        const newId = Number(res.lastInsertRowid);
        this.db
          .prepare(
            'INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
          )
          .run(newId, product.name, 'INITIAL', product.quantity, 0, product.quantity, 'إضافة منتج جديد', `PROD-${newId}`, actor.id, actor.fullName, now);
        this.log(actor.id, 'ADD_PRODUCT', `${product.name} (${barcode})`);
        return { ...product, purchasePrice: canSeeCost ? product.purchasePrice : 0, id: newId, createdAt: now };
      } else {
        const prev = this.db.prepare('SELECT quantity, purchasePrice, createdAt FROM products WHERE id = ?').get(product.id) as
          | { quantity: number; purchasePrice: number; createdAt: number }
          | undefined;
        const effectiveCost = canSeeCost ? product.purchasePrice : (prev?.purchasePrice ?? 0);
        this.db
          .prepare(`
          UPDATE products SET name=?, nameEn=?, sku=?, barcode=?, categoryId=?, brand=?, purchasePrice=?, sellingPrice=?, quantity=?, minStock=?, expirationDate=?, description=?, imageUri=?, isArchived=? WHERE id=?
        `)
          .run(
            product.name,
            product.nameEn,
            product.sku,
            barcode,
            product.categoryId,
            product.brand,
            effectiveCost,
            product.sellingPrice,
            product.quantity,
            product.minStock,
            product.expirationDate,
            product.description,
            product.imageUri,
            product.isArchived ? 1 : 0,
            product.id
          );
        if (prev && prev.quantity !== product.quantity) {
          this.db
            .prepare(
              'INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
            )
            .run(product.id, product.name, 'ADJUSTMENT', product.quantity - prev.quantity, prev.quantity, product.quantity, 'تعديل من بطاقة المنتج', `EDIT-${product.id}`, actor.id, actor.fullName, now);
        }
        this.log(actor.id, 'UPDATE_PRODUCT', product.name);
        return { ...product, purchasePrice: canSeeCost ? effectiveCost : 0, id: product.id, createdAt: prev?.createdAt ?? now };
      }
    });
    return tx();
  }

  public toggleArchiveProduct(sessionToken: string, productId: number): void {
    const actor = this.requireActiveActor(sessionToken, ['EDIT_PRODUCT']);
    const row = this.db.prepare('SELECT id, name, isArchived FROM products WHERE id = ?').get(productId) as
      | { id: number; name: string; isArchived: number }
      | undefined;
    if (!row) return;
    const next = row.isArchived ? 0 : 1;
    this.db.prepare('UPDATE products SET isArchived = ? WHERE id = ?').run(next, productId);
    this.log(actor.id, next ? 'ARCHIVE_PRODUCT' : 'RESTORE_PRODUCT', row.name);
  }

  public adjustStock(sessionToken: string, productId: number, newQty: number, reason: string): void {
    const actor = this.requireActiveActor(sessionToken, ['EDIT_PRODUCT']);
    this.db.transaction(() => {
      const p = this.db.prepare('SELECT id, name, quantity FROM products WHERE id = ?').get(productId) as
        | { id: number; name: string; quantity: number }
        | undefined;
      if (!p) throw new Error('المنتج غير موجود');
      this.db.prepare('UPDATE products SET quantity = ? WHERE id = ?').run(newQty, productId);
      this.db
        .prepare(
          'INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
        )
        .run(p.id, p.name, 'ADJUSTMENT', newQty - p.quantity, p.quantity, newQty, reason, `ADJ-${Date.now() % 100000}`, actor.id, actor.fullName, Date.now());
      this.log(actor.id, 'STOCK_ADJUSTMENT', `${p.name}: ${p.quantity} -> ${newQty}`);
    })();
  }

  public saveCategory(sessionToken: string, category: Omit<Category, 'id' | 'createdAt'> & { id?: number }): Category {
    const actor = this.requireActiveActor(sessionToken, [category.id ? 'EDIT_PRODUCT' : 'ADD_PRODUCT']);
    const now = Date.now();
    if (!category.id) {
      const res = this.db
        .prepare('INSERT INTO categories (nameAr, nameEn, iconKey, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?)')
        .run(category.nameAr, category.nameEn, category.iconKey, category.isArchived ? 1 : 0, category.isDemo ? 1 : 0, now);
      this.log(actor.id, 'ADD_CATEGORY', category.nameAr);
      return { ...category, id: Number(res.lastInsertRowid), createdAt: now };
    }
    this.db
      .prepare('UPDATE categories SET nameAr=?, nameEn=?, iconKey=?, isArchived=? WHERE id=?')
      .run(category.nameAr, category.nameEn, category.iconKey, category.isArchived ? 1 : 0, category.id);
    this.log(actor.id, 'UPDATE_CATEGORY', category.nameAr);
    return { ...category, id: category.id, createdAt: now };
  }

  public toggleArchiveCategory(sessionToken: string, categoryId: number): void {
    const actor = this.requireActiveActor(sessionToken, ['EDIT_PRODUCT']);
    const row = this.db.prepare('SELECT nameAr, isArchived FROM categories WHERE id = ?').get(categoryId) as
      | { nameAr: string; isArchived: number }
      | undefined;
    if (!row) return;
    this.db.prepare('UPDATE categories SET isArchived = ? WHERE id = ?').run(row.isArchived ? 0 : 1, categoryId);
    this.log(actor.id, row.isArchived ? 'RESTORE_CATEGORY' : 'ARCHIVE_CATEGORY', row.nameAr);
  }

  public saveSupplier(sessionToken: string, supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }): Supplier {
    const actor = this.requireActiveActor(sessionToken, ['VIEW_FINANCIALS']);
    const now = Date.now();
    if (!supplier.id) {
      const res = this.db
        .prepare('INSERT INTO suppliers (name, phone, address, notes, totalSupplied, balanceDue, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?)')
        .run(supplier.name, supplier.phone, supplier.address, supplier.notes, supplier.totalSupplied, supplier.balanceDue, supplier.isDemo ? 1 : 0, now);
      this.log(actor.id, 'ADD_SUPPLIER', supplier.name);
      return { ...supplier, id: Number(res.lastInsertRowid), createdAt: now };
    }
    this.db
      .prepare('UPDATE suppliers SET name=?, phone=?, address=?, notes=?, totalSupplied=?, balanceDue=? WHERE id=?')
      .run(supplier.name, supplier.phone, supplier.address, supplier.notes, supplier.totalSupplied, supplier.balanceDue, supplier.id);
    this.log(actor.id, 'UPDATE_SUPPLIER', supplier.name);
    return { ...supplier, id: supplier.id, createdAt: now };
  }

  public confirmPurchase(sessionToken: string, payload: PurchasePayload): PurchaseInvoice {
    const actor = this.requireActiveActor(sessionToken, ['VIEW_FINANCIALS']);
    return this.db.transaction(() => {
      const sup = this.db.prepare('SELECT * FROM suppliers WHERE id = ?').get(payload.supplierId) as Record<string, unknown> | undefined;
      if (!sup) throw new Error('المورد غير موجود');
      const now = Date.now();
      const total = payload.lines.reduce((s, l) => s + l.quantity * l.unitCost, 0);
      const remaining = Math.max(0, total - payload.paidAmount);
      const res = this.db
        .prepare(`
        INSERT INTO purchase_invoices (invoiceNumber, supplierId, supplierName, totalAmount, paidAmount, remainingBalance, notes, userId, userName, isDemo, createdAt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)
      `)
        .run(payload.invoiceNumber, payload.supplierId, String(sup.name), total, payload.paidAmount, remaining, payload.notes, actor.id, actor.fullName, now);
      const purchaseId = Number(res.lastInsertRowid);

      for (const ln of payload.lines) {
        const p = this.db.prepare('SELECT * FROM products WHERE id = ?').get(ln.productId) as Record<string, unknown>;
        const oldQty = Number(p.quantity);
        const newQty = oldQty + ln.quantity;
        this.db.prepare('UPDATE products SET quantity = ?, purchasePrice = ? WHERE id = ?').run(newQty, ln.unitCost, ln.productId);
        this.db
          .prepare(
            'INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
          )
          .run(ln.productId, String(p.name), 'PURCHASE', ln.quantity, oldQty, newQty, `شراء ${payload.invoiceNumber}`, payload.invoiceNumber, actor.id, actor.fullName, now);
        this.db
          .prepare('INSERT INTO purchase_items (purchaseId, productId, productName, quantity, unitCost, lineTotal) VALUES (?, ?, ?, ?, ?, ?)')
          .run(purchaseId, ln.productId, String(p.name), ln.quantity, ln.unitCost, ln.quantity * ln.unitCost);
      }

      this.db
        .prepare('UPDATE suppliers SET totalSupplied = totalSupplied + ?, balanceDue = balanceDue + ? WHERE id = ?')
        .run(total, remaining, payload.supplierId);
      this.log(actor.id, 'PURCHASE', `${payload.invoiceNumber}: ${total}`);
      return {
        id: purchaseId,
        invoiceNumber: payload.invoiceNumber,
        supplierId: payload.supplierId,
        supplierName: String(sup.name),
        totalAmount: total,
        paidAmount: payload.paidAmount,
        remainingBalance: remaining,
        notes: payload.notes,
        userId: actor.id,
        userName: actor.fullName,
        isDemo: false,
        createdAt: now
      };
    })();
  }

  public saveCustomer(sessionToken: string, customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }): Customer {
    const actor = this.requireActiveActor(sessionToken, ['VIEW_SALES', 'CREATE_INVOICE', 'VIEW_FINANCIALS']);
    const now = Date.now();
    if (!customer.id) {
      const res = this.db
        .prepare('INSERT INTO customers (name, phone, address, totalPurchases, outstandingBalance, storeCredit, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?)')
        .run(customer.name, customer.phone, customer.address, customer.totalPurchases, customer.outstandingBalance, customer.storeCredit, customer.isDemo ? 1 : 0, now);
      this.log(actor.id, 'ADD_CUSTOMER', customer.name);
      return { ...customer, id: Number(res.lastInsertRowid), createdAt: now };
    }
    this.db
      .prepare('UPDATE customers SET name=?, phone=?, address=?, totalPurchases=?, outstandingBalance=?, storeCredit=? WHERE id=?')
      .run(customer.name, customer.phone, customer.address, customer.totalPurchases, customer.outstandingBalance, customer.storeCredit, customer.id);
    this.log(actor.id, 'UPDATE_CUSTOMER', customer.name);
    return { ...customer, id: customer.id, createdAt: now };
  }

  public settleCustomerBalance(sessionToken: string, customerId: number, amount: number): void {
    const actor = this.requireActiveActor(sessionToken, ['VIEW_FINANCIALS', 'EDIT_INVOICE']);
    this.db.transaction(() => {
      const c = this.db.prepare('SELECT id, name, outstandingBalance FROM customers WHERE id = ?').get(customerId) as
        | { id: number; name: string; outstandingBalance: number }
        | undefined;
      if (!c) throw new Error('العميل غير موجود');
      const nextBal = Math.max(0, c.outstandingBalance - amount);
      this.db.prepare('UPDATE customers SET outstandingBalance = ? WHERE id = ?').run(nextBal, customerId);
      const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (openShift) {
        const dep = Number(openShift.cashDeposits) + amount;
        const exp =
          Number(openShift.openingBalance) +
          Number(openShift.cashSales) +
          dep -
          Number(openShift.cashExpenses) -
          Number(openShift.cashWithdrawals) -
          Number(openShift.cashRefunds);
        this.db.prepare('UPDATE cash_shifts SET cashDeposits = ?, expectedClosingBalance = ? WHERE id = ?').run(dep, exp, Number(openShift.id));
      }
      this.log(actor.id, 'SETTLE_CUSTOMER', `${c.name}: ${amount}`);
    })();
  }

  public completeSale(sessionToken: string, payload: CheckoutPayload): SaleInvoice {
    const actor = this.requireActiveActor(sessionToken, ['CREATE_INVOICE']);
    const hasAnyDiscount = payload.invoiceDiscount > 0 || payload.lines.some((l) => l.lineDiscount > 0);
    if (hasAnyDiscount && !hasPermission(actor, 'EDIT_INVOICE')) {
      this.log(actor.id, 'PERMISSION_DENIED', 'محاولة منح خصم بدون صلاحية تعديل الفواتير');
      throw new Error('تطبيق الخصومات يتطلب صلاحية تعديل الفواتير / Discounts require EDIT_INVOICE permission');
    }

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

      const cust = payload.customerId
        ? (this.db.prepare('SELECT * FROM customers WHERE id = ?').get(payload.customerId) as Record<string, unknown> | undefined)
        : undefined;
      const customerName = cust ? String(cust.name) : 'عميل نقدي';
      const finalMethod = payload.isCreditSale && paidAmount === 0 ? 'CREDIT' : payload.paymentMethod;

      const res = this.db
        .prepare(`
        INSERT INTO sale_invoices (invoiceNumber, customerId, customerName, cashierId, cashierName, subtotal, discount, totalAmount, paidAmount, remainingBalance, cashAmount, bankAmount, changeGiven, paymentMethod, isCreditSale, status, notes, isDemo, createdAt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, 0, ?)
      `)
        .run(
          invNum,
          payload.customerId,
          customerName,
          actor.id,
          actor.fullName,
          subtotal,
          payload.invoiceDiscount,
          totalAmount,
          paidAmount,
          remainingBalance,
          netCash,
          rawBank,
          changeGiven,
          finalMethod,
          payload.isCreditSale || remainingBalance > 0 ? 1 : 0,
          payload.notes,
          now
        );
      const invoiceId = Number(res.lastInsertRowid);

      const insItem = this.db.prepare(
        'INSERT INTO sale_items (invoiceId, productId, productName, sku, quantity, returnedQuantity, unitPrice, historicalCost, discount, lineTotal) VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?, ?)'
      );
      const updProd = this.db.prepare('UPDATE products SET quantity = ? WHERE id = ?');
      const insMov = this.db.prepare(
        'INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
      );

      for (const { p, ln, lineTotal } of resolved) {
        const pid = Number(p.id);
        const oldQty = Number(p.quantity);
        const newQty = oldQty - ln.quantity;
        updProd.run(newQty, pid);
        insMov.run(pid, String(p.name), 'SALE', -ln.quantity, oldQty, newQty, `فاتورة ${invNum}`, invNum, actor.id, actor.fullName, now);
        insItem.run(invoiceId, pid, String(p.name), String(p.sku), ln.quantity, Number(p.sellingPrice), Number(p.purchasePrice), ln.lineDiscount, lineTotal);
      }

      if (cust) {
        this.db
          .prepare('UPDATE customers SET totalPurchases = totalPurchases + ?, outstandingBalance = outstandingBalance + ? WHERE id = ?')
          .run(totalAmount, remainingBalance, Number(cust.id));
      }

      const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (openShift) {
        const newCashSales = Number(openShift.cashSales) + netCash;
        const newBank = Number(openShift.bankTransfers) + rawBank;
        const expected =
          Number(openShift.openingBalance) +
          newCashSales +
          Number(openShift.cashDeposits) -
          Number(openShift.cashExpenses) -
          Number(openShift.cashWithdrawals) -
          Number(openShift.cashRefunds);
        this.db.prepare('UPDATE cash_shifts SET cashSales = ?, bankTransfers = ?, expectedClosingBalance = ? WHERE id = ?').run(newCashSales, newBank, expected, Number(openShift.id));
      }

      this.log(actor.id, 'SALE_CHECKOUT', `${invNum}: ${totalAmount}`);
      return {
        id: invoiceId,
        invoiceNumber: invNum,
        customerId: payload.customerId,
        customerName,
        cashierId: actor.id,
        cashierName: actor.fullName,
        subtotal,
        discount: payload.invoiceDiscount,
        totalAmount,
        paidAmount,
        remainingBalance,
        cashAmount: netCash,
        bankAmount: rawBank,
        changeGiven,
        paymentMethod: finalMethod,
        isCreditSale: payload.isCreditSale || remainingBalance > 0,
        status: 'COMPLETED' as const,
        notes: payload.notes,
        isDemo: false,
        createdAt: now
      };
    })();
  }

  public processReturn(sessionToken: string, payload: ReturnPayload): ReturnRecord {
    const actor = this.requireActiveActor(sessionToken, ['CANCEL_INVOICE']);
    return this.db.transaction(() => {
      const inv = this.db.prepare('SELECT * FROM sale_invoices WHERE id = ?').get(payload.invoiceId) as Record<string, unknown> | undefined;
      if (!inv) throw new Error('الفاتورة غير موجودة');
      const now = Date.now();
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
          const p = this.db.prepare('SELECT id, name, quantity FROM products WHERE id = ?').get(Number(si.productId)) as {
            id: number;
            name: string;
            quantity: number;
          };
          const newQty = p.quantity + ln.quantity;
          this.db.prepare('UPDATE products SET quantity = ? WHERE id = ?').run(newQty, p.id);
          this.db
            .prepare(
              'INSERT INTO stock_movements (productId, productName, movementType, quantityDelta, previousQty, newQty, reason, referenceId, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?)'
            )
            .run(p.id, p.name, 'RETURN', ln.quantity, p.quantity, newQty, `مرتجع ${String(inv.invoiceNumber)}`, String(inv.invoiceNumber), actor.id, actor.fullName, now);
        }
      }

      const items = this.db.prepare('SELECT quantity, returnedQuantity FROM sale_items WHERE invoiceId = ?').all(payload.invoiceId) as Array<{
        quantity: number;
        returnedQuantity: number;
      }>;
      const allRet = items.every((i) => i.returnedQuantity >= i.quantity);
      this.db.prepare('UPDATE sale_invoices SET status = ? WHERE id = ?').run(allRet ? 'RETURNED' : 'PARTIAL_RETURN', payload.invoiceId);

      const retNum = `RET-${String(now).slice(-7)}`;
      const res = this.db
        .prepare(`
        INSERT INTO return_records (returnNumber, originalInvoiceId, originalInvoiceNumber, customerId, customerName, refundMethod, totalRefund, reason, restockAccepted, exchangeProductId, exchangeProductName, exchangeDifference, userId, userName, isDemo, createdAt)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, 0, ?, ?, 0, ?)
      `)
        .run(
          retNum,
          payload.invoiceId,
          String(inv.invoiceNumber),
          inv.customerId,
          String(inv.customerName),
          payload.refundMethod,
          totalRefund,
          payload.reason,
          payload.restockAccepted ? 1 : 0,
          payload.exchangeProductId,
          actor.id,
          actor.fullName,
          now
        );

      if (payload.refundMethod === 'CASH') {
        const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
        if (openShift) {
          const newRef = Number(openShift.cashRefunds) + totalRefund;
          const exp =
            Number(openShift.openingBalance) +
            Number(openShift.cashSales) +
            Number(openShift.cashDeposits) -
            Number(openShift.cashExpenses) -
            Number(openShift.cashWithdrawals) -
            newRef;
          this.db.prepare('UPDATE cash_shifts SET cashRefunds = ?, expectedClosingBalance = ? WHERE id = ?').run(newRef, exp, Number(openShift.id));
        }
      } else if (payload.refundMethod === 'STORE_CREDIT' && inv.customerId != null) {
        this.db.prepare('UPDATE customers SET storeCredit = storeCredit + ? WHERE id = ?').run(totalRefund, Number(inv.customerId));
      }

      this.log(actor.id, 'RETURN', `${retNum}: ${totalRefund}`);
      return {
        id: Number(res.lastInsertRowid),
        returnNumber: retNum,
        originalInvoiceId: payload.invoiceId,
        originalInvoiceNumber: String(inv.invoiceNumber),
        customerId: inv.customerId == null ? null : Number(inv.customerId),
        customerName: String(inv.customerName),
        refundMethod: payload.refundMethod,
        totalRefund,
        reason: payload.reason,
        restockAccepted: payload.restockAccepted,
        exchangeProductId: payload.exchangeProductId,
        exchangeProductName: null,
        exchangeDifference: 0,
        userId: actor.id,
        userName: actor.fullName,
        isDemo: false,
        createdAt: now
      };
    })();
  }

  public addExpense(sessionToken: string, exp: Omit<Expense, 'id' | 'createdAt'>): Expense {
    const actor = this.requireActiveActor(sessionToken, ['VIEW_FINANCIALS']);
    return this.db.transaction(() => {
      const now = Date.now();
      const res = this.db
        .prepare('INSERT INTO expenses (category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)')
        .run(exp.category, exp.amount, exp.description, exp.paidFromCashDrawer ? 1 : 0, exp.expenseDate, actor.id, actor.fullName, now);
      if (exp.paidFromCashDrawer) {
        const openShift = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
        if (openShift) {
          const newExp = Number(openShift.cashExpenses) + exp.amount;
          const expected =
            Number(openShift.openingBalance) +
            Number(openShift.cashSales) +
            Number(openShift.cashDeposits) -
            newExp -
            Number(openShift.cashWithdrawals) -
            Number(openShift.cashRefunds);
          this.db.prepare('UPDATE cash_shifts SET cashExpenses = ?, expectedClosingBalance = ? WHERE id = ?').run(newExp, expected, Number(openShift.id));
        }
      }
      this.log(actor.id, 'ADD_EXPENSE', `${exp.category}: ${exp.amount}`);
      return { ...exp, userId: actor.id, userName: actor.fullName, id: Number(res.lastInsertRowid), createdAt: now };
    })();
  }

  public openCashShift(sessionToken: string, openingBalance: number, notes: string): CashShift {
    const actor = this.requireActiveActor(sessionToken, ['CREATE_INVOICE', 'VIEW_FINANCIALS']);
    const existing = this.db.prepare("SELECT id FROM cash_shifts WHERE status = 'OPEN'").get();
    if (existing) throw new Error('توجد وردية مفتوحة بالفعل');
    const now = Date.now();
    const res = this.db
      .prepare('INSERT INTO cash_shifts (openedByUserId, openedByName, openingBalance, expectedClosingBalance, status, notes, isDemo, openedAt) VALUES (?, ?, ?, ?, ?, ?, 0, ?)')
      .run(actor.id, actor.fullName, openingBalance, openingBalance, 'OPEN', notes, now);
    this.log(actor.id, 'OPEN_SHIFT', `${openingBalance}`);
    return {
      id: Number(res.lastInsertRowid),
      openedByUserId: actor.id,
      openedByName: actor.fullName,
      closedByUserId: null,
      closedByName: null,
      openingBalance,
      cashSales: 0,
      bankTransfers: 0,
      cashExpenses: 0,
      cashDeposits: 0,
      cashWithdrawals: 0,
      cashRefunds: 0,
      expectedClosingBalance: openingBalance,
      actualClosingBalance: null,
      difference: 0,
      status: 'OPEN',
      notes,
      isDemo: false,
      openedAt: now,
      closedAt: null
    };
  }

  public addCashMovement(sessionToken: string, type: CashMovementType, amount: number, reason: string): void {
    const actor = this.requireActiveActor(sessionToken, ['CREATE_INVOICE', 'VIEW_FINANCIALS']);
    this.db.transaction(() => {
      const sh = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (!sh) throw new Error('لا توجد وردية مفتوحة');
      const now = Date.now();
      this.db
        .prepare('INSERT INTO cash_movements (shiftId, type, amount, reason, userId, userName, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)')
        .run(Number(sh.id), type, amount, reason, actor.id, actor.fullName, now);
      const dep = Number(sh.cashDeposits) + (type === 'DEPOSIT' ? amount : 0);
      const wdr = Number(sh.cashWithdrawals) + (type === 'WITHDRAWAL' ? amount : 0);
      const exp =
        Number(sh.openingBalance) +
        Number(sh.cashSales) +
        dep -
        Number(sh.cashExpenses) -
        wdr -
        Number(sh.cashRefunds);
      this.db.prepare('UPDATE cash_shifts SET cashDeposits = ?, cashWithdrawals = ?, expectedClosingBalance = ? WHERE id = ?').run(dep, wdr, exp, Number(sh.id));
      this.log(actor.id, `CASH_${type}`, `${amount}: ${reason}`);
    })();
  }

  public closeCashShift(sessionToken: string, actualBalance: number, notes: string): CashShift {
    const actor = this.requireActiveActor(sessionToken, ['CREATE_INVOICE', 'VIEW_FINANCIALS']);
    return this.db.transaction(() => {
      const sh = this.db.prepare("SELECT * FROM cash_shifts WHERE status = 'OPEN' ORDER BY openedAt DESC LIMIT 1").get() as Record<string, unknown> | undefined;
      if (!sh) throw new Error('لا توجد وردية مفتوحة');
      const expected =
        Number(sh.openingBalance) +
        Number(sh.cashSales) +
        Number(sh.cashDeposits) -
        Number(sh.cashExpenses) -
        Number(sh.cashWithdrawals) -
        Number(sh.cashRefunds);
      const diff = actualBalance - expected;
      const now = Date.now();
      this.db
        .prepare("UPDATE cash_shifts SET closedByUserId=?, closedByName=?, expectedClosingBalance=?, actualClosingBalance=?, difference=?, status='CLOSED', notes=?, closedAt=? WHERE id=?")
        .run(actor.id, actor.fullName, expected, actualBalance, diff, notes || String(sh.notes), now, Number(sh.id));
      this.log(actor.id, 'CLOSE_SHIFT', `Expected: ${expected}, Actual: ${actualBalance}`);
      return {
        id: Number(sh.id),
        openedByUserId: Number(sh.openedByUserId),
        openedByName: String(sh.openedByName),
        closedByUserId: actor.id,
        closedByName: actor.fullName,
        openingBalance: Number(sh.openingBalance),
        cashSales: Number(sh.cashSales),
        bankTransfers: Number(sh.bankTransfers),
        cashExpenses: Number(sh.cashExpenses),
        cashDeposits: Number(sh.cashDeposits),
        cashWithdrawals: Number(sh.cashWithdrawals),
        cashRefunds: Number(sh.cashRefunds),
        expectedClosingBalance: expected,
        actualClosingBalance: actualBalance,
        difference: diff,
        status: 'CLOSED' as const,
        notes: notes || String(sh.notes),
        isDemo: false,
        openedAt: Number(sh.openedAt),
        closedAt: now
      };
    })();
  }

  private countActiveAdmins(): number {
    return (this.db.prepare("SELECT COUNT(*) as c FROM users WHERE role = 'ADMIN' AND isActive = 1").get() as { c: number }).c;
  }

  public saveUser(sessionToken: string, input: UserSaveInput): UserAccount {
    const actor = this.requireActiveActor(sessionToken, ['USER_MANAGEMENT', 'EMPLOYEE_MANAGEMENT']);
    const canManageUsers = hasPermission(actor, 'USER_MANAGEMENT');
    const cleanUsername = input.username.trim();
    const userErr = validateUsername(cleanUsername);
    if (userErr) throw new Error(userErr);
    if (!input.fullName.trim()) throw new Error('الاسم الكامل مطلوب / Full name is required');

    const dup = this.db.prepare('SELECT id FROM users WHERE LOWER(username) = LOWER(?)').get(cleanUsername) as { id: number } | undefined;
    if (dup && dup.id !== input.id) {
      throw new Error('اسم المستخدم مستخدم بالفعل / Username already exists');
    }

    const now = Date.now();
    const effectivePerms =
      input.role === 'ADMIN'
        ? [...ASSIGNABLE_PERMISSIONS]
        : normalizePermissions(input.permissions.length > 0 ? input.permissions : defaultPermissionsForRole(input.role));
    const permsCsv = effectivePerms.join(',');

    if (!input.id) {
      if (!canManageUsers) {
        throw new Error('إنشاء حسابات جديدة يتطلب صلاحية إدارة المستخدمين / USER_MANAGEMENT required');
      }
      const pw = input.plainPassword?.trim() ?? '';
      const pwErr = validatePasswordStrength(pw);
      if (pwErr) throw new Error(pwErr);
      const pwHash = hashPasswordScrypt(pw);
      const res = this.db
        .prepare(`
        INSERT INTO users (
          username, fullName, passwordHash, role, permissionsCsv, isActive,
          employeeTitle, department, phone, hireDate, salary, notes, tokenVersion, createdAt, updatedAt
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
      `)
        .run(
          cleanUsername,
          input.fullName.trim(),
          pwHash,
          input.role,
          permsCsv,
          input.isActive ? 1 : 0,
          (input.employeeTitle ?? '').trim(),
          (input.department ?? '').trim(),
          (input.phone ?? '').trim(),
          input.hireDate ?? now,
          Number(input.salary ?? 0),
          (input.notes ?? '').trim(),
          now,
          now
        );
      this.log(actor.id, 'CREATE_USER', `${cleanUsername} (${input.role})`);
      return sanitizeUserAccount(
        this.mapUserRow(this.db.prepare('SELECT * FROM users WHERE id = ?').get(Number(res.lastInsertRowid)) as Record<string, unknown>)
      );
    }

    const existingRow = this.db.prepare('SELECT * FROM users WHERE id = ?').get(input.id) as Record<string, unknown> | undefined;
    if (!existingRow) throw new Error('المستخدم غير موجود / User not found');
    const existing = this.mapUserRow(existingRow);

    const securityFieldChanged =
      existing.username.toLowerCase() !== cleanUsername.toLowerCase() ||
      existing.role !== input.role ||
      existing.permissions.join(',') !== effectivePerms.join(',') ||
      existing.isActive !== input.isActive ||
      Boolean(input.plainPassword && input.plainPassword.trim().length > 0);

    if (!canManageUsers && securityFieldChanged) {
      throw new Error('تعديل الدور أو الصلاحيات أو كلمة المرور يتطلب صلاحية إدارة المستخدمين');
    }
    if (!canManageUsers && existing.role === 'ADMIN') {
      throw new Error('لا يمكن تعديل حساب مدير النظام دون صلاحية إدارة المستخدمين');
    }

    if (existing.id === actor.id && !input.isActive) {
      throw new Error('لا يمكنك تعطيل حسابك النشط حالياً / Cannot disable your own active account');
    }
    if (existing.id === actor.id && existing.role === 'ADMIN' && input.role !== 'ADMIN') {
      throw new Error('لا يمكنك تخفيض صلاحية حسابك الإداري بنفسك / Cannot demote your own Admin role');
    }
    if (existing.role === 'ADMIN' && existing.isActive && (!input.isActive || input.role !== 'ADMIN') && this.countActiveAdmins() <= 1) {
      throw new Error('لا يمكن تعطيل أو تغيير دور آخر مدير نظام نشط / Cannot remove the last active Admin');
    }

    let nextHash = existing.passwordHash;
    if (input.plainPassword && input.plainPassword.trim().length > 0) {
      const pwErr = validatePasswordStrength(input.plainPassword.trim());
      if (pwErr) throw new Error(pwErr);
      nextHash = hashPasswordScrypt(input.plainPassword.trim());
    }

    const nextTokenVersion = securityFieldChanged ? existing.tokenVersion + 1 : existing.tokenVersion;
    const nextSalary =
      hasPermission(actor, 'VIEW_FINANCIALS') || actor.role === 'ADMIN' ? Number(input.salary ?? existing.salary) : existing.salary;

    this.db
      .prepare(`
      UPDATE users SET
        username=?, fullName=?, passwordHash=?, role=?, permissionsCsv=?, isActive=?,
        employeeTitle=?, department=?, phone=?, hireDate=?, salary=?, notes=?,
        tokenVersion=?, updatedAt=?
      WHERE id=?
    `)
      .run(
        cleanUsername,
        input.fullName.trim(),
        nextHash,
        input.role,
        permsCsv,
        input.isActive ? 1 : 0,
        (input.employeeTitle ?? existing.employeeTitle).trim(),
        (input.department ?? existing.department).trim(),
        (input.phone ?? existing.phone).trim(),
        input.hireDate !== undefined ? input.hireDate : existing.hireDate,
        nextSalary,
        (input.notes ?? existing.notes).trim(),
        nextTokenVersion,
        now,
        existing.id
      );

    this.log(actor.id, 'UPDATE_USER', `${cleanUsername} (${input.role})`);
    return sanitizeUserAccount(
      this.mapUserRow(this.db.prepare('SELECT * FROM users WHERE id = ?').get(existing.id) as Record<string, unknown>)
    );
  }

  public toggleUserActiveStatus(sessionToken: string, targetUserId: number): UserAccount {
    const actor = this.requireActiveActor(sessionToken, ['USER_MANAGEMENT']);
    const row = this.db.prepare('SELECT * FROM users WHERE id = ?').get(targetUserId) as Record<string, unknown> | undefined;
    if (!row) throw new Error('المستخدم غير موجود');
    const target = this.mapUserRow(row);
    if (target.id === actor.id) {
      throw new Error('لا يمكنك تعطيل حسابك النشط حالياً / Cannot disable your own active account');
    }
    if (target.role === 'ADMIN' && target.isActive && this.countActiveAdmins() <= 1) {
      throw new Error('لا يمكن تعطيل آخر مدير نظام نشط / Cannot disable the last active Admin');
    }
    const nextActive = !target.isActive;
    this.db
      .prepare('UPDATE users SET isActive = ?, tokenVersion = tokenVersion + 1, updatedAt = ? WHERE id = ?')
      .run(nextActive ? 1 : 0, Date.now(), target.id);
    this.log(actor.id, nextActive ? 'ACTIVATE_USER' : 'DISABLE_USER', target.username);
    return sanitizeUserAccount(
      this.mapUserRow(this.db.prepare('SELECT * FROM users WHERE id = ?').get(target.id) as Record<string, unknown>)
    );
  }

  public saveRolePermissionTemplates(
    sessionToken: string,
    templates: Record<UserRole, GranularPermission[]>,
    syncExistingRoleUsers = true
  ): StoreSettings {
    const actor = this.requireActiveActor(sessionToken, ['USER_MANAGEMENT']);
    const json = serializeRolePermissionsTemplates(templates);
    const parsed = parseRolePermissionsTemplates(json);
    const now = Date.now();
    this.db.transaction(() => {
      this.db.prepare('UPDATE store_settings SET rolePermissionsJson = ? WHERE id = 1').run(json);
      if (syncExistingRoleUsers) {
        const upd = this.db.prepare('UPDATE users SET permissionsCsv = ?, tokenVersion = tokenVersion + 1, updatedAt = ? WHERE role = ?');
        for (const role of ALL_ROLES) {
          if (role === 'ADMIN') continue;
          upd.run(parsed[role].join(','), now, role);
        }
      }
      this.log(actor.id, 'UPDATE_ROLE_TEMPLATES', 'تحديث قوالب صلاحيات الأدوار');
    })();
    return this.getSettings();
  }

  public updateSettings(sessionToken: string, settings: StoreSettings): StoreSettings {
    const actor = this.requireActiveActor(sessionToken, ['SETTINGS']);
    const current = this.getSettings();
    const roleJson = settings.rolePermissionsJson !== undefined ? settings.rolePermissionsJson : current.rolePermissionsJson;
    this.db
      .prepare(`
      UPDATE store_settings SET
        storeNameAr=?, storeNameEn=?, address=?, phone=?, currencyCode=?, dateFormat=?,
        language=?, isDarkMode=?, printerFormat=?, receiptFooter=?, barcodePrefix=?,
        allowNegativeStock=?, autoBackupEnabled=?, demoModeEnabled=?, rolePermissionsJson=?
      WHERE id=1
    `)
      .run(
        settings.storeNameAr,
        settings.storeNameEn,
        settings.address,
        settings.phone,
        settings.currencyCode,
        settings.dateFormat,
        settings.language,
        settings.isDarkMode ? 1 : 0,
        settings.printerFormat,
        settings.receiptFooter,
        settings.barcodePrefix,
        settings.allowNegativeStock ? 1 : 0,
        settings.autoBackupEnabled ? 1 : 0,
        settings.demoModeEnabled ? 1 : 0,
        roleJson
      );
    this.log(actor.id, 'UPDATE_SETTINGS', 'تحديث إعدادات المتجر');
    return this.getSettings();
  }

  public exportBackupJson(sessionToken: string): string {
    const actor = this.requireActiveActor(sessionToken, ['BACKUP_MANAGEMENT']);
    const snapshot = this.getRawSnapshot();
    const raw = JSON.stringify(snapshot);
    const checksum = crypto.createHash('sha256').update(raw).digest('hex');
    const out = JSON.stringify({ checksum, payload: snapshot }, null, 2);
    const autoFile = path.join(this.backupsDir, `ashri-backup-${Date.now()}.json`);
    fs.writeFileSync(autoFile, out, 'utf8');
    this.db.prepare('UPDATE store_settings SET lastBackupAt = ? WHERE id = 1').run(Date.now());
    this.log(actor.id, 'EXPORT_BACKUP', `تصدير نسخة احتياطية (${snapshot.products.length} منتج)`);
    return out;
  }

  public restoreBackupJson(sessionToken: string, json: string, adminPassword: string): AppSnapshot {
    const actor = this.verifyAdminWithPassword(sessionToken, adminPassword, 'BACKUP_MANAGEMENT', 'RESTORE_BACKUP_DENIED');
    const parsed = JSON.parse(json) as { checksum: string; payload: AppSnapshot };
    const actualChecksum = crypto.createHash('sha256').update(JSON.stringify(parsed.payload)).digest('hex');
    if (actualChecksum !== parsed.checksum) {
      throw new Error('فشل التحقق من سلامة النسخة الاحتياطية');
    }
    const p = parsed.payload;
    this.db.transaction(() => {
      this.db.exec('DELETE FROM products; DELETE FROM categories; DELETE FROM suppliers; DELETE FROM customers; DELETE FROM expenses;');
      for (const c of p.categories) {
        this.db
          .prepare('INSERT INTO categories (id, nameAr, nameEn, iconKey, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?)')
          .run(c.id, c.nameAr, c.nameEn, c.iconKey, c.isArchived ? 1 : 0, c.isDemo ? 1 : 0, c.createdAt);
      }
      for (const pr of p.products) {
        this.db
          .prepare(
            'INSERT INTO products (id, name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, expirationDate, description, imageUri, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
          )
          .run(
            pr.id,
            pr.name,
            pr.nameEn,
            pr.sku,
            pr.barcode,
            pr.categoryId,
            pr.brand,
            pr.purchasePrice,
            pr.sellingPrice,
            pr.quantity,
            pr.minStock,
            pr.expirationDate,
            pr.description,
            pr.imageUri,
            pr.isArchived ? 1 : 0,
            pr.isDemo ? 1 : 0,
            pr.createdAt
          );
      }
      for (const s of p.suppliers) {
        this.db
          .prepare('INSERT INTO suppliers (id, name, phone, address, notes, totalSupplied, balanceDue, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)')
          .run(s.id, s.name, s.phone, s.address, s.notes, s.totalSupplied, s.balanceDue, s.isDemo ? 1 : 0, s.createdAt);
      }
      for (const cu of p.customers) {
        this.db
          .prepare('INSERT INTO customers (id, name, phone, address, totalPurchases, outstandingBalance, storeCredit, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)')
          .run(cu.id, cu.name, cu.phone, cu.address, cu.totalPurchases, cu.outstandingBalance, cu.storeCredit, cu.isDemo ? 1 : 0, cu.createdAt);
      }
      for (const e of p.expenses) {
        this.db
          .prepare('INSERT INTO expenses (id, category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)')
          .run(e.id, e.category, e.amount, e.description, e.paidFromCashDrawer ? 1 : 0, e.expenseDate, e.userId, e.userName, e.isDemo ? 1 : 0, e.createdAt);
      }
      this.log(actor.id, 'RESTORE_BACKUP', `تمت الاستعادة (${p.products.length} منتج)`);
    })();
    return this.getAuthorizedSnapshot(sessionToken);
  }

  private clearDemoRecordsInternal(): void {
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
  }

  public clearDemoData(sessionToken: string, adminPassword: string): AppSnapshot {
    const actor = this.verifyAdminWithPassword(sessionToken, adminPassword, 'DATA_WIPE', 'DATA_WIPE_DENIED');
    this.clearDemoRecordsInternal();
    this.log(actor.id, 'DATA_WIPE_CLEAR', 'مسح البيانات التجريبية بتأكيد المدير');
    return this.getAuthorizedSnapshot(sessionToken);
  }

  public resetDemoData(sessionToken: string, adminPassword: string): AppSnapshot {
    const actor = this.verifyAdminWithPassword(sessionToken, adminPassword, 'DATA_WIPE', 'DATA_WIPE_DENIED');
    this.clearDemoRecordsInternal();
    this.seedDemoData();
    this.db.prepare('UPDATE store_settings SET demoModeEnabled = 1 WHERE id = 1').run();
    this.log(actor.id, 'DATA_WIPE_RESET', 'إعادة ضبط البيانات التجريبية بتأكيد المدير');
    return this.getAuthorizedSnapshot(sessionToken);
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

    const insP = this.db.prepare(
      'INSERT INTO products (name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock, expirationDate, description, imageUri, isArchived, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 1, ?)'
    );
    for (const [n, en, sku, bc, cat, brand, cost, price, qty, min] of samples) {
      insP.run(n, en, sku, bc, catId(cat), brand, cost, price, qty, min, now + 365 * DAY, '', '', now);
    }

    this.db
      .prepare('INSERT INTO suppliers (name, phone, address, notes, totalSupplied, balanceDue, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, ?, 1, ?)')
      .run('شركة النخبة للتجميل والعطور', '+249 91 555 1010', 'الخرطوم', 'مورد عطور', 420000, 45000, now);
    this.db
      .prepare('INSERT INTO customers (name, phone, address, totalPurchases, outstandingBalance, storeCredit, isDemo, createdAt) VALUES (?, ?, ?, ?, ?, 0, 1, ?)')
      .run('ندى عبد الرحمن', '+249 91 200 1122', 'الرياض - الخرطوم', 148000, 0, now);
    this.db
      .prepare('INSERT INTO expenses (category, amount, description, paidFromCashDrawer, expenseDate, userId, userName, isDemo, createdAt) VALUES (?, ?, ?, 1, ?, 1, ?, 1, ?)')
      .run('MAINTENANCE', 4500, 'مستلزمات تغليف للمعرض', now, 'أمل الهادي', now);
    this.db
      .prepare(
        "INSERT INTO cash_shifts (openedByUserId, openedByName, openingBalance, cashSales, bankTransfers, cashExpenses, expectedClosingBalance, status, notes, isDemo, openedAt) VALUES (1, 'أمل الهادي', 50000, 58000, 27000, 4500, 103500, 'OPEN', 'وردية تجريبية', 1, ?)"
      )
      .run(now - 7200_000);
  }

  public getRawDb(): Database.Database {
    return this.db;
  }
}
