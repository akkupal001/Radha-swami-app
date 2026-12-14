package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.ui.theme.LocalLedgerColors
import com.example.util.*

@Composable
fun StickyNotesDialog(
    notes: List<StickyNoteEntity>,
    products: List<ProductEntity>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSaveNote: (
        id: Long,
        title: String,
        customerName: String,
        customerPhone: String,
        itemsText: String,
        expectedTime: String,
        color: StickyColor,
        status: StickyStatus,
        pinned: Boolean
    ) -> Unit,
    onCycleStatus: (StickyNoteEntity) -> Unit,
    onDeleteNote: (StickyNoteEntity) -> Unit,
    onConvertToBill: (StickyNoteEntity) -> Unit
) {
    val context = LocalContext.current
    val copy = AppCopy(isHindi)
    val ledgerColors = LocalLedgerColors.current

    var showEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<StickyNoteEntity?>(null) }

    val sortedNotes = remember(notes) {
        notes.sortedWith(compareByDescending<StickyNoteEntity> { it.pinned }.thenByDescending { it.updatedAt })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.StickyNote2, contentDescription = null, tint = ledgerColors.saffron)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = copy.stickyNotesTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${StoreInfo.NAME_EN} • Prop: ${StoreInfo.OWNER_EN}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Sticky Notes")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            editingNote = null
                            showEditor = true
                        },
                        modifier = Modifier.testTag("add_sticky_note_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(copy.addStickyNote)
                    }
                }

                if (sortedNotes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.NoteAdd,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No customer order notes yet. Tap + New Order Note!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        items(sortedNotes, key = { it.id }) { note ->
                            val bgColor = when (note.priorityColor) {
                                StickyColor.MINT.name -> ledgerColors.stickyMint
                                StickyColor.SKY.name -> ledgerColors.stickySky
                                StickyColor.ROSE.name -> ledgerColors.stickyRose
                                else -> ledgerColors.stickyAmber
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = bgColor),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            if (note.pinned) {
                                                Icon(
                                                    Icons.Default.PushPin,
                                                    contentDescription = "Pinned",
                                                    tint = ledgerColors.saffron,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = note.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        AssistChip(
                                            onClick = { onCycleStatus(note) },
                                            label = {
                                                Text(note.status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    when (note.status) {
                                                        StickyStatus.SENT.name -> Icons.Default.DoneAll
                                                        StickyStatus.PACKED.name -> Icons.Default.Inventory
                                                        else -> Icons.Default.Schedule
                                                    },
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        )
                                    }

                                    if (note.customerName.isNotBlank() || note.customerPhone.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Customer: ${note.customerName.ifBlank { "Walk-in" }} ${if (note.customerPhone.isNotBlank()) "• ${note.customerPhone}" else ""}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (note.expectedTime.isNotBlank()) {
                                        Text(
                                            text = "Pickup / Delivery: ${note.expectedTime}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(Modifier.height(6.dp))
                                    Text(text = note.itemsText, style = MaterialTheme.typography.bodyMedium)

                                    Spacer(Modifier.height(10.dp))
                                    // WhatsApp, SMS, Convert to Bill Row
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                val msg = buildOrderShareMessage(note)
                                                if (note.customerPhone.isNotBlank()) {
                                                    PdfReportHelper.openWhatsAppDirect(context, note.customerPhone, msg)
                                                } else {
                                                    PdfReportHelper.shareTextOnWhatsApp(context, null, msg)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("sticky_whatsapp_${note.id}")
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("WhatsApp", style = MaterialTheme.typography.labelSmall)
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                val msg = buildOrderShareMessage(note)
                                                PdfReportHelper.sendSms(context, note.customerPhone, msg)
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("sticky_sms_${note.id}")
                                        ) {
                                            Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("SMS", style = MaterialTheme.typography.labelSmall)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onConvertToBill(note)
                                                onDismiss()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("sticky_to_bill_${note.id}")
                                        ) {
                                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Make Bill", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }

                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${note.updatedBy} • ${formatDateTime(note.updatedAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                editingNote = note
                                                showEditor = true
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Note", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { onDeleteNote(note) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Note", tint = ledgerColors.udhar, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        StickyNoteEditorDialog(
            initial = editingNote,
            products = products,
            isHindi = isHindi,
            onDismiss = { showEditor = false },
            onSave = { title, custName, custPhone, itemsText, expTime, color, status, pinned ->
                onSaveNote(editingNote?.id ?: 0L, title, custName, custPhone, itemsText, expTime, color, status, pinned)
                showEditor = false
            }
        )
    }
}

@Composable
private fun StickyNoteEditorDialog(
    initial: StickyNoteEntity?,
    products: List<ProductEntity>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, StickyColor, StickyStatus, Boolean) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "Customer Order") }
    var customerName by remember { mutableStateOf(initial?.customerName ?: "") }
    var customerPhone by remember { mutableStateOf(initial?.customerPhone ?: "") }
    var expectedTime by remember { mutableStateOf(initial?.expectedTime ?: "") }
    var itemsText by remember { mutableStateOf(initial?.itemsText ?: "") }
    var pinned by remember { mutableStateOf(initial?.pinned ?: true) }
    var color by remember {
        mutableStateOf(StickyColor.entries.firstOrNull { it.name == initial?.priorityColor } ?: StickyColor.AMBER)
    }
    var status by remember {
        mutableStateOf(StickyStatus.entries.firstOrNull { it.name == initial?.status } ?: StickyStatus.PENDING)
    }
    var showVoiceForItems by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Order Sticky Note" else "Edit Order Note") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Note Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { customerName = it },
                            label = { Text("Customer Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customerPhone,
                            onValueChange = { customerPhone = it },
                            label = { Text("Mobile (10-digit)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = expectedTime,
                        onValueChange = { expectedTime = it },
                        label = { Text("Expected Pickup / Delivery Time") },
                        placeholder = { Text("e.g., Today 6:30 PM") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = itemsText,
                        onValueChange = { itemsText = it },
                        label = { Text("Order Items & Quantities") },
                        trailingIcon = {
                            IconButton(onClick = { showVoiceForItems = true }) {
                                Icon(Icons.Default.Mic, contentDescription = "Voice Dictate Order Items", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Text("Quick Add from Stock:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        products.take(8).forEach { prod ->
                            SuggestionChip(
                                onClick = {
                                    val line = "• ${prod.name} x 1 ${prod.unit}"
                                    itemsText = if (itemsText.isBlank()) line else "$itemsText\n$line"
                                },
                                label = { Text("+ ${prod.name.take(16)}", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pin to Top", style = MaterialTheme.typography.labelMedium)
                        Switch(checked = pinned, onCheckedChange = { pinned = it })
                    }
                }
                item {
                    Text("Color & Status", style = MaterialTheme.typography.labelSmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StickyColor.entries.forEach { c ->
                            FilterChip(selected = color == c, onClick = { color = c }, label = { Text(c.name) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StickyStatus.entries.forEach { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.name) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(title, customerName, customerPhone, itemsText, expectedTime, color, status, pinned)
            }) { Text("Save Note") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showVoiceForItems) {
        VoiceInputDialog(
            title = "Dictate Order Items",
            hintExample = "2 kg Sugar, 1 litre Fortune Oil, 5 packet Parle G",
            initialHindi = isHindi,
            quickSuggestions = listOf("2 kg Sugar, 1 litre Fortune Oil", "दो किलो आटा और एक पैकेट नमक"),
            onResult = { spoken ->
                val parsed = VoiceAssistantParser.parseBillingItems(spoken, products)
                val formatted = if (parsed.isNotEmpty()) {
                    parsed.joinToString("\n") { "• ${it.spokenName} x ${formatQty(it.quantity)} ${it.unit}" }
                } else "• $spoken"
                itemsText = if (itemsText.isBlank()) formatted else "$itemsText\n$formatted"
                showVoiceForItems = false
            },
            onDismiss = { showVoiceForItems = false }
        )
    }
}

private fun buildOrderShareMessage(note: StickyNoteEntity): String {
    return buildString {
        appendLine("*${StoreInfo.NAME_EN}*")
        appendLine("Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}")
        appendLine("Address: ${StoreInfo.ADDRESS_EN}")
        appendLine("--------------------------------")
        appendLine("*Order Note: ${note.title}* (${note.status})")
        if (note.customerName.isNotBlank()) appendLine("Customer: ${note.customerName}")
        if (note.expectedTime.isNotBlank()) appendLine("Expected Time: ${note.expectedTime}")
        appendLine("Items:")
        appendLine(note.itemsText)
        appendLine("--------------------------------")
        appendLine("For changes call/WhatsApp: ${StoreInfo.PHONE}")
    }
}
