package app.pawnbook.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** How interest accrues on a loan. The mode is frozen on the loan when it is created. */
enum class InterestMode {
    /** ₹ [Loan.rate] per ₹100 of principal, per day. */
    DAILY_PER_100,
    /** ₹ [Loan.rate] flat per day, regardless of principal. */
    DAILY_FLAT,
    /** ₹ [Loan.rate] per ₹100 of principal, per [Loan.periodDays] days (e.g. ₹10 per ₹100 / month). */
    PERIOD_PER_100,
    /** A fixed agreed interest amount ([Loan.fixedInterest]) no matter how long it takes. */
    FIXED
}

enum class LoanStatus { ACTIVE, CLOSED, DEFAULTED }

enum class EventType { PAYMENT, TOPUP, EXTENSION, DEVICE_RETURNED, CLOSED, DEFAULTED, NOTE }

@Serializable
@Entity(tableName = "borrowers")
data class Borrower(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val altPhone: String = "",
    val hostel: String = "",
    val room: String = "",
    val branch: String = "",
    val year: String = "",
    val section: String = "",
    val rollNo: String = "",
    val guardianName: String = "",
    val guardianPhone: String = "",
    val notes: String = "",
    /** File name inside the app photo directory. */
    val photo: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "loans",
    foreignKeys = [ForeignKey(Borrower::class, ["id"], ["borrowerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("borrowerId")],
)
data class Loan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val borrowerId: Long,
    /** Whole rupees. */
    val principal: Long,
    /** Epoch day. */
    val startDay: Long,
    val dueDay: Long,
    val interestMode: InterestMode,
    val rate: Double = 0.0,
    val periodDays: Int = 30,
    /** If true, a part-period is charged as a full period (the usual pawn practice). */
    val roundUpPeriods: Boolean = true,
    val fixedInterest: Long = 0,
    /** Extra ₹ charged for every day past the due date. */
    val penaltyPerDay: Long = 0,
    val status: LoanStatus = LoanStatus.ACTIVE,
    val closedDay: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "collaterals",
    foreignKeys = [ForeignKey(Loan::class, ["id"], ["loanId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("loanId")],
)
data class Collateral(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanId: Long,
    val category: String = "Phone",
    val brand: String = "",
    val model: String = "",
    val imei: String = "",
    val serial: String = "",
    val color: String = "",
    val condition: String = "",
    val accessories: String = "",
    val estimatedValue: Long = 0,
    val storageLocation: String = "",
    val accountSignedOut: Boolean = false,
    val simRemoved: Boolean = false,
    /** Newline-separated photo file names. */
    val photos: String = "",
) {
    val photoList: List<String> get() = photos.split('\n').filter { it.isNotBlank() }
    val title: String get() = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { category }
}

@Serializable
@Entity(
    tableName = "loan_events",
    foreignKeys = [ForeignKey(Loan::class, ["id"], ["loanId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("loanId")],
)
data class LoanEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanId: Long,
    val type: EventType,
    val amount: Long = 0,
    val day: Long,
    val note: String = "",
    /** For EXTENSION events: the new due day. */
    val newDueDay: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
