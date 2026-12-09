import { createDemoSnapshot, sha256Hex } from './DemoSeeder';
import type {
  AppSnapshot,
  CashMovementType,
  CashShift,
  Category,
  CheckoutPayload,
  Customer,
  Expense,
  IStorageAdapter,
  Product,
  PurchaseInvoice,
  PurchasePayload,
  ReturnPayload,
  ReturnRecord,
  SaleInvoice,
  StoreSettings,
  Supplier,
  UserAccount
} from './types';

const DB_NAME = 'ashri_boutique_db';
const STORE_NAME = 'snapshot_store';
const SNAPSHOT_KEY = 'current_snapshot';

function nextId(items: Array<{ id: number }>): number {
  return items.reduce((m, x) => (x.id > m ? x.id : m), 0) + 1;
}

export class BrowserStorageAdapter implements IStorageAdapter {
  private cache: AppSnapshot | null = null;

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

  async initialize(): Promise<AppSnapshot> {
    const existing = await this.readFromIdb();
    if (existing) {
      this.cache = existing;
      return existing;
    }
    const seeded = createDemoSnapshot(true);
    return this.writeToIdb(seeded);
  }

  async getSnapshot(): Promise<AppSnapshot> {
    if (this.cache) return this.cache;
    return this.initialize();
  }

