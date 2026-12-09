import React, { useMemo, useState } from 'react';
import { ArrowDownCircle, ArrowUpCircle, Download, Lock, Plus, Unlock } from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import { calculateAccounting, formatCurrency } from '../storage/accounting';
import type {
  AppSnapshot,
  CashMovementType,
  Expense,
  ExpenseCategory,
  UserAccount
} from '../storage/types';

interface FinanceProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onAddExpense: (exp: Omit<Expense, 'id' | 'createdAt'>) => Promise<void>;
  onOpenShift: (openingBalance: number, notes: string) => Promise<void>;
  onCashMovement: (type: CashMovementType, amount: number, reason: string) => Promise<void>;
  onCloseShift: (actualBalance: number, notes: string) => Promise<void>;
  onToast: (msg: string, isError?: boolean) => void;
}

export const ExpensesPage: React.FC<Pick<FinanceProps, 'snapshot' | 'currentUser' | 'lang' | 'onAddExpense' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onAddExpense,
  onToast
}) => {
  const [category, setCategory] = useState<ExpenseCategory>('RENT');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [paidFromCashDrawer, setPaidFromCashDrawer] = useState(true);
  const currency = snapshot.settings.currencyCode;

  const submitExp = async (e: React.FormEvent) => {
    e.preventDefault();
    const val = Number(amount);
    if (val <= 0 || !description.trim()) return;
    await onAddExpense({
      category,
      amount: val,
      description: description.trim(),
      paidFromCashDrawer,
      expenseDate: Date.now(),
      userId: currentUser.id,
      userName: currentUser.fullName,
      isDemo: false
    });
    setAmount('');
    setDescription('');
    onToast(t(lang, 'تم تسجيل المصروف بنجاح', 'Expense recorded'));
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'تسجيل مصروف تشغيلي', 'Record Operating Expense')}</h3>
        <form onSubmit={(e) => void submitExp(e)} className="space-y-3 text-sm">
          <select value={category} onChange={(e) => setCategory(e.target.value as ExpenseCategory)} className={GlassInputClass}>
            <option value="RENT">{t(lang, 'الإيجار', 'Rent')}</option>
            <option value="ELECTRICITY">{t(lang, 'الكهرباء', 'Electricity')}</option>
            <option value="WATER">{t(lang, 'المياه', 'Water')}</option>
            <option value="SALARIES">{t(lang, 'الرواتب', 'Salaries')}</option>
            <option value="TRANSPORTATION">{t(lang, 'النقل والتوصيل', 'Transportation')}</option>
            <option value="MAINTENANCE">{t(lang, 'الصيانة والتغليف', 'Maintenance & Packaging')}</option>
            <option value="OTHER">{t(lang, 'مصروفات أخرى', 'Other')}</option>
          </select>
          <input type="number" min={1} value={amount} onChange={(e) => setAmount(e.target.value)} placeholder={t(lang, 'المبلغ', 'Amount')} className={GlassInputClass} />
          <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder={t(lang, 'البيان / الوصف', 'Description')} className={GlassInputClass} />
          <label className="flex items-center gap-2 text-xs">
            <input type="checkbox" checked={paidFromCashDrawer} onChange={(e) => setPaidFromCashDrawer(e.target.checked)} />
            {t(lang, 'صرف مباشر من درج الخزينة', 'Paid directly from cash drawer')}
          </label>
          <GlassButton type="submit" className="w-full"><Plus className="w-4 h-4" />{t(lang, 'حفظ المصروف', 'Save Expense')}</GlassButton>
        </form>
      </GlassCard>

      <GlassCard className="p-5 lg:col-span-2">
        <h3 className="font-bold text-base mb-4">{t(lang, 'سجل المصروفات', 'Expense Ledger')}</h3>
        <div className="space-y-2 max-h-[60vh] overflow-y-auto">
          {snapshot.expenses.map((ex) => (
            <div key={ex.id} className="flex items-center justify-between rounded-2xl px-4 py-3 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm">
              <div>
                <p className="font-bold">{ex.description}</p>
                <p className="text-xs opacity-75">{ex.category} • {ex.userName} • {new Date(ex.expenseDate).toLocaleDateString()}</p>
              </div>
              <strong className="text-rose-600 tabular-nums">{formatCurrency(ex.amount, currency)}</strong>
            </div>
          ))}
        </div>
      </GlassCard>
    </div>
  );
};

