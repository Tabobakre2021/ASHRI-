import { BrowserStorageAdapter } from './BrowserStorageAdapter';
import { ElectronSQLiteAdapter } from './ElectronSQLiteAdapter';
import type { IStorageAdapter } from './types';

export function isElectronRuntime(): boolean {
  return typeof window !== 'undefined' && typeof window.ashriElectron !== 'undefined';
}

export function createStorageAdapter(): IStorageAdapter {
  return isElectronRuntime() ? new ElectronSQLiteAdapter() : new BrowserStorageAdapter();
}