  async saveProduct(product: Omit<Product, 'id' | 'createdAt'> & { id?: number }, userId: number): Promise<Product> {
    const snap = structuredClone(await this.getSnapshot());
    const barcode = product.barcode.trim();
    const dup = snap.products.find((p) => p.barcode === barcode && p.id !== product.id);
    if (dup) throw new Error(`الباركود مسجل مسبقاً للمنتج: ${dup.name}`);
    const now = Date.now();
    const userName = snap.users.find((u) => u.id === userId)?.fullName ?? 'Admin';
    let saved: Product;
    if (!product.id) {
      saved = { ...product, barcode, id: nextId(snap.products), createdAt: now };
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
        userId,
        userName,
        isDemo: false,
        createdAt: now
      });
    } else {
      const idx = snap.products.findIndex((p) => p.id === product.id);
      if (idx < 0) throw new Error('المنتج غير موجود');
      const prev = snap.products[idx];
      saved = { ...prev, ...product, barcode };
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
          userId,
          userName,
          isDemo: false,
          createdAt: now
        });
      }
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async toggleArchiveProduct(productId: number): Promise<void> {
    const snap = structuredClone(await this.getSnapshot());
    snap.products = snap.products.map((p) => (p.id === productId ? { ...p, isArchived: !p.isArchived } : p));
    await this.writeToIdb(snap);
  }

  async adjustStock(productId: number, newQty: number, reason: string, userId: number): Promise<void> {
    const snap = structuredClone(await this.getSnapshot());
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
      userId,
      userName: snap.users.find((u) => u.id === userId)?.fullName ?? 'Admin',
      isDemo: false,
      createdAt: Date.now()
    });
    await this.writeToIdb(snap);
  }

  async saveCategory(category: Omit<Category, 'id' | 'createdAt'> & { id?: number }): Promise<Category> {
    const snap = structuredClone(await this.getSnapshot());
    let saved: Category;
    if (!category.id) {
      saved = { ...category, id: nextId(snap.categories), createdAt: Date.now() };
      snap.categories.push(saved);
    } else {
      const idx = snap.categories.findIndex((c) => c.id === category.id);
      saved = { ...snap.categories[idx], ...category };
      snap.categories[idx] = saved;
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async toggleArchiveCategory(categoryId: number): Promise<void> {
    const snap = structuredClone(await this.getSnapshot());
    snap.categories = snap.categories.map((c) => (c.id === categoryId ? { ...c, isArchived: !c.isArchived } : c));
    await this.writeToIdb(snap);
  }

  async saveSupplier(supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }): Promise<Supplier> {
    const snap = structuredClone(await this.getSnapshot());
    let saved: Supplier;
    if (!supplier.id) {
      saved = { ...supplier, id: nextId(snap.suppliers), createdAt: Date.now() };
      snap.suppliers.push(saved);
    } else {
      const idx = snap.suppliers.findIndex((s) => s.id === supplier.id);
      saved = { ...snap.suppliers[idx], ...supplier };
      snap.suppliers[idx] = saved;
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async confirmPurchase(payload: PurchasePayload): Promise<PurchaseInvoice> {
    const snap = structuredClone(await this.getSnapshot());
    const sup = snap.suppliers.find((s) => s.id === payload.supplierId);
    if (!sup) throw new Error('المورد غير موجود');
    const now = Date.now();
    const totalAmount = payload.lines.reduce((s, l) => s + l.quantity * l.unitCost, 0);
    const remainingBalance = Math.max(0, totalAmount - payload.paidAmount);
    const userName = snap.users.find((u) => u.id === payload.userId)?.fullName ?? 'Admin';
    const inv: PurchaseInvoice = {
      id: nextId(snap.purchaseInvoices),
      invoiceNumber: payload.invoiceNumber,
      supplierId: sup.id,
      supplierName: sup.name,
      totalAmount,
      paidAmount: payload.paidAmount,
      remainingBalance,
      notes: payload.notes,
      userId: payload.userId,
      userName,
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
        userId: payload.userId,
        userName,
        isDemo: false,
        createdAt: now
      });
    }
    sup.totalSupplied += totalAmount;
    sup.balanceDue += remainingBalance;
    await this.writeToIdb(snap);
    return inv;
  }

  async saveCustomer(customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }): Promise<Customer> {
    const snap = structuredClone(await this.getSnapshot());
    let saved: Customer;
    if (!customer.id) {
      saved = { ...customer, id: nextId(snap.customers), createdAt: Date.now() };
      snap.customers.push(saved);
    } else {
      const idx = snap.customers.findIndex((c) => c.id === customer.id);
      saved = { ...snap.customers[idx], ...customer };
      snap.customers[idx] = saved;
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async settleCustomerBalance(customerId: number, amount: number): Promise<void> {
    const snap = structuredClone(await this.getSnapshot());
    const c = snap.customers.find((x) => x.id === customerId);
    if (!c) throw new Error('العميل غير موجود');
    c.outstandingBalance = Math.max(0, c.outstandingBalance - amount);
    const open = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (open) {
      open.cashDeposits += amount;
      open.expectedClosingBalance = open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
    }
    await this.writeToIdb(snap);
  }

  async completeSale(payload: CheckoutPayload): Promise<SaleInvoice> {
    const snap = structuredClone(await this.getSnapshot());
    if (payload.lines.length === 0) throw new Error('السلة فارغة');
    const now = Date.now();
    const invNum = `INV-${String(now).slice(-8)}`;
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
    const cashierName = snap.users.find((u) => u.id === payload.cashierId)?.fullName ?? 'Cashier';
    const inv: SaleInvoice = {
      id: nextId(snap.saleInvoices),
      invoiceNumber: invNum,
      customerId: cust?.id ?? null,
      customerName: cust?.name ?? 'عميل نقدي',
      cashierId: payload.cashierId,
      cashierName,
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
        historicalCost: p.purchasePrice, // Preserves historical purchase cost!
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
        userId: payload.cashierId,
        userName: cashierName,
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
      openShift.expectedClosingBalance = openShift.openingBalance + openShift.cashSales + openShift.cashDeposits - openShift.cashExpenses - openShift.cashWithdrawals - openShift.cashRefunds;
    }

    await this.writeToIdb(snap);
    return inv;
  }

  async processReturn(payload: ReturnPayload): Promise<ReturnRecord> {
    const snap = structuredClone(await this.getSnapshot());
    const inv = snap.saleInvoices.find((i) => i.id === payload.invoiceId);
    if (!inv) throw new Error('الفاتورة غير موجودة');
    const now = Date.now();
    const userName = snap.users.find((u) => u.id === payload.userId)?.fullName ?? 'Admin';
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
            userId: payload.userId,
            userName,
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
      userId: payload.userId,
      userName,
      isDemo: false,
      createdAt: now
    };
    snap.returnRecords.unshift(rec);

    if (payload.refundMethod === 'CASH') {
      const open = snap.cashShifts.find((s) => s.status === 'OPEN');
      if (open) {
        open.cashRefunds += totalRefund;
        open.expectedClosingBalance = open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
      }
    } else if (payload.refundMethod === 'STORE_CREDIT' && inv.customerId != null) {
      const cust = snap.customers.find((c) => c.id === inv.customerId);
      if (cust) cust.storeCredit += totalRefund;
    }
    await this.writeToIdb(snap);
    return rec;
  }

  async addExpense(expense: Omit<Expense, 'id' | 'createdAt'>): Promise<Expense> {
    const snap = structuredClone(await this.getSnapshot());
    const saved: Expense = { ...expense, id: nextId(snap.expenses), createdAt: Date.now() };
    snap.expenses.unshift(saved);
    if (saved.paidFromCashDrawer) {
      const open = snap.cashShifts.find((s) => s.status === 'OPEN');
      if (open) {
        open.cashExpenses += saved.amount;
        open.expectedClosingBalance = open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
      }
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async openCashShift(openingBalance: number, notes: string, userId: number): Promise<CashShift> {
    const snap = structuredClone(await this.getSnapshot());
    if (snap.cashShifts.some((s) => s.status === 'OPEN')) throw new Error('توجد وردية مفتوحة بالفعل');
    const shift: CashShift = {
      id: nextId(snap.cashShifts),
      openedByUserId: userId,
      openedByName: snap.users.find((u) => u.id === userId)?.fullName ?? 'Admin',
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
    await this.writeToIdb(snap);
    return shift;
  }

  async addCashMovement(type: CashMovementType, amount: number, reason: string, userId: number): Promise<void> {
    const snap = structuredClone(await this.getSnapshot());
    const open = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (!open) throw new Error('لا توجد وردية مفتوحة');
    snap.cashMovements.unshift({
      id: nextId(snap.cashMovements),
      shiftId: open.id,
      type,
      amount,
      reason,
      userId,
      userName: snap.users.find((u) => u.id === userId)?.fullName ?? 'Admin',
      createdAt: Date.now()
    });
    if (type === 'DEPOSIT') open.cashDeposits += amount;
    else open.cashWithdrawals += amount;
    open.expectedClosingBalance = open.openingBalance + open.cashSales + open.cashDeposits - open.cashExpenses - open.cashWithdrawals - open.cashRefunds;
    await this.writeToIdb(snap);
  }

  async closeCashShift(actualBalance: number, notes: string, userId: number): Promise<CashShift> {
    const snap = structuredClone(await this.getSnapshot());
    const open = snap.cashShifts.find((s) => s.status === 'OPEN');
    if (!open) throw new Error('لا توجد وردية مفتوحة');
    open.closedByUserId = userId;
    open.closedByName = snap.users.find((u) => u.id === userId)?.fullName ?? 'Admin';
    open.actualClosingBalance = actualBalance;
    open.difference = actualBalance - open.expectedClosingBalance;
    open.status = 'CLOSED';
    open.notes = notes || open.notes;
    open.closedAt = Date.now();
    await this.writeToIdb(snap);
    return open;
  }

  async saveUser(user: Omit<UserAccount, 'id' | 'createdAt' | 'passwordHash'> & { id?: number; plainPassword?: string }): Promise<UserAccount> {
    const snap = structuredClone(await this.getSnapshot());
    let saved: UserAccount;
    if (!user.id) {
      saved = {
        ...user,
        id: nextId(snap.users),
        passwordHash: user.plainPassword || '123456',
        createdAt: Date.now()
      };
      snap.users.push(saved);
    } else {
      const idx = snap.users.findIndex((u) => u.id === user.id);
      const existing = snap.users[idx];
      saved = {
        ...existing,
        ...user,
        passwordHash: user.plainPassword || existing.passwordHash
      };
      snap.users[idx] = saved;
    }
    await this.writeToIdb(snap);
    return saved;
  }

  async authenticateUser(username: string, password: string): Promise<UserAccount | null> {
    const snap = await this.getSnapshot();
    return snap.users.find((u) => u.username === username.trim() && u.isActive && u.passwordHash === password) ?? null;
  }

  async updateSettings(settings: StoreSettings): Promise<StoreSettings> {
    const snap = structuredClone(await this.getSnapshot());
    snap.settings = settings;
    await this.writeToIdb(snap);
    return settings;
  }

  async resetDemoData(): Promise<AppSnapshot> {
    const seeded = createDemoSnapshot(true);
    return this.writeToIdb(seeded);
  }

  async clearDemoData(): Promise<AppSnapshot> {
    const snap = structuredClone(await this.getSnapshot());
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
    return this.writeToIdb(snap);
  }

  async exportBackupJson(): Promise<string> {
    const snap = await this.getSnapshot();
    const checksum = await sha256Hex(JSON.stringify(snap));
    return JSON.stringify({ checksum, payload: snap }, null, 2);
  }

  async restoreBackupJson(json: string, _actorId?: number): Promise<AppSnapshot> {
    const parsed = JSON.parse(json) as { checksum: string; payload: AppSnapshot };
    const actual = await sha256Hex(JSON.stringify(parsed.payload));
    if (actual !== parsed.checksum) throw new Error('فشل التحقق من سلامة النسخة الاحتياطية');
    return this.writeToIdb(parsed.payload);
  }
}
