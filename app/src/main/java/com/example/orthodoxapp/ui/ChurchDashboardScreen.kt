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
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.example.orthodoxapp.ui.components.AdminStatCard
import com.example.orthodoxapp.ui.components.ManagementActionCard
import com.example.orthodoxapp.ui.components.ManagementActionHorizontal
import com.example.orthodoxapp.ui.components.SimpleBarChart
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.data.model.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChurchDashboardScreen(
    viewModel: FinancialViewModel,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {
        viewModel.logout()
        onNavigate(Screen.Login.route)
    },
    modifier: Modifier = Modifier
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val incomeRecords by viewModel.income.collectAsState()
    val expenseRecords by viewModel.expenses.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val pendingMembers by viewModel.pendingMembers.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshData()
        viewModel.loadPendingMembers()
    }
    
    val currentChurch = churches.find { it.id == currentUser?.churchId }
    val churchName = currentChurch?.name ?: "Local Parish"
    
    val totalIncome = incomeRecords.filter { it.status == "APPROVED" }.sumOf { it.amount }
    val totalExpense = expenseRecords.filter { it.status == "APPROVED" }.sumOf { it.amount }
    val pendingIncome = incomeRecords.filter { it.status == "PENDING" }.sumOf { it.amount }
    val balance = totalIncome - totalExpense
    
    // Ethiopian Monthly calculation for graph
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val monthlyData = (0..11).map { monthIdx ->
        incomeRecords.filter { 
            com.example.orthodoxapp.util.EthiopianDateUtils.getEthiopianMonth(it.date) == monthIdx
        }.sumOf { it.amount }.toFloat()
    }
    val monthLabels = listOf("Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug")


    val users by viewModel.users.collectAsState()
    val churchMembers = users.filter { it.roleId == com.example.orthodoxapp.utils.Constants.ROLE_MEMBER }
    val memberCount = churchMembers.size
    val activeMemberCount = churchMembers.count { it.status.equals("ACTIVE", true) }
    val pendingRecords = incomeRecords.filter { it.status == "PENDING" }
    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayIncome = incomeRecords.filter { it.date >= startOfToday && !it.status.equals("REJECTED", true) }.sumOf { it.amount }
    val todayExpense = expenseRecords.filter { it.date >= startOfToday && !it.status.equals("REJECTED", true) }.sumOf { it.amount }
    val isAmh = strings.profile != "Profile"
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(churchName, fontWeight = FontWeight.Black, fontSize = 18.sp, color = OrthodoxBlue)
                    Text(if (isAmh) "የአጥቢያ አስተዳዳሪ" else "LOCAL CHURCH ADMIN", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OrthodoxGold)
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                    item {
                        NavigationDrawerItem(label = { Text(strings.dashboard) }, icon = { Icon(Icons.Default.Dashboard, null) }, selected = true, onClick = { scope.launch { drawerState.close() } }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.memberManagementTitle) }, icon = { Icon(Icons.Default.People, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Members.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(if (isAmh) "የምዕመናን ምዝገባ ጥያቄዎች (${pendingMembers.size})" else "Registration Requests (${pendingMembers.size})") }, icon = { Icon(Icons.Default.PersonAdd, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Members.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.staffAndUsers) }, icon = { Icon(Icons.Default.Group, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Users.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.income) }, icon = { Icon(Icons.AutoMirrored.Filled.TrendingUp, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Income.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.expenses) }, icon = { Icon(Icons.AutoMirrored.Filled.TrendingDown, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Expense.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.approvals) }, icon = { Icon(Icons.AutoMirrored.Filled.FactCheck, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Approvals.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.transactions) }, icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Transactions.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(if (isAmh) "ንብረቶች" else "Asset Management") }, icon = { Icon(Icons.Default.Inventory, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Assets.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.reports) }, icon = { Icon(Icons.Default.Assessment, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Reports.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.auditTrail) }, icon = { Icon(Icons.Default.Security, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.AuditLogs.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.notifications) }, icon = { Icon(Icons.Default.Notifications, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Notifications.createRoute()) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.settings) }, icon = { Icon(Icons.Default.Settings, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Settings.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.profile) }, icon = { Icon(Icons.Default.Person, null) }, selected = false, onClick = { scope.launch { drawerState.close() }; onNavigate(Screen.Profile.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(label = { Text(strings.signOut, color = ErrorRed, fontWeight = FontWeight.Bold) }, icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = ErrorRed) }, selected = false, onClick = { scope.launch { drawerState.close() }; onLogout() }, modifier = Modifier.padding(12.dp))
            }
        }
    ) {
    Scaffold(
        modifier = modifier,
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = OrthodoxBlue,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu", tint = PureLinen)
                            }
                            Column {
                                Text(
                                    text = currentUser?.name ?: "User",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PureLinen
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxGold, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${strings.administratorOf} $churchName",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OrthodoxGold,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isRefreshing by viewModel.isRefreshing.collectAsState()
                            IconButton(onClick = { viewModel.refreshData() }) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = OrthodoxGold, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureLinen)
                                }
                            }

                            var showMenu by remember { mutableStateOf(false) }
                            
                            IconButton(onClick = { onNavigate("notifications") }) {
                                BadgedBox(badge = { if (pendingRecords.isNotEmpty()) Badge { Text(pendingRecords.size.toString()) } }) {
                                    Icon(Icons.Default.Notifications, contentDescription = strings.notifications, tint = PureLinen)
                                }
                            }
                            
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More Options", tint = PureLinen)
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false }
                                ) {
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
                        }
                    }
                }
            }
        },
        bottomBar = {
            RoleNavigationBar(
                role = UserRole.ADMIN,
                organizationType = OrganizationTypes.LOCAL_CHURCH,
                currentRoute = Screen.ChurchDashboard.route,
                onNavigate = onNavigate
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddIncome() },
                containerColor = OrthodoxGold,
                contentColor = Color.Black,
                shape = CircleShape
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Record")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).background(BackgroundLight),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // --- 1. FINANCIAL SUMMARY ---
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = OrthodoxBlueDark),
                    elevation = CardDefaults.cardElevation(12.dp)
                ) {
                    Column(modifier = Modifier.padding(28.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = OrthodoxGold.copy(alpha = 0.2f), modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxGold, modifier = Modifier.padding(8.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(strings.netParishTreasury, color = PureLinen.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = "ETB ${String.format("%,.2f", balance)}",
                            color = PureLinen,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Black
                        )
                        
                        Spacer(Modifier.height(24.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(strings.income, color = PureLinen.copy(alpha = 0.5f), fontSize = 12.sp)
                                Text("ETB ${String.format("%,.0f", totalIncome)}", color = SuccessGreen, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("${if (isAmh) "ዛሬ" else "Today"}: ETB ${String.format("%,.0f", todayIncome)}", color = PureLinen.copy(alpha = 0.7f), fontSize = 11.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.expenses, color = PureLinen.copy(alpha = 0.5f), fontSize = 12.sp)
                                Text("ETB ${String.format("%,.0f", totalExpense)}", color = ErrorRed, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("${if (isAmh) "ዛሬ" else "Today"}: ETB ${String.format("%,.0f", todayExpense)}", color = PureLinen.copy(alpha = 0.7f), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // --- 2. QUICK ACTIONS GRID (FUNCTIONAL) ---
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.RECORD_INCOME)) {
                        ManagementActionCard(strings.incomeEntry, Icons.Default.AddCard, SuccessGreen, Modifier.weight(1f)) { onAddIncome() }
                    }
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.RECORD_EXPENSE)) {
                        ManagementActionCard(strings.expenseEntry, Icons.Default.Payments, ErrorRed, Modifier.weight(1f)) { onAddExpense() }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.APPROVE_TRANSACTIONS)) {
                        ManagementActionCard(strings.approveFunds, Icons.AutoMirrored.Filled.FactCheck, WarningOrange, Modifier.weight(1f)) { onNavigate("approvals") }
                    }
                    if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.VIEW_FINANCIAL_REPORTS)) {
                        ManagementActionCard(strings.auditReports, Icons.Default.Assessment, InfoBlue, Modifier.weight(1f)) { onNavigate("reports") }
                    }
                }
                if (hasAdminPermission(com.example.orthodoxapp.utils.AppPermissions.MANAGE_USERS)) {
                    Spacer(Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ManagementActionCard(strings.manageUsers, Icons.Default.People, OrthodoxBlue, Modifier.weight(1f)) { onNavigate("users") }
                        ManagementActionCard(strings.membersRegistry, Icons.Default.Badge, SuccessGreen, Modifier.weight(1f)) { onNavigate("members") }
                    }
                }
            }

            // --- 3. APPROVAL WORKFLOW ---
            if (pendingRecords.isNotEmpty()) {
                item {
                    var selectedRecord by remember { mutableStateOf<Income?>(null) }
                    
                    if (selectedRecord != null) {
                        AlertDialog(
                            onDismissRequest = { selectedRecord = null },
                            title = { Text("Transaction Details", fontWeight = FontWeight.ExtraBold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    val memberName = users.find { it.id == selectedRecord?.createdBy }?.name ?: "Unknown Member"
                                    DetailItem("Submitted By", memberName)
                                    DetailItem("Source", selectedRecord?.source ?: "")
                                    DetailItem("Amount", "ETB ${String.format("%,.2f", selectedRecord?.amount)}")
                                    DetailItem("Category", selectedRecord?.category ?: "Offering")
                                    DetailItem("Reference", selectedRecord?.referenceNumber ?: "N/A")
                                    DetailItem("Payment Method", selectedRecord?.paymentMethod ?: "Cash")
                                    DetailItem("Date", java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault()).format(java.util.Date(selectedRecord?.date ?: 0L)))
                                    if (!selectedRecord?.description.isNullOrBlank()) {
                                        DetailItem("Description", selectedRecord?.description ?: "")
                                    }
                                }
                            },
                            confirmButton = {
                                if (canApproveInApprovalsUi(UserRole.ADMIN)) {
                                    Button(onClick = { 
                                        viewModel.approveIncome(selectedRecord!!.id)
                                        selectedRecord = null 
                                    }, colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)) {
                                        Text("Approve Now")
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { selectedRecord = null }) { Text(strings.close) }
                            }
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.awaitingBlessing, fontWeight = FontWeight.Black, fontSize = 20.sp, color = TextPrimary)
                            Text("${pendingRecords.size} ${strings.pending}", fontSize = 12.sp, color = WarningOrange, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(16.dp))
                        pendingRecords.take(2).forEach { record ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable { selectedRecord = record },
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                                border = androidx.compose.foundation.BorderStroke(1.dp, WarningOrange.copy(alpha = 0.2f))
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = CircleShape, color = WarningOrange.copy(alpha = 0.1f), modifier = Modifier.size(44.dp)) {
                                            Icon(Icons.Default.HourglassTop, contentDescription = null, tint = WarningOrange, modifier = Modifier.padding(12.dp))
                                        }
                                        Spacer(Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            val memberName = users.find { it.id == record.createdBy }?.name ?: "Unknown Member"
                                            Text(memberName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                            Text(record.source, fontSize = 13.sp, color = OrthodoxBlue, fontWeight = FontWeight.Medium)
                                            Text("Ref: ${record.referenceNumber ?: "N/A"}", fontSize = 12.sp, color = TextSecondary)
                                            Text("Category: ${record.category ?: "Offering"}", fontSize = 11.sp, color = TextSecondary)
                                        }
                                        Text("ETB ${String.format("%,.0f", record.amount)}", fontWeight = FontWeight.Black, fontSize = 18.sp, color = TextPrimary)
                                    }
                                    if (canApproveInApprovalsUi(UserRole.ADMIN) || canRejectInApprovalsUi(UserRole.ADMIN)) {
                                        Spacer(Modifier.height(20.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            if (canRejectInApprovalsUi(UserRole.ADMIN)) {
                                                OutlinedButton(
                                                    onClick = { viewModel.rejectIncome(record.id) },
                                                    modifier = Modifier.weight(1f),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, ErrorRed.copy(alpha = 0.3f))
                                                ) {
                                                    Text(strings.reject)
                                                }
                                            }
                                            if (canApproveInApprovalsUi(UserRole.ADMIN)) {
                                                Button(
                                                    onClick = { viewModel.approveIncome(record.id) },
                                                    modifier = Modifier.weight(1f),
                                                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                                                ) {
                                                    Text(strings.approve)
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

            // --- 4. MEMBER SUMMARY (REAL DATA) ---
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onNavigate(Screen.Members.route) },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF0F9FF))
                ) {
                    Row(modifier = Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = Color(0xFF0EA5E9).copy(alpha = 0.1f), modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFF0EA5E9), modifier = Modifier.padding(14.dp))
                        }
                        Spacer(Modifier.width(20.dp))
                        Column {
                            Text(strings.totalParishPopulation, fontSize = 13.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.Bold)
                            Text("$memberCount ${strings.registeredMembersLabel}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFF0C4A6E))
                            Text(
                                if (isAmh) "ንቁ: $activeMemberCount • በመጠባበቅ ላይ: ${pendingMembers.size}"
                                else "Active: $activeMemberCount • Pending Requests: ${pendingMembers.size}",
                                fontSize = 12.sp,
                                color = Color(0xFF0369A1),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // --- 5. RECENT TRANSACTIONS ---
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(strings.recentTransactionsTitle, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = TextPrimary)
                    TextButton(onClick = { onNavigate("transactions") }) { Text(strings.viewAll) }
                }
            }

            val recentRecords = (incomeRecords + expenseRecords).sortedByDescending { 
                when(it) {
                    is Income -> it.date
                    is Expense -> it.date
                    else -> 0L
                }
            }.take(5)
            
            if (recentRecords.isEmpty()) {
                item {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = SurfaceWhite) {
                        Text(strings.noRecentActivity, color = TextSecondary, modifier = Modifier.padding(24.dp))
                    }
                }
            } else {
                items(recentRecords) { record: Any ->
                    val (title, amount, color) = when(record) {
                        is Income -> Triple(record.source, "+ETB ${String.format("%,.0f", record.amount)}", SuccessGreen)
                        is Expense -> Triple(record.category, "-ETB ${String.format("%,.0f", record.amount)}", ErrorRed)
                        else -> Triple("Unknown", "0", Color.Gray)
                    }
                    TransactionItemRow(title, amount, color)
                }
            }


            // --- 7. ADMIN TOOLS ---
            item {
                Text(strings.administrativeOperations, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = TextPrimary)
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ManagementActionHorizontal(title = strings.parishPersonnel, subtitle = strings.staffAndUsers, icon = Icons.Default.PeopleAlt, color = Color(0xFF10B981)) { onNavigate("personnel") }
                    ManagementActionHorizontal(title = strings.memberManagementTitle, subtitle = strings.registeredMembersLabel, icon = Icons.Default.Groups, color = Color(0xFF0EA5E9)) { onNavigate(Screen.Members.route) }
                    ManagementActionHorizontal(title = strings.accountsAndTreasury, subtitle = strings.netParishTreasury, icon = Icons.Default.AccountBalance, color = Color(0xFFF59E0B)) { onNavigate(Screen.Treasury.route) }
                }
            }

        }
    }
    }
}

@Composable
fun TransactionItemRow(title: String, amount: String, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(0.5.dp)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(40.dp)) {
                    Icon(
                        if (color == SuccessGreen) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Text(title, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
            }
            Text(amount, fontWeight = FontWeight.ExtraBold, color = color, fontSize = 16.sp)
        }
    }
}
@Composable
fun DetailItem(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}
