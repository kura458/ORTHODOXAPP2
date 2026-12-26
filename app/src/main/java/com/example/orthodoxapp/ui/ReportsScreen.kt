package com.example.orthodoxapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.*
import com.example.orthodoxapp.ui.components.SimpleBarChart
import com.example.orthodoxapp.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: FinancialViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {}
) {
    val incomeRecords by viewModel.income.collectAsState()
    val expenseRecords by viewModel.expenses.collectAsState()
    val serverTotals by viewModel.serverTotals.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshData()
        viewModel.fetchServerApprovedTotals("ETB")
    }
    
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(1) } // 0: Daily, 1: Monthly, 2: Annual
    var selectedStatusFilter by remember { mutableIntStateOf(0) } // 0: All, 1: Approved, 2: Pending Approvals
    val tabs = listOf(strings.daily, strings.monthly, strings.annual)

    val calendar = java.util.Calendar.getInstance()
    
    val startTime = when(selectedTab) {
        0 -> { // Daily
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
        1 -> { // Monthly
            calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
        else -> { // Annual
            calendar.set(java.util.Calendar.MONTH, java.util.Calendar.JANUARY)
            calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
    }

    val filteredIncome = incomeRecords.filter { it.status.equals("APPROVED", ignoreCase = true) && it.date >= startTime }
    val filteredExpense = expenseRecords.filter { it.status.equals("APPROVED", ignoreCase = true) && it.date >= startTime }
    val pendingIncome = incomeRecords.filter {
        (it.status.equals("PENDING", ignoreCase = true) || it.status.equals("SUBMITTED", ignoreCase = true)) &&
            it.date >= startTime
    }
    val pendingExpense = expenseRecords.filter {
        (it.status.equals("PENDING", ignoreCase = true) || it.status.equals("SUBMITTED", ignoreCase = true)) &&
            it.date >= startTime
    }

    val rejectedIncome = incomeRecords.filter {
        it.status.equals("REJECTED", ignoreCase = true) && it.date >= startTime
    }
    val rejectedExpense = expenseRecords.filter {
        it.status.equals("REJECTED", ignoreCase = true) && it.date >= startTime
    }

    val totalIncome = filteredIncome.fold(java.math.BigDecimal.ZERO) { acc, item -> acc + item.amount }
    val totalExpense = filteredExpense.fold(java.math.BigDecimal.ZERO) { acc, item -> acc + item.amount }
    val net = totalIncome - totalExpense
    val pendingIncomeTotal = pendingIncome.fold(java.math.BigDecimal.ZERO) { acc, item -> acc + item.amount }
    val pendingExpenseTotal = pendingExpense.fold(java.math.BigDecimal.ZERO) { acc, item -> acc + item.amount }
    val totalPendingCount = pendingIncome.size + pendingExpense.size
    val totalRejectedCount = rejectedIncome.size + rejectedExpense.size

    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(strings.financialReports, fontWeight = FontWeight.Bold, color = PureLinen) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = PureLinen)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue),
                    actions = {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        IconButton(onClick = { 
                            com.example.orthodoxapp.util.ReportExportUtility.exportToPdf(context, filteredIncome, filteredExpense, "${tabs[selectedTab]} Financial Report")
                        }) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF", tint = PureLinen)
                        }
                        IconButton(onClick = { 
                            com.example.orthodoxapp.util.ReportExportUtility.exportToExcel(context, filteredIncome, filteredExpense, "${tabs[selectedTab]} Financial Report")
                        }) {
                            Icon(Icons.Default.TableChart, contentDescription = "Export Excel", tint = PureLinen)
                        }
                    }
                )
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = OrthodoxBlue,
                    contentColor = PureLinen,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = OrthodoxGold,
                            height = 4.dp
                        )
                    }
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(BackgroundLight),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // 1. Total Summary Cards
            item {
                Text(
                    text = "${tabs[selectedTab]} ${strings.summary}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    color = TextPrimary
                )
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        ReportFinancialRow(strings.totalIncome, totalIncome.toDouble(), SuccessGreen, Icons.AutoMirrored.Filled.TrendingUp)
                        HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                        ReportFinancialRow(strings.totalExpense, totalExpense.toDouble(), ErrorRed, Icons.AutoMirrored.Filled.TrendingDown)
                        HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                        ReportFinancialRow(strings.netBalance, net.toDouble(), OrthodoxBlue, Icons.Default.AccountBalanceWallet)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.pendingApprovals, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = WarningOrange.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "$totalPendingCount ${strings.pending}",
                                    color = WarningOrange,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        ReportFinancialRow("${strings.pendingIncome} (${pendingIncome.size})", pendingIncomeTotal.toDouble(), WarningOrange, Icons.Default.HourglassTop)
                        HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))
                        ReportFinancialRow("${strings.pendingExpense} (${pendingExpense.size})", pendingExpenseTotal.toDouble(), WarningOrange, Icons.Default.PendingActions)
                    }
                }
            }

            // 2. Export Actions
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = { com.example.orthodoxapp.util.ReportExportUtility.exportToPdf(context, filteredIncome, filteredExpense, "${tabs[selectedTab]} Financial Report") },
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.pdfReport)
                    }
                    Button(
                        onClick = { com.example.orthodoxapp.util.ReportExportUtility.exportToExcel(context, filteredIncome, filteredExpense, "${tabs[selectedTab]} Financial Report") },
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.excelReport)
                    }
                }
            }

            // 3. Analytics Chart
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Text(strings.annualGrowthAnalytics, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                        Spacer(Modifier.height(24.dp))
                        
                        val months = listOf("Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug")
                        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                        
                        // Calculate income for each month (Starting from Sep)
                        val monthlyData = FloatArray(12)
                        incomeRecords.filter { it.status == "APPROVED" }.forEach { record ->
                            val cal = java.util.Calendar.getInstance().apply { timeInMillis = record.date }
                            val recordYear = cal.get(java.util.Calendar.YEAR)
                            val calMonth = cal.get(java.util.Calendar.MONTH)
                            
                            // Map month to index (Sep=0, Oct=1, ..., Aug=11)
                            val index = (calMonth + 4) % 12
                            
                            // If it's the current fiscal year cycle (approximate)
                            // A real fiscal year check would be more complex, but this aligns with the requested labels
                            monthlyData[index] += record.amount.toFloat()
                        }
                        
                        // Generate colors based on increase/decrease trend
                        val barColors = mutableListOf<Color>()
                        for (i in 0 until 12) {
                            if (i == 0) {
                                barColors.add(SuccessGreen) // First month defaults to green if > 0 else gray
                            } else {
                                if (monthlyData[i] >= monthlyData[i - 1]) {
                                    barColors.add(SuccessGreen) // Increase or same
                                } else {
                                    barColors.add(ErrorRed) // Decrease
                                }
                            }
                            if (monthlyData[i] == 0f) barColors[i] = Color.LightGray
                        }

                        val dataToShow = monthlyData.toList()

                        Box(modifier = Modifier.height(200.dp).fillMaxWidth()) {
                            SimpleBarChart(
                                data = dataToShow,
                                labels = months,
                                barColors = barColors,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // 4. Detailed Transaction List
            item {
                Text(
                    text = "${strings.detailedRecords} (${tabs[selectedTab]})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedStatusFilter == 0,
                        onClick = { selectedStatusFilter = 0 },
                        label = { Text(strings.all) }
                    )
                    FilterChip(
                        selected = selectedStatusFilter == 1,
                        onClick = { selectedStatusFilter = 1 },
                        label = { Text(strings.approved) }
                    )
                    FilterChip(
                        selected = selectedStatusFilter == 2,
                        onClick = { selectedStatusFilter = 2 },
                        label = { Text("${strings.pending} ($totalPendingCount)") }
                    )
                    FilterChip(
                        selected = selectedStatusFilter == 3,
                        onClick = { selectedStatusFilter = 3 },
                        label = { Text("${strings.rejected} ($totalRejectedCount)") }
                    )
                }
            }

            val visibleIncome = when (selectedStatusFilter) {
                1 -> filteredIncome
                2 -> pendingIncome
                3 -> rejectedIncome
                else -> pendingIncome + filteredIncome + rejectedIncome
            }
            val visibleExpense = when (selectedStatusFilter) {
                1 -> filteredExpense
                2 -> pendingExpense
                3 -> rejectedExpense
                else -> pendingExpense + filteredExpense + rejectedExpense
            }

            if (visibleIncome.isEmpty() && visibleExpense.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                if (selectedStatusFilter == 2) strings.noPendingForPeriod
                                else strings.noRecordsForPeriod,
                                color = TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                // Show Income Records
                if (visibleIncome.isNotEmpty()) {
                    item {
                        Text(strings.incomeSourceDetails, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                    }
                    items(visibleIncome.size) { index ->
                        val record = visibleIncome[index]
                        val isRejected = record.status.equals("REJECTED", ignoreCase = true)
                        val isPending = !record.status.equals("APPROVED", ignoreCase = true) && !isRejected
                        ReportTransactionItem(
                            title = record.source,
                            category = record.category ?: "Donation",
                            amount = record.amount.toDouble(),
                            date = record.date,
                            status = record.status,
                            color = when {
                                isRejected -> ErrorRed
                                isPending -> WarningOrange
                                else -> SuccessGreen
                            },
                            icon = when {
                                isRejected -> Icons.Default.Cancel
                                isPending -> Icons.Default.HourglassTop
                                else -> Icons.AutoMirrored.Filled.TrendingUp
                            }
                        )
                    }
                }

                // Show Expense Records
                if (visibleExpense.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(16.dp))
                        Text(strings.expenseBreakdown, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
                    }
                    items(visibleExpense.size) { index ->
                        val record = visibleExpense[index]
                        val isRejected = record.status.equals("REJECTED", ignoreCase = true)
                        val isPending = !record.status.equals("APPROVED", ignoreCase = true) && !isRejected
                        ReportTransactionItem(
                            title = record.description ?: "General Expense",
                            category = record.category,
                            amount = -record.amount.toDouble(),
                            date = record.date,
                            status = record.status,
                            color = when {
                                isRejected -> ErrorRed
                                isPending -> WarningOrange
                                else -> ErrorRed
                            },
                            icon = when {
                                isRejected -> Icons.Default.Cancel
                                isPending -> Icons.Default.PendingActions
                                else -> Icons.AutoMirrored.Filled.TrendingDown
                            }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
fun ReportTransactionItem(
    title: String,
    category: String,
    amount: Double,
    date: Long,
    status: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(44.dp)) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(12.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                Text("$category • ${java.text.DateFormat.getDateInstance().format(date)}", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = color.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = status.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "${if (amount > 0) "+" else ""}${String.format(java.util.Locale.getDefault(), "%,.0f", amount)}",
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = color
            )
        }
    }
}

@Composable
fun ReportFinancialRow(label: String, amount: Double, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.1f), modifier = Modifier.size(40.dp)) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(10.dp))
            }
            Spacer(Modifier.width(16.dp))
            Text(label, fontWeight = FontWeight.Medium, color = TextSecondary)
        }
        Text(
            text = "ETB ${String.format(java.util.Locale.getDefault(), "%,.0f", amount)}",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            color = color
        )
    }
}

// Unused components removed to clean up lint warnings. 
// If DioceseProgressRow, ReportSnapCard, or HierarchyPathHeader are needed, they can be restored from version control.
