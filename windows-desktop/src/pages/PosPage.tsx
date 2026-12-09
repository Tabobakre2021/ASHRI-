import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Barcode,
  CheckCircle2,
  Minus,
  Plus,
  Printer,
  Search,
  ShoppingCart,
  Trash2,
  UserCheck
} from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass, GlassModal } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import { buildInvoiceHtml, formatCurrency } from '../storage/accounting';
import type {
  AppSnapshot,
  CheckoutPayload,
  PaymentMethod,
  Product,
  SaleInvoice,
  UserAccount
} from '../storage/types';

interface PosPageProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onCompleteSale: (payload: CheckoutPayload) => Promise<SaleInvoice>;
  onToast: (msg: string, isError?: boolean) => void;
}

interface CartLine {
  product: Product;
  quantity: number;
  lineDiscount: number;
}

export const PosPage: React.FC<PosPageProps> = ({
  snapshot,
  currentUser,
  lang,
  onCompleteSale,
  onToast
}) => {
  const [search, setSearch] = useState('');
  const [barcodeInput, setBarcodeInput] = useState('');
  const [selectedCat, setSelectedCat] = useState<number | 'ALL'>('ALL');
  const [cart, setCart] = useState<CartLine[]>([]);
  const [customerId, setCustomerId] = useState<number | null>(null);
  const [invoiceDiscount, setInvoiceDiscount] = useState(0);
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('CASH');
  const [cashAmount, setCashAmount] = useState('');
  const [bankAmount, setBankAmount] = useState('');
  const [notes, setNotes] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [receiptInvoice, setReceiptInvoice] = useState<SaleInvoice | null>(null);

  const barcodeRef = useRef<HTMLInputElement>(null);
  const currency = snapshot.settings.currencyCode;

  useEffect(() => {
    barcodeRef.current?.focus();
  }, []);

  const activeProducts = useMemo(() => {
    const q = search.trim().toLowerCase();
    return snapshot.products.filter((p) => {
      if (p.isArchived) return false;
      if (selectedCat !== 'ALL' && p.categoryId !== selectedCat) return false;
      if (!q) return true;
      return (
        p.name.toLowerCase().includes(q) ||
        p.nameEn.toLowerCase().includes(q) ||
        p.sku.toLowerCase().includes(q) ||
        p.barcode.toLowerCase().includes(q) ||
        p.brand.toLowerCase().includes(q)
      );
    });
  }, [snapshot.products, search, selectedCat]);

  const addProductToCart = (product: Product) => {
    if (!snapshot.settings.allowNegativeStock && product.quantity <= 0) {
      onToast(t(lang, 'نفذ المخزون لهذا المنتج', 'Product out of stock'), true);
      return;
    }
    setCart((prev) => {
      const idx = prev.findIndex((c) => c.product.id === product.id);
      if (idx >= 0) {
        const nextQty = prev[idx].quantity + 1;
        if (!snapshot.settings.allowNegativeStock && nextQty > product.quantity) {
          onToast(t(lang, 'الكمية المطلوبة تتجاوز المخزون', 'Requested quantity exceeds stock'), true);
          return prev;
        }
        return prev.map((c, i) => (i === idx ? { ...c, quantity: nextQty } : c));
      }
      return [...prev, { product, quantity: 1, lineDiscount: 0 }];
    });
  };

  const handleBarcodeSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const code = barcodeInput.trim();
    if (!code) return;
    const match = snapshot.products.find(
      (p) => !p.isArchived && (p.barcode === code || p.sku.toLowerCase() === code.toLowerCase())
    );
    if (!match) {
      onToast(t(lang, `لم يتم العثور على باركود: ${code}`, `Barcode not found: ${code}`), true);
    } else {
      addProductToCart(match);
    }
    setBarcodeInput('');
    barcodeRef.current?.focus();
  };

  const subtotal = useMemo(
    () => cart.reduce((s, c) => s + Math.max(0, c.product.sellingPrice * c.quantity - c.lineDiscount), 0),
    [cart]
  );
  const netTotal = Math.max(0, subtotal - invoiceDiscount);
  const parsedCash = paymentMethod === 'CASH' || paymentMethod === 'MIXED' ? Number(cashAmount || 0) : 0;
  const parsedBank = paymentMethod === 'BANK_TRANSFER' || paymentMethod === 'MIXED' ? Number(bankAmount || 0) : 0;
  const tendered = parsedCash + parsedBank;
  const changeAmount = Math.max(0, tendered - netTotal);
  const remainingAmount = Math.max(0, netTotal - tendered);

  const handlePaymentModeChange = (mode: PaymentMethod) => {
    setPaymentMethod(mode);
    if (mode === 'CASH') {
      setCashAmount(String(netTotal));
      setBankAmount('0');
    } else if (mode === 'BANK_TRANSFER') {
      setCashAmount('0');
      setBankAmount(String(netTotal));
    } else if (mode === 'CREDIT') {
      setCashAmount('0');
      setBankAmount('0');
    }
  };

  const handleCheckout = async () => {
    if (cart.length === 0) return;
    setSubmitting(true);
    try {
      const cashVal =
        paymentMethod === 'CASH'
          ? cashAmount === ''
            ? netTotal
            : Number(cashAmount)
          : paymentMethod === 'MIXED'
            ? Number(cashAmount || 0)
            : 0;
      const bankVal =
        paymentMethod === 'BANK_TRANSFER'
          ? bankAmount === ''
            ? netTotal
            : Number(bankAmount)
          : paymentMethod === 'MIXED'
            ? Number(bankAmount || 0)
            : 0;

      const invoice = await onCompleteSale({
        lines: cart.map((c) => ({
          productId: c.product.id,
          quantity: c.quantity,
          lineDiscount: c.lineDiscount
        })),
        customerId,
        invoiceDiscount,
        paymentMethod,
        cashAmount: cashVal,
        bankAmount: bankVal,
        isCreditSale: paymentMethod === 'CREDIT' || cashVal + bankVal < netTotal - 0.01,
        notes,
        cashierId: currentUser.id
      });
      setCart([]);
      setInvoiceDiscount(0);
      setCashAmount('');
      setBankAmount('');
      setNotes('');
      setReceiptInvoice(invoice);
      onToast(t(lang, `تم إصدار الفاتورة ${invoice.invoiceNumber}`, `Invoice ${invoice.invoiceNumber} issued`));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Checkout failed', true);
    } finally {
      setSubmitting(false);
    }
  };

  const handlePrint = async (invoice: SaleInvoice) => {
    const items = snapshot.saleItems.filter((i) => i.invoiceId === invoice.id);
    const html = buildInvoiceHtml(invoice, items, snapshot.settings);
    if (window.ashriElectron?.printReceiptHtml) {
      await window.ashriElectron.printReceiptHtml(html);
    } else {
      const win = window.open('', '_blank', 'width=420,height=680');
      if (win) {
        win.document.write(html);
        win.document.close();
        win.focus();
        win.print();
      }
    }
  };

  return (
    <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
      <div className="xl:col-span-7 space-y-4">
        <GlassCard className="p-4 space-y-3">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <form onSubmit={handleBarcodeSubmit} className="relative">
              <Barcode className="w-4 h-4 absolute top-3.5 start-3.5 text-ashri-burgundy dark:text-ashri-rose" />
              <input
                ref={barcodeRef}
                value={barcodeInput}
                onChange={(e) => setBarcodeInput(e.target.value)}
                placeholder={t(lang, 'امسح الباركود واضغط Enter...', 'Scan barcode & press Enter...')}
                className={`${GlassInputClass} ps-10`}
              />
            </form>
            <div className="relative">
              <Search className="w-4 h-4 absolute top-3.5 start-3.5 opacity-60" />
              <input
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder={t(lang, 'بحث بالاسم أو SKU أو الماركة...', 'Search product, SKU, brand...')}
                className={`${GlassInputClass} ps-10`}
              />
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            <GlassButton
              size="sm"
              variant={selectedCat === 'ALL' ? 'primary' : 'secondary'}
              onClick={() => setSelectedCat('ALL')}
            >
              {t(lang, 'كل الأقسام', 'All Categories')}
            </GlassButton>
            {snapshot.categories
              .filter((c) => !c.isArchived)
              .map((cat) => (
                <GlassButton
                  key={cat.id}
                  size="sm"
                  variant={selectedCat === cat.id ? 'primary' : 'secondary'}
                  onClick={() => setSelectedCat(cat.id)}
                >
                  {lang === 'ar' ? cat.nameAr : cat.nameEn}
                </GlassButton>
              ))}
          </div>
        </GlassCard>

        <div className="grid grid-cols-2 sm:grid-cols-3 gap-3 max-h-[65vh] overflow-y-auto pe-1">
          {activeProducts.map((p) => (
            <GlassCard
              key={p.id}
              interactive
              onClick={() => addProductToCart(p)}
              className="p-3.5 flex flex-col justify-between gap-2"
            >
              <div>
                <div className="flex items-start justify-between gap-2">
                  <span className="text-[11px] font-bold px-2 py-0.5 rounded-full bg-ashri-blush dark:bg-white/10 text-ashri-burgundy dark:text-ashri-rose">
                    {p.brand || 'ASHRI'}
                  </span>
                  <span
                    className={`text-[11px] font-bold px-2 py-0.5 rounded-full tabular-nums ${
                      p.quantity <= p.minStock
                        ? 'bg-amber-500/20 text-amber-800 dark:text-amber-300'
                        : 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                    }`}
                  >
                    {p.quantity}
                  </span>
                </div>
                <h4 className="font-bold text-sm mt-2 line-clamp-2">{lang === 'ar' ? p.name : p.nameEn || p.name}</h4>
                <p className="text-[11px] opacity-65 tabular-nums mt-0.5">{p.barcode}</p>
              </div>
              <div className="pt-2 border-t border-ashri-rose/20 flex items-center justify-between">
                <span className="font-extrabold text-sm text-ashri-burgundy dark:text-ashri-rose tabular-nums">
                  {formatCurrency(p.sellingPrice, currency)}
                </span>
                <Plus className="w-4 h-4 text-ashri-gold" />
              </div>
            </GlassCard>
          ))}
        </div>
      </div>

      <GlassCard className="xl:col-span-5 p-5 flex flex-col justify-between gap-4">
        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="font-bold text-base flex items-center gap-2">
              <ShoppingCart className="w-5 h-5 text-ashri-burgundy dark:text-ashri-rose" />
              {t(lang, 'سلة المبيعات', 'Sales Cart')} ({cart.length})
            </h3>
            {cart.length > 0 && (
              <GlassButton size="sm" variant="ghost" onClick={() => setCart([])}>
                <Trash2 className="w-4 h-4 text-rose-600" />
                {t(lang, 'إفراغ', 'Clear')}
              </GlassButton>
            )}
          </div>

          <div className="flex items-center gap-2">
            <UserCheck className="w-4 h-4 opacity-70 shrink-0" />
            <select
              value={customerId ?? ''}
              onChange={(e) => setCustomerId(e.target.value ? Number(e.target.value) : null)}
              className={GlassInputClass}
            >
              <option value="">{t(lang, 'عميل نقدي (مباشر)', 'Walk-in Cash Customer')}</option>
              {snapshot.customers.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name} ({c.phone})
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-2 max-h-60 overflow-y-auto">
            {cart.length === 0 ? (
              <p className="text-sm opacity-65 text-center py-8">
                {t(lang, 'أضف منتجات عبر النقر أو مسح الباركود', 'Click products or scan a barcode to start')}
              </p>
            ) : (
              cart.map((line) => (
                <div
                  key={line.product.id}
                  className="rounded-2xl p-3 bg-white/50 dark:bg-white/5 border border-ashri-rose/20 space-y-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-sm">{line.product.name}</span>
                    <button
                      type="button"
                      onClick={() => setCart((prev) => prev.filter((x) => x.product.id !== line.product.id))}
                      className="text-rose-600 hover:opacity-80"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                  <div className="flex items-center justify-between gap-2 text-xs">
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() =>
                          setCart((prev) =>
                            prev
                              .map((x) =>
                                x.product.id === line.product.id ? { ...x, quantity: x.quantity - 1 } : x
                              )
                              .filter((x) => x.quantity > 0)
                          )
                        }
                        className="w-7 h-7 rounded-xl bg-ashri-blush dark:bg-white/10 flex items-center justify-center"
                      >
                        <Minus className="w-3.5 h-3.5" />
                      </button>
                      <span className="w-8 text-center font-bold tabular-nums">{line.quantity}</span>
                      <button
                        type="button"
                        onClick={() => addProductToCart(line.product)}
                        className="w-7 h-7 rounded-xl bg-ashri-blush dark:bg-white/10 flex items-center justify-center"
                      >
                        <Plus className="w-3.5 h-3.5" />
                      </button>
                    </div>
                    <div className="flex items-center gap-1">
                      <span className="opacity-70">{t(lang, 'خصم:', 'Disc:')}</span>
                      <input
                        type="number"
                        min={0}
                        value={line.lineDiscount}
                        onChange={(e) => {
                          const val = Math.max(0, Number(e.target.value || 0));
                          setCart((prev) =>
                            prev.map((x) =>
                              x.product.id === line.product.id ? { ...x, lineDiscount: val } : x
                            )
                          );
                        }}
                        className="w-20 rounded-xl px-2 py-1 text-xs bg-white/75 dark:bg-black/30 border border-ashri-rose/30 tabular-nums"
                      />
                    </div>
                    <span className="font-bold tabular-nums text-ashri-burgundy dark:text-ashri-rose">
                      {formatCurrency(Math.max(0, line.product.sellingPrice * line.quantity - line.lineDiscount), currency)}
                    </span>
                  </div>
                </div>
              ))
            )}
          </div>
        </div>

        <div className="space-y-3 pt-3 border-t border-ashri-rose/25">
          <div className="grid grid-cols-2 gap-2 text-xs">
            <label className="space-y-1">
              <span className="opacity-75">{t(lang, 'خصم الفاتورة', 'Invoice Discount')}</span>
              <input
                type="number"
                min={0}
                value={invoiceDiscount}
                onChange={(e) => setInvoiceDiscount(Math.max(0, Number(e.target.value || 0)))}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span className="opacity-75">{t(lang, 'ملاحظات', 'Notes')}</span>
              <input
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder={t(lang, 'اختياري', 'Optional')}
                className={GlassInputClass}
              />
            </label>
          </div>

          <div className="grid grid-cols-4 gap-1.5">
            {(['CASH', 'BANK_TRANSFER', 'MIXED', 'CREDIT'] as PaymentMethod[]).map((mode) => (
              <GlassButton
                key={mode}
                size="sm"
                variant={paymentMethod === mode ? 'primary' : 'secondary'}
                onClick={() => handlePaymentModeChange(mode)}
              >
                {mode === 'CASH'
                  ? t(lang, 'نقدي', 'Cash')
                  : mode === 'BANK_TRANSFER'
                    ? t(lang, 'بنكي', 'Bank')
                    : mode === 'MIXED'
                      ? t(lang, 'مختلط', 'Mixed')
                      : t(lang, 'آجل', 'Credit')}
              </GlassButton>
            ))}
          </div>

          {(paymentMethod === 'CASH' || paymentMethod === 'MIXED') && (
            <input
              type="number"
              min={0}
              value={cashAmount}
              onChange={(e) => setCashAmount(e.target.value)}
              placeholder={t(lang, `المبلغ النقدي (الافتراضي ${netTotal})`, `Cash Amount (default ${netTotal})`)}
              className={GlassInputClass}
            />
          )}
          {(paymentMethod === 'BANK_TRANSFER' || paymentMethod === 'MIXED') && (
            <input
              type="number"
              min={0}
              value={bankAmount}
              onChange={(e) => setBankAmount(e.target.value)}
              placeholder={t(lang, `التحويل البنكي (الافتراضي ${netTotal})`, `Bank Transfer (default ${netTotal})`)}
              className={GlassInputClass}
            />
          )}

          <div className="rounded-2xl p-3.5 bg-ashri-blush/55 dark:bg-white/5 space-y-1 text-sm">
            <div className="flex justify-between">
              <span>{t(lang, 'الإجمالي الفرعي', 'Subtotal')}</span>
              <span className="tabular-nums font-semibold">{formatCurrency(subtotal, currency)}</span>
            </div>
            <div className="flex justify-between text-base font-extrabold text-ashri-burgundy dark:text-ashri-rose">
              <span>{t(lang, 'الصافي المستحق', 'Net Total')}</span>
              <span className="tabular-nums">{formatCurrency(netTotal, currency)}</span>
            </div>
            {tendered > 0 && changeAmount > 0 && (
              <div className="flex justify-between text-xs text-emerald-700 dark:text-emerald-300 font-bold">
                <span>{t(lang, 'الباقي للعميل', 'Change Due')}</span>
                <span className="tabular-nums">{formatCurrency(changeAmount, currency)}</span>
              </div>
            )}
            {paymentMethod === 'CREDIT' && (
              <div className="flex justify-between text-xs text-amber-700 dark:text-amber-300 font-bold">
                <span>{t(lang, 'المتبقي على العميل', 'Balance Due')}</span>
                <span className="tabular-nums">{formatCurrency(remainingAmount, currency)}</span>
              </div>
            )}
          </div>

          <GlassButton
            size="lg"
            className="w-full"
            disabled={cart.length === 0 || submitting}
            onClick={() => void handleCheckout()}
          >
            <CheckCircle2 className="w-5 h-5" />
            {t(lang, 'إتمام البيع وإصدار الفاتورة', 'Complete Sale & Print')}
          </GlassButton>
        </div>
      </GlassCard>

      <GlassModal
        open={receiptInvoice != null}
        onClose={() => setReceiptInvoice(null)}
        title={t(lang, 'تم إتمام عملية البيع بنجاح', 'Sale Completed Successfully')}
        maxWidth="max-w-md"
      >
        {receiptInvoice && (
          <div className="space-y-4">
            <div className="rounded-2xl p-4 bg-ashri-blush/50 dark:bg-white/5 space-y-1.5 text-sm">
              <div className="flex justify-between">
                <span>{t(lang, 'رقم الفاتورة', 'Invoice #')}</span>
                <strong className="tabular-nums">{receiptInvoice.invoiceNumber}</strong>
              </div>
              <div className="flex justify-between">
                <span>{t(lang, 'العميل', 'Customer')}</span>
                <strong>{receiptInvoice.customerName}</strong>
              </div>
              <div className="flex justify-between">
                <span>{t(lang, 'الإجمالي', 'Total')}</span>
                <strong className="tabular-nums text-ashri-burgundy dark:text-ashri-rose">
                  {formatCurrency(receiptInvoice.totalAmount, currency)}
                </strong>
              </div>
              <div className="flex justify-between">
                <span>{t(lang, 'المدفوع', 'Paid')}</span>
                <strong className="tabular-nums">{formatCurrency(receiptInvoice.paidAmount, currency)}</strong>
              </div>
            </div>
            <div className="flex gap-2 justify-end">
              <GlassButton variant="secondary" onClick={() => setReceiptInvoice(null)}>
                {t(lang, 'إغلاق', 'Close')}
              </GlassButton>
              <GlassButton onClick={() => void handlePrint(receiptInvoice)}>
                <Printer className="w-4 h-4" />
                {t(lang, 'طباعة الإيصال', 'Print Receipt')}
              </GlassButton>
            </div>
          </div>
        )}
      </GlassModal>
    </div>
  );
};
