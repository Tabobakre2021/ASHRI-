import React, { useState } from 'react';
import { Database, Download, RefreshCcw, Shield, Trash2, Upload, UserCheck } from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import type { AppPermission, AppSnapshot, StoreSettings, UserAccount, UserRole } from '../storage/types';

interface AdminProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onSaveUser: (user: Omit<UserAccount, 'id' | 'createdAt' | 'passwordHash'> & { id?: number; plainPassword?: string }) => Promise<void>;
  onUpdateSettings: (settings: StoreSettings) => Promise<void>;
  onResetDemo: () => Promise<void>;
  onClearDemo: () => Promise<void>;
  onExportBackup: () => Promise<void>;
  onRestoreBackup: (json: string) => Promise<void>;
  onToast: (msg: string, isError?: boolean) => void;
}

const ALL_PERMISSIONS: AppPermission[] = [
  'SALES',
  'PRODUCTS',
  'INVENTORY',
  'PURCHASES',
  'EXPENSES',
  'REPORTS',
  'PROFIT_VISIBILITY',
  'USER_MANAGEMENT',
  'SETTINGS'
];

export const UsersPage: React.FC<Pick<AdminProps, 'snapshot' | 'lang' | 'onSaveUser' | 'onToast'>> = ({
  snapshot,
  lang,
  onSaveUser,
  onToast
}) => {
  const [username, setUsername] = useState('');
  const [fullName, setFullName] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<UserRole>('CASHIER');
  const [permissions, setPermissions] = useState<AppPermission[]>(['SALES']);

  const togglePerm = (perm: AppPermission) => {
    setPermissions((prev) => (prev.includes(perm) ? prev.filter((p) => p !== perm) : [...prev, perm]));
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!username.trim() || !fullName.trim()) return;
    await onSaveUser({
      username: username.trim(),
      fullName: fullName.trim(),
      plainPassword: password || '123456',
      role,
      permissions,
      isActive: true
    });
    setUsername('');
    setFullName('');
    setPassword('');
    onToast(t(lang, 'تم حفظ بيانات المستخدم', 'User account saved'));
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'إضافة مستخدم جديد', 'Create Staff User')}</h3>
        <form onSubmit={(e) => void handleCreate(e)} className="space-y-3 text-sm">
          <input value={username} onChange={(e) => setUsername(e.target.value)} placeholder={t(lang, 'اسم الدخول (Username)', 'Username')} className={GlassInputClass} />
          <input value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder={t(lang, 'الاسم الكامل', 'Full Name')} className={GlassInputClass} />
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder={t(lang, 'كلمة المرور', 'Password')} className={GlassInputClass} />
          <select value={role} onChange={(e) => setRole(e.target.value as UserRole)} className={GlassInputClass}>
            <option value="ADMIN">ADMIN</option>
            <option value="MANAGER">MANAGER</option>
            <option value="CASHIER">CASHIER</option>
          </select>
          <div className="space-y-1.5 pt-1">
            <span className="text-xs font-bold opacity-75">{t(lang, 'الصلاحيات:', 'Permissions:')}</span>
            <div className="grid grid-cols-2 gap-1.5 text-xs">
              {ALL_PERMISSIONS.map((perm) => (
                <label key={perm} className="flex items-center gap-1.5 cursor-pointer">
                  <input type="checkbox" checked={permissions.includes(perm)} onChange={() => togglePerm(perm)} />
                  <span>{perm}</span>
                </label>
              ))}
            </div>
          </div>
          <GlassButton type="submit" className="w-full"><UserCheck className="w-4 h-4" />{t(lang, 'حفظ المستخدم', 'Save User')}</GlassButton>
        </form>
      </GlassCard>

      <GlassCard className="p-5 lg:col-span-2 space-y-4">
        <h3 className="font-bold text-base">{t(lang, 'المستخدمون وسجل النشاط', 'Staff Accounts & Activity Log')}</h3>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          {snapshot.users.map((u) => (
            <div key={u.id} className="rounded-2xl p-3.5 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm">
              <div className="flex items-center justify-between">
                <strong>{u.fullName}</strong>
                <span className="text-[11px] font-bold px-2 py-0.5 rounded-full bg-ashri-burgundy/15 text-ashri-burgundy dark:text-ashri-rose">
                  {u.role}
                </span>
              </div>
              <p className="text-xs opacity-70 mt-1">@{u.username} • {u.permissions.length} permissions</p>
            </div>
          ))}
        </div>
        <div className="pt-3 border-t border-ashri-rose/20">
          <h4 className="text-xs font-bold mb-2 flex items-center gap-1.5"><Shield className="w-4 h-4" />{t(lang, 'آخر الأنشطة المسجلة', 'Recent Activity Logs')}</h4>
          <div className="max-h-48 overflow-y-auto space-y-1.5 text-xs">
            {snapshot.activityLogs.slice(0, 20).map((lg) => (
              <div key={lg.id} className="flex justify-between rounded-xl px-3 py-2 bg-white/35 dark:bg-white/5">
                <span><strong>{lg.userName}</strong> — {lg.action}: {lg.details}</span>
                <span className="opacity-65">{new Date(lg.createdAt).toLocaleTimeString()}</span>
              </div>
            ))}
          </div>
        </div>
      </GlassCard>
    </div>
  );
};

