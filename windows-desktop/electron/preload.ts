import { contextBridge, ipcRenderer } from 'electron';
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

export interface AshriElectronAPI {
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
}

const api: AshriElectronAPI = {
  initialize: () => ipcRenderer.invoke('db:initialize'),
  login: (username, password) => ipcRenderer.invoke('auth:login', username, password),
  logout: (sessionToken) => ipcRenderer.invoke('auth:logout', sessionToken),
  validateSession: (sessionToken) => ipcRenderer.invoke('auth:validateSession', sessionToken),
  getAuthorizedSnapshot: (sessionToken) => ipcRenderer.invoke('db:getAuthorizedSnapshot', sessionToken),
  getSaleItemsByInvoiceId: (sessionToken, invoiceId) => ipcRenderer.invoke('db:getSaleItemsByInvoiceId', sessionToken, invoiceId),
  saveProduct: (sessionToken, product) => ipcRenderer.invoke('db:saveProduct', sessionToken, product),
  toggleArchiveProduct: (sessionToken, productId) => ipcRenderer.invoke('db:toggleArchiveProduct', sessionToken, productId),
  adjustStock: (sessionToken, productId, newQty, reason) => ipcRenderer.invoke('db:adjustStock', sessionToken, productId, newQty, reason),
  saveCategory: (sessionToken, category) => ipcRenderer.invoke('db:saveCategory', sessionToken, category),
  toggleArchiveCategory: (sessionToken, categoryId) => ipcRenderer.invoke('db:toggleArchiveCategory', sessionToken, categoryId),
  saveSupplier: (sessionToken, supplier) => ipcRenderer.invoke('db:saveSupplier', sessionToken, supplier),
  confirmPurchase: (sessionToken, payload) => ipcRenderer.invoke('db:confirmPurchase', sessionToken, payload),
  saveCustomer: (sessionToken, customer) => ipcRenderer.invoke('db:saveCustomer', sessionToken, customer),
  settleCustomerBalance: (sessionToken, customerId, amount) => ipcRenderer.invoke('db:settleCustomerBalance', sessionToken, customerId, amount),
  completeSale: (sessionToken, payload) => ipcRenderer.invoke('db:completeSale', sessionToken, payload),
  processReturn: (sessionToken, payload) => ipcRenderer.invoke('db:processReturn', sessionToken, payload),
  addExpense: (sessionToken, expense) => ipcRenderer.invoke('db:addExpense', sessionToken, expense),
  openCashShift: (sessionToken, openingBalance, notes) => ipcRenderer.invoke('db:openCashShift', sessionToken, openingBalance, notes),
  addCashMovement: (sessionToken, type, amount, reason) => ipcRenderer.invoke('db:addCashMovement', sessionToken, type, amount, reason),
  closeCashShift: (sessionToken, actualBalance, notes) => ipcRenderer.invoke('db:closeCashShift', sessionToken, actualBalance, notes),
  saveUser: (sessionToken, user) => ipcRenderer.invoke('db:saveUser', sessionToken, user),
  toggleUserActiveStatus: (sessionToken, targetUserId) => ipcRenderer.invoke('db:toggleUserActiveStatus', sessionToken, targetUserId),
  saveRolePermissionTemplates: (sessionToken, templates, syncExistingRoleUsers) =>
    ipcRenderer.invoke('db:saveRolePermissionTemplates', sessionToken, templates, syncExistingRoleUsers),
  updateSettings: (sessionToken, settings) => ipcRenderer.invoke('db:updateSettings', sessionToken, settings),
  resetDemoData: (sessionToken, adminPassword) => ipcRenderer.invoke('db:resetDemoData', sessionToken, adminPassword),
  clearDemoData: (sessionToken, adminPassword) => ipcRenderer.invoke('db:clearDemoData', sessionToken, adminPassword),
  exportBackupWithDialog: (sessionToken) => ipcRenderer.invoke('app:exportBackup', sessionToken),
  restoreBackupWithDialog: (sessionToken, adminPassword) => ipcRenderer.invoke('app:restoreBackup', sessionToken, adminPassword),
  getPrinters: () => ipcRenderer.invoke('app:getPrinters'),
  printReceiptHtml: (html, options) => ipcRenderer.invoke('app:printReceipt', html, options),
  saveReceiptPdf: (html, suggestedName, format) => ipcRenderer.invoke('app:saveReceiptPdf', html, suggestedName, format)
};

contextBridge.exposeInMainWorld('ashriElectron', api);
