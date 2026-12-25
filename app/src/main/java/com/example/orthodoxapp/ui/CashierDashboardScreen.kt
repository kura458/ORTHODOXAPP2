package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.example.orthodoxapp.ui.components.*
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.utils.AppPermissions
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierDashboardScreen(
    viewModel: FinancialViewModel,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val incomeRecords by viewModel.income.collectAsState()
    val expenseRecords by viewModel.expenses.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()

    val churchLabel = currentUser?.organizationName ?: "Local Church Treasury"
    val orgLevelLabel = when (currentUser?.organizationType?.uppercase()) {
        OrganizationTypes.PATRIARCHATE -> "PATRIARCHATE CASHIER"
        OrganizationTypes.DIOCESE -> "DIOCESE CASHIER"
        OrganizationTypes.WOREDA -> "WOREDA CASHIER"
        else -> "LOCAL CHURCH CASHIER"
    }

    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val todaysIncome = incomeRecords
        .filter { it.date >= startOfToday && !it.status.equals("REJECTED", true) }
        .sumOf { it.amount.toDouble() }
    val todaysExpenses = expenseRecords
        .filter { it.date >= startOfToday && !it.status.equals("REJECTED", true) }
        .sumOf { it.amount.toDouble() }
    val approvedIncome = incomeRecords.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    val pendingSubmissions = incomeRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) } +
        expenseRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) }

    val canRecordIncome = remember { hasAdminPermission(AppPermissions.RECORD_INCOME) }
    val canRecordExpense = remember { hasAdminPermission(AppPermissions.RECORD_EXPENSE) }
    val canViewRecords = remember { hasAdminPermission(AppPermissions.VIEW_FINANCIAL_RECORDS) }

    val recentTransactions = remember(incomeRecords) {
        incomeRecords.sortedByDescending { it.date }.take(5)
    }

    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.2f", amount)}" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(churchLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = PureLinen)
                        Text(orgLevelLabel, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold, letterSpacing = 0.8.sp)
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
                        Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = PureLinen)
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
                role = UserRole.CASHIER,
                organizationType = currentUser?.organizationType ?: OrganizationTypes.LOCAL_CHURCH,
                currentRoute = Screen.CashierDashboard.route,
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
                OfflineStatusBanner(isOffline = isOffline, pendingCount = pendingSubmissions)
                if (refreshState is FinancialViewModel.RefreshState.Error && !isOffline) {
                    ErrorStateCard(
                        message = (refreshState as FinancialViewModel.RefreshState.Error).message,
                        onRetry = { viewModel.refreshData() }
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdminStatCard(strings.todaysIncome, formatEtb(todaysIncome), Icons.Default.Today, SuccessGreen, Modifier.weight(1f)) {
                        if (canViewRecords) onNavigate(Screen.Transactions.route)
                    }
                    AdminStatCard(strings.todaysExpenses, formatEtb(todaysExpenses), Icons.Default.ArrowCircleUp, ErrorRed, Modifier.weight(1f)) {
                        if (canViewRecords) onNavigate(Screen.Transactions.route)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdminStatCard(strings.totalIncomeRecorded, formatEtb(approvedIncome), Icons.Default.ArrowCircleDown, OrthodoxBlue, Modifier.weight(1f)) {
                        if (canViewRecords) onNavigate(Screen.Income.route)
                    }
                    AdminStatCard(strings.pendingTransactions, "$pendingSubmissions", Icons.Default.HourglassTop, WarningOrange, Modifier.weight(1f)) {
                        if (canViewRecords) onNavigate(Screen.Transactions.route)
                    }
                }
            }

            item {
                Text(strings.cashierOperations, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (canRecordIncome) {
                        ManagementActionCard(strings.newIncome, Icons.Default.AddCard, SuccessGreen, Modifier.weight(1f)) {
                            onNavigate(Screen.AddIncome.route)
                        }
                    }
                    if (canRecordExpense) {
                        ManagementActionCard(strings.newExpense, Icons.Default.Payments, ErrorRed, Modifier.weight(1f)) {
                            onNavigate(Screen.AddExpense.route)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canRecordIncome) {
                        ManagementActionHorizontal(strings.recordDonation, strings.sacredGiving, Icons.Default.VolunteerActivism, OrthodoxGoldDark) {
                            onNavigate(Screen.AddIncome.route)
                        }
                        ManagementActionHorizontal(strings.receivePayment, strings.sacredGiving, Icons.Default.AccountBalanceWallet, InfoBlue) {
                            onNavigate(Screen.GlobalPayment.route)
                        }
                    }
                    if (canViewRecords) {
                        ManagementActionHorizontal(strings.myTransactionsAndReceipts, strings.transactionsAndReceipts, Icons.AutoMirrored.Filled.ReceiptLong, OrthodoxBlue) {
                            onNavigate(Screen.Transactions.route)
                        }
                    }
                }
            }

            item {
                Text(strings.recentTransactions, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
            }

            if (recentTransactions.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No Transactions Yet",
                        subtitle = "Recorded income, donations, and payments will appear here.",
                        icon = Icons.AutoMirrored.Filled.ReceiptLong
                    )
                }
            } else {
                items(recentTransactions) { inc ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(Screen.Receipt.createRoute("INCOME", inc.id)) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = OrthodoxBlue)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inc.source, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("${inc.category ?: "Contribution"} • ${inc.referenceNumber ?: "Pending Ref"}", fontSize = 12.sp, color = TextSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatEtb(inc.amount.toDouble()), fontWeight = FontWeight.Bold, color = SuccessGreen, fontSize = 13.sp)
                                TransactionStatusChip(inc.status)
                            }
                        }
                    }
                }
            }
        }
    }
}
