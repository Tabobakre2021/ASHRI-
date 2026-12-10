import type {
  AppPermission,
  AppSnapshot,
  GranularPermission,
  UserAccount,
  UserRole
} from './types';

export const ALL_ROLES: UserRole[] = ['ADMIN', 'MANAGER', 'CASHIER', 'ACCOUNTANT', 'EMPLOYEE'];

export const ASSIGNABLE_PERMISSIONS: GranularPermission[] = [
  'VIEW_DASHBOARD',
  'VIEW_SALES',
  'CREATE_INVOICE',
  'EDIT_INVOICE',
  'CANCEL_INVOICE',
  'VIEW_INVENTORY',
  'ADD_PRODUCT',
  'EDIT_PRODUCT',
  'VIEW_REPORTS',
  'VIEW_FINANCIALS',
  'VIEW_PROFIT_LOSS',
  'USER_MANAGEMENT',
  'EMPLOYEE_MANAGEMENT',
  'SETTINGS',
  'BACKUP_MANAGEMENT',
  'DATA_WIPE'
];

const LEGACY_TO_GRANULAR: Record<string, GranularPermission[]> = {
  SALES: ['VIEW_SALES', 'CREATE_INVOICE'],
  PRODUCTS: ['VIEW_INVENTORY', 'ADD_PRODUCT', 'EDIT_PRODUCT'],
  INVENTORY: ['VIEW_INVENTORY', 'EDIT_PRODUCT'],
  PURCHASES: ['VIEW_INVENTORY', 'VIEW_FINANCIALS', 'EDIT_PRODUCT'],
  EXPENSES: ['VIEW_FINANCIALS'],
  REPORTS: ['VIEW_REPORTS'],
  PROFIT_VISIBILITY: ['VIEW_PROFIT_LOSS', 'VIEW_FINANCIALS']
};

export function defaultPermissionsForRole(role: UserRole): GranularPermission[] {
  switch (role) {
    case 'ADMIN':
      return [...ASSIGNABLE_PERMISSIONS];
    case 'MANAGER':
      return [
        'VIEW_DASHBOARD',
        'VIEW_SALES',
        'CREATE_INVOICE',
        'EDIT_INVOICE',
        'CANCEL_INVOICE',
        'VIEW_INVENTORY',
        'ADD_PRODUCT',
        'EDIT_PRODUCT',
        'VIEW_REPORTS',
        'VIEW_FINANCIALS',
        'VIEW_PROFIT_LOSS',
        'EMPLOYEE_MANAGEMENT'
      ];
    case 'ACCOUNTANT':
      return [
        'VIEW_DASHBOARD',
        'VIEW_SALES',
        'VIEW_INVENTORY',
        'VIEW_REPORTS',
        'VIEW_FINANCIALS',
        'VIEW_PROFIT_LOSS'
      ];
    case 'CASHIER':
      return [
        'VIEW_DASHBOARD',
        'VIEW_SALES',
        'CREATE_INVOICE',
        'VIEW_INVENTORY'
      ];
    case 'EMPLOYEE':
      return [
        'VIEW_DASHBOARD',
        'VIEW_INVENTORY'
      ];
  }
}

export function normalizePermissions(perms: readonly AppPermission[] | string[]): GranularPermission[] {
  const out = new Set<GranularPermission>();
  const assignableSet = new Set<string>(ASSIGNABLE_PERMISSIONS);
  for (const raw of perms) {
    const token = String(raw).trim();
    if (!token) continue;
    if (assignableSet.has(token)) {
      out.add(token as GranularPermission);
    } else if (LEGACY_TO_GRANULAR[token]) {
      for (const mapped of LEGACY_TO_GRANULAR[token]) {
        out.add(mapped);
      }
    }
  }
  return ASSIGNABLE_PERMISSIONS.filter((p) => out.has(p));
}

export function parseRolePermissionsTemplates(json: string | null | undefined): Record<UserRole, GranularPermission[]> {
  const base: Record<UserRole, GranularPermission[]> = {
    ADMIN: defaultPermissionsForRole('ADMIN'),
    MANAGER: defaultPermissionsForRole('MANAGER'),
    CASHIER: defaultPermissionsForRole('CASHIER'),
    ACCOUNTANT: defaultPermissionsForRole('ACCOUNTANT'),
    EMPLOYEE: defaultPermissionsForRole('EMPLOYEE')
  };
  if (!json || !json.trim()) return base;
  try {
    const parsed = JSON.parse(json) as Partial<Record<UserRole, string[]>>;
    for (const role of ALL_ROLES) {
      if (role === 'ADMIN') continue; // Admin always retains full permissions template
      const arr = parsed[role];
      if (Array.isArray(arr)) {
        base[role] = normalizePermissions(arr);
      }
    }
    return base;
  } catch {
    return base;
  }
}

