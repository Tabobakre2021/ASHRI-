import React, { useEffect, useMemo, useState } from 'react';
import { Eye, FileDown, Loader2, Printer } from 'lucide-react';
import { GlassButton, GlassInputClass, GlassModal } from './LiquidGlass';
import { t, type Lang } from '../i18n/strings';
import {
  buildInvoiceHtml,
  formatCurrency,
  resolveBrowserLogoDataUri
} from '../storage/accounting';
import type {
  PrinterFormat,
  PrinterInfo,
  SaleInvoice,
  SaleItem,
  StoreSettings
} from '../storage/types';

interface ReceiptDialogProps {
  open: boolean;
  invoice: SaleInvoice | null;
  items: SaleItem[];
  settings: StoreSettings;
  lang: Lang;
  onClose: () => void;
  onToast: (msg: string, isError?: boolean) => void;
}

export const ReceiptDialog: React.FC<ReceiptDialogProps> = ({
  open,
  invoice,
  items,
  settings,
  lang,
  onClose,
  onToast
}) => {
  const [format, setFormat] = useState<PrinterFormat>(settings.printerFormat);
  const [printers, setPrinters] = useState<PrinterInfo[]>([]);
  const [selectedPrinter, setSelectedPrinter] = useState('');
  const [silentPrint, setSilentPrint] = useState(false);
  const [showPreview, setShowPreview] = useState(true);
  const [isPrinting, setIsPrinting] = useState(false);
  const [logoSrc, setLogoSrc] = useState('./ashri-logo.jpg');

  useEffect(() => {
    setFormat(settings.printerFormat);
  }, [settings.printerFormat, open]);

  useEffect(() => {
    if (!open) return;
    void resolveBrowserLogoDataUri().then(setLogoSrc);
    if (window.ashriElectron?.getPrinters) {
      void window.ashriElectron.getPrinters().then((list) => {
        setPrinters(list);
        const def = list.find((p) => p.isDefault) ?? list[0];
        if (def && !selectedPrinter) setSelectedPrinter(def.name);
      });
    }
  }, [open, selectedPrinter]);

  const html = useMemo(() => {
    if (!invoice) return '';
    return buildInvoiceHtml(invoice, items, settings, format, logoSrc);
  }, [invoice, items, settings, format, logoSrc]);

  if (!invoice) return null;
  const currency = settings.currencyCode;

  const handlePrint = async () => {
    if (isPrinting || !html) return;
    setIsPrinting(true);
    try {
      if (window.ashriElectron?.printReceiptHtml) {
        const res = await window.ashriElectron.printReceiptHtml(html, {
          deviceName: selectedPrinter || undefined,
          silent: silentPrint && Boolean(selectedPrinter),
          format
        });
        if (res.ok) {
          onToast(t(lang, `تم إرسال الفاتورة ${invoice.invoiceNumber} للطابعة`, `Invoice ${invoice.invoiceNumber} printed`));
        } else {
          onToast(res.message || t(lang, 'تعذرت الطباعة', 'Print failed'), true);
        }
      } else {
        const win = window.open('', '_blank', 'width=500,height=740');
        if (!win) {
          onToast(t(lang, 'تم حظر نافذة الطباعة من المتصفح. يرجى السماح بالنوافذ المنبثقة.', 'Pop-up blocked. Allow pop-ups to print.'), true);
          return;
        }
        win.document.write(html);
        win.document.close();
        win.focus();
        window.setTimeout(() => {
          try {
            win.print();
          } catch {
            onToast(t(lang, 'تعذر فتح حوار الطباعة', 'Print dialog failed'), true);
          }
        }, 200);
        onToast(t(lang, `تم تجهيز معاينة الطباعة للفاتورة ${invoice.invoiceNumber}`, `Print dialog opened for ${invoice.invoiceNumber}`));
      }
    } catch (err) {
      onToast(err instanceof Error ? err.message : t(lang, 'حدث خطأ أثناء الطباعة', 'Print error'), true);
    } finally {
      setIsPrinting(false);
    }
  };

  const handleSavePdf = async () => {
    if (isPrinting || !html) return;
    setIsPrinting(true);
    try {
      if (window.ashriElectron?.saveReceiptPdf) {
        const res = await window.ashriElectron.saveReceiptPdf(html, invoice.invoiceNumber, format);
        if (res.ok) {
          onToast(t(lang, `تم حفظ الفاتورة PDF: ${invoice.invoiceNumber}`, `Saved PDF for ${invoice.invoiceNumber}`));
        } else if (res.savedPath === null && res.message.includes('Cancelled')) {
          onToast(t(lang, 'تم إلغاء حفظ PDF', 'PDF export cancelled'));
        } else {
          onToast(res.message || t(lang, 'فشل حفظ ملف PDF', 'PDF export failed'), true);
        }
      } else {
        const blob = new Blob([html], { type: 'text/html;charset=utf-8' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `${invoice.invoiceNumber}.html`;
        a.click();
        URL.revokeObjectURL(url);
        onToast(t(lang, 'تم تصدير الفاتورة الجاهزة للطباعة كملف HTML/PDF من المتصفح', 'Print-ready invoice exported'));
      }
    } catch (err) {
      onToast(err instanceof Error ? err.message : 'PDF error', true);
    } finally {
      setIsPrinting(false);
    }
  };

  return (
    <GlassModal
      open={open}
      onClose={onClose}
      title={t(lang, `فاتورة البيع: ${invoice.invoiceNumber}`, `Invoice: ${invoice.invoiceNumber}`)}
      maxWidth="max-w-3xl"
    >
      <div className="space-y-4">
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs rounded-2xl p-3.5 bg-ashri-blush/50 dark:bg-white/5 tabular-nums">
          <div>
            <span className="opacity-70 block">{t(lang, 'العميل', 'Customer')}</span>
            <strong>{invoice.customerName}</strong>
          </div>
          <div>
            <span className="opacity-70 block">{t(lang, 'الأصناف', 'Items')}</span>
            <strong>{items.length}</strong>
          </div>
          <div>
            <span className="opacity-70 block">{t(lang, 'الإجمالي', 'Total')}</span>
            <strong className="text-ashri-burgundy dark:text-ashri-rose">{formatCurrency(invoice.totalAmount, currency)}</strong>
          </div>
          <div>
            <span className="opacity-70 block">{t(lang, 'المدفوع', 'Paid')}</span>
            <strong className="text-emerald-700 dark:text-emerald-400">{formatCurrency(invoice.paidAmount, currency)}</strong>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 text-xs">
          <label className="space-y-1">
            <span className="font-semibold opacity-75">{t(lang, 'حجم الورق', 'Paper Format')}</span>
            <select value={format} onChange={(e) => setFormat(e.target.value as PrinterFormat)} className={GlassInputClass}>
              <option value="THERMAL_80MM">{t(lang, 'حراري 80mm', '80mm Thermal')}</option>
              <option value="THERMAL_58MM">{t(lang, 'حراري 58mm', '58mm Thermal')}</option>
              <option value="A4">{t(lang, 'فاتورة A4', 'A4 Standard')}</option>
            </select>
          </label>

          {window.ashriElectron && (
            <>
              <label className="space-y-1">
                <span className="font-semibold opacity-75">{t(lang, 'الطابعة المتصلة', 'Printer Device')}</span>
                <select value={selectedPrinter} onChange={(e) => setSelectedPrinter(e.target.value)} className={GlassInputClass}>
                  <option value="">{t(lang, 'الطابعة الافتراضية للنظام', 'System Default Printer')}</option>
                  {printers.map((p) => (
                    <option key={p.name} value={p.name}>
                      {p.displayName} {p.isDefault ? '★' : ''}
                    </option>
                  ))}
                </select>
              </label>
              <label className="flex items-end gap-2 pb-2 cursor-pointer">
                <input type="checkbox" checked={silentPrint} onChange={(e) => setSilentPrint(e.target.checked)} />
                <span>{t(lang, 'طباعة فورية صامتة (بدون نافذة)', 'Silent direct print')}</span>
              </label>
            </>
          )}
        </div>

        <div className="flex items-center justify-between">
          <GlassButton size="sm" variant="ghost" onClick={() => setShowPreview((p) => !p)}>
            <Eye className="w-4 h-4" />
            {showPreview ? t(lang, 'إخفاء المعاينة', 'Hide Print Preview') : t(lang, 'عرض معاينة الطباعة', 'Show Print Preview')}
          </GlassButton>
          {items.length === 0 && (
            <span className="text-xs text-rose-600 font-semibold">
              {t(lang, 'تنبيه: لم يتم العثور على بنود لهذه الفاتورة', 'Warning: No line items found for this invoice')}
            </span>
          )}
        </div>

        {showPreview && (
          <div className="rounded-2xl border border-ashri-rose/30 bg-white overflow-hidden h-80">
            <iframe
              title="Receipt Print Preview"
              srcDoc={html}
              className="w-full h-full border-0"
            />
          </div>
        )}

        <div className="flex flex-wrap justify-end gap-2 pt-2">
          <GlassButton variant="secondary" onClick={onClose} disabled={isPrinting}>
            {t(lang, 'إغلاق', 'Close')}
          </GlassButton>
          <GlassButton variant="gold" onClick={() => void handleSavePdf()} disabled={isPrinting}>
            <FileDown className="w-4 h-4" />
            {t(lang, 'حفظ PDF', 'Save PDF')}
          </GlassButton>
          <GlassButton onClick={() => void handlePrint()} disabled={isPrinting}>
            {isPrinting ? <Loader2 className="w-4 h-4 animate-spin" /> : <Printer className="w-4 h-4" />}
            {t(lang, 'طباعة الإيصال', 'Print Receipt')}
          </GlassButton>
        </div>
      </div>
    </GlassModal>
  );
};
