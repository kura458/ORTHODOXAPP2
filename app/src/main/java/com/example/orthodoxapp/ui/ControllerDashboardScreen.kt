package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FactCheck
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
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private data class ControllerReviewItem(
    val id: Long,
    val type: String,
    val title: String,
    val category: String,
    val reference: String,
    val amount: Double,
    val dateText: String,
    val status: String,
    val sortDate: Long,
    val createdBy: Long? = null
)

private val ControllerCrimson = Color(0xFF7A1228)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControllerDashboardScreen(
    viewModel: FinancialViewModel,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val organizations by viewModel.organizations.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val incomeRecords by viewModel.income.collectAsState()
    val expenseRecords by viewModel.expenses.collectAsState()
    val contributionRecords by viewModel.memberContributions.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val scopeName = currentUser?.organizationName ?: strings.financialOversight
    val orgLevelLabel = when (currentUser?.organizationType?.uppercase()) {
        OrganizationTypes.PATRIARCHATE -> "PATRIARCHATE CONTROLLER"
        OrganizationTypes.DIOCESE -> "DIOCESE CONTROLLER"
        OrganizationTypes.WOREDA -> "WOREDA CONTROLLER"
        else -> "LOCAL CHURCH CONTROLLER"
    }

    val isReviewStatus: (String) -> Boolean = { status ->
        status.equals("PENDING", true) || status.equals("SUBMITTED", true) || status.equals("VERIFIED", true)
    }

    val pendingIncomeCount = incomeRecords.count { isReviewStatus(it.status) }
    val pendingExpenseCount = expenseRecords.count { isReviewStatus(it.status) }
    val pendingGiftCount = contributionRecords.count { isReviewStatus(it.status) }
    val pendingReviews = pendingIncomeCount + pendingExpenseCount + pendingGiftCount

    val approvedIncomeList = incomeRecords.filter { it.status.equals("APPROVED", true) }
    val approvedExpenseList = expenseRecords.filter { it.status.equals("APPROVED", true) }
    val approvedIncome = approvedIncomeList.sumOf { it.amount.toDouble() }
    val approvedExpense = approvedExpenseList.sumOf { it.amount.toDouble() }
    val approvedTotal = approvedIncome - approvedExpense
    val approvedCount = approvedIncomeList.size + approvedExpenseList.size +
        contributionRecords.count { it.status.equals("APPROVED", true) }

    val rejectedCount = incomeRecords.count { it.status.equals("REJECTED", true) } +
        expenseRecords.count { it.status.equals("REJECTED", true) } +
        contributionRecords.count { it.status.equals("REJECTED", true) }

    val recordedVolume = incomeRecords.filter { !it.status.equals("REJECTED", true) }.sumOf { it.amount.toDouble() } +
        expenseRecords.filter { !it.status.equals("REJECTED", true) }.sumOf { it.amount.toDouble() }
    val verifiedVolume = incomeRecords.filter { it.status.equals("VERIFIED", true) || it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() } +
        expenseRecords.filter { it.status.equals("VERIFIED", true) || it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }

    val paymentRefCount = incomeRecords.count { !it.referenceNumber.isNullOrBlank() } +
        expenseRecords.count { !it.referenceNumber.isNullOrBlank() }

    val unsyncedCount = incomeRecords.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) } +
        expenseRecords.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("PENDING") }

    val allReviewItems = remember(incomeRecords, expenseRecords, contributionRecords) {
        (incomeRecords.map { inc ->
            ControllerReviewItem(
                id = inc.id,
                type = "INCOME",
                title = inc.source,
                category = inc.category ?: "Income",
                reference = inc.referenceNumber ?: "INC-${inc.id}",
                amount = inc.amount.toDouble(),
                dateText = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(inc.date)),
                status = inc.status,
                sortDate = inc.date,
                createdBy = inc.createdBy
            )
        } + expenseRecords.map { exp ->
            ControllerReviewItem(
                id = exp.id,
                type = "EXPENSE",
                title = exp.recipient ?: exp.category,
                category = exp.category,
                reference = exp.referenceNumber ?: "EXP-${exp.id}",
                amount = -exp.amount.toDouble(),
                dateText = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(exp.date)),
                status = exp.status,
                sortDate = exp.date,
                createdBy = exp.requestedBy
            )
        } + contributionRecords.map { c ->
            ControllerReviewItem(
                id = c.id,
                type = "CONTRIBUTION",
                title = "${c.category} Gift",
                category = c.category,
                reference = c.referenceNumber ?: "GIFT-${c.id}",
                amount = c.amount.toDouble(),
                dateText = c.date.take(10),
                status = c.status,
                sortDate = 0L,
                createdBy = c.memberId
            )
        }).sortedByDescending { it.sortDate }
    }

    val filteredPreview = remember(allReviewItems, searchQuery, statusFilter) {
        allReviewItems.filter { item ->
            val matchesStatus = when (statusFilter) {
                "PENDING" -> isReviewStatus(item.status)
                "VERIFIED" -> item.status.equals("VERIFIED", true)
                "APPROVED" -> item.status.equals("APPROVED", true)
                "REJECTED" -> item.status.equals("REJECTED", true)
                else -> true
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                item.title.contains(q, true) ||
                item.category.contains(q, true) ||
                item.reference.contains(q, true)
            matchesStatus && matchesQuery
        }.take(6)
    }

    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.2f", amount)}" }
    val todayLabel = remember { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()) }
    val isAmh = strings.profile != "Profile"
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val actionState by viewModel.actionState.collectAsState()
    val canVerify = remember { canVerifyInApprovalsUi(UserRole.CONTROLLER) }
    val canApprove = remember { canApproveInApprovalsUi(UserRole.CONTROLLER) }
    val canReject = remember { canRejectInApprovalsUi(UserRole.CONTROLLER) }
    var rejectTarget by remember { mutableStateOf<ControllerReviewItem?>(null) }
    var rejectReason by remember { mutableStateOf("") }

    LaunchedEffect(actionState) {
        when (val s = actionState) {
            is ActionState.Success -> {
                snackbarHostState.showSnackbar("Transaction status updated.")
                viewModel.resetActionState()
            }
            is ActionState.Error -> {
                snackbarHostState.showSnackbar(s.message)
                viewModel.resetActionState()
            }
            else -> {}
        }
    }

    rejectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null; rejectReason = "" },
            title = { Text(strings.rejectTransaction, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${target.reference} — ${target.title}", fontSize = 13.sp, color = TextSecondary)
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text(strings.rejectionReason) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val reason = rejectReason.trim().ifBlank { "Rejected by controller" }
                        when (target.type) {
                            "INCOME" -> viewModel.rejectIncome(target.id, reason)
                            "EXPENSE" -> viewModel.rejectExpense(target.id, reason)
                            "CONTRIBUTION" -> viewModel.rejectContribution(target.id, reason)
                        }
                        rejectTarget = null
                        rejectReason = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) { Text(strings.reject) }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null; rejectReason = "" }) { Text(strings.cancel) }
            }
        )
    }

    val isDioceseController = currentUser?.organizationType.equals(OrganizationTypes.DIOCESE, true)
    val isWoredaController = currentUser?.organizationType.equals(OrganizationTypes.WOREDA, true)
    val woredaSummaries = remember(isDioceseController, organizations, churches, incomeRecords, expenseRecords, currentUser) {
        if (!isDioceseController) emptyList()
        else {
            val dOrgId = currentUser?.organizationId
            val dLegacyId = currentUser?.dioceseId
            val woredas = organizations.filter {
                it.organizationType.equals(OrganizationTypes.WOREDA, true) &&
                    ((dOrgId != null && it.parentOrganizationId == dOrgId) ||
                        (dLegacyId != null && it.legacyDioceseId == dLegacyId))
            }
            woredas.map { wOrg ->
                val childChurches = organizations.filter {
                    it.organizationType.equals(OrganizationTypes.LOCAL_CHURCH, true) &&
                        it.parentOrganizationId == wOrg.id
                }
                val wChurchIds = buildSet {
                    childChurches.mapNotNull { it.legacyChurchId }.forEach { add(it) }
                    if (wOrg.legacyIntermediateUnitId != null) {
                        churches.filter { it.intermediateUnitId == wOrg.legacyIntermediateUnitId }.forEach { add(it.id) }
                    }
                }
                val wIn = incomeRecords.filter { it.churchId in wChurchIds }
                val wEx = expenseRecords.filter { it.churchId in wChurchIds }
                Triple(
                    wOrg.name,
                    wIn.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() } -
                        wEx.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() },
                    wIn.count { isReviewStatus(it.status) } + wEx.count { isReviewStatus(it.status) }
                )
            }
        }
    }

    val churchSummaries = remember(isWoredaController, organizations, churches, incomeRecords, expenseRecords, currentUser) {
        if (!isWoredaController) emptyList()
        else {
            val wOrgId = currentUser?.organizationId
            val wLegacyId = currentUser?.intermediateUnitId
            val localChurches = organizations.filter {
                it.organizationType.equals(OrganizationTypes.LOCAL_CHURCH, true) &&
                    ((wOrgId != null && it.parentOrganizationId == wOrgId) ||
                        (wLegacyId != null && it.legacyIntermediateUnitId == wLegacyId))
            }
            localChurches.map { cOrg ->
                val cid = cOrg.legacyChurchId ?: cOrg.id
                val cIn = incomeRecords.filter { it.churchId == cid }
                val cEx = expenseRecords.filter { it.churchId == cid }
                Triple(
                    cOrg.name,
                    cIn.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() } -
                        cEx.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() },
                    cIn.count { isReviewStatus(it.status) } + cEx.count { isReviewStatus(it.status) }
                )
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(scopeName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = ControllerCrimson)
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
                    item {
                        NavigationDrawerItem(
                            label = { Text(if (isAmh) "የገቢ ግምገማ" else "Income Review") },
                            icon = { Icon(Icons.Default.ArrowCircleUp, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Approvals.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(if (isAmh) "የወጪ ግምገማ" else "Expense Review") },
                            icon = { Icon(Icons.Default.ArrowCircleDown, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Approvals.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(if (isAmh) "ማጽደቂያዎች" else "Approval Management") },
                            icon = { Icon(Icons.AutoMirrored.Filled.FactCheck, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Approvals.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(if (isAmh) "የክፍያ ማረጋገጫ" else "Payment Verification") },
                            icon = { Icon(Icons.Default.VerifiedUser, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Transactions.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(strings.reconciliationSummary) },
                            icon = { Icon(Icons.Default.Balance, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Reports.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(strings.auditTrail) },
                            icon = { Icon(Icons.Default.Security, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.AuditLogs.route) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    item {
                        NavigationDrawerItem(
                            label = { Text(strings.reports) },
                            icon = { Icon(Icons.Default.Assessment, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Reports.route) },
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu", tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(scopeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color.White)
                        Text(orgLevelLabel, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold, letterSpacing = 0.8.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshData() }) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = OrthodoxGold, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = strings.refresh, tint = Color.White)
                        }
                    }
                    IconButton(onClick = { onNavigate(Screen.Notifications.createRoute()) }) {
                        BadgedBox(badge = { if (pendingReviews > 0) Badge { Text(pendingReviews.toString()) } }) {
                            Icon(Icons.Default.Notifications, contentDescription = strings.notifications, tint = Color.White)
                        }
                    }
                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = strings.more, tint = Color.White)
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ControllerCrimson)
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Crimson Header Banner with Greeting & Live Search
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            ControllerCrimson,
                            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(todayLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Text(
                        text = currentUser?.name?.let { "Hi, $it" } ?: strings.controllerSubtitle,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$pendingReviews ${strings.pending.lowercase()} • ${strings.verifyAndAuthorize}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchHint, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.8f)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color.Black.copy(alpha = 0.22f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.22f),
                            focusedBorderColor = Color.White.copy(alpha = 0.45f),
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                val isOffline = (refreshState as? FinancialViewModel.RefreshState.Error)?.isOffline == true
                OfflineStatusBanner(isOffline = isOffline, pendingCount = unsyncedCount)
                if (refreshState is FinancialViewModel.RefreshState.Error && !isOffline) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ErrorStateCard(
                            message = (refreshState as FinancialViewModel.RefreshState.Error).message,
                            onRetry = { viewModel.refreshData() }
                        )
                    }
                }
            }

            // Hero Card: ACTION REQUIRED - Pending Approvals
            item {
                Card(
                    onClick = { onNavigate(Screen.Approvals.route) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ACTION REQUIRED", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ControllerCrimson, letterSpacing = 1.sp)
                                Text(strings.pendingApprovals, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text("$pendingReviews", fontWeight = FontWeight.Black, fontSize = 32.sp, color = TextPrimary)
                                Text(
                                    "${strings.income}: $pendingIncomeCount • ${strings.expenses}: $pendingExpenseCount • ${strings.give}: $pendingGiftCount",
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = ControllerCrimson.copy(alpha = 0.10f),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Icon(Icons.Default.HourglassTop, contentDescription = null, tint = ControllerCrimson, modifier = Modifier.padding(16.dp))
                            }
                        }
                        Button(
                            onClick = { onNavigate(Screen.Approvals.route) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ControllerCrimson)
                        ) {
                            Text(strings.viewAllApprovals, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // 2x2 Clickable Control KPI Cards
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminStatCard(strings.pendingIncome, "$pendingIncomeCount", Icons.Default.ArrowUpward, WarningOrange, Modifier.weight(1f)) {
                            onNavigate(Screen.Approvals.route)
                        }
                        AdminStatCard(strings.pendingExpense, "$pendingExpenseCount", Icons.Default.ArrowDownward, ErrorRed, Modifier.weight(1f)) {
                            onNavigate(Screen.Approvals.route)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminStatCard(strings.approved, "$approvedCount", Icons.Default.CheckCircle, SuccessGreen, Modifier.weight(1f)) {
                            onNavigate(Screen.Reports.route)
                        }
                        AdminStatCard(strings.rejected, "$rejectedCount", Icons.Default.Cancel, ErrorRed, Modifier.weight(1f)) {
                            onNavigate(Screen.Reports.route)
                        }
                    }
                }
            }

            // Reconciliation & Payment Verification Summary (clickable)
            item {
                Card(
                    onClick = { onNavigate(Screen.Reports.route) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(strings.reconciliationSummary, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                        Text("${strings.verifiedNetBalance}: ${formatEtb(approvedTotal)}", fontWeight = FontWeight.Bold, color = ControllerCrimson, fontSize = 14.sp)
                        Text("Recorded: ${formatEtb(recordedVolume)} • Verified: ${formatEtb(verifiedVolume)}", fontSize = 12.sp, color = TextSecondary)
                        Text("Payment References: $paymentRefCount • ${strings.auditEvents}: ${auditLogs.size}", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }

            if (isDioceseController && woredaSummaries.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (isAmh) "የወረዳዎች የፋይናንስ ማጠቃለያ" else "Woreda Financial Summary",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = TextPrimary
                        )
                        woredaSummaries.forEach { (wName, wNet, wPending) ->
                            Card(
                                onClick = { onNavigate(Screen.Reports.route) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(wName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                                        if (wPending > 0) {
                                            Text(
                                                if (isAmh) "$wPending ግምገማ የሚጠብቁ" else "$wPending pending reviews",
                                                fontSize = 11.sp,
                                                color = WarningOrange,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Text(formatEtb(wNet), fontWeight = FontWeight.Black, color = ControllerCrimson, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (isWoredaController && churchSummaries.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (isAmh) "የአጥቢያ አብያተ ክርስቲያናት የፋይናንስ ማጠቃለያ" else "Local Church Financial Summary",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = TextPrimary
                        )
                        churchSummaries.forEach { (cName, cNet, cPending) ->
                            Card(
                                onClick = { onNavigate(Screen.Reports.route) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                                        if (cPending > 0) {
                                            Text(
                                                if (isAmh) "$cPending ግምገማ የሚጠብቁ" else "$cPending pending reviews",
                                                fontSize = 11.sp,
                                                color = WarningOrange,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Text(formatEtb(cNet), fontWeight = FontWeight.Black, color = ControllerCrimson, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Live Review Queue Preview with Status Filter Chips
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.pendingReviewsLabel, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                        TextButton(onClick = { onNavigate(Screen.Approvals.route) }) {
                            Text(strings.viewAll, color = ControllerCrimson, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "PENDING" to strings.pending,
                            "VERIFIED" to "Verified",
                            "APPROVED" to strings.approved,
                            "REJECTED" to strings.rejected
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { statusFilter = key },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            if (filteredPreview.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        EmptyStateView(
                            title = strings.noRecords,
                            subtitle = strings.verifyAndAuthorize,
                            icon = Icons.AutoMirrored.Filled.FactCheck
                        )
                    }
                }
            } else {
                items(filteredPreview, key = { "${it.type}_${it.id}" }) { item ->
                    val isPositive = item.amount >= 0
                    Card(
                        onClick = {
                            if (item.type == "CONTRIBUTION") onNavigate(Screen.Approvals.route)
                            else onNavigate(Screen.Receipt.createRoute(item.type, item.id))
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item.reference} — ${item.title}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                                    Text("${item.category} • ${item.dateText}", fontSize = 11.sp, color = TextSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    TransactionStatusChip(item.status)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        formatEtb(kotlin.math.abs(item.amount)),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isPositive) SuccessGreen else ErrorRed
                                    )
                                }
                            }
                            val isSelfCreated = item.createdBy != null && item.createdBy == currentUser?.id
                            if (isReviewStatus(item.status) && !isSelfCreated && (canVerify || canApprove || canReject)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (canVerify && !item.status.equals("VERIFIED", true)) {
                                        OutlinedButton(
                                            onClick = {
                                                when (item.type) {
                                                    "INCOME" -> viewModel.verifyIncome(item.id)
                                                    "EXPENSE" -> viewModel.verifyExpense(item.id)
                                                    "CONTRIBUTION" -> viewModel.verifyContribution(item.id)
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Verify", fontSize = 12.sp) }
                                    }
                                    if (canReject) {
                                        OutlinedButton(
                                            onClick = { rejectTarget = item },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
                                        ) { Text(strings.reject, fontSize = 12.sp) }
                                    }
                                    if (canApprove) {
                                        Button(
                                            onClick = {
                                                when (item.type) {
                                                    "INCOME" -> viewModel.approveIncome(item.id)
                                                    "EXPENSE" -> viewModel.approveExpense(item.id)
                                                    "CONTRIBUTION" -> viewModel.approveContribution(item.id)
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                                        ) { Text(strings.approve, fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Controller Workspace Quick Actions
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(strings.controllerWorkspace, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                    ManagementActionHorizontal(strings.pendingApprovals, strings.approveOrRejectItems, Icons.AutoMirrored.Filled.FactCheck, WarningOrange) {
                        onNavigate(Screen.Approvals.route)
                    }
                    ManagementActionHorizontal(strings.transactions, strings.viewLedger, Icons.AutoMirrored.Filled.ReceiptLong, ControllerCrimson) {
                        onNavigate(Screen.Transactions.route)
                    }
                    ManagementActionHorizontal(strings.reports, strings.financialStatements, Icons.Default.Assessment, SuccessGreen) {
                        onNavigate(Screen.Reports.route)
                    }
                    ManagementActionHorizontal(strings.auditTrail, strings.viewActivityLog, Icons.Default.History, InfoBlue) {
                        onNavigate(Screen.AuditLogs.route)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    }
}
