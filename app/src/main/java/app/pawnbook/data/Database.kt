package app.pawnbook.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BorrowerDao {
    @Query("SELECT * FROM borrowers ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Borrower>>

    @Query("SELECT * FROM borrowers") suspend fun all(): List<Borrower>
    @Query("SELECT * FROM borrowers WHERE id = :id") suspend fun get(id: Long): Borrower?
    @Query("SELECT COUNT(*) FROM borrowers") suspend fun count(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(b: Borrower): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(list: List<Borrower>)
    @Update suspend fun update(b: Borrower)
    @Delete suspend fun delete(b: Borrower)
    @Query("DELETE FROM borrowers") suspend fun clear()
}

@Dao
interface LoanDao {
    @Query("SELECT * FROM loans ORDER BY dueDay") fun observeAll(): Flow<List<Loan>>
    @Query("SELECT * FROM loans") suspend fun all(): List<Loan>
    @Query("SELECT * FROM loans WHERE id = :id") suspend fun get(id: Long): Loan?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(l: Loan): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(list: List<Loan>)
    @Update suspend fun update(l: Loan)
    @Delete suspend fun delete(l: Loan)
    @Query("DELETE FROM loans") suspend fun clear()
}

@Dao
interface CollateralDao {
    @Query("SELECT * FROM collaterals") fun observeAll(): Flow<List<Collateral>>
    @Query("SELECT * FROM collaterals") suspend fun all(): List<Collateral>
    @Query("SELECT * FROM collaterals WHERE loanId = :loanId LIMIT 1") suspend fun forLoan(loanId: Long): Collateral?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(c: Collateral): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(list: List<Collateral>)
    @Update suspend fun update(c: Collateral)
    @Query("DELETE FROM collaterals") suspend fun clear()
}

@Dao
interface EventDao {
    @Query("SELECT * FROM loan_events ORDER BY day, id") fun observeAll(): Flow<List<LoanEvent>>
    @Query("SELECT * FROM loan_events") suspend fun all(): List<LoanEvent>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(e: LoanEvent): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(list: List<LoanEvent>)
    @Delete suspend fun delete(e: LoanEvent)
    @Query("DELETE FROM loan_events") suspend fun clear()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY createdAt DESC") fun observeAll(): Flow<List<Message>>
    @Query("SELECT * FROM messages") suspend fun all(): List<Message>
    @Query("SELECT * FROM messages WHERE id = :id") suspend fun get(id: Long): Message?
    @Insert suspend fun insert(m: Message): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(list: List<Message>)

    /** Returns 1 if the message was still waiting and is now cancelled. */
    @Query("UPDATE messages SET status = 'CANCELLED' WHERE id = :id AND status = 'QUEUED'")
    suspend fun cancelIfQueued(id: Long): Int

    /** Atomically takes a queued SMS for sending, so a late "Don't send" can't race with it. */
    @Query("UPDATE messages SET status = 'SENT' WHERE id = :id AND status = 'QUEUED'")
    suspend fun claimForSending(id: Long): Int

    @Query("UPDATE messages SET status = 'FAILED', error = :error WHERE id = :id AND status != 'CANCELLED'")
    suspend fun markFailed(id: Long, error: String)

    @Query("UPDATE messages SET status = 'DELIVERED' WHERE id = :id AND status = 'SENT'")
    suspend fun markDelivered(id: Long)

    @Query("SELECT COUNT(*) FROM messages WHERE loanId = :loanId AND kind = :kind AND day = :day AND status != 'CANCELLED'")
    suspend fun countOn(loanId: Long, kind: String, day: Long): Int

    @Query("DELETE FROM messages") suspend fun clear()
}

@Database(
    entities = [Borrower::class, Loan::class, Collateral::class, LoanEvent::class, Message::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun borrowers(): BorrowerDao
    abstract fun loans(): LoanDao
    abstract fun collaterals(): CollateralDao
    abstract fun events(): EventDao
    abstract fun messages(): MessageDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "pawnbook.db").build()
    }
}
