package com.example.orthodoxapp.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.local.AppDatabase
import com.example.orthodoxapp.sync.SyncWorker
import com.example.orthodoxapp.ui.components.OfflineStatusBanner
import com.example.orthodoxapp.ui.theme.OrthodoxBlue
import com.example.orthodoxapp.ui.theme.SuccessGreen
import com.example.orthodoxapp.ui.theme.WarningOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }
    val scope = rememberCoroutineScope()
    val allQueueItems by db.syncDao().getActiveAndFailedQueue().collectAsState(initial = emptyList())
    val pendingCount = allQueueItems.count { it.isSynced == 0 }
    val permanentFailedCount = allQueueItems.count { it.isSynced == 2 }
    val retryingCount = allQueueItems.count { it.isSynced == 0 && it.retryCount > 0 }
    val failedCount = permanentFailedCount + retryingCount
    val isOffline = remember(pendingCount, permanentFailedCount) { !isNetworkConnected(context) }

    var syncRequested by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "sync_rotation")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync_angle"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Offline Data Sync", fontWeight = FontWeight.Bold, color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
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
                .background(Color(0xFFF8F9FE))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OfflineStatusBanner(isOffline = isOffline, pendingCount = pendingCount)

            Spacer(modifier = Modifier.height(24.dp))

            val statusColor = when {
                syncRequested -> Color(0xFF2196F3)
                permanentFailedCount > 0 || retryingCount > 0 -> WarningOrange
                else -> SuccessGreen
            }

            Box(contentAlignment = Alignment.Center) {
                Surface(
                    modifier = Modifier.size(120.dp),
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Sync,
                            contentDescription = null,
                            modifier = Modifier
                                .size(60.dp)
                                .then(if (syncRequested) Modifier.rotate(rotation) else Modifier),
                            tint = statusColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = resolveSyncHeadline(syncRequested, pendingCount, permanentFailedCount, retryingCount),
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = statusColor
            )

            Text(
                text = when {
                    permanentFailedCount > 0 -> "Some items failed permanently and require review or manual retry."
                    pendingCount == 0 -> "All local drafts and financial records are synchronized with the server."
                    else -> "Pending items are safely stored on this device and will sync automatically when connected."
                },
                textAlign = TextAlign.Center,
                color = Color.Gray,
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.height(36.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SyncStatCard("Pending Queue", "$pendingCount item(s)", Icons.Default.Storage, Modifier.weight(1f))
                SyncStatCard("Perm. Failed / Retry", "$permanentFailedCount / $retryingCount", Icons.Default.WarningAmber, Modifier.weight(1f))
            }

            if (allQueueItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(allQueueItems, key = { it.id }) { item ->
                        val isPermFailed = item.isSynced == 2
                        val safeError = formatSafeSyncError(item.lastError)
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(1.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.entityType} #${item.entityId} • ${if (isPermFailed) "Permanent Failure" else "Pending"}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isPermFailed) WarningOrange else OrthodoxBlue
                                    )
                                    if (!safeError.isNullOrBlank()) {
                                        Text(
                                            text = safeError,
                                            fontSize = 11.sp,
                                            color = Color.Gray,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }
                                if (isPermFailed) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            db.syncDao().retryFailedItem(item.id)
                                            SyncWorker.enqueue(context)
                                        }
                                    }) {
                                        Text("Retry", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            Button(
                onClick = {
                    syncRequested = true
                    SyncWorker.enqueue(context)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    if (failedCount > 0) "Retry Failed & Sync Now" else "Sync Now",
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Background WorkManager Auto-Sync is ON",
                color = SuccessGreen,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

private fun isNetworkConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

internal fun resolveSyncHeadline(
    syncRequested: Boolean,
    pendingCount: Int,
    permanentFailedCount: Int,
    retryingCount: Int
): String = when {
    syncRequested -> "Sync Scheduled..."
    permanentFailedCount > 0 -> "$permanentFailedCount Permanent Failure(s) — Retry Needed"
    retryingCount > 0 -> "$retryingCount Item(s) Pending Retry"
    pendingCount > 0 -> "$pendingCount Item(s) Pending Sync"
    else -> "All Records Synced"
}

internal fun formatSafeSyncError(rawError: String?): String? {
    if (rawError.isNullOrBlank()) return null
    val lower = rawError.lowercase()
    return when {
        "401" in lower || "session expired" in lower || "unauthorized" in lower ->
            "Session expired. Sign in again and retry."
        "403" in lower || "forbidden" in lower ->
            "Access denied by server authorization policy."
        "409" in lower || "conflict" in lower ->
            "Record conflict detected; review before retrying."
        "400" in lower || "rejected" in lower || "validation" in lower ->
            "Server validation rejected this record."
        "500" in lower || "502" in lower || "503" in lower || "504" in lower ||
            "timeout" in lower || "unreachable" in lower || "network" in lower || "connection" in lower ->
            "Network or server unavailable; will retry when connected."
        else -> "Sync error; review record and retry."
    }
}

@Composable
fun SyncStatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(label, fontSize = 12.sp, color = Color.Gray)
            Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}
