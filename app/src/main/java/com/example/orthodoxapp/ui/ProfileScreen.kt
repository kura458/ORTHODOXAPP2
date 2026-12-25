package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: FinancialViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {},
    onLogout: () -> Unit = { viewModel.logout(); onBack() }
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val role by viewModel.currentRole.collectAsState()
    val churches by viewModel.churches.collectAsState(initial = emptyList())
    val dioceses by viewModel.dioceses.collectAsState(initial = emptyList())
    val actionState by viewModel.actionState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current

    var showEditDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var editName by remember(currentUser) { mutableStateOf(currentUser?.name ?: "") }
    var editPhone by remember(currentUser) { mutableStateOf(currentUser?.phone ?: "") }

    LaunchedEffect(actionState) {
        when (actionState) {
            is ActionState.Success -> {
                snackbarHostState.showSnackbar("Profile updated.")
                viewModel.resetActionState()
            }
            is ActionState.Error -> {
                snackbarHostState.showSnackbar((actionState as ActionState.Error).message)
                viewModel.resetActionState()
            }
            else -> {}
        }
    }

    val roleName = when (role) {
        UserRole.ADMIN -> when (currentUser?.organizationType) {
            com.example.orthodoxapp.data.model.OrganizationTypes.PATRIARCHATE -> "Patriarchate Admin"
            com.example.orthodoxapp.data.model.OrganizationTypes.DIOCESE -> "Diocese Admin"
            com.example.orthodoxapp.data.model.OrganizationTypes.WOREDA -> "Woreda Admin"
            com.example.orthodoxapp.data.model.OrganizationTypes.LOCAL_CHURCH -> "Local Church Admin"
            else -> "Administrator"
        }
        UserRole.CASHIER -> "Cashier"
        UserRole.CONTROLLER -> "Controller / Auditor"
        UserRole.MEMBER -> "Church Member"
    }

    val assignedLocation = when {
        currentUser?.organizationName?.isNotBlank() == true -> currentUser!!.organizationName!!
        role == UserRole.ADMIN && currentUser?.churchId == null && currentUser?.dioceseId == null -> "Ethiopian Orthodox Tewahedo Church Patriarchate"
        currentUser?.churchId != null -> churches.find { it.id == currentUser?.churchId }?.name ?: "Assigned Parish"
        currentUser?.dioceseId != null -> dioceses.find { it.id == currentUser?.dioceseId }?.name ?: "Assigned Diocese"
        else -> "Not Assigned"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.personalIdentity, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
                        Text(strings.profileSettings, fontWeight = FontWeight.Bold, color = PureLinen)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(BackgroundLight)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            Surface(
                modifier = Modifier.size(96.dp),
                shape = CircleShape,
                color = OrthodoxBlue.copy(alpha = 0.1f),
                border = androidx.compose.foundation.BorderStroke(2.dp, OrthodoxGold)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.size(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(currentUser?.name ?: "Unknown User", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
            Text(roleName, fontSize = 14.sp, color = OrthodoxGold, fontWeight = FontWeight.Bold)

            Spacer(modifier = Modifier.height(24.dp))

            // Account Details Card
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    ProfileInfoRow(Icons.Default.Email, strings.emailLabel, currentUser?.email ?: "Not set")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                    ProfileInfoRow(Icons.Default.Phone, strings.phoneLabel, currentUser?.phone?.takeIf { it.isNotBlank() } ?: "Not set")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                    ProfileInfoRow(Icons.Default.Badge, strings.roleLabel, roleName)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                    ProfileInfoRow(Icons.Default.Church, strings.scopeLabel, assignedLocation)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    editName = currentUser?.name ?: ""
                    editPhone = currentUser?.phone ?: ""
                    showEditDialog = true
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                shape = RoundedCornerShape(16.dp),
                enabled = actionState !is ActionState.Loading
            ) {
                if (actionState is ActionState.Loading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                } else {
                    Text(strings.editProfile, fontWeight = FontWeight.Bold, color = PureLinen)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Profile & App Settings Card
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    ProfileSettingRow(
                        icon = Icons.Default.Language,
                        title = strings.languageLabel,
                        subtitle = "English / አማርኛ",
                        onClick = { onNavigate(Screen.Language.route) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                    ProfileSettingRow(
                        icon = Icons.Default.Notifications,
                        title = strings.notifications,
                        subtitle = strings.alertsSubtitle,
                        onClick = { onNavigate(Screen.Notifications.createRoute()) }
                    )
                    if (role != UserRole.MEMBER) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                        ProfileSettingRow(
                            icon = Icons.Default.Settings,
                            title = strings.systemSettings,
                            subtitle = strings.connectionPrefsSubtitle,
                            onClick = { onNavigate(Screen.Settings.route) }
                        )
                    } else {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                        ProfileSettingRow(
                            icon = Icons.Default.Lock,
                            title = strings.changePassword,
                            subtitle = strings.updatePasswordSubtitle,
                            onClick = { showChangePasswordDialog = true }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f))
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut, color = ErrorRed, fontWeight = FontWeight.Bold)
            }

            if (showEditDialog) {
                AlertDialog(
                    onDismissRequest = { showEditDialog = false },
                    title = { Text(strings.editProfile) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text(strings.fullNameLabel) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editPhone,
                                onValueChange = { editPhone = it },
                                label = { Text(strings.phoneLabel) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val updatedUser = currentUser?.copy(
                                    name = editName.trim(),
                                    phone = editPhone.trim().takeIf { it.isNotEmpty() }
                                )
                                if (updatedUser != null) {
                                    viewModel.updateUser(updatedUser)
                                }
                                showEditDialog = false
                            },
                            enabled = editName.isNotBlank()
                        ) {
                            Text(strings.save)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEditDialog = false }) {
                            Text(strings.cancel)
                        }
                    }
                )
            }

            if (showChangePasswordDialog) {
                var currentPass by remember { mutableStateOf("") }
                var newPass by remember { mutableStateOf("") }
                var confirmPass by remember { mutableStateOf("") }
                val mismatch = confirmPass.isNotEmpty() && newPass != confirmPass
                val tooShort = newPass.isNotEmpty() && newPass.length < 6

                AlertDialog(
                    onDismissRequest = { showChangePasswordDialog = false },
                    title = { Text(strings.changePassword, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = currentPass,
                                onValueChange = { currentPass = it },
                                label = { Text(strings.currentPasswordLabel) },
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = newPass,
                                onValueChange = { newPass = it },
                                label = { Text(strings.newPasswordLabel) },
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                singleLine = true,
                                isError = tooShort,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = confirmPass,
                                onValueChange = { confirmPass = it },
                                label = { Text(strings.confirmPasswordLabel) },
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                singleLine = true,
                                isError = mismatch,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.changePassword(currentPass, newPass)
                                showChangePasswordDialog = false
                            },
                            enabled = currentPass.isNotBlank() && newPass.length >= 6 && newPass == confirmPass
                        ) {
                            Text(strings.save)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showChangePasswordDialog = false }) {
                            Text(strings.cancel)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun ProfileInfoRow(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(10.dp), color = OrthodoxBlue.copy(alpha = 0.05f)) {
            Icon(icon, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.padding(8.dp).size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(label, fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
    }
}

@Composable
private fun ProfileSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = RoundedCornerShape(10.dp), color = OrthodoxBlue.copy(alpha = 0.08f)) {
            Icon(icon, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.padding(8.dp).size(20.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(subtitle, fontSize = 12.sp, color = TextSecondary)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
    }
}
