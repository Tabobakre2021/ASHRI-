export type PaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'MIXED' | 'CREDIT';
export type InvoiceStatus = 'COMPLETED' | 'PARTIAL_RETURN' | 'RETURNED';
export type MovementType = 'INITIAL' | 'SALE' | 'PURCHASE' | 'RETURN' | 'ADJUSTMENT';
export type RefundMethod = 'CASH' | 'STORE_CREDIT' | 'EXCHANGE';
export type ExpenseCategory = 'RENT' | 'ELECTRICITY' | 'WATER' | 'SALARIES' | 'TRANSPORTATION' | 'MAINTENANCE' | 'OTHER';
export type ShiftStatus = 'OPEN' | 'CLOSED';
export type CashMovementType = 'DEPOSIT' | 'WITHDRAWAL';
export type UserRole = 'ADMIN' | 'MANAGER' | 'CASHIER' | 'ACCOUNTANT' | 'EMPLOYEE';
export type PrinterFormat = 'THERMAL_58MM' | 'THERMAL_80MM' | 'A4';

export type GranularPermission =
  | 'VIEW_DASHBOARD'
  | 'VIEW_SALES'
  | 'CREATE_INVOICE'
  | 'EDIT_INVOICE'
  | 'CANCEL_INVOICE'
  | 'VIEW_INVENTORY'
  | 'ADD_PRODUCT'
  | 'EDIT_PRODUCT'
  | 'VIEW_REPORTS'
  | 'VIEW_FINANCIALS'
  | 'VIEW_PROFIT_LOSS'
  | 'USER_MANAGEMENT'
  | 'EMPLOYEE_MANAGEMENT'
  | 'SETTINGS'
  | 'BACKUP_MANAGEMENT'
  | 'DATA_WIPE';

export type LegacyPermission =
  | 'SALES'
  | 'PRODUCTS'
  | 'INVENTORY'
  | 'PURCHASES'
  | 'EXPENSES'
  | 'REPORTS'
  | 'PROFIT_VISIBILITY';

export type AppPermission = GranularPermission | LegacyPermission;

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
  employeeTitle: string;
  department: string;
  phone: string;
  hireDate: number | null;
  salary: number;
  notes: string;
  tokenVersion: number;
  createdAt: number;
  updatedAt: number;
}

export interface UserSaveInput {
  id?: number;
  username: string;
  fullName: string;
  plainPassword?: string;
  role: UserRole;
  permissions: AppPermission[];
  isActive: boolean;
  employeeTitle?: string;
  department?: string;
  phone?: string;
  hireDate?: number | null;
  salary?: number;
  notes?: string;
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
  rolePermissionsJson: string;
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

export interface AuthLoginResult {
  ok: boolean;
  user?: UserAccount;
  sessionToken?: string;
  errorCode?: 'INVALID_CREDENTIALS' | 'ACCOUNT_DISABLED' | 'INVALID_INPUT';
  errorMessage?: string;
}

export interface PrinterInfo {
  name: string;
  displayName: string;
  description: string;
  isDefault: boolean;
  status: number;
}

export interface PrintReceiptOptions {
  deviceName?: string;
  silent?: boolean;
  format?: PrinterFormat;
}

export interface PrintResult {
  ok: boolean;
  message: string;
}

export interface PdfSaveResult {
  ok: boolean;
  savedPath: string | null;
  message: string;
}

export interface IStorageAdapter {
  initialize(): Promise<void>;
  login(username: string, password: string): Promise<AuthLoginResult>;
  logout(sessionToken: string): Promise<void>;
  validateSession(sessionToken: string): Promise<UserAccount | null>;
  getAuthorizedSnapshot(sessionToken: string): Promise<AppSnapshot>;
  getSaleItemsByInvoiceId(sessionToken: string, invoiceId: number): Promise<SaleItem[]>;
  saveProduct(sessionToken: string, product: Omit<Product, 'id' | 'createdAt'> & { id?: number }): Promise<Product>;
  toggleArchiveProduct(sessionToken: string, productId: number): Promise<void>;
  adjustStock(sessionToken: string, productId: number, newQty: number, reason: string): Promise<void>;
  saveCategory(sessionToken: string, category: Omit<Category, 'id' | 'createdAt'> & { id?: number }): Promise<Category>;
  toggleArchiveCategory(sessionToken: string, categoryId: number): Promise<void>;
  saveSupplier(sessionToken: string, supplier: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }): Promise<Supplier>;
  confirmPurchase(sessionToken: string, payload: PurchasePayload): Promise<PurchaseInvoice>;
  saveCustomer(sessionToken: string, customer: Omit<Customer, 'id' | 'createdAt'> & { id?: number }): Promise<Customer>;
  settleCustomerBalance(sessionToken: string, customerId: number, amount: number): Promise<void>;
  completeSale(sessionToken: string, payload: CheckoutPayload): Promise<SaleInvoice>;
  processReturn(sessionToken: string, payload: ReturnPayload): Promise<ReturnRecord>;
  addExpense(sessionToken: string, expense: Omit<Expense, 'id' | 'createdAt'>): Promise<Expense>;
  openCashShift(sessionToken: string, openingBalance: number, notes: string): Promise<CashShift>;
  addCashMovement(sessionToken: string, type: CashMovementType, amount: number, reason: string): Promise<void>;
  closeCashShift(sessionToken: string, actualBalance: number, notes: string): Promise<CashShift>;
  saveUser(sessionToken: string, user: UserSaveInput): Promise<UserAccount>;
  toggleUserActiveStatus(sessionToken: string, targetUserId: number): Promise<UserAccount>;
  saveRolePermissionTemplates(sessionToken: string, templates: Record<UserRole, GranularPermission[]>, syncExistingRoleUsers?: boolean): Promise<StoreSettings>;
  updateSettings(sessionToken: string, settings: StoreSettings): Promise<StoreSettings>;
  resetDemoData(sessionToken: string, adminPassword: string): Promise<AppSnapshot>;
  clearDemoData(sessionToken: string, adminPassword: string): Promise<AppSnapshot>;
  exportBackupJson(sessionToken: string): Promise<string>;
  restoreBackupJson(sessionToken: string, json: string, adminPassword: string): Promise<AppSnapshot>;
}
