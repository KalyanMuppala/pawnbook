package app.pawnbook.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import app.pawnbook.ai.AskViewModel
import app.pawnbook.data.AppSettings
import app.pawnbook.data.MessageKind
import app.pawnbook.ui.screens.AboutScreen
import app.pawnbook.ui.screens.AiSettingsScreen
import app.pawnbook.ui.screens.AskScreen
import app.pawnbook.ui.screens.BorrowerDetailScreen
import app.pawnbook.ui.screens.BorrowerFormScreen
import app.pawnbook.ui.screens.HomeScreen
import app.pawnbook.ui.screens.InterestRulesScreen
import app.pawnbook.ui.screens.LoanDetailScreen
import app.pawnbook.ui.screens.LoansScreen
import app.pawnbook.ui.screens.MessagesSettingsScreen
import app.pawnbook.ui.screens.NewLoanScreen
import app.pawnbook.ui.screens.PeopleScreen
import app.pawnbook.ui.screens.SettingsScreen
import app.pawnbook.util.todayDay
import kotlinx.coroutines.launch

private data class Tab(val pattern: String, val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "home", "Home", Icons.Rounded.Home),
    Tab("loans?filter={filter}", "loans", "Loans", Icons.Rounded.ReceiptLong),
    Tab("ask", "ask", "Ask", Icons.Rounded.AutoAwesome),
    Tab("people", "people", "People", Icons.Rounded.Groups),
)

private fun NavHostController.toTab(route: String, restore: Boolean = true) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = restore
}

