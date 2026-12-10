import React, { useState } from 'react';
import { Plus, Printer, RotateCcw, Truck, UserPlus } from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import { buildReturnReceiptHtml, formatCurrency, resolveBrowserLogoDataUri } from '../storage/accounting';
import { canAccessFinancials, hasPermission } from '../storage/rbac';
import type {
  AppSnapshot,
  Customer,
  PurchasePayload,
  RefundMethod,
  ReturnPayload,
  ReturnRecord,
  Supplier,
  UserAccount
} from '../storage/types';

interface OpsProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onConfirmPurchase: (payload: PurchasePayload) => Promise<void>;
  onSaveSupplier: (sup: Omit<Supplier, 'id' | 'createdAt'> & { id?: number }) => Promise<void>;
  onSaveCustomer: (cust: Omit<Customer, 'id' | 'createdAt'> & { id?: number }) => Promise<void>;
  onSettleCustomer: (customerId: number, amount: number) => Promise<void>;
  onProcessReturn: (payload: ReturnPayload) => Promise<void>;
  onToast: (msg: string, isError?: boolean) => void;
}

export const PurchasesPage: React.FC<Pick<OpsProps, 'snapshot' | 'currentUser' | 'lang' | 'onConfirmPurchase' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onConfirmPurchase,
  onToast
}) => {
  const canFin = canAccessFinancials(currentUser);
  const [supplierId, setSupplierId] = useState(snapshot.suppliers[0]?.id ?? 0);
  const [productId, setProductId] = useState(snapshot.products[0]?.id ?? 0);
  const [qty, setQty] = useState('10');
  const [unitCost, setUnitCost] = useState('10000');
  const [paidAmount, setPaidAmount] = useState('');
  const [notes, setNotes] = useState('');
  const currency = snapshot.settings.currencyCode;

  if (!canFin) {
    return (
      <GlassCard className="p-8 text-center text-sm opacity-80">
        {t(lang, 'فواتير الشراء والتكاليف محصورة بالصلاحية المالية (VIEW_FINANCIALS)', 'Purchases require VIEW_FINANCIALS permission')}
      </GlassCard>
    );
  }

  const submitPurchase = async (e: React.FormEvent) => {
    e.preventDefault();
    const q = Number(qty);
    const c = Number(unitCost);
    if (!supplierId || !productId || q <= 0) return;
    const total = q * c;
    try {
      await onConfirmPurchase({
        supplierId,
        invoiceNumber: `PUR-${String(Date.now()).slice(-7)}`,
        lines: [{ productId, quantity: q, unitCost: c }],
        paidAmount: paidAmount === '' ? total : Number(paidAmount),
        notes,
        userId: currentUser.id
      });
      setNotes('');
      setPaidAmount('');
      onToast(t(lang, 'تم تسجيل فاتورة الشراء وتحديث المخزون', 'Purchase recorded and stock updated'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Purchase failed', true);
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'فاتورة شراء جديدة', 'New Purchase Invoice')}</h3>
        <form onSubmit={(e) => void submitPurchase(e)} className="space-y-3 text-sm">
          <select value={supplierId} onChange={(e) => setSupplierId(Number(e.target.value))} className={GlassInputClass}>
            {snapshot.suppliers.map((s) => (
              <option key={s.id} value={s.id}>{s.name}</option>
            ))}
          </select>
          <select value={productId} onChange={(e) => setProductId(Number(e.target.value))} className={GlassInputClass}>
            {snapshot.products.map((p) => (
              <option key={p.id} value={p.id}>{p.name}</option>
            ))}
          </select>
          <input type="number" min={1} value={qty} onChange={(e) => setQty(e.target.value)} placeholder={t(lang, 'الكمية', 'Quantity')} className={GlassInputClass} />
          <input type="number" min={0} value={unitCost} onChange={(e) => setUnitCost(e.target.value)} placeholder={t(lang, 'تكلفة الوحدة', 'Unit Cost')} className={GlassInputClass} />
          <input type="number" min={0} value={paidAmount} onChange={(e) => setPaidAmount(e.target.value)} placeholder={t(lang, 'المدفوع (اتركه فارغاً للدفع الكامل)', 'Paid Amount (blank = full)')} className={GlassInputClass} />
          <input value={notes} onChange={(e) => setNotes(e.target.value)} placeholder={t(lang, 'ملاحظات', 'Notes')} className={GlassInputClass} />
          <GlassButton type="submit" className="w-full">
            <Truck className="w-4 h-4" />
            {t(lang, 'اعتماد الشراء', 'Confirm Purchase')}
          </GlassButton>
        </form>
      </GlassCard>

      <GlassCard className="p-5 lg:col-span-2">
        <h3 className="font-bold text-base mb-4">{t(lang, 'سجل المشتريات', 'Purchase Invoices')}</h3>
        <div className="space-y-2 max-h-[60vh] overflow-y-auto">
          {snapshot.purchaseInvoices.map((inv) => (
            <div key={inv.id} className="flex items-center justify-between rounded-2xl px-4 py-3 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm">
              <div>
                <p className="font-bold tabular-nums">{inv.invoiceNumber}</p>
                <p className="text-xs opacity-75">{inv.supplierName} • {new Date(inv.createdAt).toLocaleDateString()}</p>
              </div>
              <div className="text-end tabular-nums">
                <p className="font-bold text-ashri-burgundy dark:text-ashri-rose">{formatCurrency(inv.totalAmount, currency)}</p>
                {inv.remainingBalance > 0 && (
                  <p className="text-xs text-amber-700">{t(lang, 'متبقي:', 'Due:')} {formatCurrency(inv.remainingBalance, currency)}</p>
                )}
              </div>
            </div>
          ))}
        </div>
      </GlassCard>
    </div>
  );
};

export const SuppliersPage: React.FC<Pick<OpsProps, 'snapshot' | 'currentUser' | 'lang' | 'onSaveSupplier' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onSaveSupplier,
  onToast
}) => {
  const canFin = canAccessFinancials(currentUser);
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [address, setAddress] = useState('');
  const currency = snapshot.settings.currencyCode;

  if (!canFin) {
    return (
      <GlassCard className="p-8 text-center text-sm opacity-80">
        {t(lang, 'بيانات الموردين والذمم الدائنة محصورة بالصلاحية المالية (VIEW_FINANCIALS)', 'Suppliers require VIEW_FINANCIALS permission')}
      </GlassCard>
    );
  }

  const addSup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    await onSaveSupplier({ name: name.trim(), phone: phone.trim(), address: address.trim(), notes: '', totalSupplied: 0, balanceDue: 0, isDemo: false });
    setName('');
    setPhone('');
    setAddress('');
    onToast(t(lang, 'تمت إضافة المورد', 'Supplier added'));
  };

  return (
    <div className="space-y-4">
      <GlassCard className="p-4">
        <form onSubmit={(e) => void addSup(e)} className="flex flex-wrap gap-3">
          <input value={name} onChange={(e) => setName(e.target.value)} placeholder={t(lang, 'اسم المورد', 'Supplier Name')} className={`${GlassInputClass} max-w-xs`} />
          <input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder={t(lang, 'الهاتف', 'Phone')} className={`${GlassInputClass} max-w-xs`} />
          <input value={address} onChange={(e) => setAddress(e.target.value)} placeholder={t(lang, 'العنوان', 'Address')} className={`${GlassInputClass} max-w-xs`} />
          <GlassButton type="submit"><Plus className="w-4 h-4" />{t(lang, 'إضافة مورد', 'Add Supplier')}</GlassButton>
        </form>
      </GlassCard>
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        {snapshot.suppliers.map((s) => (
          <GlassCard key={s.id} className="p-4 space-y-2">
            <h4 className="font-bold">{s.name}</h4>
            <p className="text-xs opacity-75">{s.phone} • {s.address}</p>
            <div className="flex justify-between text-xs pt-2 border-t border-ashri-rose/20 tabular-nums">
              <span>{t(lang, 'إجمالي التوريد:', 'Supplied:')} <strong>{formatCurrency(s.totalSupplied, currency)}</strong></span>
              <span className="text-amber-700 dark:text-amber-300">{t(lang, 'المتبقي:', 'Due:')} <strong>{formatCurrency(s.balanceDue, currency)}</strong></span>
            </div>
          </GlassCard>
        ))}
      </div>
    </div>
  );
};

