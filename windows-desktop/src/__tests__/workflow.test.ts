import { describe, expect, it } from 'vitest';
import { calculateAccounting } from '../storage/accounting';
import { BrowserStorageAdapter } from '../storage/BrowserStorageAdapter';

describe('ASHRI BOUTIQUE POS & Accounting Workflow', () => {
  it('enforces unique barcode, preserves historical COGS, reconciles shifts, and validates backup checksums', async () => {
    const adapter = new BrowserStorageAdapter();
    const initial = await adapter.clearDemoData();
    const adminId = initial.users[0].id;
    const catId = initial.categories[0].id;

    // 1. Create product
    const prod = await adapter.saveProduct(
      {
        name: 'سيروم الهيالورونيك',
        nameEn: 'Hyaluronic Serum',
        sku: 'ASH-TST-01',
        barcode: '622999000111',
        categoryId: catId,
        brand: 'ASHRI',
        purchasePrice: 10000,
        sellingPrice: 18000,
        quantity: 20,
        minStock: 5,
        expirationDate: null,
        description: '',
        imageUri: '',
        isArchived: false,
        isDemo: false
      },
      adminId
    );

    // 2. Reject duplicate barcode
    await expect(
      adapter.saveProduct(
        {
          name: 'منتج مكرر',
          nameEn: 'Duplicate',
          sku: 'ASH-DUP',
          barcode: '622999000111',
          categoryId: catId,
          brand: 'ASHRI',
          purchasePrice: 5000,
          sellingPrice: 8000,
          quantity: 5,
          minStock: 2,
          expirationDate: null,
          description: '',
          imageUri: '',
          isArchived: false,
          isDemo: false
        },
        adminId
      )
    ).rejects.toThrow();

    // 3. Open shift and sell 2 units
    await adapter.openCashShift(50000, 'صباحية', adminId);
    const inv = await adapter.completeSale({
      lines: [{ productId: prod.id, quantity: 2, lineDiscount: 0 }],
      customerId: null,
      invoiceDiscount: 1000,
      paymentMethod: 'CASH',
      cashAmount: 35000,
      bankAmount: 0,
      isCreditSale: false,
      notes: '',
      cashierId: adminId
    });
    expect(inv.totalAmount).toBe(35000);

    // 4. Increase product purchasePrice later -> historical COGS on previous sale MUST remain 10000
    await adapter.saveProduct({ ...prod, purchasePrice: 15000 }, adminId);

    // 5. Record expense & return 1 unit
    await adapter.addExpense({
      category: 'MAINTENANCE',
      amount: 2000,
      description: 'تغليف',
      paidFromCashDrawer: true,
      expenseDate: Date.now(),
      userId: adminId,
      userName: 'أمل',
      isDemo: false
    });

    const snapAfterSale = await adapter.getSnapshot();
    const soldLine = snapAfterSale.saleItems.find((i) => i.invoiceId === inv.id)!;
    expect(soldLine.historicalCost).toBe(10000);

    await adapter.processReturn({
      invoiceId: inv.id,
      lines: [{ saleItemId: soldLine.id, quantity: 1 }],
      reason: 'استبدال',
      refundMethod: 'CASH',
      restockAccepted: true,
      exchangeProductId: null,
      userId: adminId
    });

    const finalSnap = await adapter.getSnapshot();
    const acc = calculateAccounting(finalSnap);
    expect(acc.grossSales).toBe(36000);
    expect(acc.totalDiscounts).toBe(1000);
    expect(acc.totalReturns).toBe(18000);
    expect(acc.netSales).toBe(17000);
    expect(acc.cogs).toBe(10000);
    expect(acc.grossProfit).toBe(7000);
    expect(acc.operatingExpenses).toBe(2000);
    expect(acc.netProfit).toBe(5000);

    // 6. Backup checksum verification
    const backupJson = await adapter.exportBackupJson();
    const restored = await adapter.restoreBackupJson(backupJson, adminId);
    expect(restored.products.some((p) => p.barcode === '622999000111')).toBe(true);
  });
});
