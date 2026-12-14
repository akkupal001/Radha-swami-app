package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.PartyEntity
import com.example.data.local.PartyType
import com.example.data.local.StickyNoteEntity
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalLedgerColors
import com.example.util.CustomerShareAndNotifyHelper
import com.example.util.StoreInfo
import com.example.util.formatDateTime
import com.example.viewmodel.PartyWithBalance

private data class CustomerAppUsageRow(
    val party: PartyEntity,
    val isUsingApp: Boolean,
    val orderCount: Int,
    val lastActiveTime: Long
)

@Composable
fun CustomerUsageChartDialog(
    parties: List<PartyWithBalance>,
    stickyNotes: List<StickyNoteEntity>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onShareApkToCustomer: (PartyEntity) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    val usageRows = remember(parties, stickyNotes) {
        val customers = parties.filter { it.party.partyType == PartyType.CUSTOMER.name }
        customers.map { item ->
            val p = item.party
            val pPhone = CustomerShareAndNotifyHelper.normalizeIndianPhone(p.phone)
            val customerOrders = stickyNotes.filter { note ->
                note.customerId == p.id ||
                    (pPhone.isNotBlank() && CustomerShareAndNotifyHelper.normalizeIndianPhone(note.customerPhone) == pPhone)
            }
            val latestOrderTime = customerOrders.maxOfOrNull { it.updatedAt } ?: 0L
            val active = p.lastAppLoginAt > 0L || customerOrders.isNotEmpty()
            CustomerAppUsageRow(
                party = p,
                isUsingApp = active,
                orderCount = customerOrders.size,
                lastActiveTime = maxOf(p.lastAppLoginAt, latestOrderTime)
            )
        }.sortedWith(compareByDescending<CustomerAppUsageRow> { it.isUsingApp }.thenByDescending { it.orderCount })
    }

    val totalCustomers = usageRows.size
    val activeCount = usageRows.count { it.isUsingApp }
    val inactiveCount = (totalCustomers - activeCount).coerceAtLeast(0)
    val activePct = if (totalCustomers > 0) ((activeCount * 100f) / totalCustomers).toInt() else 0
    val totalOrdersFromCustomers = usageRows.sumOf { it.orderCount }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f)
                .testTag("customer_usage_chart_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Insights, contentDescription = null, tint = primaryColor)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isHindi) "ग्राहक ऐप उपयोग चार्ट" else "Customer App Usage Chart",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = StoreInfo.NAME_EN,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Usage Chart")
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    // Summary KPIs
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UsageStatTile(
                                label = if (isHindi) "कुल ग्राहक" else "Total Customers",
                                value = "$totalCustomers",
                                bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                accent = primaryColor,
                                modifier = Modifier.weight(1f)
                            )
                            UsageStatTile(
                                label = if (isHindi) "ऐप यूज़र" else "Using App",
                                value = "$activeCount",
                                bg = ledgerColors.jamaBg,
                                accent = ledgerColors.jama,
                                modifier = Modifier.weight(1f)
                            )
                            UsageStatTile(
                                label = if (isHindi) "बाकी" else "Not On App",
                                value = "$inactiveCount",
                                bg = ledgerColors.lowStockBg,
                                accent = ledgerColors.lowStock,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Donut Chart Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(130.dp)
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                        val stroke = 22.dp.toPx()
                                        val sweep = if (totalCustomers > 0) (activeCount.toFloat() / totalCustomers) * 360f else 0f
                                        drawArc(
                                            color = trackColor,
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                                        )
                                        if (sweep > 0f) {
                                            drawArc(
                                                color = ledgerColors.jama,
                                                startAngle = -90f,
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "$activePct%",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.Bold,
                                            color = ledgerColors.jama
                                        )
                                        Text(
                                            text = "$activeCount/$totalCustomers",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    LegendRow(color = ledgerColors.jama, label = "Using App: $activeCount")
                                    LegendRow(color = trackColor, label = "Not Joined: $inactiveCount")
                                    HorizontalDivider()
                                    Text(
                                        text = "App Orders Received: $totalOrdersFromCustomers",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryColor
                                    )
                                }
                            }
                        }
                    }

                    // Bar Breakdown Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (isHindi) "ग्राहक सक्रियता तुलना" else "App Adoption Breakdown",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                val maxBar = maxOf(totalCustomers, 1)
                                BarMetricRow("App Users", activeCount, maxBar, ledgerColors.jama, trackColor)
                                BarMetricRow("Offline Only", inactiveCount, maxBar, ledgerColors.lowStock, trackColor)
                            }
                        }
                    }

                    item {
                        Text(
                            text = if (isHindi) "ग्राहक सूची (${usageRows.size})" else "Customers List (${usageRows.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    items(usageRows, key = { it.party.id }) { row ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (row.isUsingApp) ledgerColors.jama else MaterialTheme.colorScheme.outlineVariant)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.party.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (row.isUsingApp) {
                                            "Using App • ${row.orderCount} orders • ${if (row.lastActiveTime > 0) formatDateTime(row.lastActiveTime) else "Active"}"
                                        } else {
                                            "${row.party.phone.ifBlank { "No phone" }} • Not using app yet"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (row.party.phone.isNotBlank()) {
                                    FilledTonalButton(
                                        onClick = { onShareApkToCustomer(row.party) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (row.isUsingApp) "Resend" else "Share APK", style = MaterialTheme.typography.labelSmall)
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

@Composable
private fun UsageStatTile(
    label: String,
    value: String,
    bg: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(color = bg, shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BarMetricRow(label: String, value: Int, max: Int, barColor: Color, trackColor: Color) {
    val ratio = (value.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text("$value", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
            drawRoundRect(color = trackColor, size = size)
            if (ratio > 0f) {
                drawRoundRect(
                    color = barColor,
                    size = Size(width = size.width * ratio, height = size.height)
                )
            }
        }
    }
}
