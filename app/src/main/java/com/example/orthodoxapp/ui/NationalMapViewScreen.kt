package com.example.orthodoxapp.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import com.example.orthodoxapp.data.model.Church
import com.example.orthodoxapp.ui.theme.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NationalMapViewScreen(viewModel: FinancialViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val churches by viewModel.allChurches.collectAsState()
    val incomes by viewModel.income.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    var selectedChurch by remember { mutableStateOf<Church?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showListView by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshData()
    }

    val filteredChurches = remember(churches, searchQuery) {
        if (searchQuery.isBlank()) churches
        else churches.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                (it.location?.contains(searchQuery, ignoreCase = true) == true)
        }
    }

    val totalApprovedIncome = remember(incomes) {
        incomes.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    }
    val totalApprovedExpense = remember(expenses) {
        expenses.filter { it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
    }
    val formatCompact = { amount: Double -> "ETB ${String.format(Locale.getDefault(), "%,.0f", amount)}" }

    val userLocation = LatLng(9.03, 38.74)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(userLocation, 6.5f)
    }

    LaunchedEffect(selectedChurch) {
        selectedChurch?.let { church ->
            val lat = church.latitude
            val lng = church.longitude
            if (lat != null && lng != null) {
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), 14f),
                    durationMs = 700
                )
            }
        }
    }

    fun getDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun openInGoogleMaps(church: Church) {
        val lat = church.latitude
        val lng = church.longitude
        val mapUri = if (lat != null && lng != null) {
            Uri.parse("https://www.google.com/maps/search/?api=1&query=$lat,$lng")
        } else {
            val q = Uri.encode("${church.name} ${church.location ?: "Ethiopia"}")
            Uri.parse("https://www.google.com/maps/search/?api=1&query=$q")
        }
        val mapIntent = Intent(Intent.ACTION_VIEW, mapUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            context.startActivity(mapIntent)
        } catch (_: Exception) {
            mapIntent.setPackage(null)
            try {
                context.startActivity(mapIntent)
            } catch (_: Exception) {
            }
        }
    }

    val filterOptions = listOf("All", "Nearest", "Map", "List (${filteredChurches.size})")
    var selectedFilter by remember { mutableStateOf("All") }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureLinen)
                    }
                },
                title = {
                    Column {
                        Text("National Churches (${filteredChurches.size})", fontWeight = FontWeight.Black, color = PureLinen, fontSize = 18.sp)
                        Text("Live Directory & Google Map", color = OrthodoxGold, fontSize = 11.sp)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshData() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PureLinen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrthodoxBlue)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (!showListView) {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(
                        isMyLocationEnabled = false,
                        mapType = MapType.NORMAL,
                        isTrafficEnabled = false
                    ),
                    uiSettings = MapUiSettings(
                        zoomControlsEnabled = true,
                        myLocationButtonEnabled = false,
                        compassEnabled = true,
                        mapToolbarEnabled = true
                    )
                ) {
                    filteredChurches.forEach { church ->
                        val lat = church.latitude
                        val lng = church.longitude
                        if (lat != null && lng != null) {
                            Marker(
                                state = MarkerState(position = LatLng(lat, lng)),
                                title = church.name,
                                snippet = church.location ?: "Local Church",
                                icon = if (selectedChurch?.id == church.id)
                                    BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                                else
                                    BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED),
                                onClick = {
                                    selectedChurch = church
                                    true
                                }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().background(BackgroundLight),
                    contentPadding = PaddingValues(top = 132.dp, start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filteredChurches.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                            ) {
                                Text("No churches found.", color = TextSecondary, modifier = Modifier.padding(20.dp))
                            }
                        }
                    } else {
                        items(filteredChurches, key = { it.id }) { church ->
                            val cIncome = incomes.filter { it.churchId == church.id && it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
                            val cExpense = expenses.filter { it.churchId == church.id && it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedChurch = church
                                        showListView = false
                                    },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                                border = BorderStroke(1.dp, OrthodoxBlue.copy(alpha = 0.12f))
                            ) {
                                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = CircleShape, color = OrthodoxBlue.copy(alpha = 0.1f), modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.Church, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.padding(10.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(church.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                                        Text(church.location ?: "Ethiopia", fontSize = 12.sp, color = TextSecondary)
                                        Text(
                                            "In: ${formatCompact(cIncome)} • Out: ${formatCompact(cExpense)}",
                                            fontSize = 11.sp,
                                            color = SuccessGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    IconButton(onClick = { openInGoogleMaps(church) }) {
                                        Icon(Icons.Default.Directions, contentDescription = "Open in Google Maps", tint = OrthodoxBlue)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // TOP OVERLAY: SEARCH, CHIPS & LIVE NATIONAL SUMMARY
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search church or location...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filterOptions) { filter ->
                        val isSelected = (filter == "Map" && !showListView && selectedFilter == "Map") ||
                            (filter.startsWith("List") && showListView) ||
                            (filter == selectedFilter && !showListView)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedFilter = filter
                                when {
                                    filter == "Map" || filter == "All" -> showListView = false
                                    filter.startsWith("List") -> showListView = true
                                    filter == "Nearest" -> {
                                        showListView = false
                                        val nearest = filteredChurches
                                            .filter { it.latitude != null && it.longitude != null }
                                            .minByOrNull { getDistance(userLocation.latitude, userLocation.longitude, it.latitude!!, it.longitude!!) }
                                        if (nearest != null) {
                                            selectedChurch = nearest
                                        }
                                    }
                                }
                            },
                            label = { Text(filter, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White,
                                selectedContainerColor = OrthodoxBlue,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                if (!showListView) {
                    Spacer(Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.width(230.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                        elevation = CardDefaults.cardElevation(4.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("National Summary", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = OrthodoxBlue)
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Income", fontSize = 11.sp, color = TextSecondary)
                                Text(formatCompact(totalApprovedIncome), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Expense", fontSize = 11.sp, color = TextSecondary)
                                Text(formatCompact(totalApprovedExpense), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
                            }
                        }
                    }
                }
            }

            // BOTTOM OVERLAY: SELECTED CHURCH OR QUICK CHURCH CAROUSEL
            if (!showListView) {
                if (selectedChurch != null) {
                    val church = selectedChurch!!
                    val cIncome = incomes.filter { it.churchId == church.id && it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
                    val cExpense = expenses.filter { it.churchId == church.id && it.status.equals("APPROVED", true) }.sumOf { it.amount.toDouble() }
                    Card(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(16.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(church.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
                                    Text(church.location ?: "Ethiopia", color = TextSecondary, fontSize = 12.sp)
                                }
                                IconButton(onClick = { selectedChurch = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("Approved Income", fontSize = 10.sp, color = TextSecondary)
                                    Text(formatCompact(cIncome), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Approved Expense", fontSize = 10.sp, color = TextSecondary)
                                    Text(formatCompact(cExpense), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { openInGoogleMaps(church) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = OrthodoxBlue),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open in Google Maps")
                            }
                        }
                    }
                } else if (filteredChurches.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredChurches, key = { it.id }) { church ->
                            Card(
                                modifier = Modifier
                                    .width(220.dp)
                                    .clickable { selectedChurch = church },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(4.dp)
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Church, contentDescription = null, tint = OrthodoxBlue, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(church.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(church.location ?: "Ethiopia", fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
