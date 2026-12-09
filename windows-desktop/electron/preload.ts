import { contextBridge, ipcRenderer } from 'electron';
import type {
  AppSnapshot,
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
  StoreSettings,
  Supplier,
  UserAccount
} from './types';

export interface AshriElectronAPI {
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
}

const api: AshriElectronAPI = {
  initialize: () => ipcRenderer.invoke('db:initialize'),
  getSnapshot: () => ipcRenderer.invoke('db:getSnapshot'),
  saveProduct: (product, userId) => ipcRenderer.invoke('db:saveProduct', product, userId),
  toggleArchiveProduct: (productId, userId) => ipcRenderer.invoke('db:toggleArchiveProduct', productId, userId),
  adjustStock: (productId, newQty, reason, userId) => ipcRenderer.invoke('db:adjustStock', productId, newQty, reason, userId),
  saveCategory: (category) => ipcRenderer.invoke('db:saveCategory', category),
  toggleArchiveCategory: (categoryId) => ipcRenderer.invoke('db:toggleArchiveCategory', categoryId),
  saveSupplier: (supplier) => ipcRenderer.invoke('db:saveSupplier', supplier),
  confirmPurchase: (payload) => ipcRenderer.invoke('db:confirmPurchase', payload),
  saveCustomer: (customer) => ipcRenderer.invoke('db:saveCustomer', customer),
  settleCustomerBalance: (customerId, amount, userId) => ipcRenderer.invoke('db:settleCustomerBalance', customerId, amount, userId),
  completeSale: (payload) => ipcRenderer.invoke('db:completeSale', payload),
  processReturn: (payload) => ipcRenderer.invoke('db:processReturn', payload),
  addExpense: (expense) => ipcRenderer.invoke('db:addExpense', expense),
  openCashShift: (openingBalance, notes, userId) => ipcRenderer.invoke('db:openCashShift', openingBalance, notes, userId),
  addCashMovement: (type, amount, reason, userId) => ipcRenderer.invoke('db:addCashMovement', type, amount, reason, userId),
  closeCashShift: (actualBalance, notes, userId) => ipcRenderer.invoke('db:closeCashShift', actualBalance, notes, userId),
  saveUser: (user, actorId) => ipcRenderer.invoke('db:saveUser', user, actorId),
  authenticateUser: (username, password) => ipcRenderer.invoke('db:authenticateUser', username, password),
  updateSettings: (settings, actorId) => ipcRenderer.invoke('db:updateSettings', settings, actorId),
  resetDemoData: () => ipcRenderer.invoke('db:resetDemoData'),
  clearDemoData: () => ipcRenderer.invoke('db:clearDemoData'),
  exportBackupWithDialog: () => ipcRenderer.invoke('app:exportBackup'),
  restoreBackupWithDialog: () => ipcRenderer.invoke('app:restoreBackup'),
  printReceiptHtml: (html) => ipcRenderer.invoke('app:printHtml', html)
};

contextBridge.exposeInMainWorld('ashriElectron', api);
