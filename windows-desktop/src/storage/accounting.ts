import type { AppSnapshot, PrinterFormat, SaleInvoice, SaleItem, StoreSettings } from './types';

export interface AccountingSummary {
  grossSales: number;
  totalDiscounts: number;
  totalReturns: number;
  netSales: number;
  cogs: number;
  grossProfit: number;
  operatingExpenses: number;
  netProfit: number;
  totalReceivables: number;
  totalCashSales: number;
  totalBankTransfers: number;
  inventoryValuation: number;
}

export function calculateAccounting(snapshot: AppSnapshot, fromEpoch?: number): AccountingSummary {
  const invoices = snapshot.saleInvoices.filter((i) => !fromEpoch || i.createdAt >= fromEpoch);
  const invIds = new Set(invoices.map((i) => i.id));
  const items = snapshot.saleItems.filter((it) => invIds.has(it.invoiceId));
  const returns = snapshot.returnRecords.filter((r) => !fromEpoch || r.createdAt >= fromEpoch);
  const expenses = snapshot.expenses.filter((e) => !fromEpoch || e.expenseDate >= fromEpoch);

  const grossSales = invoices.reduce((s, i) => s + i.subtotal, 0);
  const totalDiscounts = invoices.reduce((s, i) => s + i.discount, 0);
  const totalReturns = returns.reduce((s, r) => s + r.totalRefund, 0);
  const netSales = grossSales - totalDiscounts - totalReturns;
  const cogs = items.reduce((s, it) => s + Math.max(0, it.quantity - it.returnedQuantity) * it.historicalCost, 0);
  const grossProfit = netSales - cogs;
  const operatingExpenses = expenses.reduce((s, e) => s + e.amount, 0);
  const netProfit = grossProfit - operatingExpenses;

  return {
    grossSales,
    totalDiscounts,
    totalReturns,
    netSales,
    cogs,
    grossProfit,
    operatingExpenses,
    netProfit,
    totalReceivables: snapshot.customers.reduce((s, c) => s + c.outstandingBalance, 0),
    totalCashSales: invoices.reduce((s, i) => s + i.cashAmount, 0),
    totalBankTransfers: invoices.reduce((s, i) => s + i.bankAmount, 0),
    inventoryValuation: snapshot.products.filter((p) => !p.isArchived).reduce((s, p) => s + p.quantity * p.purchasePrice, 0)
  };
}

export function formatCurrency(amount: number, currencyCode = 'SDG'): string {
  return `${new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 }).format(amount)} ${currencyCode}`;
}

export function buildInvoiceHtml(
  invoice: SaleInvoice,
  items: SaleItem[],
  settings: StoreSettings,
  format: PrinterFormat = settings.printerFormat
): string {
  const widthCss = format === 'THERMAL_58MM' ? '58mm' : format === 'THERMAL_80MM' ? '80mm' : '210mm';
  const rows = items
    .map(
      (i) =>
        `<tr><td>${i.productName}</td><td style="text-align:center">${i.quantity}</td><td>${formatCurrency(i.unitPrice, settings.currencyCode)}</td><td>${formatCurrency(i.lineTotal, settings.currencyCode)}</td></tr>`
    )
    .join('');
  return `<!doctype html><html dir="rtl" lang="ar"><head><meta charset="utf-8" /><style>
    body{font-family:Cairo,sans-serif;width:${widthCss};margin:0 auto;padding:12px;color:#211216;background:#FFFDFB;font-size:12px}
    .hdr{text-align:center;border-bottom:2px solid #8D1525;padding-bottom:8px;margin-bottom:8px}
    table{width:100%;border-collapse:collapse}th,td{padding:4px;border-bottom:1px dashed #D9A0AA;text-align:right}
    .tot{border-top:2px solid #8D1525;margin-top:8px;padding-top:6px;font-weight:bold;color:#8D1525}
  </style></head><body>
    <div class="hdr"><img src="./ashri-logo.jpg" style="width:68px;height:68px;object-fit:contain" /><h3>${settings.storeNameAr} | ${settings.storeNameEn}</h3><div>${settings.address} • ${settings.phone}</div></div>
    <div><strong>رقم الفاتورة:</strong> ${invoice.invoiceNumber} | <strong>العميل:</strong> ${invoice.customerName}</div>
    <table><thead><tr><th>المنتج</th><th>الكمية</th><th>السعر</th><th>الإجمالي</th></tr></thead><tbody>${rows}</tbody></table>
    <div class="tot">الإجمالي: ${formatCurrency(invoice.totalAmount, settings.currencyCode)} | المدفوع: ${formatCurrency(invoice.paidAmount, settings.currencyCode)}</div>
    <p style="text-align:center;color:#6B4F55">${settings.receiptFooter}</p>
  </body></html>`;
}
