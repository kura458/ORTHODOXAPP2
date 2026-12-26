package com.example.orthodoxapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.data.model.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalPaymentScreen(viewModel: FinancialViewModel, onBack: () -> Unit) {
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val donationTypes = listOf(
        "Tithe",
        "Bikurat",
        "Vow",
        "Charity",
        "Monthly Offering",
        "Annual Offering",
        "Feast",
        "Building Fund",
        "Offering",
        "Donation",
        "Other"
    )
    val donationTypeLabels = mapOf(
        "Tithe" to strings.purposeTithe,
        "Bikurat" to strings.purposeBikurat,
        "Vow" to strings.purposeVow,
        "Charity" to strings.purposeCharity,
        "Monthly Offering" to strings.purposeMonthly,
        "Annual Offering" to strings.purposeAnnual,
        "Feast" to strings.purposeFeast,
        "Building Fund" to strings.purposeBuilding,
        "Offering" to strings.purposeOffering,
        "Donation" to strings.purposeDonation,
        "Other" to strings.purposeOther
    )
    var selectedDonationType by remember { mutableStateOf(donationTypes.first()) }
    
    val currencyCode = "ETB"
    var amountInput by remember { mutableStateOf("") }
    
    val localMethods = listOf(
        PaymentMethod("Telebirr", strings.methodMobileMoney, Icons.Default.AccountBalance, Color(0xFF0066FF)),
        PaymentMethod("Bank Transfer", strings.methodEthiopianBanks, Icons.Default.AccountBalance, Color(0xFFB45309))
    )

    val currentMethods = localMethods
    var selectedMethod by remember { mutableStateOf<PaymentMethod>(currentMethods.first()) }
    
    val ethiopianBanks = listOf(
        "Commercial Bank of Ethiopia (CBE)",
        "Awash International Bank",
        "Dashen Bank",
        "Bank of Abyssinia",
        "United Bank (Hibret Bank)",
        "Wegagen Bank",
        "Nib International Bank",
        "Zemen Bank",
        "Oromia International Bank",
        "Cooperative Bank of Oromia",
        "Bunna International Bank",
        "Berhan International Bank",
        "Enat Bank",
        "Addis International Bank",
        "Amhara Bank",
        "Global Bank Ethiopia",
        "Abay Bank",
        "Debub Global Bank",
        "Lion International Bank",
        "Tsehay Bank",
        "Ahadu Bank",
        "Siinqee Bank",
        "Shabelle Bank"
    )
    var selectedBank by remember { mutableStateOf(ethiopianBanks.first()) }
    var showBankSelector by remember { mutableStateOf(false) }
    var generatedRef by remember { mutableStateOf("") }
    
    LaunchedEffect(selectedMethod.name) {
        val prefix = if (selectedMethod.name == "Bank Transfer") "BNK" else "TLB"
        generatedRef = com.example.orthodoxapp.util.MoneyUtils.generateRealisticReference(prefix)
    }

    val churches by viewModel.churches.collectAsState(initial = emptyList())
    val publicChurches by viewModel.publicChurches.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val currentRole by viewModel.currentRole.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadPublicChurches()
    }

    val availableChurches = remember(publicChurches, churches) {
        if (publicChurches.isNotEmpty()) {
            publicChurches.map { pc -> Church(id = pc.id, name = pc.name, location = pc.location) }
        } else {
            churches
        }
    }
    var selectedChurchId by remember(currentUser?.churchId, availableChurches) {
        mutableStateOf(
            currentUser?.churchId?.takeIf { id -> availableChurches.any { it.id == id } }
                ?: availableChurches.firstOrNull()?.id
        )
    }
    var showChurchSelector by remember { mutableStateOf(false) }
    val gatewayState by viewModel.gatewayPaymentState.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(Unit) {
        onDispose { viewModel.resetGatewayPaymentState() }
    }

    LaunchedEffect(gatewayState) {
        if (gatewayState is FinancialViewModel.GatewayPaymentState.Failed) {
            val msg = (gatewayState as FinancialViewModel.GatewayPaymentState.Failed).message
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(strings.sacredGiving, color = PureLinen, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        },
        bottomBar = {
            if (gatewayState is FinancialViewModel.GatewayPaymentState.Idle ||
                gatewayState is FinancialViewModel.GatewayPaymentState.Failed) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shadowElevation = 16.dp,
                    color = SurfaceWhite
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        val parsedAmount = com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull(amountInput)
                        val displayAmount = parsedAmount?.takeIf { it > java.math.BigDecimal.ZERO } ?: java.math.BigDecimal.ZERO
                        
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(strings.amount, fontSize = 12.sp, color = TextSecondary)
                                Text(
                                    com.example.orthodoxapp.util.MoneyUtils.formatBigDecimal(displayAmount, currencyCode),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = OrthodoxBlue
                                )
                            }
                            
                            Button(
                                onClick = {
                                    val isTithe = selectedDonationType.equals("Tithe", ignoreCase = true)
                                    val targetChurchId = if (currentRole == UserRole.MEMBER && !isTithe) {
                                        selectedChurchId ?: viewModel.currentUser.value?.churchId ?: availableChurches.firstOrNull()?.id
                                    } else {
                                        viewModel.currentUser.value?.churchId ?: availableChurches.firstOrNull()?.id
                                    }
                                    val validRef = com.example.orthodoxapp.util.MoneyUtils.normalizeTransactionReferenceOrNull(generatedRef)
                                    if (parsedAmount == null || parsedAmount <= java.math.BigDecimal.ZERO) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Please enter a valid positive amount (up to 2 decimal places).")
                                        }
                                    } else if (validRef == null) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Unable to generate a valid transaction reference. Please try again.")
                                        }
                                    } else if (targetChurchId == null) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("No parish found. Please add or select a parish first.")
                                        }
                                    } else {
                                        val methodDetail = if (selectedMethod.name == "Bank Transfer") "Bank Transfer - $selectedBank" else "Telebirr"
                                        viewModel.simulateLocalPayment(
                                            paymentType = if (selectedDonationType.contains("Tithe")) "Tithe" else "Offering",
                                            amount = parsedAmount,
                                            churchId = targetChurchId,
                                            paymentMethod = methodDetail,
                                            referenceNumber = validRef
                                        )
                                    }
                                },
                                modifier = Modifier.height(56.dp).padding(start = 16.dp).weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                                enabled = parsedAmount != null && parsedAmount > java.math.BigDecimal.ZERO
                            ) {
                                Text(strings.submitPayment, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        when (val state = gatewayState) {
            is FinancialViewModel.GatewayPaymentState.Verified -> {
                PaymentSuccessScreen(state.receiptNumber, onBack)
            }
            is FinancialViewModel.GatewayPaymentState.Initiating -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BackgroundLight)
                        .padding(padding)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = OrthodoxBlue, modifier = Modifier.size(48.dp), strokeWidth = 4.dp)
                    Spacer(Modifier.height(24.dp))
                    Text(strings.submittingPayment, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(strings.pleaseWaitContribution, fontSize = 13.sp, color = TextSecondary, textAlign = TextAlign.Center)
                }
            }
            is FinancialViewModel.GatewayPaymentState.PendingConfirmation -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BackgroundLight)
                        .padding(padding)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = OrthodoxGold, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(20.dp))
                    Text("Awaiting Payment Confirmation", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Receipt: ${state.receiptNumber}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OrthodoxBlue)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Complete your payment with ${state.provider}. Your contribution will be recorded once confirmed.",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { viewModel.refreshGatewayPaymentStatus(state.receiptNumber) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)
                    ) {
                        Text("Check Verification Status", fontWeight = FontWeight.Bold, color = PureLinen)
                    }
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { viewModel.resetGatewayPaymentState() }) {
                        Text("Cancel / Start New Payment", color = TextSecondary)
                    }
                }
            }
            else -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BackgroundLight)
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                val parsedDisplayAmount = com.example.orthodoxapp.util.MoneyUtils.parseExactOrNull(amountInput)
                    ?.takeIf { it > java.math.BigDecimal.ZERO } ?: java.math.BigDecimal.ZERO

                // Contribution Notice Banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = OrthodoxBlue.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.donationApprovalNotice, fontSize = 12.sp, color = OrthodoxBlue, fontWeight = FontWeight.SemiBold)
                    }
                }

                // 0. Select Church / Parish
                // Business rule: Tithe (Asrat) goes only to the member's assigned local church;
                // other gifts can be given to any active church.
                if (currentRole == UserRole.MEMBER && availableChurches.isNotEmpty()) {
                    val isTithe = selectedDonationType.equals("Tithe", ignoreCase = true)
                    val assignedChurch = availableChurches.find { it.id == currentUser?.churchId }
                    val chosenChurch = if (isTithe) {
                        assignedChurch ?: availableChurches.first()
                    } else {
                        availableChurches.find { it.id == selectedChurchId } ?: availableChurches.first()
                    }
                    Column {
                        Text(strings.churches, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                        Spacer(Modifier.height(8.dp))
                        if (isTithe) {
                            OutlinedTextField(
                                value = chosenChurch.name,
                                onValueChange = { _ -> },
                                readOnly = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = { Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxBlue) },
                                supportingText = { Text("Tithe (Asrat) is directed to your assigned local church.") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedBorderColor = OrthodoxBlue.copy(alpha = 0.5f),
                                    focusedBorderColor = OrthodoxBlue
                                )
                            )
                        } else {
                            OutlinedButton(
                                onClick = { showChurchSelector = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OrthodoxBlue.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(chosenChurch.name, color = TextPrimary, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxBlue)
                                }
                            }
                        }
                        if (!isTithe && showChurchSelector) {
                            AlertDialog(
                                onDismissRequest = { showChurchSelector = false },
                                title = { Text(strings.churches) },
                                text = {
                                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 360.dp)) {
                                        availableChurches.forEach { ch ->
                                            Text(
                                                text = ch.name,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        selectedChurchId = ch.id
                                                        showChurchSelector = false
                                                    }
                                                    .padding(16.dp),
                                                color = if (selectedChurchId == ch.id) OrthodoxBlue else TextPrimary,
                                                fontWeight = if (selectedChurchId == ch.id) FontWeight.Bold else FontWeight.Normal
                                            )
                                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showChurchSelector = false }) { Text(strings.close) }
                                }
                            )
                        }
                    }
                }

                // 1. Donation Purpose
                Column {
                    Text(strings.donationPurpose, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(donationTypes) { type: String ->
                            val isSelected = selectedDonationType == type
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedDonationType = type },
                                label = { Text(donationTypeLabels[type] ?: type) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OrthodoxGold,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }

                // 2. Currency (ETB / Birr only) & Enter Amount
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(0.35f)) {
                        Text(strings.currency, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = "Birr (ETB)",
                            onValueChange = { _ -> },
                            readOnly = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = TextSecondary.copy(alpha = 0.4f),
                                focusedBorderColor = OrthodoxBlue
                            )
                        )
                    }
                    Column(modifier = Modifier.weight(0.65f)) {
                        Text(strings.amount, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { input: String -> amountInput = input },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text("0.00") },
                            suffix = { Text(currencyCode) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                        )
                    }
                }

                // 3. Payment Method
                Column {
                    Text(strings.paymentMethod, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    
                    currentMethods.forEach { method ->
                        val isSelected = selectedMethod == method
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clickable { selectedMethod = method },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) method.brandColor.copy(alpha = 0.05f) else SurfaceWhite,
                            border = BorderStroke(2.dp, if (isSelected) method.brandColor else Color.Transparent),
                            shadowElevation = if (isSelected) 0.dp else 2.dp
                        ) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = CircleShape, color = method.brandColor.copy(alpha = 0.1f), modifier = Modifier.size(52.dp)) {
                                    Icon(method.icon, contentDescription = null, tint = method.brandColor, modifier = Modifier.padding(14.dp))
                                }
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val displayMethodName = if (method.name == "Bank Transfer") strings.methodBankTransfer else strings.methodTelebirr
                                    Text(displayMethodName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Text(method.region, fontSize = 12.sp, color = TextSecondary)
                                }
                                if (isSelected) {
                                    Icon(Icons.Default.RadioButtonChecked, contentDescription = null, tint = method.brandColor)
                                }
                            }
                        }
                    }
                }

                // 3.5 Bank Selector (Conditional)
                // 3.5 Method-Specific Inputs
                if (selectedMethod.name == "Bank Transfer") {
                    Column {
                        Text(strings.selectYourBank, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showBankSelector = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OrthodoxBlue.copy(alpha = 0.5f))
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(selectedBank, color = TextPrimary, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OrthodoxBlue)
                            }
                        }
                        
                        if (showBankSelector) {
                            AlertDialog(
                                onDismissRequest = { showBankSelector = false },
                                title = { Text("Ethiopian Banks") },
                                text = {
                                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 400.dp)) {
                                        ethiopianBanks.forEach { bank ->
                                            Text(
                                                text = bank,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { 
                                                        selectedBank = bank
                                                        showBankSelector = false 
                                                    }
                                                    .padding(16.dp),
                                                color = if (selectedBank == bank) OrthodoxBlue else TextPrimary,
                                                fontWeight = if (selectedBank == bank) FontWeight.Bold else FontWeight.Normal
                                            )
                                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showBankSelector = false }) { Text("Close") }
                                }
                            )
                        }
                    }
                }

                // 4. System-Generated Transaction Reference (Read-only)
                Column {
                    Text(strings.transactionReference, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Text(strings.autoRefDesc, fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = generatedRef,
                        onValueChange = { _ -> },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = OrthodoxBlue.copy(alpha = 0.5f),
                            focusedBorderColor = OrthodoxBlue
                        )
                    )
                }

                // Summary and System Reference
                Card(
                    colors = CardDefaults.cardColors(containerColor = OrthodoxGold.copy(alpha = 0.05f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OrthodoxGold.copy(alpha = 0.2f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Amount:", fontSize = 14.sp)
                            Text(
                                com.example.orthodoxapp.util.MoneyUtils.formatBigDecimal(parsedDisplayAmount, currencyCode),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = OrthodoxBlue
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = OrthodoxGold.copy(alpha = 0.1f))
                        Spacer(Modifier.height(12.dp))
                        Text(strings.transferRemarkCode, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(strings.transferRemarkDesc, fontSize = 12.sp, color = TextSecondary)
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = OrthodoxBlue.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                generatedRef, 
                                modifier = Modifier.padding(12.dp), 
                                fontSize = 20.sp, 
                                fontWeight = FontWeight.ExtraBold, 
                                color = OrthodoxBlue, 
                                textAlign = TextAlign.Center,
                                letterSpacing = 2.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Remove the old button from here as it's now in the bottomBar
            }
        }
        }
    }
}

@Composable
fun PaymentSuccessScreen(reference: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color.White).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(shape = CircleShape, color = SuccessGreen.copy(alpha = 0.1f), modifier = Modifier.size(100.dp)) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.padding(24.dp))
        }
        Spacer(Modifier.height(24.dp))
        val strings = com.example.orthodoxapp.util.LocalAppStrings.current
        Text(strings.contributionRecorded, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        Text("${strings.transactionReference}: $reference", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = OrthodoxBlue)
        Spacer(Modifier.height(24.dp))
        Text(strings.contributionSavedDesc, textAlign = TextAlign.Center, color = TextSecondary, lineHeight = 20.sp)
        
        Spacer(Modifier.height(48.dp))
        
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp), colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)) {
            Text(strings.dashboard, fontWeight = FontWeight.Bold, color = PureLinen)
        }
    }
}


data class PaymentMethod(val name: String, val region: String, val icon: ImageVector, val brandColor: Color)
