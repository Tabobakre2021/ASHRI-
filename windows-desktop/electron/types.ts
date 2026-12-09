export type PaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'MIXED' | 'CREDIT';
export type InvoiceStatus = 'COMPLETED' | 'PARTIAL_RETURN' | 'RETURNED';
export type MovementType = 'INITIAL' | 'SALE' | 'PURCHASE' | 'RETURN' | 'ADJUSTMENT';
export type RefundMethod = 'CASH' | 'STORE_CREDIT' | 'EXCHANGE';
export type ExpenseCategory = 'RENT' | 'ELECTRICITY' | 'WATER' | 'SALARIES' | 'TRANSPORTATION' | 'MAINTENANCE' | 'OTHER';
export type ShiftStatus = 'OPEN' | 'CLOSED';
export type CashMovementType = 'DEPOSIT' | 'WITHDRAWAL';
export type UserRole = 'ADMIN' | 'MANAGER' | 'CASHIER';
export type PrinterFormat = 'THERMAL_58MM' | 'THERMAL_80MM' | 'A4';

export type AppPermission =
  | 'SALES'
  | 'PRODUCTS'
  | 'INVENTORY'
  | 'PURCHASES'
  | 'EXPENSES'
  | 'REPORTS'
  | 'PROFIT_VISIBILITY'
  | 'USER_MANAGEMENT'
  | 'SETTINGS';

export interface Category {
  id: number;
  nameAr: string;
  nameEn: string;
  iconKey: string;
  isArchived: boolean;
  isDemo: boolean;
  createdAt: number;
}

export interface Product {
  id: number;
  name: string;
  nameEn: string;
  sku: string;
  barcode: string;
  categoryId: number;
  brand: string;
  purchasePrice: number;
  sellingPrice: number;
  quantity: number;
  minStock: number;
  expirationDate: number | null;
  description: string;
  imageUri: string;
  isArchived: boolean;
  isDemo: boolean;
  createdAt: number;
}

export interface Supplier {
  id: number;
  name: string;
  phone: string;
  address: string;
  notes: string;
  totalSupplied: number;
  balanceDue: number;
  isDemo: boolean;
  createdAt: number;
}

export interface Customer {
  id: number;
  name: string;
  phone: string;
  address: string;
  totalPurchases: number;
  outstandingBalance: number;
  storeCredit: number;
  isDemo: boolean;
  createdAt: number;
}

export interface SaleInvoice {
  id: number;
  invoiceNumber: string;
  customerId: number | null;
  customerName: string;
  cashierId: number;
  cashierName: string;
  subtotal: number;
  discount: number;
  totalAmount: number;
  paidAmount: number;
  remainingBalance: number;
  cashAmount: number;
  bankAmount: number;
  changeGiven: number;
  paymentMethod: PaymentMethod;
  isCreditSale: boolean;
  status: InvoiceStatus;
  notes: string;
  isDemo: boolean;
  createdAt: number;
}

export interface SaleItem {
  id: number;
  invoiceId: number;
  productId: number;
  productName: string;
  sku: string;
  quantity: number;
  returnedQuantity: number;
  unitPrice: number;
  historicalCost: number;
  discount: number;
  lineTotal: number;
}

export interface PurchaseInvoice {
  id: number;
  invoiceNumber: string;
  supplierId: number;
  supplierName: string;
  totalAmount: number;
  paidAmount: number;
  remainingBalance: number;
  notes: string;
  userId: number;
  userName: string;
  isDemo: boolean;
  createdAt: number;
}

export interface PurchaseItem {
  id: number;
  purchaseId: number;
  productId: number;
  productName: string;
  quantity: number;
  unitCost: number;
  lineTotal: number;
}

export interface StockMovement {
  id: number;
  productId: number;
  productName: string;
  movementType: MovementType;
  quantityDelta: number;
  previousQty: number;
  newQty: number;
  reason: string;
  referenceId: string;
  userId: number;
  userName: string;
  isDemo: boolean;
  createdAt: number;
}

export interface ReturnRecord {
  id: number;
  returnNumber: string;
  originalInvoiceId: number;
  originalInvoiceNumber: string;
  customerId: number | null;
  customerName: string;
  refundMethod: RefundMethod;
  totalRefund: number;
  reason: string;
  restockAccepted: boolean;
  exchangeProductId: number | null;
  exchangeProductName: string | null;
  exchangeDifference: number;
  userId: number;
  userName: string;
  isDemo: boolean;
  createdAt: number;
}

export interface Expense {
  id: number;
  category: ExpenseCategory;
  amount: number;
  description: string;
  paidFromCashDrawer: boolean;
  expenseDate: number;
  userId: number;
  userName: string;
  isDemo: boolean;
  createdAt: number;
}

