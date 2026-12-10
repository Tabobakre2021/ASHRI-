import { app, BrowserWindow, dialog, ipcMain } from 'electron';
import fs from 'fs';
import os from 'os';
import path from 'path';
import { SqliteService } from './sqliteService';
import type { PdfSaveResult, PrintReceiptOptions, PrintResult, PrinterFormat, PrinterInfo } from './types';

let mainWindow: BrowserWindow | null = null;
let sqlite: SqliteService;
let cachedLogoDataUri: string | null = null;

function getStorageRoot(): string {
  // Recommended Windows database root: %APPDATA%/ASHRI_BOUTIQUE
  return path.join(app.getPath('appData'), 'ASHRI_BOUTIQUE');
}

function getEmbeddedLogoDataUri(): string {
  if (cachedLogoDataUri !== null) return cachedLogoDataUri;
  const candidates = [
    path.join(__dirname, '../dist/ashri-logo.jpg'),
    path.join(__dirname, '../public/ashri-logo.jpg'),
    path.join(__dirname, '../resources/icon.png')
  ];
  for (const filePath of candidates) {
    if (fs.existsSync(filePath)) {
      const ext = path.extname(filePath).toLowerCase() === '.png' ? 'image/png' : 'image/jpeg';
      const b64 = fs.readFileSync(filePath).toString('base64');
      cachedLogoDataUri = `data:${ext};base64,${b64}`;
      return cachedLogoDataUri;
    }
  }
  cachedLogoDataUri = '';
  return '';
}

