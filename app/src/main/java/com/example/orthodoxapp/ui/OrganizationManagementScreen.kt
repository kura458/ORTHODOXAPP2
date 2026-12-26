package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.data.model.Diocese
import com.example.orthodoxapp.data.model.Church
import com.example.orthodoxapp.data.model.OrganizationTypes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationManagementScreen(
    viewModel: FinancialViewModel, 
    onBack: () -> Unit, 
    onAddClick: (String?) -> Unit,
    onEditClick: (String, Long) -> Unit
) {
    val churches by viewModel.churches.collectAsState(initial = emptyList())
    val dioceses by viewModel.dioceses.collectAsState(initial = emptyList())
    val organizations by viewModel.organizations.collectAsState(initial = emptyList())
    val role by viewModel.currentRole.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshOrganizations()
    }
    
    val currentUser by viewModel.currentUser.collectAsState()
    val tabs = remember(role, currentUser) {
        if (role != UserRole.ADMIN) {
            listOf("Churches")
        } else {
            when (currentUser?.organizationType?.uppercase()) {
                OrganizationTypes.PATRIARCHATE -> listOf("Dioceses", "Woredas")
                OrganizationTypes.DIOCESE -> listOf("Woredas", "Churches")
                OrganizationTypes.WOREDA,
                OrganizationTypes.LOCAL_CHURCH -> listOf("Churches")
                else -> when {
                    currentUser?.churchId != null -> listOf("Churches")
                    currentUser?.intermediateUnitId != null || currentUser?.dioceseId != null -> listOf("Woredas", "Churches")
                    else -> listOf("Dioceses", "Woredas")
                }
            }
        }
    }
    var selectedTab by remember { mutableStateOf(0) }

    var adminTarget by remember { mutableStateOf<AssignAdminTarget?>(null) }
    var churchToDelete by remember { mutableStateOf<Church?>(null) }
    var dioceseToDelete by remember { mutableStateOf<Diocese?>(null) }
    var woredaToDelete by remember { mutableStateOf<com.example.orthodoxapp.data.model.OrganizationEntity?>(null) }
    val actionState by viewModel.actionState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionState) {
        when (actionState) {
            is ActionState.Error -> {
                snackbarHostState.showSnackbar((actionState as ActionState.Error).message)
                viewModel.resetActionState()
            }
            is ActionState.Success -> {
                snackbarHostState.showSnackbar("Organization updated.")
                viewModel.resetActionState()
            }
            else -> {}
        }
    }

    if (dioceseToDelete != null) {
        val target = dioceseToDelete!!
        AlertDialog(
            onDismissRequest = { dioceseToDelete = null },
            title = { Text("Delete Diocese") },
            text = { Text("Delete or archive ${target.name}?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDiocese(target.id)
                        dioceseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { dioceseToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (woredaToDelete != null) {
        val target = woredaToDelete!!
        AlertDialog(
            onDismissRequest = { woredaToDelete = null },
            title = { Text("Delete Woreda") },
            text = { Text("Delete or archive ${target.name}?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteOrganization(target.id)
                        woredaToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { woredaToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (churchToDelete != null) {
        val target = churchToDelete!!
        AlertDialog(
            onDismissRequest = { churchToDelete = null },
            title = { Text("Delete Church") },
            text = { Text("Delete or archive ${target.name}?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteChurch(target.id)
                        churchToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { churchToDelete = null }) { Text("Cancel") }
            }
        )
    }
    
    var adminName by remember { mutableStateOf("") }
    var adminEmail by remember { mutableStateOf("") }
    var selectedAssignRoleId by remember { mutableStateOf(com.example.orthodoxapp.utils.Constants.ROLE_ADMIN) }

    if (adminTarget != null) {
        val target = adminTarget!!
        AlertDialog(
            onDismissRequest = { adminTarget = null },
            title = { Text("Assign Staff for ${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            com.example.orthodoxapp.utils.Constants.ROLE_ADMIN to "Admin",
                            com.example.orthodoxapp.utils.Constants.ROLE_CASHIER to "Cashier",
                            com.example.orthodoxapp.utils.Constants.ROLE_CONTROLLER to "Controller"
                        ).forEach { (roleId, label) ->
                            FilterChip(
                                selected = selectedAssignRoleId == roleId,
                                onClick = { selectedAssignRoleId = roleId },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(value = adminName, onValueChange = { adminName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = adminEmail, onValueChange = { adminEmail = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                    Text("A single-use setup token will be generated by the server. The staff member must set their own password before first login.", fontSize = 11.sp, color = Color.Gray)
                }
            },
            confirmButton = {
                Button(onClick = {
                    when (target) {
                        is AssignAdminTarget.DioceseTarget -> viewModel.assignDioceseStaff(target.diocese.id, adminName, adminEmail, selectedAssignRoleId)
                        is AssignAdminTarget.WoredaTarget -> viewModel.assignWoredaStaff(target.woreda, adminName, adminEmail, selectedAssignRoleId)
                        is AssignAdminTarget.ChurchTarget -> viewModel.assignChurchStaff(target.church.id, adminName, adminEmail, selectedAssignRoleId)
                    }
                    adminTarget = null
                }) { Text("Confirm Assignment") }
            },
            dismissButton = { TextButton(onClick = { adminTarget = null }) { Text("Cancel") } }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Church Hierarchy Management", fontWeight = FontWeight.Bold, color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF3F3D89))
            )
        },
        floatingActionButton = {
            val currentTabTitle = tabs.getOrElse(selectedTab) { "" }
            FloatingActionButton(
                onClick = {
                    val currentType = when (currentTabTitle) {
                        "Dioceses" -> "Diocese"
                        "Woredas" -> "Woreda"
                        "Churches" -> "Church"
                        else -> null
                    }
                    onAddClick(currentType)
                },
                containerColor = Color(0xFF3F3D89),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFFF5F5F5))
        ) {
            if (tabs.size > 1) {
                TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = Color(0xFF3F3D89)) {
                    tabs.forEachIndexed { index, title ->
                        Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val currentTabTitle = tabs.getOrElse(selectedTab) { "" }
                val isPatriarchateAdmin = role == UserRole.ADMIN && (
                    currentUser?.organizationType.equals(OrganizationTypes.PATRIARCHATE, ignoreCase = true) ||
                        (currentUser?.dioceseId == null && currentUser?.intermediateUnitId == null && currentUser?.churchId == null)
                    )
                val isDioceseOrAboveAdmin = role == UserRole.ADMIN && (
                    isPatriarchateAdmin ||
                        currentUser?.organizationType.equals(OrganizationTypes.DIOCESE, ignoreCase = true) ||
                        (currentUser?.dioceseId != null && currentUser?.intermediateUnitId == null && currentUser?.churchId == null)
                    )
                val isWoredaOrAboveAdmin = role == UserRole.ADMIN && currentUser?.churchId == null

                when (currentTabTitle) {
                    "Dioceses" -> {
                        items(dioceses) { diocese ->
                            OrgItemCard(
                                title = diocese.name, 
                                subtitle = "Bishop: ${diocese.bishopName ?: "Not Assigned"}", 
                                icon = Icons.Default.Public,
                                onEdit = { onEditClick("Diocese", diocese.id) },
                                showDeleteAction = isPatriarchateAdmin,
                                onDeleteClick = { dioceseToDelete = diocese },
                                showAdminAction = isPatriarchateAdmin,
                                onAdminClick = {
                                    adminName = ""
                                    adminEmail = ""
                                    selectedAssignRoleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN
                                    adminTarget = AssignAdminTarget.DioceseTarget(diocese)
                                },
                                onClick = {
                                    val idx = tabs.indexOf("Woredas")
                                    if (idx >= 0) selectedTab = idx
                                }
                            )
                        }
                    }
                    "Woredas" -> {
                        val woredas = organizations.filter {
                            it.organizationType == OrganizationTypes.WOREDA &&
                                !it.status.equals("INACTIVE", ignoreCase = true)
                        }
                        items(woredas) { woreda ->
                            val parentName = woreda.parentOrganizationName ?: "Assigned Diocese"
                            OrgItemCard(
                                title = woreda.name,
                                subtitle = "Diocese: $parentName" + (woreda.leaderName?.let { " • $it" } ?: ""),
                                icon = Icons.Default.AccountTree,
                                showDeleteAction = isDioceseOrAboveAdmin,
                                onDeleteClick = { woredaToDelete = woreda },
                                showAdminAction = isDioceseOrAboveAdmin,
                                onAdminClick = {
                                    adminName = ""
                                    adminEmail = ""
                                    selectedAssignRoleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN
                                    adminTarget = AssignAdminTarget.WoredaTarget(woreda)
                                },
                                onClick = {
                                    val idx = tabs.indexOf("Churches")
                                    if (idx >= 0) selectedTab = idx
                                }
                            )
                        }
                    }
                    "Churches" -> {
                        val activeChurches = churches.filter { !it.status.equals("INACTIVE", ignoreCase = true) }
                        items(activeChurches) { church ->
                            val parentDiocese = dioceses.find { it.id == church.dioceseId }?.name
                                ?: church.location
                                ?: "Assigned Diocese"
                            OrgItemCard(
                                title = church.name, 
                                subtitle = "Diocese: $parentDiocese", 
                                icon = Icons.Default.Church,
                                onEdit = { onEditClick("Church", church.id) },
                                showDeleteAction = isWoredaOrAboveAdmin,
                                onDeleteClick = { churchToDelete = church },
                                showAdminAction = isWoredaOrAboveAdmin,
                                onAdminClick = { 
                                    adminName = ""
                                    adminEmail = ""
                                    selectedAssignRoleId = com.example.orthodoxapp.utils.Constants.ROLE_ADMIN
                                    adminTarget = AssignAdminTarget.ChurchTarget(church)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private sealed class AssignAdminTarget(val displayName: String) {
    data class DioceseTarget(val diocese: Diocese) : AssignAdminTarget(diocese.name)
    data class WoredaTarget(val woreda: com.example.orthodoxapp.data.model.OrganizationEntity) : AssignAdminTarget(woreda.name)
    data class ChurchTarget(val church: Church) : AssignAdminTarget(church.name)
}

@Composable
fun OrgItemCard(
    title: String, 
    subtitle: String, 
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    showAdminAction: Boolean = false,
    onAdminClick: () -> Unit = {},
    showDeleteAction: Boolean = false,
    onDeleteClick: () -> Unit = {},
    onEdit: () -> Unit = {},
    onClick: () -> Unit = {}
) {
    var isActive by remember { mutableStateOf(true) }
    
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = if (isActive) Color.White else Color(0xFFEEEEEE))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = (if (isActive) Color(0xFF3F3D89) else Color.Gray).copy(alpha = 0.1f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = if (isActive) Color(0xFF3F3D89) else Color.Gray, modifier = Modifier.padding(8.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (isActive) Color.Black else Color.Gray)
                Text(subtitle, fontSize = 12.sp, color = Color.Gray)
            }
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF3F3D89), modifier = Modifier.size(20.dp))
                }
                
                if (showAdminAction && isActive) {
                    IconButton(onClick = onAdminClick, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "Assign Admin", tint = Color(0xFF3F3D89), modifier = Modifier.size(20.dp))
                    }
                }
                if (showDeleteAction) {
                    IconButton(onClick = onDeleteClick, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(20.dp))
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Switch(
                    checked = isActive, 
                    onCheckedChange = { isActive = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF3F3D89))
                )
                Text(if (isActive) "Active" else "Inactive", fontSize = 10.sp, color = if (isActive) Color(0xFF3F3D89) else Color.Gray)
            }
        }
    }
}
