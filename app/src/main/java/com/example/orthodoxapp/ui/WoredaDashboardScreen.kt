package com.example.orthodoxapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.OrganizationEntity
import com.example.orthodoxapp.data.model.OrganizationTypes
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.ui.components.*
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.util.LocalAppStrings
import com.example.orthodoxapp.utils.AppPermissions
import com.example.orthodoxapp.utils.Constants
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private val WoredaHeaderColor = Color(0xFF0F3D3E)
private val WoredaAccent = Color(0xFF10B981)

private data class WoredaMenuItem(
    val label: String,
    val icon: ImageVector,
    val route: String
)

private data class WoredaChurchPerf(
    val org: OrganizationEntity,
    val approvedIncome: Double,
    val approvedExpense: Double,
    val pendingCount: Int,
    val churchIdForDetail: Long?
) {
    val netBalance: Double get() = approvedIncome - approvedExpense
}

private data class WoredaRecentTx(
    val id: Long,
    val type: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val status: String,
    val date: Long,
    val isIncome: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WoredaDashboardScreen(
    viewModel: FinancialViewModel,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val organizations by viewModel.organizations.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val users by viewModel.users.collectAsState()
    val incomes by viewModel.income.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()
    val strings = LocalAppStrings.current
    val isAmh = strings.profile != "Profile"

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    var searchQuery by remember { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val woredaId = currentUser?.organizationId
    val woredaOrg = remember(organizations, woredaId) {
        organizations.find { it.id == woredaId && it.organizationType.equals(OrganizationTypes.WOREDA, true) }
    }
    val woredaName = woredaOrg?.name ?: currentUser?.organizationName
        ?: if (isAmh) "ወረዳ ቤተ ክህነት" else "Woreda Betekihinet"
    val woredaStatus = woredaOrg?.status ?: "ACTIVE"

    val localChurchOrgs = remember(organizations, woredaId) {
        organizations.filter {
            it.organizationType.equals(OrganizationTypes.LOCAL_CHURCH, ignoreCase = true) &&
                (woredaId == null || it.parentOrganizationId == woredaId)
        }
    }
    val localChurchIds = remember(localChurchOrgs, churches) {
        val fromOrgs = localChurchOrgs.mapNotNull { it.legacyChurchId ?: it.id }.toSet()
        if (fromOrgs.isNotEmpty()) fromOrgs else churches.map { it.id }.toSet()
    }

    val scopedIncomes = remember(incomes, localChurchIds) {
        incomes.filter { it.churchId in localChurchIds }
    }
    val scopedExpenses = remember(expenses, localChurchIds) {
        expenses.filter { it.churchId in localChurchIds }
    }

    val approvedIncome = remember(scopedIncomes) {
        scopedIncomes.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    }
    val approvedExpense = remember(scopedExpenses) {
        scopedExpenses.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    }
    val availableBalance = approvedIncome - approvedExpense

    val pendingIncomes = remember(scopedIncomes, currentUser) {
        scopedIncomes.filter {
            (it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) || it.status.equals("VERIFIED", true)) &&
                it.createdBy != currentUser?.id
        }
    }
    val pendingExpenses = remember(scopedExpenses, currentUser) {
        scopedExpenses.filter {
            (it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) || it.status.equals("VERIFIED", true)) &&
                it.requestedBy != currentUser?.id
        }
    }
    val pendingCount = pendingIncomes.size + pendingExpenses.size
    val unsyncedCount = remember(scopedIncomes, scopedExpenses) {
        scopedIncomes.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) } +
            scopedExpenses.count { it.status.equals("LOCAL_DRAFT", true) || it.status.equals("PENDING_SYNC", true) }
    }

    val woredaMembers = remember(users, localChurchIds, woredaId) {
        users.filter {
            it.roleId == Constants.ROLE_MEMBER &&
                (it.churchId in localChurchIds || it.organizationId == woredaId || it.intermediateUnitId == woredaOrg?.legacyIntermediateUnitId)
        }
    }
    val activeMembers = woredaMembers.count { it.status.equals("ACTIVE", true) }
    val inactiveMembers = woredaMembers.count { !it.status.equals("ACTIVE", true) }

    val churchPerformance = remember(localChurchOrgs, scopedIncomes, scopedExpenses, searchQuery) {
        val rows = localChurchOrgs.map { org ->
            val targetId = org.legacyChurchId ?: org.id
            val cIn = scopedIncomes.filter { it.churchId == targetId }
            val cEx = scopedExpenses.filter { it.churchId == targetId }
            WoredaChurchPerf(
                org = org,
                approvedIncome = cIn.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() },
                approvedExpense = cEx.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() },
                pendingCount = cIn.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) } +
                    cEx.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) },
                churchIdForDetail = org.legacyChurchId
            )
        }
        if (searchQuery.isBlank()) rows else rows.filter { it.org.name.contains(searchQuery, ignoreCase = true) }
    }

    val recentTransactions = remember(scopedIncomes, scopedExpenses, searchQuery, isAmh) {
        val all = buildList {
            scopedIncomes.forEach {
                add(
                    WoredaRecentTx(
                        id = it.id,
                        type = "INCOME",
                        title = it.source,
                        subtitle = it.category ?: if (isAmh) "ገቢ" else "Income",
                        amount = it.amount.toDouble(),
                        status = it.status,
                        date = it.date,
                        isIncome = true
                    )
                )
            }
            scopedExpenses.forEach {
                add(
                    WoredaRecentTx(
                        id = it.id,
                        type = "EXPENSE",
                        title = it.recipient ?: it.category,
                        subtitle = it.category,
                        amount = it.amount.toDouble(),
                        status = it.status,
                        date = it.date,
                        isIncome = false
                    )
                )
            }
        }.sortedByDescending { it.date }
        val filtered = if (searchQuery.isBlank()) all else all.filter {
            it.title.contains(searchQuery, ignoreCase = true) || it.subtitle.contains(searchQuery, ignoreCase = true)
        }
        filtered.take(5)
    }

    val canApprove = remember { canApproveInApprovalsUi(UserRole.ADMIN) }
    val canReject = remember { canRejectInApprovalsUi(UserRole.ADMIN) }
    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.0f", amount)}" }

    val navMenuItems = remember(strings, isAmh) {
        buildList {
            add(WoredaMenuItem(strings.dashboard, Icons.Default.Dashboard, Screen.WoredaDashboard.route))
            if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                add(WoredaMenuItem(if (isAmh) "የድርጅት አስተዳደር" else "Organization Management", Icons.Default.AccountTree, Screen.OrgManagement.route))
                add(WoredaMenuItem(if (isAmh) "አጥቢያ አስተዳደር" else "Local Church Management", Icons.Default.Church, Screen.AddOrganization.createRoute("Church", 0L)))
            }
            if (hasAdminPermission(AppPermissions.MANAGE_USERS)) {
                add(WoredaMenuItem(if (isAmh) "ሰራተኞች እና ሚናዎች" else "User & Role Management", Icons.Default.Group, Screen.Users.route))
                add(WoredaMenuItem(if (isAmh) "የምዕመናን አስተዳደር" else "Member Management", Icons.Default.People, Screen.Members.route))
            }
            add(WoredaMenuItem(if (isAmh) "የገንዘብ አጠቃላይ እይታ" else "Financial Overview", Icons.Default.AccountBalance, Screen.Reports.route))
            add(WoredaMenuItem(if (isAmh) "የገቢ አስተዳደር" else "Income Management", Icons.AutoMirrored.Filled.TrendingUp, Screen.Income.route))
            add(WoredaMenuItem(if (isAmh) "የወጪ አስተዳደር" else "Expense Management", Icons.AutoMirrored.Filled.TrendingDown, Screen.Expense.route))
            if (hasAdminPermission(AppPermissions.APPROVE_TRANSACTIONS)) {
                add(WoredaMenuItem(if (isAmh) "ማጽደቂያዎች" else "Approval Management", Icons.AutoMirrored.Filled.FactCheck, Screen.Approvals.route))
            }
            add(WoredaMenuItem(if (isAmh) "የፋይናንስ ሪፖርቶች" else "Financial Reports", Icons.Default.Assessment, Screen.Reports.route))
            add(WoredaMenuItem(if (isAmh) "የኦዲት መዝገብ" else "Audit Logs", Icons.Default.Security, Screen.AuditLogs.route))
            add(WoredaMenuItem(strings.notifications, Icons.Default.Notifications, Screen.Notifications.createRoute()))
            add(WoredaMenuItem(strings.settings, Icons.Default.Settings, Screen.Settings.route))
            add(WoredaMenuItem(strings.profile, Icons.Default.Person, Screen.Profile.route))
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(woredaName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = WoredaHeaderColor)
                    Text(strings.woredaAdminSubtitle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = WoredaAccent)
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(navMenuItems) { item ->
                        NavigationDrawerItem(
                            label = { Text(item.label, fontSize = 14.sp) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            selected = item.route == Screen.WoredaDashboard.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                if (item.route != Screen.WoredaDashboard.route) onNavigate(item.route)
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(
                    label = { Text(strings.signOut, color = ErrorRed, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = ErrorRed) },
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
                            Text(woredaName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = PureLinen, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${strings.woredaAdminSubtitle} • $woredaStatus", style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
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
                            val badgeTotal = pendingCount + notifications.count { !it.isRead }
                            BadgedBox(badge = { if (badgeTotal > 0) Badge { Text(badgeTotal.toString()) } }) {
                                Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = PureLinen)
                            }
                        }
                        var showMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More", tint = PureLinen)
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(text = { Text(strings.profile) }, leadingIcon = { Icon(Icons.Default.Person, null) }, onClick = { showMenu = false; onNavigate(Screen.Profile.route) })
                                DropdownMenuItem(text = { Text(strings.settings) }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = { showMenu = false; onNavigate(Screen.Settings.route) })
                                DropdownMenuItem(text = { Text(strings.signOut) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) }, onClick = { showMenu = false; onLogout() })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = WoredaHeaderColor)
                )
            },
            bottomBar = {
                RoleNavigationBar(
                    role = UserRole.ADMIN,
                    organizationType = OrganizationTypes.WOREDA,
                    currentRoute = Screen.WoredaDashboard.route,
                    onNavigate = onNavigate
                )
            },
            floatingActionButton = {
                if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                    FloatingActionButton(
                        onClick = { onNavigate(Screen.AddOrganization.createRoute("Church", 0L)) },
                        containerColor = WoredaAccent,
                        contentColor = Color.White,
                        shape = CircleShape
                    ) {
                        Icon(Icons.Default.Add, contentDescription = if (isAmh) "አጥቢያ ጨምር" else "Add Church")
                    }
                }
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
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(if (isAmh) "አጥቢያ ወይም ግብይት ይፈልጉ..." else "Search churches or transactions...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, contentDescription = null) }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = SurfaceWhite, unfocusedContainerColor = SurfaceWhite),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Consolidated Treasury Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate(Screen.Reports.route) },
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = WoredaHeaderColor)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(if (isAmh) "የተጣራ ቀሪ ሂሳብ" else "AVAILABLE BALANCE", color = OrthodoxGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Surface(color = WoredaAccent.copy(alpha = 0.2f), shape = RoundedCornerShape(10.dp)) {
                                    Text(woredaStatus, color = WoredaAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                            Text(formatEtb(availableBalance), color = PureLinen, fontSize = 28.sp, fontWeight = FontWeight.Black)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AdminStatCard(strings.approvedIncomeLabel, formatEtb(approvedIncome), Icons.AutoMirrored.Filled.TrendingUp, SuccessGreen, Modifier.weight(1f)) {
                                    onNavigate(Screen.Income.route)
                                }
                                AdminStatCard(strings.approvedExpenseLabel, formatEtb(approvedExpense), Icons.AutoMirrored.Filled.TrendingDown, ErrorRed, Modifier.weight(1f)) {
                                    onNavigate(Screen.Expense.route)
                                }
                            }
                        }
                    }
                }

                // Churches, Members & Pending Approvals KPIs
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AdminStatCard(strings.localChurchesLabel, "${localChurchOrgs.size}", Icons.Default.Church, OrthodoxBlue, Modifier.weight(1f)) {
                            onNavigate(Screen.OrgManagement.route)
                        }
                        AdminStatCard(strings.members, "${woredaMembers.size}", Icons.Default.People, WoredaAccent, Modifier.weight(1f)) {
                            onNavigate(Screen.Members.route)
                        }
                        AdminStatCard(strings.pendingReviewsLabel, "$pendingCount", Icons.AutoMirrored.Filled.FactCheck, WarningOrange, Modifier.weight(1f)) {
                            onNavigate(Screen.Approvals.route)
                        }
                    }
                    if (woredaMembers.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        val frac = activeMembers.toFloat() / woredaMembers.size.coerceAtLeast(1).toFloat()
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = SurfaceWhite)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (isAmh) "ንቁ ምዕመናን: $activeMembers" else "Active Members: $activeMembers", color = SuccessGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(if (isAmh) "ያልነቁ: $inactiveMembers" else "Inactive: $inactiveMembers", color = TextSecondary, fontSize = 12.sp)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.LightGray.copy(alpha = 0.4f))) {
                                    Box(modifier = Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(SuccessGreen))
                                }
                            }
                        }
                    }
                }

                // Pending Approvals Preview
                if (pendingIncomes.isNotEmpty() || pendingExpenses.isNotEmpty()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.approvals, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                            TextButton(onClick = { onNavigate(Screen.Approvals.route) }) { Text(strings.viewAllApprovals) }
                        }
                    }
                    items(pendingIncomes.take(2), key = { "wi_${it.id}" }) { inc ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigate(Screen.Approvals.route) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                            border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(inc.source, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text(formatEtb(inc.amount.toDouble()), fontWeight = FontWeight.Black, color = SuccessGreen)
                                }
                                if (canApprove || canReject) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (canReject) OutlinedButton(onClick = { viewModel.rejectIncome(inc.id) }, modifier = Modifier.weight(1f)) { Text(strings.reject, color = ErrorRed) }
                                        if (canApprove) Button(onClick = { viewModel.approveIncome(inc.id) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)) { Text(strings.approve) }
                                    }
                                }
                            }
                        }
                    }
                }

                // Church Performance
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isAmh) "የአጥቢያዎች አፈጻጸም (${churchPerformance.size})" else "Church Performance (${churchPerformance.size})", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                        TextButton(onClick = { onNavigate(Screen.OrgManagement.route) }) { Text(if (isAmh) "ሁሉም" else "Manage") }
                    }
                }
                if (churchPerformance.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = if (isAmh) "ምንም አጥቢያ አልተገኘም" else "No Local Churches Found",
                            subtitle = if (isAmh) "በ$woredaName ስር ያሉ አጥቢያዎች እዚህ ይታያሉ።" else "Churches assigned under $woredaName will appear here after sync.",
                            icon = Icons.Default.Church
                        )
                    }
                } else {
                    items(churchPerformance, key = { it.org.id }) { row ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                val cid = row.churchIdForDetail
                                if (cid != null) onNavigate(Screen.ChurchDetail.createRoute(cid)) else onNavigate(Screen.OrgManagement.route)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Church, contentDescription = null, tint = OrthodoxBlue)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.org.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text("${row.org.location ?: "Local Church"} • ${row.org.status}", fontSize = 12.sp, color = TextSecondary)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(formatEtb(row.netBalance), fontWeight = FontWeight.Black, color = OrthodoxBlue, fontSize = 13.sp)
                                        if (row.pendingCount > 0) Text("${row.pendingCount} pending", color = WarningOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${if (isAmh) "ገቢ" else "Income"}: ${formatEtb(row.approvedIncome)}", color = SuccessGreen, fontSize = 11.sp)
                                    Text("${if (isAmh) "ወጪ" else "Expense"}: ${formatEtb(row.approvedExpense)}", color = ErrorRed, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                // Recent Transactions
                if (recentTransactions.isNotEmpty()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isAmh) "የቅርብ ጊዜ ግብይቶች" else "Recent Transactions", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                            TextButton(onClick = { onNavigate(Screen.Transactions.route) }) { Text(if (isAmh) "ሁሉም" else "See All") }
                        }
                    }
                    items(recentTransactions, key = { "${it.type}_${it.id}" }) { tx ->
                        val dateText = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(tx.date))
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigate(Screen.Receipt.createRoute(tx.type, tx.id)) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (tx.isIncome) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                    contentDescription = null,
                                    tint = if (tx.isIncome) SuccessGreen else ErrorRed
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${tx.subtitle} • $dateText • ${tx.status}", fontSize = 11.sp, color = TextSecondary)
                                }
                                Text("${if (tx.isIncome) "+" else "-"}${formatEtb(tx.amount)}", fontWeight = FontWeight.Bold, color = if (tx.isIncome) SuccessGreen else ErrorRed, fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Notifications
                if (notifications.isNotEmpty()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.notifications, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                            TextButton(onClick = { onNavigate(Screen.Notifications.createRoute()) }) { Text(if (isAmh) "ሁሉም" else "View All") }
                        }
                    }
                    items(notifications.take(2), key = { "wn_${it.id}" }) { n ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onNavigate(Screen.Notifications.createRoute()) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = WarningOrange, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(n.message, fontSize = 12.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Workspace Grid
                item {
                    Text(strings.woredaMonitoring, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    val workspaceItems = navMenuItems.filter { it.route != Screen.WoredaDashboard.route }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        workspaceItems.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { item ->
                                    Card(
                                        modifier = Modifier.weight(1f).clickable { onNavigate(item.route) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(item.icon, contentDescription = null, tint = WoredaHeaderColor, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(item.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
