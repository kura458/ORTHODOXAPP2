package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.User
import com.example.orthodoxapp.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(viewModel: FinancialViewModel, onBack: () -> Unit) {
    val users by viewModel.users.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val actionState by viewModel.actionState.collectAsState()
    val resetResult by viewModel.adminResetResult.collectAsState()
    var showAddUserDialog by remember { mutableStateOf(false) }
    var userToEdit by remember { mutableStateOf<User?>(null) }
    var userToDelete by remember { mutableStateOf<User?>(null) }
    var userToReset by remember { mutableStateOf<User?>(null) }
    var resetPasswordInput by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.loadScopedUsers()
    }

    LaunchedEffect(actionState) {
        if (actionState is ActionState.Error) {
            snackbarHostState.showSnackbar((actionState as ActionState.Error).message)
            viewModel.resetActionState()
        } else if (actionState is ActionState.Success && resetResult == null) {
            snackbarHostState.showSnackbar("User updated.")
            viewModel.resetActionState()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text("Staff & User Management", fontWeight = FontWeight.Bold, color = PureLinen)
                        Text("Role & Scope Registry", style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddUserDialog = true },
                containerColor = OrthodoxGold,
                contentColor = Color.Black,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Add Member")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(BackgroundLight)
        ) {
            var selectedTab by remember { mutableStateOf(0) }
            val pendingMembers by viewModel.pendingMembers.collectAsState()
            var rejectingMemberId by remember { mutableStateOf<Long?>(null) }
            var rejectReason by remember { mutableStateOf("") }

            LaunchedEffect(Unit) {
                viewModel.loadPendingMembers()
            }

            if (rejectingMemberId != null) {
                AlertDialog(
                    onDismissRequest = { rejectingMemberId = null; rejectReason = "" },
                    title = { Text("Reject Member Registration") },
                    text = {
                        OutlinedTextField(
                            value = rejectReason,
                            onValueChange = { rejectReason = it },
                            label = { Text("Rejection Reason *") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val id = rejectingMemberId
                                if (id != null && rejectReason.isNotBlank()) {
                                    viewModel.rejectPendingMember(id, rejectReason)
                                    rejectingMemberId = null
                                    rejectReason = ""
                                }
                            },
                            enabled = rejectReason.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                        ) { Text("Reject") }
                    },
                    dismissButton = {
                        TextButton(onClick = { rejectingMemberId = null; rejectReason = "" }) { Text("Cancel") }
                    }
                )
            }

            TabRow(selectedTabIndex = selectedTab, containerColor = SurfaceWhite, contentColor = OrthodoxBlue) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Directory (${users.size})") })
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
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No pending member verifications.", color = TextSecondary)
                            }
                        }
                    } else {
                        items(pendingMembers) { pm ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(pm.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                                    Text("Phone: ${pm.phone ?: "N/A"} • Code: ${pm.memberCode ?: "N/A"}", fontSize = 12.sp, color = TextSecondary)
                                    Text("Church: ${pm.churchName ?: pm.organizationName ?: "Assigned Parish"}", fontSize = 12.sp, color = TextSecondary)
                                    if (!pm.address.isNullOrBlank()) {
                                        Text("Address: ${pm.address}", fontSize = 12.sp, color = TextSecondary)
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { viewModel.approvePendingMember(pm.id) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                                        ) { Text("Approve") }
                                        OutlinedButton(
                                            onClick = { rejectingMemberId = pm.id },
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
            var searchQuery by remember { mutableStateOf("") }
            
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                placeholder = { Text("Search members by name or email...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = OrthodoxBlue) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OrthodoxBlue,
                    unfocusedBorderColor = Color.LightGray.copy(alpha = 0.4f),
                    unfocusedContainerColor = SurfaceWhite,
                    focusedContainerColor = SurfaceWhite
                )
            )

            val filteredUsers = if (searchQuery.isEmpty()) users else {
                users.filter { 
                    it.name.contains(searchQuery, ignoreCase = true) || 
                    it.email.contains(searchQuery, ignoreCase = true) 
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp, start = 16.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredUsers) { user ->
                    val isActive = user.status.equals("ACTIVE", ignoreCase = true)
                    val isSelfOrSameLevelAdmin = user.id == currentUser?.id ||
                        (user.roleId == com.example.orthodoxapp.utils.Constants.ROLE_ADMIN &&
                            !user.organizationType.isNullOrBlank() &&
                            user.organizationType.equals(currentUser?.organizationType, ignoreCase = true))
                    UserCard(
                        user = user,
                        isActive = isActive,
                        canManage = !isSelfOrSameLevelAdmin,
                        onToggleActiveClick = {
                            viewModel.setUserActiveStatus(user.id, !isActive)
                        },
                        onEditClick = { userToEdit = user },
                        onDeleteClick = { userToDelete = user },
                        onResetPasswordClick = {
                            resetPasswordInput = ""
                            userToReset = user
                        }
                    )
                }
            }
            }
        }
    }

    if (showAddUserDialog) {
        AddUserDialog(
            viewModel = viewModel,
            onDismiss = { showAddUserDialog = false },
            onConfirm = { name, email, roleName, churchId, dioceseId, organizationId, intermediateUnitId ->
                val roleId = when(roleName) {
                    "Admin" -> com.example.orthodoxapp.utils.Constants.ROLE_ADMIN
                    "Cashier" -> com.example.orthodoxapp.utils.Constants.ROLE_CASHIER
                    "Controller / Auditor" -> com.example.orthodoxapp.utils.Constants.ROLE_CONTROLLER
                    else -> com.example.orthodoxapp.utils.Constants.ROLE_MEMBER
                }
                
                viewModel.addUser(
                    name = name,
                    email = email,
                    roleId = roleId,
                    churchId = churchId,
                    dioceseId = dioceseId,
                    organizationId = organizationId,
                    intermediateUnitId = intermediateUnitId
                )
                showAddUserDialog = false
            }
        )
    }

    if (userToEdit != null) {
        val target = userToEdit!!
        var editName by remember(target.id) { mutableStateOf(target.name) }
        var editEmail by remember(target.id) { mutableStateOf(target.email) }
        var editPhone by remember(target.id) { mutableStateOf(target.phone ?: "") }
        AlertDialog(
            onDismissRequest = { userToEdit = null },
            title = { Text("Edit User") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editEmail,
                        onValueChange = { editEmail = it },
                        label = { Text("Email *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateSubordinateUser(target.id, editName, editEmail, editPhone, target.roleId)
                        userToEdit = null
                    },
                    enabled = editName.isNotBlank() && editEmail.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { userToEdit = null }) { Text("Cancel") }
            }
        )
    }

    if (userToDelete != null) {
        val target = userToDelete!!
        AlertDialog(
            onDismissRequest = { userToDelete = null },
            title = { Text("Delete User") },
            text = { Text("Remove or deactivate ${target.name} (${target.email})?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSubordinateUser(target.id)
                        userToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { userToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (userToReset != null) {
        val target = userToReset!!
        AlertDialog(
            onDismissRequest = { userToReset = null },
            title = { Text("Reset Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Reset password for ${target.name} (${target.email}):", fontSize = 13.sp, color = TextSecondary)
                    OutlinedTextField(
                        value = resetPasswordInput,
                        onValueChange = { resetPasswordInput = it },
                        label = { Text("New Password (min 6 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminResetPassword(target.id, resetPasswordInput)
                        userToReset = null
                    },
                    enabled = resetPasswordInput.trim().length >= 6
                ) {
                    Text("Reset Password")
                }
            },
            dismissButton = {
                TextButton(onClick = { userToReset = null }) { Text("Cancel") }
            }
        )
    }

    if (resetResult != null) {
        val res = resetResult!!
        AlertDialog(
            onDismissRequest = {
                viewModel.clearAdminResetResult()
                viewModel.resetActionState()
            },
            title = { Text("New Login Credentials") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Share these credentials with ${res.name}:", fontSize = 13.sp, color = TextSecondary)
                    Text("Email: ${res.email}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Password: ${res.temporaryPassword}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = OrthodoxBlue)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearAdminResetResult()
                    viewModel.resetActionState()
                }) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
fun UserCard(
    user: User,
    isActive: Boolean = user.status.equals("ACTIVE", ignoreCase = true),
    canManage: Boolean = true,
    onToggleActiveClick: () -> Unit = {},
    onEditClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    onResetPasswordClick: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(0.5.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp),
                color = OrthodoxBlue.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        user.name.take(1).uppercase(),
                        fontWeight = FontWeight.ExtraBold,
                        color = OrthodoxBlue,
                        fontSize = 22.sp
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(user.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(user.email, fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val roleName = when(user.roleId) {
                        1L, 8L -> "Admin"
                        2L -> "Cashier"
                        3L, 5L -> "Controller"
                        else -> "Member"
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when(user.roleId) {
                            1L, 8L -> ErrorRed.copy(alpha = 0.1f)
                            2L -> OrthodoxGold.copy(alpha = 0.1f)
                            else -> InfoBlue.copy(alpha = 0.1f)
                        }
                    ) {
                        Text(
                            text = roleName,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = when(user.roleId) {
                                1L, 8L -> ErrorRed
                                2L -> OrthodoxGoldDark
                                else -> InfoBlue
                            }
                        )
                    }
                }
            }
            if (canManage) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onToggleActiveClick) {
                            Icon(
                                imageVector = if (isActive) Icons.Default.ToggleOn else Icons.Default.ToggleOff,
                                contentDescription = if (isActive) "Deactivate" else "Activate",
                                tint = if (isActive) SuccessGreen else TextSecondary
                            )
                        }
                        Text(
                            if (isActive) "Active" else "Inactive",
                            fontSize = 10.sp,
                            color = if (isActive) SuccessGreen else TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onEditClick) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = OrthodoxBlue)
                        }
                        Text("Edit", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onDeleteClick) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ErrorRed)
                        }
                        Text("Delete", fontSize = 10.sp, color = ErrorRed, fontWeight = FontWeight.Medium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onResetPasswordClick) {
                            Icon(Icons.Default.LockReset, contentDescription = "Reset Password", tint = OrthodoxBlue)
                        }
                        Text("Reset", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddUserDialog(
    viewModel: FinancialViewModel,
    onDismiss: () -> Unit, 
    onConfirm: (String, String, String, Long?, Long?, Long?, Long?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    
    val dioceses by viewModel.dioceses.collectAsState()
    val organizations by viewModel.organizations.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val currentRole by viewModel.currentRole.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val actorOrgType = currentUser?.organizationType?.uppercase() ?: com.example.orthodoxapp.data.model.OrganizationTypes.LOCAL_CHURCH
    val availableRoles = remember(currentRole, currentUser) {
        when (currentRole) {
            com.example.orthodoxapp.data.model.UserRole.ADMIN -> {
                when {
                    actorOrgType == com.example.orthodoxapp.data.model.OrganizationTypes.PATRIARCHATE ->
                        listOf("Cashier", "Controller / Auditor", "Admin")
                    currentUser?.churchId != null ->
                        listOf("Member", "Cashier", "Controller / Auditor")
                    else ->
                        listOf("Member", "Cashier", "Controller / Auditor", "Admin")
                }
            }
            else -> listOf("Member")
        }
    }
    var selectedRole by remember(availableRoles) { mutableStateOf(availableRoles.first()) }
    val availableLevels = remember(actorOrgType, selectedRole) {
        if (selectedRole == "Member") {
            listOf("Local Church")
        } else {
            when (actorOrgType) {
                com.example.orthodoxapp.data.model.OrganizationTypes.PATRIARCHATE ->
                    listOf("Patriarchate", "Diocese", "Woreda")
                com.example.orthodoxapp.data.model.OrganizationTypes.DIOCESE ->
                    if (selectedRole == "Admin") listOf("Woreda", "Local Church")
                    else listOf("Diocese", "Woreda", "Local Church")
                com.example.orthodoxapp.data.model.OrganizationTypes.WOREDA ->
                    if (selectedRole == "Admin") listOf("Local Church")
                    else listOf("Woreda", "Local Church")
                else -> listOf("Local Church")
            }
        }
    }
    var selectedLevel by remember(availableLevels) { mutableStateOf(availableLevels.last()) }
    if (selectedLevel !in availableLevels) selectedLevel = availableLevels.last()

    var selectedDioceseId by remember { mutableStateOf<Long?>(currentUser?.dioceseId) }
    var selectedWoredaId by remember { mutableStateOf<Long?>(null) }
    var selectedChurchId by remember { mutableStateOf<Long?>(currentUser?.churchId) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Official / Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, 
                    onValueChange = { name = it }, 
                    label = { Text("Full Name") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = email, 
                    onValueChange = { email = it }, 
                    label = { Text("Email Address") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                
                var expandedRole by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = expandedRole,
                    onExpandedChange = { expandedRole = !expandedRole }
                ) {
                    OutlinedTextField(
                        value = selectedRole,
                        onValueChange = { _ -> },
                        readOnly = true,
                        label = { Text("Assign Role") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedRole) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = expandedRole, onDismissRequest = { expandedRole = false }) {
                        availableRoles.forEach { role ->
                            DropdownMenuItem(
                                text = { Text(role) },
                                onClick = { selectedRole = role; expandedRole = false }
                            )
                        }
                    }
                }

                if (availableLevels.size > 1) {
                    var expandedLevel by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expandedLevel,
                        onExpandedChange = { expandedLevel = !expandedLevel }
                    ) {
                        OutlinedTextField(
                            value = selectedLevel,
                            onValueChange = { _ -> },
                            readOnly = true,
                            label = { Text("Organization Level") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedLevel) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = expandedLevel, onDismissRequest = { expandedLevel = false }) {
                            availableLevels.forEach { lvl ->
                                DropdownMenuItem(
                                    text = { Text(lvl) },
                                    onClick = { selectedLevel = lvl; expandedLevel = false }
                                )
                            }
                        }
                    }
                }

                // Diocese Selector for Diocese, Woreda, or Local Church
                if (selectedLevel in listOf("Diocese", "Woreda", "Local Church") && currentUser?.dioceseId == null) {
                    var expandedDiocese by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expandedDiocese,
                        onExpandedChange = { expandedDiocese = !expandedDiocese }
                    ) {
                        OutlinedTextField(
                            value = dioceses.find { it.id == selectedDioceseId }?.name ?: "Select Diocese",
                            onValueChange = { _ -> },
                            readOnly = true,
                            label = { Text("Assign to Diocese") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedDiocese) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = expandedDiocese, onDismissRequest = { expandedDiocese = false }) {
                            dioceses.forEach { d ->
                                DropdownMenuItem(
                                    text = { Text(d.name) },
                                    onClick = {
                                        selectedDioceseId = d.id
                                        selectedWoredaId = null
                                        selectedChurchId = null
                                        expandedDiocese = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Woreda Selector when assigning at Woreda level
                if (selectedLevel == "Woreda" && currentUser?.intermediateUnitId == null) {
                    var expandedWoreda by remember { mutableStateOf(false) }
                    val woredas = organizations.filter {
                        it.organizationType == com.example.orthodoxapp.data.model.OrganizationTypes.WOREDA &&
                            !it.status.equals("INACTIVE", ignoreCase = true) &&
                            (selectedDioceseId == null || it.legacyDioceseId == null || it.legacyDioceseId == selectedDioceseId)
                    }
                    ExposedDropdownMenuBox(
                        expanded = expandedWoreda,
                        onExpandedChange = { expandedWoreda = !expandedWoreda }
                    ) {
                        OutlinedTextField(
                            value = woredas.find { it.id == selectedWoredaId }?.name ?: "Select Woreda",
                            onValueChange = { _ -> },
                            readOnly = true,
                            label = { Text("Assign to Woreda") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedWoreda) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = expandedWoreda, onDismissRequest = { expandedWoreda = false }) {
                            woredas.forEach { w ->
                                DropdownMenuItem(
                                    text = { Text(w.name) },
                                    onClick = { selectedWoredaId = w.id; expandedWoreda = false }
                                )
                            }
                        }
                    }
                }

                // Church Selector for Local Church staff or Member
                if (selectedLevel == "Local Church" && currentUser?.churchId == null) {
                    var expandedChurch by remember { mutableStateOf(false) }
                    val filteredChurches = churches.filter {
                        !it.status.equals("INACTIVE", ignoreCase = true) &&
                            (selectedDioceseId == null || it.dioceseId == selectedDioceseId)
                    }
                    
                    ExposedDropdownMenuBox(
                        expanded = expandedChurch,
                        onExpandedChange = { expandedChurch = !expandedChurch }
                    ) {
                        OutlinedTextField(
                            value = filteredChurches.find { it.id == selectedChurchId }?.name ?: "Select Parish",
                            onValueChange = { _ -> },
                            readOnly = true,
                            label = { Text("Assign to Parish") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedChurch) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = expandedChurch, onDismissRequest = { expandedChurch = false }) {
                            filteredChurches.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name) },
                                    onClick = { selectedChurchId = c.id; expandedChurch = false }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val selectedWoreda = organizations.find { it.id == selectedWoredaId }
            Button(
                onClick = {
                    when (selectedLevel) {
                        "Patriarchate" -> onConfirm(name, email, selectedRole, null, null, currentUser?.organizationId, null)
                        "Diocese" -> onConfirm(name, email, selectedRole, null, selectedDioceseId, null, null)
                        "Woreda" -> onConfirm(
                            name,
                            email,
                            selectedRole,
                            null,
                            selectedWoreda?.legacyDioceseId ?: selectedDioceseId,
                            selectedWoreda?.id ?: currentUser?.organizationId,
                            selectedWoreda?.legacyIntermediateUnitId ?: currentUser?.intermediateUnitId
                        )
                        else -> onConfirm(name, email, selectedRole, selectedChurchId, selectedDioceseId, null, null)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                shape = RoundedCornerShape(12.dp),
                enabled = name.isNotBlank() && email.isNotBlank() &&
                    (selectedLevel != "Local Church" || selectedChurchId != null) &&
                    (selectedLevel != "Diocese" || selectedDioceseId != null) &&
                    (selectedLevel != "Woreda" || selectedWoredaId != null || currentUser?.intermediateUnitId != null)
            ) {
                Text("Register Account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