export function serializeRolePermissionsTemplates(templates: Record<UserRole, GranularPermission[]>): string {
  const clean: Record<UserRole, GranularPermission[]> = {
    ADMIN: defaultPermissionsForRole('ADMIN'),
    MANAGER: normalizePermissions(templates.MANAGER ?? defaultPermissionsForRole('MANAGER')),
    CASHIER: normalizePermissions(templates.CASHIER ?? defaultPermissionsForRole('CASHIER')),
    ACCOUNTANT: normalizePermissions(templates.ACCOUNTANT ?? defaultPermissionsForRole('ACCOUNTANT')),
    EMPLOYEE: normalizePermissions(templates.EMPLOYEE ?? defaultPermissionsForRole('EMPLOYEE'))
  };
  return JSON.stringify(clean);
}

export function resolvePermissionsForRole(role: UserRole, rolePermissionsJson?: string | null): GranularPermission[] {
  const templates = parseRolePermissionsTemplates(rolePermissionsJson);
  return templates[role] ?? defaultPermissionsForRole(role);
}

export function hasPermission(user: Pick<UserAccount, 'role' | 'permissions' | 'isActive'> | null | undefined, required: AppPermission): boolean {
  if (!user || !user.isActive) return false;
  if (user.role === 'ADMIN') return true;
  const normalized = normalizePermissions(user.permissions);
  if ((ASSIGNABLE_PERMISSIONS as string[]).includes(required)) {
    return normalized.includes(required as GranularPermission);
  }
  const mapped = LEGACY_TO_GRANULAR[required];
  if (!mapped) return false;
  if (required === 'PRODUCTS') {
    return normalized.includes('ADD_PRODUCT') || normalized.includes('EDIT_PRODUCT') || normalized.includes('VIEW_INVENTORY');
  }
  if (required === 'SALES') {
    return normalized.includes('VIEW_SALES') || normalized.includes('CREATE_INVOICE');
  }
  if (required === 'PURCHASES' || required === 'EXPENSES') {
    return normalized.includes('VIEW_FINANCIALS');
  }
  return mapped.some((m) => normalized.includes(m));
}

export function canAccessFinancials(user: Pick<UserAccount, 'role' | 'permissions' | 'isActive'> | null | undefined): boolean {
  return hasPermission(user, 'VIEW_FINANCIALS');
}

export function canViewProfitLoss(user: Pick<UserAccount, 'role' | 'permissions' | 'isActive'> | null | undefined): boolean {
  return hasPermission(user, 'VIEW_PROFIT_LOSS');
}

export function validateUsername(username: string): string | null {
  const trimmed = username.trim();
  if (trimmed.length < 3) {
    return 'اسم المستخدم يجب أن يكون 3 أحرف على الأقل / Username must be at least 3 characters';
  }
  if (!/^[a-zA-Z0-9_.-]+$/.test(trimmed)) {
    return 'اسم المستخدم يقبل أحرفاً إنجليزية وأرقاماً و (. _ -) فقط / Username may only contain letters, digits, . _ -';
  }
  return null;
}

export function validatePasswordStrength(password: string): string | null {
  if (password.length < 6) {
    return 'كلمة المرور يجب أن تكون 6 أحرف على الأقل / Password must be at least 6 characters';
  }
  return null;
}

export function roleLabel(role: UserRole, lang: 'ar' | 'en'): string {
  const map: Record<UserRole, { ar: string; en: string }> = {
    ADMIN: { ar: 'مدير النظام (Super Admin)', en: 'Super Admin' },
    MANAGER: { ar: 'مشرف المتجر', en: 'Store Manager' },
    CASHIER: { ar: 'كاشير', en: 'Cashier' },
    ACCOUNTANT: { ar: 'محاسب', en: 'Accountant' },
    EMPLOYEE: { ar: 'موظف', en: 'Employee' }
  };
  return lang === 'ar' ? map[role].ar : map[role].en;
}

