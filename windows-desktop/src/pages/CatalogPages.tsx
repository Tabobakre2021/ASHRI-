import React, { useMemo, useState } from 'react';
import { Archive, Edit3, PackagePlus, Plus, RefreshCw, Search } from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass, GlassModal } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import { formatCurrency } from '../storage/accounting';
import { canAccessFinancials, canViewProfitLoss, hasPermission } from '../storage/rbac';
import type { AppSnapshot, Category, Product, UserAccount } from '../storage/types';

interface CatalogProps {
  snapshot: AppSnapshot;
  currentUser: UserAccount;
  lang: Lang;
  onSaveProduct: (product: Omit<Product, 'id' | 'createdAt'> & { id?: number }) => Promise<void>;
  onToggleArchiveProduct: (productId: number) => Promise<void>;
  onAdjustStock: (productId: number, newQty: number, reason: string) => Promise<void>;
  onSaveCategory: (cat: Omit<Category, 'id' | 'createdAt'> & { id?: number }) => Promise<void>;
  onToggleArchiveCategory: (catId: number) => Promise<void>;
  onToast: (msg: string, isError?: boolean) => void;
}

export const ProductsPage: React.FC<
  Pick<CatalogProps, 'snapshot' | 'currentUser' | 'lang' | 'onSaveProduct' | 'onToggleArchiveProduct' | 'onToast'>
