import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  BarChart3,
  Bell,
  Boxes,
  FolderTree,
  Globe,
  LayoutDashboard,
  LogOut,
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
import { LoginPage } from './pages/LoginPage';
import { CustomersPage, PurchasesPage, ReturnsPage, SuppliersPage } from './pages/OperationsPages';
import { PosPage } from './pages/PosPage';
import { createStorageAdapter, isElectronRuntime } from './storage/StorageProvider';
import { canAccessFinancials, hasPermission, roleLabel } from './storage/rbac';
import type { AppPermission, AppSnapshot, UserAccount } from './storage/types';

interface NavEntry {
  id: AppSection;
  icon: React.FC<{ className?: string }>;
  requiredAny?: AppPermission[];
}

const NAV_ITEMS: NavEntry[] = [
  { id: 'dashboard', icon: LayoutDashboard, requiredAny: ['VIEW_DASHBOARD'] },
  { id: 'pos', icon: ShoppingBag, requiredAny: ['VIEW_SALES', 'CREATE_INVOICE'] },
  { id: 'products', icon: Package, requiredAny: ['VIEW_INVENTORY', 'ADD_PRODUCT', 'EDIT_PRODUCT'] },
  { id: 'inventory', icon: Boxes, requiredAny: ['VIEW_INVENTORY', 'EDIT_PRODUCT'] },
  { id: 'categories', icon: FolderTree, requiredAny: ['VIEW_INVENTORY', 'ADD_PRODUCT', 'EDIT_PRODUCT'] },
  { id: 'purchases', icon: Truck, requiredAny: ['VIEW_FINANCIALS'] },
  { id: 'suppliers', icon: UserCheck, requiredAny: ['VIEW_FINANCIALS'] },
  { id: 'customers', icon: Users, requiredAny: ['VIEW_SALES', 'CREATE_INVOICE', 'VIEW_FINANCIALS'] },
  { id: 'returns', icon: RotateCcw, requiredAny: ['CANCEL_INVOICE'] },
  { id: 'expenses', icon: Receipt, requiredAny: ['VIEW_FINANCIALS'] },
  { id: 'cashRegister', icon: Wallet, requiredAny: ['CREATE_INVOICE', 'VIEW_FINANCIALS'] },
  { id: 'reports', icon: BarChart3, requiredAny: ['VIEW_REPORTS', 'VIEW_FINANCIALS'] },
  { id: 'users', icon: ShieldCheck, requiredAny: ['USER_MANAGEMENT', 'EMPLOYEE_MANAGEMENT'] },
  { id: 'settings', icon: Settings, requiredAny: ['SETTINGS', 'BACKUP_MANAGEMENT', 'DATA_WIPE'] }
];

function isSectionAllowed(user: UserAccount, id: AppSection): boolean {
  const entry = NAV_ITEMS.find((n) => n.id === id);
  if (!entry) return false;
  if (!entry.requiredAny || entry.requiredAny.length === 0) return true;
  return entry.requiredAny.some((p) => hasPermission(user, p));
}

function firstPermittedSection(user: UserAccount): AppSection {
  const first = NAV_ITEMS.find((n) => isSectionAllowed(user, n.id));
  return first?.id ?? 'dashboard';
}

