package com.example.orthodoxapp.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.Diocese
import com.example.orthodoxapp.ui.components.AdminStatCard
import com.example.orthodoxapp.ui.components.ManagementActionHorizontal
import com.example.orthodoxapp.ui.components.SimpleBarChart
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.data.model.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: FinancialViewModel,
    modifier: Modifier = Modifier,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {
        viewModel.logout()
        onNavigate(Screen.Login.route)
    }
) {
    val dioceses by viewModel.dioceses.collectAsState(initial = emptyList())
    val organizations by viewModel.organizations.collectAsState(initial = emptyList())
    val churches by viewModel.churches.collectAsState(initial = emptyList())
    val incomes by viewModel.income.collectAsState(initial = emptyList())
    val expenses by viewModel.expenses.collectAsState(initial = emptyList())
    val auditLogs by viewModel.auditLogs.collectAsState(initial = emptyList())
    val user by viewModel.currentUser.collectAsState(initial = null)

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    val approvedIncomes = remember(incomes) { incomes.filter { it.status.equals("APPROVED", ignoreCase = true) } }
    val approvedExpenses = remember(expenses) { expenses.filter { it.status.equals("APPROVED", ignoreCase = true) } }
    val totalIncome = approvedIncomes.fold(java.math.BigDecimal.ZERO) { acc, item -> acc + item.amount }
    val totalExpense = approvedExpenses.fold(java.math.BigDecimal.ZERO) { acc, item -> acc + item.amount }
    val netBalance = totalIncome - totalExpense
    val formatCurrency = { amount: Double -> "ETB ${String.format(java.util.Locale.getDefault(), "%,.2f", amount)}" }

    val users by viewModel.users.collectAsState(initial = emptyList())
    val membersCount = users.count { it.roleId == com.example.orthodoxapp.utils.Constants.ROLE_MEMBER }
    val woredaCount = organizations.count {
        it.organizationType == OrganizationTypes.WOREDA && !it.status.equals("INACTIVE", ignoreCase = true)
    }
    val activeChurchCount = churches.count { !it.status.equals("INACTIVE", ignoreCase = true) }
    val pendingRecords = incomes.filter { it.status.equals("PENDING", ignoreCase = true) || it.status.equals("SUBMITTED", ignoreCase = true) }
    val canApprove = remember { canApproveInApprovalsUi(UserRole.ADMIN) || canRejectInApprovalsUi(UserRole.ADMIN) }
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val dioceseToDeleteState = remember { mutableStateOf<Diocese?>(null) }

    dioceseToDeleteState.value?.let { target ->
        AlertDialog(
            onDismissRequest = { dioceseToDeleteState.value = null },
            title = { Text("Delete Diocese") },
            text = { Text("Delete or archive ${target.name}?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDiocese(target.id)
                        dioceseToDeleteState.value = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { dioceseToDeleteState.value = null }) { Text(strings.cancel) }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text(strings.patriarchateTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = PureLinen)
                        Text(strings.nationalDashboardSubtitle, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold, letterSpacing = 1.sp)
                    }
                },
                actions = {
                    val isRefreshing by viewModel.isRefreshing.collectAsState()
                    IconButton(onClick = { viewModel.refreshData() }) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = OrthodoxGold, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureLinen)
                        }
                    }

                    IconButton(onClick = { onNavigate("notifications") }) {
                        BadgedBox(badge = { if (pendingRecords.isNotEmpty()) Badge { Text(pendingRecords.size.toString()) } }) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = PureLinen)
                        }
                    }
                    
                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More Options", tint = PureLinen)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.auditTrail) },
                                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onNavigate(Screen.AuditLogs.route)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.settings) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = { 
                                    showMenu = false
                                    onNavigate("settings") 
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.profile) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                onClick = { 
                                    showMenu = false
                                    onNavigate("profile") 
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.signOut) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                onClick = { 
                                    showMenu = false
                                    onLogout()
                                }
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
                organizationType = OrganizationTypes.PATRIARCHATE,
                currentRoute = Screen.SynodDashboard.route,
                onNavigate = onNavigate
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(padding),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            // --- 1. NATIONAL EXECUTIVE SUMMARY ---
            item {
                Column {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceWhite
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    user?.organizationName ?: strings.patriarchateTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextPrimary
                                )
                                Text(
                                    "PATRIARCHATE • ACTIVE",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OrthodoxBlue
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = SuccessGreen.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    "LEVEL 1",
                                    color = SuccessGreen,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminStatCard(strings.dioceses, "${dioceses.size}", Icons.Default.Public, OrthodoxBlue, Modifier.weight(1f)) {
                            onNavigate(Screen.OrgManagement.route)
                        }
                        AdminStatCard("Woredas", "$woredaCount", Icons.Default.AccountTree, InfoBlue, Modifier.weight(1f)) {
                            onNavigate(Screen.OrgManagement.route)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminStatCard(strings.churches, "$activeChurchCount", Icons.Default.Church, SuccessGreen, Modifier.weight(1f)) {
                            onNavigate(Screen.NationalMap.route)
                        }
                        AdminStatCard(strings.members, "$membersCount", Icons.Default.People, OrthodoxGold, Modifier.weight(1f)) {
                            onNavigate(Screen.Users.route)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.nationalSummary, fontWeight = FontWeight.Black, fontSize = 22.sp, color = TextPrimary)
                        TextButton(onClick = { onNavigate("reports") }) {
                            Text(strings.viewFullReports, color = OrthodoxBlue)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    
                    // Large Treasury Card
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate("reports") },
                        shape = RoundedCornerShape(32.dp),
                        colors = CardDefaults.cardColors(containerColor = OrthodoxBlueDark),
                        elevation = CardDefaults.cardElevation(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(28.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(color = OrthodoxGold.copy(alpha = 0.2f), shape = CircleShape) {
                                    Icon(Icons.Default.Public, contentDescription = null, tint = OrthodoxGold, modifier = Modifier.padding(12.dp))
                                }
                                Spacer(Modifier.width(16.dp))
                                Text(strings.nationalTreasury, color = PureLinen.copy(alpha = 0.7f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Spacer(Modifier.height(24.dp))
                            Text(formatCurrency(netBalance.toDouble()), color = PureLinen, fontSize = 36.sp, fontWeight = FontWeight.Black)
                            
                            Spacer(Modifier.height(24.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.nationalIncome, color = PureLinen.copy(alpha = 0.5f), fontSize = 11.sp)
                                    Text(formatCurrency(totalIncome.toDouble()), color = SuccessGreen, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text(strings.nationalExpense, color = PureLinen.copy(alpha = 0.5f), fontSize = 11.sp)
                                    Text(formatCurrency(totalExpense.toDouble()), color = ErrorRed, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }

            // --- QUICK ACTIONS ---
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.administrativeOperations, fontWeight = FontWeight.Black, fontSize = 18.sp, color = TextPrimary)
                    ManagementActionHorizontal("Create Diocese", "Register a new Diocese under Patriarchate", Icons.Default.AddBusiness, OrthodoxBlue) {
                        onNavigate(Screen.AddOrganization.createRoute("Diocese", 0L))
                    }
                    ManagementActionHorizontal("Manage Dioceses & Woredas", "Assign staff and oversee hierarchy", Icons.Default.AccountTree, InfoBlue) {
                        onNavigate(Screen.OrgManagement.route)
                    }
                    ManagementActionHorizontal(strings.staffAndUsers, "Manage Patriarchate, Diocese & Woreda staff", Icons.Default.Group, OrthodoxGold) {
                        onNavigate(Screen.Users.route)
                    }
                    ManagementActionHorizontal(strings.reports, strings.viewFullReports, Icons.Default.Assessment, SuccessGreen) {
                        onNavigate(Screen.Reports.route)
                    }
                    ManagementActionHorizontal(strings.auditTrail, strings.viewActivityLog, Icons.Default.History, OrthodoxBlue) {
                        onNavigate(Screen.AuditLogs.route)
                    }
                    if (canApprove) {
                        ManagementActionHorizontal(strings.approvals, "${pendingRecords.size} ${strings.pending}", Icons.Default.FactCheck, WarningOrange) {
                            onNavigate(Screen.Approvals.route)
                        }
                    }
                }
            }

            // --- 2. FINANCIAL GROWTH (CHART) ---
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.financialPerformance, fontWeight = FontWeight.Black, fontSize = 18.sp, color = TextPrimary)
                            Text("Year-to-Date", fontSize = 12.sp, color = TextSecondary)
                        }
                        Spacer(Modifier.height(24.dp))
                        Box(Modifier.height(200.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val monthlyData = remember(approvedIncomes, approvedExpenses) {
                                val netByMonth = FloatArray(12)
                                approvedIncomes.forEach { rec ->
                                    val calMonth = java.util.Calendar.getInstance().apply { timeInMillis = rec.date }
                                        .get(java.util.Calendar.MONTH)
                                    val idx = (calMonth + 4) % 12 // Sep=0 .. Aug=11
                                    netByMonth[idx] += rec.amount.toFloat()
                                }
                                approvedExpenses.forEach { rec ->
                                    val calMonth = java.util.Calendar.getInstance().apply { timeInMillis = rec.date }
                                        .get(java.util.Calendar.MONTH)
                                    val idx = (calMonth + 4) % 12
                                    netByMonth[idx] = (netByMonth[idx] - rec.amount.toFloat()).coerceAtLeast(0f)
                                }
                                netByMonth.toList()
                            }
                            if (monthlyData.all { it == 0f }) {
                                Text("No approved financial activity recorded yet.", fontSize = 13.sp, color = TextSecondary)
                            } else {
                                SimpleBarChart(
                                    data = monthlyData,
                                    labels = listOf("Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug"),
                                    barColor = OrthodoxBlue,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            // --- 3. NATIONAL CHURCH MAP VIEW ---
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = OrthodoxBlue.copy(alpha = 0.05f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OrthodoxBlue.copy(alpha = 0.1f))
                ) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.nationalChurchMap, fontWeight = FontWeight.Black, fontSize = 18.sp, color = TextPrimary)
                            TextButton(onClick = { onNavigate("national_map") }) { Text(strings.exploreMap) }
                        }
                        Spacer(Modifier.height(16.dp))
                        val geoVerifiedCount = churches.count { it.latitude != null && it.longitude != null }
                        Surface(
                            onClick = { onNavigate("national_map") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(40.dp), tint = OrthodoxBlue)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$geoVerifiedCount of ${churches.size} Churches Geo-Verified", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("Across ${dioceses.size} dioceses • Tap to open live map", color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // --- 4. PERFORMANCE LEAGUE ---
            item {
                Column {
                    Text(strings.regionalPerformance, fontWeight = FontWeight.Black, fontSize = 20.sp, color = TextPrimary)
                    Spacer(Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        PerformanceTableCard("Top Performing", dioceses.take(3), SuccessGreen, Modifier.weight(1f))
                        PerformanceTableCard("Attention Needed", dioceses.takeLast(2), ErrorRed, Modifier.weight(1f))
                    }
                }
            }

            // --- 5. NATIONAL ACTIVITY & ALERTS ---
            item {
                Column {
                    Text("Recent National Activity", fontWeight = FontWeight.Black, fontSize = 20.sp, color = TextPrimary)
                    Spacer(Modifier.height(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (pendingRecords.isNotEmpty()) {
                            ActivityItem(
                                "${pendingRecords.size} Pending Approvals",
                                "Total: ${formatCurrency(pendingRecords.sumOf { it.amount.toDouble() })}",
                                Icons.Default.Warning,
                                WarningOrange
                            )
                        }
                        if (auditLogs.isNotEmpty()) {
                            auditLogs.take(5).forEach { log ->
                                ActivityItem(
                                    log.action.replace("_", " "),
                                    log.details ?: "",
                                    Icons.Default.VerifiedUser,
                                    InfoBlue
                                )
                            }
                        } else {
                            val recentTransactions = (approvedIncomes.take(3).map {
                                Triple(it.source, "+${formatCurrency(it.amount.toDouble())}", SuccessGreen)
                            } + approvedExpenses.take(2).map {
                                Triple(it.category, "-${formatCurrency(it.amount.toDouble())}", ErrorRed)
                            })
                            if (recentTransactions.isEmpty() && pendingRecords.isEmpty()) {
                                ActivityItem(
                                    "No Recent National Activity",
                                    "New transactions and administrative actions will appear here.",
                                    Icons.Default.History,
                                    TextSecondary
                                )
                            } else {
                                recentTransactions.forEach { (title, amountLabel, color) ->
                                    ActivityItem(title, amountLabel, Icons.Default.AccountBalance, color)
                                }
                            }
                        }
                    }
                }
            }

            // --- 6. DIOCESE MANAGEMENT GRID ---
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Diocese Management", fontWeight = FontWeight.Black, fontSize = 20.sp, color = TextPrimary)
                        Text("Oversee all national territories", fontSize = 11.sp, color = TextSecondary)
                    }
                    Row {
                        IconButton(onClick = { onNavigate(Screen.AddOrganization.createRoute("Diocese", 0L)) }) {
                            Icon(Icons.Default.AddBusiness, contentDescription = "Add Diocese", tint = OrthodoxBlue)
                        }
                        TextButton(onClick = { onNavigate("org_management") }) { Text("View All") }
                    }
                }
            }

            items(dioceses) { diocese ->
                val dioceseChurches = churches.filter { it.dioceseId == diocese.id }
                DioceseListItem(
                    diocese = diocese, 
                    churches = dioceseChurches,
                    incomes = incomes,
                    expenses = expenses,
                    onViewDashboard = { onNavigate(Screen.DioceseDashboard.createRoute(diocese.id)) },
                    onDeleteDiocese = { dioceseToDeleteState.value = diocese }
                )
            }
        }
    }
}

@Composable
private fun StatSmallCard(label: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(32.dp)) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(8.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(value, fontWeight = FontWeight.Black, fontSize = 18.sp, color = TextPrimary)
            Text(label.uppercase(), fontSize = 8.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
        }
    }
}