export function permissionLabel(perm: GranularPermission, lang: 'ar' | 'en'): string {
  const map: Record<GranularPermission, { ar: string; en: string }> = {
    VIEW_DASHBOARD: { ar: 'عرض لوحة التحكم', en: 'View Dashboard' },
    VIEW_SALES: { ar: 'عرض المبيعات والفواتير', en: 'View Sales' },
    CREATE_INVOICE: { ar: 'إنشاء فواتير البيع', en: 'Create Invoices' },
    EDIT_INVOICE: { ar: 'تعديل الفواتير والخصم', en: 'Edit Invoices & Discounts' },
    CANCEL_INVOICE: { ar: 'إلغاء ومرتجع الفواتير', en: 'Cancel / Return Invoices' },
    VIEW_INVENTORY: { ar: 'عرض المخزون والمنتجات', en: 'View Inventory & Products' },
    ADD_PRODUCT: { ar: 'إضافة المنتجات والأقسام', en: 'Add Products & Categories' },
    EDIT_PRODUCT: { ar: 'تعديل المنتجات والمخزون', en: 'Edit Products & Stock' },
    VIEW_REPORTS: { ar: 'عرض التقارير', en: 'View Reports' },
    VIEW_FINANCIALS: { ar: 'البيانات المالية والتكاليف', en: 'View Financials & Costs' },
    VIEW_PROFIT_LOSS: { ar: 'الأرباح والخسائر', en: 'View Profit & Loss' },
    USER_MANAGEMENT: { ar: 'إدارة المستخدمين والصلاحيات', en: 'User & Permission Admin' },
    EMPLOYEE_MANAGEMENT: { ar: 'إدارة بيانات الموظفين', en: 'Employee Management' },
    SETTINGS: { ar: 'إعدادات المتجر', en: 'Store Settings' },
    BACKUP_MANAGEMENT: { ar: 'إدارة النسخ الاحتياطي', en: 'Backup Management' },
    DATA_WIPE: { ar: 'مسح وإعادة تهيئة البيانات', en: 'Bulk Data Wipe / Reset' }
  };
  return lang === 'ar' ? map[perm].ar : map[perm].en;
}

export function sanitizeUserAccount(user: UserAccount): UserAccount {
  return {
    ...user,
    passwordHash: '',
    permissions: user.role === 'ADMIN' ? [...ASSIGNABLE_PERMISSIONS] : normalizePermissions(user.permissions)
  };
}

export function redactSnapshotForUser(snapshot: AppSnapshot, actor: UserAccount): AppSnapshot {
  const canFin = canAccessFinancials(actor);
  const canProfit = canViewProfitLoss(actor);
  const canRep = hasPermission(actor, 'VIEW_REPORTS');
  const canSales = hasPermission(actor, 'VIEW_SALES') || hasPermission(actor, 'CREATE_INVOICE');
  const canInv =
    hasPermission(actor, 'VIEW_INVENTORY') ||
    hasPermission(actor, 'ADD_PRODUCT') ||
    hasPermission(actor, 'EDIT_PRODUCT');
  const canUsers = hasPermission(actor, 'USER_MANAGEMENT') || hasPermission(actor, 'EMPLOYEE_MANAGEMENT');

  const rawSelf = sanitizeUserAccount(actor);
  const safeSelf: UserAccount = {
    ...rawSelf,
    salary: canFin || actor.role === 'ADMIN' ? rawSelf.salary : 0
  };
  const users: UserAccount[] = canUsers
    ? snapshot.users.map((u) => {
        const clean = sanitizeUserAccount(u);
        return {
          ...clean,
          salary: canFin || actor.role === 'ADMIN' ? clean.salary : 0
        };
      })
    : [safeSelf];

  const products =
    canInv || canSales
      ? snapshot.products.map((p) => ({
          ...p,
          purchasePrice: canFin || canProfit ? p.purchasePrice : 0
        }))
      : [];

  const allowSalesData = canFin || canRep || canSales;
  const saleInvoices = allowSalesData ? snapshot.saleInvoices : [];
  const saleItems = allowSalesData
    ? snapshot.saleItems.map((it) => ({
        ...it,
        historicalCost: canProfit || canFin ? it.historicalCost : 0
      }))
    : [];

  const purchaseInvoices = canFin ? snapshot.purchaseInvoices : [];
  const purchaseItems = canFin ? snapshot.purchaseItems : [];
  const suppliers = canFin ? snapshot.suppliers : [];
  const expenses = canFin ? snapshot.expenses : [];
  const returnRecords = allowSalesData ? snapshot.returnRecords : [];
  const cashShifts = canFin
    ? snapshot.cashShifts
    : canSales
      ? snapshot.cashShifts.map((s) => ({
          ...s,
          openingBalance: 0,
          cashSales: 0,
          bankTransfers: 0,
          cashExpenses: 0,
          cashDeposits: 0,
          cashWithdrawals: 0,
          cashRefunds: 0,
          expectedClosingBalance: 0,
          actualClosingBalance: null,
          difference: 0
        }))
      : [];
  const cashMovements = canFin ? snapshot.cashMovements : [];
  const customers = canFin
    ? snapshot.customers
    : canSales
      ? snapshot.customers.map((c) => ({
          ...c,
          totalPurchases: 0,
          outstandingBalance: 0,
          storeCredit: 0
        }))
      : [];

  const stockMovements = canInv ? snapshot.stockMovements : [];
  const activityLogs = canUsers ? snapshot.activityLogs : [];

  return {
    categories: canInv || canSales ? snapshot.categories : [],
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
    settings: snapshot.settings
  };
}
