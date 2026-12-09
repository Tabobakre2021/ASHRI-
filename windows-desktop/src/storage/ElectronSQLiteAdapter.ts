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

declare global {
  interface Window {
    ashriElectron?: {
      initialize: () => Promise<AppSnapshot>;
      getSnapshot: () => Promise<AppSnapshot>;
      saveProduct: (product: Omit<Product, 'id' | 'createdAt'> & { id?: number }, userId: number) => Promise<Product>;
      toggleArchiveProduct: (productId: number, userId: number) => Promise<void>;
      adjustStock: (productId: number, newQty: number, reason: string, userId: number) => Promise<void>;
      saveCategory: (category: Omit<Category, 'id' | 'createdAt'> & { id?: number }) => Promise<Category>;
      toggleArchiveCategory: (categoryId: number) => Promise<void>;
      saveSupplier: (supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }) => Promise<Supplier>;
      confirmPurchase: (payload: PurchasePayload) => Promise<PurchaseInvoice>;
      saveCustomer: (customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }) => Promise<Customer>;
      settleCustomerBalance: (customerId: number, amount: number, userId: number) => Promise<void>;
      completeSale: (payload: CheckoutPayload) => Promise<SaleInvoice>;
      processReturn: (payload: ReturnPayload) => Promise<ReturnRecord>;
      addExpense: (expense: Omit<Expense, 'id' | 'createdAt'>) => Promise<Expense>;
      openCashShift: (openingBalance: number, notes: string, userId: number) => Promise<CashShift>;
      addCashMovement: (type: CashMovementType, amount: number, reason: string, userId: number) => Promise<void>;
      closeCashShift: (actualBalance: number, notes: string, userId: number) => Promise<CashShift>;
      saveUser: (user: Omit<UserAccount, 'id' | 'createdAt' | 'passwordHash'> & { id?: number; plainPassword?: string }, actorId: number) => Promise<UserAccount>;
      authenticateUser: (username: string, password: string) => Promise<UserAccount | null>;
      updateSettings: (settings: StoreSettings, actorId: number) => Promise<StoreSettings>;
      resetDemoData: () => Promise<AppSnapshot>;
      clearDemoData: () => Promise<AppSnapshot>;
      exportBackupWithDialog: () => Promise<{ savedPath: string | null }>;
      restoreBackupWithDialog: () => Promise<AppSnapshot | null>;
      printReceiptHtml: (html: string) => Promise<void>;
    };
  }
}

export class ElectronSQLiteAdapter implements IStorageAdapter {
  private get api() {
    if (!window.ashriElectron) throw new Error('Electron IPC bridge is unavailable');
    return window.ashriElectron;
  }

  initialize = () => this.api.initialize();
  getSnapshot = () => this.api.getSnapshot();
  saveProduct = (p: Omit<Product, 'id' | 'createdAt'> & { id?: number }, userId: number) => this.api.saveProduct(p, userId);
  toggleArchiveProduct = (productId: number, userId: number) => this.api.toggleArchiveProduct(productId, userId);
  adjustStock = (productId: number, newQty: number, reason: string, userId: number) => this.api.adjustStock(productId, newQty, reason, userId);
  saveCategory = (category: Omit<Category, 'id' | 'createdAt'> & { id?: number }) => this.api.saveCategory(category);
  toggleArchiveCategory = (categoryId: number) => this.api.toggleArchiveCategory(categoryId);
  saveSupplier = (supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }) => this.api.saveSupplier(supplier);
  confirmPurchase = (payload: PurchasePayload) => this.api.confirmPurchase(payload);
  saveCustomer = (customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }) => this.api.saveCustomer(customer);
  settleCustomerBalance = (customerId: number, amount: number, userId: number) => this.api.settleCustomerBalance(customerId, amount, userId);
  completeSale = (payload: CheckoutPayload) => this.api.completeSale(payload);
  processReturn = (payload: ReturnPayload) => this.api.processReturn(payload);
  addExpense = (expense: Omit<Expense, 'id' | 'createdAt'>) => this.api.addExpense(expense);
  openCashShift = (openingBalance: number, notes: string, userId: number) => this.api.openCashShift(openingBalance, notes, userId);
  addCashMovement = (type: CashMovementType, amount: number, reason: string, userId: number) => this.api.addCashMovement(type, amount, reason, userId);
  closeCashShift = (actualBalance: number, notes: string, userId: number) => this.api.closeCashShift(actualBalance, notes, userId);
  saveUser = (user: Omit<UserAccount, 'id' | 'createdAt' | 'passwordHash'> & { id?: number; plainPassword?: string }, actorId: number) => this.api.saveUser(user, actorId);
  authenticateUser = (username: string, password: string) => this.api.authenticateUser(username, password);
  updateSettings = (settings: StoreSettings, actorId: number) => this.api.updateSettings(settings, actorId);
  resetDemoData = () => this.api.resetDemoData();
  clearDemoData = () => this.api.clearDemoData();
  exportBackupJson = async () => {
    await this.api.exportBackupWithDialog();
    return '';
  };
  restoreBackupJson = async () => {
    const res = await this.api.restoreBackupWithDialog();
    return res ?? this.getSnapshot();
  };
}
