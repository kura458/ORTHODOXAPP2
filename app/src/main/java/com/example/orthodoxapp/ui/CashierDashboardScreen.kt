package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.OrganizationTypes
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.ui.components.*
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.utils.AppPermissions
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class CashierRecentEntry(
    val id: Long,
    val type: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val date: Long,
    val status: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierDashboardScreen(
    viewModel: FinancialViewModel,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val rawIncomeRecords by viewModel.income.collectAsState()
    val rawExpenseRecords by viewModel.expenses.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()

    val incomeRecords = remember(rawIncomeRecords, currentUser) {
        if (currentUser?.churchId == null && currentUser?.id != null) {
            rawIncomeRecords.filter { it.createdBy == currentUser?.id }
        } else {
            rawIncomeRecords
        }
    }
    val expenseRecords = remember(rawExpenseRecords, currentUser) {
        if (currentUser?.churchId == null && currentUser?.id != null) {
            rawExpenseRecords.filter { it.requestedBy == currentUser?.id }
        } else {
            rawExpenseRecords
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    val churchLabel = currentUser?.organizationName ?: "Central Treasury"
    val orgLevelLabel = when (currentUser?.organizationType?.uppercase()) {
        OrganizationTypes.PATRIARCHATE -> "PATRIARCHATE CASHIER"
        OrganizationTypes.DIOCESE -> "DIOCESE CASHIER"
        OrganizationTypes.WOREDA -> "WOREDA CASHIER"
        else -> "LOCAL CHURCH CASHIER"
    }

    var selectedPeriod by remember { mutableStateOf("Yearly") }
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var selectedYear by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }

    val periodBounds = remember(selectedPeriod, selectedYear) {
        val cal = Calendar.getInstance()
        when (selectedPeriod) {
            "Today" -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                start to Long.MAX_VALUE
            }
            "Monthly" -> {
                cal.set(Calendar.YEAR, selectedYear)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                start to cal.timeInMillis
            }
            "Yearly" -> {
                cal.set(selectedYear, Calendar.JANUARY, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                cal.set(selectedYear + 1, Calendar.JANUARY, 1, 0, 0, 0)
                start to cal.timeInMillis
            }
            else -> 0L to Long.MAX_VALUE
        }
    }

    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val periodIncomes = remember(incomeRecords, periodBounds) {
        incomeRecords.filter {
            it.date >= periodBounds.first && it.date < periodBounds.second && !it.status.equals("REJECTED", true)
        }
    }
    val periodExpenses = remember(expenseRecords, periodBounds) {
        expenseRecords.filter {
            it.date >= periodBounds.first && it.date < periodBounds.second && !it.status.equals("REJECTED", true)
        }
    }

    val totalIncome = periodIncomes.sumOf { it.amount.toDouble() }
    val totalExpense = periodExpenses.sumOf { it.amount.toDouble() }
    val netBalance = totalIncome - totalExpense

    val todaysIncome = incomeRecords
        .filter { it.date >= startOfToday && !it.status.equals("REJECTED", true) }
        .sumOf { it.amount.toDouble() }
    val todaysExpenses = expenseRecords
        .filter { it.date >= startOfToday && !it.status.equals("REJECTED", true) }
        .sumOf { it.amount.toDouble() }

    val pendingSubmissions = incomeRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) || it.status.equals("VERIFIED", true) } +
        expenseRecords.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) || it.status.equals("VERIFIED", true) }
    val draftCount = incomeRecords.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) } +
        expenseRecords.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) }

    val canRecordIncome = remember { hasAdminPermission(AppPermissions.RECORD_INCOME) }
    val canRecordExpense = remember { hasAdminPermission(AppPermissions.RECORD_EXPENSE) }
    val canViewRecords = remember { hasAdminPermission(AppPermissions.VIEW_FINANCIAL_RECORDS) }

    val recentTransactions = remember(periodIncomes, periodExpenses) {
        (periodIncomes.map { inc ->
            CashierRecentEntry(
                id = inc.id,
                type = "INCOME",
                title = inc.source,
                subtitle = "${inc.category ?: "Contribution"} • ${inc.referenceNumber ?: "Pending Ref"}",
                amount = inc.amount.toDouble(),
                date = inc.date,
                status = inc.status
            )
        } + periodExpenses.map { exp ->
            CashierRecentEntry(
                id = exp.id,
                type = "EXPENSE",
                title = exp.recipient ?: exp.category,
                subtitle = "${exp.category} • ${exp.referenceNumber ?: "Pending Ref"}",
                amount = -exp.amount.toDouble(),
                date = exp.date,
                status = exp.status
            )
        }).sortedByDescending { it.date }.take(10)
    }

    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val isAmh = strings.profile != "Profile"
    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.2f", amount)}" }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(churchLabel, fontWeight = FontWeight.Black, fontSize = 18.sp, color = OrthodoxBlue)
                    Text(orgLevelLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OrthodoxGold)
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                    item {
                        NavigationDrawerItem(
                            label = { Text(strings.dashboard) },
                            icon = { Icon(Icons.Default.Dashboard, null) },
                            selected = true,
                            onClick = { scope.launch { drawerState.close() } },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    if (canRecordIncome) {
                        item {
                            NavigationDrawerItem(
                                label = { Text(if (isAmh) "ገቢ መዝግብ" else "Record Income") },
                                icon = { Icon(Icons.Default.AddCircle, null) },
                                selected = false,
                                onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.AddIncome.route) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (canViewRecords) {
                        item {
                            NavigationDrawerItem(
                                label = { Text(if (isAmh) "የገቢ መዝገቦች" else "Income Records") },
                                icon = { Icon(Icons.Default.ArrowCircleUp, null) },
                                selected = false,
                                onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Income.route) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (canRecordExpense) {
                        item {
                            NavigationDrawerItem(
                                label = { Text(if (isAmh) "ወጪ መዝግብ" else "Record Expense") },
                                icon = { Icon(Icons.Default.RemoveCircle, null) },
                                selected = false,
                                onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.AddExpense.route) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (canViewRecords) {
                        item {
                            NavigationDrawerItem(
                                label = { Text(if (isAmh) "የወጪ መዝገቦች" else "Expense Records") },
                                icon = { Icon(Icons.Default.ArrowCircleDown, null) },
                                selected = false,
                                onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Expense.route) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                        item {
                            NavigationDrawerItem(
                                label = { Text(if (isAmh) "ግብይቶች እና ደረሰኞች" else "Transactions & Receipts") },
                                icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, null) },
                                selected = false,
                                onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Transactions.route) },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(if (isAmh) "ኦፍላይን ማመሳሰል ($draftCount)" else "Offline Sync ($draftCount)") },
                            icon = { Icon(Icons.Default.Sync, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; viewModel.refreshData() },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(strings.notifications) },
                            icon = { Icon(Icons.Default.Notifications, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Notifications.createRoute()) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(strings.profile) },
                            icon = { Icon(Icons.Default.Person, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Profile.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(
                    label = { Text(strings.signOut, color = ErrorRed, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = ErrorRed) },
                    selected = false,
                    onClick = { scope.launch { drawerState.close() }; onLogout() },
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    ) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu", tint = PureLinen)
                    }
                },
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
                            Icon(Icons.Default.Refresh, contentDescription = strings.refresh, tint = PureLinen)
                        }
                    }
                    IconButton(onClick = { onNavigate(Screen.Notifications.createRoute()) }) {
                        BadgedBox(badge = { if (pendingSubmissions > 0) Badge { Text(pendingSubmissions.toString()) } }) {
                            Icon(Icons.Default.Notifications, contentDescription = strings.notifications, tint = PureLinen)
                        }
                    }
                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = strings.more, tint = PureLinen)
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
            Column(modifier = Modifier.background(SurfaceWhite)) {
                if (canRecordIncome || canRecordExpense) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (canRecordIncome) {
                            Button(
                                onClick = { onNavigate(Screen.AddIncome.route) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.newIncome, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (canRecordExpense) {
                            Button(
                                onClick = { onNavigate(Screen.AddExpense.route) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.newExpense, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                RoleNavigationBar(
                    role = UserRole.CASHIER,
                    organizationType = currentUser?.organizationType ?: OrganizationTypes.LOCAL_CHURCH,
                    currentRoute = Screen.CashierDashboard.route,
                    onNavigate = onNavigate
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val isOffline = (refreshState as? FinancialViewModel.RefreshState.Error)?.isOffline == true
                OfflineStatusBanner(isOffline = isOffline, pendingCount = draftCount)
                if (refreshState is FinancialViewModel.RefreshState.Error && !isOffline) {
                    ErrorStateCard(
                        message = (refreshState as FinancialViewModel.RefreshState.Error).message,
                        onRetry = { viewModel.refreshData() }
                    )
                }
            }

            // Period Switcher Row (Yearly < 2026 >)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceWhite
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box {
                            OutlinedButton(
                                onClick = { periodMenuExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(selectedPeriod, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextPrimary)
                            }
                            DropdownMenu(expanded = periodMenuExpanded, onDismissRequest = { periodMenuExpanded = false }) {
                                listOf("Today", "Monthly", "Yearly", "All").forEach { period ->
                                    DropdownMenuItem(
                                        text = { Text(period) },
                                        onClick = { selectedPeriod = period; periodMenuExpanded = false }
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedYear -= 1 }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Year")
                            }
                            Text("$selectedYear", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                            IconButton(onClick = { selectedYear += 1 }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Next Year")
                            }
                        }
                    }
                }
            }

            // 3 Colored Summary Cards (Income, Expense, Net Balance)
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CashierColorSummaryCard(
                        label = strings.income,
                        amount = formatEtb(totalIncome),
                        bgColor = Color(0xFF16A34A),
                        icon = Icons.Default.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (canViewRecords) onNavigate(Screen.Income.route)
                    }
                    CashierColorSummaryCard(
                        label = strings.expenses,
                        amount = formatEtb(totalExpense),
                        bgColor = Color(0xFFEF4444),
                        icon = Icons.Default.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (canViewRecords) onNavigate(Screen.Expense.route)
                    }
                    CashierColorSummaryCard(
                        label = strings.netBalance,
                        amount = formatEtb(netBalance),
                        bgColor = Color(0xFF2563EB),
                        icon = Icons.Default.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (canViewRecords) onNavigate(Screen.Transactions.route)
                    }
                }
            }

            // 3 Quick Category Pills (Income Records, Sacred Giving, Expense Records)
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CashierActionPill(strings.income, Icons.Default.Receipt, Color(0xFF16A34A), Modifier.weight(1f)) {
                        if (canViewRecords) onNavigate(Screen.Income.route)
                    }
                    CashierActionPill(strings.give, Icons.Default.VolunteerActivism, Color(0xFFF59E0B), Modifier.weight(1f)) {
                        if (canRecordIncome) onNavigate(Screen.GlobalPayment.route)
                    }
                    CashierActionPill(strings.expenses, Icons.Default.Payments, Color(0xFFDC2626), Modifier.weight(1f)) {
                        if (canViewRecords) onNavigate(Screen.Expense.route)
                    }
                }
            }

            // 2 Wide Action Pills (Pending Reviews & Offline Sync)
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CashierActionPill(
                        label = "${strings.pending} ($pendingSubmissions)",
                        icon = Icons.Default.HourglassTop,
                        bgColor = Color(0xFF6D28D9),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (canViewRecords) onNavigate(Screen.Transactions.route)
                    }
                    CashierActionPill(
                        label = "Sync ($draftCount)",
                        icon = Icons.Default.Sync,
                        bgColor = Color(0xFF3F3D89),
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.refreshData()
                    }
                }
            }

            // Today's Quick Strip
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceWhite
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(strings.todaysIncome, fontSize = 11.sp, color = TextSecondary)
                            Text(formatEtb(todaysIncome), fontWeight = FontWeight.Bold, color = SuccessGreen, fontSize = 14.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(strings.todaysExpenses, fontSize = 11.sp, color = TextSecondary)
                            Text(formatEtb(todaysExpenses), fontWeight = FontWeight.Bold, color = ErrorRed, fontSize = 14.sp)
                        }
                    }
                }
            }

            // Recent Transactions Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.History, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.recentTransactions, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                    }
                    if (canViewRecords) {
                        TextButton(onClick = { onNavigate(Screen.Transactions.route) }) {
                            Text(strings.viewAll, color = OrthodoxBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (recentTransactions.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No Transactions Yet",
                        subtitle = "Recorded income, donations, and expenses will appear here.",
                        icon = Icons.AutoMirrored.Filled.ReceiptLong
                    )
                }
            } else {
                items(recentTransactions, key = { "${it.type}_${it.id}" }) { entry ->
                    val isIncome = entry.type == "INCOME"
                    val accentColor = if (isIncome) Color(0xFF16A34A) else Color(0xFFDC2626)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(Screen.Receipt.createRoute(entry.type, entry.id)) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accentColor.copy(alpha = 0.12f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    if (isIncome) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                                Text(
                                    "${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.date))} • ${entry.subtitle}",
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (isIncome) "+" else "-"}${formatEtb(kotlin.math.abs(entry.amount))}",
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    fontSize = 13.sp
                                )
                                TransactionStatusChip(entry.status)
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.LightGray)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun CashierColorSummaryCard(
    label: String,
    amount: String,
    bgColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Text(amount, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun CashierActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bgColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
        }
    }
}
