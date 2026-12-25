package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.ui.components.TransactionStatusChip
import com.example.orthodoxapp.ui.theme.*
import com.example.orthodoxapp.util.EthiopianDateUtils

private data class PendingApprovalAction(
    val id: Long,
    val title: String,
    val isIncome: Boolean,
    val isApprove: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalsScreen(viewModel: FinancialViewModel, onBack: () -> Unit, @Suppress("UNUSED_PARAMETER") onNavigate: (String) -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val incomeList by viewModel.income.collectAsState(initial = emptyList())
    val expenseList by viewModel.expenses.collectAsState(initial = emptyList())
    val currentRole by viewModel.currentRole.collectAsState()
    val currentUserId = viewModel.currentUser.collectAsState().value?.id
    val canApprove = remember(currentRole) { canApproveInApprovalsUi(currentRole) }
    val canReject = remember(currentRole) { canRejectInApprovalsUi(currentRole) }

    val pendingIncome = incomeList.filter { it.status.equals("SUBMITTED", true) || it.status.equals("PENDING", true) }
    val pendingExpenses = expenseList.filter { it.status.equals("SUBMITTED", true) || it.status.equals("PENDING", true) }

    var pendingDialog by remember { mutableStateOf<PendingApprovalAction?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var rejectReasonError by remember { mutableStateOf(false) }
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current

    pendingDialog?.let { action ->
        AlertDialog(
            onDismissRequest = {
                pendingDialog = null
                rejectReason = ""
                rejectReasonError = false
            },
            title = {
                Text(
                    text = if (action.isApprove) strings.confirmApproval else strings.rejectTransaction,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (action.isApprove) {
                            "Approve \"${action.title}\"? Approved records become part of official church totals."
                        } else {
                            "Please provide a reason for rejecting \"${action.title}\":"
                        }
                    )
                    if (!action.isApprove) {
                        OutlinedTextField(
                            value = rejectReason,
                            onValueChange = {
                                rejectReason = it
                                rejectReasonError = false
                            },
                            label = { Text(strings.rejectionReason) },
                            isError = rejectReasonError,
                            supportingText = if (rejectReasonError) {
                                { Text("A rejection reason is required.") }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!action.isApprove && rejectReason.isBlank()) {
                            rejectReasonError = true
                            return@Button
                        }
                        if (action.isIncome) {
                            if (action.isApprove) viewModel.approveIncome(action.id) else viewModel.rejectIncome(action.id)
                        } else {
                            if (action.isApprove) viewModel.approveExpense(action.id) else viewModel.rejectExpense(action.id)
                        }
                        pendingDialog = null
                        rejectReason = ""
                        rejectReasonError = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (action.isApprove) OrthodoxBlue else ErrorRed
                    )
                ) {
                    Text(if (action.isApprove) strings.approve else strings.reject)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDialog = null
                    rejectReason = ""
                    rejectReasonError = false
                }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Financial Approvals", fontWeight = FontWeight.Bold, color = PureLinen)
                        Text("Verify and authorize submitted records", style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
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
        var correctionTarget by remember { mutableStateOf<String?>(null) }
        var correctionNote by remember { mutableStateOf("") }
        val snackbarHostState = remember { SnackbarHostState() }

        if (correctionTarget != null) {
            AlertDialog(
                onDismissRequest = { correctionTarget = null; correctionNote = "" },
                title = { Text("Suggest Correction") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Send a read-only audit correction note for \"${correctionTarget}\" to approvers:", fontSize = 13.sp, color = TextSecondary)
                        OutlinedTextField(
                            value = correctionNote,
                            onValueChange = { correctionNote = it },
                            label = { Text("Correction Suggestion") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.pushAnnouncement("Audit Correction: $correctionTarget", correctionNote.trim())
                            correctionTarget = null
                            correctionNote = ""
                        },
                        enabled = correctionNote.isNotBlank()
                    ) {
                        Text("Send Suggestion")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { correctionTarget = null; correctionNote = "" }) { Text("Cancel") }
                }
            )
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding).background(BackgroundLight)) {
            SnackbarHost(hostState = snackbarHostState)
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = OrthodoxBlue,
                contentColor = PureLinen,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = OrthodoxGold
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Income (${pendingIncome.size})", fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Expenses (${pendingExpenses.size})", fontWeight = FontWeight.Bold) }
                )
            }

            if (selectedTab == 0) {
                PendingIncomeList(
                    items = pendingIncome,
                    currentUserId = currentUserId,
                    canApprove = canApprove,
                    canReject = canReject,
                    onApprove = { inc -> pendingDialog = PendingApprovalAction(inc.id, inc.source, isIncome = true, isApprove = true) },
                    onReject = { inc -> pendingDialog = PendingApprovalAction(inc.id, inc.source, isIncome = true, isApprove = false) },
                    onSuggestCorrection = { inc -> correctionTarget = inc.source }
                )
            } else {
                PendingExpenseList(
                    items = pendingExpenses,
                    currentUserId = currentUserId,
                    canApprove = canApprove,
                    canReject = canReject,
                    onApprove = { exp -> pendingDialog = PendingApprovalAction(exp.id, exp.recipient ?: exp.category, isIncome = false, isApprove = true) },
                    onReject = { exp -> pendingDialog = PendingApprovalAction(exp.id, exp.recipient ?: exp.category, isIncome = false, isApprove = false) },
                    onSuggestCorrection = { exp -> correctionTarget = exp.recipient ?: exp.category }
                )
            }
        }
    }
}

