package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.ui.components.EmptyStateView
import com.example.orthodoxapp.ui.components.TransactionStatusChip
import com.example.orthodoxapp.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

private data class LedgerEntryItem(
    val id: Long,
    val type: String, // INCOME or EXPENSE
    val title: String,
    val category: String,
    val amount: Double,
    val currency: String,
    val status: String,
    val date: Long,
    val reference: String,
    val description: String,
    val paymentMethod: String,
    val creatorId: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsListScreen(
    viewModel: FinancialViewModel,
    onBack: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentUser by viewModel.currentUser.collectAsState()
    val currentRole by viewModel.currentRole.collectAsState()
    val incomeList by viewModel.income.collectAsState()
    val expenseList by viewModel.expenses.collectAsState()
    val serverContributions by viewModel.memberContributions.collectAsState()
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current

    LaunchedEffect(currentUser?.id, currentRole) {
        if (currentRole == UserRole.MEMBER) {
            viewModel.loadMyContributions()
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var selectedDetail by remember { mutableStateOf<LedgerEntryItem?>(null) }

    val combinedItems = remember(incomeList, expenseList, serverContributions, currentUser?.id, currentRole) {
        val incItems = if (currentRole == UserRole.MEMBER) {
            val uid = currentUser?.id
            val serverItems = serverContributions
                .filter { uid == null || it.memberId == uid }
                .map { c ->
                    LedgerEntryItem(
                        id = c.id,
                        type = "INCOME",
                        title = c.category,
                        category = c.category,
                        amount = c.amount.toDouble(),
                        currency = c.currency,
                        status = c.status,
                        date = System.currentTimeMillis(),
                        reference = c.referenceNumber ?: "CON-${c.id}",
                        description = "",
                        paymentMethod = "Contribution",
                        creatorId = c.memberId
                    )
                }
            val serverRefs = serverItems.map { it.reference.trim().uppercase() }.toSet()
            val localItems = incomeList
                .filter { local ->
                    (uid == null || local.createdBy == uid) &&
                        (local.referenceNumber.isNullOrBlank() || local.referenceNumber.trim().uppercase() !in serverRefs)
                }
                .map { inc ->
                    LedgerEntryItem(
                        id = inc.id,
                        type = "INCOME",
                        title = inc.source,
                        category = inc.category ?: "Income",
                        amount = inc.amount.toDouble(),
                        currency = inc.originalCurrency ?: "ETB",
                        status = inc.status,
                        date = inc.date,
                        reference = inc.referenceNumber ?: "INC-${inc.id}",
                        description = inc.description ?: "",
                        paymentMethod = inc.paymentMethod ?: "Cash",
                        creatorId = inc.createdBy
                    )
                }
            localItems + serverItems
        } else {
            incomeList
                .filter {
                    (currentRole != UserRole.CASHIER && currentRole != UserRole.MEMBER) ||
                        currentUser?.id == null ||
                        it.createdBy == currentUser?.id
                }
                .map { inc ->
                    LedgerEntryItem(
                        id = inc.id,
                        type = "INCOME",
                        title = inc.source,
                        category = inc.category ?: "Income",
                        amount = inc.amount.toDouble(),
                        currency = inc.originalCurrency ?: "ETB",
                        status = inc.status,
                        date = inc.date,
                        reference = inc.referenceNumber ?: "INC-${inc.id}",
                        description = inc.description ?: "",
                        paymentMethod = inc.paymentMethod ?: "Cash",
                        creatorId = inc.createdBy
                    )
                }
        }
        val expItems = if (currentRole == UserRole.MEMBER) {
            emptyList()
        } else {
            expenseList
                .filter { currentRole != UserRole.CASHIER || currentUser?.id == null || it.requestedBy == currentUser?.id }
                .map { exp ->
                    LedgerEntryItem(
                        id = exp.id,
                        type = "EXPENSE",
                        title = exp.recipient ?: exp.category,
                        category = exp.category,
                        amount = exp.amount.toDouble(),
                        currency = "ETB",
                        status = exp.status,
                        date = exp.date,
                        reference = exp.referenceNumber ?: "EXP-${exp.id}",
                        description = exp.description ?: "",
                        paymentMethod = exp.paymentMethod ?: "Cash",
                        creatorId = exp.requestedBy
                    )
                }
        }
        (incItems + expItems).sortedByDescending { it.date }
    }

    val filteredItems = remember(combinedItems, searchQuery, selectedFilter) {
        combinedItems.filter { item ->
            val matchesQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.category.contains(searchQuery, ignoreCase = true) ||
                item.reference.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "INCOME" -> item.type == "INCOME"
                "EXPENSE" -> item.type == "EXPENSE"
                "DONATION" -> item.category.contains("Donation", ignoreCase = true) || item.category.contains("Tithe", ignoreCase = true)
                "PENDING" -> item.status.equals("PENDING", true) || item.status.equals("SUBMITTED", true) || item.status.equals("DRAFT", true)
                "APPROVED" -> item.status.equals("APPROVED", true)
                "REJECTED" -> item.status.equals("REJECTED", true)
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val groupedTransactions = remember(filteredItems) {
        filteredItems.groupBy {
            SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(Date(it.date))
        }
    }

    selectedDetail?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedDetail = null },
            title = { Text(item.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionStatusChip(item.status)
                    Text("Reference: ${item.reference}", fontSize = 13.sp, color = TextPrimary)
                    Text("Type: ${item.type} (${item.category})", fontSize = 13.sp, color = TextPrimary)
                    Text("Amount: ${item.currency} ${String.format(Locale.getDefault(), "%,.2f", item.amount)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OrthodoxBlue)
                    Text("Method: ${item.paymentMethod}", fontSize = 13.sp, color = TextSecondary)
                    Text("Organization: ${currentUser?.organizationName ?: "Assigned Parish"}", fontSize = 13.sp, color = TextSecondary)
                    if (item.description.isNotBlank()) {
                        Text("Notes: ${item.description}", fontSize = 12.sp, color = TextSecondary)
                    }
                    Text(
                        if (item.status.equals("APPROVED", true)) "Final Official Receipt Available" else "Provisional / Pending Receipt",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (item.status.equals("APPROVED", true)) SuccessGreen else WarningOrange
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val route = Screen.Receipt.createRoute(item.type, item.id)
                    selectedDetail = null
                    onNavigate(route)
                }) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View Receipt")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedDetail = null }) { Text("Close") }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (currentRole == UserRole.CASHIER || currentRole == UserRole.MEMBER) strings.paymentHistory else strings.ledger, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
                        Text(strings.transactionsAndReceipts, fontWeight = FontWeight.Bold, color = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = OrthodoxBlue,
                    titleContentColor = PureLinen,
                    navigationIconContentColor = PureLinen
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(BackgroundLight)
        ) {
            Surface(color = OrthodoxBlue, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search by reference, title, or category...", color = PureLinen.copy(alpha = 0.6f)) },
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
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "All",
                            "INCOME" to "Income",
                            "EXPENSE" to "Expenses",
                            "DONATION" to "Donations",
                            "PENDING" to "Pending",
                            "APPROVED" to "Approved",
                            "REJECTED" to "Rejected"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedFilter == key,
                                onClick = { selectedFilter = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        title = "No Transactions Found",
                        subtitle = "No records match the current filter or search query.",
                        icon = Icons.AutoMirrored.Filled.ReceiptLong
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    groupedTransactions.forEach { (dateStr, transList) ->
                        item {
                            Text(
                                text = dateStr,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                fontSize = 12.sp,
                                color = TextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(transList, key = { "${it.type}_${it.id}" }) { item ->
                            val isIncome = item.type == "INCOME"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceWhite)
                                    .clickable { selectedDetail = item }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextPrimary)
                                    Text("${item.category} • ${item.reference}", fontSize = 12.sp, color = TextSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${if (isIncome) "+" else "-"} ${item.currency} ${String.format(Locale.getDefault(), "%,.2f", item.amount)}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (isIncome) SuccessGreen else ErrorRed,
                                        fontSize = 14.sp
                                    )
                                    TransactionStatusChip(item.status)
                                }
                            }
                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.2f), modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }
        }
    }
}