export const App: React.FC = () => {
  const adapter = useMemo(() => createStorageAdapter(), []);
  const [bootReady, setBootReady] = useState(false);
  const [sessionToken, setSessionToken] = useState<string | null>(null);
  const [currentUser, setCurrentUser] = useState<UserAccount | null>(null);
  const [snapshot, setSnapshot] = useState<AppSnapshot | null>(null);

  const [preLoginLang, setPreLoginLang] = useState<Lang>('ar');
  const [preLoginDark, setPreLoginDark] = useState(false);

  const [section, setSection] = useState<AppSection>('dashboard');
  const [globalSearch, setGlobalSearch] = useState('');
  const [showNotifications, setShowNotifications] = useState(false);
  const [showAccountModal, setShowAccountModal] = useState(false);
  const [showLogoutConfirm, setShowLogoutConfirm] = useState(false);
  const [clock, setClock] = useState(() => new Date());
  const [toast, setToast] = useState<{ msg: string; isError: boolean } | null>(null);

  const showToast = useCallback((msg: string, isError = false) => {
    setToast({ msg, isError });
    window.setTimeout(() => setToast(null), 3400);
  }, []);

  const clearSessionState = useCallback((reason?: string) => {
    setSessionToken(null);
    setCurrentUser(null);
    setSnapshot(null);
    setGlobalSearch('');
    setShowNotifications(false);
    setShowAccountModal(false);
    setShowLogoutConfirm(false);
    setSection('dashboard');
    if (reason) showToast(reason, true);
  }, [showToast]);

  const refresh = useCallback(async (overrideToken?: string) => {
    const token = overrideToken ?? sessionToken;
    if (!token) return;
    try {
      const validUser = await adapter.validateSession(token);
      if (!validUser) {
        clearSessionState('انتهت صلاحية الجلسة، يرجى إعادة تسجيل الدخول / Session expired');
        return;
      }
      const snap = await adapter.getAuthorizedSnapshot(token);
      setCurrentUser(validUser);
      setSnapshot(snap);
      setPreLoginLang(snap.settings.language);
      setPreLoginDark(snap.settings.isDarkMode);
      setSection((curr) => (isSectionAllowed(validUser, curr) ? curr : firstPermittedSection(validUser)));
    } catch (err) {
      clearSessionState(err instanceof Error ? err.message : 'Session expired');
    }
  }, [adapter, sessionToken, clearSessionState]);

  useEffect(() => {
    let mounted = true;
    void adapter.initialize().finally(() => {
      if (mounted) setBootReady(true);
    });
    const clockTimer = window.setInterval(() => setClock(new Date()), 30_000);
    return () => {
      mounted = false;
      window.clearInterval(clockTimer);
    };
  }, [adapter]);

  // Periodic live session check to revoke session promptly if deactivated or tokenVersion bumped
  useEffect(() => {
    if (!sessionToken) return;
    const poll = window.setInterval(() => {
      void adapter.validateSession(sessionToken).then((u) => {
        if (!u) {
          clearSessionState('تم إنهاء الجلسة من الإدارة أو انتهت صلاحيتها / Session invalidated');
        }
      });
    }, 15_000);
    return () => window.clearInterval(poll);
  }, [adapter, sessionToken, clearSessionState]);

  const lang: Lang = snapshot?.settings.language ?? preLoginLang;
  const isDark = snapshot?.settings.isDarkMode ?? preLoginDark;

  useEffect(() => {
    document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr';
    document.documentElement.lang = lang;
    document.documentElement.classList.toggle('dark', isDark);
  }, [lang, isDark]);

  const alerts = useMemo(() => {
    if (!snapshot || !currentUser) return [];
    const list: string[] = [];
    const low = snapshot.products.filter((p) => !p.isArchived && p.quantity <= p.minStock);
    if (low.length > 0) {
      list.push(t(lang, `${low.length} منتج وصل للحد الأدنى للمخزون`, `${low.length} products are low on stock`));
    }
    if (canAccessFinancials(currentUser)) {
      const debt = snapshot.customers.filter((c) => c.outstandingBalance > 0);
      if (debt.length > 0) {
        list.push(t(lang, `${debt.length} عملاء لديهم رصيد آجل مستحق`, `${debt.length} customers have credit balance due`));
      }
    }
    return list;
  }, [snapshot, currentUser, lang]);

  const searchResults = useMemo(() => {
    const q = globalSearch.trim().toLowerCase();
    if (!snapshot || !q) return [];
    return snapshot.products
      .filter((p) => p.name.toLowerCase().includes(q) || p.barcode.toLowerCase().includes(q) || p.sku.toLowerCase().includes(q))
      .slice(0, 6);
  }, [snapshot, globalSearch]);

  if (!bootReady) {
    return (
      <div className="h-screen flex flex-col items-center justify-center gap-4">
        <img src="./ashri-logo.jpg" alt="ASHRI BOUTIQUE" className="w-28 h-28 rounded-3xl bg-white p-2 shadow-xl object-contain" />
        <p className="font-bold text-ashri-burgundy dark:text-ashri-rose">جاري تهيئة نظام أشري بوتيك...</p>
      </div>
    );
  }

  const handleLogin = async (username: string, password: string) => {
    const res = await adapter.login(username, password);
    if (!res.ok || !res.sessionToken || !res.user) {
      return { ok: false, errorMessage: res.errorMessage };
    }
    const snap = await adapter.getAuthorizedSnapshot(res.sessionToken);
    setSessionToken(res.sessionToken);
    setCurrentUser(res.user);
    setSnapshot(snap);
    setPreLoginLang(snap.settings.language);
    setPreLoginDark(snap.settings.isDarkMode);
    setSection(firstPermittedSection(res.user));
    showToast(t(snap.settings.language, `مرحباً ${res.user.fullName}`, `Welcome ${res.user.fullName}`));
    return { ok: true };
  };

  const confirmLogout = async () => {
    if (sessionToken) {
      try {
        await adapter.logout(sessionToken);
      } catch {
        // ignore
      }
    }
    clearSessionState();
    showToast(t(lang, 'تم تسجيل الخروج بنجاح', 'Signed out cleanly'));
  };

  if (!sessionToken || !currentUser || !snapshot) {
    return (
      <>
        <LoginPage
          lang={preLoginLang}
          isDark={preLoginDark}
          onToggleLanguage={() => setPreLoginLang((l) => (l === 'ar' ? 'en' : 'ar'))}
          onToggleDark={() => setPreLoginDark((d) => !d)}
          onLogin={handleLogin}
        />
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
      </>
    );
  }

  const visibleNav = NAV_ITEMS.filter((item) => isSectionAllowed(currentUser, item.id));
  const safeSection = isSectionAllowed(currentUser, section) ? section : firstPermittedSection(currentUser);

  const toggleDark = () => {
    if (hasPermission(currentUser, 'SETTINGS')) {
      void adapter
        .updateSettings(sessionToken, { ...snapshot.settings, isDarkMode: !snapshot.settings.isDarkMode })
        .then(() => refresh());
    } else {
      setPreLoginDark((d) => !d);
      setSnapshot({ ...snapshot, settings: { ...snapshot.settings, isDarkMode: !snapshot.settings.isDarkMode } });
    }
  };

  const toggleLanguage = () => {
    const nextLang = snapshot.settings.language === 'ar' ? 'en' : 'ar';
    if (hasPermission(currentUser, 'SETTINGS')) {
      void adapter.updateSettings(sessionToken, { ...snapshot.settings, language: nextLang }).then(() => refresh());
    } else {
      setPreLoginLang(nextLang);
      setSnapshot({ ...snapshot, settings: { ...snapshot.settings, language: nextLang } });
    }
  };

  const handleExportBackup = async () => {
    try {
      const json = await adapter.exportBackupJson(sessionToken);
      if (json) {
        const blob = new Blob([json], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `ashri-backup-${new Date().toISOString().slice(0, 10)}.json`;
        a.click();
        URL.revokeObjectURL(url);
      }
      await refresh();
      showToast(t(lang, 'تم إنشاء النسخة الاحتياطية بنجاح', 'Encrypted checksum backup exported'));
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'Backup failed', true);
    }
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
              const active = safeSection === item.id;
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

        <div className="pt-3 border-t border-ashri-rose/25 space-y-2">
          <GlassButton
            size="sm"
            variant="danger"
            className="w-full"
            onClick={() => setShowLogoutConfirm(true)}
          >
            <LogOut className="w-4 h-4" />
            {t(lang, 'تسجيل الخروج', 'Logout')}
          </GlassButton>
          <div className="text-[11px] opacity-75 flex items-center justify-between px-1">
            <span>{isElectronRuntime() ? 'SQLite Desktop' : 'IndexedDB Preview'}</span>
            <span>v2.0.0</span>
          </div>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0 gap-3">
        {/* Top Bar */}
        <header className="liquid-glass rounded-3xl px-5 py-3 flex flex-wrap items-center justify-between gap-3 relative z-20">
          <div className="flex items-center gap-3">
            <h2 className="text-lg font-extrabold text-ashri-burgundy dark:text-ashri-rose">
              {lang === 'ar' ? SECTION_TITLES[safeSection].ar : SECTION_TITLES[safeSection].en}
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
                      if (isSectionAllowed(currentUser, 'products')) setSection('products');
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

            <GlassButton size="sm" variant="primary" onClick={() => setShowAccountModal(true)}>
              <span>{currentUser.fullName}</span>
            </GlassButton>
          </div>
        </header>

        {/* Scrollable Page Workspace */}
        <main className="flex-1 overflow-y-auto pe-1 pb-4">
          <AnimatePresence mode="wait">
            <motion.div
              key={safeSection}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              {safeSection === 'dashboard' && (
                <DashboardPage snapshot={snapshot} currentUser={currentUser} lang={lang} onNavigate={setSection} />
              )}
              {safeSection === 'pos' && (
                <PosPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onCompleteSale={async (payload) => {
                    const inv = await adapter.completeSale(sessionToken, payload);
                    await refresh();
                    return inv;
                  }}
                  onFetchInvoiceItems={(invoiceId) => adapter.getSaleItemsByInvoiceId(sessionToken, invoiceId)}
                  onToast={showToast}
                />
              )}
              {safeSection === 'products' && (
                <ProductsPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onSaveProduct={async (p) => {
                    await adapter.saveProduct(sessionToken, p);
                    await refresh();
                  }}
                  onToggleArchiveProduct={async (id) => {
                    await adapter.toggleArchiveProduct(sessionToken, id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'inventory' && (
                <InventoryPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onAdjustStock={async (id, qty, reason) => {
                    await adapter.adjustStock(sessionToken, id, qty, reason);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'categories' && (
                <CategoriesPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onSaveCategory={async (c) => {
                    await adapter.saveCategory(sessionToken, c);
                    await refresh();
                  }}
                  onToggleArchiveCategory={async (id) => {
                    await adapter.toggleArchiveCategory(sessionToken, id);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'purchases' && (
                <PurchasesPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onConfirmPurchase={async (p) => {
                    await adapter.confirmPurchase(sessionToken, p);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'suppliers' && (
                <SuppliersPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onSaveSupplier={async (s) => {
                    await adapter.saveSupplier(sessionToken, s);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'customers' && (
                <CustomersPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onSaveCustomer={async (c) => {
                    await adapter.saveCustomer(sessionToken, c);
                    await refresh();
                  }}
                  onSettleCustomer={async (id, amt) => {
                    await adapter.settleCustomerBalance(sessionToken, id, amt);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'returns' && (
                <ReturnsPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onProcessReturn={async (p) => {
                    await adapter.processReturn(sessionToken, p);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'expenses' && (
                <ExpensesPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onAddExpense={async (e) => {
                    await adapter.addExpense(sessionToken, e);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'cashRegister' && (
                <CashRegisterPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onOpenShift={async (bal, n) => {
                    await adapter.openCashShift(sessionToken, bal, n);
                    await refresh();
                  }}
                  onCashMovement={async (tp, amt, r) => {
                    await adapter.addCashMovement(sessionToken, tp, amt, r);
                    await refresh();
                  }}
                  onCloseShift={async (bal, n) => {
                    await adapter.closeCashShift(sessionToken, bal, n);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'reports' && (
                <ReportsPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onFetchInvoiceItems={(invoiceId) => adapter.getSaleItemsByInvoiceId(sessionToken, invoiceId)}
                  onToast={showToast}
                />
              )}
              {safeSection === 'users' && (
                <UsersPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onSaveUser={async (u) => {
                    await adapter.saveUser(sessionToken, u);
                    await refresh();
                  }}
                  onToggleUserActive={async (id) => {
                    await adapter.toggleUserActiveStatus(sessionToken, id);
                    await refresh();
                  }}
                  onSaveRoleTemplates={async (templates, sync) => {
                    await adapter.saveRolePermissionTemplates(sessionToken, templates, sync);
                    await refresh();
                  }}
                  onToast={showToast}
                />
              )}
              {safeSection === 'settings' && (
                <SettingsPage
                  snapshot={snapshot}
                  currentUser={currentUser}
                  lang={lang}
                  onUpdateSettings={async (s) => {
                    await adapter.updateSettings(sessionToken, s);
                    await refresh();
                  }}
                  onResetDemo={async (pw) => {
                    const updated = await adapter.resetDemoData(sessionToken, pw);
                    setSnapshot(updated);
                  }}
                  onClearDemo={async (pw) => {
                    const updated = await adapter.clearDemoData(sessionToken, pw);
                    setSnapshot(updated);
                  }}
                  onExportBackup={handleExportBackup}
                  onRestoreBackup={async (json, pw) => {
                    const updated = await adapter.restoreBackupJson(sessionToken, json, pw);
                    setSnapshot(updated);
                  }}
                  onToast={showToast}
                />
              )}
            </motion.div>
          </AnimatePresence>
        </main>
      </div>

      {/* Account Profile Modal */}
      <GlassModal
        open={showAccountModal}
        onClose={() => setShowAccountModal(false)}
        title={t(lang, 'ملف الحساب والجلسة الحالية', 'Current User & Session')}
        maxWidth="max-w-md"
      >
        <div className="space-y-4 text-sm">
          <div className="rounded-2xl p-4 bg-ashri-blush/50 dark:bg-white/5 space-y-1.5">
            <p className="font-bold text-base">{currentUser.fullName}</p>
            <p className="text-xs opacity-75">@{currentUser.username} • {roleLabel(currentUser.role, lang)}</p>
            {currentUser.employeeTitle && (
              <p className="text-xs opacity-80">{currentUser.employeeTitle} ({currentUser.department})</p>
            )}
            <p className="text-xs font-semibold text-ashri-burgundy dark:text-ashri-rose pt-1">
              {currentUser.permissions.length} {t(lang, 'صلاحية نشطة في هذه الجلسة', 'active permissions')}
            </p>
          </div>
          <div className="flex justify-end gap-2">
            <GlassButton variant="secondary" onClick={() => setShowAccountModal(false)}>
              {t(lang, 'إغلاق', 'Close')}
            </GlassButton>
            <GlassButton
              variant="danger"
              onClick={() => {
                setShowAccountModal(false);
                setShowLogoutConfirm(true);
              }}
            >
              <LogOut className="w-4 h-4" />
              {t(lang, 'تسجيل الخروج', 'Logout')}
            </GlassButton>
          </div>
        </div>
      </GlassModal>

      {/* Logout Confirmation Dialog */}
      <GlassModal
        open={showLogoutConfirm}
        onClose={() => setShowLogoutConfirm(false)}
        title={t(lang, 'تأكيد تسجيل الخروج', 'Confirm Logout')}
        maxWidth="max-w-sm"
      >
        <div className="space-y-4 text-sm">
          <p className="opacity-85">
            {t(
              lang,
              'هل أنت متأكد من تسجيل الخروج؟ سيتم إنهاء جلستك الحالية ومسح بيانات الحساب الحساسة من الذاكرة مع الحفاظ على بيانات المتجر.',
              'Are you sure you want to log out? Your active session token and sensitive state will be cleared while store records stay saved.'
            )}
          </p>
          <div className="flex justify-end gap-2">
            <GlassButton variant="secondary" onClick={() => setShowLogoutConfirm(false)}>
              {t(lang, 'بقاء متصل', 'Stay Signed In')}
            </GlassButton>
            <GlassButton variant="danger" onClick={() => void confirmLogout()}>
              <LogOut className="w-4 h-4" />
              {t(lang, 'تأكيد الخروج', 'Sign Out')}
            </GlassButton>
          </div>
        </div>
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
