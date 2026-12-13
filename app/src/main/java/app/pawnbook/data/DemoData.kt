package app.pawnbook.data

import app.pawnbook.util.todayDay

/** Sample data for trying the app. Only reachable from Settings in debuggable builds. */
suspend fun Repository.seedDemo() {
    val t = todayDay()

    suspend fun person(
        name: String, phone: String, hostel: String, room: String, branch: String, year: String, section: String, roll: String,
        guardian: String = "", email: String = "", channel: Channel = Channel.WHATSAPP,
    ) = saveBorrower(
        Borrower(
            name = name, phone = phone, hostel = hostel, room = room, branch = branch, year = year,
            section = section, rollNo = roll, guardianName = guardian, guardianPhone = if (guardian.isBlank()) "" else "9${phone.drop(1).reversed()}",
            email = email, preferredChannel = channel,
        ),
    )

    val arjun = person("Arjun Kumar", "9848012345", "Block A", "112", "ECE", "2nd", "B", "21B91A0412", "Suresh Kumar")
    val karthik = person("Karthik Varma", "9912345678", "Block C", "305", "CSE", "3rd", "A", "20B91A0587", "Ramesh Varma", email = "karthik.varma@example.com")
    val mohan = person("Mohan Sai", "9000123456", "Block B", "221", "MECH", "4th", "C", "19B91A0321", channel = Channel.SMS)
    val praveen = person("Praveen Reddy", "8985123456", "Block C", "118", "CSE", "1st", "D", "23B91A0599", "Lakshmi Reddy")
    val ravi = person("Ravi Teja", "9876543210", "Block C", "214", "CSE", "3rd", "A", "20B91A0566")
    val sai = person("Sai Charan", "9701234567", "Block A", "009", "EEE", "2nd", "A", "21B91A0231")

    // 1. Small loan, per day, overdue with late charge.
    createLoan(
        Loan(
            borrowerId = arjun, principal = 500, startDay = t - 12, dueDay = t - 2, interestMode = InterestMode.DAILY_PER_100,
            rate = 1.0, roundUpPeriods = false, penaltyPerDay = 5,
        ),
        Collateral(loanId = 0, category = "Phone", brand = "Apple", model = "iPhone 11", imei = "353034102345678", color = "Black", condition = "Small scratch on back", accessories = "Charger", estimatedValue = 18000, storageLocation = "Almirah, top shelf", accountSignedOut = true, simRemoved = true),
    )

    // 2. Monthly loan, due in 5 days.
    createLoan(
        Loan(
            borrowerId = karthik, principal = 5000, startDay = t - 25, dueDay = t + 5, interestMode = InterestMode.PERIOD_PER_100,
            rate = 10.0, periodDays = 30, roundUpPeriods = true,
        ),
        Collateral(loanId = 0, category = "Phone", brand = "OnePlus", model = "Nord CE 3", imei = "861234050987654", color = "Grey", condition = "Good", accessories = "Box, charger", estimatedValue = 15000, storageLocation = "Locker", accountSignedOut = true),
    )

    // 3. Laptop, 40 days old, partly paid, overdue.
    val macLoan = createLoan(
        Loan(
            borrowerId = mohan, principal = 8000, startDay = t - 40, dueDay = t - 10, interestMode = InterestMode.PERIOD_PER_100,
            rate = 10.0, periodDays = 30, roundUpPeriods = true, penaltyPerDay = 20,
        ),
        Collateral(loanId = 0, category = "Laptop", brand = "Apple", model = "MacBook Air M1", serial = "FVFH12ABQ6L4", color = "Silver", condition = "Dent on corner", accessories = "Charger", estimatedValue = 42000, storageLocation = "Locker"),
    )
    recordPayment(macLoan, 800, t - 28, "Interest for month 1")

    // 4. New loan, comfortable.
    createLoan(
        Loan(borrowerId = praveen, principal = 1500, startDay = t - 3, dueDay = t + 27, interestMode = InterestMode.PERIOD_PER_100, rate = 10.0, periodDays = 30, roundUpPeriods = true),
        Collateral(loanId = 0, category = "Watch", brand = "Samsung", model = "Galaxy Watch 4", color = "Black", estimatedValue = 6000, accessories = "Charging dock"),
    )

    // 5. Flat per-day small loan.
    createLoan(
        Loan(borrowerId = sai, principal = 800, startDay = t - 4, dueDay = t + 10, interestMode = InterestMode.DAILY_FLAT, rate = 5.0, roundUpPeriods = false),
        Collateral(loanId = 0, category = "Earbuds", brand = "Apple", model = "AirPods 2", estimatedValue = 5500),
    )

    // 6. Closed, repaid on time.
    val closed = createLoan(
        Loan(
            borrowerId = ravi, principal = 3000, startDay = t - 60, dueDay = t - 30, interestMode = InterestMode.PERIOD_PER_100,
            rate = 10.0, periodDays = 30, roundUpPeriods = true, status = LoanStatus.CLOSED, closedDay = t - 33,
        ),
        Collateral(loanId = 0, category = "Phone", brand = "Redmi", model = "Note 12", estimatedValue = 11000, accessories = "Charger"),
    )
    recordPayment(closed, 3300, t - 33, "Paid in full")
}
