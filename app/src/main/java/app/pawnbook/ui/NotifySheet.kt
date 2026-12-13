package app.pawnbook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.pawnbook.data.Channel
import app.pawnbook.data.LoanView
import app.pawnbook.data.MessageKind
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.notify.ComposedMessage
import app.pawnbook.notify.MessageComposer
import app.pawnbook.notify.Messenger
import app.pawnbook.notify.Tone
import app.pawnbook.notify.hasValidPhone
import app.pawnbook.ui.components.IconTile
import app.pawnbook.ui.theme.AppTheme
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees

/** "Let Ravi know": a ready-made message for the change that was just made, sent through the lender's own apps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotifySheet(request: NotifyRequest, view: LoanView?, lender: String, vm: AppViewModel, onDismiss: () -> Unit) {
    if (view == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val b = view.borrower
    val kind = request.kind
    val isReminder = kind == MessageKind.REMINDER
    var tone by remember { mutableStateOf(MessageComposer.defaultTone(view)) }
    fun composed(channel: Channel, t: Tone): ComposedMessage =
        MessageComposer.compose(kind, view, lender, channel, request.amount, request.eventDay, t)
    var text by remember(tone) { mutableStateOf(composed(Channel.WHATSAPP, tone).body) }
    val original = remember(tone) { composed(Channel.WHATSAPP, tone).body }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun send(channel: Channel) {
        val base = composed(channel, tone)
        // Untouched text: use the version written for that channel (shorter, no emoji for SMS).
        val msg = if (text == original) base else base.copy(body = text)
        vm.handOff(channel, b, view.loan.id, kind, msg)
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isReminder) IconTile(Icons.Rounded.NotificationsActive, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                else IconTile(Icons.Rounded.CheckCircle, AppTheme.extra.success, AppTheme.extra.successContainer)
                Column(Modifier.weight(1f)) {
                    Text(if (isReminder) request.headline else request.headline, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (isReminder) "${view.summary.totalDue.rupees()} due · ${relativeDue(view.summary.daysToDue)}"
                        else "Let ${b.firstName} know? The message is ready.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isReminder && view.summary.status == DisplayStatus.OVERDUE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tone.entries.forEach { t -> FilterChip(tone == t, { tone = t }, label = { Text(t.label) }) }
                }
            }

            OutlinedTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 10,
                textStyle = MaterialTheme.typography.bodyMedium, shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedBorderColor = Color.Transparent,
                ),
            )

            val phoneOk = hasValidPhone(b.phone)
            val emailOk = b.email.contains('@')
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ChannelButton(Icons.Rounded.Chat, "WhatsApp", AppTheme.extra.whatsapp, phoneOk, b.preferredChannel == Channel.WHATSAPP) { send(Channel.WHATSAPP) }
                ChannelButton(Icons.Rounded.Sms, "SMS", MaterialTheme.colorScheme.primary, phoneOk, b.preferredChannel == Channel.SMS) { send(Channel.SMS) }
                ChannelButton(Icons.Rounded.Email, if (emailOk) "Email" else "No email", MaterialTheme.colorScheme.secondary, emailOk, b.preferredChannel == Channel.EMAIL) { send(Channel.EMAIL) }
                ChannelButton(Icons.Rounded.IosShare, "More", MaterialTheme.colorScheme.onSurfaceVariant, true, false) { send(Channel.SHARE) }
            }
            if (!phoneOk) Text("Add a valid phone number for ${b.firstName} to use WhatsApp and SMS.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            if (Messenger.autoSmsAvailable && !isReminder) {
                Text(
                    "Tip: PawnBook can text these updates automatically — Settings → Messages to borrowers.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onDismiss, Modifier.fillMaxWidth()) { Text("Not now") }
        }
    }
}

@Composable
private fun ChannelButton(icon: ImageVector, label: String, color: Color, enabled: Boolean, preferred: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(56.dp).background(if (preferred) color else color.copy(alpha = 0.13f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (preferred) Color.White else color) }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
