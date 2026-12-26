package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordIncomeScreen(viewModel: FinancialViewModel, onBack: () -> Unit) {
    val currentRole by viewModel.currentRole.collectAsState()
    val isMember = currentRole == UserRole.MEMBER

    var amount by remember { mutableStateOf("") }
    val currencyCode = "ETB"
    
    var source by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Tithe") }
    var paymentMethod by remember { mutableStateOf("Cash") }
    val referenceNumber = remember { com.example.orthodoxapp.util.MoneyUtils.generateRealisticReference("REC") }
    var description by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var methodExpanded by remember { mutableStateOf(false) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    
    val context = LocalContext.current
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        selectedImageUri = uri
    }
    
    val categories = listOf("Tithe", "Donation", "Offering", "Rent", "Service Income", "Project Income", "Asset Sale", "Other")
    val paymentMethods = listOf("Cash", "Bank Transfer", "Mobile Banking")
    val ethiopianBanks = listOf(
        "Commercial Bank of Ethiopia (CBE)", "Awash Bank", "Dashen Bank", 
        "Bank of Abyssinia", "Hibret Bank", "United Bank", "Nib Bank", 
        "Wegagen Bank", "Zemen Bank", "Cooperative Bank of Oromia", 
        "Bunna Bank", "Berhan Bank", "Abay Bank", "Addis International Bank", 
        "Enat Bank", "Oromia International Bank", "Global Bank Ethiopia", "Amhara Bank"
    )
    val mobilePlatforms = listOf("telebirr", "M-PESA", "CBE Birr", "Amole", "HelloCash")

    var selectedBank by remember { mutableStateOf("") }
    var selectedMobilePlatform by remember { mutableStateOf("") }
    var bankExpanded by remember { mutableStateOf(false) }
    var mobileExpanded by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    val actionState by viewModel.actionState.collectAsState()
    val currentUserState by viewModel.currentUser.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val scopedChurches = remember(churches, currentUserState) {
        churches.filter { church ->
            !church.status.equals("INACTIVE", ignoreCase = true) && when {
                currentUserState?.churchId != null -> church.id == currentUserState?.churchId
                currentUserState?.intermediateUnitId != null -> church.intermediateUnitId == currentUserState?.intermediateUnitId
                currentUserState?.dioceseId != null -> church.dioceseId == currentUserState?.dioceseId
                else -> true
            }
        }
    }
    var selectedScopedChurchId by remember(scopedChurches, currentUserState) {
        mutableStateOf(currentUserState?.churchId ?: scopedChurches.firstOrNull()?.id)
    }

    LaunchedEffect(actionState) {
        if (!isSubmitting) return@LaunchedEffect
        when (actionState) {
            is ActionState.Success -> {
                isSubmitting = false
                viewModel.resetActionState()
                Toast.makeText(context, "Income recorded! Ref: $referenceNumber", Toast.LENGTH_LONG).show()
                onBack()
            }
            is ActionState.Error -> {
                isSubmitting = false
                Toast.makeText(context, (actionState as ActionState.Error).message, Toast.LENGTH_LONG).show()
                viewModel.resetActionState()
            }
            else -> {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isMember) strings.give else strings.recordParishIncome, fontWeight = FontWeight.Bold, color = PureLinen) },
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
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Header Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = OrthodoxGold.copy(alpha = 0.05f)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = OrthodoxGold)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        if (isMember) strings.memberContributeNote else strings.incomeAccountabilityNote,
                        fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium
                    )
                }
            }

            // Amount Input (ETB / Birr only)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(0.35f)) {
                    Text(strings.currency, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = "Birr (ETB)",
                        onValueChange = { _ -> },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                    )
                }
                Column(modifier = Modifier.weight(0.65f)) {
                    Text("${strings.amount} ($currencyCode)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text("0.00") },
                        leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null, tint = OrthodoxBlue) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                    )
                }
            }

            // Source Input
            if (!isMember) {
                Column {
                    Text(strings.sourceLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = source,
                        onValueChange = { source = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text("Search or enter member name") },
                        leadingIcon = { Icon(Icons.Default.PersonSearch, contentDescription = null, tint = OrthodoxBlue) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                    )
                }
            } else {
                LaunchedEffect(Unit) { source = "Self (Member)" }
            }

            if (currentUserState?.churchId == null && scopedChurches.isNotEmpty()) {
                var expandedTargetChurch by remember { mutableStateOf(false) }
                Column {
                    Text("Target Parish / Church", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = expandedTargetChurch,
                        onExpandedChange = { expandedTargetChurch = !expandedTargetChurch },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = scopedChurches.find { it.id == selectedScopedChurchId }?.name ?: "Select Parish",
                            onValueChange = { _ -> },
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedTargetChurch) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(16.dp),
                            leadingIcon = { Icon(Icons.Default.Church, contentDescription = null, tint = OrthodoxBlue) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                        )
                        ExposedDropdownMenu(
                            expanded = expandedTargetChurch,
                            onDismissRequest = { expandedTargetChurch = false }
                        ) {
                            scopedChurches.forEach { church ->
                                DropdownMenuItem(
                                    text = { Text(church.name) },
                                    onClick = { selectedScopedChurchId = church.id; expandedTargetChurch = false }
                                )
                            }
                        }
                    }
                }
            }

            // Category Selection
            Column {
                Text(strings.categoryLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = { _ -> },
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null, tint = OrthodoxBlue) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedCategory = category
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Payment Method Selection
            Column {
                Text(strings.paymentMethod, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                ExposedDropdownMenuBox(
                    expanded = methodExpanded,
                    onExpandedChange = { methodExpanded = !methodExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = paymentMethod,
                        onValueChange = { _ -> },
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(Icons.Default.Payment, contentDescription = null, tint = OrthodoxBlue) },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                    )
                    ExposedDropdownMenu(
                        expanded = methodExpanded,
                        onDismissRequest = { methodExpanded = false }
                    ) {
                        paymentMethods.forEach { method ->
                            DropdownMenuItem(
                                text = { Text(method) },
                                onClick = {
                                    paymentMethod = method
                                    methodExpanded = false
                                }
                            )
                        }
                    }
                }

                // Sub-selection for Bank
                if (paymentMethod == "Bank Transfer") {
                    Spacer(Modifier.height(16.dp))
                    Text("Select Bank", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = bankExpanded,
                        onExpandedChange = { bankExpanded = !bankExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedBank,
                            onValueChange = { _ -> },
                            readOnly = true,
                            placeholder = { Text("Choose Ethiopian Bank") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(16.dp),
                            leadingIcon = { Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxBlue) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                        )
                        ExposedDropdownMenu(
                            expanded = bankExpanded,
                            onDismissRequest = { bankExpanded = false }
                        ) {
                            ethiopianBanks.forEach { bank ->
                                DropdownMenuItem(
                                    text = { Text(bank) },
                                    onClick = {
                                        selectedBank = bank
                                        bankExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Sub-selection for Mobile Banking
                if (paymentMethod == "Mobile Banking") {
                    Spacer(Modifier.height(16.dp))
                    Text("Select Platform", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = mobileExpanded,
                        onExpandedChange = { mobileExpanded = !mobileExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedMobilePlatform,
                            onValueChange = { _ -> },
                            readOnly = true,
                            placeholder = { Text("Choose Mobile Service") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = mobileExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            shape = RoundedCornerShape(16.dp),
                            leadingIcon = { Icon(Icons.Default.Smartphone, contentDescription = null, tint = OrthodoxBlue) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                        )
                        ExposedDropdownMenu(
                            expanded = mobileExpanded,
                            onDismissRequest = { mobileExpanded = false }
                        ) {
                            mobilePlatforms.forEach { platform ->
                                DropdownMenuItem(
                                    text = { Text(platform) },
                                    onClick = {
                                        selectedMobilePlatform = platform
                                        mobileExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Date Selection
            var showDatePicker by remember { mutableStateOf(false) }
            val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
            val formattedDate = remember(datePickerState.selectedDateMillis) {
                val millis = datePickerState.selectedDateMillis ?: System.currentTimeMillis()
                java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(millis))
            }

            if (showDatePicker) {
                DatePickerDialog(
                    onDismissRequest = { showDatePicker = false },
                    confirmButton = {
                        TextButton(onClick = { showDatePicker = false }) { Text("OK") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
                    }
                ) {
                    DatePicker(state = datePickerState)
                }
            }

            Column {
                Text(strings.dateLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }) {
                    OutlinedTextField(
                        value = formattedDate,
                        onValueChange = { _ -> },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = false, // Disabled to prevent keyboard, but click is handled by Box
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null, tint = OrthodoxBlue) },
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledBorderColor = OrthodoxBlue,
                            disabledTextColor = TextPrimary,
                            disabledLeadingIconColor = OrthodoxBlue,
                            disabledPlaceholderColor = TextSecondary
                        )
                    )
                }
            }

            // Description
            Column {
                Text(strings.descriptionLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text(strings.noteAboutIncomeHint) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = OrthodoxBlue) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
                )
            }

            // System-Generated Reference Number (Read-only)
            Column {
                Text(strings.transactionReference, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { _ -> },
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Numbers, contentDescription = null, tint = OrthodoxGold) },
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = OrthodoxBlue.copy(alpha = 0.5f),
                        focusedBorderColor = OrthodoxBlue
                    )
                )
                Text(strings.autoVerifiableRefDesc, fontSize = 11.sp, color = TextSecondary, modifier = Modifier.padding(top = 4.dp))
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    val validRef = com.example.orthodoxapp.util.MoneyUtils.normalizeTransactionReferenceOrNull(referenceNumber)
                    if (amount.isBlank() || source.isBlank()) {
                        Toast.makeText(context, "Please enter amount and source", Toast.LENGTH_SHORT).show()
                    } else if (validRef == null) {
                        Toast.makeText(context, "Reference must be 6–40 characters (letters, numbers, '-' or '_')", Toast.LENGTH_SHORT).show()
                    } else {
                        val exactAmount = com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull(amount)
                        val currentUser = viewModel.currentUser.value
                        val assignedChurchId = currentUser?.churchId ?: selectedScopedChurchId
                        if (exactAmount == null || exactAmount <= java.math.BigDecimal.ZERO) {
                            Toast.makeText(context, "Invalid amount", Toast.LENGTH_SHORT).show()
                        } else if (assignedChurchId == null) {
                            Toast.makeText(context, "No assigned church found for your account", Toast.LENGTH_SHORT).show()
                        } else {
                            isSubmitting = true
                            val finalMethod = when (paymentMethod) {
                                "Bank Transfer" -> if (selectedBank.isNotEmpty()) "Bank ($selectedBank)" else "Bank Transfer"
                                "Mobile Banking" -> if (selectedMobilePlatform.isNotEmpty()) "Mobile ($selectedMobilePlatform)" else "Mobile Banking"
                                else -> paymentMethod
                            }

                            viewModel.addIncome(
                                amount = exactAmount,
                                source = source.trim(),
                                accountId = 1L,
                                churchId = assignedChurchId,
                                category = selectedCategory,
                                description = description.trim().takeIf { it.isNotEmpty() },
                                paymentMethod = finalMethod,
                                referenceNumber = validRef,
                                originalAmount = exactAmount,
                                originalCurrency = currencyCode
                            )
                        }
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = PureLinen, strokeWidth = 2.dp)
                } else {
                    Text("✔ ${strings.saveIncome}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PureLinen)
                }
            }
        }
    }
}
