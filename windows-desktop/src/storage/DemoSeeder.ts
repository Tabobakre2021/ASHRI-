import type { AppSnapshot, StoreSettings } from './types';

export async function sha256Hex(text: string): Promise<string> {
  const bytes = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export const DEFAULT_SETTINGS: StoreSettings = {
  id: 1,
  storeNameAr: 'أشري بوتيك',
  storeNameEn: 'ASHRI BOUTIQUE',
  address: 'الخرطوم - شارع المشتل، مجمع الياسمين التجاري',
  phone: '+249 91 234 5678',
  currencyCode: 'SDG',
  dateFormat: 'dd/MM/yyyy',
  language: 'ar',
  isDarkMode: false,
  printerFormat: 'THERMAL_80MM',
  receiptFooter: 'شكراً لتسوقكم من أشري بوتيك - جمال في كل تفصيله',
  barcodePrefix: 'ASH',
  allowNegativeStock: false,
  autoBackupEnabled: true,
  lastBackupAt: null,
  demoModeEnabled: true
};

export function createDemoSnapshot(includeDemoRecords = true): AppSnapshot {
  const now = Date.now();
  const DAY = 86_400_000;

  const categories = [
    { id: 1, nameAr: 'العناية بالبشرة', nameEn: 'Skincare', iconKey: 'skincare', isArchived: false, isDemo: false, createdAt: now },
    { id: 2, nameAr: 'العناية بالشعر', nameEn: 'Haircare', iconKey: 'haircare', isArchived: false, isDemo: false, createdAt: now },
    { id: 3, nameAr: 'مستحضرات التجميل', nameEn: 'Cosmetics', iconKey: 'cosmetics', isArchived: false, isDemo: false, createdAt: now },
    { id: 4, nameAr: 'العطور', nameEn: 'Perfumes', iconKey: 'perfume', isArchived: false, isDemo: false, createdAt: now },
    { id: 5, nameAr: 'لوشن وكريمات الجسم', nameEn: 'Body Lotions & Creams', iconKey: 'lotion', isArchived: false, isDemo: false, createdAt: now },
    { id: 6, nameAr: 'الصابون والغسول', nameEn: 'Soaps & Cleansers', iconKey: 'soap', isArchived: false, isDemo: false, createdAt: now },
    { id: 7, nameAr: 'منتجات العناية اليومية', nameEn: 'Daily Care', iconKey: 'daily', isArchived: false, isDemo: false, createdAt: now },
    { id: 8, nameAr: 'إكسسوارات التجميل', nameEn: 'Beauty Accessories', iconKey: 'accessories', isArchived: false, isDemo: false, createdAt: now },
    { id: 9, nameAr: 'منتجات أخرى', nameEn: 'Other Products', iconKey: 'other', isArchived: false, isDemo: false, createdAt: now }
  ];

  const users = [
    {
      id: 1,
      username: 'admin',
      fullName: 'أمل الهادي (المدير العام)',
      passwordHash: 'admin123',
      role: 'ADMIN' as const,
      permissions: ['SALES', 'PRODUCTS', 'INVENTORY', 'PURCHASES', 'EXPENSES', 'REPORTS', 'PROFIT_VISIBILITY', 'USER_MANAGEMENT', 'SETTINGS'] as const,
      isActive: true,
      createdAt: now
    },
    {
      id: 2,
      username: 'manager',
      fullName: 'سارة مصطفى (مشرفة المتجر)',
      passwordHash: 'manager123',
      role: 'MANAGER' as const,
      permissions: ['SALES', 'PRODUCTS', 'INVENTORY', 'PURCHASES', 'EXPENSES', 'REPORTS', 'PROFIT_VISIBILITY'] as const,
      isActive: true,
      createdAt: now
    },
    {
      id: 3,
      username: 'cashier',
      fullName: 'رغد عمر (كاشير)',
      passwordHash: 'cashier123',
      role: 'CASHIER' as const,
      permissions: ['SALES'] as const,
      isActive: true,
      createdAt: now
    }
  ].map((u) => ({ ...u, permissions: [...u.permissions] }));

  if (!includeDemoRecords) {
    return {
      categories,
      products: [],
      suppliers: [],
      customers: [],
      saleInvoices: [],
      saleItems: [],
      purchaseInvoices: [],
      purchaseItems: [],
      stockMovements: [],
      returnRecords: [],
      expenses: [],
      cashShifts: [],
      cashMovements: [],
      users,
      activityLogs: [],
      settings: { ...DEFAULT_SETTINGS, demoModeEnabled: false }
    };
  }

  const rawProds: Array<[string, string, string, string, number, string, number, number, number, number]> = [
    ['سيروم فيتامين سي للوجه 30مل', 'Vitamin C Glow Serum', 'ASH-SKN-001', '6221001000011', 1, 'La Roche Beauty', 18500, 27000, 24, 6],
    ['كريم حمض الهيالورونيك المرطب', 'Hyaluronic Cream', 'ASH-SKN-002', '6221001000028', 1, 'CeraGlow', 14000, 21500, 18, 5],
    ['واقي شمس شفاف SPF 50+', 'Sunscreen SPF50+', 'ASH-SKN-003', '6221001000035', 1, 'SunVelvet', 16000, 24000, 3, 8],
    ['تونر النياسيناميد للمسام', 'Niacinamide Pore Toner', 'ASH-SKN-004', '6221001000042', 1, 'Ordinary Luxe', 12000, 18500, 15, 5],
    ['ماسك الكولاجين الليلي', 'Rose Collagen Mask', 'ASH-SKN-005', '6221001000059', 1, 'Ashri Care', 11000, 17500, 0, 5],
    ['شامبو الأرغان المغربي', 'Moroccan Argan Shampoo', 'ASH-HAR-001', '6221002000018', 2, 'Argan Royal', 13500, 20000, 22, 6],
    ['سيروم الكيراتين الحراري', 'Keratin Hair Serum', 'ASH-HAR-002', '6221002000025', 2, 'SilkStrand', 10500, 16500, 14, 5],
    ['حمام كريم بزبدة الشيا', 'Shea Hair Mask', 'ASH-HAR-003', '6221002000032', 2, 'Botanica', 12500, 19000, 4, 6],
    ['زيت إكليل الجبل للشعر', 'Rosemary Scalp Oil', 'ASH-HAR-004', '6221002000049', 2, 'Herbal Essence', 9000, 14500, 19, 5],
    ['أحمر شفاه مخملي - برغندي', 'Velvet Matte Lipstick', 'ASH-COS-001', '6221003000015', 3, 'Ashri Velvet', 8500, 14000, 30, 8],
    ['كريم أساس سائل تغطية كاملة', 'Silk Foundation', 'ASH-COS-002', '6221003000022', 3, 'Flormar Luxe', 19000, 28500, 16, 5],
    ['ماسكارا تكثيف الرموش', 'Volume Noir Mascara', 'ASH-COS-003', '6221003000039', 3, 'Bella Rouge', 7500, 12500, 25, 6],
    ['باليت ظلال عيون 12 لون', 'Rose Gold Palette', 'ASH-COS-004', '6221003000046', 3, 'Huda Glow', 22000, 34000, 10, 4],
    ['أحمر خدود كريمي وردي', 'Dusty Rose Blush', 'ASH-COS-005', '6221003000053', 3, 'Ashri Velvet', 8000, 13500, 2, 5],
    ['بودرة تثبيت حريرية', 'Setting Powder', 'ASH-COS-006', '6221003000060', 3, 'Flormar Luxe', 13000, 19500, 12, 4],
    ['عطر عود الورد الفاخر 100مل', 'Rose Oud EDP 100ml', 'ASH-PRF-001', '6221004000012', 4, 'Ashri Privé', 38000, 58000, 14, 4],
    ['عطر مسك الحرير 50مل', 'Silk Musk Parfum', 'ASH-PRF-002', '6221004000029', 4, 'Aurelia Paris', 29000, 44000, 11, 4],
    ['معطر جسم فانيليا كشمير', 'Cashmere Body Mist', 'ASH-PRF-003', '6221004000036', 4, 'Velvet Mist', 11500, 18000, 20, 6],
    ['مخمريّة بالزعفران والعنبر', 'Amber Saffron Musk', 'ASH-PRF-004', '6221004000043', 4, 'Ashri Privé', 9500, 15500, 17, 5],
    ['لوشن الجسم بزبدة الكاكاو', 'Golden Cocoa Lotion', 'ASH-LOT-001', '6221005000019', 5, 'Silky Body', 10500, 16500, 21, 6],
    ['زبدة الجسم بالمانجو والشيا', 'Mango Shea Butter', 'ASH-LOT-002', '6221005000026', 5, 'Botanica', 12000, 18500, 13, 5],
    ['كريم اليدين باللوز', 'Almond Hand Cream', 'ASH-LOT-003', '6221005000033', 5, 'CeraGlow', 5500, 9000, 28, 8],
    ['غسول الوجه بالبابونج', 'Chamomile Cleanser', 'ASH-SOP-001', '6221006000016', 6, 'CeraGlow', 9500, 15000, 18, 6],
    ['صابون الغار والعسل الطبيعي', 'Honey Olive Soap', 'ASH-SOP-002', '6221006000023', 6, 'Ashri Care', 4000, 7000, 35, 10],
    ['مقشر السكر بالقهوة', 'Coffee Sugar Scrub', 'ASH-SOP-003', '6221006000030', 6, 'Botanica', 10000, 16000, 0, 5],
    ['مزيل مكياج بماء الورد', 'Micellar Rose Water', 'ASH-DLY-001', '6221007000013', 7, 'Garnier Rose', 7800, 12500, 22, 6],
    ['مرطب شفاه بالعسل والشيا', 'Honey Lip Balm', 'ASH-DLY-002', '6221007000020', 7, 'Ashri Care', 3200, 5500, 40, 10],
    ['طقم فرش مكياج ذهبي 10 قطع', 'Gold Brush Set 10pc', 'ASH-ACC-001', '6221008000010', 8, 'Ashri Studio', 15000, 24000, 12, 4],
    ['إسفنجة دمج حريرية', 'Blending Sponge Duo', 'ASH-ACC-002', '6221008000027', 8, 'Ashri Studio', 3500, 6500, 30, 8],
    ['صندوق هدايا أشري الفاخر', 'Ashri Luxury Gift Box', 'ASH-OTH-001', '6221009000017', 9, 'ASHRI BOUTIQUE', 3000, 6000, 25, 5]
  ];

  const products = rawProds.map(([name, nameEn, sku, barcode, categoryId, brand, purchasePrice, sellingPrice, quantity, minStock], idx) => ({
    id: idx + 1,
    name,
    nameEn,
    sku,
    barcode,
    categoryId,
    brand,
    purchasePrice,
    sellingPrice,
    quantity,
    minStock,
    expirationDate: idx < 27 ? now + (idx === 3 ? 18 : 365) * DAY : null,
    description: '',
    imageUri: '',
    isArchived: false,
    isDemo: true,
    createdAt: now - (30 - idx) * 60_000
  }));

  const suppliers = [
    { id: 1, name: 'شركة النخبة للتجميل والعطور', phone: '+249 91 555 1010', address: 'الخرطوم', notes: 'مورد عطور وتجميل', totalSupplied: 420000, balanceDue: 45000, isDemo: true, createdAt: now },
    { id: 2, name: 'مؤسسة نضارة للعناية بالبشرة', phone: '+249 92 444 2020', address: 'أم درمان', notes: 'سيرومات وكريمات', totalSupplied: 260000, balanceDue: 0, isDemo: true, createdAt: now }
  ];

  const customers = [
    { id: 1, name: 'ندى عبد الرحمن', phone: '+249 91 200 1122', address: 'الرياض - الخرطوم', totalPurchases: 148000, outstandingBalance: 0, storeCredit: 0, isDemo: true, createdAt: now },
    { id: 2, name: 'مها الطيب', phone: '+249 92 300 2233', address: 'المعمورة', totalPurchases: 92500, outstandingBalance: 15000, storeCredit: 0, isDemo: true, createdAt: now },
    { id: 3, name: 'تسنيم صلاح', phone: '+249 91 800 3344', address: 'الطائف', totalPurchases: 114000, outstandingBalance: 0, storeCredit: 0, isDemo: true, createdAt: now }
  ];

  const saleInvoices = [
    { id: 1, invoiceNumber: 'INV-2026-1001', customerId: 1, customerName: 'ندى عبد الرحمن', cashierId: 1, cashierName: 'أمل الهادي', subtotal: 85000, discount: 0, totalAmount: 85000, paidAmount: 85000, remainingBalance: 0, cashAmount: 85000, bankAmount: 0, changeGiven: 0, paymentMethod: 'CASH' as const, isCreditSale: false, status: 'COMPLETED' as const, notes: '', isDemo: true, createdAt: now - 2 * DAY },
    { id: 2, invoiceNumber: 'INV-2026-1002', customerId: 3, customerName: 'تسنيم صلاح', cashierId: 1, cashierName: 'أمل الهادي', subtotal: 62000, discount: 2000, totalAmount: 60000, paidAmount: 60000, remainingBalance: 0, cashAmount: 0, bankAmount: 60000, changeGiven: 0, paymentMethod: 'BANK_TRANSFER' as const, isCreditSale: false, status: 'COMPLETED' as const, notes: '', isDemo: true, createdAt: now - 1 * DAY },
    { id: 3, invoiceNumber: 'INV-2026-1003', customerId: 2, customerName: 'مها الطيب', cashierId: 1, cashierName: 'أمل الهادي', subtotal: 72000, discount: 0, totalAmount: 72000, paidAmount: 57000, remainingBalance: 15000, cashAmount: 30000, bankAmount: 27000, changeGiven: 0, paymentMethod: 'MIXED' as const, isCreditSale: true, status: 'COMPLETED' as const, notes: '', isDemo: true, createdAt: now - 3600_000 }
  ];

  const saleItems = [
    { id: 1, invoiceId: 1, productId: 16, productName: products[15].name, sku: products[15].sku, quantity: 1, returnedQuantity: 0, unitPrice: 58000, historicalCost: 38000, discount: 0, lineTotal: 58000 },
    { id: 2, invoiceId: 1, productId: 1, productName: products[0].name, sku: products[0].sku, quantity: 1, returnedQuantity: 0, unitPrice: 27000, historicalCost: 18500, discount: 0, lineTotal: 27000 },
    { id: 3, invoiceId: 2, productId: 17, productName: products[16].name, sku: products[16].sku, quantity: 1, returnedQuantity: 0, unitPrice: 44000, historicalCost: 29000, discount: 0, lineTotal: 44000 },
    { id: 4, invoiceId: 2, productId: 18, productName: products[17].name, sku: products[17].sku, quantity: 1, returnedQuantity: 0, unitPrice: 18000, historicalCost: 11500, discount: 0, lineTotal: 18000 },
    { id: 5, invoiceId: 3, productId: 13, productName: products[12].name, sku: products[12].sku, quantity: 1, returnedQuantity: 0, unitPrice: 34000, historicalCost: 22000, discount: 0, lineTotal: 34000 },
    { id: 6, invoiceId: 3, productId: 11, productName: products[10].name, sku: products[10].sku, quantity: 1, returnedQuantity: 0, unitPrice: 28500, historicalCost: 19000, discount: 0, lineTotal: 28500 }
  ];

  const expenses = [
    { id: 1, category: 'RENT' as const, amount: 85000, description: 'إيجار معرض أشري بوتيك', paidFromCashDrawer: false, expenseDate: now - 4 * DAY, userId: 1, userName: 'أمل الهادي', isDemo: true, createdAt: now - 4 * DAY },
    { id: 2, category: 'MAINTENANCE' as const, amount: 4500, description: 'مستلزمات تغليف ونظافة', paidFromCashDrawer: true, expenseDate: now, userId: 1, userName: 'أمل الهادي', isDemo: true, createdAt: now }
  ];

  const cashShifts = [
    {
      id: 1,
      openedByUserId: 1,
      openedByName: 'أمل الهادي',
      closedByUserId: null,
      closedByName: null,
      openingBalance: 50000,
      cashSales: 30000,
      bankTransfers: 27000,
      cashExpenses: 4500,
      cashDeposits: 0,
      cashWithdrawals: 0,
      cashRefunds: 0,
      expectedClosingBalance: 75500,
      actualClosingBalance: null,
      difference: 0,
      status: 'OPEN' as const,
      notes: 'وردية اليوم المفتوحة',
      isDemo: true,
      openedAt: now - 14_400_000,
      closedAt: null
    }
  ];

  return {
    categories,
    products,
    suppliers,
    customers,
    saleInvoices,
    saleItems,
    purchaseInvoices: [],
    purchaseItems: [],
    stockMovements: products.slice(0, 6).map((p, i) => ({
      id: i + 1,
      productId: p.id,
      productName: p.name,
      movementType: 'INITIAL' as const,
      quantityDelta: p.quantity,
      previousQty: 0,
      newQty: p.quantity,
      reason: 'رصيد افتتاحي تجريبي',
      referenceId: 'DEMO-INIT',
      userId: 1,
      userName: 'أمل الهادي',
      isDemo: true,
      createdAt: now - 7 * DAY
    })),
    returnRecords: [],
    expenses,
    cashShifts,
    cashMovements: [],
    users,
    activityLogs: [],
    settings: { ...DEFAULT_SETTINGS, demoModeEnabled: true }
  };
}
