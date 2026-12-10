import {
  createDemoSnapshot,
  createSeedUsers,
  DEFAULT_SETTINGS,
  hashPasswordWeb,
  hashSeedUsers,
  randomTokenHex,
  sha256Hex,
  verifyPasswordWeb
} from './DemoSeeder';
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
  AppPermission,
  AppSnapshot,
  AuthLoginResult,
  CashMovementType,
  CashShift,
  Category,
  CheckoutPayload,
  Customer,
  Expense,
  GranularPermission,
  IStorageAdapter,
  Product,
  PurchaseInvoice,
  PurchasePayload,
  ReturnPayload,
  ReturnRecord,
  SaleInvoice,
  SaleItem,
  StoreSettings,
  Supplier,
  UserAccount,
  UserRole,
  UserSaveInput
} from './types';

const DB_NAME = 'ashri_boutique_db';
const STORE_NAME = 'snapshot_store';
const SNAPSHOT_KEY = 'current_snapshot';
const SESSION_TTL_MS = 12 * 60 * 60 * 1000;

interface ActiveSession {
  userId: number;
  tokenVersion: number;
  createdAt: number;
  expiresAt: number;
}

function nextId(items: Array<{ id: number }>): number {
  return items.reduce((m, x) => (x.id > m ? x.id : m), 0) + 1;
}

export class BrowserStorageAdapter implements IStorageAdapter {
  private cache: AppSnapshot | null = null;
  private sessions = new Map<string, ActiveSession>();

  private openIdb(): Promise<IDBDatabase> {
    return new Promise((resolve, reject) => {
      const req = indexedDB.open(DB_NAME, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          db.createObjectStore(STORE_NAME);
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }

  private async readFromIdb(): Promise<AppSnapshot | null> {
    if (typeof indexedDB === 'undefined') return this.cache;
    const db = await this.openIdb();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).get(SNAPSHOT_KEY);
      req.onsuccess = () => resolve((req.result as AppSnapshot | undefined) ?? null);
      req.onerror = () => reject(req.error);
    });
  }

