package app.pawnbook.data

import androidx.room.ColumnInfo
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

enum class EventType {
    PAYMENT, TOPUP, EXTENSION, DEVICE_RETURNED, CLOSED, DEFAULTED, NOTE,
    /** The lender changed the interest owed by hand: [LoanEvent.amount] is added (negative = reduced/waived). */
    INTEREST_ADJUST,
    /** Same for late charges. */
    LATE_ADJUST,
}

/** Ways of reaching a borrower. */
enum class Channel { WHATSAPP, SMS, EMAIL, SHARE }

/** What a message to a borrower is about. */
enum class MessageKind { LOAN_CREATED, PAYMENT, TOPUP, EXTENSION, SETTLED, REMINDER }

enum class MessageStatus {
    /** Automatic SMS waiting for its undo window to pass. */
    QUEUED,
    SENT,
    DELIVERED,
    FAILED,
    CANCELLED,
    /** Handed to WhatsApp / SMS / email app for the lender to send. */
    SHARED,
}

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
    @ColumnInfo(defaultValue = "") val email: String = "",
    /** Whether this person receives receipts and reminders. */
    @ColumnInfo(defaultValue = "1") val notifyUpdates: Boolean = true,
    @ColumnInfo(defaultValue = "WHATSAPP") val preferredChannel: Channel = Channel.WHATSAPP,
) {
    val firstName: String get() = name.trim().substringBefore(' ').ifBlank { name }
}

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
    /** For mid-sentence mentions: "your iPhone 13", or "your phone" when no model was entered. */
    val shortTitle: String get() = model.ifBlank { if (brand.isBlank()) category.lowercase() else title }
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

/** A message to a borrower: automatic SMS, or one the lender sent through WhatsApp/SMS/email. */
@Serializable
@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(Borrower::class, ["id"], ["borrowerId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Loan::class, ["id"], ["loanId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("borrowerId"), Index("loanId")],
)
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val borrowerId: Long,
    val loanId: Long? = null,
    val channel: Channel,
    val kind: MessageKind,
    val body: String,
    val status: MessageStatus,
    /** True when PawnBook sent it by itself (automatic SMS). */
    val automatic: Boolean = false,
    /** Epoch day it was created; stops the same reminder going out twice in a day. */
    val day: Long,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
