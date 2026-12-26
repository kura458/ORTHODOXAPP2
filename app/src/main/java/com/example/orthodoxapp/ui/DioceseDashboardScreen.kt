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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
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
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.ui.components.SimpleBarChart
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.util.LocalAppStrings
import com.example.orthodoxapp.utils.AppPermissions
import com.example.orthodoxapp.utils.Constants
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DioceseBg = Color(0xFF0F172A)
private val DioceseCard = Color(0xFF1E293B)
private val DioceseCardBorder = Color(0xFF334155)
private val DioceseCyan = Color(0xFF22D3EE)
private val DioceseSky = Color(0xFF38BDF8)
private val DioceseGreen = Color(0xFF10B981)
private val DioceseRose = Color(0xFFF43F5E)
private val DioceseAmber = Color(0xFFF59E0B)
private val DioceseText = Color(0xFFF8FAFC)
private val DioceseMuted = Color(0xFF94A3B8)

private data class DioceseRecentTx(
    val id: Long,
    val type: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val status: String,
    val date: Long,
    val isIncome: Boolean
)

private data class WoredaPerformanceRow(
    val woredaOrg: OrganizationEntity,
    val churchCount: Int,
    val approvedIncome: Double,
    val approvedExpense: Double,
    val pendingCount: Int
) {
    val netBalance: Double get() = approvedIncome - approvedExpense
}