> = ({
  snapshot,
  currentUser,
  lang,
  onSaveProduct,
  onToggleArchiveProduct,
  onToast
}) => {
  const [query, setQuery] = useState('');
  const [catFilter, setCatFilter] = useState<number | 'ALL'>('ALL');
  const [showArchived, setShowArchived] = useState(false);
  const [editing, setEditing] = useState<Partial<Product> | null>(null);

  const canSeeCost = canAccessFinancials(currentUser) || canViewProfitLoss(currentUser);
  const canAdd = hasPermission(currentUser, 'ADD_PRODUCT');
  const canEdit = hasPermission(currentUser, 'EDIT_PRODUCT');
  const currency = snapshot.settings.currencyCode;

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return snapshot.products.filter((p) => {
      if (!showArchived && p.isArchived) return false;
      if (catFilter !== 'ALL' && p.categoryId !== catFilter) return false;
      if (!q) return true;
      return (
        p.name.toLowerCase().includes(q) ||
        p.nameEn.toLowerCase().includes(q) ||
        p.sku.toLowerCase().includes(q) ||
        p.barcode.toLowerCase().includes(q)
      );
    });
  }, [snapshot.products, query, catFilter, showArchived]);

  const openNew = () => {
    const firstCat = snapshot.categories.find((c) => !c.isArchived)?.id ?? 1;
    const suffix = String(Date.now()).slice(-6);
    setEditing({
      name: '',
      nameEn: '',
      sku: `${snapshot.settings.barcodePrefix}-${suffix}`,
      barcode: `6229${suffix}`,
      categoryId: firstCat,
      brand: 'ASHRI BOUTIQUE',
      purchasePrice: 0,
      sellingPrice: 0,
      quantity: 0,
      minStock: 5,
      expirationDate: null,
      description: '',
      imageUri: '',
      isArchived: false,
      isDemo: false
    });
  };

  const submitForm = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editing?.name || !editing.barcode) {
      onToast(t(lang, 'يرجى إدخال اسم المنتج والباركود', 'Please enter product name and barcode'), true);
      return;
    }
    try {
      await onSaveProduct({
        id: editing.id,
        name: editing.name,
        nameEn: editing.nameEn ?? '',
        sku: editing.sku ?? '',
        barcode: editing.barcode,
        categoryId: Number(editing.categoryId ?? 1),
        brand: editing.brand ?? '',
        purchasePrice: canSeeCost ? Number(editing.purchasePrice ?? 0) : 0,
        sellingPrice: Number(editing.sellingPrice ?? 0),
        quantity: Number(editing.quantity ?? 0),
        minStock: Number(editing.minStock ?? 5),
        expirationDate: editing.expirationDate ?? null,
        description: editing.description ?? '',
        imageUri: editing.imageUri ?? '',
        isArchived: Boolean(editing.isArchived),
        isDemo: Boolean(editing.isDemo)
      });
      setEditing(null);
      onToast(t(lang, 'تم حفظ المنتج بنجاح', 'Product saved successfully'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Save error', true);
    }
  };

  return (
    <div className="space-y-4">
      <GlassCard className="p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3 flex-1">
          <div className="relative min-w-[220px] flex-1 max-w-sm">
            <Search className="w-4 h-4 absolute top-3.5 start-3.5 opacity-60" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={t(lang, 'بحث في المنتجات أو الباركود...', 'Search products or barcode...')}
              className={`${GlassInputClass} ps-10`}
            />
          </div>
          <select
            value={catFilter}
            onChange={(e) => setCatFilter(e.target.value === 'ALL' ? 'ALL' : Number(e.target.value))}
            className={`${GlassInputClass} w-auto`}
          >
            <option value="ALL">{t(lang, 'كل الأقسام', 'All Categories')}</option>
            {snapshot.categories.map((c) => (
              <option key={c.id} value={c.id}>
                {lang === 'ar' ? c.nameAr : c.nameEn}
              </option>
            ))}
          </select>
          <label className="flex items-center gap-2 text-xs cursor-pointer">
            <input type="checkbox" checked={showArchived} onChange={(e) => setShowArchived(e.target.checked)} />
            {t(lang, 'إظهار المؤرشف', 'Show Archived')}
          </label>
        </div>
        {canAdd && (
          <GlassButton onClick={openNew}>
            <PackagePlus className="w-4 h-4" />
            {t(lang, 'إضافة منتج', 'Add Product')}
          </GlassButton>
        )}
      </GlassCard>

      <GlassCard className="overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-start">
            <thead className="bg-ashri-blush/50 dark:bg-white/5 text-xs">
              <tr>
                <th className="p-3.5 text-start">{t(lang, 'المنتج', 'Product')}</th>
                <th className="p-3.5 text-start">{t(lang, 'الباركود / SKU', 'Barcode / SKU')}</th>
                <th className="p-3.5 text-start">{t(lang, 'القسم', 'Category')}</th>
                {canSeeCost && <th className="p-3.5 text-start">{t(lang, 'التكلفة', 'Cost')}</th>}
                <th className="p-3.5 text-start">{t(lang, 'سعر البيع', 'Price')}</th>
                <th className="p-3.5 text-start">{t(lang, 'المخزون', 'Stock')}</th>
                {canEdit && <th className="p-3.5 text-end">{t(lang, 'إجراءات', 'Actions')}</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-ashri-rose/20">
              {filtered.map((p) => {
                const cat = snapshot.categories.find((c) => c.id === p.categoryId);
                return (
                  <tr key={p.id} className="hover:bg-white/35 dark:hover:bg-white/5">
                    <td className="p-3.5">
                      <div className="font-bold">{p.name}</div>
                      <div className="text-xs opacity-70">{p.brand}</div>
                    </td>
                    <td className="p-3.5 tabular-nums text-xs">
                      <div>{p.barcode}</div>
                      <div className="opacity-65">{p.sku}</div>
                    </td>
                    <td className="p-3.5 text-xs">{cat ? (lang === 'ar' ? cat.nameAr : cat.nameEn) : '-'}</td>
                    {canSeeCost && (
                      <td className="p-3.5 tabular-nums">{formatCurrency(p.purchasePrice, currency)}</td>
                    )}
                    <td className="p-3.5 font-bold text-ashri-burgundy dark:text-ashri-rose tabular-nums">
                      {formatCurrency(p.sellingPrice, currency)}
                    </td>
                    <td className="p-3.5">
                      <span
                        className={`px-2.5 py-1 rounded-full text-xs font-bold tabular-nums ${
                          p.quantity <= p.minStock
                            ? 'bg-amber-500/20 text-amber-700 dark:text-amber-300'
                            : 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300'
                        }`}
                      >
                        {p.quantity}
                      </span>
                    </td>
                    {canEdit && (
                      <td className="p-3.5 text-end">
                        <div className="inline-flex gap-1.5">
                          <GlassButton size="sm" variant="secondary" onClick={() => setEditing(p)}>
                            <Edit3 className="w-3.5 h-3.5" />
                          </GlassButton>
                          <GlassButton size="sm" variant="ghost" onClick={() => void onToggleArchiveProduct(p.id)}>
                            <Archive className="w-3.5 h-3.5" />
                          </GlassButton>
                        </div>
                      </td>
                    )}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </GlassCard>

      <GlassModal
        open={editing != null}
        onClose={() => setEditing(null)}
        title={editing?.id ? t(lang, 'تعديل المنتج', 'Edit Product') : t(lang, 'منتج جديد', 'New Product')}
      >
        {editing && (
          <form onSubmit={(e) => void submitForm(e)} className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-sm">
            <label className="space-y-1">
              <span>{t(lang, 'الاسم بالعربية *', 'Arabic Name *')}</span>
              <input
                required
                value={editing.name ?? ''}
                onChange={(e) => setEditing({ ...editing, name: e.target.value })}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span>{t(lang, 'الاسم بالإنجليزية', 'English Name')}</span>
              <input
                value={editing.nameEn ?? ''}
                onChange={(e) => setEditing({ ...editing, nameEn: e.target.value })}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span>{t(lang, 'الباركود *', 'Barcode *')}</span>
              <input
                required
                value={editing.barcode ?? ''}
                onChange={(e) => setEditing({ ...editing, barcode: e.target.value })}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span>SKU</span>
              <input
                value={editing.sku ?? ''}
                onChange={(e) => setEditing({ ...editing, sku: e.target.value })}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span>{t(lang, 'القسم', 'Category')}</span>
              <select
                value={editing.categoryId ?? 1}
                onChange={(e) => setEditing({ ...editing, categoryId: Number(e.target.value) })}
                className={GlassInputClass}
              >
                {snapshot.categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {lang === 'ar' ? c.nameAr : c.nameEn}
                  </option>
                ))}
              </select>
            </label>
            <label className="space-y-1">
              <span>{t(lang, 'الماركة', 'Brand')}</span>
              <input
                value={editing.brand ?? ''}
                onChange={(e) => setEditing({ ...editing, brand: e.target.value })}
                className={GlassInputClass}
              />
            </label>
            {canSeeCost && (
              <label className="space-y-1">
                <span>{t(lang, 'سعر الشراء', 'Purchase Cost')}</span>
                <input
                  type="number"
                  min={0}
                  value={editing.purchasePrice ?? 0}
                  onChange={(e) => setEditing({ ...editing, purchasePrice: Number(e.target.value) })}
                  className={GlassInputClass}
                />
              </label>
            )}
            <label className="space-y-1">
              <span>{t(lang, 'سعر البيع', 'Selling Price')}</span>
              <input
                type="number"
                min={0}
                value={editing.sellingPrice ?? 0}
                onChange={(e) => setEditing({ ...editing, sellingPrice: Number(e.target.value) })}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span>{t(lang, 'الكمية', 'Quantity')}</span>
              <input
                type="number"
                min={0}
                value={editing.quantity ?? 0}
                onChange={(e) => setEditing({ ...editing, quantity: Number(e.target.value) })}
                className={GlassInputClass}
              />
            </label>
            <label className="space-y-1">
              <span>{t(lang, 'حد التنبيه الأدنى', 'Min Stock Alert')}</span>
              <input
                type="number"
                min={0}
                value={editing.minStock ?? 5}
                onChange={(e) => setEditing({ ...editing, minStock: Number(e.target.value) })}
                className={GlassInputClass}
              />
            </label>
            <div className="sm:col-span-2 flex justify-end gap-2 pt-3">
              <GlassButton type="button" variant="secondary" onClick={() => setEditing(null)}>
                {t(lang, 'إلغاء', 'Cancel')}
              </GlassButton>
              <GlassButton type="submit">{t(lang, 'حفظ المنتج', 'Save Product')}</GlassButton>
            </div>
          </form>
        )}
      </GlassModal>
    </div>
  );
};

export const InventoryPage: React.FC<Pick<CatalogProps, 'snapshot' | 'currentUser' | 'lang' | 'onAdjustStock' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onAdjustStock,
  onToast
}) => {
  const canEdit = hasPermission(currentUser, 'EDIT_PRODUCT');
  const [selectedId, setSelectedId] = useState<number>(snapshot.products[0]?.id ?? 0);
  const [newQty, setNewQty] = useState('0');
  const [reason, setReason] = useState('');

  const handleAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedId || !canEdit) return;
    try {
      await onAdjustStock(selectedId, Number(newQty), reason || t(lang, 'جرد وتعديل يدوي', 'Manual inventory adjustment'));
      setReason('');
      onToast(t(lang, 'تم تعديل الكمية وتسجيل الحركة', 'Stock adjusted & logged'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Error', true);
    }
  };

  return (
    <div className={`grid grid-cols-1 ${canEdit ? 'lg:grid-cols-3' : ''} gap-5`}>
      {canEdit && (
        <GlassCard className="p-5">
          <h3 className="font-bold text-base mb-4">{t(lang, 'تعديل رصيد المخزون', 'Adjust Stock Level')}</h3>
          <form onSubmit={(e) => void handleAdjust(e)} className="space-y-3 text-sm">
            <select
              value={selectedId}
              onChange={(e) => setSelectedId(Number(e.target.value))}
              className={GlassInputClass}
            >
              {snapshot.products
                .filter((p) => !p.isArchived)
                .map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name} ({p.quantity})
                  </option>
                ))}
            </select>
            <input
              type="number"
              min={0}
              value={newQty}
              onChange={(e) => setNewQty(e.target.value)}
              placeholder={t(lang, 'الكمية الجديدة', 'New Quantity')}
              className={GlassInputClass}
            />
            <input
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder={t(lang, 'سبب التعديل (جرد / تالف / هدية...)', 'Adjustment reason...')}
              className={GlassInputClass}
            />
            <GlassButton type="submit" className="w-full">
              <RefreshCw className="w-4 h-4" />
              {t(lang, 'تأكيد التعديل', 'Confirm Adjustment')}
            </GlassButton>
          </form>
        </GlassCard>
      )}

      <GlassCard className={`p-5 ${canEdit ? 'lg:col-span-2' : ''}`}>
        <h3 className="font-bold text-base mb-4">{t(lang, 'سجل حركات المخزون', 'Stock Movement Ledger')}</h3>
        <div className="max-h-[60vh] overflow-y-auto space-y-2">
          {snapshot.stockMovements.slice(0, 50).map((m) => (
            <div
              key={m.id}
              className="flex items-center justify-between rounded-2xl px-4 py-2.5 bg-white/45 dark:bg-white/5 border border-ashri-rose/20 text-sm"
            >
              <div>
                <p className="font-bold">{m.productName}</p>
                <p className="text-xs opacity-75">
                  {m.movementType} • {m.reason} • {m.userName}
                </p>
              </div>
              <div className="text-end tabular-nums">
                <p className={`font-extrabold ${m.quantityDelta >= 0 ? 'text-emerald-700 dark:text-emerald-400' : 'text-rose-600'}`}>
                  {m.quantityDelta >= 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                </p>
                <p className="text-xs opacity-70">
                  {m.previousQty} → {m.newQty}
                </p>
              </div>
            </div>
          ))}
        </div>
      </GlassCard>
    </div>
  );
};