  private async writeToIdb(snapshot: AppSnapshot): Promise<AppSnapshot> {
    this.cache = snapshot;
    if (typeof indexedDB === 'undefined') return snapshot;
    const db = await this.openIdb();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      tx.objectStore(STORE_NAME).put(snapshot, SNAPSHOT_KEY);
      tx.oncomplete = () => resolve(snapshot);
      tx.onerror = () => reject(tx.error);
    });
  }

  private async upgradeSnapshotSchema(raw: AppSnapshot): Promise<AppSnapshot> {
    const snap = structuredClone(raw);
    const now = Date.now();
    snap.settings = {
      ...DEFAULT_SETTINGS,
      ...snap.settings,
      rolePermissionsJson: snap.settings?.rolePermissionsJson ?? ''
    };
    const existingNames = new Set<string>();
    const upgradedUsers: UserAccount[] = [];
    for (const u of snap.users ?? []) {
      existingNames.add(u.username.toLowerCase());
      const role = (ALL_ROLES.includes(u.role) ? u.role : 'CASHIER') as UserRole;
      const perms =
        role === 'ADMIN'
          ? [...ASSIGNABLE_PERMISSIONS]
          : normalizePermissions((u.permissions ?? []) as AppPermission[]);
      upgradedUsers.push({
        ...u,
        role,
        permissions: perms.length > 0 ? perms : defaultPermissionsForRole(role),
        passwordHash: u.passwordHash.startsWith('sha256$') ? u.passwordHash : await hashPasswordWeb(u.passwordHash),
        employeeTitle: u.employeeTitle ?? '',
        department: u.department ?? '',
        phone: u.phone ?? '',
        hireDate: u.hireDate ?? u.createdAt ?? now,
        salary: u.salary ?? 0,
        notes: u.notes ?? '',
        tokenVersion: u.tokenVersion ?? 1,
        updatedAt: u.updatedAt ?? u.createdAt ?? now
      });
    }
    const seedExtra = await hashSeedUsers(
      createSeedUsers(now).filter((x) => !existingNames.has(x.username.toLowerCase()))
    );
    let maxUid = upgradedUsers.reduce((m, x) => Math.max(m, x.id), 0);
    for (const extra of seedExtra) {
      if (extra.role === 'ACCOUNTANT' || extra.role === 'EMPLOYEE' || upgradedUsers.length === 0) {
        maxUid += 1;
        upgradedUsers.push({ ...extra, id: maxUid });
      }
    }
    snap.users = upgradedUsers;
    snap.activityLogs = snap.activityLogs ?? [];
    return snap;
  }

  private async getRawSnapshot(): Promise<AppSnapshot> {
    if (this.cache) return this.cache;
    await this.initialize();
    return this.cache!;
  }

  private appendLog(snap: AppSnapshot, userId: number, userName: string, action: string, details: string): void {
    snap.activityLogs.unshift({
      id: nextId(snap.activityLogs),
      userId,
      userName,
      action,
      details,
      createdAt: Date.now()
    });
    if (snap.activityLogs.length > 200) {
      snap.activityLogs = snap.activityLogs.slice(0, 200);
    }
  }

  private requireActiveActor(snap: AppSnapshot, sessionToken: string, requiredAny?: AppPermission[]): UserAccount {
    if (!sessionToken) {
      throw new Error('انتهت صلاحية الجلسة، يرجى تسجيل الدخول / Session expired, please sign in');
    }
    const sess = this.sessions.get(sessionToken);
    if (!sess || Date.now() > sess.expiresAt) {
      if (sess) this.sessions.delete(sessionToken);
      throw new Error('انتهت صلاحية الجلسة، يرجى تسجيل الدخول / Session expired, please sign in');
    }
    const actor = snap.users.find((u) => u.id === sess.userId);
    if (!actor) {
      this.sessions.delete(sessionToken);
      throw new Error('الحساب غير موجود / Account not found');
    }
    if (!actor.isActive) {
      this.sessions.delete(sessionToken);
      throw new Error('تم تعطيل حسابك / Account is disabled');
    }
    if (actor.tokenVersion !== sess.tokenVersion) {
      this.sessions.delete(sessionToken);
      throw new Error('تم تحديث صلاحيات الحساب، يرجى إعادة تسجيل الدخول / Session invalidated, sign in again');
    }
    if (requiredAny && requiredAny.length > 0) {
      const ok = requiredAny.some((p) => hasPermission(actor, p));
      if (!ok) {
        this.appendLog(snap, actor.id, actor.fullName, 'PERMISSION_DENIED', `محاولة تنفيذ عملية غير مصرح بها (${requiredAny.join('|')})`);
        void this.writeToIdb(snap);
        throw new Error('ليس لديك صلاحية لتنفيذ هذا الإجراء / Permission denied');
      }
    }
    return actor;
  }

  private async verifyAdminWithPassword(
    snap: AppSnapshot,
    sessionToken: string,
    adminPassword: string,
    requiredPerm: GranularPermission,
    denialAction: string
  ): Promise<UserAccount> {
    const actor = this.requireActiveActor(snap, sessionToken, [requiredPerm]);
    if (actor.role !== 'ADMIN') {
      this.appendLog(snap, actor.id, actor.fullName, denialAction, 'رفض العملية: متاحة لمدير النظام فقط');
      await this.writeToIdb(snap);
      throw new Error('هذا الإجراء الحساس متاح لمدير النظام فقط / Admin role required');
    }
    const pwCheck = await verifyPasswordWeb(adminPassword || '', actor.passwordHash);
    if (!pwCheck.valid) {
      this.appendLog(snap, actor.id, actor.fullName, denialAction, 'كلمة مرور المدير غير صحيحة');
      await this.writeToIdb(snap);
      throw new Error('كلمة مرور المدير غير صحيحة / Invalid admin password');
    }
    return actor;
  }

  async initialize(): Promise<void> {
    const existing = await this.readFromIdb();
    if (existing) {
      const upgraded = await this.upgradeSnapshotSchema(existing);
      await this.writeToIdb(upgraded);
      return;
    }
    const seeded = createDemoSnapshot(true);
    seeded.users = await hashSeedUsers(seeded.users);
    await this.writeToIdb(seeded);
  }

  async login(username: string, password: string): Promise<AuthLoginResult> {
    const snap = structuredClone(await this.getRawSnapshot());
    const cleanUser = username.trim();
    if (!cleanUser || !password) {
      return {
        ok: false,
        errorCode: 'INVALID_INPUT',
        errorMessage: 'يرجى إدخال اسم المستخدم وكلمة المرور / Please enter username and password'
      };
    }
    const user = snap.users.find((u) => u.username.toLowerCase() === cleanUser.toLowerCase());
    if (!user) {
      this.appendLog(snap, 0, cleanUser, 'LOGIN_FAILED', 'محاولة دخول باسم مستخدم غير موجود');
      await this.writeToIdb(snap);
      return {
        ok: false,
        errorCode: 'INVALID_CREDENTIALS',
        errorMessage: 'اسم المستخدم أو كلمة المرور غير صحيحة / Invalid username or password'
      };
    }

    const pwCheck = await verifyPasswordWeb(password, user.passwordHash);
    if (!pwCheck.valid) {
      this.appendLog(snap, user.id, user.fullName, 'LOGIN_FAILED', 'كلمة مرور غير صحيحة');
      await this.writeToIdb(snap);
      return {
        ok: false,
        errorCode: 'INVALID_CREDENTIALS',
        errorMessage: 'اسم المستخدم أو كلمة المرور غير صحيحة / Invalid username or password'
      };
    }

    if (!user.isActive) {
      this.appendLog(snap, user.id, user.fullName, 'LOGIN_BLOCKED_DISABLED', 'تم رفض دخول حساب معطّل');
      await this.writeToIdb(snap);
      return {
        ok: false,
        errorCode: 'ACCOUNT_DISABLED',
        errorMessage: 'تم تعطيل هذا الحساب. يرجى مراجعة المدير / Account is disabled'
      };
    }

    if (pwCheck.needsRehash) {
      user.passwordHash = await hashPasswordWeb(password);
      user.updatedAt = Date.now();
    }

    const token = randomTokenHex(32);
    const now = Date.now();
    this.sessions.set(token, {
      userId: user.id,
      tokenVersion: user.tokenVersion,
      createdAt: now,
      expiresAt: now + SESSION_TTL_MS
    });
    this.appendLog(snap, user.id, user.fullName, 'LOGIN_SUCCESS', `${user.username} (${user.role})`);
    await this.writeToIdb(snap);

    return {
      ok: true,
      user: sanitizeUserAccount(user),
      sessionToken: token
    };
  }

  async logout(sessionToken: string): Promise<void> {
    if (!sessionToken) return;
    const sess = this.sessions.get(sessionToken);
    if (sess) {
      const snap = structuredClone(await this.getRawSnapshot());
      const user = snap.users.find((u) => u.id === sess.userId);
      if (user) {
        this.appendLog(snap, user.id, user.fullName, 'LOGOUT', 'تسجيل خروج المستخدم');
        await this.writeToIdb(snap);
      }
      this.sessions.delete(sessionToken);
    }
  }

  async validateSession(sessionToken: string): Promise<UserAccount | null> {
    if (!sessionToken) return null;
    const sess = this.sessions.get(sessionToken);
    if (!sess || Date.now() > sess.expiresAt) {
      this.sessions.delete(sessionToken);
      return null;
    }
    const snap = await this.getRawSnapshot();
    const user = snap.users.find((u) => u.id === sess.userId);
    if (!user || !user.isActive || user.tokenVersion !== sess.tokenVersion) {
      this.sessions.delete(sessionToken);
      return null;
    }
    return sanitizeUserAccount(user);
  }

  async getAuthorizedSnapshot(sessionToken: string): Promise<AppSnapshot> {
    const snap = await this.getRawSnapshot();
    const actor = this.requireActiveActor(structuredClone(snap), sessionToken);
    return redactSnapshotForUser(snap, actor);
  }

  async getSaleItemsByInvoiceId(sessionToken: string, invoiceId: number): Promise<SaleItem[]> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, [
      'VIEW_SALES',
      'CREATE_INVOICE',
      'VIEW_REPORTS',
      'VIEW_FINANCIALS',
      'CANCEL_INVOICE'
    ]);
    const showCost = hasPermission(actor, 'VIEW_FINANCIALS') || hasPermission(actor, 'VIEW_PROFIT_LOSS');
    return snap.saleItems
      .filter((i) => i.invoiceId === invoiceId)
      .map((i) => ({ ...i, historicalCost: showCost ? i.historicalCost : 0 }));
  }

  async saveProduct(sessionToken: string, product: Omit<Product, 'id' | 'createdAt'> & { id?: number }): Promise<Product> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, [product.id ? 'EDIT_PRODUCT' : 'ADD_PRODUCT']);
    const canSeeCost = hasPermission(actor, 'VIEW_FINANCIALS') || hasPermission(actor, 'VIEW_PROFIT_LOSS');
    const barcode = product.barcode.trim();
    const dup = snap.products.find((p) => p.barcode === barcode && p.id !== product.id);
    if (dup) throw new Error(`الباركود مسجل مسبقاً للمنتج: ${dup.name}`);
    const now = Date.now();
    let saved: Product;
    if (!product.id) {
      saved = {
        ...product,
        purchasePrice: canSeeCost ? product.purchasePrice : 0,
        barcode,
        id: nextId(snap.products),
        createdAt: now
      };
      snap.products.unshift(saved);
      snap.stockMovements.unshift({
        id: nextId(snap.stockMovements),
        productId: saved.id,
        productName: saved.name,
        movementType: 'INITIAL',
        quantityDelta: saved.quantity,
        previousQty: 0,
        newQty: saved.quantity,
        reason: 'إضافة منتج جديد',
        referenceId: `PROD-${saved.id}`,
        userId: actor.id,
        userName: actor.fullName,
        isDemo: false,
        createdAt: now
      });
      this.appendLog(snap, actor.id, actor.fullName, 'ADD_PRODUCT', `${saved.name} (${barcode})`);
    } else {
      const idx = snap.products.findIndex((p) => p.id === product.id);
      if (idx < 0) throw new Error('المنتج غير موجود');
      const prev = snap.products[idx];
      const effectiveCost = canSeeCost ? product.purchasePrice : prev.purchasePrice;
      saved = { ...prev, ...product, purchasePrice: effectiveCost, barcode };
      snap.products[idx] = saved;
      if (prev.quantity !== saved.quantity) {
        snap.stockMovements.unshift({
          id: nextId(snap.stockMovements),
          productId: saved.id,
          productName: saved.name,
          movementType: 'ADJUSTMENT',
          quantityDelta: saved.quantity - prev.quantity,
          previousQty: prev.quantity,
          newQty: saved.quantity,
          reason: 'تعديل من بطاقة المنتج',
          referenceId: `EDIT-${saved.id}`,
          userId: actor.id,
          userName: actor.fullName,
          isDemo: false,
          createdAt: now
        });
      }
      this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_PRODUCT', saved.name);
      saved = { ...saved, purchasePrice: canSeeCost ? saved.purchasePrice : 0 };
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async toggleArchiveProduct(sessionToken: string, productId: number): Promise<void> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['EDIT_PRODUCT']);
    const target = snap.products.find((p) => p.id === productId);
    if (!target) return;
    target.isArchived = !target.isArchived;
    this.appendLog(snap, actor.id, actor.fullName, target.isArchived ? 'ARCHIVE_PRODUCT' : 'RESTORE_PRODUCT', target.name);
    await this.writeToIdb(snap);
  }

  async adjustStock(sessionToken: string, productId: number, newQty: number, reason: string): Promise<void> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['EDIT_PRODUCT']);
    const p = snap.products.find((x) => x.id === productId);
    if (!p) throw new Error('المنتج غير موجود');
    const prev = p.quantity;
    p.quantity = newQty;
    snap.stockMovements.unshift({
      id: nextId(snap.stockMovements),
      productId: p.id,
      productName: p.name,
      movementType: 'ADJUSTMENT',
      quantityDelta: newQty - prev,
      previousQty: prev,
      newQty,
      reason,
      referenceId: `ADJ-${Date.now() % 100000}`,
      userId: actor.id,
      userName: actor.fullName,
      isDemo: false,
      createdAt: Date.now()
    });
    this.appendLog(snap, actor.id, actor.fullName, 'STOCK_ADJUSTMENT', `${p.name}: ${prev} -> ${newQty}`);
    await this.writeToIdb(snap);
  }

  async saveCategory(sessionToken: string, category: Omit<Category, 'id' | 'createdAt'> & { id?: number }): Promise<Category> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, [category.id ? 'EDIT_PRODUCT' : 'ADD_PRODUCT']);
    let saved: Category;
    if (!category.id) {
      saved = { ...category, id: nextId(snap.categories), createdAt: Date.now() };
      snap.categories.push(saved);
      this.appendLog(snap, actor.id, actor.fullName, 'ADD_CATEGORY', saved.nameAr);
    } else {
      const idx = snap.categories.findIndex((c) => c.id === category.id);
      saved = { ...snap.categories[idx], ...category };
      snap.categories[idx] = saved;
      this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_CATEGORY', saved.nameAr);
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async toggleArchiveCategory(sessionToken: string, categoryId: number): Promise<void> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['EDIT_PRODUCT']);
    const cat = snap.categories.find((c) => c.id === categoryId);
    if (!cat) return;
    cat.isArchived = !cat.isArchived;
    this.appendLog(snap, actor.id, actor.fullName, cat.isArchived ? 'ARCHIVE_CATEGORY' : 'RESTORE_CATEGORY', cat.nameAr);
    await this.writeToIdb(snap);
  }

  async saveSupplier(sessionToken: string, supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }): Promise<Supplier> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['VIEW_FINANCIALS']);
    let saved: Supplier;
    if (!supplier.id) {
      saved = { ...supplier, id: nextId(snap.suppliers), createdAt: Date.now() };
      snap.suppliers.push(saved);
      this.appendLog(snap, actor.id, actor.fullName, 'ADD_SUPPLIER', saved.name);
    } else {
      const idx = snap.suppliers.findIndex((s) => s.id === supplier.id);
      saved = { ...snap.suppliers[idx], ...supplier };
      snap.suppliers[idx] = saved;
      this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_SUPPLIER', saved.name);
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async confirmPurchase(sessionToken: string, payload: PurchasePayload): Promise<PurchaseInvoice> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['VIEW_FINANCIALS']);
    const sup = snap.suppliers.find((s) => s.id === payload.supplierId);
    if (!sup) throw new Error('المورد غير موجود');
    const now = Date.now();
    const totalAmount = payload.lines.reduce((s, l) => s + l.quantity * l.unitCost, 0);
    const remainingBalance = Math.max(0, totalAmount - payload.paidAmount);
    const inv: PurchaseInvoice = {
      id: nextId(snap.purchaseInvoices),
      invoiceNumber: payload.invoiceNumber,
      supplierId: sup.id,
      supplierName: sup.name,
      totalAmount,
      paidAmount: payload.paidAmount,
      remainingBalance,
      notes: payload.notes,
      userId: actor.id,
      userName: actor.fullName,
      isDemo: false,
      createdAt: now
    };
    snap.purchaseInvoices.unshift(inv);
    for (const ln of payload.lines) {
      const p = snap.products.find((x) => x.id === ln.productId);
      if (!p) continue;
      const prev = p.quantity;
      p.quantity += ln.quantity;
      p.purchasePrice = ln.unitCost;
      snap.purchaseItems.push({
        id: nextId(snap.purchaseItems),
        purchaseId: inv.id,
        productId: p.id,
        productName: p.name,
        quantity: ln.quantity,
        unitCost: ln.unitCost,
        lineTotal: ln.quantity * ln.unitCost
      });
      snap.stockMovements.unshift({
        id: nextId(snap.stockMovements),
        productId: p.id,
        productName: p.name,
        movementType: 'PURCHASE',
        quantityDelta: ln.quantity,
        previousQty: prev,
        newQty: p.quantity,
        reason: `شراء ${payload.invoiceNumber}`,
        referenceId: payload.invoiceNumber,
        userId: actor.id,
        userName: actor.fullName,
        isDemo: false,
        createdAt: now
      });
    }
    sup.totalSupplied += totalAmount;
    sup.balanceDue += remainingBalance;
    this.appendLog(snap, actor.id, actor.fullName, 'PURCHASE', `${payload.invoiceNumber}: ${totalAmount}`);
    await this.writeToIdb(snap);
    return inv;
  }

  async saveCustomer(sessionToken: string, customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }): Promise<Customer> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['VIEW_SALES', 'CREATE_INVOICE', 'VIEW_FINANCIALS']);
    let saved: Customer;
    if (!customer.id) {
      saved = { ...customer, id: nextId(snap.customers), createdAt: Date.now() };
      snap.customers.push(saved);
      this.appendLog(snap, actor.id, actor.fullName, 'ADD_CUSTOMER', saved.name);
    } else {
      const idx = snap.customers.findIndex((c) => c.id === customer.id);
      saved = { ...snap.customers[idx], ...customer };
      snap.customers[idx] = saved;
      this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_CUSTOMER', saved.name);
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async settleCustomerBalance(sessionToken: string, customerId: number, amount: number): Promise<void> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['VIEW_FINANCIALS', 'EDIT_INVOICE']);
    const c = snap.customers.find((x) => x.id === customerId);
    if (!c) throw new Error('العميل غير موجود');
    c.outstandingBalance = Math.max(0, c.outstandingBalance - amount);
    const open = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (open) {
      open.cashDeposits += amount;
      open.expectedClosingBalance =
        open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
    }
    this.appendLog(snap, actor.id, actor.fullName, 'SETTLE_CUSTOMER', `${c.name}: ${amount}`);
    await this.writeToIdb(snap);
  }

  async completeSale(sessionToken: string, payload: CheckoutPayload): Promise<SaleInvoice> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['CREATE_INVOICE']);
    const hasAnyDiscount = payload.invoiceDiscount > 0 || payload.lines.some((l) => l.lineDiscount > 0);
    if (hasAnyDiscount && !hasPermission(actor, 'EDIT_INVOICE')) {
      this.appendLog(snap, actor.id, actor.fullName, 'PERMISSION_DENIED', 'محاولة منح خصم بدون صلاحية تعديل الفواتير');
      await this.writeToIdb(snap);
      throw new Error('تطبيق الخصومات يتطلب صلاحية تعديل الفواتير / Discounts require EDIT_INVOICE permission');
    }

    if (payload.lines.length === 0) throw new Error('السلة فارغة');
    const now = Date.now();
    const invNum = `INV-${String(now).slice(-8)}-${nextId(snap.saleInvoices)}`;
    let subtotal = 0;

    const resolved = payload.lines.map((ln) => {
      const p = snap.products.find((x) => x.id === ln.productId);
      if (!p) throw new Error('المنتج غير موجود');
      if (!snap.settings.allowNegativeStock && p.quantity < ln.quantity) {
        throw new Error(`المخزون غير كافٍ: ${p.name}`);
      }
      const lineTotal = Math.max(0, p.sellingPrice * ln.quantity - ln.lineDiscount);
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

    const cust = payload.customerId ? snap.customers.find((c) => c.id === payload.customerId) : undefined;
    const inv: SaleInvoice = {
      id: nextId(snap.saleInvoices),
      invoiceNumber: invNum,
      customerId: cust?.id ?? null,
      customerName: cust?.name ?? 'عميل نقدي',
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
      paymentMethod: payload.isCreditSale && paidAmount === 0 ? 'CREDIT' : payload.paymentMethod,
      isCreditSale: payload.isCreditSale || remainingBalance > 0,
      status: 'COMPLETED',
      notes: payload.notes,
      isDemo: false,
      createdAt: now
    };
    snap.saleInvoices.unshift(inv);

    for (const { p, ln, lineTotal } of resolved) {
      const prev = p.quantity;
      p.quantity -= ln.quantity;
      snap.saleItems.push({
        id: nextId(snap.saleItems),
        invoiceId: inv.id,
        productId: p.id,
        productName: p.name,
        sku: p.sku,
        quantity: ln.quantity,
        returnedQuantity: 0,
        unitPrice: p.sellingPrice,
        historicalCost: p.purchasePrice,
        discount: ln.lineDiscount,
        lineTotal
      });
      snap.stockMovements.unshift({
        id: nextId(snap.stockMovements),
        productId: p.id,
        productName: p.name,
        movementType: 'SALE',
        quantityDelta: -ln.quantity,
        previousQty: prev,
        newQty: p.quantity,
        reason: `فاتورة ${invNum}`,
        referenceId: invNum,
        userId: actor.id,
        userName: actor.fullName,
        isDemo: false,
        createdAt: now
      });
    }

    if (cust) {
      cust.totalPurchases += totalAmount;
      cust.outstandingBalance += remainingBalance;
    }

    const openShift = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (openShift) {
      openShift.cashSales += netCash;
      openShift.bankTransfers += rawBank;
      openShift.expectedClosingBalance =
        openShift.openingBalance +
        openShift.cashSales +
        openShift.cashDeposits -
        openShift.cashExpenses -
        openShift.cashWithdrawals -
        openShift.cashRefunds;
    }

    this.appendLog(snap, actor.id, actor.fullName, 'SALE_CHECKOUT', `${invNum}: ${totalAmount}`);
    await this.writeToIdb(snap);
    return inv;
  }

  async processReturn(sessionToken: string, payload: ReturnPayload): Promise<ReturnRecord> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['CANCEL_INVOICE']);
    const inv = snap.saleInvoices.find((i) => i.id === payload.invoiceId);
    if (!inv) throw new Error('الفاتورة غير موجودة');
    const now = Date.now();
    let totalRefund = 0;

    for (const ln of payload.lines.filter((x) => x.quantity > 0)) {
      const si = snap.saleItems.find((x) => x.id === ln.saleItemId);
      if (!si) throw new Error('صنف الفاتورة غير موجود');
      if (ln.quantity > si.quantity - si.returnedQuantity) throw new Error('الكمية المرتجعة تتجاوز المتاح');
      const unitEff = si.lineTotal / Math.max(1, si.quantity);
      totalRefund += unitEff * ln.quantity;
      si.returnedQuantity += ln.quantity;
      if (payload.restockAccepted) {
        const p = snap.products.find((x) => x.id === si.productId);
        if (p) {
          const prev = p.quantity;
          p.quantity += ln.quantity;
          snap.stockMovements.unshift({
            id: nextId(snap.stockMovements),
            productId: p.id,
            productName: p.name,
            movementType: 'RETURN',
            quantityDelta: ln.quantity,
            previousQty: prev,
            newQty: p.quantity,
            reason: `مرتجع ${inv.invoiceNumber}`,
            referenceId: inv.invoiceNumber,
            userId: actor.id,
            userName: actor.fullName,
            isDemo: false,
            createdAt: now
          });
        }
      }
    }

    const invItems = snap.saleItems.filter((x) => x.invoiceId === inv.id);
    inv.status = invItems.every((i) => i.returnedQuantity >= i.quantity) ? 'RETURNED' : 'PARTIAL_RETURN';

    const rec: ReturnRecord = {
      id: nextId(snap.returnRecords),
      returnNumber: `RET-${String(now).slice(-7)}`,
      originalInvoiceId: inv.id,
      originalInvoiceNumber: inv.invoiceNumber,
      customerId: inv.customerId,
      customerName: inv.customerName,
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
    snap.returnRecords.unshift(rec);

    if (payload.refundMethod === 'CASH') {
      const open = snap.cashShifts.find((s) => s.status === 'OPEN');
      if (open) {
        open.cashRefunds += totalRefund;
        open.expectedClosingBalance =
          open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
      }
    } else if (payload.refundMethod === 'STORE_CREDIT' && inv.customerId != null) {
      const cust = snap.customers.find((c) => c.id === inv.customerId);
      if (cust) cust.storeCredit += totalRefund;
    }

    this.appendLog(snap, actor.id, actor.fullName, 'RETURN', `${rec.returnNumber}: ${totalRefund}`);
    await this.writeToIdb(snap);
    return rec;
  }

  async addExpense(sessionToken: string, expense: Omit<Expense, 'id' | 'createdAt'>): Promise<Expense> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['VIEW_FINANCIALS']);
    const saved: Expense = {
      ...expense,
      userId: actor.id,
      userName: actor.fullName,
      id: nextId(snap.expenses),
      createdAt: Date.now()
    };
    snap.expenses.unshift(saved);
    if (saved.paidFromCashDrawer) {
      const open = snap.cashShifts.find((s) => s.status === 'OPEN');
      if (open) {
        open.cashExpenses += saved.amount;
        open.expectedClosingBalance =
          open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
      }
    }
    this.appendLog(snap, actor.id, actor.fullName, 'ADD_EXPENSE', `${saved.category}: ${saved.amount}`);
    await this.writeToIdb(snap);
    return saved;
  }

  async openCashShift(sessionToken: string, openingBalance: number, notes: string): Promise<CashShift> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['CREATE_INVOICE', 'VIEW_FINANCIALS']);
    if (snap.cashShifts.some((s) => s.status === 'OPEN')) throw new Error('توجد وردية مفتوحة بالفعل');
    const shift: CashShift = {
      id: nextId(snap.cashShifts),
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
      openedAt: Date.now(),
      closedAt: null
    };
    snap.cashShifts.unshift(shift);
    this.appendLog(snap, actor.id, actor.fullName, 'OPEN_SHIFT', `${openingBalance}`);
    await this.writeToIdb(snap);
    return shift;
  }

  async addCashMovement(sessionToken: string, type: CashMovementType, amount: number, reason: string): Promise<void> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['CREATE_INVOICE', 'VIEW_FINANCIALS']);
    const open = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (!open) throw new Error('لا توجد وردية مفتوحة');
    snap.cashMovements.unshift({
      id: nextId(snap.cashMovements),
      shiftId: open.id,
      type,
      amount,
      reason,
      userId: actor.id,
      userName: actor.fullName,
      createdAt: Date.now()
    });
    if (type === 'DEPOSIT') open.cashDeposits += amount;
    else open.cashWithdrawals += amount;
    open.expectedClosingBalance =
      open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
    this.appendLog(snap, actor.id, actor.fullName, `CASH_${type}`, `${amount}: ${reason}`);
    await this.writeToIdb(snap);
  }

  async closeCashShift(sessionToken: string, actualBalance: number, notes: string): Promise<CashShift> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['CREATE_INVOICE', 'VIEW_FINANCIALS']);
    const open = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (!open) throw new Error('لا توجد وردية مفتوحة');
    open.closedByUserId = actor.id;
    open.closedByName = actor.fullName;
    open.actualClosingBalance = actualBalance;
    open.difference = actualBalance - open.expectedClosingBalance;
    open.status = 'CLOSED';
    open.notes = notes || open.notes;
    open.closedAt = Date.now();
    this.appendLog(snap, actor.id, actor.fullName, 'CLOSE_SHIFT', `Actual: ${actualBalance}`);
    await this.writeToIdb(snap);
    return open;
  }

  async saveUser(sessionToken: string, input: UserSaveInput): Promise<UserAccount> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['USER_MANAGEMENT', 'EMPLOYEE_MANAGEMENT']);
    const canManageUsers = hasPermission(actor, 'USER_MANAGEMENT');
    const cleanUsername = input.username.trim();
    const uErr = validateUsername(cleanUsername);
    if (uErr) throw new Error(uErr);
    if (!input.fullName.trim()) throw new Error('الاسم الكامل مطلوب / Full name is required');

    const dup = snap.users.find((u) => u.username.toLowerCase() === cleanUsername.toLowerCase() && u.id !== input.id);
    if (dup) throw new Error('اسم المستخدم مستخدم بالفعل / Username already exists');

    const now = Date.now();
    const effectivePerms =
      input.role === 'ADMIN'
        ? [...ASSIGNABLE_PERMISSIONS]
        : normalizePermissions(input.permissions.length > 0 ? input.permissions : defaultPermissionsForRole(input.role));

    if (!input.id) {
      if (!canManageUsers) throw new Error('إنشاء حسابات جديدة يتطلب صلاحية إدارة المستخدمين');
      const pw = input.plainPassword?.trim() ?? '';
      const pErr = validatePasswordStrength(pw);
      if (pErr) throw new Error(pErr);
      const saved: UserAccount = {
        id: nextId(snap.users),
        username: cleanUsername,
        fullName: input.fullName.trim(),
        passwordHash: await hashPasswordWeb(pw),
        role: input.role,
        permissions: effectivePerms,
        isActive: input.isActive,
        employeeTitle: (input.employeeTitle ?? '').trim(),
        department: (input.department ?? '').trim(),
        phone: (input.phone ?? '').trim(),
        hireDate: input.hireDate ?? now,
        salary: Number(input.salary ?? 0),
        notes: (input.notes ?? '').trim(),
        tokenVersion: 1,
        createdAt: now,
        updatedAt: now
      };
      snap.users.push(saved);
      this.appendLog(snap, actor.id, actor.fullName, 'CREATE_USER', `${cleanUsername} (${input.role})`);
      await this.writeToIdb(snap);
      return sanitizeUserAccount(saved);
    }

    const idx = snap.users.findIndex((u) => u.id === input.id);
    if (idx < 0) throw new Error('المستخدم غير موجود');
    const existing = snap.users[idx];

    const securityChanged =
      existing.username.toLowerCase() !== cleanUsername.toLowerCase() ||
      existing.role !== input.role ||
      existing.permissions.join(',') !== effectivePerms.join(',') ||
      existing.isActive !== input.isActive ||
      Boolean(input.plainPassword && input.plainPassword.trim().length > 0);

    if (!canManageUsers && securityChanged) {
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
    const activeAdmins = snap.users.filter((u) => u.role === 'ADMIN' && u.isActive).length;
    if (existing.role === 'ADMIN' && existing.isActive && (!input.isActive || input.role !== 'ADMIN') && activeAdmins <= 1) {
      throw new Error('لا يمكن تعطيل أو تغيير دور آخر مدير نظام نشط / Cannot remove the last active Admin');
    }

    let nextHash = existing.passwordHash;
    if (input.plainPassword && input.plainPassword.trim().length > 0) {
      const pErr = validatePasswordStrength(input.plainPassword.trim());
      if (pErr) throw new Error(pErr);
      nextHash = await hashPasswordWeb(input.plainPassword.trim());
    }

    const updated: UserAccount = {
      ...existing,
      username: cleanUsername,
      fullName: input.fullName.trim(),
      passwordHash: nextHash,
      role: input.role,
      permissions: effectivePerms,
      isActive: input.isActive,
      employeeTitle: (input.employeeTitle ?? existing.employeeTitle).trim(),
      department: (input.department ?? existing.department).trim(),
      phone: (input.phone ?? existing.phone).trim(),
      hireDate: input.hireDate !== undefined ? input.hireDate : existing.hireDate,
      salary: hasPermission(actor, 'VIEW_FINANCIALS') || actor.role === 'ADMIN' ? Number(input.salary ?? existing.salary) : existing.salary,
      notes: (input.notes ?? existing.notes).trim(),
      tokenVersion: securityChanged ? existing.tokenVersion + 1 : existing.tokenVersion,
      updatedAt: now
    };
    snap.users[idx] = updated;
    this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_USER', `${cleanUsername} (${input.role})`);
    await this.writeToIdb(snap);
    return sanitizeUserAccount(updated);
  }

  async toggleUserActiveStatus(sessionToken: string, targetUserId: number): Promise<UserAccount> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['USER_MANAGEMENT']);
    const idx = snap.users.findIndex((u) => u.id === targetUserId);
    if (idx < 0) throw new Error('المستخدم غير موجود');
    const target = snap.users[idx];
    if (target.id === actor.id) {
      throw new Error('لا يمكنك تعطيل حسابك النشط حالياً / Cannot disable your own active account');
    }
    const activeAdmins = snap.users.filter((u) => u.role === 'ADMIN' && u.isActive).length;
    if (target.role === 'ADMIN' && target.isActive && activeAdmins <= 1) {
      throw new Error('لا يمكن تعطيل آخر مدير نظام نشط / Cannot disable the last active Admin');
    }
    target.isActive = !target.isActive;
    target.tokenVersion += 1;
    target.updatedAt = Date.now();
    this.appendLog(snap, actor.id, actor.fullName, target.isActive ? 'ACTIVATE_USER' : 'DISABLE_USER', target.username);
    await this.writeToIdb(snap);
    return sanitizeUserAccount(target);
  }

  async saveRolePermissionTemplates(
    sessionToken: string,
    templates: Record<UserRole, GranularPermission[]>,
    syncExistingRoleUsers = true
  ): Promise<StoreSettings> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['USER_MANAGEMENT']);
    const json = serializeRolePermissionsTemplates(templates);
    const parsed = parseRolePermissionsTemplates(json);
    snap.settings.rolePermissionsJson = json;
    if (syncExistingRoleUsers) {
      const now = Date.now();
      for (const u of snap.users) {
        if (u.role === 'ADMIN') continue;
        u.permissions = [...parsed[u.role]];
        u.tokenVersion += 1;
        u.updatedAt = now;
      }
    }
    this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_ROLE_TEMPLATES', 'تحديث قوالب صلاحيات الأدوار');
    await this.writeToIdb(snap);
    return snap.settings;
  }

  async updateSettings(sessionToken: string, settings: StoreSettings): Promise<StoreSettings> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['SETTINGS']);
    snap.settings = {
      ...settings,
      rolePermissionsJson: settings.rolePermissionsJson ?? snap.settings.rolePermissionsJson ?? ''
    };
    this.appendLog(snap, actor.id, actor.fullName, 'UPDATE_SETTINGS', 'تحديث إعدادات المتجر');
    await this.writeToIdb(snap);
    return snap.settings;
  }

  async resetDemoData(sessionToken: string, adminPassword: string): Promise<AppSnapshot> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = await this.verifyAdminWithPassword(snap, sessionToken, adminPassword, 'DATA_WIPE', 'DATA_WIPE_DENIED');
    const fresh = createDemoSnapshot(true);
    // Preserve current users (especially modified Admin credentials) and settings templates!
    fresh.users = snap.users;
    fresh.settings = { ...snap.settings, demoModeEnabled: true };
    fresh.activityLogs = snap.activityLogs;
    this.appendLog(fresh, actor.id, actor.fullName, 'DATA_WIPE_RESET', 'إعادة ضبط البيانات التجريبية بتأكيد المدير');
    await this.writeToIdb(fresh);
    return redactSnapshotForUser(fresh, actor);
  }

  async clearDemoData(sessionToken: string, adminPassword: string): Promise<AppSnapshot> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = await this.verifyAdminWithPassword(snap, sessionToken, adminPassword, 'DATA_WIPE', 'DATA_WIPE_DENIED');
    snap.products = snap.products.filter((p) => !p.isDemo);
    snap.suppliers = snap.suppliers.filter((s) => !s.isDemo);
    snap.customers = snap.customers.filter((c) => !c.isDemo);
    const demoInvIds = new Set(snap.saleInvoices.filter((i) => i.isDemo).map((i) => i.id));
    snap.saleInvoices = snap.saleInvoices.filter((i) => !i.isDemo);
    snap.saleItems = snap.saleItems.filter((i) => !demoInvIds.has(i.invoiceId));
    snap.stockMovements = snap.stockMovements.filter((m) => !m.isDemo);
    snap.expenses = snap.expenses.filter((e) => !e.isDemo);
    snap.cashShifts = snap.cashShifts.filter((s) => !s.isDemo);
    snap.settings.demoModeEnabled = false;
    this.appendLog(snap, actor.id, actor.fullName, 'DATA_WIPE_CLEAR', 'مسح البيانات التجريبية بتأكيد المدير');
    await this.writeToIdb(snap);
    return redactSnapshotForUser(snap, actor);
  }

  async exportBackupJson(sessionToken: string): Promise<string> {
    const snap = structuredClone(await this.getRawSnapshot());
    const actor = this.requireActiveActor(snap, sessionToken, ['BACKUP_MANAGEMENT']);
    snap.settings.lastBackupAt = Date.now();
    this.appendLog(snap, actor.id, actor.fullName, 'EXPORT_BACKUP', `تصدير نسخة احتياطية (${snap.products.length} منتج)`);
    await this.writeToIdb(snap);
    const checksum = await sha256Hex(JSON.stringify(snap));
    return JSON.stringify({ checksum, payload: snap }, null, 2);
  }

  async restoreBackupJson(sessionToken: string, json: string, adminPassword: string): Promise<AppSnapshot> {
    const current = structuredClone(await this.getRawSnapshot());
    const actor = await this.verifyAdminWithPassword(current, sessionToken, adminPassword, 'BACKUP_MANAGEMENT', 'RESTORE_BACKUP_DENIED');
    const parsed = JSON.parse(json) as { checksum: string; payload: AppSnapshot };
    const actual = await sha256Hex(JSON.stringify(parsed.payload));
    if (actual !== parsed.checksum) throw new Error('فشل التحقق من سلامة النسخة الاحتياطية');
    const upgraded = await this.upgradeSnapshotSchema(parsed.payload);
    this.appendLog(upgraded, actor.id, actor.fullName, 'RESTORE_BACKUP', `تمت الاستعادة (${upgraded.products.length} منتج)`);
    await this.writeToIdb(upgraded);
    return redactSnapshotForUser(upgraded, actor);
  }
}
