import React, { useMemo, useState } from 'react';
import {
  Briefcase,
  CheckSquare,
  Database,
  Download,
  Edit3,
  Eye,
  EyeOff,
  KeyRound,
  Lock,
  Phone,
  Power,
  RefreshCcw,
  Search,
  Shield,
  Sliders,
  Trash2,
  Upload,
  UserCheck,
  UserPlus
} from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass, GlassModal } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import { formatCurrency } from '../storage/accounting';
import {
  ALL_ROLES,
  ASSIGNABLE_PERMISSIONS,
  canAccessFinancials,
  hasPermission,
  normalizePermissions,
  parseRolePermissionsTemplates,
  permissionLabel,
  resolvePermissionsForRole,
  roleLabel
} from '../storage/rbac';
import type {
  AppSnapshot,
  GranularPermission,
  StoreSettings,
  UserAccount,
  UserRole,
  UserSaveInput
} from '../storage/types';

interface AdminProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onSaveUser: (user: UserSaveInput) => Promise<void>;
  onToggleUserActive: (targetUserId: number) => Promise<void>;
  onSaveRoleTemplates: (templates: Record<UserRole, GranularPermission[]>, syncUsers: boolean) => Promise<void>;
  onUpdateSettings: (settings: StoreSettings) => Promise<void>;
  onResetDemo: (adminPassword: string) => Promise<void>;
  onClearDemo: (adminPassword: string) => Promise<void>;
  onExportBackup: () => Promise<void>;
  onRestoreBackup: (json: string, adminPassword: string) => Promise<void>;
  onToast: (msg: string, isError?: boolean) => void;
}

export const UsersPage: React.FC<
  Pick<AdminProps, 'snapshot' | 'currentUser' | 'lang' | 'onSaveUser' | 'onToggleUserActive' | 'onSaveRoleTemplates' | 'onToast'>
