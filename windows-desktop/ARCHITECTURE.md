# ASHRI BOUTIQUE Architecture | البنية الهندسية

## 1. Dual Storage Adapter (`IStorageAdapter`)

The frontend depends strictly on `IStorageAdapter` (`src/storage/types.ts`) resolved at runtime by `src/storage/StorageProvider.ts`:

- **Browser Preview (`BrowserStorageAdapter`)**: Uses browser **IndexedDB** (`ashri_boutique_db`) with zero server dependency.
- **Windows Desktop (`ElectronSQLiteAdapter`)**: Communicates over Electron `contextBridge` IPC channels (`electron/preload.ts` -> `electron/main.ts`) backed by **`better-sqlite3`** in WAL mode (`%APPDATA%/ASHRI_BOUTIQUE/database/ashri.db`).

Both adapters enforce identical business rules:
1. Unique barcode validation on products.
2. Snapshot of `historicalCost` inside `sale_items` during checkout so future supplier cost changes never rewrite past profit reports.
3. Transactional stock deduction, cash shift balancing, customer balance tracking, and audit logs.
4. SHA-256 checksum validation during JSON backup export and restore.

## 2. Security Model

- `nodeIntegration: false`
- `contextIsolation: true`
- `sandbox: true`
- Strict whitelisted IPC methods via `window.ashriElectron`.
- Salted SHA-256 user password hashing in SQLite.

## 3. Financial Accounting Formulas

- **Gross Sales** = Sum of invoice `subtotal`
- **Net Sales** = `Gross Sales - Total Discounts - Total Returns`
- **COGS** = Sum of `(quantity - returnedQuantity) * historicalCost`
- **Gross Profit** = `Net Sales - COGS`
- **Net Profit** = `Gross Profit - Operating Expenses`