export const CashRegisterPage: React.FC<Pick<FinanceProps, 'snapshot' | 'lang' | 'onOpenShift' | 'onCashMovement' | 'onCloseShift' | 'onToast'>> = ({
  snapshot,
  lang,
  onOpenShift,
  onCashMovement,
  onCloseShift,
  onToast
}) => {
  const openShift = snapshot.cashShifts.find((s) => s.status === 'OPEN') ?? null;
  const [openingBal, setOpeningBal] = useState('50000');
  const [actualBal, setActualBal] = useState('');
  const [shiftNotes, setShiftNotes] = useState('');
  const [movAmount, setMovAmount] = useState('');
  const [movReason, setMovReason] = useState('');
  const currency = snapshot.settings.currencyCode;

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
      <GlassCard className="p-5 space-y-4">
        <h3 className="font-bold text-base">{t(lang, 'حالة الوردية الحالية', 'Active Shift & Cash Drawer')}</h3>
        {!openShift ? (
          <div className="space-y-3 text-sm">
            <input type="number" min={0} value={openingBal} onChange={(e) => setOpeningBal(e.target.value)} placeholder={t(lang, 'الرصيد الافتتاحي', 'Opening Cash Balance')} className={GlassInputClass} />
            <input value={shiftNotes} onChange={(e) => setShiftNotes(e.target.value)} placeholder={t(lang, 'ملاحظات الفتح', 'Opening notes')} className={GlassInputClass} />
            <GlassButton className="w-full" onClick={() => void onOpenShift(Number(openingBal || 0), shiftNotes).then(() => onToast(t(lang, 'تم فتح الوردية', 'Shift opened')))}>
              <Unlock className="w-4 h-4" />
              {t(lang, 'فتح وردية جديدة', 'Open New Shift')}
            </GlassButton>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-2.5 text-xs tabular-nums">
              <div className="rounded-2xl p-3 bg-white/50 dark:bg-white/5"><span>{t(lang, 'الافتتاحي', 'Opening')}</span><div className="font-bold text-sm mt-1">{formatCurrency(openShift.openingBalance, currency)}</div></div>
              <div className="rounded-2xl p-3 bg-white/50 dark:bg-white/5"><span>{t(lang, 'المبيعات النقدية', 'Cash Sales')}</span><div className="font-bold text-sm mt-1 text-emerald-700 dark:text-emerald-400">{formatCurrency(openShift.cashSales, currency)}</div></div>
              <div className="rounded-2xl p-3 bg-white/50 dark:bg-white/5"><span>{t(lang, 'الإيداعات', 'Deposits')}</span><div className="font-bold text-sm mt-1">{formatCurrency(openShift.cashDeposits, currency)}</div></div>
              <div className="rounded-2xl p-3 bg-white/50 dark:bg-white/5"><span>{t(lang, 'المصروفات والسحب', 'Expenses & Out')}</span><div className="font-bold text-sm mt-1 text-rose-600">{formatCurrency(openShift.cashExpenses + openShift.cashWithdrawals + openShift.cashRefunds, currency)}</div></div>
            </div>
            <div className="rounded-2xl p-4 bg-ashri-blush/60 dark:bg-white/10 flex justify-between items-center">
              <span className="font-bold">{t(lang, 'الرصيد المتوقع بالدرج', 'Expected Closing Balance')}</span>
              <strong className="text-lg text-ashri-burgundy dark:text-ashri-rose tabular-nums">{formatCurrency(openShift.expectedClosingBalance, currency)}</strong>
            </div>

            <div className="flex flex-wrap gap-2">
              <input type="number" min={1} value={movAmount} onChange={(e) => setMovAmount(e.target.value)} placeholder={t(lang, 'المبلغ', 'Amount')} className={`${GlassInputClass} max-w-[140px]`} />
              <input value={movReason} onChange={(e) => setMovReason(e.target.value)} placeholder={t(lang, 'السبب', 'Reason')} className={`${GlassInputClass} flex-1`} />
              <GlassButton size="sm" variant="gold" onClick={() => void onCashMovement('DEPOSIT', Number(movAmount || 0), movReason || 'إيداع').then(() => { setMovAmount(''); setMovReason(''); onToast(t(lang, 'تم تسجيل الإيداع', 'Deposit recorded')); })}>
                <ArrowDownCircle className="w-4 h-4" />{t(lang, 'إيداع', 'Deposit')}
              </GlassButton>
              <GlassButton size="sm" variant="secondary" onClick={() => void onCashMovement('WITHDRAWAL', Number(movAmount || 0), movReason || 'سحب').then(() => { setMovAmount(''); setMovReason(''); onToast(t(lang, 'تم تسجيل السحب', 'Withdrawal recorded')); })}>
                <ArrowUpCircle className="w-4 h-4" />{t(lang, 'سحب', 'Withdraw')}
              </GlassButton>
            </div>

            <div className="pt-3 border-t border-ashri-rose/25 space-y-2">
              <input type="number" min={0} value={actualBal} onChange={(e) => setActualBal(e.target.value)} placeholder={t(lang, 'الجرد الفعلي للنقدية عند الإغلاق', 'Actual counted closing cash')} className={GlassInputClass} />
              <GlassButton variant="danger" className="w-full" onClick={() => void onCloseShift(Number(actualBal || openShift.expectedClosingBalance), shiftNotes).then(() => { setActualBal(''); onToast(t(lang, 'تم إغلاق الوردية وحفظ المطابقة', 'Shift closed & reconciled')); })}>
                <Lock className="w-4 h-4" />
                {t(lang, 'إغلاق الوردية (تقرير Z)', 'Close Shift (Z-Report)')}
              </GlassButton>
            </div>
          </div>
        )}
      </GlassCard>

      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'أرشيف الورديات', 'Shift History')}</h3>
        <div className="space-y-2 max-h-[60vh] overflow-y-auto">
          {snapshot.cashShifts.map((sh) => (
            <div key={sh.id} className="rounded-2xl p-3.5 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm flex justify-between">
              <div>
                <p className="font-bold">{sh.openedByName} ({sh.status})</p>
                <p className="text-xs opacity-70">{new Date(sh.openedAt).toLocaleString()}</p>
              </div>
              <div className="text-end tabular-nums">
                <p className="font-bold">{formatCurrency(sh.actualClosingBalance ?? sh.expectedClosingBalance, currency)}</p>
                <p className={`text-xs ${sh.difference === 0 ? 'text-emerald-600' : 'text-amber-700'}`}>
                  {t(lang, 'الفرق:', 'Diff:')} {formatCurrency(sh.difference, currency)}
                </p>
              </div>
            </div>
          ))}
        </div>
      </GlassCard>
    </div>
  );
};

