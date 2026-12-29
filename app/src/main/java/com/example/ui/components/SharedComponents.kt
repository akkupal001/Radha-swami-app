package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.*
import com.example.data.remote.CloudSyncStatus
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.*

@Composable
fun StoreTopBar(
    isHindi: Boolean,
    isDarkMode: Boolean,
    lastSyncTime: Long,
    pendingStickyCount: Int,
    cloudStatus: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    onLogoClick: () -> Unit = {},
    onToggleLanguage: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit = {},
    onOpenStickyNotes: () -> Unit,
    onManualSync: () -> Unit
) {
    val copy = AppCopy(isHindi)
    val ledgerColors = LocalLedgerColors.current

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.store_logo),
                contentDescription = "Store Logo - Tap for Customer Usage Chart",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    .clickable { onLogoClick() }
                    .testTag("topbar_app_logo")
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = copy.storeName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onManualSync() }
                ) {
                    val statusColor = when (cloudStatus) {
                        CloudSyncStatus.SYNCED -> ledgerColors.jama
                        CloudSyncStatus.CONNECTING -> ledgerColors.saffron
                        CloudSyncStatus.ACCESS_REQUIRED -> ledgerColors.lowStock
                        CloudSyncStatus.ERROR -> ledgerColors.udhar
                        CloudSyncStatus.SIGNED_OUT -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    }
                    val statusText = when (cloudStatus) {
                        CloudSyncStatus.SYNCED -> "Live • ${formatTimeOnly(lastSyncTime)}"
                        CloudSyncStatus.CONNECTING -> "Connecting..."
                        CloudSyncStatus.ACCESS_REQUIRED -> "Staff Access"
                        CloudSyncStatus.ERROR -> "Retry Sync"
                        CloudSyncStatus.SIGNED_OUT -> "Offline • Sync"
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Owner Sticky Notes Button with Badge
            BadgedBox(
                badge = {
                    if (pendingStickyCount > 0) {
                        Badge(containerColor = ledgerColors.saffron) {
                            Text("$pendingStickyCount", color = Color.White)
                        }
                    }
                }
            ) {
                IconButton(
                    onClick = onOpenStickyNotes,
                    modifier = Modifier.testTag("topbar_sticky_notes_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.StickyNote2,
                        contentDescription = "Owner Order Sticky Notes",
                        tint = ledgerColors.saffron
                    )
                }
            }

            // Color Theme Picker Button
            IconButton(
                onClick = onOpenThemePicker,
                modifier = Modifier.testTag("topbar_palette_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = "Change Color Theme",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            // Language Toggle EN / हिं
            TextButton(
                onClick = { onToggleLanguage(!isHindi) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .testTag("topbar_lang_toggle")
            ) {
                Text(
                    text = if (isHindi) "EN" else "हिं",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun UpiQrCodeView(
    upiLink: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(upiLink) { QrCodeGenerator.encode(upiLink) }
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp,
        modifier = modifier.border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            val count = matrix.size
            val cellSize = size.minDimension / count
            val offsetX = (size.width - cellSize * count) / 2f
            val offsetY = (size.height - cellSize * count) / 2f
            for (r in 0 until count) {
                for (c in 0 until count) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color(0xFF0B2926),
                            topLeft = Offset(offsetX + c * cellSize, offsetY + r * cellSize),
                            size = Size(cellSize + 0.5f, cellSize + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BillPreviewDialog(
    bill: BillEntity,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val copy = AppCopy(isHindi)
    val items = remember(bill.itemsJson) { PdfReportHelper.parseBillItems(bill.itemsJson) }
    var isThermalMode by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Dialog Top Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "#${bill.billNumber}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMono
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = isThermalMode,
                            onClick = { isThermalMode = true },
                            label = { Text("Thermal") }
                        )
                        FilterChip(
                            selected = !isThermalMode,
                            onClick = { isThermalMode = false },
                            label = { Text("A4 Invoice") }
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Bill Preview")
                        }
                    }
                }

                // Printable Paper Surface
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(if (isThermalMode) 8.dp else 16.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(if (isThermalMode) 8.dp else 16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(if (isThermalMode) 16.dp else 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Mandatory Store Photo & Header on Every Bill
                            Image(
                                painter = painterResource(id = R.drawable.store_logo),
                                contentDescription = "Radha Swami General and Kirana Store Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(108.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.5.dp, Color(0xFF0F766E), RoundedCornerShape(12.dp))
                                    .testTag("bill_preview_store_image")
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = StoreInfo.NAME_EN,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(0xFF0F766E),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Prop: ${StoreInfo.OWNER_EN} | Mob: ${StoreInfo.PHONE}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Address: ${StoreInfo.ADDRESS_EN}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF475569),
                                textAlign = TextAlign.Center
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFCBD5E1))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (bill.billType == BillType.PAKKA.name) "PAKKA / GST BILL" else "KACHA BILL (ESTIMATE)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = formatDateTime(bill.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF475569)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Customer: ${bill.customerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = bill.paymentMode.replace("_", " "),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (bill.paymentMode == PaymentMode.UDHAR.name) Color(0xFFDC2626) else Color(0xFF16A34A)
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFCBD5E1))

                            // Items Table Header
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("Item", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(1.8f))
                                Text("Qty", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                                Text("Amt", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A), modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            }
                            Spacer(Modifier.height(6.dp))
                            items.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${item.name} (${formatRupees(item.unitPrice)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF1E293B),
                                        modifier = Modifier.weight(1.8f)
                                    )
                                    Text(
                                        text = "${formatQty(item.quantity)} ${item.unit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMono,
                                        color = Color(0xFF334155),
                                        modifier = Modifier.weight(0.8f),
                                        textAlign = TextAlign.End
                                    )
                                    Text(
                                        text = formatRupees(item.total),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F172A),
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.End
                                    )
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Color(0xFFCBD5E1))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                                Text(formatRupees(bill.subtotal), style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMono, color = Color(0xFF0F172A))
                            }
                            if (bill.discountAmount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Discount", style = MaterialTheme.typography.bodySmall, color = Color(0xFF16A34A))
                                    Text("-${formatRupees(bill.discountAmount)}", style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMono, color = Color(0xFF16A34A))
                                }
                            }
                            if (bill.gstAmount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("GST (5%)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF475569))
                                    Text("+${formatRupees(bill.gstAmount)}", style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMono, color = Color(0xFF0F172A))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("GRAND TOTAL", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                                Text(formatRupees(bill.grandTotal), style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = Color(0xFF0F766E))
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color(0xFFCBD5E1))
                            val billUpiAmount = "%.2f".format(bill.grandTotal)
                            val billUpiLink = "upi://pay?pa=${StoreInfo.UPI_ID}&pn=${java.net.URLEncoder.encode(StoreInfo.NAME_EN, "UTF-8")}&am=$billUpiAmount&cu=INR&tn=${java.net.URLEncoder.encode("Bill ${bill.billNumber}", "UTF-8")}"
                            Surface(
                                color = Color(0xFFF3F8F6),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color(0xFF0A5C4E).copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    UpiQrCodeView(
                                        upiLink = billUpiLink,
                                        modifier = Modifier
                                            .size(96.dp)
                                            .testTag("bill_preview_upi_qr")
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = if (bill.paymentMode == PaymentMode.UPI_PAID.name) "Paid Online via UPI" else "Scan to Pay Online (UPI)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0A5C4E)
                                        )
                                        Text(
                                            text = StoreInfo.UPI_ID,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = JetBrainsMono,
                                            color = Color(0xFF0F172A)
                                        )
                                        Text(
                                            text = "Amount: ${formatRupees(bill.grandTotal)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0A5C4E)
                                        )
                                        Text(
                                            text = "GPay • PhonePe • Paytm • BHIM",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF56635E)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = StoreInfo.FOOTER_EN,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF0A5C4E),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                // Bottom Action Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (bill.customerPhone.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val smsMsg = PdfReportHelper.buildBillSmsMessage(bill = bill, isHindi = isHindi)
                                PdfReportHelper.sendSms(context, bill.customerPhone, smsMsg)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp)
                                .testTag("bill_send_sms")
                        ) {
                            Icon(Icons.Default.Sms, contentDescription = "Send SMS", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SMS", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val text = PdfReportHelper.buildBillShareText(bill)
                            if (bill.customerPhone.isNotBlank()) {
                                PdfReportHelper.openWhatsAppDirect(context, bill.customerPhone, text)
                            } else {
                                PdfReportHelper.shareTextOnWhatsApp(context, null, text)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("bill_share_whatsapp")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(copy.shareWhatsapp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val pdfFile = PdfReportHelper.createBillPdf(context, bill)
                            PdfReportHelper.printPdfFile(context, pdfFile, "Bill_${bill.billNumber}")
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("bill_print_pdf")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(copy.printSavePdf, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun ShareCustomerApkDialog(
    customer: PartyEntity,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val phone10 = CustomerShareAndNotifyHelper.normalizeIndianPhone(customer.phone).ifBlank { customer.phone }
    val pass4 = CustomerShareAndNotifyHelper.customerDefaultPassword(customer.phone).ifBlank { "First 4 digits" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isHindi) "ग्राहक को ऐप APK भेजें" else "Share App APK to Customer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHindi)
                        "${customer.name} अपने मोबाइल नंबर और शुरुआती 4 अंकों के पासवर्ड से केवल अपना खाता, बिल और ऑर्डर देख व कर सकते हैं।"
                    else
                        "${customer.name} can log in as Customer to view only their bills, account & place orders (no owner Khata/sales/prices).",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Customer Login Credentials", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("Mobile ID: $phone10", fontFamily = JetBrainsMono, style = MaterialTheme.typography.bodyMedium)
                        Text("Password: $pass4 (first 4 digits)", fontFamily = JetBrainsMono, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Button(
                    onClick = {
                        CustomerShareAndNotifyHelper.shareApkToWhatsApp(context, customer)
                            .onFailure { onShowSnackbar("Could not export APK: ${it.localizedMessage}") }
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_apk_whatsapp_button")
                ) {
                    Icon(Icons.Default.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share APK on WhatsApp")
                }
                OutlinedButton(
                    onClick = {
                        val msg = CustomerShareAndNotifyHelper.buildCustomerInviteMessage(customer)
                        PdfReportHelper.openWhatsAppDirect(context, customer.phone, msg)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("share_credentials_whatsapp_button")
                ) {
                    Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Login Details to Chat")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

