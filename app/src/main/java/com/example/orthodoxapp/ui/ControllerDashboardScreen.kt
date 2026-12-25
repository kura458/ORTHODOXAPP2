package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val scopeName = currentUser?.organizationName ?: strings.financialOversight
    val pendingReviews = incomeRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) } +
        expenseRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) }
    val approvedIncome = incomeRecords.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    val approvedExpense = expenseRecords.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    val approvedTotal = approvedIncome - approvedExpense
    val rejectedCount = incomeRecords.count { it.status.equals("REJECTED", true) } +
        expenseRecords.count { it.status.equals("REJECTED", true) }
    val unsyncedCount = incomeRecords.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) } +
        expenseRecords.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) }

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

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
                    AdminStatCard(strings.pendingReviewsLabel, "$pendingReviews", Icons.AutoMirrored.Filled.FactCheck, WarningOrange, Modifier.weight(1f)) {
                        onNavigate(Screen.Approvals.route)
                    }
                    AdminStatCard(strings.auditEvents, "${auditLogs.size}", Icons.Default.Security, OrthodoxBlue, Modifier.weight(1f)) {
                        onNavigate(Screen.AuditLogs.route)
                    }
                }
            }

            item {
                Card(
                    onClick = { onNavigate(Screen.Reports.route) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.reconciliationSummary, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                        Text("${strings.verifiedNetBalance}: ${formatEtb(approvedTotal)}", fontWeight = FontWeight.Bold, color = OrthodoxBlue, fontSize = 14.sp)
                        Text("${strings.approvedIncomeLabel}: ${formatEtb(approvedIncome)} • ${strings.approvedExpenseLabel}: ${formatEtb(approvedExpense)}", fontSize = 12.sp, color = TextSecondary)
                        Text("${strings.rejected}: $rejectedCount • ${strings.pending}: $pendingReviews", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }

            item {
                Text(strings.controllerWorkspace, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ManagementActionHorizontal(strings.pendingApprovals, strings.approveOrRejectItems, Icons.AutoMirrored.Filled.FactCheck, WarningOrange) {
                        onNavigate(Screen.Approvals.route)
                    }
                    ManagementActionHorizontal(strings.transactions, strings.viewLedger, Icons.AutoMirrored.Filled.ReceiptLong, OrthodoxBlue) {
                        onNavigate(Screen.Transactions.route)
                    }
                    ManagementActionHorizontal(strings.reports, strings.financialStatements, Icons.Default.Assessment, SuccessGreen) {
                        onNavigate(Screen.Reports.route)
                    }
                    ManagementActionHorizontal(strings.auditTrail, strings.viewActivityLog, Icons.Default.History, InfoBlue) {
                        onNavigate(Screen.AuditLogs.route)
                    }
                }
            }
        }
    }
}
