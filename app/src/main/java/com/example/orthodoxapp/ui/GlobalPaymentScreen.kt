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
    val donationTypes = listOf("Tithe (áŠ áˆµáˆ«á‰µ)", "Building Fund (áˆ…áŠ•áŒ»)", "Monthly Payment (á‹ˆáˆ­áˆƒá‹Š)", "Vow (áˆµáˆˆá‰µ)", "St. George (á‰…á‹±áˆµ áŒŠá‹®áˆ­áŒŠáˆµ)", "St. Mary (áˆ›áˆ­á‹«áˆ)", "Offering (á‰áˆ­á‰£áŠ•)", "Other (áˆŒáˆ‹)")
    var selectedDonationType by remember { mutableStateOf(donationTypes.first()) }
    
    val liveRates by viewModel.exchangeRates.collectAsState()
    
    val currencies = remember(liveRates) {
        listOf(
            com.example.orthodoxapp.data.model.Currency("ETB", "ðŸ‡ªðŸ‡¹", 1.0),
            com.example.orthodoxapp.data.model.Currency("USD", "ðŸ‡ºðŸ‡¸", liveRates["USD"] ?: 124.50),
            com.example.orthodoxapp.data.model.Currency("EUR", "ðŸ‡ªðŸ‡º", liveRates["EUR"] ?: 132.80),
            com.example.orthodoxapp.data.model.Currency("GBP", "ðŸ‡¬ðŸ‡§", liveRates["GBP"] ?: 156.20)
        )
    }
    var selectedCurrency by remember(currencies) { mutableStateOf<com.example.orthodoxapp.data.model.Currency>(currencies.first()) }
    var amountInput by remember { mutableStateOf("") }
    var userRefInput by remember { mutableStateOf("") }
    var cardNumber by remember { mutableStateOf("") }
    var cardExpiry by remember { mutableStateOf("") }
    var cardCvv by remember { mutableStateOf("") }
    
    val localMethods = listOf(
        PaymentMethod("Telebirr", "Mobile Money", Icons.Default.AccountBalance, Color(0xFF0066FF)),
        PaymentMethod("CBE Birr", "Mobile Money", Icons.Default.AccountBalance, Color(0xFF800080)),
        PaymentMethod("Chapa", "Direct Payment", Icons.Default.FlashOn, Color(0xFFE11D48)),
        PaymentMethod("M-PESA", "Mobile Money", Icons.Default.Smartphone, Color(0xFF00B140)),
        PaymentMethod("Amole", "Dashen Bank", Icons.Default.AccountBalance, Color(0xFFEAB308)),
        PaymentMethod("SantimPay", "Gateway", Icons.Default.Payments, Color(0xFF3B82F6)),
        PaymentMethod("YenePay", "Gateway", Icons.Default.Wallet, Color(0xFFF97316)),
        PaymentMethod("Bank Transfer", "Ethiopian Banks", Icons.Default.AccountBalance, Color(0xFFB45309))
    )

    val internationalMethods = listOf(
        PaymentMethod("PayPal", "Global Secure", Icons.Default.Language, Color(0xFF003087)),
        PaymentMethod("International Card", "Visa / Mastercard", Icons.Default.CreditCard, Color(0xFF10B981)),
        PaymentMethod("Stripe Checkout", "Global Gateway", Icons.Default.Payments, Color(0xFF6366F1))
    )
    
    val currentMethods = if (selectedCurrency.code == "ETB") localMethods else internationalMethods
    var selectedMethod by remember(selectedCurrency) { mutableStateOf<PaymentMethod>(currentMethods.first()) }
    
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
    
    LaunchedEffect(Unit) {
        generatedRef = "REF-${System.currentTimeMillis().toString().takeLast(8)}"
    }

    val gatewayState by viewModel.gatewayPaymentState.collectAsState()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(Unit) {
        onDispose { viewModel.resetGatewayPaymentState() }
    }

    LaunchedEffect(gatewayState) {
        if (gatewayState is FinancialViewModel.GatewayPaymentState.PendingConfirmation) {
            val url = (gatewayState as FinancialViewModel.GatewayPaymentState.PendingConfirmation).checkoutUrl
            if (url.isNotBlank()) {
                runCatching { uriHandler.openUri(url) }
            }
        } else if (gatewayState is FinancialViewModel.GatewayPaymentState.Failed) {
            val msg = (gatewayState as FinancialViewModel.GatewayPaymentState.Failed).message
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Sacred Giving / Donation", color = PureLinen, fontWeight = FontWeight.Bold) },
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
                                Text("Total Amount", fontSize = 12.sp, color = TextSecondary)
                                Text(
                                    com.example.orthodoxapp.util.MoneyUtils.formatBigDecimal(displayAmount, selectedCurrency.code),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = OrthodoxBlue
                                )
                            }
                            
                            Button(
                                onClick = {
                                    val assignedChurchId = viewModel.currentUser.value?.churchId
                                    if (parsedAmount == null || parsedAmount <= java.math.BigDecimal.ZERO) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Please enter a valid positive amount (up to 2 decimal places).")
                                        }
                                    } else if (assignedChurchId != null) {
                                        val finalRef = if (userRefInput.isNotBlank()) userRefInput else generatedRef
                                        viewModel.initiateGatewayPayment(
                                            paymentType = if (selectedDonationType.contains("Tithe")) "Tithe" else "Offering",
                                            originalAmount = parsedAmount,
                                            currencyCode = selectedCurrency.code,
                                            churchId = assignedChurchId,
                                            paymentMethod = selectedMethod.name,
                                            referenceNumber = finalRef
                                        )
                                    }
                                },
                                modifier = Modifier.height(56.dp).padding(start = 16.dp).weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = when (selectedMethod.name) {
                                        "PayPal" -> Color(0xFF003087)
                                        "Stripe Checkout" -> Color(0xFF635BFF)
                                        "International Card" -> Color(0xFF10B981)
                                        else -> OrthodoxBlue
                                    }
                                ),
                                enabled = parsedAmount != null && parsedAmount > java.math.BigDecimal.ZERO && userRefInput.isNotBlank()
                            ) {
                                Text("Proceed to Gateway", fontWeight = FontWeight.Bold)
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
                    Text("Creating Secure Payment Request...", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Registering pending transaction with backend.", fontSize = 13.sp, color = TextSecondary, textAlign = TextAlign.Center)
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
                    Text("Awaiting Gateway Confirmation", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text("Receipt: ${state.receiptNumber}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OrthodoxBlue)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Complete your payment with ${state.provider}. Your contribution will only enter the church ledger after the backend verifies the provider confirmation.",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    if (state.checkoutUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(state.checkoutUrl) } },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("Open ${state.provider} Checkout", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                    }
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
                val enteredAmount = amountInput.toDoubleOrNull() ?: 0.0

                // Security Banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = SuccessGreen.copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Secure SSL-Encrypted Transaction", fontSize = 12.sp, color = SuccessGreen, fontWeight = FontWeight.Bold)
                    }
                }

                // 1. Donation Purpose
                Column {
                    Text("Donation Purpose", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(donationTypes) { type: String ->
                            val isSelected = selectedDonationType == type
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedDonationType = type },
                                label = { Text(type) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OrthodoxGold,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }

                // 2. Select Currency & Enter Amount
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(0.4f)) {
                        Text("Currency", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        Box {
                            var expanded by remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { expanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("${selectedCurrency.flag} ${selectedCurrency.code}")
                            }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                currencies.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text("${c.flag} ${c.code}") },
                                        onClick = { selectedCurrency = c; expanded = false }
                                    )
                                }
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(0.6f)) {
                        Text("Enter Amount", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { input: String -> amountInput = input },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            placeholder = { Text("0.00") },
                            suffix = { Text(selectedCurrency.code) },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        )
                        
                        if (selectedCurrency.code != "ETB" && enteredAmount > 0) {
                            val convertedAmount = enteredAmount * selectedCurrency.rateToEtb
                            Text(
                                text = "â‰ˆ ETB ${String.format("%,.2f", convertedAmount)}",
                                fontSize = 12.sp,
                                color = SuccessGreen,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                            )
                        }
                    }
                }

                // 3. Payment Method
                Column {
                    Text("Select Payment Method", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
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
                                    Text(method.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                if (selectedMethod.name == "Bank Transfer" || selectedMethod.name == "CBE Birr" || selectedMethod.name == "Telebirr" || selectedMethod.name == "Amole" || selectedMethod.name == "M-PESA") {
                    Column {
                        Text(if (selectedMethod.name == "Bank Transfer") "Select Your Bank" else "Source Account / Service", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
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
                } else if (selectedMethod.name == "International Card" || selectedMethod.name == "Stripe Checkout") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = InfoBlue.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.2f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = InfoBlue, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Secure Card Checkout", fontWeight = FontWeight.Bold, color = InfoBlue)
                            Text("Your card details are handled exclusively by our secure PCI-compliant gateway.", fontSize = 11.sp, textAlign = TextAlign.Center)
                        }
                    }
                } else if (selectedMethod.name == "Chapa") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFFE11D48).copy(alpha = 0.05f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFE11D48).copy(alpha = 0.2f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.FlashOn, contentDescription = null, tint = Color(0xFFE11D48), modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Fast Secure Payment via Chapa", fontWeight = FontWeight.Bold, color = Color(0xFFE11D48))
                            Text("You will be redirected to the secure Chapa payment gateway.", fontSize = 11.sp, textAlign = TextAlign.Center)
                        }
                    }
                }

                // 4. Reference Number (MANDATORY for all)
                Column {
                    Text("Transaction Reference", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Text("Enter the unique ID / Reference from your payment provider", fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = userRefInput,
                        onValueChange = { input: String -> userRefInput = input },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text("Reference Number") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = OrthodoxBlue)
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
                            Text("Amount to Pay:", fontSize = 14.sp)
                            Text("${selectedCurrency.code} ${String.format("%,.2f", enteredAmount)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = OrthodoxBlue)
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = OrthodoxGold.copy(alpha = 0.1f))
                        Spacer(Modifier.height(12.dp))
                        Text("Payment Instruction:", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Please use the code below as the 'Reason' or 'Remark' in your transfer for verification.", fontSize = 12.sp, color = TextSecondary)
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
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Need help? Contact Parish Treasury: +251 911...", fontSize = 11.sp, color = OrthodoxBlue)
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
        Text("Payment Verified!", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        Text("Receipt: $reference", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = OrthodoxBlue)
        Spacer(Modifier.height(24.dp))
        Text("The backend has verified your payment with the gateway and recorded your contribution in the church ledger.", textAlign = TextAlign.Center, color = TextSecondary, lineHeight = 20.sp)
        
        Spacer(Modifier.height(48.dp))
        
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp), colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)) {
            Text("Back to Dashboard", fontWeight = FontWeight.Bold, color = PureLinen)
        }
    }
}


data class PaymentMethod(val name: String, val region: String, val icon: ImageVector, val brandColor: Color)
