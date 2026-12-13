package app.pawnbook.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pawnbook.data.AppSettings
import app.pawnbook.domain.InterestEngine
import app.pawnbook.reminders.Reminders
import app.pawnbook.ui.AppViewModel
import app.pawnbook.ui.components.AppCard
import app.pawnbook.ui.components.Field
import app.pawnbook.ui.components.IconTile
import app.pawnbook.ui.components.NumberField
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(vm: AppViewModel, settings: AppSettings) {
    val context = LocalContext.current
    val pager = rememberPagerState { 4 }
    val scope = rememberCoroutineScope()
    val p = settings.policy
    var name by rememberSaveable { mutableStateOf(settings.lenderName) }
    var threshold by rememberSaveable { mutableStateOf(p.threshold.toString()) }
    var smallRate by rememberSaveable { mutableStateOf(p.smallLoanRate.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }) }
    var largeRate by rememberSaveable { mutableStateOf(p.largeLoanRate.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }) }

    fun policy() = p.copy(
        threshold = threshold.toLongOrNull()?.takeIf { it > 0 } ?: p.threshold,
        smallLoanRate = smallRate.toDoubleOrNull()?.takeIf { it > 0 } ?: p.smallLoanRate,
        largeLoanRate = largeRate.toDoubleOrNull()?.takeIf { it > 0 } ?: p.largeLoanRate,
    )

    fun finish() {
        vm.setLender(name.trim(), settings.lenderPhone)
        vm.savePolicy(policy())
        vm.finishOnboarding()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }
    // Back goes to the previous step instead of leaving the app.
    BackHandler(enabled = pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton({ finish() }) { Text("Skip") }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (page) {
                    0 -> Welcome()
                    1 -> {
                        Hero(Icons.AutoMirrored.Rounded.Send)
                        Title("What's your name?", "It signs the receipts and reminders you send to the people you lend to.")
                        Field(name, { name = it }, "Your name", placeholder = "e.g. Jagan")
                    }
                    2 -> {
                        Hero(Icons.Rounded.Percent)
                        Title("How do you charge interest?", "PawnBook picks the rate from the amount. You can change these later, or set a different rate on any loan.")
                        AppCard {
                            Text("Small loans", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            NumberField(threshold, { threshold = it }, "Below this amount")
                            Spacer(Modifier.height(10.dp))
                            NumberField(smallRate, { smallRate = it }, "₹ per ₹100, per day", decimal = true)
                        }
                        AppCard {
                            Text("Bigger loans", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(10.dp))
                            NumberField(largeRate, { largeRate = it }, "₹ per ₹100, per month", decimal = true)
                            Text(
                                "Part of a month counts as a full month.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        val pol = policy()
                        val small = (pol.threshold / 2).coerceAtLeast(100)
                        val big = maxOf(5000L, pol.threshold)
                        Text(
                            "${small.rupees()} for 10 days → ${InterestEngine.quote(pol, small, 10, todayDay()).interestDue.rupees()} interest\n" +
                                "${big.rupees()} for a month → ${InterestEngine.quote(pol, big, 30, todayDay()).interestDue.rupees()} interest",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp),
                        )
                    }
                    3 -> {
                        Hero(Icons.Rounded.NotificationsActive)
                        Title(
                            "Never miss a due date",
                            "Every morning PawnBook tells you who's due soon or overdue, with a one-tap reminder you can send them on WhatsApp or SMS.",
                        )
                        Feature(Icons.Rounded.Lock, "Private by design", "Your records stay on this phone. No account, no server.")
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(4) { i ->
                val active = pager.currentPage == i
                val w by animateDpAsState(if (active) 22.dp else 8.dp, label = "dot")
                val c by animateColorAsState(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "dotColor")
                Box(Modifier.padding(horizontal = 3.dp).height(8.dp).width(w).clip(CircleShape).background(c))
            }
        }
        Button(
            onClick = {
                val page = pager.currentPage
                if (page < 3) scope.launch { pager.animateScrollToPage(page + 1) }
                else if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else finish()
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).height(54.dp),
        ) {
            Text(
                when (pager.currentPage) { 0 -> "Get started"; 3 -> "Start using PawnBook"; else -> "Continue" },
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Welcome() {
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(150.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(AppTheme.extra.heroTop, MaterialTheme.colorScheme.primary))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Smartphone, null, tint = Color.White, modifier = Modifier.size(70.dp))
            Box(
                Modifier.offset(x = 34.dp, y = 30.dp).size(46.dp).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.CurrencyRupee, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp)) }
        }
    }
    Title("Lend with confidence", "Track every rupee you lend and every device you hold — with the interest worked out for you.")
    Feature(Icons.Rounded.Smartphone, "Loans and the devices you hold", "Who borrowed, how much, the phone you're keeping and its IMEI.")
    Feature(Icons.Rounded.Percent, "Interest, done right", "Per day for small loans, per month for bigger ones. Payments, top-ups and late charges.")
    Feature(Icons.AutoMirrored.Rounded.Send, "Receipts and reminders", "Message borrowers on WhatsApp, SMS or email after every change.")
    Feature(Icons.Rounded.AutoAwesome, "Ask anything", "“Who's overdue?” “How much will Ravi owe on Friday?”")
}

@Composable
private fun Hero(icon: ImageVector) {
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(40.dp))
        }
    }
}

@Composable
private fun Title(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, size = 42.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