export const ReportsPage: React.FC<{ snapshot: AppSnapshot; currentUser: UserAccount; lang: Lang }> = ({
  snapshot,
  currentUser,
  lang
}) => {
  const canSeeProfit = currentUser.permissions.includes('PROFIT_VISIBILITY');
  const currency = snapshot.settings.currencyCode;
  const summary = useMemo(() => calculateAccounting(snapshot), [snapshot]);

  const exportCsv = () => {
    const headers = ['InvoiceNumber,Date,Customer,Subtotal,Discount,Total,Paid,Remaining,PaymentMethod,Status'];
    const rows = snapshot.saleInvoices.map(
      (i) =>
        `${i.invoiceNumber},${new Date(i.createdAt).toISOString()},"${i.customerName}",${i.subtotal},${i.discount},${i.totalAmount},${i.paidAmount},${i.remainingBalance},${i.paymentMethod},${i.status}`
    );
    const blob = new Blob([headers.concat(rows).join('\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `ashri-sales-report-${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-5">
      <div className="flex justify-end">
        <GlassButton variant="gold" onClick={exportCsv}>
          <Download className="w-4 h-4" />
          {t(lang, 'تصدير التقرير بصيغة CSV', 'Export CSV Report')}
        </GlassButton>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4 tabular-nums">
        <GlassCard className="p-4"><p className="text-xs opacity-70">{t(lang, 'إجمالي المبيعات', 'Gross Sales')}</p><p className="text-lg font-extrabold mt-1">{formatCurrency(summary.grossSales, currency)}</p></GlassCard>
        <GlassCard className="p-4"><p className="text-xs opacity-70">{t(lang, 'صافي المبيعات', 'Net Sales')}</p><p className="text-lg font-extrabold mt-1 text-ashri-burgundy dark:text-ashri-rose">{formatCurrency(summary.netSales, currency)}</p></GlassCard>
        {canSeeProfit && <GlassCard className="p-4"><p className="text-xs opacity-70">{t(lang, 'تكلفة البضاعة المباعة (COGS)', 'COGS')}</p><p className="text-lg font-extrabold mt-1">{formatCurrency(summary.cogs, currency)}</p></GlassCard>}
        {canSeeProfit && <GlassCard className="p-4"><p className="text-xs opacity-70">{t(lang, 'صافي الربح النهائي', 'Final Net Profit')}</p><p className="text-lg font-extrabold mt-1 text-emerald-700 dark:text-emerald-400">{formatCurrency(summary.netProfit, currency)}</p></GlassCard>}
      </div>

      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-3">{t(lang, 'ملخص الفواتير والأداء المالي', 'Sales Invoice Audit Trail')}</h3>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-start">
            <thead className="bg-ashri-blush/50 dark:bg-white/5 text-xs">
              <tr>
                <th className="p-3 text-start">{t(lang, 'رقم الفاتورة', 'Invoice #')}</th>
                <th className="p-3 text-start">{t(lang, 'العميل', 'Customer')}</th>
                <th className="p-3 text-start">{t(lang, 'الكاشير', 'Cashier')}</th>
                <th className="p-3 text-start">{t(lang, 'الإجمالي', 'Total')}</th>
                <th className="p-3 text-start">{t(lang, 'الدفع', 'Method')}</th>
                <th className="p-3 text-start">{t(lang, 'الحالة', 'Status')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-ashri-rose/20">
              {snapshot.saleInvoices.map((inv) => (
                <tr key={inv.id}>
                  <td className="p-3 font-bold tabular-nums">{inv.invoiceNumber}</td>
                  <td className="p-3">{inv.customerName}</td>
                  <td className="p-3">{inv.cashierName}</td>
                  <td className="p-3 font-bold tabular-nums">{formatCurrency(inv.totalAmount, currency)}</td>
                  <td className="p-3 text-xs">{inv.paymentMethod}</td>
                  <td className="p-3 text-xs">{inv.status}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </GlassCard>
    </div>
  );
};
