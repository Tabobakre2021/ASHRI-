import type {
  AppSnapshot,
  PrinterFormat,
  ReturnRecord,
  SaleInvoice,
  SaleItem,
  StoreSettings
} from './types';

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

export function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function getPageCss(format: PrinterFormat): { pageRule: string; bodyWidth: string; fontSize: string; logoPx: string } {
  if (format === 'THERMAL_58MM') {
    return {
      pageRule: '@page { size: 58mm auto; margin: 2mm; }',
      bodyWidth: '54mm',
      fontSize: '10px',
      logoPx: '46px'
    };
  }
  if (format === 'THERMAL_80MM') {
    return {
      pageRule: '@page { size: 80mm auto; margin: 3mm; }',
      bodyWidth: '74mm',
      fontSize: '11.5px',
      logoPx: '60px'
    };
  }
  return {
    pageRule: '@page { size: A4; margin: 12mm; }',
    bodyWidth: '186mm',
    fontSize: '13px',
    logoPx: '80px'
  };
}

let cachedBrowserLogoUri: string | null = null;

export async function resolveBrowserLogoDataUri(): Promise<string> {
  if (cachedBrowserLogoUri !== null) return cachedBrowserLogoUri;
  try {
    if (typeof window === 'undefined' || typeof fetch === 'undefined') return './ashri-logo.jpg';
    const resp = await fetch('./ashri-logo.jpg');
    if (!resp.ok) return './ashri-logo.jpg';
    const blob = await resp.blob();
    const dataUri = await new Promise<string>((resolve) => {
      const reader = new FileReader();
      reader.onloadend = () => resolve(typeof reader.result === 'string' ? reader.result : './ashri-logo.jpg');
      reader.onerror = () => resolve('./ashri-logo.jpg');
      reader.readAsDataURL(blob);
    });
    cachedBrowserLogoUri = dataUri;
    return dataUri;
  } catch {
    return './ashri-logo.jpg';
  }
}

export function buildInvoiceHtml(
  invoice: SaleInvoice,
  items: SaleItem[],
  settings: StoreSettings,
  format: PrinterFormat = settings.printerFormat,
  logoSrc = './ashri-logo.jpg'
): string {
  const { pageRule, bodyWidth, fontSize, logoPx } = getPageCss(format);
  const currency = settings.currencyCode;
  const rows =
    items.length > 0
      ? items
          .map(
            (i) =>
              `<tr>
                <td>${escapeHtml(i.productName)}</td>
                <td style="text-align:center">${i.quantity}</td>
                <td>${escapeHtml(formatCurrency(i.unitPrice, currency))}</td>
                <td>${escapeHtml(formatCurrency(i.lineTotal, currency))}</td>
              </tr>`
          )
          .join('')
      : `<tr><td colspan="4" style="text-align:center;color:#6B4F55">— لا توجد أصناف مسجلة / No items —</td></tr>`;

  const dateText = new Date(invoice.createdAt).toLocaleString(settings.language === 'ar' ? 'ar-SD' : 'en-US');

  return `<!doctype html>
<html dir="rtl" lang="ar">
<head>
  <meta charset="utf-8" />
  <title>${escapeHtml(invoice.invoiceNumber)} - ${escapeHtml(settings.storeNameEn)}</title>
  <style>
    ${pageRule}
    * { box-sizing: border-box; }
    body {
      font-family: 'Cairo', 'Segoe UI', Tahoma, sans-serif;
      width: ${bodyWidth};
      margin: 0 auto;
      padding: ${format === 'A4' ? '14px' : '6px'};
      color: #211216;
      background: #FFFFFF;
      font-size: ${fontSize};
      line-height: 1.45;
    }
    .hdr { text-align: center; border-bottom: 2px solid #8D1525; padding-bottom: 8px; margin-bottom: 8px; }
    .hdr img { width: ${logoPx}; height: ${logoPx}; object-fit: contain; display: block; margin: 0 auto 4px auto; }
    .hdr h2 { margin: 2px 0; color: #8D1525; font-size: 1.15em; }
    .meta { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 4px; margin-bottom: 8px; font-size: 0.92em; }
    table { width: 100%; border-collapse: collapse; margin: 6px 0; }
    th { background: #FCECEF; color: #8D1525; padding: 5px 4px; border-bottom: 1.5px solid #8D1525; text-align: right; }
    td { padding: 4px; border-bottom: 1px dashed #D9A0AA; text-align: right; }
    .totals { border-top: 2px solid #8D1525; margin-top: 8px; padding-top: 6px; space-y: 2px; }
    .row { display: flex; justify-content: space-between; margin: 2px 0; }
    .grand { font-weight: 800; font-size: 1.1em; color: #8D1525; margin-top: 4px; }
    .footer { text-align: center; color: #6B4F55; margin-top: 10px; border-top: 1px dashed #D9A0AA; padding-top: 6px; font-size: 0.9em; }
  </style>
</head>
<body>
  <div class="hdr">
    <img src="${escapeHtml(logoSrc)}" alt="${escapeHtml(settings.storeNameEn)}" />
    <h2>${escapeHtml(settings.storeNameAr)} | ${escapeHtml(settings.storeNameEn)}</h2>
    <div>${escapeHtml(settings.address)}</div>
    <div>${escapeHtml(settings.phone)}</div>
  </div>
  <div class="meta">
    <div><strong>رقم الفاتورة:</strong> ${escapeHtml(invoice.invoiceNumber)}</div>
    <div><strong>التاريخ:</strong> ${escapeHtml(dateText)}</div>
    <div><strong>العميل:</strong> ${escapeHtml(invoice.customerName)}</div>
    <div><strong>الكاشير:</strong> ${escapeHtml(invoice.cashierName)}</div>
  </div>
  <table>
    <thead>
      <tr>
        <th>المنتج</th>
        <th style="text-align:center">الكمية</th>
        <th>السعر</th>
        <th>الإجمالي</th>
      </tr>
    </thead>
    <tbody>${rows}</tbody>
  </table>
  <div class="totals">
    <div class="row"><span>الإجمالي الفرعي</span><span>${escapeHtml(formatCurrency(invoice.subtotal, currency))}</span></div>
    ${invoice.discount > 0 ? `<div class="row"><span>الخصم</span><span>-${escapeHtml(formatCurrency(invoice.discount, currency))}</span></div>` : ''}
    <div class="row grand"><span>الصافي المستحق</span><span>${escapeHtml(formatCurrency(invoice.totalAmount, currency))}</span></div>
    <div class="row"><span>المدفوع (${escapeHtml(invoice.paymentMethod)})</span><span>${escapeHtml(formatCurrency(invoice.paidAmount, currency))}</span></div>
    ${invoice.changeGiven > 0 ? `<div class="row"><span>الباقي للعميل</span><span>${escapeHtml(formatCurrency(invoice.changeGiven, currency))}</span></div>` : ''}
    ${invoice.remainingBalance > 0 ? `<div class="row"><span>المتبقي آجل</span><span>${escapeHtml(formatCurrency(invoice.remainingBalance, currency))}</span></div>` : ''}
  </div>
  <div class="footer">${escapeHtml(settings.receiptFooter)}</div>
</body>
</html>`;
}

