package com.jasonmraz5.expensetracker.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transactions")
data class TransactionEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val amount: Double, val type: String, val category: String, val note: String = "", val date: Long = System.currentTimeMillis())

@Entity(tableName = "budgets", primaryKeys = ["category", "monthKey"])
data class BudgetEntity(val category: String, val monthKey: String, val amount: Double)

@Entity(tableName = "categories", primaryKeys = ["name", "type"])
data class CategoryEntity(val name: String, val type: String)

@Dao interface FinanceDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC") fun observeTransactions(): Flow<List<TransactionEntity>>
    @Insert suspend fun insertTransaction(item: TransactionEntity)
    @Update suspend fun updateTransaction(item: TransactionEntity)
    @Delete suspend fun deleteTransaction(item: TransactionEntity)
    @Query("SELECT * FROM budgets WHERE monthKey = :month") fun observeBudgets(month: String): Flow<List<BudgetEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveBudget(item: BudgetEntity)
    @Delete suspend fun deleteBudget(item: BudgetEntity)
    @Query("SELECT * FROM budgets") suspend fun getAllBudgets(): List<BudgetEntity>
    @Query("SELECT * FROM categories ORDER BY name") fun observeCategories(): Flow<List<CategoryEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addCategory(item: CategoryEntity)
    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTransactions(items: List<TransactionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBudgets(items: List<BudgetEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertCategories(items: List<CategoryEntity>)
    @Transaction
    suspend fun restoreBackup(transactions: List<TransactionEntity>, budgets: List<BudgetEntity>, categories: List<CategoryEntity>) {
        clearTransactions()
        clearBudgets()
        clearCategories()
        if (transactions.isNotEmpty()) insertTransactions(transactions)
        if (budgets.isNotEmpty()) insertBudgets(budgets)
        if (categories.isNotEmpty()) insertCategories(categories)
    }
}

@Database(entities = [TransactionEntity::class, BudgetEntity::class, CategoryEntity::class], version = 1, exportSchema = false)
abstract class FinanceDatabase : RoomDatabase() { abstract fun financeDao(): FinanceDao
    companion object { @Volatile private var INSTANCE: FinanceDatabase? = null
        fun get(context: Context): FinanceDatabase = INSTANCE ?: synchronized(this) { INSTANCE ?: Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, "perawise.db").build().also { INSTANCE = it } }
    }
}
