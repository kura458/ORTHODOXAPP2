package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.ui.theme.PrimaryBlue

/**
 * Public Member Self-Registration Screen (SRS Sec 4).
 * Strictly creates MEMBER accounts only -> Phone OTP Verification -> PENDING_VERIFICATION
 * awaiting Local Church staff approval.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(
    viewModel: FinancialViewModel,
    onRegisterSuccess: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var memberCode by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var selectedChurchId by remember { mutableStateOf<Long?>(null) }
    var churchExpanded by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var otpCode by remember { mutableStateOf("") }

    val publicChurches by viewModel.publicChurches.collectAsState()
    val stepResponse by viewModel.memberRegistrationStep.collectAsState()
    val actionState by viewModel.actionState.collectAsState()
    val hostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.resetMemberRegistrationFlow()
        viewModel.loadPublicChurches()
    }

    LaunchedEffect(actionState) {
        if (actionState is ActionState.Error) {
            hostState.showSnackbar((actionState as ActionState.Error).message)
            viewModel.resetActionState()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Text("Member Self-Registration", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
            Text(
                "Create a Member account verified by your Local Church",
                fontSize = 13.sp,
                color = Color.Gray,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))

            if (stepResponse != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5))
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Registration Submitted!", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF065F46))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Member Code: ${stepResponse!!.memberCode}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF065F46))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Your account is PENDING_VERIFICATION. Please contact your Local Church Admin so they can verify and activate your account.",
                            fontSize = 13.sp,
                            color = Color(0xFF065F46),
                            textAlign = TextAlign.Center
                        )
                        if (!stepResponse!!.localChurchAdminName.isNullOrBlank() || !stepResponse!!.localChurchAdminPhone.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                "Admin: ${stepResponse!!.localChurchAdminName ?: "Local Church Admin"}" +
                                    (stepResponse!!.localChurchAdminPhone?.let { " • $it" } ?: ""),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                viewModel.resetMemberRegistrationFlow()
                                onBackToLogin()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Text("Back to Login")
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name *") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = PrimaryBlue) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = memberCode,
                    onValueChange = { memberCode = it },
                    label = { Text("Member ID (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null, tint = PrimaryBlue) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number *") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = PrimaryBlue) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = PrimaryBlue) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address / Location *") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = PrimaryBlue) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                ExposedDropdownMenuBox(
                    expanded = churchExpanded,
                    onExpandedChange = { churchExpanded = !churchExpanded }
                ) {
                    OutlinedTextField(
                        value = publicChurches.find { it.id == selectedChurchId }?.name ?: "Select Local Church *",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Local Church *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = churchExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = churchExpanded,
                        onDismissRequest = { churchExpanded = false }
                    ) {
                        publicChurches.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c.name) },
                                onClick = {
                                    selectedChurchId = c.id
                                    churchExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password *") },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        selectedChurchId?.let { cid ->
                            viewModel.registerMember(
                                fullName = fullName,
                                phone = phone,
                                email = email,
                                address = address,
                                churchId = cid,
                                memberCode = memberCode,
                                password = password,
                                confirmPassword = confirmPassword
                            )
                        }
                    },
                    enabled = fullName.isNotBlank() && phone.isNotBlank() && address.isNotBlank() &&
                        selectedChurchId != null && password.length >= 6 && password == confirmPassword &&
                        actionState !is ActionState.Loading,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Register as Member", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onBackToLogin) {
                    Text("Already have an account? Login", color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
