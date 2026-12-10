import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpRight,
  Banknote,
  Boxes,
  CalendarClock,
  CreditCard,
  DollarSign,
  Lock,
  Package,
  ShoppingBag,
  TrendingUp
} from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis
} from 'recharts';
import { GlassButton, GlassCard } from '../components/LiquidGlass';
import { t, type AppSection, type Lang } from '../i18n/strings';
import { calculateAccounting, formatCurrency } from '../storage/accounting';
import { canAccessFinancials, canViewProfitLoss, hasPermission } from '../storage/rbac';
import type { AppSnapshot, UserAccount } from '../storage/types';

interface DashboardPageProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onNavigate: (section: AppSection) => void;
}

type DateFilter = 'today' | '7d' | '30d' | 'all';

export const DashboardPage: React.FC<DashboardPageProps> = ({
  snapshot,
  currentUser,
  lang,
  onNavigate
}) => {
  const [period, setPeriod] = useState<DateFilter>('30d');
  const canFin = canAccessFinancials(currentUser);
  const canSeeProfit = canViewProfitLoss(currentUser);
  const canReports = hasPermission(currentUser, 'VIEW_REPORTS');
  const canPos = hasPermission(currentUser, 'CREATE_INVOICE');
  const canInv = hasPermission(currentUser, 'VIEW_INVENTORY');
  const currency = snapshot.settings.currencyCode;

  const fromEpoch = useMemo(() => {
    const now = new Date();
    if (period === 'today') {
      return new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
    }
    if (period === '7d') return Date.now() - 7 * 86_400_000;
    if (period === '30d') return Date.now() - 30 * 86_400_000;
    return undefined;
  }, [period]);

  const summary = useMemo(() => calculateAccounting(snapshot, fromEpoch), [snapshot, fromEpoch]);

  const dailySeries = useMemo(() => {
    if (!canFin && !canReports) return [];
    const map = new Map<string, { day: string; sales: number; profit: number }>();
    const filtered = snapshot.saleInvoices.filter((i) => !fromEpoch || i.createdAt >= fromEpoch);
    for (const inv of filtered) {
      const key = new Date(inv.createdAt).toLocaleDateString(lang === 'ar' ? 'ar-SD' : 'en-US', {
        month: 'short',
        day: 'numeric'
      });
      const items = snapshot.saleItems.filter((it) => it.invoiceId === inv.id);
      const cost = items.reduce((s, it) => s + Math.max(0, it.quantity - it.returnedQuantity) * it.historicalCost, 0);
      const existing = map.get(key) ?? { day: key, sales: 0, profit: 0 };
      existing.sales += inv.totalAmount;
      existing.profit += inv.totalAmount - cost;
      map.set(key, existing);
    }
    return Array.from(map.values()).reverse().slice(-10);
  }, [snapshot.saleInvoices, snapshot.saleItems, fromEpoch, lang, canFin, canReports]);

  const categorySeries = useMemo(() => {
    if (!canFin && !canReports) return [];
    const catTotals = new Map<number, number>();
    const prodCat = new Map<number, number>(snapshot.products.map((p) => [p.id, p.categoryId]));
    const filteredIds = new Set(snapshot.saleInvoices.filter((i) => !fromEpoch || i.createdAt >= fromEpoch).map((i) => i.id));
    for (const item of snapshot.saleItems) {
      if (!filteredIds.has(item.invoiceId)) continue;
      const cid = prodCat.get(item.productId) ?? 0;
      catTotals.set(cid, (catTotals.get(cid) ?? 0) + item.lineTotal);
    }
    return snapshot.categories
      .filter((c) => !c.isArchived)
      .map((c) => ({
        name: lang === 'ar' ? c.nameAr : c.nameEn,
        sales: catTotals.get(c.id) ?? 0
      }))
      .filter((c) => c.sales > 0)
      .sort((a, b) => b.sales - a.sales)
      .slice(0, 6);
  }, [snapshot.categories, snapshot.products, snapshot.saleInvoices, snapshot.saleItems, fromEpoch, lang, canFin, canReports]);

  const lowStockProducts = useMemo(
    () => snapshot.products.filter((p) => !p.isArchived && p.quantity <= p.minStock),
    [snapshot.products]
  );

  const expiringProducts = useMemo(() => {
    const threshold = Date.now() + 45 * 86_400_000;
    return snapshot.products.filter((p) => !p.isArchived && p.expirationDate != null && p.expirationDate <= threshold);
  }, [snapshot.products]);

  const kpiCards = [
    ...(canFin || canReports
      ? [
          {
            label: t(lang, 'صافي المبيعات', 'Net Sales'),
            value: formatCurrency(summary.netSales, currency),
            icon: TrendingUp,
            accent: 'text-ashri-burgundy dark:text-ashri-rose'
          }
        ]
      : []),
    ...(canSeeProfit
      ? [
          {
            label: t(lang, 'صافي الربح', 'Net Profit'),
            value: formatCurrency(summary.netProfit, currency),
            icon: DollarSign,
            accent: summary.netProfit >= 0 ? 'text-emerald-700 dark:text-emerald-400' : 'text-rose-600'
          }
        ]
      : []),
    ...(canFin
      ? [
          {
            label: t(lang, 'المبيعات النقدية', 'Cash Collected'),
            value: formatCurrency(summary.totalCashSales, currency),
            icon: Banknote,
            accent: 'text-ashri-gold'
          },
          {
            label: t(lang, 'التحويلات البنكية', 'Bank Transfers'),
            value: formatCurrency(summary.totalBankTransfers, currency),
            icon: CreditCard,
            accent: 'text-indigo-700 dark:text-indigo-300'
          },
          {
            label: t(lang, 'قيمة المخزون (بالتكلفة)', 'Inventory Valuation'),
            value: formatCurrency(summary.inventoryValuation, currency),
            icon: Package,
            accent: 'text-ashri-burgundy dark:text-ashri-rose'
          },
          {
            label: t(lang, 'المصروفات التشغيلية', 'Operating Expenses'),
            value: formatCurrency(summary.operatingExpenses, currency),
            icon: ShoppingBag,
            accent: 'text-amber-700 dark:text-amber-400'
          }
        ]
      : [
          {
            label: t(lang, 'المنتجات النشطة', 'Active Products'),
            value: String(snapshot.products.filter((p) => !p.isArchived).length),
            icon: Boxes,
            accent: 'text-ashri-burgundy dark:text-ashri-rose'
          },
          {
            label: t(lang, 'تنبيهات نقص المخزون', 'Low Stock Items'),
            value: String(lowStockProducts.length),
            icon: AlertTriangle,
            accent: lowStockProducts.length > 0 ? 'text-amber-700 dark:text-amber-400' : 'text-emerald-700'
          }
        ])
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          {(['today', '7d', '30d', 'all'] as DateFilter[]).map((f) => (
            <GlassButton
              key={f}
              size="sm"
              variant={period === f ? 'primary' : 'secondary'}
              onClick={() => setPeriod(f)}
            >
              {f === 'today'
                ? t(lang, 'اليوم', 'Today')
                : f === '7d'
                  ? t(lang, '٧ أيام', '7 Days')
                  : f === '30d'
                    ? t(lang, '٣٠ يوماً', '30 Days')
                    : t(lang, 'الكل', 'All Time')}
            </GlassButton>
          ))}
        </div>
        <div className="flex items-center gap-2">
          {canPos && (
            <GlassButton variant="gold" size="sm" onClick={() => onNavigate('pos')}>
              <ArrowUpRight className="w-4 h-4" />
              {t(lang, 'فتح نقطة البيع', 'Open POS')}
            </GlassButton>
          )}
        </div>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {kpiCards.map((card) => {
          const Icon = card.icon;
          return (
            <GlassCard key={card.label} className="p-5 flex items-center justify-between gap-4">
              <div>
                <p className="text-xs font-medium opacity-75 mb-1">{card.label}</p>
                <p className={`text-xl font-extrabold tabular-nums ${card.accent}`}>{card.value}</p>
              </div>
              <div className="w-12 h-12 rounded-2xl bg-ashri-burgundy/10 dark:bg-ashri-rose/15 flex items-center justify-center shrink-0">
                <Icon className="w-6 h-6 text-ashri-burgundy dark:text-ashri-rose" />
              </div>
            </GlassCard>
          );
        })}
      </div>

      {canFin || canReports ? (
        <div className="grid grid-cols-1 xl:grid-cols-3 gap-5">
          <GlassCard className="p-5 xl:col-span-2">
            <h3 className="text-base font-bold mb-4">
              {canSeeProfit
                ? t(lang, 'اتجاه المبيعات والأرباح', 'Sales & Profit Trend')
                : t(lang, 'اتجاه المبيعات', 'Sales Trend')}
            </h3>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={dailySeries}>
                  <defs>
                    <linearGradient id="ashriSalesGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#8D1525" stopOpacity={0.38} />
                      <stop offset="95%" stopColor="#8D1525" stopOpacity={0.02} />
                    </linearGradient>
                    <linearGradient id="ashriProfitGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#C6A16B" stopOpacity={0.35} />
                      <stop offset="95%" stopColor="#C6A16B" stopOpacity={0.02} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" strokeOpacity={0.2} />
                  <XAxis dataKey="day" tick={{ fontSize: 11 }} />
                  <YAxis tick={{ fontSize: 11 }} />
                  <Tooltip />
                  <Area
                    type="monotone"
                    dataKey="sales"
                    name={t(lang, 'المبيعات', 'Sales')}
                    stroke="#8D1525"
                    strokeWidth={2.5}
                    fill="url(#ashriSalesGrad)"
                  />
                  {canSeeProfit && (
                    <Area
                      type="monotone"
                      dataKey="profit"
                      name={t(lang, 'الربح', 'Profit')}
                      stroke="#C6A16B"
                      strokeWidth={2.2}
                      fill="url(#ashriProfitGrad)"
                    />
                  )}
                </AreaChart>
              </ResponsiveContainer>
            </div>
          </GlassCard>

          <GlassCard className="p-5">
            <h3 className="text-base font-bold mb-4">{t(lang, 'المبيعات حسب القسم', 'Sales by Category')}</h3>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={categorySeries} layout="vertical">
                  <CartesianGrid strokeDasharray="3 3" strokeOpacity={0.2} />
                  <XAxis type="number" tick={{ fontSize: 11 }} />
                  <YAxis type="category" dataKey="name" width={110} tick={{ fontSize: 11 }} />
                  <Tooltip />
                  <Bar dataKey="sales" name={t(lang, 'المبيعات', 'Sales')} fill="#8D1525" radius={[0, 10, 10, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </GlassCard>
        </div>
      ) : (
        <GlassCard className="p-5 flex items-center gap-3 text-sm opacity-80">
          <Lock className="w-5 h-5 text-ashri-burgundy dark:text-ashri-rose shrink-0" />
          <span>
            {t(
              lang,
              'البيانات المالية وإحصائيات الإيرادات والأرباح محجوبة وفق صلاحيات حسابك.',
              'Financial analytics, revenue metrics, and profit charts are restricted for your role.'
            )}
          </span>
        </GlassCard>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        <GlassCard className="p-5">
          <div className="flex items-center justify-between mb-3">
            <h3 className="text-base font-bold flex items-center gap-2">
              <AlertTriangle className="w-4 h-4 text-amber-600" />
              {t(lang, 'تنبيهات المخزون والصلاحية', 'Inventory & Expiry Alerts')}
            </h3>
            {canInv && (
              <GlassButton size="sm" variant="ghost" onClick={() => onNavigate('inventory')}>
                {t(lang, 'عرض الكل', 'View All')}
              </GlassButton>
            )}
          </div>
          <div className="space-y-2 max-h-56 overflow-y-auto">
            {lowStockProducts.map((p) => (
              <div
                key={`low-${p.id}`}
                className="flex items-center justify-between rounded-2xl px-3.5 py-2.5 bg-amber-500/10 border border-amber-500/20 text-sm"
              >
                <div>
                  <p className="font-semibold">{p.name}</p>
                  <p className="text-xs opacity-75">{p.sku}</p>
                </div>
                <span className="font-bold text-amber-700 dark:text-amber-300 tabular-nums">
                  {t(lang, `المتبقي ${p.quantity}`, `${p.quantity} left`)}
                </span>
              </div>
            ))}
            {expiringProducts.map((p) => (
              <div
                key={`exp-${p.id}`}
                className="flex items-center justify-between rounded-2xl px-3.5 py-2.5 bg-rose-500/10 border border-rose-500/20 text-sm"
              >
                <div className="flex items-center gap-2">
                  <CalendarClock className="w-4 h-4 text-rose-600" />
                  <span>{p.name}</span>
                </div>
                <span className="text-xs font-bold text-rose-600">
                  {p.expirationDate ? new Date(p.expirationDate).toLocaleDateString() : ''}
                </span>
              </div>
            ))}
            {lowStockProducts.length === 0 && expiringProducts.length === 0 && (
              <p className="text-sm opacity-70 py-4 text-center">{t(lang, 'المخزون في حالة ممتازة', 'All inventory levels healthy')}</p>
            )}
          </div>
        </GlassCard>

        {(canFin || canReports) && (
          <GlassCard className="p-5">
            <div className="flex items-center justify-between mb-3">
              <h3 className="text-base font-bold">{t(lang, 'أحدث الفواتير', 'Recent Sales Invoices')}</h3>
              {canReports && (
                <GlassButton size="sm" variant="ghost" onClick={() => onNavigate('reports')}>
                  {t(lang, 'التقارير', 'Reports')}
                </GlassButton>
              )}
            </div>
            <div className="space-y-2 max-h-56 overflow-y-auto">
              {snapshot.saleInvoices.slice(0, 6).map((inv) => (
                <div
                  key={inv.id}
                  className="flex items-center justify-between rounded-2xl px-3.5 py-2.5 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm"
                >
                  <div>
                    <p className="font-bold tabular-nums">{inv.invoiceNumber}</p>
                    <p className="text-xs opacity-75">
                      {inv.customerName} • {new Date(inv.createdAt).toLocaleString()}
                    </p>
                  </div>
                  <div className="text-end">
                    <p className="font-extrabold text-ashri-burgundy dark:text-ashri-rose tabular-nums">
                      {formatCurrency(inv.totalAmount, currency)}
                    </p>
                    <p className="text-[11px] opacity-70">{inv.paymentMethod}</p>
                  </div>
                </div>
              ))}
            </div>
          </GlassCard>
        )}
      </div>
    </div>
  );
};