export const CustomersPage: React.FC<Pick<OpsProps, 'snapshot' | 'currentUser' | 'lang' | 'onSaveCustomer' | 'onSettleCustomer' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onSaveCustomer,
  onSettleCustomer,
  onToast
}) => {
  const canSeeFin = canAccessFinancials(currentUser);
  const canSettle = canSeeFin || hasPermission(currentUser, 'EDIT_INVOICE');
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [address, setAddress] = useState('');
  const currency = snapshot.settings.currencyCode;

  const addCust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    await onSaveCustomer({ name: name.trim(), phone: phone.trim(), address: address.trim(), totalPurchases: 0, outstandingBalance: 0, storeCredit: 0, isDemo: false });
    setName('');
    setPhone('');
    setAddress('');
    onToast(t(lang, 'تمت إضافة العميلة', 'Customer added'));
  };

  return (
    <div className="space-y-4">
      <GlassCard className="p-4">
        <form onSubmit={(e) => void addCust(e)} className="flex flex-wrap gap-3">
          <input value={name} onChange={(e) => setName(e.target.value)} placeholder={t(lang, 'اسم العميل', 'Customer Name')} className={`${GlassInputClass} max-w-xs`} />
          <input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder={t(lang, 'الهاتف', 'Phone')} className={`${GlassInputClass} max-w-xs`} />
          <input value={address} onChange={(e) => setAddress(e.target.value)} placeholder={t(lang, 'العنوان', 'Address')} className={`${GlassInputClass} max-w-xs`} />
          <GlassButton type="submit"><UserPlus className="w-4 h-4" />{t(lang, 'إضافة عميل', 'Add Customer')}</GlassButton>
        </form>
      </GlassCard>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        {snapshot.customers.map((c) => (
          <GlassCard key={c.id} className="p-4 space-y-2">
            <h4 className="font-bold">{c.name}</h4>
            <p className="text-xs opacity-75">{c.phone} • {c.address}</p>
            {canSeeFin && (
              <div className="text-xs space-y-1 pt-2 border-t border-ashri-rose/20 tabular-nums">
                <div className="flex justify-between"><span>{t(lang, 'إجمالي المشتريات', 'Total Purchases')}</span><strong>{formatCurrency(c.totalPurchases, currency)}</strong></div>
                <div className="flex justify-between"><span>{t(lang, 'المديونية المستحقة', 'Balance Due')}</span><strong className="text-rose-600">{formatCurrency(c.outstandingBalance, currency)}</strong></div>
                <div className="flex justify-between"><span>{t(lang, 'رصيد المتجر', 'Store Credit')}</span><strong className="text-emerald-700 dark:text-emerald-400">{formatCurrency(c.storeCredit, currency)}</strong></div>
              </div>
            )}
            {canSettle && c.outstandingBalance > 0 && (
              <GlassButton
                size="sm"
                variant="gold"
                className="w-full mt-2"
                onClick={() => void onSettleCustomer(c.id, c.outstandingBalance).then(() => onToast(t(lang, 'تم سداد الرصيد', 'Balance settled'))).catch((e) => onToast(e.message, true))}
              >
                {t(lang, 'تسوية المديونية بالكامل', 'Settle Full Balance')}
              </GlassButton>
            )}
          </GlassCard>
        ))}
      </div>
    </div>
  );
};