@Composable
fun PendingIncomeList(
    items: List<Income>,
    currentUserId: Long?,
    canApprove: Boolean,
    canReject: Boolean,
    onApprove: (Income) -> Unit,
    onReject: (Income) -> Unit,
    onSuggestCorrection: (Income) -> Unit = {}
) {
    if (items.isEmpty()) {
        EmptyState("No submitted income records waiting for approval.")
    } else {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { income ->
                val isOwn = currentUserId != null && income.createdBy == currentUserId
                ApprovalCard(
                    title = income.source,
                    amount = EthiopianDateUtils.formatCurrency(income.amount, income.originalCurrency ?: "ETB"),
                    category = income.category ?: "Tithe",
                    status = income.status,
                    date = EthiopianDateUtils.formatEthiopianDate(income.date),
                    canApprove = canApprove && !isOwn,
                    canReject = canReject && !isOwn,
                    onApprove = { onApprove(income) },
                    onReject = { onReject(income) },
                    onSuggestCorrection = { onSuggestCorrection(income) },
                    color = SuccessGreen
                )
            }
        }
    }
}

@Composable
fun PendingExpenseList(
    items: List<Expense>,
    currentUserId: Long?,
    canApprove: Boolean,
    canReject: Boolean,
    onApprove: (Expense) -> Unit,
    onReject: (Expense) -> Unit,
    onSuggestCorrection: (Expense) -> Unit = {}
) {
    if (items.isEmpty()) {
        EmptyState("No submitted expense requests waiting for approval.")
    } else {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { expense ->
                val isOwn = currentUserId != null && expense.requestedBy == currentUserId
                ApprovalCard(
                    title = expense.recipient ?: "Parish Expense",
                    amount = EthiopianDateUtils.formatCurrency(expense.amount),
                    category = expense.category,
                    status = expense.status,
                    date = EthiopianDateUtils.formatEthiopianDate(expense.date),
                    canApprove = canApprove && !isOwn,
                    canReject = canReject && !isOwn,
                    onApprove = { onApprove(expense) },
                    onReject = { onReject(expense) },
                    onSuggestCorrection = { onSuggestCorrection(expense) },
                    color = ErrorRed
                )
            }
        }
    }
}

@Composable
fun ApprovalCard(
    title: String,
    amount: String,
    category: String,
    status: String,
    date: String,
    canApprove: Boolean,
    canReject: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onSuggestCorrection: () -> Unit = {},
    color: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(category, fontSize = 12.sp, color = TextSecondary)
                        TransactionStatusChip(status)
                    }
                }
                Text(amount, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = color)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Event, contentDescription = null, size = 14.dp, tint = TextSecondary)
                Spacer(Modifier.width(6.dp))
                Text(date, fontSize = 12.sp, color = TextSecondary)
            }
            Spacer(Modifier.height(16.dp))
            if (canApprove || canReject) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (canReject) {
                        OutlinedButton(
                            onClick = onReject,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
                        ) {
                            Text("Reject")
                        }
                    }
                    if (canApprove) {
                        Button(
                            onClick = onApprove,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue)
                        ) {
                            Text("Approve")
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Read-only audit view",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onSuggestCorrection,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Suggest Correction", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Inventory, contentDescription = null, modifier = Modifier.size(64.dp), tint = Color.LightGray)
            Spacer(Modifier.height(16.dp))
            Text(message, color = TextSecondary)
        }
    }
}

@Composable
private fun Icon(icon: androidx.compose.ui.graphics.vector.ImageVector, contentDescription: String?, size: androidx.compose.ui.unit.Dp, tint: Color) {
    androidx.compose.material3.Icon(icon, contentDescription, modifier = Modifier.size(size), tint = tint)
}

internal fun canApproveInApprovalsUi(role: UserRole): Boolean {
    val perms = com.example.orthodoxapp.security.SecurityManager.getPermissions()
    if (perms.isNotEmpty()) {
        return com.example.orthodoxapp.security.SecurityManager.hasPermission(
            com.example.orthodoxapp.utils.AppPermissions.APPROVE_TRANSACTIONS
        )
    }
    return com.example.orthodoxapp.security.SecurityManager.canPerform(
        role,
        com.example.orthodoxapp.security.SecurityManager.Action.APPROVE,
        com.example.orthodoxapp.security.SecurityManager.Resource.FINANCIALS
    )
}

internal fun canRejectInApprovalsUi(role: UserRole): Boolean {
    val perms = com.example.orthodoxapp.security.SecurityManager.getPermissions()
    if (perms.isNotEmpty()) {
        return com.example.orthodoxapp.security.SecurityManager.hasPermission(
            com.example.orthodoxapp.utils.AppPermissions.REJECT_TRANSACTIONS
        )
    }
    return com.example.orthodoxapp.security.SecurityManager.canPerform(
        role,
        com.example.orthodoxapp.security.SecurityManager.Action.APPROVE,
        com.example.orthodoxapp.security.SecurityManager.Resource.FINANCIALS
    )
}
