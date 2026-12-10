import type {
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
  PdfSaveResult,
  PrintReceiptOptions,
  PrintResult,
  PrinterFormat,
  PrinterInfo,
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

declare global {
  interface Window {
    ashriElectron?: {
      initialize: () => Promise<void>;
      login: (username: string, password: string) => Promise<AuthLoginResult>;
      logout: (sessionToken: string) => Promise<void>;
      validateSession: (sessionToken: string) => Promise<UserAccount | null>;
      getAuthorizedSnapshot: (sessionToken: string) => Promise<AppSnapshot>;
      getSaleItemsByInvoiceId: (sessionToken: string, invoiceId: number) => Promise<SaleItem[]>;
      saveProduct: (sessionToken: string, product: Omit<Product, 'id' | 'createdAt'> & { id?: number }) => Promise<Product>;
      toggleArchiveProduct: (sessionToken: string, productId: number) => Promise<void>;
      adjustStock: (sessionToken: string, productId: number, newQty: number, reason: string) => Promise<void>;
      saveCategory: (sessionToken: string, category: Omit<Category, 'id' | 'createdAt'> & { id?: number }) => Promise<Category>;
      toggleArchiveCategory: (sessionToken: string, categoryId: number) => Promise<void>;
      saveSupplier: (sessionToken: string, supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }) => Promise<Supplier>;
      confirmPurchase: (sessionToken: string, payload: PurchasePayload) => Promise<PurchaseInvoice>;
      saveCustomer: (sessionToken: string, customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }) => Promise<Customer>;
      settleCustomerBalance: (sessionToken: string, customerId: number, amount: number) => Promise<void>;
      completeSale: (sessionToken: string, payload: CheckoutPayload) => Promise<SaleInvoice>;
      processReturn: (sessionToken: string, payload: ReturnPayload) => Promise<ReturnRecord>;
      addExpense: (sessionToken: string, expense: Omit<Expense, 'id' | 'createdAt'>) => Promise<Expense>;
      openCashShift: (sessionToken: string, openingBalance: number, notes: string) => Promise<CashShift>;
      addCashMovement: (sessionToken: string, type: CashMovementType, amount: number, reason: string) => Promise<void>;
      closeCashShift: (sessionToken: string, actualBalance: number, notes: string) => Promise<CashShift>;
      saveUser: (sessionToken: string, user: UserSaveInput) => Promise<UserAccount>;
      toggleUserActiveStatus: (sessionToken: string, targetUserId: number) => Promise<UserAccount>;
      saveRolePermissionTemplates: (
        sessionToken: string,
        templates: Record<UserRole, GranularPermission[]>,
        syncExistingRoleUsers?: boolean
      ) => Promise<StoreSettings>;
      updateSettings: (sessionToken: string, settings: StoreSettings) => Promise<StoreSettings>;
      resetDemoData: (sessionToken: string, adminPassword: string) => Promise<AppSnapshot>;
      clearDemoData: (sessionToken: string, adminPassword: string) => Promise<AppSnapshot>;
      exportBackupWithDialog: (sessionToken: string) => Promise<{ savedPath: string | null }>;
      restoreBackupWithDialog: (sessionToken: string, adminPassword: string) => Promise<AppSnapshot | null>;
      getPrinters: () => Promise<PrinterInfo[]>;
      printReceiptHtml: (html: string, options?: PrintReceiptOptions) => Promise<PrintResult>;
      saveReceiptPdf: (html: string, suggestedName: string, format?: PrinterFormat) => Promise<PdfSaveResult>;
    };
  }
}

export class ElectronSQLiteAdapter implements IStorageAdapter {
  private get api() {
    if (!window.ashriElectron) throw new Error('Electron IPC bridge is unavailable');
    return window.ashriElectron;
  }

