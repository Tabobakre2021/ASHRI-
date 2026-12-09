import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  BarChart3,
  Bell,
  Boxes,
  FolderTree,
  Globe,
  LayoutDashboard,
  Moon,
  Package,
  Receipt,
  RotateCcw,
  Search,
  Settings,
  ShieldCheck,
  ShoppingBag,
  Sparkles,
  Sun,
  Truck,
  UserCheck,
  Users,
  Wallet
} from 'lucide-react';
import { GlassButton, GlassInputClass, GlassModal } from './components/LiquidGlass';
import { SECTION_TITLES, t, type AppSection, type Lang } from './i18n/strings';
import { UsersPage, SettingsPage } from './pages/AdminPages';
import { CategoriesPage, InventoryPage, ProductsPage } from './pages/CatalogPages';
import { DashboardPage } from './pages/DashboardPage';
import { CashRegisterPage, ExpensesPage, ReportsPage } from './pages/FinancePages';
import { CustomersPage, PurchasesPage, ReturnsPage, SuppliersPage } from './pages/OperationsPages';
import { PosPage } from './pages/PosPage';
import { createStorageAdapter, isElectronRuntime } from './storage/StorageProvider';
import type { AppPermission, AppSnapshot, UserAccount } from './storage/types';

interface NavEntry {
  id: AppSection;
  icon: React.FC<{ className?: string }>;
  requiredPermission?: AppPermission;
}

const NAV_ITEMS: NavEntry[] = [
  { id: 'dashboard', icon: LayoutDashboard },
  { id: 'pos', icon: ShoppingBag, requiredPermission: 'SALES' },
  { id: 'products', icon: Package, requiredPermission: 'PRODUCTS' },
  { id: 'inventory', icon: Boxes, requiredPermission: 'INVENTORY' },
  { id: 'categories', icon: FolderTree, requiredPermission: 'PRODUCTS' },
  { id: 'purchases', icon: Truck, requiredPermission: 'PURCHASES' },
  { id: 'suppliers', icon: UserCheck, requiredPermission: 'PURCHASES' },
  { id: 'customers', icon: Users, requiredPermission: 'SALES' },
  { id: 'returns', icon: RotateCcw, requiredPermission: 'SALES' },
  { id: 'expenses', icon: Receipt, requiredPermission: 'EXPENSES' },
  { id: 'cashRegister', icon: Wallet, requiredPermission: 'SALES' },
  { id: 'reports', icon: BarChart3, requiredPermission: 'REPORTS' },
  { id: 'users', icon: ShieldCheck, requiredPermission: 'USER_MANAGEMENT' },
  { id: 'settings', icon: Settings, requiredPermission: 'SETTINGS' }
];