@Composable
fun AppRoot(
    vm: AppViewModel, ask: AskViewModel, updates: app.pawnbook.update.UpdateViewModel, settings: AppSettings, canAuthenticate: Boolean,
    openLoanId: Long?, onOpenLoanHandled: () -> Unit,
) {
    val nav = rememberNavController()
    val loans by vm.loans.collectAsState()
    val borrowers by vm.borrowers.collectAsState()
    val messages by vm.messages.collectAsState()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var notify by remember { mutableStateOf<NotifyRequest?>(null) }
    val celebrations = remember { mutableStateListOf<app.pawnbook.ui.components.Celebration>() }

    LaunchedEffect(openLoanId) {
        if (openLoanId != null) { nav.navigate("loan/$openLoanId"); onOpenLoanHandled() }
    }
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Snack -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(e.text)
                }
                is UiEvent.SmsQueued -> scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(e.text, actionLabel = "Don't send", duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) vm.cancelSms(e.messageId)
                }
                is UiEvent.Offer -> notify = e.request
                is UiEvent.Celebrate -> celebrations += e.c
            }
        }
    }

    val remind: (Long) -> Unit = { id ->
        val name = loans?.firstOrNull { it.loan.id == id }?.borrower?.firstName.orEmpty()
        notify = NotifyRequest(MessageKind.REMINDER, id, 0, todayDay(), "Remind $name")
    }
    val onTab = tabs.any { it.pattern == route }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(snackbar) { data -> Snackbar(data, shape = RoundedCornerShape(14.dp), actionColor = MaterialTheme.colorScheme.inversePrimary) }
        },
        bottomBar = {
            if (onTab) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.pattern,
                        onClick = { nav.toTab(t.route) },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "home", "loans?filter={filter}" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("newloan?borrowerId=0") }, shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("New loan") },
                )
                "people" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("borrowerForm/0?thenLoan=false") }, shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.PersonAdd, null) }, text = { Text("Add person") },
                )
            }
        },
    ) { pad ->
        val bottom = PaddingValues(bottom = if (onTab) pad.calculateBottomPadding() else 0.dp)
        NavHost(
            nav, startDestination = "home",
            modifier = Modifier.padding(bottom).consumeWindowInsets(bottom),
            enterTransition = { slideIn() }, exitTransition = { fadeOut(tween(150)) },
            popEnterTransition = { fadeIn(tween(150)) }, popExitTransition = { slideOut() },
        ) {
            composable("home", enterTransition = { fadeIn(tween(200)) }) {
                Box(Modifier.statusBarsPadding()) {
                    HomeScreen(
                        loans, settings.lenderName,
                        onOpenLoan = { nav.navigate("loan/$it") },
                        onNewLoan = { nav.navigate("newloan?borrowerId=0") },
                        onSeeLoans = { f -> nav.toTab("loans?filter=$f", restore = false) },
                        onAsk = { nav.toTab("ask") },
                        onSettings = { nav.navigate("settings") },
                        onRemind = remind,
                        onImport = { nav.navigate("import") },
                    )
                }
            }
            composable(
                "loans?filter={filter}", listOf(navArgument("filter") { type = NavType.StringType; nullable = true; defaultValue = null }),
                enterTransition = { fadeIn(tween(200)) },
            ) { e ->
                Box(Modifier.statusBarsPadding()) {
                    LoansScreen(loans, e.arguments?.getString("filter"), onOpenLoan = { nav.navigate("loan/$it") }, onRemind = remind, onNewLoan = { nav.navigate("newloan?borrowerId=0") })
                }
            }
            composable("ask", enterTransition = { fadeIn(tween(200)) }) {
                Box(Modifier.statusBarsPadding()) {
                    AskScreen(
                        ask, settings.ai, loans,
                        onOpenLoan = { nav.navigate("loan/$it") }, onOpenBorrower = { nav.navigate("borrower/$it") },
                        onSetup = { nav.navigate("settings/ai") },
                    )
                }
            }
            composable("people", enterTransition = { fadeIn(tween(200)) }) {
                Box(Modifier.statusBarsPadding()) {
                    PeopleScreen(borrowers, loans, onOpen = { nav.navigate("borrower/$it") }, onAdd = { nav.navigate("borrowerForm/0?thenLoan=false") })
                }
            }

            composable("settings") {
                SettingsScreen(settings, vm, canAuthenticate, loans.orEmpty(), onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) }, onCheckUpdates = { updates.check() })
            }
            composable("settings/interest") { InterestRulesScreen(settings, vm, onBack = { nav.popBackStack() }) }
            composable("settings/messages") { MessagesSettingsScreen(settings, messages, borrowers, vm, onBack = { nav.popBackStack() }) }
            composable("settings/ai") { AiSettingsScreen(settings, vm, onBack = { nav.popBackStack() }) }
            composable("settings/about") { AboutScreen(onBack = { nav.popBackStack() }) }
            composable("import") {
                val importVm: app.pawnbook.importer.ImportViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                app.pawnbook.importer.ImportScreen(
                    importVm, settings.ai.ready, onBack = { nav.popBackStack() },
                    onFinished = { nav.toTab("loans?filter=ALL", restore = false) }, onRestore = { nav.navigate("settings") },
                )
            }

            composable("loan/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
                val id = e.arguments!!.getLong("id")
                LoanDetailScreen(
                    view = loans?.firstOrNull { it.loan.id == id }, vm = vm, lenderName = settings.lenderName,
                    onBack = { nav.popBackStack() }, onOpenBorrower = { nav.navigate("borrower/$it") },
                    onMessage = { notify = it },
                )
            }
            composable(
                "newloan?borrowerId={borrowerId}",
                listOf(navArgument("borrowerId") { type = NavType.LongType; defaultValue = 0L }),
            ) { e ->
                NewLoanScreen(
                    vm, borrowers, settings.policy, e.arguments?.getLong("borrowerId") ?: 0L,
                    onBack = { nav.popBackStack() },
                    onAddBorrower = { pick -> nav.navigate("borrowerForm/0?thenLoan=true&pick=$pick") },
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
                "borrowerForm/{id}?thenLoan={thenLoan}&pick={pick}",
                listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("thenLoan") { type = NavType.BoolType; defaultValue = false },
                    navArgument("pick") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { e ->
                val id = e.arguments!!.getLong("id")
                val thenLoan = e.arguments!!.getBoolean("thenLoan")
                BorrowerFormScreen(
                    existing = borrowers.firstOrNull { it.id == id }, vm = vm, onBack = { nav.popBackStack() },
                    pickContactFirst = e.arguments!!.getBoolean("pick"),
                    onSaved = { savedId ->
                        if (thenLoan) nav.navigate("newloan?borrowerId=$savedId") {
                            popUpTo("borrowerForm/{id}?thenLoan={thenLoan}&pick={pick}") { inclusive = true }
                            popUpTo("newloan?borrowerId={borrowerId}") { inclusive = true }
                        } else nav.popBackStack()
                    },
                )
            }
        }
    }

    notify?.let { r ->
        NotifySheet(r, loans?.firstOrNull { it.loan.id == r.loanId }, settings.lenderName, vm) { notify = null }
    }
    app.pawnbook.ui.components.CelebrationOverlay(celebrations.firstOrNull()) { if (celebrations.isNotEmpty()) celebrations.removeAt(0) }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideIn() =
    slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideOut() =
    slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(200))
