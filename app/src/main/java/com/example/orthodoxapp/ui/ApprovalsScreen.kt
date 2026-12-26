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

private enum class ApprovalRecordKind { INCOME, EXPENSE, CONTRIBUTION }

private data class PendingApprovalAction(
    val id: Long,
    val title: String,
    val kind: ApprovalRecordKind,
    val isApprove: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalsScreen(viewModel: FinancialViewModel, onBack: () -> Unit, @Suppress("UNUSED_PARAMETER") onNavigate: (String) -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val incomeList by viewModel.income.collectAsState(initial = emptyList())
    val expenseList by viewModel.expenses.collectAsState(initial = emptyList())
    val contributionList by viewModel.memberContributions.collectAsState(initial = emptyList())
    val currentRole by viewModel.currentRole.collectAsState()
    val currentUserId = viewModel.currentUser.collectAsState().value?.id
    val canApprove = remember(currentRole) { canApproveInApprovalsUi(currentRole) }
    val canReject = remember(currentRole) { canRejectInApprovalsUi(currentRole) }
    val canVerify = remember(currentRole) { canVerifyInApprovalsUi(currentRole) }

    val pendingIncome = incomeList.filter { it.status.equals("SUBMITTED", true) || it.status.equals("PENDING", true) || it.status.equals("VERIFIED", true) }
    val pendingExpenses = expenseList.filter { it.status.equals("SUBMITTED", true) || it.status.equals("PENDING", true) || it.status.equals("VERIFIED", true) }
    val pendingContributions = contributionList.filter { it.status.equals("SUBMITTED", true) || it.status.equals("PENDING", true) || it.status.equals("VERIFIED", true) }
    val approvedIncome = incomeList.filter { it.status.equals("APPROVED", true) }
    val approvedExpenses = expenseList.filter { it.status.equals("APPROVED", true) }
    val approvedContributions = contributionList.filter { it.status.equals("APPROVED", true) }
    val totalApprovedCount = approvedIncome.size + approvedExpenses.size + approvedContributions.size
    val actionState by viewModel.actionState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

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
                        when (action.kind) {
                            ApprovalRecordKind.INCOME ->
                                if (action.isApprove) viewModel.approveIncome(action.id) else viewModel.rejectIncome(action.id, rejectReason.trim())
                            ApprovalRecordKind.EXPENSE ->
                                if (action.isApprove) viewModel.approveExpense(action.id) else viewModel.rejectExpense(action.id, rejectReason.trim())
                            ApprovalRecordKind.CONTRIBUTION ->
                                if (action.isApprove) viewModel.approveContribution(action.id) else viewModel.rejectContribution(action.id, rejectReason.trim())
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
                        Text(strings.financialApprovals, fontWeight = FontWeight.Bold, color = PureLinen)
                        Text(strings.verifyAndAuthorize, style = MaterialTheme.typography.labelSmall, color = OrthodoxGold)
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

        LaunchedEffect(actionState) {
            when (val s = actionState) {
                is ActionState.Success -> {
                    snackbarHostState.showSnackbar("Transaction status updated.")
                    viewModel.resetActionState()
                }
                is ActionState.Error -> {
                    snackbarHostState.showSnackbar(s.message)
                    viewModel.resetActionState()
                }
                else -> {}
            }
        }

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
                    text = { Text("${strings.income} (${pendingIncome.size})", fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("${strings.expenses} (${pendingExpenses.size})", fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("${strings.give} (${pendingContributions.size})", fontWeight = FontWeight.Bold) }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("${strings.approved} ($totalApprovedCount)", fontWeight = FontWeight.Bold) }
                )
            }

            when (selectedTab) {
                0 -> PendingIncomeList(
                    items = pendingIncome,
                    currentUserId = currentUserId,
                    canVerify = canVerify,
                    canApprove = canApprove,
                    canReject = canReject,
                    onVerify = { inc -> viewModel.verifyIncome(inc.id) },
                    onApprove = { inc -> pendingDialog = PendingApprovalAction(inc.id, inc.source, ApprovalRecordKind.INCOME, isApprove = true) },
                    onReject = { inc -> pendingDialog = PendingApprovalAction(inc.id, inc.source, ApprovalRecordKind.INCOME, isApprove = false) },
                    onSuggestCorrection = { inc -> correctionTarget = inc.source }
                )
                1 -> PendingExpenseList(
                    items = pendingExpenses,
                    currentUserId = currentUserId,
                    canVerify = canVerify,
                    canApprove = canApprove,
                    canReject = canReject,
                    onVerify = { exp -> viewModel.verifyExpense(exp.id) },
                    onApprove = { exp -> pendingDialog = PendingApprovalAction(exp.id, exp.recipient ?: exp.category, ApprovalRecordKind.EXPENSE, isApprove = true) },
                    onReject = { exp -> pendingDialog = PendingApprovalAction(exp.id, exp.recipient ?: exp.category, ApprovalRecordKind.EXPENSE, isApprove = false) },
                    onSuggestCorrection = { exp -> correctionTarget = exp.recipient ?: exp.category }
                )
                2 -> PendingContributionList(
                    items = pendingContributions,
                    currentUserId = currentUserId,
                    canVerify = canVerify,
                    canApprove = canApprove,
                    canReject = canReject,
                    onVerify = { c -> viewModel.verifyContribution(c.id) },
                    onApprove = { c -> pendingDialog = PendingApprovalAction(c.id, "${c.category} (${c.referenceNumber ?: "#${c.id}"})", ApprovalRecordKind.CONTRIBUTION, isApprove = true) },
                    onReject = { c -> pendingDialog = PendingApprovalAction(c.id, "${c.category} (${c.referenceNumber ?: "#${c.id}"})", ApprovalRecordKind.CONTRIBUTION, isApprove = false) },
                    onSuggestCorrection = { c -> correctionTarget = "${c.category} #${c.id}" }
                )
                else -> ApprovedTransactionsList(
                    incomes = approvedIncome,
                    expenses = approvedExpenses,
                    contributions = approvedContributions
                )
            }
        }
    }
}

@Composable
fun PendingIncomeList(
    items: List<Income>,
    currentUserId: Long?,
    canVerify: Boolean,
    canApprove: Boolean,
    canReject: Boolean,
    onVerify: (Income) -> Unit,
    onApprove: (Income) -> Unit,
    onReject: (Income) -> Unit,
    onSuggestCorrection: (Income) -> Unit = {}
) {
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    if (items.isEmpty()) {
        EmptyState(strings.noPendingIncome)
    } else {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { income ->
                val isOwn = currentUserId != null && income.createdBy == currentUserId
                val isUnverified = income.status.equals("SUBMITTED", true) || income.status.equals("PENDING", true)
                ApprovalCard(
                    title = income.source,
                    amount = EthiopianDateUtils.formatCurrency(income.amount, income.originalCurrency ?: "ETB"),
                    category = income.category ?: "Tithe",
                    status = income.status,
                    date = EthiopianDateUtils.formatEthiopianDate(income.date),
                    canVerify = canVerify && isUnverified && !isOwn,
                    canApprove = canApprove && !isOwn,
                    canReject = canReject && !isOwn,
                    onVerify = { onVerify(income) },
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
    canVerify: Boolean,
    canApprove: Boolean,
    canReject: Boolean,
    onVerify: (Expense) -> Unit,
    onApprove: (Expense) -> Unit,
    onReject: (Expense) -> Unit,
    onSuggestCorrection: (Expense) -> Unit = {}
) {
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    if (items.isEmpty()) {
        EmptyState(strings.noPendingExpenses)
    } else {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { expense ->
                val isOwn = currentUserId != null && expense.requestedBy == currentUserId
                val isUnverified = expense.status.equals("SUBMITTED", true) || expense.status.equals("PENDING", true)
                ApprovalCard(
                    title = expense.recipient ?: "Parish Expense",
                    amount = EthiopianDateUtils.formatCurrency(expense.amount),
                    category = expense.category,
                    status = expense.status,
                    date = EthiopianDateUtils.formatEthiopianDate(expense.date),
                    canVerify = canVerify && isUnverified && !isOwn,
                    canApprove = canApprove && !isOwn,
                    canReject = canReject && !isOwn,
                    onVerify = { onVerify(expense) },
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
fun PendingContributionList(
    items: List<com.example.orthodoxapp.data.network.MemberContributionDto>,
    currentUserId: Long?,
    canVerify: Boolean,
    canApprove: Boolean,
    canReject: Boolean,
    onVerify: (com.example.orthodoxapp.data.network.MemberContributionDto) -> Unit,
    onApprove: (com.example.orthodoxapp.data.network.MemberContributionDto) -> Unit,
    onReject: (com.example.orthodoxapp.data.network.MemberContributionDto) -> Unit,
    onSuggestCorrection: (com.example.orthodoxapp.data.network.MemberContributionDto) -> Unit = {}
) {
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    if (items.isEmpty()) {
        EmptyState(strings.noPendingIncome)
    } else {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { contribution ->
                val isOwn = currentUserId != null && contribution.memberId == currentUserId
                val isUnverified = contribution.status.equals("SUBMITTED", true) || contribution.status.equals("PENDING", true)
                ApprovalCard(
                    title = contribution.referenceNumber?.let { "${contribution.category} ($it)" } ?: contribution.category,
                    amount = EthiopianDateUtils.formatCurrency(contribution.amount, contribution.currency),
                    category = contribution.category,
                    status = contribution.status,
                    date = contribution.date.take(10),
                    canVerify = canVerify && isUnverified && !isOwn,
                    canApprove = canApprove && !isOwn,
                    canReject = canReject && !isOwn,
                    onVerify = { onVerify(contribution) },
                    onApprove = { onApprove(contribution) },
                    onReject = { onReject(contribution) },
                    onSuggestCorrection = { onSuggestCorrection(contribution) },
                    color = OrthodoxGold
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
    canVerify: Boolean = false,
    canApprove: Boolean,
    canReject: Boolean,
    onVerify: () -> Unit = {},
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
            if (canVerify || canApprove || canReject) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canVerify) {
                        OutlinedButton(
                            onClick = onVerify,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SuccessGreen)
                        ) {
                            Text("Verify")
                        }
                    }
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
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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

@Composable
fun ApprovedTransactionsList(
    incomes: List<Income>,
    expenses: List<Expense>,
    contributions: List<com.example.orthodoxapp.data.network.MemberContributionDto>
) {
    val rows = remember(incomes, expenses, contributions) {
        buildList {
            incomes.forEach { inc ->
                add(Triple("INCOME • ${inc.source}", "ETB ${String.format(java.util.Locale.getDefault(), "%,.2f", inc.amount)}", inc.date))
            }
            expenses.forEach { exp ->
                add(Triple("EXPENSE • ${exp.recipient ?: exp.category}", "ETB ${String.format(java.util.Locale.getDefault(), "%,.2f", exp.amount)}", exp.date))
            }
            contributions.forEach { c ->
                add(Triple("GIFT • ${c.category}", "ETB ${String.format(java.util.Locale.getDefault(), "%,.2f", c.amount)}", System.currentTimeMillis()))
            }
        }.sortedByDescending { it.third }
    }
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No approved transactions yet.", color = TextSecondary)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(rows) { (title, amountText, date) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                            Text(EthiopianDateUtils.formatEthiopianDate(date), fontSize = 11.sp, color = TextSecondary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            TransactionStatusChip("APPROVED")
                            Spacer(Modifier.height(4.dp))
                            Text(amountText, fontWeight = FontWeight.Black, color = SuccessGreen, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

internal fun canVerifyInApprovalsUi(role: UserRole): Boolean {
    val perms = com.example.orthodoxapp.security.SecurityManager.getPermissions()
    if (perms.isNotEmpty()) {
        return com.example.orthodoxapp.security.SecurityManager.hasPermission(
            com.example.orthodoxapp.utils.AppPermissions.VERIFY_TRANSACTIONS
        )
    }
    return role == UserRole.CONTROLLER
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
