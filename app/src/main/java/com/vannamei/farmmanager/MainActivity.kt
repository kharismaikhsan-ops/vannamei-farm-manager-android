package com.vannamei.farmmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DeepGreen = Color(0xFF145A45)
private val SoftGreen = Color(0xFFE8F3EE)
private val Ink = Color(0xFF172B25)
private val Muted = Color(0xFF718078)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FarmManagerApp() }
    }
}

@Composable
private fun FarmManagerApp() {
    var selectedTab by remember { mutableStateOf("Beranda") }
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = DeepGreen,
            secondary = Color(0xFF72A88C),
            background = Color(0xFFF6F8F6),
            surface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Color(0xFFF6F8F6),
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    val tabs = listOf(
                        "Beranda" to Icons.Default.Home,
                        "Kolam" to Icons.Default.Water,
                        "Catatan" to Icons.Default.EditNote,
                        "Laporan" to Icons.Default.BarChart
                    )
                    tabs.forEach { (label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == label,
                            onClick = { selectedTab = label },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selectedTab) {
                "Beranda" -> Dashboard(Modifier.padding(padding))
                else -> PlaceholderPage(selectedTab, Modifier.padding(padding))
            }
        }
    }
}

@Composable
private fun Dashboard(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VANNAMEI FARM MANAGER", color = DeepGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Dashboard", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("Ringkasan kegiatan budidaya", color = Muted, fontSize = 13.sp)
                }
                Surface(shape = RoundedCornerShape(16.dp), color = SoftGreen) {
                    Icon(Icons.Default.Grass, null, tint = DeepGreen, modifier = Modifier.padding(13.dp).size(27.dp))
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = DeepGreen) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SIKLUS BUDIDAYA AKTIF", color = Color(0xFFC8E3D5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Belum ada siklus", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Tambahkan kolam dan mulai siklus pertama Anda.", color = Color(0xFFE1EEE7), fontSize = 13.sp)
                    Button(
                        onClick = { },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DeepGreen)
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah kolam")
                    }
                }
            }
        }
        item {
            Text("Ringkasan", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryTile("Total kolam", "0", Icons.Default.Water, Modifier.weight(1f))
                SummaryTile("Siklus aktif", "0", Icons.Default.Autorenew, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryTile("Pakan hari ini", "0 kg", Icons.Default.Restaurant, Modifier.weight(1f))
                SummaryTile("Biaya berjalan", "Rp0", Icons.Default.Payments, Modifier.weight(1f))
            }
        }
        item {
            Text("Aktivitas terbaru", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EventNote, null, tint = DeepGreen)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Belum ada aktivitas", color = Ink, fontWeight = FontWeight.SemiBold)
                        Text("Catatan pakan dan biaya akan tampil di sini.", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTile(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = Color.White, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, null, tint = DeepGreen, modifier = Modifier.size(21.dp))
            Text(value, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PlaceholderPage(title: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Construction, null, tint = DeepGreen, modifier = Modifier.size(42.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("Modul ini sedang disiapkan.", color = Muted)
    }
}
