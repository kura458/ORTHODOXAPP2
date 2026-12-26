package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionReceiptScreen(
    type: String? = "INCOME",
    id: Long? = 0L,
    viewModel: FinancialViewModel,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val incomeRecords by viewModel.income.collectAsState()
    val expenseRecords by viewModel.expenses.collectAsState()
    
    val currentUser by viewModel.currentUser.collectAsState()
    val churches by viewModel.churches.collectAsState()
    val orgName = churches.find { it.id == currentUser?.churchId }?.name
        ?: currentUser?.organizationName
        ?: "Assigned Organization"

    val transactionData = if (type == "INCOME") {
        incomeRecords.find { it.id == id }?.let {
            ReceiptData(
                amount = it.amount,
                source = it.source,
                category = it.category ?: "Tithe",
                reference = it.referenceNumber ?: "TRX-INC-${it.id}",
                date = it.date,
                status = it.status,
                paymentMethod = it.paymentMethod ?: "Cash",
                originalAmount = it.originalAmount,
                originalCurrency = it.originalCurrency
            )
        }
    } else {
        expenseRecords.find { it.id == id }?.let {
            ReceiptData(
                amount = it.amount,
                source = it.recipient ?: "Unknown",
                category = it.category,
                reference = it.referenceNumber ?: "TRX-EXP-${it.id}",
                date = it.date,
                status = it.status,
                paymentMethod = it.paymentMethod ?: "Cash"
            )
        }
    }

    val cardBg = Color.White
    val textColor = Color(0xFF1E293B)
    val textLight = Color(0xFF64748B)
    val greenColor = Color(0xFF10B981)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transaction Details", color = Color.White, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    if (transactionData?.status == "APPROVED") {
                        IconButton(onClick = {
                            com.example.orthodoxapp.util.ReportExportUtility.exportReceiptToPdf(
                                context = context,
                                partyLabel = if (type == "INCOME") "From" else "To",
                                partyValue = transactionData.source,
                                amountEtb = transactionData.amount,
                                category = transactionData.category,
                                paymentMethod = transactionData.paymentMethod,
                                reference = transactionData.reference,
                                status = transactionData.status,
                                dateMillis = transactionData.date
                            )
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Download PDF", tint = Color.White)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PrimaryBlue)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PrimaryBlue)
                .padding(padding)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg)
            ) {
                if (transactionData == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Transaction not found", color = textColor)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(16.dp))
                        
                        // Icon based on status
                        Surface(
                            color = if (transactionData.status == "APPROVED") greenColor else Color(0xFFF59E0B),
                            shape = CircleShape,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Icon(
                                if (transactionData.status == "APPROVED") Icons.Default.Check else Icons.Default.HourglassEmpty, 
                                contentDescription = "Status", 
                                tint = Color.White, 
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        
                        Spacer(Modifier.height(16.dp))
                        val isApproved = transactionData.status == "APPROVED"
                        val isLocalDraft = transactionData.status == "LOCAL_DRAFT"
                        Text(
                            when {
                                isApproved -> "Server-Verified Receipt"
                                isLocalDraft -> "Local Draft (Not Yet Synced)"
                                else -> "Pending Verification"
                            },
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isApproved) greenColor else Color(0xFFF59E0B)
                        )
                        Text(
                            when {
                                isApproved -> "Officially verified and recorded by the backend."
                                isLocalDraft -> "Provisional offline acknowledgment — NOT an official approved receipt. Saved locally and awaiting server sync and approval."
                                else -> "Provisional acknowledgment — NOT an official approved receipt. Awaiting administrative approval on the server."
                            },
                            fontSize = 14.sp,
                            color = if (isApproved) textLight else Color(0xFFB45309),
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(Modifier.height(24.dp))
                        Text("ETB ${String.format(java.util.Locale.getDefault(), "%,.2f", transactionData.amount)}", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
                        
                        if (transactionData.originalCurrency != null && transactionData.originalCurrency != "ETB" && transactionData.originalAmount != null) {
                            Text(
                                "Original: ${transactionData.originalCurrency} ${String.format(java.util.Locale.getDefault(), "%,.2f", transactionData.originalAmount)}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = textLight,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        
                        Spacer(Modifier.height(32.dp))
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        Spacer(Modifier.height(24.dp))
                        
                        // Details Table
                        ReceiptDetailRow("Organization", orgName)
                        ReceiptDetailRow(if (type == "INCOME") "From" else "To", transactionData.source)
                        ReceiptDetailRow("Category", transactionData.category)
                        ReceiptDetailRow("Payment Method", transactionData.paymentMethod)
                        ReceiptDetailRow("Transaction ID", transactionData.reference)
                        ReceiptDetailRow("Approval Status", transactionData.status.uppercase())
                        ReceiptDetailRow("Date", java.text.DateFormat.getDateTimeInstance().format(transactionData.date))
                        
                        Spacer(Modifier.height(24.dp))
                        
                        // Verification Section
                        if (isApproved) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = BackgroundLight
                            ) {
                                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Official Ecclesiastical Seal", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OrthodoxBlue)
                                    Spacer(Modifier.height(12.dp))
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(60.dp), tint = TextPrimary)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Scan to verify cryptographic proof", fontSize = 10.sp, color = TextSecondary)
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    "PROVISIONAL ACKNOWLEDGMENT ONLY — NOT AN OFFICIAL APPROVED RECEIPT",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                        
                        Spacer(Modifier.weight(1f))
                        
                        // Scripture Quote
                        Text(
                            "\"God loves a cheerful giver.\"",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            fontStyle = FontStyle.Italic,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "2 Corinthians 9:7",
                            fontSize = 12.sp,
                            color = OrthodoxGoldDark,
                            fontWeight = FontWeight.Bold
                        )
                        
                        Spacer(Modifier.height(24.dp))
                        
                        if (transactionData.status == "APPROVED") {
                            Button(
                                onClick = {
                                    com.example.orthodoxapp.util.ReportExportUtility.exportReceiptToPdf(
                                        context = context,
                                        partyLabel = if (type == "INCOME") "From" else "To",
                                        partyValue = transactionData.source,
                                        amountEtb = transactionData.amount,
                                        category = transactionData.category,
                                        paymentMethod = transactionData.paymentMethod,
                                        reference = transactionData.reference,
                                        status = transactionData.status,
                                        dateMillis = transactionData.date
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = PureLinen)
                                Spacer(Modifier.width(8.dp))
                                Text("✔ Download PDF", fontWeight = FontWeight.Bold, color = PureLinen)
                            }
                        }
                    }
                }
            }
        }
    }
}

data class ReceiptData(
    val amount: java.math.BigDecimal,
    val source: String,
    val category: String,
    val reference: String,
    val date: Long,
    val status: String,
    val paymentMethod: String = "Cash",
    val originalAmount: java.math.BigDecimal? = null,
    val originalCurrency: String? = null
)

@Composable
fun ReceiptDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp, color = Color(0xFF64748B))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1E293B))
    }
}
