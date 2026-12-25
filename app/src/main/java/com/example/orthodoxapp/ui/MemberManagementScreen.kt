package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.data.network.UserDto
import com.example.orthodoxapp.ui.components.EmptyStateView
import com.example.orthodoxapp.ui.components.ScopeBadge
import com.example.orthodoxapp.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberManagementScreen(viewModel: FinancialViewModel, onBack: () -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedMemberDetail by remember { mutableStateOf<User?>(null) }
    var selectedMemberForCert by remember { mutableStateOf<User?>(null) }
    var approveTarget by remember { mutableStateOf<UserDto?>(null) }
    var rejectTarget by remember { mutableStateOf<UserDto?>(null) }
    var rejectReason by remember { mutableStateOf("") }

    val users by viewModel.users.collectAsState()
    val pendingMembers by viewModel.pendingMembers.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val incomeRecords by viewModel.income.collectAsState()
    val actionState by viewModel.actionState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.loadPendingMembers()
    }

    LaunchedEffect(actionState) {
        when (actionState) {
            is ActionState.Success -> {
                snackbarHostState.showSnackbar("Member action completed.")
                viewModel.loadPendingMembers()
                viewModel.resetActionState()
            }
            is ActionState.Error -> {
                snackbarHostState.showSnackbar((actionState as ActionState.Error).message)
                viewModel.resetActionState()
            }
            else -> {}
        }
    }

    val scopedChurches = remember(churches, currentUser) {
        when (currentUser?.organizationType?.uppercase()) {
            OrganizationTypes.PATRIARCHATE -> churches
            OrganizationTypes.DIOCESE -> churches.filter { currentUser?.dioceseId == null || it.dioceseId == currentUser?.dioceseId }
            OrganizationTypes.WOREDA -> churches.filter { currentUser?.intermediateUnitId == null || it.intermediateUnitId == currentUser?.intermediateUnitId }
            else -> churches.filter { currentUser?.churchId == null || it.id == currentUser?.churchId }
        }
    }
    val scopedChurchIds = remember(scopedChurches) { scopedChurches.map { it.id }.toSet() }

    val members = remember(users, scopedChurchIds, currentUser) {
        users.filter {
            it.roleId == com.example.orthodoxapp.utils.Constants.ROLE_MEMBER &&
                (scopedChurchIds.isEmpty() || it.churchId == null || it.churchId in scopedChurchIds)
        }
    }

    val filteredMembers = remember(members, searchQuery, statusFilter) {
        members.filter { m ->
            val matchesQuery = searchQuery.isBlank() ||
                m.name.contains(searchQuery, ignoreCase = true) ||
                m.email.contains(searchQuery, ignoreCase = true) ||
                (m.phone?.contains(searchQuery, ignoreCase = true) == true)
            val matchesStatus = when (statusFilter) {
                "ACTIVE" -> m.status.equals("ACTIVE", ignoreCase = true)
                "INACTIVE" -> !m.status.equals("ACTIVE", ignoreCase = true)
                else -> true
            }
            matchesQuery && matchesStatus
        }
    }

    // Approve confirmation dialog
    approveTarget?.let { pm ->
        AlertDialog(
            onDismissRequest = { approveTarget = null },
            title = { Text("Approve Member", fontWeight = FontWeight.Bold) },
            text = {
                Text("Confirm that you have manually verified ${pm.name} (${pm.phone ?: "N/A"}) for ${pm.churchName ?: pm.organizationName ?: "this parish"}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.approvePendingMember(pm.id)
                        approveTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                ) { Text("Approve") }
            },
            dismissButton = {
                TextButton(onClick = { approveTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Reject mandatory-reason dialog
    rejectTarget?.let { pm ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null; rejectReason = "" },
            title = { Text("Reject Registration", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Provide a mandatory reason for rejecting ${pm.name}:", fontSize = 13.sp, color = TextSecondary)
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Rejection Reason *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (rejectReason.isNotBlank()) {
                            viewModel.rejectPendingMember(pm.id, rejectReason.trim())
                            rejectTarget = null
                            rejectReason = ""
                        }
                    },
                    enabled = rejectReason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) { Text("Reject") }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null; rejectReason = "" }) { Text("Cancel") }
            }
        )
    }

    // Direct Add Member dialog
    if (showAddDialog) {
        var newName by remember { mutableStateOf("") }
        var newEmail by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        var selectedChurchId by remember { mutableStateOf(currentUser?.churchId ?: scopedChurches.firstOrNull()?.id) }
        var churchDropdownExpanded by remember { mutableStateOf(false) }
        val canPickChurch = currentUser?.organizationType?.uppercase() != OrganizationTypes.LOCAL_CHURCH && scopedChurches.size > 1

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Member (Direct)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Full Name *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newEmail,
                        onValueChange = { newEmail = it },
                        label = { Text("Email Address *") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("Phone Number *") },
                        placeholder = { Text("e.g. 0911223344") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text(
                        "Default password: 111111 (Starts Inactive until activated by Admin)",
                        fontSize = 11.sp,
                        color = OrthodoxBlue,
                        fontWeight = FontWeight.Medium
                    )
                    if (canPickChurch) {
                        ExposedDropdownMenuBox(
                            expanded = churchDropdownExpanded,
                            onExpandedChange = { churchDropdownExpanded = !churchDropdownExpanded }
                        ) {
                            val selectedName = scopedChurches.find { it.id == selectedChurchId }?.name ?: "Select Local Church"
                            OutlinedTextField(
                                value = selectedName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Local Church *") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = churchDropdownExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = churchDropdownExpanded,
                                onDismissRequest = { churchDropdownExpanded = false }
                            ) {
                                scopedChurches.forEach { church ->
                                    DropdownMenuItem(
                                        text = { Text(church.name) },
                                        onClick = {
                                            selectedChurchId = church.id
                                            churchDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        val lockedName = scopedChurches.find { it.id == selectedChurchId }?.name ?: currentUser?.organizationName ?: "Assigned Local Church"
                        Text("Local Church: $lockedName", fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetChurchId = selectedChurchId ?: currentUser?.churchId ?: scopedChurches.firstOrNull()?.id
                        if (targetChurchId != null) {
                            viewModel.addUser(
                                name = newName.trim(),
                                email = newEmail.trim(),
                                roleId = com.example.orthodoxapp.utils.Constants.ROLE_MEMBER,
                                churchId = targetChurchId,
                                phone = newPhone.trim()
                            )
                        }
                        showAddDialog = false
                    },
                    enabled = newName.isNotBlank() && newEmail.isNotBlank() && newPhone.isNotBlank()
                ) {
                    Text("Add Member")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Member Detail & Verification History dialog
    selectedMemberDetail?.let { m ->
        val isActive = m.status.equals("ACTIVE", true)
        val churchName = churches.find { it.id == m.churchId }?.name ?: m.organizationName ?: "Assigned Parish"
        val totalContribution = incomeRecords
            .filter { it.createdBy == m.id && it.status.equals("APPROVED", true) }
            .sumOf { it.amount.toDouble() }
        AlertDialog(
            onDismissRequest = { selectedMemberDetail = null },
            title = { Text(m.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScopeBadge(m.status, if (isActive) SuccessGreen else WarningOrange)
                    Text("Email: ${m.email}", fontSize = 13.sp, color = TextPrimary)
                    Text("Phone: ${m.phone ?: "Not provided"}", fontSize = 13.sp, color = TextPrimary)
                    Text("Local Church: $churchName", fontSize = 13.sp, color = TextPrimary)
                    Text("Approved Contributions: ETB ${String.format(Locale.getDefault(), "%,.2f", totalContribution)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = OrthodoxBlue)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.setUserActiveStatus(m.id, !isActive)
                            selectedMemberDetail = null
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isActive) ErrorRed else SuccessGreen
                        )
                    ) {
                        Text(if (isActive) "Deactivate" else "Activate")
                    }
                    Button(onClick = {
                        selectedMemberForCert = m
                        selectedMemberDetail = null
                    }) { Text("Certificate") }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMemberDetail = null }) { Text("Close") }
            }
        )
    }

    if (selectedMemberForCert != null) {
        var certTitle by remember { mutableStateOf("Certificate of Spiritual Devotion") }
        var certType by remember { mutableStateOf("SERVICE") }
        var certDesc by remember { mutableStateOf("In recognition of outstanding dedication, faithful attendance, and active participation in the holy services of the parish.") }

        AlertDialog(
            onDismissRequest = { selectedMemberForCert = null },
            title = { Text("Issue Certificate to ${selectedMemberForCert?.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = certTitle, onValueChange = { certTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = certType, onValueChange = { certType = it }, label = { Text("Type") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = certDesc, onValueChange = { certDesc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.issueCertificate(selectedMemberForCert!!.id, certTitle, certType, certDesc)
                        selectedMemberForCert = null
                    },
                    enabled = certTitle.isNotBlank() && certType.isNotBlank()
                ) {
                    Text("Issue Award")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMemberForCert = null }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Member Management", fontWeight = FontWeight.Bold, color = PureLinen)
                        Text(currentUser?.organizationName ?: "Parish Registry", style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }, containerColor = OrthodoxGold, contentColor = Color.Black) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Add Member")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).background(BackgroundLight)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = SurfaceWhite, contentColor = OrthodoxBlue) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Members (${members.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1; viewModel.loadPendingMembers() }, text = { Text("Pending (${pendingMembers.size})") })
            }

            if (selectedTab == 1) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (pendingMembers.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No Pending Registrations",
                                subtitle = "Self-registered members awaiting manual phone verification will appear here.",
                                icon = Icons.Default.VerifiedUser
                            )
                        }
                    } else {
                        items(pendingMembers, key = { it.id }) { pm ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(pm.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                                        ScopeBadge(pm.verificationStatus ?: "PENDING_VERIFICATION", WarningOrange)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text("Phone: ${pm.phone ?: "N/A"} • Code: ${pm.memberCode ?: "N/A"}", fontSize = 12.sp, color = TextSecondary)
                                    Text("Church: ${pm.churchName ?: pm.organizationName ?: "Assigned Parish"}", fontSize = 12.sp, color = TextSecondary)
                                    if (!pm.address.isNullOrBlank()) {
                                        Text("Address: ${pm.address}", fontSize = 12.sp, color = TextSecondary)
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { approveTarget = pm },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                                        ) { Text("Approve") }
                                        OutlinedButton(
                                            onClick = { rejectTarget = pm },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
                                        ) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(color = OrthodoxBlue, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Search by name, email, or phone...", color = PureLinen.copy(alpha = 0.6f)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PureLinen) },
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = PureLinen.copy(alpha = 0.3f),
                                focusedBorderColor = OrthodoxGold,
                                cursorColor = OrthodoxGold,
                                focusedTextColor = PureLinen,
                                unfocusedTextColor = PureLinen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("ALL" to "All", "ACTIVE" to "Active", "INACTIVE" to "Inactive / Pending").forEach { (key, label) ->
                                FilterChip(
                                    selected = statusFilter == key,
                                    onClick = { statusFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filteredMembers.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = "No Matching Members",
                                subtitle = "Try adjusting your search or status filter.",
                                icon = Icons.Default.People
                            )
                        }
                    } else {
                        items(filteredMembers, key = { it.id }) { member ->
                            val totalContribution = incomeRecords
                                .filter { it.createdBy == member.id && it.status.equals("APPROVED", true) }
                                .sumOf { it.amount.toDouble() }
                            MemberRow(
                                member = member,
                                totalContribution = totalContribution,
                                onClick = { selectedMemberDetail = member },
                                onAward = { selectedMemberForCert = member }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemberRow(
    member: User,
    totalContribution: Double,
    onClick: () -> Unit = {},
    onAward: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(modifier = Modifier.size(48.dp), shape = CircleShape, color = OrthodoxBlue.copy(alpha = 0.1f)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(member.name.take(1).uppercase(), fontWeight = FontWeight.Bold, color = OrthodoxBlue, fontSize = 18.sp)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(member.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(member.email, fontSize = 11.sp, color = TextSecondary)
                if (!member.phone.isNullOrBlank()) {
                    Text(member.phone, fontSize = 11.sp, color = TextSecondary)
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = OrthodoxBlue.copy(alpha = 0.05f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        "Total Contribution: ETB ${String.format(Locale.getDefault(), "%,.0f", totalContribution)}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        fontSize = 11.sp,
                        color = OrthodoxGoldDark,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isActive = member.status == "ACTIVE"
                Surface(
                    color = if (isActive) SuccessGreen.copy(alpha = 0.1f) else Color.Gray.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        if (isActive) "Active" else "Inactive",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        color = if (isActive) SuccessGreen else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onAward, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.WorkspacePremium, contentDescription = "Award Certificate", tint = OrthodoxGoldDark, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
