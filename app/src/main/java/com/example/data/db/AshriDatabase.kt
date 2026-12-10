package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.data.dao.CatalogDao
import com.example.data.dao.FinanceDao
import com.example.data.dao.TradeDao
import com.example.data.entity.ActivityLogEntity
import com.example.data.entity.AshriTypeConverters
import com.example.data.entity.CashMovementEntity
import com.example.data.entity.CashShiftEntity
import com.example.data.entity.CategoryEntity
import com.example.data.entity.CustomerEntity
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.ProductEntity
import com.example.data.entity.PurchaseInvoiceEntity
import com.example.data.entity.PurchaseItemEntity
import com.example.data.entity.ReturnItemEntity
import com.example.data.entity.ReturnRecordEntity
import com.example.data.entity.SaleInvoiceEntity
import com.example.data.entity.SaleItemEntity
import com.example.data.entity.StockMovementEntity
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.SupplierEntity
import com.example.data.entity.UserEntity

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        ProductEntity::class,
        SupplierEntity::class,
        CustomerEntity::class,
        SaleInvoiceEntity::class,
        SaleItemEntity::class,
        PurchaseInvoiceEntity::class,
        PurchaseItemEntity::class,
        StockMovementEntity::class,
        ReturnRecordEntity::class,
        ReturnItemEntity::class,
        ExpenseEntity::class,
        CashShiftEntity::class,
        CashMovementEntity::class,
        UserEntity::class,
        ActivityLogEntity::class,
        StoreSettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(AshriTypeConverters::class)
abstract class AshriDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
    abstract fun tradeDao(): TradeDao
    abstract fun financeDao(): FinanceDao

    companion object {
        @Volatile
        private var INSTANCE: AshriDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN employeeTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN department TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN hireDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN salary REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE users ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN tokenVersion INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE users ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE store_settings ADD COLUMN rolePermissionsJson TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AshriDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AshriDatabase::class.java,
                    "ashri.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}
