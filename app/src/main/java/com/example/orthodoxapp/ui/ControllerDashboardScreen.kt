package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.OrganizationTypes
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.security.SecurityManager
import com.example.orthodoxapp.ui.components.*
import com.example.orthodoxapp.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControllerDashboardScreen(
    viewModel: FinancialViewModel,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val incomeRecords by viewModel.income.collectAsState()
    val expenseRecords by viewModel.expenses.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()

    val scopeName = currentUser?.organizationName ?: "Financial Oversight"
    val pendingReviews = incomeRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) } +
        expenseRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) }
    val approvedTotal = incomeRecords.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() } -
        expenseRecords.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    val rejectedCount = incomeRecords.count { it.status.equals("REJECTED", true) } +
        expenseRecords.count { it.status.equals("REJECTED", true) }
    val unsyncedCount = pendingReviews

    val canApprove = remember { canApproveInApprovalsUi(UserRole.CONTROLLER) }
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.2f", amount)}" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(scopeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = PureLinen)
                        Text(strings.controllerSubtitle, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold, letterSpacing = 0.8.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshData() }) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = OrthodoxGold, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureLinen)
                        }
                    }
                    IconButton(onClick = { onNavigate(Screen.Notifications.createRoute()) }) {
                        BadgedBox(badge = { if (pendingReviews > 0) Badge { Text(pendingReviews.toString()) } }) {
                            Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = PureLinen)
                        }
                    }
                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More", tint = PureLinen)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.profile) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                onClick = { showMenu = false; onNavigate(Screen.Profile.route) }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.settings) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = { showMenu = false; onNavigate(Screen.Settings.route) }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.signOut) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                onClick = { showMenu = false; onLogout() }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        },
        bottomBar = {
            RoleNavigationBar(
                role = UserRole.CONTROLLER,
                organizationType = currentUser?.organizationType ?: OrganizationTypes.LOCAL_CHURCH,
                currentRoute = Screen.ControllerDashboard.route,
                onNavigate = onNavigate
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                val isOffline = (refreshState as? FinancialViewModel.RefreshState.Error)?.isOffline == true
                OfflineStatusBanner(isOffline = isOffline, pendingCount = unsyncedCount)
                if (refreshState is FinancialViewModel.RefreshState.Error && !isOffline) {
                    ErrorStateCard(
                        message = (refreshState as FinancialViewModel.RefreshState.Error).message,
                        onRetry = { viewModel.refreshData() }
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdminStatCard("Pending Reviews", "$pendingReviews", Icons.AutoMirrored.Filled.FactCheck, WarningOrange, Modifier.weight(1f)) {
                        onNavigate(Screen.Approvals.route)
                    }
                    AdminStatCard("Audit Events", "${auditLogs.size}", Icons.Default.Security, OrthodoxBlue, Modifier.weight(1f)) {
                        onNavigate(Screen.AuditLogs.route)
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Reconciliation Summary", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                            ScopeBadge(if (canApprove) "Approve/Reject Enabled" else "Read-Only + Correction Notes", if (canApprove) SuccessGreen else InfoBlue)
                        }
                        Text("Verified Net Balance: ${formatEtb(approvedTotal)}", fontWeight = FontWeight.Bold, color = OrthodoxBlue, fontSize = 14.sp)
                        Text("Rejected Entries: $rejectedCount • Pending Verification: $pendingReviews", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }

            item {
                Text("Controller & Audit Workspace", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ManagementActionHorizontal("Pending Reviews & Corrections", "Review, approve/reject, or suggest corrections", Icons.AutoMirrored.Filled.FactCheck, WarningOrange) {
                        onNavigate(Screen.Approvals.route)
                    }
                    ManagementActionHorizontal("Financial Monitoring", "Inspect full transaction ledger", Icons.AutoMirrored.Filled.ReceiptLong, OrthodoxBlue) {
                        onNavigate(Screen.Transactions.route)
                    }
                    ManagementActionHorizontal("Reports & Reconciliation", "Generate official financial statements", Icons.Default.Assessment, SuccessGreen) {
                        onNavigate(Screen.Reports.route)
                    }
                    ManagementActionHorizontal("Audit History", "Inspect immutable audit trail", Icons.Default.History, InfoBlue) {
                        onNavigate(Screen.AuditLogs.route)
                    }
                }
            }

            item {
                Text("Recent Audit Trail", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
            }

            if (auditLogs.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No Audit Logs Recorded",
                        subtitle = "Financial actions and verification events will appear here.",
                        icon = Icons.Default.Security
                    )
                }
            } else {
                items(auditLogs.take(8)) { log ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.action, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                                Text(log.details ?: "", fontSize = 12.sp, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
