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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.data.model.*
import kotlinx.coroutines.launch
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: FinancialViewModel,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = {
        viewModel.logout()
        onNavigate(Screen.Login.route)
    }
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val allIncomeRecords by viewModel.income.collectAsState()
    val serverContributions by viewModel.memberContributions.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val organizations by viewModel.organizations.collectAsState()
    val parishUsers by viewModel.users.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val refreshState by viewModel.refreshState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current

    LaunchedEffect(currentUser?.id) {
        viewModel.refreshData()
        viewModel.loadMyContributions()
    }

    // Strict member privacy: merge backend-scoped /v1/financial/contributions with any local entries
    // created by this authenticated user (e.g. newly submitted or offline drafts), deduplicating by referenceNumber.
    val incomeRecords = remember(allIncomeRecords, serverContributions, currentUser?.id) {
        val uid = currentUser?.id
        if (uid == null) emptyList()
        else {
            val serverMapped = serverContributions
                .filter { it.memberId == uid }
                .map { c ->
                    Income(
                        id = c.id,
                        churchId = c.churchId,
                        accountId = 1L,
                        amount = c.amount,
                        source = c.category,
                        status = c.status,
                        createdBy = c.memberId,
                        category = c.category,
                        referenceNumber = c.referenceNumber,
                        originalCurrency = c.currency
                    )
                }
            val serverRefs = serverMapped.mapNotNull { it.referenceNumber?.trim()?.uppercase() }.toSet()
            val localOnly = allIncomeRecords.filter { local ->
                local.createdBy == uid &&
                    (local.referenceNumber.isNullOrBlank() || local.referenceNumber.trim().uppercase() !in serverRefs)
            }
            (localOnly + serverMapped).sortedByDescending { it.date }
        }
    }
    
    // Find User's Church Name
    val userChurch = churches.find { it.id == currentUser?.churchId }
    val churchName = userChurch?.name ?: currentUser?.customChurchName ?: "General Parish"

    // --- DETAILED CALCULATIONS FOR MEMBER ---
    val totalApproved = incomeRecords.filter { it.status == "APPROVED" }.sumOf { it.amount }
    val pendingContributions = incomeRecords.filter { it.status == "PENDING" }.size
    
    val totalTithe = incomeRecords.filter { it.status == "APPROVED" && it.category?.contains("Tithe", ignoreCase = true) == true }.sumOf { it.amount }
    val totalOffering = incomeRecords.filter { it.status == "APPROVED" && (it.category?.contains("Donation", ignoreCase = true) == true || it.category?.contains("Offering", ignoreCase = true) == true) }.sumOf { it.amount }
    
    // Calculate This Month's Giving
    val calendar = Calendar.getInstance()
    calendar.set(Calendar.DAY_OF_MONTH, 1)
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    val startOfMonth = calendar.timeInMillis
    val thisMonthGiving = incomeRecords.filter { it.status == "APPROVED" && it.date >= startOfMonth }.sumOf { it.amount }
    val isAmh = strings.profile != "Profile"
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(currentUser?.name ?: "Member", fontWeight = FontWeight.Black, fontSize = 18.sp, color = OrthodoxBlue)
                    Text(churchName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OrthodoxGoldDark)
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                    item {
                        NavigationDrawerItem(label = { Text(strings.home) }, icon = { Icon(Icons.Default.Home, null) }, selected = true, onClick = { coroutineScope.launch { drawerState.close() } }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.profile) }, icon = { Icon(Icons.Default.Person, null) }, selected = false, onClick = { coroutineScope.launch { drawerState.close() }; onNavigate(Screen.Profile.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(if (isAmh) "የእኔ አስተዋጽኦዎች እና ደረሰኞች" else "My Contributions & Receipts") }, icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, null) }, selected = false, onClick = { coroutineScope.launch { drawerState.close() }; onNavigate(Screen.Transactions.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(if (isAmh) "አስራት / ስጦታ ይስጡ" else "Make a Contribution / Donation") }, icon = { Icon(Icons.Default.VolunteerActivism, null) }, selected = false, onClick = { coroutineScope.launch { drawerState.close() }; onNavigate(Screen.GlobalPayment.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.notifications) }, icon = { Icon(Icons.Default.Notifications, null) }, selected = false, onClick = { coroutineScope.launch { drawerState.close() }; onNavigate(Screen.Notifications.createRoute()) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    item {
                        NavigationDrawerItem(label = { Text(strings.settings) }, icon = { Icon(Icons.Default.Settings, null) }, selected = false, onClick = { coroutineScope.launch { drawerState.close() }; onNavigate(Screen.Settings.route) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                }
                HorizontalDivider()
                NavigationDrawerItem(label = { Text(strings.signOut, color = ErrorRed, fontWeight = FontWeight.Bold) }, icon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = ErrorRed) }, selected = false, onClick = { coroutineScope.launch { drawerState.close() }; onLogout() }, modifier = Modifier.padding(12.dp))
            }
        }
    ) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { coroutineScope.launch { drawerState.open() } }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu", tint = PureLinen)
                    }
                },
                title = { 
                    Column {
                        Text(churchName, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PureLinen)
                        Text(strings.memberPortal, fontSize = 11.sp, color = OrthodoxGold)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.refreshData()
                        viewModel.loadMyContributions()
                    }) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = OrthodoxGold, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureLinen)
                        }
                    }
                    IconButton(onClick = { onNavigate("profile") }) {
                        Icon(Icons.Default.AccountCircle, contentDescription = "Profile", tint = PureLinen)
                    }
                    IconButton(onClick = { onLogout() }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout", tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        },
        bottomBar = {
            RoleNavigationBar(
                role = UserRole.MEMBER,
                organizationType = currentUser?.organizationType ?: OrganizationTypes.LOCAL_CHURCH,
                currentRoute = Screen.Dashboard.route,
                onNavigate = onNavigate
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // --- 1. PERSONAL SUMMARY (TOP CARD) ---
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(32.dp),
                    colors = CardDefaults.cardColors(containerColor = OrthodoxBlueDark),
                    elevation = CardDefaults.cardElevation(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentUser?.name ?: "Beloved Member",
                                    color = PureLinen,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Church, contentDescription = null, tint = OrthodoxGold, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = churchName, color = PureLinen.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            
                            Surface(
                                color = if (currentUser?.status == "ACTIVE") SuccessGreen.copy(alpha = 0.2f) else Color.Gray.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (currentUser?.status == "ACTIVE") SuccessGreen else Color.Gray)
                            ) {
                                Text(
                                    text = currentUser?.status ?: "ACTIVE",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    color = if (currentUser?.status == "ACTIVE") SuccessGreen else Color.Gray,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                        HorizontalDivider(color = PureLinen.copy(alpha = 0.1f), thickness = 1.dp)
                        Spacer(modifier = Modifier.height(20.dp))
                        
                        Text(text = "TOTAL CONTRIBUTIONS", color = OrthodoxGold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        Text(text = "ETB ${String.format("%,.2f", totalApproved)}", color = PureLinen, fontSize = 36.sp, fontWeight = FontWeight.Black)
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Monthly Progress Bar
                        val monthlyGoal = 5000.0
                        val progress = (thisMonthGiving.toDouble() / monthlyGoal).coerceIn(0.0, 1.0).toFloat()
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Monthly Goal Progress", color = PureLinen.copy(alpha = 0.6f), fontSize = 11.sp)
                                Text("${(progress * 100).toInt()}%", color = OrthodoxGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = OrthodoxGold,
                                trackColor = PureLinen.copy(alpha = 0.1f)
                            )
                        }
                    }
                }
            }

            // --- 2. MY CONTRIBUTIONS (MAIN FEATURE) ---
            item {
                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(strings.myGivingSummary, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(16.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ContributionMetricCard(strings.totalTithe, totalTithe.toDouble(), OrthodoxBlue, Modifier.weight(1f))
                        ContributionMetricCard(strings.totalOffering, totalOffering.toDouble(), InfoBlue, Modifier.weight(1f))
                    }
                    
                    Spacer(Modifier.height(12.dp))
                    
                    ContributionMetricCard(
                        strings.thisMonthGiving, 
                        thisMonthGiving.toDouble(), 
                        SuccessGreen, 
                        Modifier.fillMaxWidth(),
                        isFullWidth = true
                    )
                }
            }

            // --- 3. GIVE DONATION BUTTON ---
            item {
                Button(
                    onClick = { onNavigate("global_payment") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(60.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OrthodoxGold, contentColor = Color.Black),
                    shape = RoundedCornerShape(20.dp),
                    elevation = ButtonDefaults.buttonElevation(8.dp)
                ) {
                    Icon(Icons.Default.VolunteerActivism, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(strings.giveTitheOrDonation, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 0.5.sp)
                }
            }

            // --- 5. HISTORY LIST ---
            item {
                var historyFilter by remember { mutableStateOf("ALL") }
                val filteredHistory = remember(incomeRecords, historyFilter) {
                    when (historyFilter) {
                        "APPROVED" -> incomeRecords.filter { it.status.equals("APPROVED", ignoreCase = true) }
                        "REJECTED" -> incomeRecords.filter { it.status.equals("REJECTED", ignoreCase = true) }
                        "PENDING" -> incomeRecords.filter {
                            !it.status.equals("APPROVED", ignoreCase = true) &&
                                !it.status.equals("REJECTED", ignoreCase = true)
                        }
                        else -> incomeRecords
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.paymentHistory, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Row {
                            TextButton(onClick = { onNavigate(Screen.Transactions.route) }) {
                                Text(strings.viewAll, color = OrthodoxBlue)
                            }
                            TextButton(onClick = { onNavigate(Screen.GlobalPayment.route) }) {
                                Text(strings.give, color = InfoBlue)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL" to strings.all, "APPROVED" to strings.approved, "PENDING" to strings.pending, "REJECTED" to strings.rejected).forEach { (key, label) ->
                            FilterChip(
                                selected = historyFilter == key,
                                onClick = { historyFilter = key },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    if (filteredHistory.isEmpty()) {
                        EmptyStateCard(strings.noRecords)
                    } else {
                        filteredHistory.take(5).forEach { record ->
                            val isApproved = record.status.equals("APPROVED", ignoreCase = true)
                            val isRejected = record.status.equals("REJECTED", ignoreCase = true)
                            val statusColor = when {
                                isApproved -> SuccessGreen
                                isRejected -> ErrorRed
                                else -> WarningOrange
                            }
                            val statusLabel = when {
                                isApproved -> strings.approvedTapReceipt
                                isRejected -> strings.rejected
                                else -> strings.pending
                            }
                            Box(
                                modifier = Modifier.clickable(enabled = isApproved) {
                                    onNavigate(Screen.Receipt.createRoute("INCOME", record.id))
                                }
                            ) {
                                MemberTransactionRow(
                                    title = record.source,
                                    type = record.category ?: "Offering",
                                    status = statusLabel,
                                    amount = com.example.orthodoxapp.util.MoneyUtils.formatBigDecimal(record.amount, "ETB"),
                                    date = java.text.DateFormat.getDateInstance().format(record.date),
                                    icon = if (record.category?.contains("Tithe") == true) Icons.Default.AutoAwesome else Icons.Default.Payments,
                                    color = statusColor
                                )
                            }
                        }
                    }
                }
            }

            // --- 7. SPIRITUAL MESSAGE ---
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = OrthodoxBlue.copy(alpha = 0.08f))
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            strings.cheerfulGiverQuote,
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(strings.cheerfulGiverRef, fontSize = 12.sp, color = OrthodoxBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // --- 8. HELP & SUPPORT ---
            item {
                var showSupportDialog by remember { mutableStateOf(false) }
                var showGuideDialog by remember { mutableStateOf(false) }

                val userOrg = organizations.find {
                    (currentUser?.organizationId != null && it.id == currentUser?.organizationId) ||
                        (currentUser?.churchId != null && it.legacyChurchId == currentUser?.churchId)
                }
                val parishStaffContact = parishUsers.firstOrNull { u ->
                    u.churchId == currentUser?.churchId &&
                        (u.role.equals("ADMIN", ignoreCase = true) || u.role.equals("CASHIER", ignoreCase = true)) &&
                        u.email.isNotBlank()
                }
                val contactSubtitle = userOrg?.contactInformation?.takeIf { it.isNotBlank() }
                    ?: parishStaffContact?.email
                    ?: "Send an inquiry to $churchName"

                if (showSupportDialog) {
                    var inquirySubject by remember { mutableStateOf("") }
                    var inquiryMessage by remember { mutableStateOf("") }
                    val contactEmail = parishStaffContact?.email
                        ?: userOrg?.contactInformation?.takeIf { "@" in it }

                    AlertDialog(
                        onDismissRequest = { showSupportDialog = false },
                        title = { Text(strings.parishSupportTitle, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = OrthodoxBlue.copy(alpha = 0.06f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(churchName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OrthodoxBlue)
                                        userChurch?.location?.takeIf { it.isNotBlank() }?.let {
                                            Text(it, fontSize = 12.sp, color = TextSecondary)
                                        }
                                        userOrg?.leaderName?.takeIf { it.isNotBlank() }?.let {
                                            Text("Office Contact: $it", fontSize = 12.sp, color = TextSecondary)
                                        }
                                        contactEmail?.let {
                                            Text("Email: $it", fontSize = 12.sp, color = OrthodoxBlue, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                if (contactEmail != null) {
                                    OutlinedButton(
                                        onClick = {
                                            val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                                data = android.net.Uri.parse("mailto:$contactEmail")
                                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Parish Support - $churchName")
                                            }
                                            runCatching { context.startActivity(intent) }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(strings.openEmailApp)
                                    }
                                }

                                OutlinedTextField(
                                    value = inquirySubject,
                                    onValueChange = { inquirySubject = it },
                                    label = { Text(strings.subjectLabel) },
                                    placeholder = { Text(strings.inquirySubjectHint) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = inquiryMessage,
                                    onValueChange = { inquiryMessage = it },
                                    label = { Text(strings.messageLabel) },
                                    placeholder = { Text(strings.inquiryMessageHint) },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val targetChurchId = currentUser?.churchId ?: userChurch?.id
                                    if (targetChurchId != null) {
                                        viewModel.submitSupportInquiry(targetChurchId, inquirySubject, inquiryMessage)
                                        showSupportDialog = false
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Inquiry sent to $churchName treasury.")
                                        }
                                    }
                                },
                                enabled = inquirySubject.isNotBlank() && inquiryMessage.isNotBlank() &&
                                    (currentUser?.churchId ?: userChurch?.id) != null,
                                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)
                            ) {
                                Text(strings.sendInquiry, color = PureLinen)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSupportDialog = false }) { Text(strings.close) }
                        }
                    )
                }

                if (showGuideDialog) {
                    AlertDialog(
                        onDismissRequest = { showGuideDialog = false },
                        title = { Text(strings.contributionsGuide, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(strings.guideStep1Title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = OrthodoxBlue)
                                Text(strings.guideStep1Desc, fontSize = 12.sp, color = TextSecondary)
                                Text(strings.guideStep2Title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = OrthodoxBlue)
                                Text(strings.guideStep2Desc, fontSize = 12.sp, color = TextSecondary)
                                Text(strings.guideStep3Title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = OrthodoxBlue)
                                Text(strings.guideStep3Desc, fontSize = 12.sp, color = TextSecondary)
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = { showGuideDialog = false },
                                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)
                            ) {
                                Text(strings.gotIt, color = PureLinen)
                            }
                        }
                    )
                }

                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(strings.helpAndSupport, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSupportDialog = true }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = OrthodoxBlue.copy(alpha = 0.1f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.padding(10.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.contactParishTreasury, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                                    Text(contactSubtitle, fontSize = 12.sp, color = TextSecondary)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondary)
                            }

                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 16.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showGuideDialog = true }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = OrthodoxGold.copy(alpha = 0.15f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = OrthodoxGoldDark, modifier = Modifier.padding(10.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.contributionsGuide, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                                    Text(strings.howApprovalsWork, fontSize = 12.sp, color = TextSecondary)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondary)
                            }
                        }
                    }
                }
            }
            
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
    }
}

@Composable
private fun ContributionMetricCard(
    label: String, 
    amount: Double, 
    color: Color, 
    modifier: Modifier,
    isFullWidth: Boolean = false
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.1f))
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth(),
            horizontalAlignment = if (isFullWidth) Alignment.Start else Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "ETB ${String.format("%,.0f", amount)}",
                color = color,
                fontSize = if (isFullWidth) 24.sp else 20.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun SummaryMiniCard(label: String, value: String, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.1f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 11.sp, color = color, fontWeight = FontWeight.Bold)
            Text(value, fontSize = 16.sp, color = TextPrimary, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun EmptyStateCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth().height(100.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(message, color = TextSecondary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun MemberTransactionRow(
    title: String, 
    type: String,
    status: String, 
    amount: String, 
    date: String, 
    icon: ImageVector, 
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(48.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(12.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                Spacer(Modifier.width(8.dp))
                Surface(color = color.copy(alpha = 0.1f), shape = RoundedCornerShape(4.dp)) {
                    Text(type, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                }
            }
            Text("$status • $date", fontSize = 12.sp, color = TextSecondary)
        }
        Text(amount, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
    }
}