export const CategoriesPage: React.FC<Pick<CatalogProps, 'snapshot' | 'currentUser' | 'lang' | 'onSaveCategory' | 'onToggleArchiveCategory' | 'onToast'>> = ({
  snapshot,
  currentUser,
  lang,
  onSaveCategory,
  onToggleArchiveCategory,
  onToast
}) => {
  const canAdd = hasPermission(currentUser, 'ADD_PRODUCT');
  const canEdit = hasPermission(currentUser, 'EDIT_PRODUCT');
  const [nameAr, setNameAr] = useState('');
  const [nameEn, setNameEn] = useState('');

  const handleAdd = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!nameAr.trim() || !canAdd) return;
    try {
      await onSaveCategory({
        nameAr: nameAr.trim(),
        nameEn: nameEn.trim() || nameAr.trim(),
        iconKey: 'spa',
        isArchived: false,
        isDemo: false
      });
      setNameAr('');
      setNameEn('');
      onToast(t(lang, 'تمت إضافة القسم', 'Category added'));
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'Error', true);
    }
  };

  return (
    <div className="space-y-4">
      {canAdd && (
        <GlassCard className="p-4">
          <form onSubmit={(e) => void handleAdd(e)} className="flex flex-wrap gap-3 items-center">
            <input
              value={nameAr}
              onChange={(e) => setNameAr(e.target.value)}
              placeholder={t(lang, 'اسم القسم بالعربية', 'Arabic Category Name')}
              className={`${GlassInputClass} max-w-xs`}
            />
            <input
              value={nameEn}
              onChange={(e) => setNameEn(e.target.value)}
              placeholder={t(lang, 'الاسم بالإنجليزية', 'English Name')}
              className={`${GlassInputClass} max-w-xs`}
            />
            <GlassButton type="submit">
              <Plus className="w-4 h-4" />
              {t(lang, 'إضافة قسم', 'Add Category')}
            </GlassButton>
          </form>
        </GlassCard>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {snapshot.categories.map((cat) => {
          const count = snapshot.products.filter((p) => !p.isArchived && p.categoryId === cat.id).length;
          return (
            <GlassCard key={cat.id} className="p-4 flex items-center justify-between">
              <div>
                <h4 className="font-bold">{cat.nameAr}</h4>
                <p className="text-xs opacity-70">{cat.nameEn} • {count} {t(lang, 'منتج', 'items')}</p>
              </div>
              {canEdit && (
                <GlassButton size="sm" variant="secondary" onClick={() => void onToggleArchiveCategory(cat.id)}>
                  {cat.isArchived ? t(lang, 'استعادة', 'Restore') : t(lang, 'أرشفة', 'Archive')}
                </GlassButton>
              )}
            </GlassCard>
          );
        })}
      </div>
    </div>
  );
};