function injectEmbeddedLogo(html: string): string {
  const logoUri = getEmbeddedLogoDataUri();
  if (!logoUri) return html;
  return html.replace(/src=["']\.\/ashri-logo\.jpg["']/g, `src="${logoUri}"`);
}

async function withRenderedPrintWindow<T>(html: string, action: (win: BrowserWindow) => Promise<T>): Promise<T> {
  const preparedHtml = injectEmbeddedLogo(html);
  const tmpFile = path.join(os.tmpdir(), `ashri-receipt-${Date.now()}-${Math.random().toString(16).slice(2)}.html`);
  fs.writeFileSync(tmpFile, preparedHtml, 'utf8');
  const printWin = new BrowserWindow({
    show: false,
    width: 820,
    height: 1100,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });
  try {
    await new Promise<void>((resolve, reject) => {
      const timer = setTimeout(() => resolve(), 3500);
      printWin.webContents.once('did-finish-load', () => {
        clearTimeout(timer);
        resolve();
      });
      printWin.webContents.once('did-fail-load', (_e, _code, desc) => {
        clearTimeout(timer);
        reject(new Error(desc || 'Failed to load print template'));
      });
      void printWin.loadFile(tmpFile);
    });
    return await action(printWin);
  } finally {
    if (!printWin.isDestroyed()) {
      printWin.destroy();
    }
    try {
      if (fs.existsSync(tmpFile)) fs.unlinkSync(tmpFile);
    } catch {
      // ignore temp cleanup errors
    }
  }
}

function createWindow(): void {
  const iconPath = path.join(__dirname, '../resources/icon.png');
  mainWindow = new BrowserWindow({
    width: 1400,
    height: 880,
    minWidth: 1024,
    minHeight: 700,
    title: 'ASHRI BOUTIQUE | أشري بوتيك',
    icon: fs.existsSync(iconPath) ? iconPath : undefined,
    backgroundColor: '#FFFDFB',
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  if (process.env.VITE_DEV_SERVER_URL) {
    mainWindow.loadURL(process.env.VITE_DEV_SERVER_URL);
  } else {
    mainWindow.loadFile(path.join(__dirname, '../dist/index.html'));
  }
}

function registerIpcHandlers(): void {
  ipcMain.handle('db:initialize', () => sqlite.initialize());
  ipcMain.handle('auth:login', (_e, username, password) => sqlite.login(username, password));
  ipcMain.handle('auth:logout', (_e, sessionToken) => sqlite.logout(sessionToken));
  ipcMain.handle('auth:validateSession', (_e, sessionToken) => sqlite.validateSession(sessionToken));

  ipcMain.handle('db:getAuthorizedSnapshot', (_e, sessionToken) => sqlite.getAuthorizedSnapshot(sessionToken));
  ipcMain.handle('db:getSaleItemsByInvoiceId', (_e, sessionToken, invoiceId) =>
    sqlite.getSaleItemsByInvoiceId(sessionToken, invoiceId)
  );
  ipcMain.handle('db:saveProduct', (_e, sessionToken, product) => sqlite.saveProduct(sessionToken, product));
  ipcMain.handle('db:toggleArchiveProduct', (_e, sessionToken, productId) =>
    sqlite.toggleArchiveProduct(sessionToken, productId)
  );
  ipcMain.handle('db:adjustStock', (_e, sessionToken, productId, newQty, reason) =>
    sqlite.adjustStock(sessionToken, productId, newQty, reason)
  );
  ipcMain.handle('db:saveCategory', (_e, sessionToken, category) => sqlite.saveCategory(sessionToken, category));
  ipcMain.handle('db:toggleArchiveCategory', (_e, sessionToken, categoryId) =>
    sqlite.toggleArchiveCategory(sessionToken, categoryId)
  );
  ipcMain.handle('db:saveSupplier', (_e, sessionToken, supplier) => sqlite.saveSupplier(sessionToken, supplier));
  ipcMain.handle('db:confirmPurchase', (_e, sessionToken, payload) => sqlite.confirmPurchase(sessionToken, payload));
  ipcMain.handle('db:saveCustomer', (_e, sessionToken, customer) => sqlite.saveCustomer(sessionToken, customer));
  ipcMain.handle('db:settleCustomerBalance', (_e, sessionToken, customerId, amount) =>
    sqlite.settleCustomerBalance(sessionToken, customerId, amount)
  );
  ipcMain.handle('db:completeSale', (_e, sessionToken, payload) => sqlite.completeSale(sessionToken, payload));
  ipcMain.handle('db:processReturn', (_e, sessionToken, payload) => sqlite.processReturn(sessionToken, payload));
  ipcMain.handle('db:addExpense', (_e, sessionToken, expense) => sqlite.addExpense(sessionToken, expense));
  ipcMain.handle('db:openCashShift', (_e, sessionToken, openingBalance, notes) =>
    sqlite.openCashShift(sessionToken, openingBalance, notes)
  );
  ipcMain.handle('db:addCashMovement', (_e, sessionToken, type, amount, reason) =>
    sqlite.addCashMovement(sessionToken, type, amount, reason)
  );
  ipcMain.handle('db:closeCashShift', (_e, sessionToken, actualBalance, notes) =>
    sqlite.closeCashShift(sessionToken, actualBalance, notes)
  );
  ipcMain.handle('db:saveUser', (_e, sessionToken, user) => sqlite.saveUser(sessionToken, user));
  ipcMain.handle('db:toggleUserActiveStatus', (_e, sessionToken, targetUserId) =>
    sqlite.toggleUserActiveStatus(sessionToken, targetUserId)
  );
  ipcMain.handle('db:saveRolePermissionTemplates', (_e, sessionToken, templates, syncUsers) =>
    sqlite.saveRolePermissionTemplates(sessionToken, templates, syncUsers)
  );
  ipcMain.handle('db:updateSettings', (_e, sessionToken, settings) => sqlite.updateSettings(sessionToken, settings));
  ipcMain.handle('db:resetDemoData', (_e, sessionToken, adminPassword) =>
    sqlite.resetDemoData(sessionToken, adminPassword)
  );
  ipcMain.handle('db:clearDemoData', (_e, sessionToken, adminPassword) =>
    sqlite.clearDemoData(sessionToken, adminPassword)
  );

  ipcMain.handle('app:exportBackup', async (_e, sessionToken: string) => {
    const json = sqlite.exportBackupJson(sessionToken);
    const res = await dialog.showSaveDialog({
      title: 'حفظ النسخة الاحتياطية - أشري بوتيك',
      defaultPath: `ashri-backup-${new Date().toISOString().slice(0, 10)}.json`,
      filters: [{ name: 'JSON Backup', extensions: ['json'] }]
    });
    if (res.canceled || !res.filePath) return { savedPath: null };
    fs.writeFileSync(res.filePath, json, 'utf8');
    return { savedPath: res.filePath };
  });

  ipcMain.handle('app:restoreBackup', async (_e, sessionToken: string, adminPassword: string) => {
    // Verify actor & admin password BEFORE displaying file picker
    const user = sqlite.validateSession(sessionToken);
    if (!user || user.role !== 'ADMIN') {
      throw new Error('استعادة النسخة الاحتياطية متاحة لمدير النظام فقط / Admin access required');
    }
    const res = await dialog.showOpenDialog({
      title: 'استعادة نسخة احتياطية - أشري بوتيك',
      properties: ['openFile'],
      filters: [{ name: 'JSON Backup', extensions: ['json'] }]
    });
    if (res.canceled || res.filePaths.length === 0) return null;
    const raw = fs.readFileSync(res.filePaths[0], 'utf8');
    return sqlite.restoreBackupJson(sessionToken, raw, adminPassword);
  });

  ipcMain.handle('app:getPrinters', async (): Promise<PrinterInfo[]> => {
    if (!mainWindow || mainWindow.isDestroyed()) return [];
    const list = await mainWindow.webContents.getPrintersAsync();
    return list.map((p) => ({
      name: p.name,
      displayName: p.displayName || p.name,
      description: p.description || '',
      isDefault: Boolean(p.isDefault),
      status: p.status ?? 0
    }));
  });

  ipcMain.handle(
    'app:printReceipt',
    async (_e, html: string, options?: PrintReceiptOptions): Promise<PrintResult> => {
      try {
        return await withRenderedPrintWindow(html, (printWin) => {
          return new Promise<PrintResult>((resolve) => {
            const silent = Boolean(options?.silent && options?.deviceName);
            printWin.webContents.print(
              {
                silent,
                deviceName: options?.deviceName || undefined,
                printBackground: true
              },
              (success, failureReason) => {
                if (success) {
                  resolve({ ok: true, message: 'تم إرسال أمر الطباعة بنجاح / Print job dispatched' });
                } else {
                  resolve({
                    ok: false,
                    message: failureReason || 'تم إلغاء الطباعة أو تعذر الاتصال بالطابعة / Print cancelled or failed'
                  });
                }
              }
            );
          });
        });
      } catch (err) {
        return {
          ok: false,
          message: err instanceof Error ? err.message : 'Print failed'
        };
      }
    }
  );

  ipcMain.handle(
    'app:saveReceiptPdf',
    async (_e, html: string, suggestedName: string, format: PrinterFormat = 'A4'): Promise<PdfSaveResult> => {
      try {
        const dialogRes = await dialog.showSaveDialog({
          title: 'حفظ الفاتورة بصيغة PDF - أشري بوتيك',
          defaultPath: suggestedName.endsWith('.pdf') ? suggestedName : `${suggestedName}.pdf`,
          filters: [{ name: 'PDF Document', extensions: ['pdf'] }]
        });
        if (dialogRes.canceled || !dialogRes.filePath) {
          return { ok: false, savedPath: null, message: 'تم إلغاء الحفظ / Cancelled' };
        }
        const pageSize =
          format === 'THERMAL_58MM'
            ? { width: 2.28, height: 11.69 }
            : format === 'THERMAL_80MM'
              ? { width: 3.15, height: 11.69 }
              : 'A4';
        const pdfBuffer = await withRenderedPrintWindow(html, async (printWin) => {
          return await printWin.webContents.printToPDF({
            printBackground: true,
            pageSize
          });
        });
        fs.writeFileSync(dialogRes.filePath, pdfBuffer);
        return {
          ok: true,
          savedPath: dialogRes.filePath,
          message: 'تم حفظ ملف PDF بنجاح / PDF exported successfully'
        };
      } catch (err) {
        return {
          ok: false,
          savedPath: null,
          message: err instanceof Error ? err.message : 'PDF export failed'
        };
      }
    }
  );
}

app.whenReady().then(() => {
  sqlite = new SqliteService(getStorageRoot());
  registerIpcHandlers();
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
