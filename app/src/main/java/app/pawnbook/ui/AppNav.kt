package app.pawnbook.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.pawnbook.data.AppSettings
import app.pawnbook.ui.screens.BorrowerDetailScreen
import app.pawnbook.ui.screens.BorrowerFormScreen
import app.pawnbook.ui.screens.DashboardScreen
import app.pawnbook.ui.screens.LoanDetailScreen
import app.pawnbook.ui.screens.LoansScreen
import app.pawnbook.ui.screens.NewLoanScreen
import app.pawnbook.ui.screens.PeopleScreen
import app.pawnbook.ui.screens.SettingsScreen
import androidx.compose.runtime.collectAsState

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Rounded.Dashboard),
    Tab("loans", "Loans", Icons.Rounded.ReceiptLong),
    Tab("people", "People", Icons.Rounded.Groups),
    Tab("settings", "Settings", Icons.Rounded.Settings),
)

@Composable
fun AppRoot(vm: AppViewModel, settings: AppSettings, canAuthenticate: Boolean, openLoanId: Long?, onOpenLoanHandled: () -> Unit) {
    val nav = rememberNavController()
    val loans by vm.loans.collectAsState()
    val borrowers by vm.borrowers.collectAsState()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    LaunchedEffect(openLoanId) {
        if (openLoanId != null) { nav.navigate("loan/$openLoanId"); onOpenLoanHandled() }
    }

    val onTab = route in tabs.map { it.route }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (onTab) NavigationBar {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = {
                            nav.navigate(t.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "home", "loans" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("newloan?borrowerId=0") },
                    icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("New loan") },
                )
                "people" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("borrowerForm/0?thenLoan=false") },
                    icon = { Icon(Icons.Rounded.PersonAdd, null) }, text = { Text("Add borrower") },
                )
            }
        },
    ) { pad ->
        NavHost(
            nav, startDestination = "home", modifier = Modifier.padding(bottom = if (onTab) pad.calculateBottomPadding() else 0.dp),
            enterTransition = { slideIn() }, exitTransition = { fadeOut(tween(150)) },
            popEnterTransition = { fadeIn(tween(150)) }, popExitTransition = { slideOut() },
        ) {
            composable("home") {
                androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) { DashboardScreen(
                    loans, settings.lenderName, onOpenLoan = { nav.navigate("loan/$it") },
                    onNewLoan = { nav.navigate("newloan?borrowerId=0") },
                    onSeeAll = { nav.navigate("loans") { launchSingleTop = true } },
                ) }
            }
            composable("loans") { androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) { LoansScreen(loans) { nav.navigate("loan/$it") } } }
            composable("people") { androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) { PeopleScreen(borrowers, loans) { nav.navigate("borrower/$it") } } }
            composable("settings") { androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) { SettingsScreen(settings, vm, canAuthenticate) } }

            composable("loan/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
                val id = e.arguments!!.getLong("id")
                LoanDetailScreen(
                    view = loans?.firstOrNull { it.loan.id == id }, vm = vm, lenderName = settings.lenderName,
                    onBack = { nav.popBackStack() }, onOpenBorrower = { nav.navigate("borrower/$it") },
                )
            }
            composable(
                "newloan?borrowerId={borrowerId}",
                listOf(navArgument("borrowerId") { type = NavType.LongType; defaultValue = 0L }),
            ) { e ->
                NewLoanScreen(
                    vm, borrowers, settings.policy, e.arguments?.getLong("borrowerId") ?: 0L,
                    onBack = { nav.popBackStack() },
                    onAddBorrower = { nav.navigate("borrowerForm/0?thenLoan=true") },
                    onCreated = { id -> nav.navigate("loan/$id") { popUpTo("newloan?borrowerId={borrowerId}") { inclusive = true } } },
                )
            }
            composable("borrower/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
                val id = e.arguments!!.getLong("id")
                BorrowerDetailScreen(
                    borrower = borrowers.firstOrNull { it.id == id }, loans = loans.orEmpty().filter { it.borrower.id == id }, vm = vm,
                    onBack = { nav.popBackStack() }, onEdit = { nav.navigate("borrowerForm/$id?thenLoan=false") },
                    onOpenLoan = { nav.navigate("loan/$it") }, onNewLoan = { nav.navigate("newloan?borrowerId=$id") },
                )
            }
            composable(
                "borrowerForm/{id}?thenLoan={thenLoan}",
                listOf(navArgument("id") { type = NavType.LongType }, navArgument("thenLoan") { type = NavType.BoolType; defaultValue = false }),
            ) { e ->
                val id = e.arguments!!.getLong("id")
                val thenLoan = e.arguments!!.getBoolean("thenLoan")
                BorrowerFormScreen(
                    existing = borrowers.firstOrNull { it.id == id }, vm = vm, onBack = { nav.popBackStack() },
                    onSaved = { savedId ->
                        if (thenLoan) nav.navigate("newloan?borrowerId=$savedId") { popUpTo("borrowerForm/{id}?thenLoan={thenLoan}") { inclusive = true }; popUpTo("newloan?borrowerId={borrowerId}") { inclusive = true } }
                        else nav.popBackStack()
                    },
                )
            }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideIn() =
    slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideOut() =
    slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(200))