export interface CashShift {
  id: number;
  openedByUserId: number;
  openedByName: string;
  closedByUserId: number | null;
  closedByName: string | null;
  openingBalance: number;
  cashSales: number;
  bankTransfers: number;
  cashExpenses: number;
  cashDeposits: number;
  cashWithdrawals: number;
  cashRefunds: number;
  expectedClosingBalance: number;
  actualClosingBalance: number | null;
  difference: number;
  status: ShiftStatus;
  notes: string;
  isDemo: boolean;
  openedAt: number;
  closedAt: number | null;
}

export interface CashMovement {
  id: number;
  shiftId: number;
  type: CashMovementType;
  amount: number;
  reason: string;
  userId: number;
  userName: string;
  createdAt: number;
}

export interface UserAccount {
  id: number;
  username: string;
  fullName: string;
  passwordHash: string;
  role: UserRole;
  permissions: AppPermission[];
  isActive: boolean;
  createdAt: number;
}

export interface ActivityLog {
  id: number;
  userId: number;
  userName: string;
  action: string;
  details: string;
  createdAt: number;
}

export interface StoreSettings {
  id: 1;
  storeNameAr: string;
  storeNameEn: string;
  address: string;
  phone: string;
  currencyCode: string;
  dateFormat: string;
  language: 'ar' | 'en';
  isDarkMode: boolean;
  printerFormat: PrinterFormat;
  receiptFooter: string;
  barcodePrefix: string;
  allowNegativeStock: boolean;
  autoBackupEnabled: boolean;
  lastBackupAt: number | null;
  demoModeEnabled: boolean;
}

export interface AppSnapshot {
  categories: Category[];
  products: Product[];
  suppliers: Supplier[];
  customers: Customer[];
  saleInvoices: SaleInvoice[];
  saleItems: SaleItem[];
  purchaseInvoices: PurchaseInvoice[];
  purchaseItems: PurchaseItem[];
  stockMovements: StockMovement[];
  returnRecords: ReturnRecord[];
  expenses: Expense[];
  cashShifts: CashShift[];
  cashMovements: CashMovement[];
  users: UserAccount[];
  activityLogs: ActivityLog[];
  settings: StoreSettings;
}

export interface CheckoutPayload {
  lines: Array<{ productId: number; quantity: number; lineDiscount: number }>;
  customerId: number | null;
  invoiceDiscount: number;
  paymentMethod: PaymentMethod;
  cashAmount: number;
  bankAmount: number;
  isCreditSale: boolean;
  notes: string;
  cashierId: number;
}

export interface PurchasePayload {
  supplierId: number;
  invoiceNumber: string;
  lines: Array<{ productId: number; quantity: number; unitCost: number }>;
  paidAmount: number;
  notes: string;
  userId: number;
}

export interface ReturnPayload {
  invoiceId: number;
  lines: Array<{ saleItemId: number; quantity: number }>;
  reason: string;
  refundMethod: RefundMethod;
  restockAccepted: boolean;
  exchangeProductId: number | null;
  userId: number;
}

export interface IStorageAdapter {
  initialize(): Promise<AppSnapshot>;
  getSnapshot(): Promise<AppSnapshot>;
  saveProduct(product: Omit<Product, 'id' | 'createdAt'> & { id?: number }, userId: number): Promise<Product>;
  toggleArchiveProduct(productId: number, userId: number): Promise<void>;
  adjustStock(productId: number, newQty: number, reason: string, userId: number): Promise<void>;
  saveCategory(category: Omit<Category, 'id' | 'createdAt'> & { id?: number }): Promise<Category>;
  toggleArchiveCategory(categoryId: number): Promise<void>;
  saveSupplier(supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }): Promise<Supplier>;
  confirmPurchase(payload: PurchasePayload): Promise<PurchaseInvoice>;
  saveCustomer(customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }): Promise<Customer>;
  settleCustomerBalance(customerId: number, amount: number, userId: number): Promise<void>;
  completeSale(payload: CheckoutPayload): Promise<SaleInvoice>;
  processReturn(payload: ReturnPayload): Promise<ReturnRecord>;
  addExpense(expense: Omit<Expense, 'id' | 'createdAt'>): Promise<Expense>;
  openCashShift(openingBalance: number, notes: string, userId: number): Promise<CashShift>;
  addCashMovement(type: CashMovementType, amount: number, reason: string, userId: number): Promise<void>;
  closeCashShift(actualBalance: number, notes: string, userId: number): Promise<CashShift>;
  saveUser(user: Omit<UserAccount, 'id' | 'createdAt' | 'passwordHash'> & { id?: number; plainPassword?: string }, actorId: number): Promise<UserAccount>;
  authenticateUser(username: string, password: string): Promise<UserAccount | null>;
  updateSettings(settings: StoreSettings, actorId: number): Promise<StoreSettings>;
  resetDemoData(): Promise<AppSnapshot>;
  clearDemoData(): Promise<AppSnapshot>;
  exportBackupJson(): Promise<string>;
  restoreBackupJson(json: string, actorId: number): Promise<AppSnapshot>;
}