export const App: React.FC = () => {
  const adapter = useMemo(() => createStorageAdapter(), []);
  const [snapshot, setSnapshot] = useState<AppSnapshot | null>(null);
  const [currentUser, setCurrentUser] = useState<UserAccount | null>(null);
  const [section, setSection] = useState<AppSection>('dashboard');
  const [globalSearch, setGlobalSearch] = useState('');
  const [showNotifications, setShowNotifications] = useState(false);
  const [showSwitchModal, setShowSwitchModal] = useState(false);
  const [loginUsername, setLoginUsername] = useState('admin');
  const [loginPassword, setLoginPassword] = useState('');
  const [clock, setClock] = useState(() => new Date());
  const [toast, setToast] = useState<{ msg: string; isError: boolean } | null>(null);

  const showToast = useCallback((msg: string, isError = false) => {
    setToast({ msg, isError });
    window.setTimeout(() => setToast(null), 3200);
  }, []);

  const refresh = useCallback(async () => {
    const snap = await adapter.getSnapshot();
    setSnapshot(snap);
  }, [adapter]);

  useEffect(() => {
    let mounted = true;
    void adapter.initialize().then((snap) => {
      if (!mounted) return;
      setSnapshot(snap);
      setCurrentUser(snap.users[0] ?? null);
    });
    const timer = window.setInterval(() => setClock(new Date()), 30_000);
    return () => {
      mounted = false;
      window.clearInterval(timer);
    };
  }, [adapter]);

  const lang: Lang = snapshot?.settings.language ?? 'ar';
  const isDark = snapshot?.settings.isDarkMode ?? false;

  useEffect(() => {
    document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr';
    document.documentElement.lang = lang;
    document.documentElement.classList.toggle('dark', isDark);
  }, [lang, isDark]);

  const alerts = useMemo(() => {
    if (!snapshot) return [];
    const list: string[] = [];
    const low = snapshot.products.filter((p) => !p.isArchived && p.quantity <= p.minStock);
    if (low.length > 0) {
      list.push(t(lang, `${low.length} منتج وصل للحد الأدنى للمخزون`, `${low.length} products are low on stock`));
    }
    const debt = snapshot.customers.filter((c) => c.outstandingBalance > 0);
    if (debt.length > 0) {
      list.push(t(lang, `${debt.length} عملاء لديهم رصيد آجل مستحق`, `${debt.length} customers have credit balance due`));
    }
    return list;
  }, [snapshot, lang]);

  const searchResults = useMemo(() => {
    const q = globalSearch.trim().toLowerCase();
    if (!snapshot || !q) return [];
    return snapshot.products
      .filter((p) => p.name.toLowerCase().includes(q) || p.barcode.toLowerCase().includes(q) || p.sku.toLowerCase().includes(q))
      .slice(0, 6);
  }, [snapshot, globalSearch]);

  if (!snapshot || !currentUser) {
    return (
      <div className="h-screen flex flex-col items-center justify-center gap-4">
        <img src="./ashri-logo.jpg" alt="ASHRI BOUTIQUE" className="w-28 h-28 rounded-3xl bg-white p-2 shadow-xl object-contain" />
        <p className="font-bold text-ashri-burgundy dark:text-ashri-rose">جاري تشغيل نظام أشري بوتيك...</p>
      </div>
    );
  }

  const visibleNav = NAV_ITEMS.filter(
    (item) => !item.requiredPermission || currentUser.permissions.includes(item.requiredPermission)
  );

  const toggleDark = () => {
    void adapter
      .updateSettings({ ...snapshot.settings, isDarkMode: !snapshot.settings.isDarkMode }, currentUser.id)
      .then(refresh);
  };

  const toggleLanguage = () => {
    const nextLang = snapshot.settings.language === 'ar' ? 'en' : 'ar';
    void adapter.updateSettings({ ...snapshot.settings, language: nextLang }, currentUser.id).then(refresh);
  };

  const handleExportBackup = async () => {
    const json = await adapter.exportBackupJson();
    if (json) {
      const blob = new Blob([json], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `ashri-backup-${new Date().toISOString().slice(0, 10)}.json`;
      a.click();
      URL.revokeObjectURL(url);
    }
    showToast(t(lang, 'تم إنشاء النسخة الاحتياطية بنجاح', 'Encrypted checksum backup exported'));
  };

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const user = await adapter.authenticateUser(loginUsername, loginPassword);
    if (!user) {
      showToast(t(lang, 'اسم المستخدم أو كلمة المرور غير صحيحة', 'Invalid credentials'), true);
      return;
    }
    setCurrentUser(user);
    setShowSwitchModal(false);
    setLoginPassword('');
    setSection('dashboard');
    showToast(t(lang, `مرحباً ${user.fullName}`, `Welcome ${user.fullName}`));
  };

  return (
    <div className="h-screen w-screen overflow-hidden flex p-3 gap-3">
      {/* Liquid Glass Sidebar */}
      <aside className="liquid-glass w-64 shrink-0 rounded-3xl p-4 flex flex-col justify-between">
        <div className="space-y-4 overflow-y-auto pe-1">
          <div className="rounded-2xl bg-white p-3 shadow-sm flex items-center gap-3">
            <img src="./ashri-logo.jpg" alt="ASHRI BOUTIQUE" className="w-12 h-12 object-contain rounded-xl shrink-0" />
            <div className="min-w-0">
              <h1 className="font-extrabold text-sm text-ashri-burgundy truncate">{snapshot.settings.storeNameAr}</h1>
              <p className="font-serif text-[11px] font-bold text-ashri-gold truncate">{snapshot.settings.storeNameEn}</p>
            </div>
          </div>

          <nav className="space-y-1">
            {visibleNav.map((item) => {
              const Icon = item.icon;
              const active = section === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setSection(item.id)}
                  className={`relative w-full flex items-center gap-3 px-3.5 py-2.5 rounded-2xl text-sm font-semibold transition-colors ${
                    active ? 'text-white' : 'hover:bg-ashri-burgundy/10 dark:hover:bg-white/10'
                  }`}
                >
                  {active && (
                    <motion.div
                      layoutId="activeNavPill"
                      transition={{ type: 'spring', stiffness: 420, damping: 32 }}
                      className="absolute inset-0 rounded-2xl bg-ashri-burgundy shadow-md shadow-ashri-burgundy/30 -z-0"
                    />
                  )}
                  <Icon className="w-4 h-4 relative z-10 shrink-0" />
                  <span className="relative z-10 truncate">
                    {lang === 'ar' ? SECTION_TITLES[item.id].ar : SECTION_TITLES[item.id].en}
                  </span>
                </button>
              );
            })}
          </nav>
        </div>

        <div className="pt-3 border-t border-ashri-rose/25 text-[11px] opacity-75 flex items-center justify-between">
          <span>{isElectronRuntime() ? 'SQLite Desktop' : 'IndexedDB Preview'}</span>
          <span>v1.0.0</span>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0 gap-3">
        {/* Top Bar */}
        <header className="liquid-glass rounded-3xl px-5 py-3 flex flex-wrap items-center justify-between gap-3 relative z-20">
          <div className="flex items-center gap-3">
            <h2 className="text-lg font-extrabold text-ashri-burgundy dark:text-ashri-rose">
              {lang === 'ar' ? SECTION_TITLES[section].ar : SECTION_TITLES[section].en}
            </h2>
            {snapshot.settings.demoModeEnabled && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-bold bg-ashri-gold/20 text-ashri-gold border border-ashri-gold/30">
                <Sparkles className="w-3 h-3" />
                {t(lang, 'بيانات تجريبية', 'Demo Mode')}
              </span>
            )}
          </div>

          <div className="relative w-64 hidden md:block">
            <Search className="w-4 h-4 absolute top-3 start-3 opacity-60" />
            <input
              value={globalSearch}
              onChange={(e) => setGlobalSearch(e.target.value)}
              placeholder={t(lang, 'بحث سريع عن منتج...', 'Quick product lookup...')}
              className={`${GlassInputClass} ps-9 py-2`}
            />
            {searchResults.length > 0 && (
              <div className="liquid-glass-strong absolute top-12 inset-x-0 rounded-2xl p-2 space-y-1 z-40">
                {searchResults.map((p) => (
                  <button
                    key={p.id}
                    type="button"
                    onClick={() => {
                      setGlobalSearch('');
                      setSection('products');
                    }}
                    className="w-full text-start px-3 py-2 rounded-xl hover:bg-ashri-blush/60 dark:hover:bg-white/10 text-xs flex justify-between"
                  >
                    <span className="font-bold">{p.name}</span>
                    <span className="opacity-70 tabular-nums">{p.barcode}</span>
                  </button>
                ))}
              </div>
            )}
          </div>

          <div className="flex items-center gap-2">
            <span className="text-xs font-semibold opacity-75 hidden lg:inline tabular-nums">
              {clock.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
            </span>

            <div className="relative">
              <GlassButton size="sm" variant="secondary" onClick={() => setShowNotifications((s) => !s)} aria-label="Notifications">
                <Bell className="w-4 h-4" />
                {alerts.length > 0 && <span className="text-[10px] font-extrabold text-ashri-burgundy">{alerts.length}</span>}
              </GlassButton>
              {showNotifications && (
                <div className="liquid-glass-strong absolute end-0 top-11 w-72 rounded-2xl p-3 space-y-2 z-40 text-xs">
                  <strong className="block">{t(lang, 'مركز التنبيهات', 'Notification Center')}</strong>
                  {alerts.length === 0 ? (
                    <p className="opacity-70">{t(lang, 'لا توجد تنبيهات جديدة', 'No active alerts')}</p>
                  ) : (
                    alerts.map((al) => (
                      <div key={al} className="p-2 rounded-xl bg-amber-500/15 border border-amber-500/20">
                        {al}
                      </div>
                    ))
                  )}
                </div>
              )}
            </div>

            <GlassButton size="sm" variant="secondary" onClick={toggleLanguage} aria-label="Toggle language">
              <Globe className="w-4 h-4" />
              <span>{lang === 'ar' ? 'EN' : 'عربي'}</span>
            </GlassButton>

            <GlassButton size="sm" variant="secondary" onClick={toggleDark} aria-label="Toggle theme">
              {isDark ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </GlassButton>

            <GlassButton size="sm" variant="primary" onClick={() => setShowSwitchModal(true)}>
              <span>{currentUser.username}</span>
            </GlassButton>
          </div>
        </header>

        {/* Scrollable Page Workspace */}
        <main className="flex-1 overflow-y-auto pe-1 pb-4">
          <AnimatePresence mode="wait">
            <motion.div
              key={section}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              {section === 'dashboard' && (
                <DashboardPage snapshot={snapshot} currentUser={currentUser} lang={lang} onNavigate={setSection} />
              )}
              {section === 'pos' && (
                <PosPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onCompleteSale={async (payload) => {
                    const inv = await adapter.completeSale(payload);
                    await refresh();
                    return inv;
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'products' && (
                <ProductsPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onSaveProduct={async (p) => {
                    await adapter.saveProduct(p, currentUser.id);
                    await refresh();
                  }}
                  onToggleArchiveProduct={async (id) => {
                    await adapter.toggleArchiveProduct(id, currentUser.id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'inventory' && (
                <InventoryPage
                  snapshot={snapshot}
                  lang={lang}
                  onAdjustStock={async (id, qty, reason) => {
                    await adapter.adjustStock(id, qty, reason, currentUser.id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'categories' && (
                <CategoriesPage
                  snapshot={snapshot}
                  lang={lang}
                  onSaveCategory={async (c) => {
                    await adapter.saveCategory(c);
                    await refresh();
                  }}
                  onToggleArchiveCategory={async (id) => {
                    await adapter.toggleArchiveCategory(id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'purchases' && (
                <PurchasesPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onConfirmPurchase={async (p) => {
                    await adapter.confirmPurchase(p);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'suppliers' && (
                <SuppliersPage
                  snapshot={snapshot}
                  lang={lang}
                  onSaveSupplier={async (s) => {
                    await adapter.saveSupplier(s);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'customers' && (
                <CustomersPage
                  snapshot={snapshot}
                  lang={lang}
                  onSaveCustomer={async (c) => {
                    await adapter.saveCustomer(c);
                    await refresh();
                  }}
                  onSettleCustomer={async (id, amt) => {
                    await adapter.settleCustomerBalance(id, amt, currentUser.id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'returns' && (
                <ReturnsPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onProcessReturn={async (p) => {
                    await adapter.processReturn(p);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'expenses' && (
                <ExpensesPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onAddExpense={async (e) => {
                    await adapter.addExpense(e);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'cashRegister' && (
                <CashRegisterPage
                  snapshot={snapshot}
                  lang={lang}
                  onOpenShift={async (bal, n) => {
                    await adapter.openCashShift(bal, n, currentUser.id);
                    await refresh();
                  }}
                  onCashMovement={async (tp, amt, r) => {
                    await adapter.addCashMovement(tp, amt, r, currentUser.id);
                    await refresh();
                  }}
                  onCloseShift={async (bal, n) => {
                    await adapter.closeCashShift(bal, n, currentUser.id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'reports' && (
                <ReportsPage snapshot={snapshot} currentUser={currentUser} lang={lang} />
              )}
              {section === 'users' && (
                <UsersPage
                  snapshot={snapshot}
                  lang={lang}
                  onSaveUser={async (u) => {
                    await adapter.saveUser(u, currentUser.id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {section === 'settings' && (
                <SettingsPage
                  snapshot={snapshot}
                  lang={lang}
                  onUpdateSettings={async (s) => {
                    await adapter.updateSettings(s, currentUser.id);
                    await refresh();
                  }}
                  onResetDemo={async () => {
                    await adapter.resetDemoData().then(setSnapshot);
                  }}
                  onClearDemo={async () => {
                    await adapter.clearDemoData().then(setSnapshot);
                  }}
                  onExportBackup={handleExportBackup}
                  onRestoreBackup={async (json) => {
                    await adapter.restoreBackupJson(json, currentUser.id).then(setSnapshot);
                  }}
                  onToast={showToast}
                />
              )}
            </motion.div>
          </AnimatePresence>
        </main>
      </div>

      {/* User Login / Switch Modal */}
      <GlassModal
        open={showSwitchModal}
        onClose={() => setShowSwitchModal(false)}
        title={t(lang, 'تبديل المستخدم / تسجيل الدخول', 'Switch User / Authenticate')}
        maxWidth="max-w-md"
      >
        <form onSubmit={(e) => void handleLoginSubmit(e)} className="space-y-3 text-sm">
          <p className="text-xs opacity-75">
            {t(
              lang,
              'الحسابات الافتراضية للتجربة: admin / admin123 ، manager / manager123 ، cashier / cashier123',
              'Demo accounts: admin/admin123, manager/manager123, cashier/cashier123'
            )}
          </p>
          <input
            value={loginUsername}
            onChange={(e) => setLoginUsername(e.target.value)}
            placeholder="Username"
            className={GlassInputClass}
          />
          <input
            type="password"
            value={loginPassword}
            onChange={(e) => setLoginPassword(e.target.value)}
            placeholder="Password"
            className={GlassInputClass}
          />
          <GlassButton type="submit" className="w-full">
            {t(lang, 'تسجيل الدخول', 'Sign In')}
          </GlassButton>
        </form>
      </GlassModal>

      {/* Animated Toast */}
      <AnimatePresence>
        {toast && (
          <motion.div
            initial={{ opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 16 }}
            className={`fixed bottom-5 end-5 z-50 px-4 py-3 rounded-2xl text-sm font-bold shadow-xl text-white ${
              toast.isError ? 'bg-rose-700' : 'bg-ashri-burgundy'
            }`}
          >
            {toast.msg}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
};

export default App;
