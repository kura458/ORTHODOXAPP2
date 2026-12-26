package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(viewModel: FinancialViewModel, filter: String = "", onBack: () -> Unit) {
    val allNotifications by viewModel.notifications.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val currentRole by viewModel.currentRole.collectAsState()
    val incomeList by viewModel.income.collectAsState()
    val expenseList by viewModel.expenses.collectAsState()
    val contributionList by viewModel.memberContributions.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val users by viewModel.users.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    val pendingAlerts = remember(currentRole, incomeList, expenseList, contributionList) {
        if (currentRole == UserRole.MEMBER) emptyList()
        else {
            val isPendingStatus: (String) -> Boolean = {
                it.equals("PENDING", true) || it.equals("SUBMITTED", true) || it.equals("VERIFIED", true)
            }
            buildList {
                incomeList.filter { isPendingStatus(it.status) }.forEach { inc ->
                    add(
                        Notification(
                            id = -100000L - inc.id,
                            userId = inc.createdBy,
                            title = "Pending Income: ${inc.source}",
                            message = "ETB ${String.format(Locale.getDefault(), "%,.2f", inc.amount)} • Status: ${inc.status}",
                            type = "APPROVAL",
                            entityId = inc.id,
                            isRead = false,
                            date = inc.date
                        )
                    )
                }
                expenseList.filter { isPendingStatus(it.status) }.forEach { exp ->
                    add(
                        Notification(
                            id = -200000L - exp.id,
                            userId = exp.requestedBy,
                            title = "Pending Expense: ${exp.recipient ?: exp.category}",
                            message = "ETB ${String.format(Locale.getDefault(), "%,.2f", exp.amount)} • Status: ${exp.status}",
                            type = "ALERT",
                            entityId = exp.id,
                            isRead = false,
                            date = exp.date
                        )
                    )
                }
                contributionList.filter { isPendingStatus(it.status) }.forEach { c ->
                    add(
                        Notification(
                            id = -300000L - c.id,
                            userId = c.memberId,
                            title = "Pending Gift: ${c.category}",
                            message = "ETB ${String.format(Locale.getDefault(), "%,.2f", c.amount)} • Status: ${c.status}",
                            type = "DONATION",
                            entityId = c.id,
                            isRead = false,
                            date = System.currentTimeMillis()
                        )
                    )
                }
            }.sortedByDescending { it.date }
        }
    }

    val notifications = remember(allNotifications, pendingAlerts, filter) {
        val merged = (pendingAlerts + allNotifications).distinctBy { it.id }
        if (filter.isEmpty()) merged
        else merged.filter { it.title.startsWith("[$filter]") }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedNotification by remember { mutableStateOf<Notification?>(null) }
    var showAddReminderDialog by remember { mutableStateOf(false) }
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.updatesAndSchedule, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
                        Text(strings.notificationsAndReminders, fontWeight = FontWeight.Bold, color = PureLinen)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showAddReminderDialog = true },
                    containerColor = OrthodoxGold,
                    contentColor = OrthodoxBlue
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Reminder")
                }
            }
        }
    ) { padding ->
        // Detail Dialog for Notifications
        if (selectedNotification != null) {
            val relatedIncome = incomeList.find { income -> income.id == selectedNotification?.entityId }
            val relatedChurch = churches.find { church -> church.id == relatedIncome?.churchId }
            val relatedUser = users.find { user -> user.id == relatedIncome?.createdBy }

            AlertDialog(
                onDismissRequest = { selectedNotification = null },
                icon = {
                    Icon(
                        imageVector = when(selectedNotification?.type) {
                            "APPROVAL" -> Icons.Default.CheckCircle
                            "PAYMENT" -> Icons.Default.Receipt
                            "DONATION" -> Icons.Default.Favorite
                            "ALERT" -> Icons.Default.Warning
                            "SYNC_FAILURE" -> Icons.Default.SyncProblem
                            else -> Icons.Default.Notifications
                        },
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = when(selectedNotification?.type) {
                            "APPROVAL" -> SuccessGreen
                            "PAYMENT" -> InfoBlue
                            "DONATION" -> OrthodoxGoldDark
                            "ALERT" -> ErrorRed
                            "SYNC_FAILURE" -> WarningOrange
                            else -> Color.Gray
                        }
                    )
                },
                title = { Text(selectedNotification?.title ?: "Notification Detail", fontWeight = FontWeight.ExtraBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (selectedNotification?.type == "PAYMENT" || selectedNotification?.type == "APPROVAL") {
                            NotificationDetailRow("User Name", relatedUser?.name ?: "Unknown Member")
                            NotificationDetailRow("Ref Number", relatedIncome?.referenceNumber ?: "N/A")
                            NotificationDetailRow("Church", relatedChurch?.name ?: "Local Parish")
                            NotificationDetailRow(
                                "Amount",
                                com.example.orthodoxapp.util.MoneyUtils.formatBigDecimal(
                                    relatedIncome?.amount ?: java.math.BigDecimal.ZERO,
                                    "ETB"
                                )
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Color.LightGray.copy(alpha = 0.5f))
                        }

                        Text(selectedNotification?.message ?: "", style = MaterialTheme.typography.bodyMedium)

                        Text(
                            text = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date(selectedNotification?.date ?: 0L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                },
                confirmButton = {
                    if (selectedNotification?.type == "APPROVAL" && selectedNotification?.entityId != null) {
                        Button(
                            onClick = {
                                viewModel.approveIncome(selectedNotification!!.entityId!!)
                                selectedNotification = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                        ) {
                            Text("Accept")
                        }
                    } else {
                        Button(onClick = { selectedNotification = null }) {
                            Text("Close")
                        }
                    }
                },
                dismissButton = {
                    if (selectedNotification?.type == "APPROVAL" && selectedNotification?.entityId != null) {
                        TextButton(
                            onClick = {
                                viewModel.rejectIncome(selectedNotification!!.entityId!!, "Rejected from notifications review")
                                selectedNotification = null
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                        ) {
                            Text("Reject")
                        }
                    }
                }
            )
        }

        // Add Reminder Dialog
        if (showAddReminderDialog) {
            var reminderTitle by remember { mutableStateOf("") }
            var reminderDesc by remember { mutableStateOf("") }

            AlertDialog(
                onDismissRequest = { showAddReminderDialog = false },
                title = { Text("Create Personal Reminder", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = reminderTitle,
                            onValueChange = { reminderTitle = it },
                            label = { Text("Title") },
                            placeholder = { Text("e.g., Review Tithe Register") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = reminderDesc,
                            onValueChange = { reminderDesc = it },
                            label = { Text("Description") },
                            placeholder = { Text("e.g., Audit parish monthly contribution books") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (reminderTitle.isNotBlank()) {
                                viewModel.addReminder(
                                    title = reminderTitle.trim(),
                                    description = reminderDesc.trim(),
                                    dueDate = System.currentTimeMillis() + 86400000L
                                )
                                showAddReminderDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)
                    ) {
                        Text("Save Reminder")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddReminderDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(padding)
        ) {
            // Tab Header
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = OrthodoxBlue,
                contentColor = PureLinen
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("System Notifications (${notifications.size})", fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Reminders (${reminders.size})", fontWeight = FontWeight.Bold) }
                )
            }

            if (selectedTab == 0) {
                // Notifications List
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (notifications.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.NotificationsNone, contentDescription = null, modifier = Modifier.size(48.dp), tint = Color.Gray)
                                    Spacer(Modifier.height(8.dp))
                                    Text(strings.noNotifications, color = TextSecondary)
                                }
                            }
                        }
                    } else {
                        items(notifications) { notification: Notification ->
                            AlertRow(
                                title = notification.title,
                                subtitle = notification.message,
                                icon = when(notification.type) {
                                    "APPROVAL" -> Icons.Default.CheckCircle
                                    "PAYMENT" -> Icons.Default.Receipt
                                    "DONATION" -> Icons.Default.Favorite
                                    "ALERT" -> Icons.Default.Warning
                                    "SYNC_FAILURE" -> Icons.Default.SyncProblem
                                    else -> Icons.Default.Notifications
                                },
                                color = when(notification.type) {
                                    "APPROVAL" -> SuccessGreen
                                    "PAYMENT" -> InfoBlue
                                    "DONATION" -> OrthodoxGoldDark
                                    "ALERT" -> ErrorRed
                                    "SYNC_FAILURE" -> WarningOrange
                                    else -> Color.Gray
                                },
                                onClick = { selectedNotification = notification }
                            )
                        }
                    }
                }
            } else {
                // Reminders List
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (reminders.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.AutoMirrored.Filled.EventNote, contentDescription = null, modifier = Modifier.size(48.dp), tint = Color.Gray)
                                    Spacer(Modifier.height(8.dp))
                                    Text(strings.noReminders, color = TextSecondary)
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = { showAddReminderDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = OrthodoxGold)
                                    ) {
                                        Text("Add First Reminder", color = OrthodoxBlue, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(reminders) { reminder ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = reminder.isCompleted,
                                            onCheckedChange = { viewModel.toggleReminderCompleted(reminder) }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = reminder.title,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                            if (reminder.description.isNotBlank()) {
                                                Text(text = reminder.description, fontSize = 13.sp, color = TextSecondary)
                                            }
                                            Text(
                                                text = "Due: " + SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(reminder.dueDate)),
                                                fontSize = 11.sp,
                                                color = OrthodoxGoldDark,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    IconButton(onClick = { viewModel.deleteReminder(reminder) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Reminder", tint = ErrorRed)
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
private fun NotificationDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontWeight = FontWeight.Bold, color = TextSecondary, fontSize = 13.sp)
        Text(text = value, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 14.sp)
    }
}

@Composable
private fun AlertRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = color.copy(alpha = 0.15f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, fontSize = 13.sp, color = TextSecondary)
            }
        }
    }
}