private data class DioceseMenuItem(
    val label: String,
    val icon: ImageVector,
    val route: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DioceseDashboardScreen(
    viewModel: FinancialViewModel,
    modifier: Modifier = Modifier,
    overrideDioceseId: Long? = null,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {
        viewModel.logout()
        onNavigate(Screen.Login.route)
    }
) {
    val churches by viewModel.churches.collectAsState(initial = emptyList())
    val incomes by viewModel.income.collectAsState(initial = emptyList())
    val expenses by viewModel.expenses.collectAsState(initial = emptyList())
    val dioceses by viewModel.dioceses.collectAsState(initial = emptyList())
    val organizations by viewModel.organizations.collectAsState(initial = emptyList())
    val users by viewModel.users.collectAsState(initial = emptyList())
    val notifications by viewModel.notifications.collectAsState(initial = emptyList())
    val user by viewModel.currentUser.collectAsState(initial = null)
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val strings = LocalAppStrings.current
    val isAmh = strings.profile != "Profile"

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    var searchQuery by remember { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val effectiveDioceseId = overrideDioceseId ?: user?.dioceseId
    val dioceseOrg = remember(organizations, effectiveDioceseId, user) {
        organizations.find {
            it.organizationType == OrganizationTypes.DIOCESE &&
                ((effectiveDioceseId != null && it.legacyDioceseId == effectiveDioceseId) ||
                    (overrideDioceseId == null && it.id == user?.organizationId))
        }
    }
    val currentDiocese = remember(dioceses, effectiveDioceseId) {
        dioceses.find { it.id == effectiveDioceseId }
    }
    val currentDioceseName = currentDiocese?.name ?: dioceseOrg?.name ?: user?.organizationName
        ?: if (isAmh) "ሀገረ ስብከቴ" else "My Diocese"
    val dioceseLocation = currentDiocese?.location ?: dioceseOrg?.location ?: "Ethiopia"
    val dioceseStatus = dioceseOrg?.status ?: "ACTIVE"

    val woredasInDiocese = remember(organizations, dioceseOrg, effectiveDioceseId) {
        organizations.filter {
            it.organizationType == OrganizationTypes.WOREDA &&
                ((dioceseOrg?.id != null && it.parentOrganizationId == dioceseOrg.id) ||
                    (effectiveDioceseId != null && it.legacyDioceseId == effectiveDioceseId))
        }
    }
    val woredaOrgIds = remember(woredasInDiocese) { woredasInDiocese.map { it.id }.toSet() }
    val woredaLegacyIds = remember(woredasInDiocese) { woredasInDiocese.mapNotNull { it.legacyIntermediateUnitId }.toSet() }

    val churchesInThisDiocese = remember(churches, effectiveDioceseId, woredaLegacyIds) {
        if (effectiveDioceseId != null) {
            churches.filter {
                it.dioceseId == effectiveDioceseId ||
                    (it.intermediateUnitId != null && it.intermediateUnitId in woredaLegacyIds)
            }
        } else {
            churches
        }
    }
    val churchIds = remember(churchesInThisDiocese) { churchesInThisDiocese.map { it.id }.toSet() }

    val localChurchOrgs = remember(organizations, woredaOrgIds, dioceseOrg, effectiveDioceseId) {
        organizations.filter {
            it.organizationType == OrganizationTypes.LOCAL_CHURCH &&
                (it.parentOrganizationId in woredaOrgIds ||
                    (dioceseOrg?.id != null && it.parentOrganizationId == dioceseOrg.id) ||
                    (effectiveDioceseId != null && it.legacyDioceseId == effectiveDioceseId))
        }
    }
    val localChurchCount = maxOf(churchesInThisDiocese.size, localChurchOrgs.size)

    val scopedOrgIds = remember(dioceseOrg, woredaOrgIds, localChurchOrgs) {
        buildSet {
            dioceseOrg?.id?.let { add(it) }
            addAll(woredaOrgIds)
            addAll(localChurchOrgs.map { it.id })
        }
    }

    val filteredIncomes = remember(incomes, churchIds, effectiveDioceseId) {
        incomes.filter { effectiveDioceseId == null || it.churchId in churchIds }
    }
    val filteredExpenses = remember(expenses, churchIds, effectiveDioceseId) {
        expenses.filter { effectiveDioceseId == null || it.churchId in churchIds }
    }

    val approvedIncome = remember(filteredIncomes) {
        filteredIncomes.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    }
    val approvedExpense = remember(filteredExpenses) {
        filteredExpenses.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    }
    val availableBalance = approvedIncome - approvedExpense

    val pendingIncomes = remember(filteredIncomes, user) {
        filteredIncomes.filter {
            (it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) || it.status.equals("VERIFIED", true)) &&
                it.createdBy != user?.id
        }
    }
    val pendingExpenses = remember(filteredExpenses, user) {
        filteredExpenses.filter {
            (it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) || it.status.equals("VERIFIED", true)) &&
                it.requestedBy != user?.id
        }
    }
    val pendingCount = pendingIncomes.size + pendingExpenses.size
    val pendingTotal = pendingIncomes.sumOf { it.amount.toDouble() } + pendingExpenses.sumOf { it.amount.toDouble() }

    val dioceseMembers = remember(users, effectiveDioceseId, churchIds) {
        users.filter {
            it.roleId == Constants.ROLE_MEMBER &&
                (effectiveDioceseId == null || it.dioceseId == effectiveDioceseId || it.churchId in churchIds)
        }
    }
    val activeMembersCount = dioceseMembers.count { it.status.equals("ACTIVE", ignoreCase = true) }
    val inactiveMembersCount = dioceseMembers.count { !it.status.equals("ACTIVE", ignoreCase = true) }
    val staffCount = remember(users, effectiveDioceseId, dioceseOrg, woredaOrgIds) {
        users.count {
            it.roleId != Constants.ROLE_MEMBER &&
                (effectiveDioceseId == null || it.dioceseId == effectiveDioceseId ||
                    it.organizationId == dioceseOrg?.id || it.organizationId in woredaOrgIds)
        }
    }

    val woredaPerformance = remember(woredasInDiocese, localChurchOrgs, churchesInThisDiocese, filteredIncomes, filteredExpenses, searchQuery) {
        val rows = woredasInDiocese.map { woredaOrg ->
            val childChurchOrgs = localChurchOrgs.filter { it.parentOrganizationId == woredaOrg.id }
            val legacyWoredaId = woredaOrg.legacyIntermediateUnitId
            val legacyChurches = if (legacyWoredaId != null) {
                churchesInThisDiocese.filter { it.intermediateUnitId == legacyWoredaId }
            } else emptyList()

            val wChurchIds = buildSet {
                childChurchOrgs.mapNotNull { it.legacyChurchId }.forEach { add(it) }
                legacyChurches.forEach { add(it.id) }
            }
            val wOrgIds = buildSet {
                add(woredaOrg.id)
                childChurchOrgs.forEach { add(it.id) }
            }
            val wIncomes = filteredIncomes.filter { it.churchId in wChurchIds }
            val wExpenses = filteredExpenses.filter { it.churchId in wChurchIds }
            WoredaPerformanceRow(
                woredaOrg = woredaOrg,
                churchCount = maxOf(childChurchOrgs.size, legacyChurches.size),
                approvedIncome = wIncomes.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() },
                approvedExpense = wExpenses.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() },
                pendingCount = wIncomes.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) } +
                    wExpenses.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) }
            )
        }
        if (searchQuery.isBlank()) rows else rows.filter { it.woredaOrg.name.contains(searchQuery, ignoreCase = true) }
    }

    val recentTransactions = remember(filteredIncomes, filteredExpenses, searchQuery) {
        val all = buildList {
            filteredIncomes.forEach {
                add(
                    DioceseRecentTx(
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
            filteredExpenses.forEach {
                add(
                    DioceseRecentTx(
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
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.subtitle.contains(searchQuery, ignoreCase = true)
        }
        filtered.take(6)
    }

    val canApprove = remember { canApproveInApprovalsUi(UserRole.ADMIN) }
    val canReject = remember { canRejectInApprovalsUi(UserRole.ADMIN) }

    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.2f", amount)}" }
    val formatCompact = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.0f", amount)}" }

    val navMenuItems = remember(strings, isAmh, effectiveDioceseId) {
        buildList {
            add(DioceseMenuItem(strings.dashboard, Icons.Default.Dashboard, Screen.DioceseDashboard.baseRoute))
            if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                add(DioceseMenuItem(if (isAmh) "የድርጅት አስተዳደር" else "Organization Management", Icons.Default.AccountTree, Screen.OrgManagement.route))
                add(DioceseMenuItem(if (isAmh) "ወረዳ አስተዳደር" else "Woreda Management", Icons.Default.Lan, Screen.AddOrganization.createRoute("Woreda", 0L)))
                add(DioceseMenuItem(if (isAmh) "አጥቢያ ቤተ ክርስቲያን" else "Local Church Management", Icons.Default.Church, Screen.AddOrganization.createRoute("Church", 0L)))
            }
            if (hasAdminPermission(AppPermissions.MANAGE_USERS)) {
                add(DioceseMenuItem(if (isAmh) "ሰራተኞች እና ሚናዎች" else "User & Role Management", Icons.Default.Group, Screen.Users.route))
                add(DioceseMenuItem(if (isAmh) "የምዕመናን አስተዳደር" else "Member Management", Icons.Default.People, Screen.Members.route))
            }
            add(DioceseMenuItem(if (isAmh) "የገንዘብ አጠቃላይ እይታ" else "Financial Overview", Icons.Default.AccountBalance, Screen.Reports.route))
            add(DioceseMenuItem(if (isAmh) "የገቢ አስተዳደር" else "Income Management", Icons.AutoMirrored.Filled.TrendingUp, Screen.Income.route))
            add(DioceseMenuItem(if (isAmh) "የወጪ አስተዳደር" else "Expense Management", Icons.AutoMirrored.Filled.TrendingDown, Screen.Expense.route))
            if (hasAdminPermission(AppPermissions.APPROVE_TRANSACTIONS)) {
                add(DioceseMenuItem(if (isAmh) "ማጽደቂያዎች" else "Approval Management", Icons.AutoMirrored.Filled.FactCheck, Screen.Approvals.route))
            }
            add(DioceseMenuItem(if (isAmh) "የፋይናንስ ሪፖርቶች" else "Financial Reports", Icons.Default.Assessment, Screen.Reports.route))
            add(DioceseMenuItem(if (isAmh) "የኦዲት መዝገብ" else "Audit Logs", Icons.Default.Security, Screen.AuditLogs.route))
            add(DioceseMenuItem(strings.notifications, Icons.Default.Notifications, Screen.Notifications.createRoute()))
            add(DioceseMenuItem(strings.settings, Icons.Default.Settings, Screen.Settings.route))
            add(DioceseMenuItem(strings.profile, Icons.Default.Person, Screen.Profile.route))
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = DioceseCard,
                drawerContentColor = DioceseText
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(currentDioceseName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = DioceseText)
                    Text(
                        if (isAmh) "የሀገረ ስብከት አስተዳዳሪ ምናሌ" else "DIOCESE ADMIN MENU",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = DioceseCyan,
                        letterSpacing = 1.sp
                    )
                }
                HorizontalDivider(color = DioceseCardBorder)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(navMenuItems) { item ->
                        NavigationDrawerItem(
                            label = { Text(item.label, color = DioceseText, fontSize = 14.sp) },
                            icon = { Icon(item.icon, contentDescription = null, tint = DioceseSky) },
                            selected = item.route == Screen.DioceseDashboard.baseRoute,
                            onClick = {
                                scope.launch { drawerState.close() }
                                if (item.route != Screen.DioceseDashboard.baseRoute) {
                                    onNavigate(item.route)
                                }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = DioceseSky.copy(alpha = 0.15f),
                                unselectedContainerColor = Color.Transparent
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
                HorizontalDivider(color = DioceseCardBorder)
                NavigationDrawerItem(
                    label = { Text(strings.signOut, color = DioceseRose, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = DioceseRose) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onLogout()
                    },
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = DioceseBg,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu", tint = DioceseText)
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = currentDioceseName,
                                fontWeight = FontWeight.Black,
                                color = DioceseText,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$dioceseLocation • $dioceseStatus",
                                fontSize = 11.sp,
                                color = DioceseCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.refreshData() }) {
                            if (isRefreshing) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = DioceseCyan, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = DioceseText)
                            }
                        }
                        IconButton(onClick = { onNavigate(Screen.Notifications.createRoute()) }) {
                            BadgedBox(badge = {
                                val badgeCount = pendingCount + notifications.count { !it.isRead }
                                if (badgeCount > 0) Badge(containerColor = DioceseRose) { Text(badgeCount.toString(), color = Color.White) }
                            }) {
                                Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = DioceseText)
                            }
                        }
                        var showMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = DioceseText)
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(strings.settings) },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = { showMenu = false; onNavigate(Screen.Settings.route) }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.profile) },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    onClick = { showMenu = false; onNavigate(Screen.Profile.route) }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.signOut) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                    onClick = { showMenu = false; onLogout() }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DioceseBg)
                )
            },
            bottomBar = {
                RoleNavigationBar(
                    role = UserRole.ADMIN,
                    organizationType = OrganizationTypes.DIOCESE,
                    currentRoute = Screen.DioceseDashboard.baseRoute,
                    onNavigate = onNavigate
                )
            },
            floatingActionButton = {
                if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                    FloatingActionButton(
                        onClick = { onNavigate(Screen.AddOrganization.createRoute("Woreda", 0L)) },
                        containerColor = DioceseCyan,
                        contentColor = DioceseBg,
                        shape = CircleShape
                    ) {
                        Icon(Icons.Default.Add, contentDescription = if (isAmh) "ወረዳ ጨምር" else "Add Woreda")
                    }
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(DioceseBg),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                if (isAmh) "ወረዳዎችን ወይም ግብይቶችን ይፈልጉ..." else "Search woredas or transactions...",
                                color = DioceseMuted,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DioceseCyan) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = DioceseMuted)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = DioceseCard,
                            unfocusedContainerColor = DioceseCard,
                            focusedBorderColor = DioceseCyan,
                            unfocusedBorderColor = DioceseCardBorder,
                            focusedTextColor = DioceseText,
                            unfocusedTextColor = DioceseText
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 1. CONSOLIDATED DIOCESE TREASURY CARD (FINANCE & GIVING)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = DioceseCard),
                        border = BorderStroke(1.dp, DioceseCardBorder)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = DioceseCyan, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (isAmh) "የተጣራ ቀሪ ሂሳብ" else "AVAILABLE BALANCE",
                                        color = DioceseCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                                Surface(
                                    color = DioceseGreen.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        dioceseStatus,
                                        color = DioceseGreen,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = formatEtb(availableBalance),
                                color = DioceseText,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.clickable { onNavigate(Screen.Reports.route) }
                            )
                            HorizontalDivider(color = DioceseCardBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DioceseMetricTile(
                                    label = if (isAmh) "ጠቅላላ ገቢ" else "Total Income",
                                    value = formatCompact(approvedIncome),
                                    accent = DioceseGreen,
                                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onNavigate(Screen.Income.route) }
                                )
                                DioceseMetricTile(
                                    label = if (isAmh) "ጠቅላላ ወጪ" else "Total Expenses",
                                    value = formatCompact(approvedExpense),
                                    accent = DioceseRose,
                                    icon = Icons.AutoMirrored.Filled.TrendingDown,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onNavigate(Screen.Expense.route) }
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(Screen.Approvals.route) },
                                color = DioceseAmber.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, DioceseAmber.copy(alpha = 0.3f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.HourglassTop, contentDescription = null, tint = DioceseAmber, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            if (isAmh) "ማጽደቂያ የሚጠብቁ ($pendingCount)" else "Pending Approvals ($pendingCount)",
                                            color = DioceseAmber,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                    Text(formatCompact(pendingTotal), color = DioceseAmber, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // 2. PEOPLE & ORGANIZATION MANAGEMENT CARD
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = DioceseCard),
                        border = BorderStroke(1.dp, DioceseCardBorder)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (isAmh) "ሰዎች እና መዋቅር" else "PEOPLE & STRUCTURE",
                                    color = DioceseText,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    letterSpacing = 0.8.sp
                                )
                                TextButton(onClick = { onNavigate(Screen.OrgManagement.route) }) {
                                    Text(if (isAmh) "አስተዳድር" else "Manage", color = DioceseCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DioceseCountCard(
                                    label = if (isAmh) "ወረዳዎች" else "Woredas",
                                    count = woredasInDiocese.size,
                                    accent = DioceseCyan,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onNavigate(Screen.OrgManagement.route) }
                                )
                                DioceseCountCard(
                                    label = if (isAmh) "አጥቢያዎች" else "Churches",
                                    count = localChurchCount,
                                    accent = DioceseSky,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onNavigate(Screen.OrgManagement.route) }
                                )
                                DioceseCountCard(
                                    label = if (isAmh) "ምዕመናን" else "Members",
                                    count = dioceseMembers.size,
                                    accent = DioceseGreen,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onNavigate(Screen.Members.route) }
                                )
                            }
                            // Active vs Inactive Member bar
                            val totalMem = dioceseMembers.size.coerceAtLeast(1)
                            val activeFraction = activeMembersCount.toFloat() / totalMem.toFloat()
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        if (isAmh) "ንቁ ምዕመናን: $activeMembersCount" else "Active: $activeMembersCount",
                                        color = DioceseGreen,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        if (isAmh) "ያልነቁ: $inactiveMembersCount • ሰራተኞች: $staffCount"
                                        else "Inactive: $inactiveMembersCount • Staff: $staffCount",
                                        color = DioceseMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(DioceseCardBorder)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(activeFraction.coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(DioceseGreen)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. PENDING APPROVALS PREVIEW
                if (pendingIncomes.isNotEmpty() || pendingExpenses.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isAmh) "ማጽደቂያ የሚጠብቁ" else "Pending Approvals",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = DioceseText
                            )
                            TextButton(onClick = { onNavigate(Screen.Approvals.route) }) {
                                Text(strings.viewAllApprovals, color = DioceseCyan)
                            }
                        }
                    }
                    items(pendingIncomes.take(2), key = { "p_inc_${it.id}" }) { record ->
                        val churchName = churches.find { it.id == record.churchId }?.name
                            ?: if (isAmh) "አጥቢያ" else "Local Church"
                        DiocesePendingApprovalCard(
                            title = record.source,
                            subtitle = "$churchName • ${record.category ?: "Income"}",
                            amountText = formatCompact(record.amount.toDouble()),
                            canApprove = canApprove,
                            canReject = canReject,
                            approveLabel = strings.approve,
                            rejectLabel = strings.reject,
                            onApprove = { viewModel.approveIncome(record.id) },
                            onReject = { viewModel.rejectIncome(record.id) },
                            onOpen = { onNavigate(Screen.Approvals.route) }
                        )
                    }
                    items(pendingExpenses.take(2), key = { "p_exp_${it.id}" }) { record ->
                        val churchName = churches.find { it.id == record.churchId }?.name
                            ?: if (isAmh) "አጥቢያ" else "Local Church"
                        DiocesePendingApprovalCard(
                            title = record.recipient ?: record.category,
                            subtitle = "$churchName • ${record.category}",
                            amountText = formatCompact(record.amount.toDouble()),
                            canApprove = canApprove,
                            canReject = canReject,
                            approveLabel = strings.approve,
                            rejectLabel = strings.reject,
                            onApprove = { viewModel.approveExpense(record.id) },
                            onReject = { viewModel.rejectExpense(record.id) },
                            onOpen = { onNavigate(Screen.Approvals.route) }
                        )
                    }
                }

                // 4. WOREDA PERFORMANCE
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isAmh) "የወረዳዎች አፈጻጸም (${woredaPerformance.size})" else "Woreda Performance (${woredaPerformance.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = DioceseText
                        )
                        TextButton(onClick = { onNavigate(Screen.OrgManagement.route) }) {
                            Text(if (isAmh) "ሁሉም" else "View All", color = DioceseCyan)
                        }
                    }
                }
                if (woredaPerformance.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(Screen.AddOrganization.createRoute("Woreda", 0L)) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = DioceseCard),
                            border = BorderStroke(1.dp, DioceseCardBorder)
                        ) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lan, contentDescription = null, tint = DioceseCyan)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    if (isAmh) "ምንም ወረዳ አልተገኘም። አዲስ ወረዳ ለመጨመር ይንኩ።"
                                    else "No Woredas found in this Diocese. Tap to add a Woreda.",
                                    color = DioceseMuted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    items(woredaPerformance, key = { "w_${it.woredaOrg.id}" }) { row ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(Screen.OrgManagement.route) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = DioceseCard),
                            border = BorderStroke(1.dp, DioceseCardBorder)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.woredaOrg.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = DioceseText)
                                        Text(
                                            if (isAmh) "${row.churchCount} አጥቢያዎች • ${row.woredaOrg.status}"
                                            else "${row.churchCount} Churches • ${row.woredaOrg.status}",
                                            fontSize = 12.sp,
                                            color = DioceseMuted
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(formatCompact(row.netBalance), fontWeight = FontWeight.Black, color = DioceseCyan, fontSize = 14.sp)
                                        if (row.pendingCount > 0) {
                                            Text(
                                                if (isAmh) "${row.pendingCount} በመጠባበቅ ላይ" else "${row.pendingCount} pending",
                                                color = DioceseAmber,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${if (isAmh) "ገቢ" else "In"}: ${formatCompact(row.approvedIncome)}",
                                        color = DioceseGreen,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        "${if (isAmh) "ወጪ" else "Out"}: ${formatCompact(row.approvedExpense)}",
                                        color = DioceseRose,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. MONTH-WISE REVENUE CHART (REAL DATA)
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = DioceseCard),
                        border = BorderStroke(1.dp, DioceseCardBorder)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        if (isAmh) "ወርሃዊ የገቢ አፈጻጸም" else "Month-wise Revenue",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp,
                                        color = DioceseText
                                    )
                                    Text(
                                        if (isAmh) "መስከረም - ነሐሴ (የጸደቀ)" else "Sep - Aug (Approved)",
                                        fontSize = 12.sp,
                                        color = DioceseMuted
                                    )
                                }
                                IconButton(onClick = { onNavigate(Screen.Reports.route) }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Reports", tint = DioceseCyan)
                                }
                            }
                            val months = listOf("Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug")
                            val monthlyData = FloatArray(12)
                            filteredIncomes.filter { it.status.equals("APPROVED", true) }.forEach { record ->
                                val cal = Calendar.getInstance().apply { timeInMillis = record.date }
                                val index = (cal.get(Calendar.MONTH) + 4) % 12
                                monthlyData[index] += record.amount.toFloat()
                            }
                            val barColors = monthlyData.indices.map { i ->
                                if (i == 0 || monthlyData[i] >= monthlyData[i - 1]) DioceseCyan else DioceseSky.copy(alpha = 0.55f)
                            }
                            Box(modifier = Modifier.height(180.dp).fillMaxWidth()) {
                                SimpleBarChart(
                                    data = monthlyData.toList(),
                                    labels = months,
                                    barColors = barColors,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // 6. RECENT TRANSACTIONS
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isAmh) "የቅርብ ጊዜ ግብይቶች" else "Recent Transactions",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = DioceseText
                        )
                        TextButton(onClick = { onNavigate(Screen.Transactions.route) }) {
                            Text(if (isAmh) "ሁሉንም እይ" else "See All", color = DioceseCyan)
                        }
                    }
                }
                if (recentTransactions.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = DioceseCard),
                            border = BorderStroke(1.dp, DioceseCardBorder)
                        ) {
                            Text(
                                if (isAmh) "ምንም ግብይት አልተገኘም" else "No recent transactions found.",
                                color = DioceseMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(recentTransactions, key = { "${it.type}_${it.id}" }) { tx ->
                        val dateText = remember(tx.date) {
                            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(tx.date))
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(Screen.Receipt.createRoute(tx.type, tx.id)) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = DioceseCard),
                            border = BorderStroke(1.dp, DioceseCardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = (if (tx.isIncome) DioceseGreen else DioceseRose).copy(alpha = 0.16f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        if (tx.isIncome) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                        contentDescription = null,
                                        tint = if (tx.isIncome) DioceseGreen else DioceseRose,
                                        modifier = Modifier.padding(9.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, fontWeight = FontWeight.Bold, color = DioceseText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${tx.subtitle} • $dateText • ${tx.status}", color = DioceseMuted, fontSize = 11.sp)
                                }
                                Text(
                                    "${if (tx.isIncome) "+" else "-"}${formatCompact(tx.amount)}",
                                    fontWeight = FontWeight.Black,
                                    color = if (tx.isIncome) DioceseGreen else DioceseRose,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // 7. NOTIFICATIONS
                if (notifications.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.notifications, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = DioceseText)
                            TextButton(onClick = { onNavigate(Screen.Notifications.createRoute()) }) {
                                Text(if (isAmh) "ሁሉም" else "View All", color = DioceseCyan)
                            }
                        }
                    }
                    items(notifications.take(3), key = { "n_${it.id}" }) { n ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(Screen.Notifications.createRoute()) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = DioceseCard),
                            border = BorderStroke(1.dp, DioceseCardBorder)
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = DioceseAmber, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(n.title, fontWeight = FontWeight.Bold, color = DioceseText, fontSize = 13.sp)
                                    Text(n.message, color = DioceseMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // 8. DIOCESE ADMIN WORKSPACE / NAVIGATION GRID
                item {
                    Text(
                        if (isAmh) "ፈጣን አገልግሎቶች" else "Diocese Admin Workspace",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = DioceseText
                    )
                    Spacer(Modifier.height(10.dp))
                    val workspaceItems = navMenuItems.filter { it.route != Screen.DioceseDashboard.baseRoute }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        workspaceItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { item ->
                                    Card(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onNavigate(item.route) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = DioceseCard),
                                        border = BorderStroke(1.dp, DioceseCardBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(item.icon, contentDescription = null, tint = DioceseCyan, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                item.label,
                                                color = DioceseText,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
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
private fun DioceseMetricTile(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        color = accent.copy(alpha = 0.1f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, color = DioceseMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(value, color = accent, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DioceseCountCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        color = DioceseBg.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, DioceseCardBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(count.toString(), color = accent, fontWeight = FontWeight.Black, fontSize = 22.sp)
            Text(label, color = DioceseMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DiocesePendingApprovalCard(
    title: String,
    subtitle: String,
    amountText: String,
    canApprove: Boolean,
    canReject: Boolean,
    approveLabel: String,
    rejectLabel: String,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onOpen: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DioceseCard),
        border = BorderStroke(1.dp, DioceseAmber.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = DioceseAmber.copy(alpha = 0.16f), modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = DioceseAmber, modifier = Modifier.padding(9.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, color = DioceseText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = DioceseMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(amountText, fontWeight = FontWeight.Black, color = DioceseText, fontSize = 15.sp)
            }
            if (canApprove || canReject) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canReject) {
                        OutlinedButton(
                            onClick = onReject,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DioceseRose),
                            border = BorderStroke(1.dp, DioceseRose.copy(alpha = 0.4f))
                        ) {
                            Text(rejectLabel)
                        }
                    }
                    if (canApprove) {
                        Button(
                            onClick = onApprove,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = DioceseGreen, contentColor = Color.White)
                        ) {
                            Text(approveLabel)
                        }
                    }
                }
            }
        }
    }
}