  initialize = () => this.api.initialize();
  login = (username: string, password: string) => this.api.login(username, password);
  logout = (sessionToken: string) => this.api.logout(sessionToken);
  validateSession = (sessionToken: string) => this.api.validateSession(sessionToken);
  getAuthorizedSnapshot = (sessionToken: string) => this.api.getAuthorizedSnapshot(sessionToken);
  getSaleItemsByInvoiceId = (sessionToken: string, invoiceId: number) => this.api.getSaleItemsByInvoiceId(sessionToken, invoiceId);
  saveProduct = (sessionToken: string, p: Omit<Product, 'id' | 'createdAt'> & { id?: number }) => this.api.saveProduct(sessionToken, p);
  toggleArchiveProduct = (sessionToken: string, productId: number) => this.api.toggleArchiveProduct(sessionToken, productId);
  adjustStock = (sessionToken: string, productId: number, newQty: number, reason: string) =>
    this.api.adjustStock(sessionToken, productId, newQty, reason);
  saveCategory = (sessionToken: string, category: Omit<Category, 'id' | 'createdAt'> & { id?: number }) =>
    this.api.saveCategory(sessionToken, category);
  toggleArchiveCategory = (sessionToken: string, categoryId: number) => this.api.toggleArchiveCategory(sessionToken, categoryId);
  saveSupplier = (sessionToken: string, supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }) =>
    this.api.saveSupplier(sessionToken, supplier);
  confirmPurchase = (sessionToken: string, payload: PurchasePayload) => this.api.confirmPurchase(sessionToken, payload);
  saveCustomer = (sessionToken: string, customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }) =>
    this.api.saveCustomer(sessionToken, customer);
  settleCustomerBalance = (sessionToken: string, customerId: number, amount: number) =>
    this.api.settleCustomerBalance(sessionToken, customerId, amount);
  completeSale = (sessionToken: string, payload: CheckoutPayload) => this.api.completeSale(sessionToken, payload);
  processReturn = (sessionToken: string, payload: ReturnPayload) => this.api.processReturn(sessionToken, payload);
  addExpense = (sessionToken: string, expense: Omit<Expense, 'id' | 'createdAt'>) => this.api.addExpense(sessionToken, expense);
  openCashShift = (sessionToken: string, openingBalance: number, notes: string) =>
    this.api.openCashShift(sessionToken, openingBalance, notes);
  addCashMovement = (sessionToken: string, type: CashMovementType, amount: number, reason: string) =>
    this.api.addCashMovement(sessionToken, type, amount, reason);
  closeCashShift = (sessionToken: string, actualBalance: number, notes: string) =>
    this.api.closeCashShift(sessionToken, actualBalance, notes);
  saveUser = (sessionToken: string, user: UserSaveInput) => this.api.saveUser(sessionToken, user);
  toggleUserActiveStatus = (sessionToken: string, targetUserId: number) => this.api.toggleUserActiveStatus(sessionToken, targetUserId);
  saveRolePermissionTemplates = (
    sessionToken: string,
    templates: Record<UserRole, GranularPermission[]>,
    syncExistingRoleUsers = true
  ) => this.api.saveRolePermissionTemplates(sessionToken, templates, syncExistingRoleUsers);
  updateSettings = (sessionToken: string, settings: StoreSettings) => this.api.updateSettings(sessionToken, settings);
  resetDemoData = (sessionToken: string, adminPassword: string) => this.api.resetDemoData(sessionToken, adminPassword);
  clearDemoData = (sessionToken: string, adminPassword: string) => this.api.clearDemoData(sessionToken, adminPassword);
  exportBackupJson = async (sessionToken: string) => {
    await this.api.exportBackupWithDialog(sessionToken);
    return '';
  };
  restoreBackupJson = async (sessionToken: string, _json: string, adminPassword: string) => {
    const res = await this.api.restoreBackupWithDialog(sessionToken, adminPassword);
    return res ?? this.api.getAuthorizedSnapshot(sessionToken);
  };
}
