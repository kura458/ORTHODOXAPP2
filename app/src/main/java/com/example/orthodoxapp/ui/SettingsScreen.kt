package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import com.example.orthodoxapp.data.network.NetworkClient
import com.example.orthodoxapp.security.SecurityManager
import com.example.orthodoxapp.sync.SyncWorker
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: FinancialViewModel, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val context = LocalContext.current
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val currentRole by viewModel.currentRole.collectAsState()
    var useLocalServer by remember { mutableStateOf(SecurityManager.isUseLocalServer()) }
    var localServerUrl by remember { mutableStateOf(SecurityManager.getLocalServerUrl()) }
    var localSyncStatus by remember { mutableStateOf<String?>(null) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }

    if (showChangePasswordDialog) {
        var currentPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }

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
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text(strings.confirmPasswordLabel) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.changePassword(currentPass, newPass)
                        showChangePasswordDialog = false
                        localSyncStatus = "Password updated."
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settings, fontWeight = FontWeight.Bold, color = PureLinen) },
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
                .verticalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.background)
        ) {
            SettingsSectionHeader(strings.accountAndSecurity)

            ListItem(
                headlineContent = { Text(strings.changePassword) },
                supportingContent = { Text(strings.updatePasswordSubtitle) },
                leadingContent = { Icon(Icons.Default.Lock, contentDescription = null, tint = OrthodoxBlue) },
                modifier = Modifier.clickable { showChangePasswordDialog = true }
            )
            HorizontalDivider()

            SettingsSectionHeader(strings.preferences)

            ListItem(
                headlineContent = { Text(strings.appLanguage) },
                supportingContent = { Text("${strings.languageLabel}: English / አማርኛ") },
                trailingContent = { Icon(Icons.Default.Language, contentDescription = null, tint = OrthodoxBlue) },
                modifier = Modifier.clickable { onNavigate("language") }
            )
            HorizontalDivider()

            ListItem(
                headlineContent = { Text(strings.notifications) },
                supportingContent = { Text(strings.notificationsEnabledDesc) },
                leadingContent = { Icon(Icons.Default.Notifications, contentDescription = null, tint = OrthodoxBlue) }
            )
            HorizontalDivider()

            if (currentRole != UserRole.MEMBER) {
                SettingsSectionHeader("Parish Office Connection")

                ListItem(
                    headlineContent = { Text("Use Local Parish Office") },
                    supportingContent = { Text("Connect over your parish office Wi-Fi network") },
                    trailingContent = {
                        Switch(
                            checked = useLocalServer,
                            onCheckedChange = { checked ->
                                useLocalServer = checked
                                SecurityManager.setLocalServerConfig(checked, localServerUrl)
                            }
                        )
                    }
                )

                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = localServerUrl,
                        onValueChange = { localServerUrl = it },
                        label = { Text("Office Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                SecurityManager.setLocalServerConfig(useLocalServer, localServerUrl)
                                SyncWorker.enqueueLocalSync(context)
                                localSyncStatus = "Connection settings saved."
                            }
                        ) {
                            Text(strings.save)
                        }
                    }
                    localSyncStatus?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(msg, fontSize = 12.sp, color = OrthodoxBlue)
                    }
                }
                HorizontalDivider()
            }

            SettingsSectionHeader(strings.accountSection)
            
            ListItem(
                headlineContent = { Text(strings.signOut) },
                supportingContent = { Text(strings.signOutDesc) },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = ErrorRed) },
                modifier = Modifier.clickable { viewModel.logout() }
            )
            HorizontalDivider()
            
            ListItem(
                headlineContent = { Text(strings.appVersionLabel) },
                supportingContent = { Text("1.5.0") },
                leadingContent = { Icon(Icons.Default.Info, contentDescription = null, tint = Color.Gray) }
            )
        }
    }
}

@Composable
fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        color = OrthodoxBlue,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}