export const ReturnsPage: React.FC<Pick<OpsProps, 'snapshot' | 'currentUser' | 'lang' | 'onProcessReturn' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onProcessReturn,
  onToast
}) => {
  const canReturn = hasPermission(currentUser, 'CANCEL_INVOICE');
  const [invoiceId, setInvoiceId] = useState<number>(snapshot.saleInvoices[0]?.id ?? 0);
  const [refundMethod, setRefundMethod] = useState<RefundMethod>('CASH');
  const [restockAccepted, setRestockAccepted] = useState(true);
  const [reason, setReason] = useState('');
  const [returnQtyMap, setReturnQtyMap] = useState<Record<number, number>>({});
  const currency = snapshot.settings.currencyCode;

  if (!canReturn) {
    return (
      <GlassCard className="p-8 text-center text-sm opacity-80">
        {t(lang, 'المرتجعات وإلغاء الفواتير تتطلب صلاحية CANCEL_INVOICE', 'Returns require CANCEL_INVOICE permission')}
      </GlassCard>
    );
  }

  const items = snapshot.saleItems.filter((i) => i.invoiceId === invoiceId);

  const printReturn = async (rec: ReturnRecord) => {
    const logo = await resolveBrowserLogoDataUri();
    const html = buildReturnReceiptHtml(rec, snapshot.settings, snapshot.settings.printerFormat, logo);
    if (window.ashriElectron?.printReceiptHtml) {
      const res = await window.ashriElectron.printReceiptHtml(html, { format: snapshot.settings.printerFormat });
      onToast(res.ok ? t(lang, `تمت طباعة إشعار المرتجع ${rec.returnNumber}`, `Printed ${rec.returnNumber}`) : res.message, !res.ok);
    } else {
      const win = window.open('', '_blank', 'width=440,height=640');
      if (!win) {
        onToast(t(lang, 'تم حظر نافذة الطباعة من المتصفح', 'Popup blocked'), true);
        return;
      }
      win.document.write(html);
      win.document.close();
      win.focus();
      window.setTimeout(() => win.print(), 200);
    }
  };

  const submitReturn = async (e: React.FormEvent) => {
    e.preventDefault();
    const lines = items
      .map((i) => ({ saleItemId: i.id, quantity: returnQtyMap[i.id] ?? 0 }))
      .filter((x) => x.quantity > 0);
    if (lines.length === 0) {
      onToast(t(lang, 'حدد كمية المرتجع لأحد الأصناف', 'Select return quantity for at least one item'), true);
      return;
    }
    try {
      await onProcessReturn({
        invoiceId,
        lines,
        reason: reason || t(lang, 'استرجاع عميل', 'Customer return'),
        refundMethod,
        restockAccepted,
        exchangeProductId: null,
        userId: currentUser.id
      });
      setReturnQtyMap({});
      setReason('');
      onToast(t(lang, 'تم تسجيل المرتجع وتحديث الحسابات', 'Return processed successfully'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Return failed', true);
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'تسجيل مرتجع جديد', 'Process Customer Return')}</h3>
        <form onSubmit={(e) => void submitReturn(e)} className="space-y-3 text-sm">
          <select value={invoiceId} onChange={(e) => setInvoiceId(Number(e.target.value))} className={GlassInputClass}>
            {snapshot.saleInvoices.map((inv) => (
              <option key={inv.id} value={inv.id}>
                {inv.invoiceNumber} — {inv.customerName} ({formatCurrency(inv.totalAmount, currency)})
              </option>
            ))}
          </select>

          <div className="space-y-2">
            {items.map((it) => {
              const avail = it.quantity - it.returnedQuantity;
              return (
                <div key={it.id} className="flex items-center justify-between rounded-2xl px-3.5 py-2 bg-white/45 dark:bg-white/5">
                  <div>
                    <p className="font-semibold">{it.productName}</p>
                    <p className="text-xs opacity-70">{t(lang, `متاح للإرجاع: ${avail}`, `Returnable: ${avail}`)}</p>
                  </div>
                  <input
                    type="number"
                    min={0}
                    max={avail}
                    value={returnQtyMap[it.id] ?? 0}
                    onChange={(e) => setReturnQtyMap({ ...returnQtyMap, [it.id]: Number(e.target.value || 0) })}
                    className="w-20 rounded-xl px-2 py-1 text-center bg-white/80 dark:bg-black/30 border border-ashri-rose/30 tabular-nums"
                  />
                </div>
              );
            })}
          </div>

          <select value={refundMethod} onChange={(e) => setRefundMethod(e.target.value as RefundMethod)} className={GlassInputClass}>
            <option value="CASH">{t(lang, 'استرداد نقدي من الخزينة', 'Cash Drawer Refund')}</option>
            <option value="STORE_CREDIT">{t(lang, 'رصيد في حساب العميل', 'Store Credit')}</option>
            <option value="EXCHANGE">{t(lang, 'استبدال منتج', 'Product Exchange')}</option>
          </select>

          <label className="flex items-center gap-2 text-xs">
            <input type="checkbox" checked={restockAccepted} onChange={(e) => setRestockAccepted(e.target.checked)} />
            {t(lang, 'إعادة الكمية إلى المخزون القابل للبيع', 'Restock returned items to inventory')}
          </label>

          <input value={reason} onChange={(e) => setReason(e.target.value)} placeholder={t(lang, 'سبب الإرجاع', 'Return reason')} className={GlassInputClass} />
          <GlassButton type="submit" className="w-full">
            <RotateCcw className="w-4 h-4" />
            {t(lang, 'اعتماد المرتجع', 'Submit Return')}
          </GlassButton>
        </form>
      </GlassCard>

      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'سجل المرتجعات', 'Return History')}</h3>
        <div className="space-y-2 max-h-[60vh] overflow-y-auto">
          {snapshot.returnRecords.map((r) => (
            <div key={r.id} className="flex items-center justify-between gap-2 rounded-2xl px-4 py-3 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm">
              <div>
                <p className="font-bold tabular-nums">{r.returnNumber} ← {r.originalInvoiceNumber}</p>
                <p className="text-xs opacity-75">{r.reason} • {r.refundMethod}</p>
              </div>
              <div className="flex items-center gap-2">
                <strong className="text-rose-600 tabular-nums">{formatCurrency(r.totalRefund, currency)}</strong>
                <GlassButton size="sm" variant="secondary" onClick={() => void printReturn(r)}>
                  <Printer className="w-3.5 h-3.5" />
                </GlassButton>
              </div>
            </div>
          ))}
        </div>
      </GlassCard>
    </div>
  );
};
