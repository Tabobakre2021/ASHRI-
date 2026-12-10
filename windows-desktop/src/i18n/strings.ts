export type AppSection =
  | 'dashboard'
  | 'pos'
  | 'products'
  | 'inventory'
  | 'categories'
  | 'purchases'
  | 'suppliers'
  | 'customers'
  | 'returns'
  | 'expenses'
  | 'cashRegister'
  | 'reports'
  | 'users'
  | 'settings';

export type Lang = 'ar' | 'en';

export interface SectionLabels {
  ar: string;
  en: string;
}

export const SECTION_TITLES: Record<AppSection, SectionLabels> = {
  dashboard: { ar: 'لوحة التحكم', en: 'Dashboard' },
  pos: { ar: 'نقطة البيع', en: 'Point of Sale' },
  products: { ar: 'المنتجات', en: 'Products' },
  inventory: { ar: 'المخزون', en: 'Inventory' },
  categories: { ar: 'الأقسام', en: 'Categories' },
  purchases: { ar: 'المشتريات', en: 'Purchases' },
  suppliers: { ar: 'الموردين', en: 'Suppliers' },
  customers: { ar: 'العملاء', en: 'Customers' },
  returns: { ar: 'المرتجعات والاستبدال', en: 'Returns & Exchanges' },
  expenses: { ar: 'المصروفات', en: 'Expenses' },
  cashRegister: { ar: 'الخزينة والورديات', en: 'Cash Register' },
  reports: { ar: 'التقارير والفواتير', en: 'Reports & Invoices' },
  users: { ar: 'إدارة المستخدمين والموظفين', en: 'User Management' },
  settings: { ar: 'الإعدادات والنسخ الاحتياطي', en: 'Settings & Backups' }
};

export function t(lang: Lang, ar: string, en: string): string {
  return lang === 'ar' ? ar : en;
}
