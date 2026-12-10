package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.ActivityLogEntity
import com.example.data.entity.CashMovementEntity
import com.example.data.entity.CashShiftEntity
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.ShiftStatus
import com.example.data.entity.StoreSettingsEntity
import com.example.data.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
    // Expenses
    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesList(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: Long)

    @Query("DELETE FROM expenses WHERE isDemo = 1")
    suspend fun deleteDemoExpenses()

    @Query("DELETE FROM expenses")
    suspend fun clearAllExpenses()

    // Cash Shifts
    @Query("SELECT * FROM cash_shifts ORDER BY openedAt DESC")
    fun observeCashShifts(): Flow<List<CashShiftEntity>>

    @Query("SELECT * FROM cash_shifts")
    suspend fun getAllCashShiftsList(): List<CashShiftEntity>

    @Query("SELECT * FROM cash_shifts WHERE status = :status ORDER BY openedAt DESC LIMIT 1")
    suspend fun getOpenShift(status: ShiftStatus = ShiftStatus.OPEN): CashShiftEntity?

    @Query("SELECT * FROM cash_shifts WHERE status = :status ORDER BY openedAt DESC LIMIT 1")
    fun observeOpenShift(status: ShiftStatus = ShiftStatus.OPEN): Flow<CashShiftEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashShift(shift: CashShiftEntity): Long

    @Update
    suspend fun updateCashShift(shift: CashShiftEntity)

    @Query("SELECT * FROM cash_movements ORDER BY createdAt DESC")
    fun observeCashMovements(): Flow<List<CashMovementEntity>>

    @Query("SELECT * FROM cash_movements")
    suspend fun getAllCashMovementsList(): List<CashMovementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashMovement(movement: CashMovementEntity): Long

    @Query("DELETE FROM cash_movements WHERE shiftId IN (SELECT id FROM cash_shifts WHERE isDemo = 1)")
    suspend fun deleteDemoCashMovements()

    @Query("DELETE FROM cash_shifts WHERE isDemo = 1")
    suspend fun deleteDemoCashShifts()

    @Query("DELETE FROM cash_movements")
    suspend fun clearAllCashMovements()

    @Query("DELETE FROM cash_shifts")
    suspend fun clearAllCashShifts()

    // Users & Activity Logs
    @Query("SELECT * FROM users ORDER BY id ASC")
    fun observeUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users")
    suspend fun getAllUsersList(): List<UserEntity>

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: Long): UserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity): Long

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND isActive = 1")
    suspend fun countActiveAdmins(): Int

    @Query("DELETE FROM users WHERE id = :id")
    suspend fun deleteUserById(id: Long)

    @Query("DELETE FROM users")
    suspend fun clearAllUsers()

    @Query("SELECT * FROM activity_logs ORDER BY createdAt DESC LIMIT 200")
    fun observeActivityLogs(): Flow<List<ActivityLogEntity>>

    @Insert
    suspend fun insertActivityLog(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs")
    suspend fun clearAllActivityLogs()

    // Settings
    @Query("SELECT * FROM store_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<StoreSettingsEntity?>

    @Query("SELECT * FROM store_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): StoreSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: StoreSettingsEntity)
}