@Composable
private fun PerformanceTableCard(title: String, dioceses: List<Diocese>, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = color)
            Spacer(Modifier.height(12.dp))
            dioceses.forEach { d ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.name, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    Text("↑", color = color, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun ActivityItem(title: String, subtitle: String, icon: ImageVector, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(40.dp)) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(10.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, fontSize = 11.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(label, color = PureLinen.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.05f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(16.dp))
            Text(label, fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color)
        }
    }
}

@Composable
private fun DioceseListItem(
    diocese: Diocese, 
    churches: List<Church>, 
    incomes: List<Income>,
    expenses: List<Expense>,
    onViewDashboard: () -> Unit,
    onDeleteDiocese: () -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    
    // Calculate Aggregate Financials for this Diocese
    val churchIds = churches.map { it.id }.toSet()
    val dioceseIncomes = incomes.filter { it.churchId in churchIds && it.status == "APPROVED" }
    val dioceseExpenses = expenses.filter { it.churchId in churchIds && it.status == "APPROVED" }
    
    val totalIncome = dioceseIncomes.sumOf { it.amount }
    val totalExpense = dioceseExpenses.sumOf { it.amount }
    val balance = totalIncome - totalExpense
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = OrthodoxBlue.copy(alpha = 0.1f)
                ) {
                    Icon(Icons.Default.LocationCity, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.padding(14.dp))
                }
                Spacer(Modifier.width(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(diocese.name, fontWeight = FontWeight.Black, fontSize = 20.sp, color = TextPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxGold, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${churches.size} Total Parishes", fontSize = 13.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                    }
                }
                
                Column(horizontalAlignment = Alignment.End) {
                    Text("ETB ${String.format(java.util.Locale.getDefault(), "%,.0f", balance)}", fontWeight = FontWeight.Black, fontSize = 16.sp, color = OrthodoxBlue)
                    Text("Balance", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    // DIOCESE-LEVEL FINANCIAL REPORT
                    Text("DIOCESE FINANCIAL REPORT", fontSize = 11.sp, fontWeight = FontWeight.Black, color = OrthodoxGold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(16.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DioceseMiniStat("Aggregate Income", totalIncome.toDouble(), SuccessGreen, Modifier.weight(1f))
                        DioceseMiniStat("Aggregate Expense", totalExpense.toDouble(), ErrorRed, Modifier.weight(1f))
                    }
                    
                    Spacer(Modifier.height(24.dp))
                    
                    // About Diocese Information
                    Surface(
                        color = BackgroundLight.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lead Administrator", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                                Text(diocese.bishopName ?: "Bishop Not Assigned", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            VerticalDivider(modifier = Modifier.height(30.dp).padding(horizontal = 16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Headquarters", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                                Text(diocese.location ?: "National Office", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                    
                    Spacer(Modifier.height(24.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onViewDashboard,
                            modifier = Modifier.weight(1f).height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Audit Dashboard", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onDeleteDiocese,
                            modifier = Modifier.height(52.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Diocese", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DioceseMiniStat(label: String, amount: Double, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.05f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
            Text("ETB ${String.format(java.util.Locale.getDefault(), "%,.0f", amount)}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = color)
        }
    }
}