> = ({
  snapshot,
  currentUser,
  lang,
  onSaveUser,
  onToggleUserActive,
  onSaveRoleTemplates,
  onToast
}) => {
  const canManageUsers = hasPermission(currentUser, 'USER_MANAGEMENT');
  const canSeeSalaries = canAccessFinancials(currentUser) || currentUser.role === 'ADMIN';
  const currency = snapshot.settings.currencyCode;

  const [query, setQuery] = useState('');
  const [roleFilter, setRoleFilter] = useState<UserRole | 'ALL'>('ALL');
  const [editingUser, setEditingUser] = useState<{
    id?: number;
    username: string;
    fullName: string;
    plainPassword: string;
    role: UserRole;
    permissions: GranularPermission[];
    isActive: boolean;
    employeeTitle: string;
    department: string;
    phone: string;
    salary: string;
    notes: string;
    existingRole?: UserRole;
  } | null>(null);
  const [showPw, setShowPw] = useState(false);
  const [savingUser, setSavingUser] = useState(false);

  const [showTemplatesModal, setShowTemplatesModal] = useState(false);
  const [templateDraft, setTemplateDraft] = useState<Record<UserRole, GranularPermission[]>>(() =>
    parseRolePermissionsTemplates(snapshot.settings.rolePermissionsJson)
  );
  const [selectedTemplateRole, setSelectedTemplateRole] = useState<UserRole>('CASHIER');
  const [syncRoleUsers, setSyncRoleUsers] = useState(true);
  const [savingTemplates, setSavingTemplates] = useState(false);

  const filteredUsers = useMemo(() => {
    const q = query.trim().toLowerCase();
    return snapshot.users.filter((u) => {
      if (roleFilter !== 'ALL' && u.role !== roleFilter) return false;
      if (!q) return true;
      return (
        u.username.toLowerCase().includes(q) ||
        u.fullName.toLowerCase().includes(q) ||
        u.employeeTitle.toLowerCase().includes(q) ||
        u.department.toLowerCase().includes(q) ||
        u.phone.toLowerCase().includes(q)
      );
    });
  }, [snapshot.users, query, roleFilter]);

  const openCreateModal = () => {
    setShowPw(false);
    setEditingUser({
      username: '',
      fullName: '',
      plainPassword: '',
      role: 'CASHIER',
      permissions: resolvePermissionsForRole('CASHIER', snapshot.settings.rolePermissionsJson),
      isActive: true,
      employeeTitle: '',
      department: '',
      phone: '',
      salary: '0',
      notes: ''
    });
  };

  const openEditModal = (u: UserAccount) => {
    setShowPw(false);
    setEditingUser({
      id: u.id,
      username: u.username,
      fullName: u.fullName,
      plainPassword: '',
      role: u.role,
      permissions: u.role === 'ADMIN' ? [...ASSIGNABLE_PERMISSIONS] : normalizePermissions(u.permissions),
      isActive: u.isActive,
      employeeTitle: u.employeeTitle,
      department: u.department,
      phone: u.phone,
      salary: String(u.salary ?? 0),
      notes: u.notes,
      existingRole: u.role
    });
  };

  const handleSaveUserForm = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingUser || savingUser) return;
    setSavingUser(true);
    try {
      await onSaveUser({
        id: editingUser.id,
        username: editingUser.username.trim(),
        fullName: editingUser.fullName.trim(),
        plainPassword: editingUser.plainPassword.trim() || undefined,
        role: editingUser.role,
        permissions: editingUser.permissions,
        isActive: editingUser.isActive,
        employeeTitle: editingUser.employeeTitle.trim(),
        department: editingUser.department.trim(),
        phone: editingUser.phone.trim(),
        salary: Number(editingUser.salary || 0),
        notes: editingUser.notes.trim()
      });
      setEditingUser(null);
      onToast(t(lang, 'تم حفظ حساب المستخدم وبيانات الموظف بنجاح', 'User & employee profile saved'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Save user failed', true);
    } finally {
      setSavingUser(false);
    }
  };

  const toggleFormPerm = (perm: GranularPermission) => {
    if (!editingUser || editingUser.role === 'ADMIN') return;
    setEditingUser((prev) => {
      if (!prev) return prev;
      const exists = prev.permissions.includes(perm);
      return {
        ...prev,
        permissions: exists ? prev.permissions.filter((p) => p !== perm) : [...prev.permissions, perm]
      };
    });
  };

  const openTemplatesModal = () => {
    setTemplateDraft(parseRolePermissionsTemplates(snapshot.settings.rolePermissionsJson));
    setSelectedTemplateRole('CASHIER');
    setShowTemplatesModal(true);
  };

  const toggleTemplatePerm = (role: UserRole, perm: GranularPermission) => {
    if (role === 'ADMIN') return;
    setTemplateDraft((prev) => {
      const current = prev[role] ?? [];
      const next = current.includes(perm) ? current.filter((p) => p !== perm) : [...current, perm];
      return { ...prev, [role]: next };
    });
  };

  const handleSaveTemplates = async () => {
    if (savingTemplates) return;
    setSavingTemplates(true);
    try {
      await onSaveRoleTemplates(templateDraft, syncRoleUsers);
      setShowTemplatesModal(false);
      onToast(t(lang, 'تم تحديث صلاحيات الأدوار وحفظها', 'Role permission templates updated'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Template update failed', true);
    } finally {
      setSavingTemplates(false);
    }
  };

  return (
    <div className="space-y-5">
      <GlassCard className="p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3 flex-1">
          <div className="relative min-w-[220px] flex-1 max-w-sm">
            <Search className="w-4 h-4 absolute top-3.5 start-3.5 opacity-60" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={t(lang, 'بحث بالاسم، اسم الدخول، القسم أو الهاتف...', 'Search staff, username, department...')}
              className={`${GlassInputClass} ps-10`}
            />
          </div>
          <select
            value={roleFilter}
            onChange={(e) => setRoleFilter(e.target.value as UserRole | 'ALL')}
            className={`${GlassInputClass} w-auto`}
          >
            <option value="ALL">{t(lang, 'كل الأدوار', 'All Roles')}</option>
            {ALL_ROLES.map((r) => (
              <option key={r} value={r}>
                {roleLabel(r, lang)}
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {canManageUsers && (
            <>
              <GlassButton variant="secondary" onClick={openTemplatesModal}>
                <Sliders className="w-4 h-4" />
                {t(lang, 'صلاحيات الأدوار', 'Role Permissions')}
              </GlassButton>
              <GlassButton onClick={openCreateModal}>
                <UserPlus className="w-4 h-4" />
                {t(lang, 'إضافة مستخدم وموظف', 'Add User & Staff')}
              </GlassButton>
            </>
          )}
        </div>
      </GlassCard>

      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        {filteredUsers.map((u) => {
          const isSelf = u.id === currentUser.id;
          const canEditThis = canManageUsers || (u.role !== 'ADMIN' && hasPermission(currentUser, 'EMPLOYEE_MANAGEMENT'));
          return (
            <GlassCard key={u.id} className={`p-4 space-y-3 ${!u.isActive ? 'opacity-70' : ''}`}>
              <div className="flex items-start justify-between gap-2">
                <div>
                  <div className="flex items-center gap-2">
                    <h4 className="font-bold text-base">{u.fullName}</h4>
                    {isSelf && (
                      <span className="text-[10px] px-2 py-0.5 rounded-full bg-ashri-gold/20 text-ashri-gold font-bold">
                        {t(lang, 'أنت', 'You')}
                      </span>
                    )}
                  </div>
                  <p className="text-xs opacity-75 tabular-nums">@{u.username}</p>
                </div>
                <div className="flex flex-col items-end gap-1">
                  <span className="text-[11px] font-bold px-2.5 py-0.5 rounded-full bg-ashri-burgundy/15 text-ashri-burgundy dark:text-ashri-rose">
                    {roleLabel(u.role, lang)}
                  </span>
                  <span
                    className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                      u.isActive
                        ? 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                        : 'bg-rose-500/15 text-rose-700 dark:text-rose-300'
                    }`}
                  >
                    {u.isActive ? t(lang, 'نشط', 'Active') : t(lang, 'معطّل', 'Disabled')}
                  </span>
                </div>
              </div>

              <div className="rounded-2xl p-3 bg-white/45 dark:bg-white/5 border border-ashri-rose/15 text-xs space-y-1">
                <div className="flex items-center gap-1.5">
                  <Briefcase className="w-3.5 h-3.5 opacity-65 shrink-0" />
                  <span>{u.employeeTitle || t(lang, 'غير محدد', 'Unassigned')}</span>
                  {u.department && <span className="opacity-70">• {u.department}</span>}
                </div>
                {u.phone && (
                  <div className="flex items-center gap-1.5 tabular-nums">
                    <Phone className="w-3.5 h-3.5 opacity-65 shrink-0" />
                    <span>{u.phone}</span>
                  </div>
                )}
                {canSeeSalaries && (
                  <div className="flex justify-between pt-1 border-t border-ashri-rose/15 tabular-nums">
                    <span className="opacity-75">{t(lang, 'الراتب الشهري:', 'Monthly Salary:')}</span>
                    <strong>{formatCurrency(u.salary, currency)}</strong>
                  </div>
                )}
              </div>

              <div className="flex items-center justify-between text-xs pt-1">
                <span className="opacity-75 flex items-center gap-1">
                  <CheckSquare className="w-3.5 h-3.5 text-ashri-burgundy dark:text-ashri-rose" />
                  {u.permissions.length} {t(lang, 'صلاحية مفعّلة', 'permissions')}
                </span>
                <div className="flex items-center gap-1.5">
                  {canEditThis && (
                    <GlassButton size="sm" variant="secondary" onClick={() => openEditModal(u)}>
                      <Edit3 className="w-3.5 h-3.5" />
                      {t(lang, 'تعديل', 'Edit')}
                    </GlassButton>
                  )}
                  {canManageUsers && !isSelf && (
                    <GlassButton
                      size="sm"
                      variant={u.isActive ? 'danger' : 'gold'}
                      onClick={() =>
                        void onToggleUserActive(u.id)
                          .then(() =>
                            onToast(
                              u.isActive
                                ? t(lang, `تم تعطيل حساب ${u.username}`, `Disabled ${u.username}`)
                                : t(lang, `تم تفعيل حساب ${u.username}`, `Activated ${u.username}`)
                            )
                          )
                          .catch((err) => onToast(err instanceof Error ? err.message : 'Action failed', true))
                      }
                    >
                      <Power className="w-3.5 h-3.5" />
                      {u.isActive ? t(lang, 'تعطيل', 'Disable') : t(lang, 'تفعيل', 'Enable')}
                    </GlassButton>
                  )}
                </div>
              </div>
            </GlassCard>
          );
        })}
      </div>

      <GlassCard className="p-5">
        <h4 className="text-sm font-bold mb-3 flex items-center gap-2">
          <Shield className="w-4 h-4 text-ashri-burgundy dark:text-ashri-rose" />
          {t(lang, 'سجل النشاط والأمان والتدقيق', 'Security & Activity Audit Trail')}
        </h4>
        <div className="max-h-60 overflow-y-auto space-y-1.5 text-xs">
          {snapshot.activityLogs.length === 0 ? (
            <p className="opacity-65 py-4 text-center">{t(lang, 'لا توجد سجلات بعد', 'No activity logs yet')}</p>
          ) : (
            snapshot.activityLogs.slice(0, 40).map((lg) => (
              <div key={lg.id} className="flex flex-wrap justify-between gap-2 rounded-xl px-3.5 py-2 bg-white/40 dark:bg-white/5 border border-ashri-rose/10">
                <span>
                  <strong>{lg.userName}</strong> — <span className="font-semibold text-ashri-burgundy dark:text-ashri-rose">{lg.action}</span>: {lg.details}
                </span>
                <span className="opacity-65 tabular-nums">{new Date(lg.createdAt).toLocaleString()}</span>
              </div>
            ))
          )}
        </div>
      </GlassCard>

      {/* Create / Edit User & Employee Modal */}
      <GlassModal
        open={editingUser != null}
        onClose={() => !savingUser && setEditingUser(null)}
        title={
          editingUser?.id
            ? t(lang, `تعديل حساب وموظف: ${editingUser.username}`, `Edit User: ${editingUser.username}`)
            : t(lang, 'إنشاء مستخدم وموظف جديد', 'Create New User & Employee')
        }
        maxWidth="max-w-3xl"
      >
        {editingUser && (
          <form onSubmit={(e) => void handleSaveUserForm(e)} className="space-y-4 text-sm">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">{t(lang, 'اسم المستخدم (Username) *', 'Username *')}</span>
                <input
                  required
                  disabled={!canManageUsers}
                  value={editingUser.username}
                  onChange={(e) => setEditingUser({ ...editingUser, username: e.target.value })}
                  placeholder="cashier_new"
                  className={GlassInputClass}
                />
              </label>
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">{t(lang, 'الاسم الكامل للموظف *', 'Employee Full Name *')}</span>
                <input
                  required
                  value={editingUser.fullName}
                  onChange={(e) => setEditingUser({ ...editingUser, fullName: e.target.value })}
                  className={GlassInputClass}
                />
              </label>
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">
                  {editingUser.id
                    ? t(lang, 'كلمة المرور الجديدة (اتركها فارغة للإبقاء)', 'New Password (blank = unchanged)')
                    : t(lang, 'كلمة المرور * (6 أحرف فأكثر)', 'Password * (min 6 chars)')}
                </span>
                <div className="relative">
                  <input
                    type={showPw ? 'text' : 'password'}
                    required={!editingUser.id}
                    disabled={!canManageUsers}
                    value={editingUser.plainPassword}
                    onChange={(e) => setEditingUser({ ...editingUser, plainPassword: e.target.value })}
                    className={`${GlassInputClass} pe-10`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowPw((s) => !s)}
                    className="absolute top-2.5 end-3 opacity-70 hover:opacity-100"
                    aria-label="Toggle password visibility"
                  >
                    {showPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </label>
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">{t(lang, 'الدور الوظيفي (Role)', 'Role')}</span>
                <select
                  disabled={!canManageUsers}
                  value={editingUser.role}
                  onChange={(e) => {
                    const nextRole = e.target.value as UserRole;
                    setEditingUser({
                      ...editingUser,
                      role: nextRole,
                      permissions: resolvePermissionsForRole(nextRole, snapshot.settings.rolePermissionsJson)
                    });
                  }}
                  className={GlassInputClass}
                >
                  {ALL_ROLES.map((r) => (
                    <option key={r} value={r}>
                      {roleLabel(r, lang)}
                    </option>
                  ))}
                </select>
              </label>
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">{t(lang, 'المسمى الوظيفي', 'Job Title')}</span>
                <input
                  value={editingUser.employeeTitle}
                  onChange={(e) => setEditingUser({ ...editingUser, employeeTitle: e.target.value })}
                  className={GlassInputClass}
                />
              </label>
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">{t(lang, 'القسم / الإدارة', 'Department')}</span>
                <input
                  value={editingUser.department}
                  onChange={(e) => setEditingUser({ ...editingUser, department: e.target.value })}
                  className={GlassInputClass}
                />
              </label>
              <label className="space-y-1">
                <span className="text-xs font-semibold opacity-80">{t(lang, 'رقم الهاتف', 'Phone Number')}</span>
                <input
                  value={editingUser.phone}
                  onChange={(e) => setEditingUser({ ...editingUser, phone: e.target.value })}
                  className={GlassInputClass}
                />
              </label>
              {canSeeSalaries && (
                <label className="space-y-1">
                  <span className="text-xs font-semibold opacity-80">{t(lang, 'الراتب الشهري', 'Salary')}</span>
                  <input
                    type="number"
                    min={0}
                    value={editingUser.salary}
                    onChange={(e) => setEditingUser({ ...editingUser, salary: e.target.value })}
                    className={GlassInputClass}
                  />
                </label>
              )}
            </div>

            <label className="block space-y-1">
              <span className="text-xs font-semibold opacity-80">{t(lang, 'ملاحظات الموظف', 'Employee Notes')}</span>
              <input
                value={editingUser.notes}
                onChange={(e) => setEditingUser({ ...editingUser, notes: e.target.value })}
                className={GlassInputClass}
              />
            </label>

            {canManageUsers && (
              <>
                <label className="flex items-center gap-2 text-xs font-semibold">
                  <input
                    type="checkbox"
                    checked={editingUser.isActive}
                    disabled={editingUser.id === currentUser.id}
                    onChange={(e) => setEditingUser({ ...editingUser, isActive: e.target.checked })}
                  />
                  {t(lang, 'الحساب نشط ومسموح له بتسجيل الدخول', 'Account is active and permitted to sign in')}
                </label>

                <div className="space-y-2 pt-2 border-t border-ashri-rose/20">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-bold">{t(lang, 'الصلاحيات التفصيلية المستقلة لهذا الحساب:', 'Granular User Permissions:')}</span>
                    {editingUser.role === 'ADMIN' && (
                      <span className="text-[11px] text-ashri-gold font-bold">
                        {t(lang, 'يمتلك مدير النظام جميع الصلاحيات تلقائياً', 'Super Admin holds full access')}
                      </span>
                    )}
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2 text-xs">
                    {ASSIGNABLE_PERMISSIONS.map((perm) => (
                      <label
                        key={perm}
                        className="flex items-center gap-2 rounded-xl px-2.5 py-2 bg-white/45 dark:bg-white/5 border border-ashri-rose/15 cursor-pointer"
                      >
                        <input
                          type="checkbox"
                          disabled={editingUser.role === 'ADMIN'}
                          checked={editingUser.role === 'ADMIN' || editingUser.permissions.includes(perm)}
                          onChange={() => toggleFormPerm(perm)}
                        />
                        <span>{permissionLabel(perm, lang)}</span>
                      </label>
                    ))}
                  </div>
                </div>
              </>
            )}

            <div className="flex justify-end gap-2 pt-3">
              <GlassButton type="button" variant="secondary" onClick={() => setEditingUser(null)} disabled={savingUser}>
                {t(lang, 'إلغاء', 'Cancel')}
              </GlassButton>
              <GlassButton type="submit" disabled={savingUser}>
                <UserCheck className="w-4 h-4" />
                {t(lang, 'حفظ التغييرات', 'Save User')}
              </GlassButton>
            </div>
          </form>
        )}
      </GlassModal>

      {/* Role Permission Templates Modal */}
      <GlassModal
        open={showTemplatesModal}
        onClose={() => !savingTemplates && setShowTemplatesModal(false)}
        title={t(lang, 'إدارة قوالب صلاحيات الأدوار', 'Role Permission Templates')}
        maxWidth="max-w-3xl"
      >
        <div className="space-y-4 text-sm">
          <div className="flex flex-wrap gap-2">
            {ALL_ROLES.map((role) => (
              <GlassButton
                key={role}
                size="sm"
                variant={selectedTemplateRole === role ? 'primary' : 'secondary'}
                onClick={() => setSelectedTemplateRole(role)}
              >
                {roleLabel(role, lang)}
              </GlassButton>
            ))}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2 text-xs">
            {ASSIGNABLE_PERMISSIONS.map((perm) => {
              const checked =
                selectedTemplateRole === 'ADMIN' || (templateDraft[selectedTemplateRole] ?? []).includes(perm);
              return (
                <label
                  key={perm}
                  className="flex items-center gap-2 rounded-xl px-2.5 py-2 bg-white/45 dark:bg-white/5 border border-ashri-rose/15 cursor-pointer"
                >
                  <input
                    type="checkbox"
                    disabled={selectedTemplateRole === 'ADMIN'}
                    checked={checked}
                    onChange={() => toggleTemplatePerm(selectedTemplateRole, perm)}
                  />
                  <span>{permissionLabel(perm, lang)}</span>
                </label>
              );
            })}
          </div>

          <label className="flex items-center gap-2 text-xs font-semibold pt-2 border-t border-ashri-rose/20">
            <input type="checkbox" checked={syncRoleUsers} onChange={(e) => setSyncRoleUsers(e.target.checked)} />
            {t(
              lang,
              'تطبيق التغييرات فوراً على جميع الحسابات الحالية المرتبطة بهذه الأدوار (الكاشير، المحاسب، الموظفين)',
              'Immediately apply updated templates to existing accounts for these roles'
            )}
          </label>

          <div className="flex justify-end gap-2">
            <GlassButton variant="secondary" onClick={() => setShowTemplatesModal(false)} disabled={savingTemplates}>
              {t(lang, 'إلغاء', 'Cancel')}
            </GlassButton>
            <GlassButton onClick={() => void handleSaveTemplates()} disabled={savingTemplates}>
              {t(lang, 'حفظ قوالب الصلاحيات', 'Save Role Templates')}
            </GlassButton>
          </div>
        </div>
      </GlassModal>
    </div>
  );
};

export const SettingsPage: React.FC<
  Pick<AdminProps, 'snapshot' | 'currentUser' | 'lang' | 'onUpdateSettings' | 'onResetDemo' | 'onClearDemo' | 'onExportBackup' | 'onRestoreBackup' | 'onToast'>
> = ({
  snapshot,
  currentUser,
  lang,
  onUpdateSettings,
  onResetDemo,
  onClearDemo,
  onExportBackup,
  onRestoreBackup,
  onToast
}) => {
  const [form, setForm] = useState<StoreSettings>(snapshot.settings);
  const canEditSettings = hasPermission(currentUser, 'SETTINGS');
  const canManageBackups = hasPermission(currentUser, 'BACKUP_MANAGEMENT');
  const canWipeData = currentUser.role === 'ADMIN' && hasPermission(currentUser, 'DATA_WIPE');

  const [pendingAction, setPendingAction] = useState<
    | { kind: 'RESET_DEMO' }
    | { kind: 'CLEAR_DEMO' }
    | { kind: 'RESTORE_BACKUP'; json: string }
    | null
  >(null);
  const [adminPassword, setAdminPassword] = useState('');
  const [executingDanger, setExecutingDanger] = useState(false);

  const saveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await onUpdateSettings(form);
      onToast(t(lang, 'تم حفظ إعدادات المتجر', 'Store settings saved'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Save failed', true);
    }
  };

  const handleFileImport = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        setAdminPassword('');
        setPendingAction({ kind: 'RESTORE_BACKUP', json: reader.result });
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const executeProtectedAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pendingAction || executingDanger) return;
    setExecutingDanger(true);
    try {
      if (pendingAction.kind === 'RESET_DEMO') {
        await onResetDemo(adminPassword);
        onToast(t(lang, 'تمت إعادة ضبط البيانات التجريبية', 'Demo data reset'));
      } else if (pendingAction.kind === 'CLEAR_DEMO') {
        await onClearDemo(adminPassword);
        onToast(t(lang, 'تم مسح البيانات التجريبية نهائياً', 'Demo data cleared'));
      } else if (pendingAction.kind === 'RESTORE_BACKUP') {
        await onRestoreBackup(pendingAction.json, adminPassword);
        onToast(t(lang, 'تمت استعادة النسخة الاحتياطية بنجاح', 'Backup restored successfully'));
      }
      setPendingAction(null);
      setAdminPassword('');
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Action rejected', true);
    } finally {
      setExecutingDanger(false);
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
      {canEditSettings && (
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
      )}

      <GlassCard className="p-5 space-y-4">
        <h3 className="font-bold text-base flex items-center gap-2">
          <Database className="w-4 h-4 text-ashri-burgundy dark:text-ashri-rose" />
          {t(lang, 'النسخ الاحتياطي وإدارة البيانات المحمية', 'Protected Backups & Data Governance')}
        </h3>

        {canManageBackups ? (
          <div className="space-y-3">
            <GlassButton variant="gold" className="w-full" onClick={() => void onExportBackup()}>
              <Download className="w-4 h-4" />
              {t(lang, 'تصدير نسخة احتياطية مشفرة (SHA-256 JSON)', 'Export Checksum-Verified Backup')}
            </GlassButton>
            {currentUser.role === 'ADMIN' && (
              <>
                {!window.ashriElectron ? (
                  <label className="block">
                    <span className="sr-only">Import backup</span>
                    <div className="liquid-glass rounded-2xl p-3 text-center text-sm font-semibold cursor-pointer hover:bg-ashri-blush/50">
                      <Upload className="w-4 h-4 inline me-2" />
                      {t(lang, 'استعادة نسخة احتياطية JSON (تتطلب كلمة مرور المدير)', 'Restore JSON Backup (Admin Password)')}
                    </div>
                    <input type="file" accept=".json" onChange={handleFileImport} className="hidden" />
                  </label>
                ) : (
                  <GlassButton
                    variant="secondary"
                    className="w-full"
                    onClick={() => {
                      setAdminPassword('');
                      setPendingAction({ kind: 'RESTORE_BACKUP', json: '' });
                    }}
                  >
                    <Upload className="w-4 h-4" />
                    {t(lang, 'استعادة نسخة احتياطية من القرص (تتطلب تأكيد المدير)', 'Restore Backup from Disk')}
                  </GlassButton>
                )}
              </>
            )}
          </div>
        ) : (
          <p className="text-xs opacity-70">
            {t(lang, 'إدارة النسخ الاحتياطي محصورة بصلاحية النسخ الاحتياطي.', 'Backup controls require BACKUP_MANAGEMENT permission.')}
          </p>
        )}

        <div className="pt-4 border-t border-ashri-rose/25 space-y-2.5">
          {canWipeData ? (
            <>
              <p className="text-xs opacity-75">
                {t(
                  lang,
                  'تحذير أمني: عمليات المسح أو إعادة التهيئة محمية بدور المدير وكلمة المرور وتُسجل في سجل التدقيق.',
                  'Security lock: Bulk wipes & resets require active Super Admin password verification and are audited.'
                )}
              </p>
              <div className="grid grid-cols-2 gap-2.5">
                <GlassButton
                  variant="secondary"
                  onClick={() => {
                    setAdminPassword('');
                    setPendingAction({ kind: 'RESET_DEMO' });
                  }}
                >
                  <RefreshCcw className="w-4 h-4" />
                  {t(lang, 'إعادة التجربة', 'Reset Demo')}
                </GlassButton>
                <GlassButton
                  variant="danger"
                  onClick={() => {
                    setAdminPassword('');
                    setPendingAction({ kind: 'CLEAR_DEMO' });
                  }}
                >
                  <Trash2 className="w-4 h-4" />
                  {t(lang, 'مسح التجربة', 'Clear Demo')}
                </GlassButton>
              </div>
            </>
          ) : (
            <div className="rounded-2xl p-3 bg-white/40 dark:bg-white/5 text-xs flex items-center gap-2 opacity-75">
              <Lock className="w-4 h-4 shrink-0" />
              <span>{t(lang, 'خيارات مسح البيانات وإعادة التهيئة مقفلة للمدير العام فقط.', 'Bulk wipe and reset tools are locked to Super Admin.')}</span>
            </div>
          )}
        </div>
      </GlassCard>

      {/* Admin Password Confirmation Dialog for Destructive / Backup Restore Actions */}
      <GlassModal
        open={pendingAction != null}
        onClose={() => !executingDanger && setPendingAction(null)}
        title={t(lang, 'تأكيد أمني بكلمة مرور المدير', 'Admin Security Confirmation')}
        maxWidth="max-w-md"
      >
        {pendingAction && (
          <form onSubmit={(e) => void executeProtectedAction(e)} className="space-y-4 text-sm">
            <div className="rounded-2xl p-3.5 bg-rose-500/10 border border-rose-500/25 text-xs space-y-1">
              <p className="font-bold text-rose-700 dark:text-rose-300">
                {pendingAction.kind === 'RESET_DEMO'
                  ? t(lang, 'إعادة ضبط البيانات التجريبية (استبدال السجلات التجريبية)', 'Reset Demo Data (Replaces demo records)')
                  : pendingAction.kind === 'CLEAR_DEMO'
                    ? t(lang, 'مسح البيانات التجريبية نهائياً من قاعدة البيانات', 'Clear All Demo Records Permanently')
                    : t(lang, 'استعادة نسخة احتياطية كاملة (استبدال الجداول الحالية)', 'Restore Full Backup Snapshot')}
              </p>
              <p className="opacity-80">
                {t(
                  lang,
                  'يرجى إدخال كلمة مرور حساب المدير الحالي لتوثيق العملية في سجل التدقيق.',
                  'Enter your Admin password to authorize and audit this critical operation.'
                )}
              </p>
            </div>

            <div className="relative">
              <KeyRound className="w-4 h-4 absolute top-3 start-3.5 opacity-60" />
              <input
                type="password"
                required
                autoFocus
                value={adminPassword}
                onChange={(e) => setAdminPassword(e.target.value)}
                placeholder={t(lang, 'كلمة مرور المدير...', 'Admin password...')}
                className={`${GlassInputClass} ps-10`}
              />
            </div>

            <div className="flex justify-end gap-2">
              <GlassButton type="button" variant="secondary" onClick={() => setPendingAction(null)} disabled={executingDanger}>
                {t(lang, 'إلغاء', 'Cancel')}
              </GlassButton>
              <GlassButton type="submit" variant="danger" disabled={executingDanger}>
                {t(lang, 'تأكيد وتنفيذ', 'Verify & Execute')}
              </GlassButton>
            </div>
          </form>
        )}
      </GlassModal>
    </div>
  );
};
