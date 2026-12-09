import { app, BrowserWindow, dialog, ipcMain } from 'electron';
import fs from 'fs';
import path from 'path';
import { SqliteService } from './sqliteService';

let mainWindow: BrowserWindow | null = null;
let sqlite: SqliteService;

function getStorageRoot(): string {
  // Recommended Windows database root: %APPDATA%/ASHRI_BOUTIQUE
  return path.join(app.getPath('appData'), 'ASHRI_BOUTIQUE');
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
  ipcMain.handle('db:getSnapshot', () => sqlite.getSnapshot());
  ipcMain.handle('db:saveProduct', (_e, product, userId) => sqlite.saveProduct(product, userId));
  ipcMain.handle('db:toggleArchiveProduct', (_e, productId, userId) => sqlite.toggleArchiveProduct(productId, userId));
  ipcMain.handle('db:adjustStock', (_e, productId, newQty, reason, userId) => sqlite.adjustStock(productId, newQty, reason, userId));
  ipcMain.handle('db:saveCategory', (_e, category) => sqlite.saveCategory(category));
  ipcMain.handle('db:toggleArchiveCategory', (_e, categoryId) => sqlite.toggleArchiveCategory(categoryId));
  ipcMain.handle('db:saveSupplier', (_e, supplier) => sqlite.saveSupplier(supplier));
  ipcMain.handle('db:confirmPurchase', (_e, payload) => sqlite.confirmPurchase(payload));
  ipcMain.handle('db:saveCustomer', (_e, customer) => sqlite.saveCustomer(customer));
  ipcMain.handle('db:settleCustomerBalance', (_e, customerId, amount, userId) => sqlite.settleCustomerBalance(customerId, amount, userId));
  ipcMain.handle('db:completeSale', (_e, payload) => sqlite.completeSale(payload));
  ipcMain.handle('db:processReturn', (_e, payload) => sqlite.processReturn(payload));
  ipcMain.handle('db:addExpense', (_e, expense) => sqlite.addExpense(expense));
  ipcMain.handle('db:openCashShift', (_e, openingBalance, notes, userId) => sqlite.openCashShift(openingBalance, notes, userId));
  ipcMain.handle('db:addCashMovement', (_e, type, amount, reason, userId) => sqlite.addCashMovement(type, amount, reason, userId));
  ipcMain.handle('db:closeCashShift', (_e, actualBalance, notes, userId) => sqlite.closeCashShift(actualBalance, notes, userId));
  ipcMain.handle('db:saveUser', (_e, user, actorId) => sqlite.saveUser(user, actorId));
  ipcMain.handle('db:authenticateUser', (_e, username, password) => sqlite.authenticateUser(username, password));
  ipcMain.handle('db:updateSettings', (_e, settings, actorId) => sqlite.updateSettings(settings, actorId));
  ipcMain.handle('db:resetDemoData', () => sqlite.resetDemoData());
  ipcMain.handle('db:clearDemoData', () => sqlite.clearDemoData());

  ipcMain.handle('app:exportBackup', async () => {
    const json = sqlite.exportBackupJson();
    const res = await dialog.showSaveDialog({
      title: 'حفظ النسخة الاحتياطية - أشري بوتيك',
      defaultPath: `ashri-backup-${new Date().toISOString().slice(0, 10)}.json`,
      filters: [{ name: 'JSON Backup', extensions: ['json'] }]
    });
    if (res.canceled || !res.filePath) return { savedPath: null };
    fs.writeFileSync(res.filePath, json, 'utf8');
    return { savedPath: res.filePath };
  });

  ipcMain.handle('app:restoreBackup', async () => {
    const res = await dialog.showOpenDialog({
      title: 'استعادة نسخة احتياطية - أشري بوتيك',
      properties: ['openFile'],
      filters: [{ name: 'JSON Backup', extensions: ['json'] }]
    });
    if (res.canceled || res.filePaths.length === 0) return null;
    const raw = fs.readFileSync(res.filePaths[0], 'utf8');
    return sqlite.restoreBackupJson(raw, 1);
  });

  ipcMain.handle('app:printHtml', async (_e, html: string) => {
    const printWin = new BrowserWindow({ show: false, webPreferences: { contextIsolation: true, nodeIntegration: false } });
    await printWin.loadURL(`data:text/html;charset=utf-8,${encodeURIComponent(html)}`);
    printWin.webContents.print({ silent: false, printBackground: true }, () => {
      printWin.close();
    });
  });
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