export const SettingsPage: React.FC<Pick<AdminProps, 'snapshot' | 'lang' | 'onUpdateSettings' | 'onResetDemo' | 'onClearDemo' | 'onExportBackup' | 'onRestoreBackup' | 'onToast'>> = ({
  snapshot,
  lang,
  onUpdateSettings,
  onResetDemo,
  onClearDemo,
  onExportBackup,
  onRestoreBackup,
  onToast
}) => {
  const [form, setForm] = useState<StoreSettings>(snapshot.settings);

  const saveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    await onUpdateSettings(form);
    onToast(t(lang, 'تم حفظ إعدادات المتجر', 'Store settings saved'));
  };

  const handleFileImport = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        void onRestoreBackup(reader.result)
          .then(() => onToast(t(lang, 'تمت استعادة النسخة الاحتياطية بنجاح', 'Backup restored successfully')))
          .catch((err) => onToast(err instanceof Error ? err.message : 'Restore failed', true));
      }
    };
    reader.readAsText(file);
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
      <GlassCard className="p-5">
        <h3 className="font-bold text-base mb-4">{t(lang, 'بيانات المتجر والطباعة', 'Store Identity & Printer Setup')}</h3>
        <form onSubmit={(e) => void saveSettings(e)} className="space-y-3 text-sm">
          <input value={form.storeNameAr} onChange={(e) => setForm({ ...form, storeNameAr: e.target.value })} placeholder={t(lang, 'اسم المتجر بالعربية', 'Arabic Store Name')} className={GlassInputClass} />
          <input value={form.storeNameEn} onChange={(e) => setForm({ ...form, storeNameEn: e.target.value })} placeholder={t(lang, 'اسم المتجر بالإنجليزية', 'English Store Name')} className={GlassInputClass} />
          <input value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} placeholder={t(lang, 'العنوان', 'Address')} className={GlassInputClass} />
          <div className="grid grid-cols-2 gap-2">
            <input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} placeholder={t(lang, 'الهاتف', 'Phone')} className={GlassInputClass} />
            <input value={form.currencyCode} onChange={(e) => setForm({ ...form, currencyCode: e.target.value })} placeholder={t(lang, 'العملة', 'Currency')} className={GlassInputClass} />
          </div>
          <select value={form.printerFormat} onChange={(e) => setForm({ ...form, printerFormat: e.target.value as StoreSettings['printerFormat'] })} className={GlassInputClass}>
            <option value="THERMAL_80MM">80mm Thermal Receipt</option>
            <option value="THERMAL_58MM">58mm Thermal Receipt</option>
            <option value="A4">A4 Tax/Standard Invoice</option>
          </select>
          <input value={form.receiptFooter} onChange={(e) => setForm({ ...form, receiptFooter: e.target.value })} placeholder={t(lang, 'تذييل الفاتورة', 'Receipt Footer')} className={GlassInputClass} />
          <label className="flex items-center gap-2 text-xs">
            <input type="checkbox" checked={form.allowNegativeStock} onChange={(e) => setForm({ ...form, allowNegativeStock: e.target.checked })} />
            {t(lang, 'السماح بالبيع عند نفاذ المخزون', 'Allow selling when stock is zero')}
          </label>
          <GlassButton type="submit" className="w-full">{t(lang, 'حفظ الإعدادات', 'Save Settings')}</GlassButton>
        </form>
      </GlassCard>

      <GlassCard className="p-5 space-y-4">
        <h3 className="font-bold text-base flex items-center gap-2">
          <Database className="w-4 h-4 text-ashri-burgundy dark:text-ashri-rose" />
          {t(lang, 'النسخ الاحتياطي ووضع التجربة (Demo Mode)', 'Backups & Demo Data Controls')}
        </h3>
        <div className="space-y-3">
          <GlassButton variant="gold" className="w-full" onClick={() => void onExportBackup()}>
            <Download className="w-4 h-4" />
            {t(lang, 'تصدير نسخة احتياطية مشفرة (SHA-256 JSON)', 'Export Checksum-Verified Backup')}
          </GlassButton>
          {!window.ashriElectron && (
            <label className="block">
              <span className="sr-only">Import backup</span>
              <div className="liquid-glass rounded-2xl p-3 text-center text-sm font-semibold cursor-pointer hover:bg-ashri-blush/50">
                <Upload className="w-4 h-4 inline me-2" />
                {t(lang, 'استعادة نسخة احتياطية JSON', 'Restore JSON Backup File')}
              </div>
              <input type="file" accept=".json" onChange={handleFileImport} className="hidden" />
            </label>
          )}
          {window.ashriElectron && (
            <GlassButton variant="secondary" className="w-full" onClick={() => void onRestoreBackup('')}>
              <Upload className="w-4 h-4" />
              {t(lang, 'استعادة نسخة احتياطية من القرص', 'Restore Backup from Disk')}
            </GlassButton>
          )}
        </div>

        <div className="pt-4 border-t border-ashri-rose/25 space-y-2.5">
          <p className="text-xs opacity-75">
            {t(
              lang,
              'يمكنك إعادة ضبط البيانات التجريبية أو مسحها نهائياً عند بدء التشغيل الفعلي للمتجر.',
              'Reset demo records for testing or permanently clear all demo entries before going live.'
            )}
          </p>
          <div className="grid grid-cols-2 gap-2.5">
            <GlassButton variant="secondary" onClick={() => void onResetDemo().then(() => onToast(t(lang, 'تمت إعادة ضبط البيانات التجريبية', 'Demo data reset')))}>
              <RefreshCcw className="w-4 h-4" />
              {t(lang, 'إعادة التجربة', 'Reset Demo')}
            </GlassButton>
            <GlassButton variant="danger" onClick={() => void onClearDemo().then(() => onToast(t(lang, 'تم مسح البيانات التجريبية', 'Demo data cleared')))}>
              <Trash2 className="w-4 h-4" />
              {t(lang, 'مسح التجربة', 'Clear Demo')}
            </GlassButton>
          </div>
        </div>
      </GlassCard>
    </div>
  );
};
