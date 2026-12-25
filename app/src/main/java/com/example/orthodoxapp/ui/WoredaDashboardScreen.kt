package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Logout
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
import java.util.Locale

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
    val incomes by viewModel.income.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()

    val woredaId = currentUser?.organizationId
    val woredaName = currentUser?.organizationName ?: "Woreda Betekihinet"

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
        incomes.filter { it.churchId == null || it.churchId in localChurchIds }
    }
    val scopedExpenses = remember(expenses, localChurchIds) {
        expenses.filter { it.churchId == null || it.churchId in localChurchIds }
    }

    val approvedIncome = scopedIncomes.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    val approvedExpense = scopedExpenses.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    val pendingCount = scopedIncomes.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) } +
        scopedExpenses.count { it.status.equals("PENDING", true) || it.status.equals("SUBMITTED", true) }
    val unsyncedCount = pendingCount

    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val formatEtb = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.0f", amount)}" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(woredaName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = PureLinen)
                        Text(strings.woredaAdminSubtitle, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold, letterSpacing = 0.8.sp)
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
                        BadgedBox(badge = { if (pendingCount > 0) Badge { Text(pendingCount.toString()) } }) {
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
                role = UserRole.ADMIN,
                organizationType = OrganizationTypes.WOREDA,
                currentRoute = Screen.WoredaDashboard.route,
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

            if (isRefreshing && localChurchOrgs.isEmpty()) {
                item { LoadingStateView("Syncing Woreda churches...") }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdminStatCard(strings.localChurchesLabel, "${localChurchOrgs.size}", Icons.Default.Church, OrthodoxBlue, Modifier.weight(1f)) {
                        onNavigate(Screen.OrgManagement.route)
                    }
                    AdminStatCard(strings.pendingReviewsLabel, "$pendingCount", Icons.AutoMirrored.Filled.FactCheck, WarningOrange, Modifier.weight(1f)) {
                        onNavigate(Screen.Approvals.route)
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdminStatCard(strings.approvedIncomeLabel, formatEtb(approvedIncome), Icons.Default.TrendingUp, SuccessGreen, Modifier.weight(1f)) {
                        onNavigate(Screen.Income.route)
                    }
                    AdminStatCard(strings.approvedExpenseLabel, formatEtb(approvedExpense), Icons.Default.TrendingDown, ErrorRed, Modifier.weight(1f)) {
                        onNavigate(Screen.Expense.route)
                    }
                }
            }

            item {
                Text(strings.woredaMonitoring, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.MANAGE_ORGANIZATION)) {
                        ManagementActionHorizontal(strings.churches, strings.localChurchesLabel, Icons.Default.AccountTree, OrthodoxBlue) {
                            onNavigate(Screen.OrgManagement.route)
                        }
                    }
                    ManagementActionHorizontal(strings.orgs, strings.woredaAdminSubtitle, Icons.Default.Lan, OrthodoxGoldDark) {
                        onNavigate(Screen.Hierarchy.route)
                    }
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.APPROVE_TRANSACTIONS)) {
                        ManagementActionHorizontal(strings.approvals, strings.pendingReviewsLabel, Icons.AutoMirrored.Filled.FactCheck, WarningOrange) {
                            onNavigate(Screen.Approvals.route)
                        }
                    }
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.VIEW_FINANCIAL_REPORTS)) {
                        ManagementActionHorizontal(strings.reports, strings.auditReports.replace("\n", " "), Icons.Default.Assessment, SuccessGreen) {
                            onNavigate(Screen.Reports.route)
                        }
                    }
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.MANAGE_USERS)) {
                        ManagementActionHorizontal(strings.memberManagementTitle, strings.members, Icons.Default.People, OrthodoxBlue) {
                            onNavigate(Screen.Members.route)
                        }
                        ManagementActionHorizontal(strings.staffAndUsers, strings.manageUsers.replace("\n", " "), Icons.Default.Group, InfoBlue) {
                            onNavigate(Screen.Users.route)
                        }
                    }
                }
            }

            item {
                Text("${strings.localChurchesLabel} (${localChurchOrgs.size})", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
            }

            if (localChurchOrgs.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No Local Churches Found",
                        subtitle = "Churches assigned under $woredaName will appear here after sync.",
                        icon = Icons.Default.Church
                    )
                }
            } else {
                items(localChurchOrgs) { org ->
                    val churchIncome = scopedIncomes.filter { (it.churchId == org.legacyChurchId || it.churchId == org.id) && it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Church, contentDescription = null, tint = OrthodoxBlue)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(org.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text(org.location ?: "Local Church", fontSize = 12.sp, color = TextSecondary)
                            }
                            Text(formatEtb(churchIncome), fontWeight = FontWeight.Bold, color = SuccessGreen, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