export function buildReturnReceiptHtml(
  record: ReturnRecord,
  settings: StoreSettings,
  format: PrinterFormat = settings.printerFormat,
  logoSrc = './ashri-logo.jpg'
): string {
  const { pageRule, bodyWidth, fontSize, logoPx } = getPageCss(format);
  const currency = settings.currencyCode;
  return `<!doctype html>
<html dir="rtl" lang="ar">
<head>
  <meta charset="utf-8" />
  <title>${escapeHtml(record.returnNumber)} - ${escapeHtml(settings.storeNameEn)}</title>
  <style>
    ${pageRule}
    body { font-family: 'Cairo', 'Segoe UI', sans-serif; width: ${bodyWidth}; margin: 0 auto; padding: 10px; color: #211216; background: #fff; font-size: ${fontSize}; }
    .hdr { text-align: center; border-bottom: 2px solid #8D1525; padding-bottom: 8px; margin-bottom: 8px; }
    .hdr img { width: ${logoPx}; height: ${logoPx}; object-fit: contain; display: block; margin: 0 auto 4px auto; }
    .row { display: flex; justify-content: space-between; margin: 4px 0; border-bottom: 1px dashed #E5C1C8; padding-bottom: 4px; }
  </style>
</head>
<body>
  <div class="hdr">
    <img src="${escapeHtml(logoSrc)}" alt="${escapeHtml(settings.storeNameEn)}" />
    <h3>${escapeHtml(settings.storeNameAr)} | إشعار مرتجع</h3>
  </div>
  <div class="row"><strong>رقم المرتجع</strong><span>${escapeHtml(record.returnNumber)}</span></div>
  <div class="row"><strong>الفاتورة الأصلية</strong><span>${escapeHtml(record.originalInvoiceNumber)}</span></div>
  <div class="row"><strong>العميل</strong><span>${escapeHtml(record.customerName)}</span></div>
  <div class="row"><strong>وسيلة الاسترداد</strong><span>${escapeHtml(record.refundMethod)}</span></div>
  <div class="row"><strong>إجمالي الاسترداد</strong><strong>${escapeHtml(formatCurrency(record.totalRefund, currency))}</strong></div>
  <div class="row"><strong>السبب</strong><span>${escapeHtml(record.reason)}</span></div>
  <div class="row"><strong>الموظف</strong><span>${escapeHtml(record.userName)}</span></div>
  <p style="text-align:center;color:#6B4F55;margin-top:10px">${escapeHtml(settings.receiptFooter)}</p>
</body>
</html>`;
}
