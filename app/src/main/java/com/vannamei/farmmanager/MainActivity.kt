package com.vannamei.farmmanager

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.util.Base64
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.text.NumberFormat
import java.util.Locale

private val Green = Color(0xFF087F73)
private val DeepTeal = Color(0xFF075B55)
private val OceanBlue = Color(0xFF2878A8)
private val Aqua = Color(0xFF42B8A5)
private val Pale = Color(0xFFE3F5F1)
private val Ink = Color(0xFF18323A)
private val Muted = Color(0xFF71858A)
private val AppBackground = Color(0xFFF2F7F8)
private val SoftBlue = Color(0xFFE8F2FA)
private val SoftMint = Color(0xFFE5F5F0)
private val SoftAmber = Color(0xFFFFF3DE)
private val SoftViolet = Color(0xFFF0EDFA)
private val Rupiah = NumberFormat.getNumberInstance(Locale("id", "ID"))

data class Pond(val id: Long, val name: String, val area: Double, val location: String)
data class Cycle(val id: Long, val pondId: Long, val name: String, val start: String, val seed: Long, val target: Double, val status: String)
data class FarmLog(val id: Long, val cycleId: Long, val type: String, val date: String, val value: Double, val note: String)
private data class HarvestDetail(val mbw: Double?, val grade: String, val pricePerKg: Double?, val note: String)

private fun encodeHarvestNote(mbw: Double?, grade: String, price: Double?, note: String): String {
    val json = JSONObject().put("mbw", mbw ?: JSONObject.NULL).put("grade", grade).put("price", price ?: JSONObject.NULL).put("note", note)
    return "@PANEN1:" + Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
}

private fun decodeHarvestNote(raw: String): HarvestDetail? = runCatching {
    if (!raw.startsWith("@PANEN1:")) null else {
        val json = JSONObject(String(Base64.decode(raw.removePrefix("@PANEN1:"), Base64.DEFAULT), Charsets.UTF_8))
        HarvestDetail(if (json.isNull("mbw")) null else json.getDouble("mbw"), json.optString("grade"), if (json.isNull("price")) null else json.getDouble("price"), json.optString("note"))
    }
}.getOrNull()

private data class FeedStockPurchase(val totalCost: Double, val supplier: String)

private fun encodeFeedPurchaseNote(totalCost: Double, supplier: String): String {
    val json = JSONObject().put("totalCost", totalCost).put("supplier", supplier)
    return "@PAKAN1:" + Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
}

private fun decodeFeedPurchaseNote(raw: String): FeedStockPurchase? = runCatching {
    if (!raw.startsWith("@PAKAN1:")) null else {
        val json = JSONObject(String(Base64.decode(raw.removePrefix("@PAKAN1:"), Base64.DEFAULT), Charsets.UTF_8))
        FeedStockPurchase(json.optDouble("totalCost", 0.0), json.optString("supplier"))
    }
}.getOrNull()

private fun displayLogNote(log: FarmLog): String {
    decodeFeedPurchaseNote(log.note)?.let { purchase ->
        return "Pembelian pakan • Rp${Rupiah.format(purchase.totalCost)}" +
            (purchase.supplier.takeIf { it.isNotBlank() }?.let { " • $it" } ?: "")
    }
    val detail = decodeHarvestNote(log.note) ?: return log.note
    return listOfNotNull(
        detail.mbw?.let { "MBW ${"%.2f".format(it)} g" },
        detail.grade.takeIf { it.isNotBlank() }?.let { "Grade $it" },
        detail.pricePerKg?.let { "Harga Rp${Rupiah.format(it)}/kg" },
        detail.note.takeIf { it.isNotBlank() }
    ).joinToString(" • ")
}

private fun feedPurchasedKg(rows: List<FarmLog>) = rows.filter { it.type == "Stok Pakan Masuk" || it.type == "Stok Awal Pakan" }.sumOf { it.value }
private fun feedUsedKg(rows: List<FarmLog>) = rows.filter { it.type == "Pakan" }.sumOf { it.value }
private fun feedStockKg(rows: List<FarmLog>) = feedPurchasedKg(rows) - feedUsedKg(rows)
private fun feedPurchaseCost(rows: List<FarmLog>) = rows.filter { it.type == "Stok Pakan Masuk" || it.type == "Stok Awal Pakan" }.sumOf { decodeFeedPurchaseNote(it.note)?.totalCost ?: 0.0 }
private fun operatingCost(rows: List<FarmLog>) = rows.filter { it.type.startsWith("Biaya") }.sumOf { it.value } + feedPurchaseCost(rows)

private fun revenueForLogs(rows: List<FarmLog>): Double {
    val manual = rows.filter { it.type.startsWith("Pendapatan") }.sumOf { it.value }
    val harvestSales = rows.filter { it.type.startsWith("Panen") }.sumOf { log ->
        val detail = decodeHarvestNote(log.note)
        log.value * (detail?.pricePerKg ?: 0.0)
    }
    return manual + harvestSales
}

class FarmDb(context: Context) : SQLiteOpenHelper(context, "vannamei_farm.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE ponds(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, area REAL NOT NULL, location TEXT NOT NULL)")
        db.execSQL("CREATE TABLE cycles(id INTEGER PRIMARY KEY AUTOINCREMENT, pond_id INTEGER NOT NULL, name TEXT NOT NULL, start_date TEXT NOT NULL, seed INTEGER NOT NULL, target REAL NOT NULL, status TEXT NOT NULL DEFAULT 'Aktif')")
        db.execSQL("CREATE TABLE logs(id INTEGER PRIMARY KEY AUTOINCREMENT, cycle_id INTEGER NOT NULL, type TEXT NOT NULL, date TEXT NOT NULL, value REAL NOT NULL, note TEXT NOT NULL)")
        db.execSQL("CREATE INDEX idx_cycles_pond ON cycles(pond_id)")
        db.execSQL("CREATE INDEX idx_logs_cycle ON logs(cycle_id)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { }

    fun addPond(name: String, area: Double, location: String) {
        val v = ContentValues().apply { put("name", name); put("area", area); put("location", location) }
        writableDatabase.insert("ponds", null, v)
    }
    fun ponds(): List<Pond> {
        val out = mutableListOf<Pond>()
        readableDatabase.rawQuery("SELECT * FROM ponds ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out += Pond(c.getLong(0), c.getString(1), c.getDouble(2), c.getString(3))
        }
        return out
    }
    fun deletePond(id: Long) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.execSQL("DELETE FROM logs WHERE cycle_id IN (SELECT id FROM cycles WHERE pond_id=?)", arrayOf(id))
            writableDatabase.delete("cycles", "pond_id=?", arrayOf(id.toString()))
            writableDatabase.delete("ponds", "id=?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
    }
    fun addCycle(pondId: Long, name: String, start: String, seed: Long, target: Double) {
        val v = ContentValues().apply {
            put("pond_id", pondId); put("name", name); put("start_date", start)
            put("seed", seed); put("target", target); put("status", "Aktif")
        }
        writableDatabase.insert("cycles", null, v)
    }
    fun cycles(pondId: Long? = null): List<Cycle> {
        val out = mutableListOf<Cycle>()
        val sql = if (pondId == null) "SELECT * FROM cycles ORDER BY id DESC" else "SELECT * FROM cycles WHERE pond_id=? ORDER BY id DESC"
        readableDatabase.rawQuery(sql, if (pondId == null) null else arrayOf(pondId.toString())).use { c ->
            while (c.moveToNext()) out += Cycle(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getLong(4), c.getDouble(5), c.getString(6))
        }
        return out
    }
    fun closeCycle(id: Long) {
        val v = ContentValues().apply { put("status", "Selesai") }
        writableDatabase.update("cycles", v, "id=?", arrayOf(id.toString()))
    }
    fun addLog(cycleId: Long, type: String, date: String, value: Double, note: String) {
        val v = ContentValues().apply {
            put("cycle_id", cycleId); put("type", type); put("date", date); put("value", value); put("note", note)
        }
        writableDatabase.insert("logs", null, v)
    }
    fun logs(cycleId: Long? = null): List<FarmLog> {
        val out = mutableListOf<FarmLog>()
        val sql = if (cycleId == null) "SELECT * FROM logs ORDER BY date DESC,id DESC" else "SELECT * FROM logs WHERE cycle_id=? ORDER BY date DESC,id DESC"
        readableDatabase.rawQuery(sql, if (cycleId == null) null else arrayOf(cycleId.toString())).use { c ->
            while (c.moveToNext()) out += FarmLog(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getDouble(4), c.getString(5))
        }
        return out
    }
    fun updateLog(id: Long, type: String, date: String, value: Double, note: String) {
        val v = ContentValues().apply { put("type", type); put("date", date); put("value", value); put("note", note) }
        writableDatabase.update("logs", v, "id=?", arrayOf(id.toString()))
    }
    fun deleteLog(id: Long) { writableDatabase.delete("logs", "id=?", arrayOf(id.toString())) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = FarmDb(this)
        setContent { FarmApp(db) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FarmApp(db: FarmDb) {
    var tab by remember { mutableStateOf("Beranda") }
    var refresh by remember { mutableIntStateOf(0) }
    var selectedPond by remember { mutableStateOf<Pond?>(null) }
    var selectedCycle by remember { mutableStateOf<Cycle?>(null) }
    var showPond by remember { mutableStateOf(false) }
    var showCycle by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var editingLog by remember { mutableStateOf<FarmLog?>(null) }
    val ponds = remember(refresh) { db.ponds() }
    val cycles = remember(refresh) { db.cycles() }
    val logs = remember(refresh) { db.logs() }
    val activeCycles = cycles.filter { it.status == "Aktif" }
    val activeCycle = selectedCycle?.takeIf { it.status == "Aktif" } ?: activeCycles.firstOrNull()
    val totalFeed = logs.filter { it.type == "Pakan" }.sumOf { it.value }
    val totalCost = operatingCost(logs)
    MaterialTheme(colorScheme = lightColorScheme(primary = Green, onPrimary = Color.White, secondary = OceanBlue, onSecondary = Color.White, tertiary = Aqua, background = AppBackground, surface = Color.White, surfaceVariant = SoftMint)) {
        Scaffold(
            containerColor = AppBackground,
            topBar = { CenterAlignedTopAppBar(colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = AppBackground, titleContentColor = DeepTeal), title = { Text("Vannamei Farm Manager", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp) }) },
            bottomBar = {
                NavigationBar(containerColor = Color.White, contentColor = DeepTeal, tonalElevation = 8.dp) {
                    listOf("Beranda" to Icons.Default.Home, "Kolam" to Icons.Default.Water, "Catatan" to Icons.Default.EditNote, "Laporan" to Icons.Default.BarChart).forEach { (label, icon) ->
                        NavigationBarItem(selected = tab == label, onClick = { tab = label }, colors = NavigationBarItemDefaults.colors(selectedIconColor = DeepTeal, selectedTextColor = DeepTeal, indicatorColor = Pale, unselectedIconColor = Muted, unselectedTextColor = Muted), icon = { Icon(icon, null) }, label = { Text(label) })
                    }
                }
            },
            floatingActionButton = {
                if (tab != "Beranda") FloatingActionButton(onClick = {
                    when (tab) { "Kolam" -> showPond = true; "Catatan" -> if (activeCycle != null) showLog = true else tab = "Kolam"; else -> Unit }
                }, containerColor = DeepTeal, contentColor = Color.White) { Icon(Icons.Default.Add, "Tambah") }
            }
        ) { padding ->
            when (tab) {
                "Beranda" -> Dashboard(Modifier.padding(padding), ponds.size, activeCycles.size, totalFeed, totalCost, activeCycle, logs.filter { it.cycleId == activeCycle?.id }, { tab = "Kolam"; showPond = true }, { tab = "Catatan"; if (activeCycle != null) showLog = true })
                "Kolam" -> PondPage(Modifier.padding(padding), ponds, cycles, { selectedPond = it; showCycle = true }, { db.deletePond(it); refresh++ }, { id -> db.closeCycle(id); refresh++ })
                "Catatan" -> LogPage(Modifier.padding(padding), cycles, logs, { selectedCycle = it }, { db.deleteLog(it); refresh++ }, { id -> editingLog = logs.firstOrNull { log -> log.id == id } }, { target -> if (target != null || activeCycle != null) { selectedCycle = target ?: activeCycle; editingLog = null; showLog = true } })
                else -> ReportPage(Modifier.padding(padding), ponds, cycles, logs)
            }
        }
    }
    if (showPond) PondDialog(onDismiss = { showPond = false }, onSave = { n,a,l -> db.addPond(n,a,l); refresh++; showPond = false })
    if (showCycle) {
        val pond = selectedPond
        if (pond != null) CycleDialog(pond.name, onDismiss = { showCycle = false }, onSave = { n,d,s,t -> db.addCycle(pond.id,n,d,s,t); refresh++; showCycle = false })
    }
    if (showLog || editingLog != null) {
        val logToEdit = editingLog
        val cycle = if (logToEdit != null) cycles.firstOrNull { it.id == logToEdit.cycleId } else selectedCycle?.takeIf { it.status == "Aktif" } ?: activeCycle
        if (cycle != null) LogDialog(
            cycle.name,
            initial = logToEdit,
            onDismiss = { showLog = false; editingLog = null },
            onSave = { type, date, value, note ->
                if (logToEdit != null) db.updateLog(logToEdit.id, type, date, value, note)
                else db.addLog(cycle.id, type, date, value, note)
                refresh++
                showLog = false
                editingLog = null
            }
        )
    }
}

@Composable
private fun Dashboard(modifier: Modifier, pondCount: Int, activeCount: Int, feed: Double, cost: Double, cycle: Cycle?, cycleLogs: List<FarmLog>, addPond: () -> Unit, addLog: () -> Unit) {
    var frPercent by remember(cycle?.id) { mutableFloatStateOf(3.0f) }
    val metrics = cycle?.let { calculateCycleMetrics(it, cycleLogs) }
    val suggestedFeedKg = metrics?.estimatedBiomassKg?.let { it * frPercent / 100.0 }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Surface(color = DeepTeal, shape = RoundedCornerShape(22.dp), tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AQUACULTURE CONTROL CENTER", color = Color(0xFF9DE4D8), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                        Text("Pantau tambak lebih mudah.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Data operasional dalam satu dashboard.", color = Color(0xFFD1E9E6), fontSize = 11.sp)
                    }
                    Surface(color = Color(0xFF147E75), shape = RoundedCornerShape(18.dp)) {
                        Icon(Icons.Default.Water, null, tint = Color.White, modifier = Modifier.padding(13.dp).size(30.dp))
                    }
                }
            }
        }
        item {
            Surface(color = DeepTeal, shape = RoundedCornerShape(22.dp), tonalElevation = 4.dp) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SIKLUS AKTIF", color = Color(0xFFC8E3D5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(cycle?.name ?: "Belum ada siklus aktif", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(if (cycle != null) "DOC ${runCatching { ChronoUnit.DAYS.between(LocalDate.parse(cycle.start), LocalDate.now()).toInt() + 1 }.getOrNull()?.coerceAtLeast(1) ?: "—"} • Mulai: ${cycle.start} • Tebar: ${Rupiah.format(cycle.seed)} ekor" else "Tambahkan kolam lalu buat siklus budidaya pertama.", color = Color(0xFFE1EEE7), fontSize = 12.sp)
                    if (cycle == null) Button(onClick = addPond, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Green)) { Text("Tambah kolam") }
                    else OutlinedButton(onClick = addLog, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Catat kegiatan hari ini") }
                }
            }
        }
        item { Text("Ringkasan operasional", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Total kolam", pondCount.toString(), Icons.Default.Water, Modifier.weight(1f))
                StatCard("Siklus aktif", activeCount.toString(), Icons.Default.Autorenew, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Total pakan", "${"%.1f".format(feed)} kg", Icons.Default.Restaurant, Modifier.weight(1f))
                StatCard("Total biaya", "Rp${Rupiah.format(cost)}", Icons.Default.Payments, Modifier.weight(1f))
            }
        }
        item {
            if (cycle != null && metrics != null) {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), tonalElevation = 1.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Kalkulator kebutuhan pakan", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Perkiraan berdasarkan populasi tersisa dan MBW sampling terakhir.", color = Muted, fontSize = 12.sp)
                        ReportLine("Populasi estimasi", "${Rupiah.format(metrics.estimatedPopulation ?: 0)} ekor")
                        ReportLine("MBW terakhir", metrics.lastMbwGram?.let { "${"%.2f".format(it)} gram" } ?: "Belum ada sampling")
                        ReportLine("Biomassa estimasi", metrics.estimatedBiomassKg?.let { "${"%.1f".format(it)} kg" } ?: "Belum bisa dihitung")
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("FR harian", modifier = Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold)
                            Text("${"%.1f".format(frPercent)}%", color = Green, fontWeight = FontWeight.Bold)
                        }
                        Slider(value = frPercent, onValueChange = { frPercent = it }, valueRange = 0.5f..8.0f)
                        Surface(color = SoftMint, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("Estimasi pakan harian", color = Muted, fontSize = 12.sp)
                                Text(suggestedFeedKg?.let { "${"%.2f".format(it)} kg/hari" } ?: "Masukkan data sampling MBW", color = Green, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("Catatan: FR adalah asumsi yang dapat bro atur. Sesuaikan dengan respons anco, kualitas air, nafsu makan, dan kondisi udang. Estimasi populasi hanya akurat jika mortalitas dicatat konsisten.", color = Muted, fontSize = 11.sp)
                    }
                }
            } else {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Kalkulator kebutuhan pakan", color = Ink, fontWeight = FontWeight.Bold)
                        Text("Buat siklus dan masukkan sampling MBW untuk menghitung estimasi biomassa serta kebutuhan pakan.", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            if (cycle != null) {
                val today = LocalDate.now().toString()
                val todayLogs = cycleLogs.filter { it.date == today }
                val todayFeed = todayLogs.filter { it.type == "Pakan" }.sumOf { it.value }
                val todayAnco = todayLogs.filter { it.type == "Anco" }.sumOf { it.value }
                val feedEntries = todayLogs.filter { it.type == "Pakan" }
                val feedGap = suggestedFeedKg?.minus(todayFeed)
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pakan & anco hari ini", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(today, color = Muted, fontSize = 12.sp)
                        ReportLine("Total pakan tercatat", "${"%.2f".format(todayFeed)} kg")
                        ReportLine("Jumlah sesi pakan", "${feedEntries.size} kali")
                        ReportLine("Total anco tercatat", "${"%.2f".format(todayAnco)} kg")
                        if (suggestedFeedKg != null) {
                            HorizontalDivider()
                            ReportLine("Estimasi kebutuhan (FR)", "${"%.2f".format(suggestedFeedKg)} kg")
                            ReportLine("Selisih terhadap estimasi", feedGap?.let { "${if (it >= 0) "Sisa" else "Melebihi"} ${"%.2f".format(kotlin.math.abs(it))} kg" } ?: "—")
                        }
                        Text("Catat setiap sesi pemberian sebagai transaksi Pakan terpisah. Isi keterangan dengan jam atau sesi (mis. 07.00 / Pagi 1). Catat anco terpisah dalam kg. Angka ini hanya rekap catatan, bukan instruksi otomatis untuk menambah atau mengurangi pakan.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        item {
            if (cycle != null) {
                val purchased = feedPurchasedKg(cycleLogs)
                val used = feedUsedKg(cycleLogs)
                val balance = feedStockKg(cycleLogs)
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kontrol stok pakan • siklus aktif", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        ReportLine("Pakan masuk / dibeli", "${"%.1f".format(purchased)} kg")
                        ReportLine("Pakan diaplikasikan", "${"%.1f".format(used)} kg")
                        HorizontalDivider()
                        ReportLine("Sisa stok teoritis", "${"%.1f".format(balance)} kg")
                        Text(if (balance < 0) "PERIKSA: pemakaian melebihi stok masuk sebesar ${"%.1f".format(-balance)} kg. Cek stok awal atau transaksi yang belum dicatat." else "Masukkan stok awal dan setiap pembelian melalui Catatan → Stok Pakan Masuk. Catat setiap pemberian pakan melalui jenis Pakan. Sisa ini belum memperhitungkan susut, tumpah, retur, atau pemakaian di luar tambak.", color = if (balance < 0) Color(0xFF9A5B00) else Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        item {
            if (cycle != null) {
                val waterTypes = listOf("DO", "pH", "Suhu", "Salinitas")
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Monitoring kualitas air", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Nilai terbaru dan riwayat pengukuran dari siklus aktif.", color = Muted, fontSize = 12.sp)
                        waterTypes.forEach { waterType ->
                            val unit = unitFor(waterType)
                            val readings = cycleLogs.filter { it.type == waterType && it.value > 0.0 }.sortedByDescending { it.date }
                            val latest = readings.firstOrNull()
                            val status = latest?.let { reading ->
                                when (waterType) {
                                    "DO" -> when {
                                        reading.value < 3.0 -> "Rendah sekali • segera periksa kondisi tambak"
                                        reading.value < 4.0 -> "Perlu perhatian"
                                        else -> "Dalam acuan awal"
                                    }
                                    "pH" -> if (reading.value < 7.5 || reading.value > 8.5) "Di luar acuan awal" else "Dalam acuan awal"
                                    "Suhu" -> if (reading.value < 26.0 || reading.value > 32.0) "Di luar acuan awal" else "Dalam acuan awal"
                                    "Salinitas" -> if (reading.value < 15.0 || reading.value > 35.0) "Di luar acuan awal" else "Dalam acuan awal"
                                    else -> "—"
                                }
                            }
                            ReportLine(waterType, latest?.let { "${"%.2f".format(it.value)} $unit • ${it.date}" } ?: "Belum ada data")
                            if (status != null) {
                                Text(status, color = if (status.startsWith("Dalam")) Green else Color(0xFF9A5B00), fontSize = 11.sp)
                                val previous = readings.getOrNull(1)
                                if (latest != null && previous != null) {
                                    val difference = latest.value - previous.value
                                    val direction = when {
                                        difference > 0.0001 -> "Naik"
                                        difference < -0.0001 -> "Turun"
                                        else -> "Stabil"
                                    }
                                    ReportLine("Perubahan dari pengukuran sebelumnya", "$direction ${"%.2f".format(kotlin.math.abs(difference))} $unit")
                                    Text("Perbandingan berdasarkan dua catatan terbaru; tanggal sebelumnya: ${previous.date}.", color = Muted, fontSize = 10.sp)
                                }
                                Text("Riwayat terbaru", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                readings.take(4).forEach { reading ->
                                    ReportLine(reading.date, "${"%.2f".format(reading.value)} $unit")
                                }
                            }
                        }
                        Text("Acuan indikator awal aplikasi: DO ≥4 mg/L (di bawah 3 mg/L perlu tindakan cepat), pH 7,5–8,5, suhu 26–32°C, salinitas 15–35 ppt. Ini bukan batas universal atau diagnosis; sesuaikan dengan kondisi tambak, fase budidaya, alat ukur, dan arahan teknis setempat. Catat pengukuran berkala pada jam yang konsisten.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        item {
            if (cycle != null) {
                val samples = cycleLogs.filter { it.type == "Sampling" && it.value > 0.0 }.sortedByDescending { it.date }
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pertumbuhan udang", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        val latest = samples.firstOrNull()
                        val progress = latest?.let { (it.value / cycle.target * 100.0).coerceIn(0.0, 100.0) }
                        ReportLine("Target MBW", "${"%.1f".format(cycle.target)} gram")
                        ReportLine("Capaian sampling", latest?.let { "${"%.2f".format(it.value)} gram" } ?: "Belum ada sampling")
                        ReportLine("Progres target", progress?.let { "${"%.1f".format(it)}%" } ?: "—")
                        ReportLine("ADG dua sampling terakhir", metrics?.adgGramPerDay?.let { "${"%.3f".format(it)} g/hari" } ?: "Perlu minimal 2 sampling berbeda tanggal")
                        HorizontalDivider()
                        Text("Riwayat sampling terbaru", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        if (samples.isEmpty()) {
                            Text("Belum ada data. Tambahkan catatan jenis Sampling untuk mulai memantau pertumbuhan.", color = Muted, fontSize = 12.sp)
                        } else {
                            samples.take(5).forEach { sample ->
                                val doc = runCatching { ChronoUnit.DAYS.between(LocalDate.parse(cycle.start), LocalDate.parse(sample.date)).toInt() + 1 }.getOrNull()
                                ReportLine("${sample.date}${doc?.let { " • DOC $it" } ?: ""}", "${"%.2f".format(sample.value)} g")
                            }
                        }
                        Text("ADG dihitung dari dua sampling terakhir pada tanggal berbeda. Hasil bergantung pada konsistensi metode dan jumlah sampel.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        item { Text("Tips: catat pakan, sampling, dan biaya setiap hari agar laporan siklus lebih akurat.", color = Muted, fontSize = 12.sp) }
    }
}

@Composable
private fun StatCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    val accent = when (title) {
        "Total kolam" -> OceanBlue
        "Siklus aktif" -> Green
        "Total pakan" -> Color(0xFFB7791F)
        else -> Color(0xFF8064B5)
    }
    val tint = when (title) {
        "Total kolam" -> SoftBlue
        "Siklus aktif" -> SoftMint
        "Total pakan" -> SoftAmber
        else -> SoftViolet
    }
    Surface(modifier, color = Color.White, shape = RoundedCornerShape(19.dp), tonalElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Surface(color = tint, shape = RoundedCornerShape(12.dp)) {
                Icon(icon, null, tint = accent, modifier = Modifier.padding(9.dp).size(21.dp))
            }
            Text(value, color = DeepTeal, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(title, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Surface(color = tint, shape = RoundedCornerShape(50)) {
                Spacer(Modifier.width(28.dp).height(3.dp))
            }
        }
    }
}

@Composable
private fun PondPage(modifier: Modifier, ponds: List<Pond>, cycles: List<Cycle>, onCycle: (Pond) -> Unit, onDelete: (Long) -> Unit, onClose: (Long) -> Unit) {
    var pendingDelete by remember { mutableStateOf<Pond?>(null) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Daftar kolam", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("${ponds.size} kolam terdaftar", color = Muted) }
        if (ponds.isEmpty()) item { EmptyCard("Belum ada kolam", "Tekan tombol + untuk menambahkan data kolam.") }
        items(ponds, key = { it.id }) { pond ->
            val pondCycles = cycles.filter { it.pondId == pond.id }
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pond.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("${pond.area} m² • ${pond.location.ifBlank { "Lokasi belum diisi" }}", color = Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { pendingDelete = pond }) { Icon(Icons.Default.DeleteOutline, "Hapus kolam", tint = Color(0xFFB34D4D)) }
                    }
                    Text("Siklus: ${pondCycles.size}", color = Muted, fontSize = 12.sp)
                    pondCycles.take(3).forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.name} • ${c.status}", modifier = Modifier.weight(1f), color = Ink, fontSize = 13.sp)
                            if (c.status == "Aktif") TextButton(onClick = { onClose(c.id) }) { Text("Tutup siklus") }
                        }
                    }
                    Button(onClick = { onCycle(pond) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Buat siklus") }
                }
            }
        }
    }
    pendingDelete?.let { pond ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus ${pond.name}?") },
            text = { Text("Semua siklus dan catatan di kolam ini juga akan dihapus. Tindakan ini tidak dapat dibatalkan.") },
            confirmButton = {
                TextButton(onClick = { onDelete(pond.id); pendingDelete = null }) {
                    Text("Hapus", color = Color(0xFFB34D4D))
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogPage(modifier: Modifier, cycles: List<Cycle>, logs: List<FarmLog>, onSelect: (Cycle) -> Unit, onDelete: (Long) -> Unit, onEdit: (Long) -> Unit, onAdd: (Cycle?) -> Unit) {
    var selected by remember { mutableStateOf<Cycle?>(null) }
    val shown = logs.filter { selected == null || it.cycleId == selected!!.id }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Catatan budidaya", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Pilih siklus untuk menyaring catatan.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(value = selected?.name ?: "Semua siklus", onValueChange = {}, readOnly = true, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("Semua siklus") }, onClick = { selected = null; expanded = false })
                    cycles.forEach { c -> DropdownMenuItem(text = { Text(c.name) }, onClick = { selected = c; onSelect(c); expanded = false }) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { onAdd(selected) }, modifier = Modifier.fillMaxWidth(), enabled = (selected?.status == "Aktif") || (selected == null && cycles.any { it.status == "Aktif" })) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(if (selected != null) "Tambah catatan • ${selected!!.name}" else "Tambah catatan") }
        }
        if (shown.isEmpty()) item { EmptyCard("Belum ada catatan", "Catat pakan, biaya, sampling, mortalitas, atau panen.") }
        items(shown, key = { it.id }) { log ->
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(log.type, color = Green, fontWeight = FontWeight.Bold)
                        Text("${log.date} • ${log.value} ${unitFor(log.type)}", color = Ink, fontSize = 14.sp)
                        if (log.note.isNotBlank()) Text(displayLogNote(log), color = Muted, fontSize = 12.sp)
                    }
                    IconButton(onClick = { onEdit(log.id) }) { Icon(Icons.Default.Edit, "Edit catatan", tint = Green) }
                    IconButton(onClick = { onDelete(log.id) }) { Icon(Icons.Default.DeleteOutline, "Hapus catatan", tint = Color(0xFFB34D4D)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportPage(modifier: Modifier, ponds: List<Pond>, cycles: List<Cycle>, logs: List<FarmLog>) {
    var chartCycleId by remember(cycles) { mutableStateOf(cycles.firstOrNull { it.status == "Aktif" }?.id ?: cycles.firstOrNull()?.id) }
    val chartCycle = cycles.firstOrNull { it.id == chartCycleId } ?: cycles.firstOrNull()
    val chartLogs = logs.filter { it.cycleId == chartCycle?.id }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Laporan", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold); Text("Rekap berdasarkan catatan yang sudah dimasukkan.", color = Muted, fontSize = 12.sp) }
        item {
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Grafik analisis siklus", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (cycles.isNotEmpty()) {
                        var expanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                            OutlinedTextField(value = chartCycle?.name ?: "Pilih siklus", onValueChange = {}, readOnly = true, label = { Text("Siklus yang dianalisis") }, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                cycles.forEach { c -> DropdownMenuItem(text = { Text("${c.name} • ${c.status}") }, onClick = { chartCycleId = c.id; expanded = false }) }
                            }
                        }
                        FarmCharts(chartCycle, chartLogs)
                    } else {
                        Text("Buat siklus dan masukkan catatan sampling, pakan, serta biaya untuk menampilkan grafik.", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            val totalCost = operatingCost(logs)
            val totalRevenue = revenueForLogs(logs)
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Ringkasan seluruh tambak", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    ReportLine("Total biaya operasional", "Rp${Rupiah.format(totalCost)}")
                    ReportLine("Pakan masuk / dibeli", "${"%.1f".format(feedPurchasedKg(logs))} kg")
                    ReportLine("Pakan diaplikasikan", "${"%.1f".format(feedUsedKg(logs))} kg")
                    ReportLine("Sisa stok pakan teoritis", "${"%.1f".format(feedStockKg(logs))} kg")
                    ReportLine("Total pendapatan tercatat", "Rp${Rupiah.format(totalRevenue)}")
                    ReportLine("Laba / rugi tercatat", "Rp${Rupiah.format(totalRevenue - totalCost)}")
                    Text("Pendapatan hanya dihitung dari catatan penjualan yang dimasukkan.", color = Muted, fontSize = 11.sp)
                }
            }
        }
        items(ponds, key = { "pond-${it.id}" }) { pond ->
            val pondCycles = cycles.filter { it.pondId == pond.id }
            val pondCycleIds = pondCycles.map { it.id }.toSet()
            val pondLogs = logs.filter { it.cycleId in pondCycleIds }
            val pondCost = operatingCost(pondLogs)
            val pondRevenue = revenueForLogs(pondLogs)
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Rekap ${pond.name}", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${pondCycles.size} siklus • biaya seluruh siklus pada tambak ini", color = Muted, fontSize = 12.sp)
                    ReportLine("Total biaya operasional", "Rp${Rupiah.format(pondCost)}")
                    ReportLine("Total pendapatan tercatat", "Rp${Rupiah.format(pondRevenue)}")
                    ReportLine("Laba / rugi tercatat", "Rp${Rupiah.format(pondRevenue - pondCost)}")
                    ReportLine("Pakan masuk / dibeli", "${"%.1f".format(feedPurchasedKg(pondLogs))} kg")
                    ReportLine("Pakan diaplikasikan", "${"%.1f".format(feedUsedKg(pondLogs))} kg")
                    ReportLine("Sisa stok pakan teoritis", "${"%.1f".format(feedStockKg(pondLogs))} kg")
                    pondCycles.forEach { pc ->
                        val pcLogs = logs.filter { it.cycleId == pc.id }
                        val pcCost = operatingCost(pcLogs)
                        ReportLine(pc.name, "Rp${Rupiah.format(pcCost)}")
                    }
                }
            }
        }
        items(cycles, key = { it.id }) { c ->
            val rows = logs.filter { it.cycleId == c.id }
            val feed = rows.filter { it.type == "Pakan" }.sumOf { it.value }
            val cost = operatingCost(rows)
            val revenue = revenueForLogs(rows)
            val harvest = rows.filter { it.type.startsWith("Panen") }.sumOf { it.value }
            val mortality = rows.filter { it.type == "Mortalitas" }.sumOf { it.value }
            val sample = rows.filter { it.type == "Sampling" }.maxByOrNull { it.date }
            val metrics = calculateCycleMetrics(c, rows)
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(c.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Tebar ${Rupiah.format(c.seed)} ekor • Target ${c.target} g • ${c.status}", color = Muted, fontSize = 12.sp)
                    HorizontalDivider()
                    ReportLine("Total pakan diaplikasikan", "${"%.1f".format(feed)} kg")
                    ReportLine("Pakan masuk / dibeli", "${"%.1f".format(feedPurchasedKg(rows))} kg")
                    ReportLine("Sisa stok pakan teoritis", "${"%.1f".format(feedStockKg(rows))} kg")
                    ReportLine("Total biaya", "Rp${Rupiah.format(cost)}")
                    ReportLine("Total pendapatan", "Rp${Rupiah.format(revenue)}")
                    ReportLine("Laba / rugi tercatat", "Rp${Rupiah.format(revenue - cost)}")
                    ReportLine("Total panen tercatat", "${"%.1f".format(harvest)} kg")
                    val harvestEntries = rows.filter { it.type.startsWith("Panen") }.sortedBy { it.date }
                    val detailedHarvests = harvestEntries.mapNotNull { log -> decodeHarvestNote(log.note)?.let { log to it } }
                    ReportLine("Status laporan panen", if (harvestEntries.any { it.type == "Panen Akhir" }) "Final • panen akhir tercatat" else "Sementara • siklus/panen parsial")
                    detailedHarvests.forEach { (log, detail) ->
                        val sale = detail.pricePerKg?.let { " • Rp${Rupiah.format(it)}/kg • omzet Rp${Rupiah.format(log.value * it)}" } ?: " • harga jual belum diisi"
                        val info = listOfNotNull(detail.mbw?.let { "MBW ${"%.2f".format(it)} g" }, detail.grade.takeIf { it.isNotBlank() }?.let { "Grade $it" }).joinToString(" • ")
                        ReportLine("${log.date} • ${log.type}", "${"%.1f".format(log.value)} kg${if (info.isNotBlank()) " • $info" else ""}$sale")
                    }
                    ReportLine("Mortalitas tercatat", "${Rupiah.format(mortality)} ekor")
                    ReportLine("Sampling terakhir", sample?.let { "${it.value} g • ${it.date}" } ?: "Belum ada")
                    ReportLine("ADG dua sampling terakhir", metrics.adgGramPerDay?.let { "${"%.3f".format(it)} g/hari" } ?: "Perlu 2 sampling berbeda tanggal")
                    ReportLine("Populasi estimasi", metrics.estimatedPopulation?.let { "${Rupiah.format(it)} ekor" } ?: "—")
                    ReportLine("Biomassa estimasi", metrics.estimatedBiomassKg?.let { "${"%.1f".format(it)} kg" } ?: "—")
                    if (harvest > 0 && c.seed > 0) ReportLine("SR indikatif", "${"%.1f".format(metrics.survivalRatePercent ?: 0.0)}%")
                    if (harvest > 0 && feed > 0) ReportLine("FCR indikatif", "${"%.2f".format(metrics.fcr ?: 0.0)}")
                    if (harvest > 0 && cost > 0) {
                        val hppPerKg = cost / harvest
                        val revenuePerKg = if (revenue > 0) revenue / harvest else null
                        val profitPerKg = if (revenue > 0) (revenue - cost) / harvest else null
                        ReportLine("HPP / biaya menghasilkan 1 kg", "Rp${Rupiah.format(hppPerKg)}/kg")
                        ReportLine("Harga impas minimal", "Rp${Rupiah.format(hppPerKg)}/kg")
                        if (revenuePerKg != null) ReportLine("Pendapatan rata-rata per kg", "Rp${Rupiah.format(revenuePerKg)}/kg")
                        if (profitPerKg != null) ReportLine("Laba / rugi per kg", "Rp${Rupiah.format(profitPerKg)}/kg")
                    } else {
                        Text("HPP per kg akan dihitung setelah biaya dan hasil panen tercatat.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        if (cycles.isEmpty()) item { EmptyCard("Belum ada laporan", "Laporan akan muncul setelah Anda membuat siklus.") }
        item { Text("Catatan: HPP per kg = total biaya operasional siklus ÷ total kg panen. Pendapatan panen dihitung otomatis dari berat × harga/kg bila harga diisi pada catatan panen; pendapatan manual tetap dapat dicatat terpisah. Jangan mencatat omzet yang sama dua kali. Laporan tetap sementara sampai panen akhir dicatat. SR, FCR, ADG, dan biomassa adalah estimasi dari catatan yang tersedia.", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun ReportLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EmptyCard(title: String, desc: String) {
    Surface(color = Color.White, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Inbox, null, tint = Green, modifier = Modifier.size(30.dp))
            Text(title, color = Ink, fontWeight = FontWeight.Bold)
            Text(desc, color = Muted, fontSize = 12.sp)
        }
    }
}

private fun unitFor(type: String) = when {
    type == "Pakan" || type == "Stok Pakan Masuk" || type == "Stok Awal Pakan" || type == "Anco" || type.startsWith("Panen") -> "kg"
    type.startsWith("Perlakuan") -> "dosis"
    type.startsWith("Biaya") || type.startsWith("Pendapatan") -> "Rp"
    type == "Sampling" -> "gram"
    type == "Mortalitas" -> "ekor"
    type == "DO" -> "mg/L"
    type == "pH" -> "pH"
    type == "Suhu" -> "°C"
    type == "Salinitas" -> "ppt"
    else -> ""
}

@Composable
private fun InputField(label: String, value: String, onValue: (String) -> Unit, numeric: Boolean = false) {
    OutlinedTextField(value = value, onValueChange = onValue, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text))
}

@Composable
private fun FormDialog(title: String, onDismiss: () -> Unit, onSave: () -> Unit, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, fontWeight = FontWeight.Bold) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }, confirmButton = { TextButton(onClick = onSave, enabled = enabled) { Text("Simpan") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

@Composable
private fun PondDialog(onDismiss: () -> Unit, onSave: (String, Double, String) -> Unit) {
    var name by remember { mutableStateOf("") }; var area by remember { mutableStateOf("") }; var location by remember { mutableStateOf("") }
    FormDialog("Tambah kolam", onDismiss, { onSave(name.trim(), area.toDoubleOrNull() ?: 0.0, location.trim()) }, name.isNotBlank() && (area.toDoubleOrNull() ?: 0.0) > 0) {
        InputField("Nama kolam", name, { name = it })
        InputField("Luas kolam (m²)", area, { area = it }, true)
        InputField("Lokasi / keterangan", location, { location = it })
    }
}

@Composable
private fun CycleDialog(pondName: String, onDismiss: () -> Unit, onSave: (String, String, Long, Double) -> Unit) {
    var name by remember { mutableStateOf("Siklus ${LocalDate.now().year}") }; var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var seed by remember { mutableStateOf("") }; var target by remember { mutableStateOf("15") }
    FormDialog("Buat siklus • $pondName", onDismiss, { onSave(name.trim(), date.trim(), seed.toLongOrNull() ?: 0, target.toDoubleOrNull() ?: 0.0) }, name.isNotBlank() && runCatching { LocalDate.parse(date) }.isSuccess && (seed.toLongOrNull() ?: 0) > 0) {
        InputField("Nama siklus", name, { name = it })
        InputField("Tanggal tebar (YYYY-MM-DD)", date, { date = it })
        InputField("Jumlah benur (ekor)", seed, { seed = it }, true)
        InputField("Target MBW panen (gram)", target, { target = it }, true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogDialog(cycleName: String, initial: FarmLog? = null, onDismiss: () -> Unit, onSave: (String, String, Double, String) -> Unit) {
    val types = listOf("Pakan", "Stok Pakan Masuk", "Stok Awal Pakan", "Anco", "Sampling", "Mortalitas", "Perlakuan - Probiotik", "Perlakuan - Obat", "Perlakuan - Mineral", "DO", "pH", "Suhu", "Salinitas", "Panen", "Panen Parsial", "Panen Akhir", "Biaya - Benur", "Biaya - Listrik", "Biaya - Solar", "Biaya - Probiotik", "Biaya - Obat", "Biaya - Tenaga kerja", "Biaya - Perbaikan", "Biaya - Lainnya", "Pendapatan - Penjualan")
    var type by remember(initial?.id) { mutableStateOf(initial?.type?.takeIf { it in types } ?: types[0]) }
    var expanded by remember { mutableStateOf(false) }
    var date by remember(initial?.id) { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var value by remember(initial?.id) { mutableStateOf(initial?.value?.toString() ?: "") }
    var note by remember(initial?.id) { mutableStateOf(if (decodeFeedPurchaseNote(initial?.note ?: "") != null) "" else decodeHarvestNote(initial?.note ?: "")?.note ?: initial?.note ?: "") }
    var harvestMbw by remember(initial?.id) { mutableStateOf(decodeHarvestNote(initial?.note ?: "")?.mbw?.toString() ?: "") }
    var harvestGrade by remember(initial?.id) { mutableStateOf(decodeHarvestNote(initial?.note ?: "")?.grade ?: "") }
    var harvestPrice by remember(initial?.id) { mutableStateOf(decodeHarvestNote(initial?.note ?: "")?.pricePerKg?.toString() ?: "") }
    var feedPurchaseCostText by remember(initial?.id) { mutableStateOf(decodeFeedPurchaseNote(initial?.note ?: "")?.totalCost?.toString() ?: "") }
    var feedSupplier by remember(initial?.id) { mutableStateOf(decodeFeedPurchaseNote(initial?.note ?: "")?.supplier ?: "") }
    val isFeedPurchase = type == "Stok Pakan Masuk" || type == "Stok Awal Pakan"
    val isHarvest = type.startsWith("Panen")
    val detailValid = (harvestMbw.isBlank() || (harvestMbw.toDoubleOrNull() ?: 0.0) > 0) && (harvestPrice.isBlank() || (harvestPrice.toDoubleOrNull() ?: 0.0) > 0)
    val storedNote = when {
        isHarvest && (harvestMbw.isNotBlank() || harvestGrade.isNotBlank() || harvestPrice.isNotBlank()) -> encodeHarvestNote(harvestMbw.toDoubleOrNull(), harvestGrade.trim(), harvestPrice.toDoubleOrNull(), note.trim())
        isFeedPurchase -> encodeFeedPurchaseNote(feedPurchaseCostText.toDoubleOrNull() ?: 0.0, listOf(feedSupplier.trim(), note.trim()).filter { it.isNotBlank() }.joinToString(" • "))
        else -> note.trim()
    }
    val feedPurchaseValid = when (type) { "Stok Pakan Masuk" -> (feedPurchaseCostText.toDoubleOrNull() ?: 0.0) > 0; "Stok Awal Pakan" -> feedPurchaseCostText.isBlank() || (feedPurchaseCostText.toDoubleOrNull() ?: -1.0) >= 0; else -> true }
    FormDialog(if (initial == null) "Catatan • $cycleName" else "Edit catatan • $cycleName", onDismiss, { onSave(type, date, value.toDoubleOrNull() ?: 0.0, storedNote) }, runCatching { LocalDate.parse(date) }.isSuccess && (value.toDoubleOrNull() ?: 0.0) > 0 && (!isHarvest || detailValid) && feedPurchaseValid) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
            OutlinedTextField(value = type, onValueChange = {}, readOnly = true, label = { Text("Jenis catatan") }, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) { types.forEach { DropdownMenuItem(text = { Text(it) }, onClick = { type = it; value = ""; expanded = false }) } }
        }
        InputField("Tanggal (YYYY-MM-DD)", date, { date = it })
        InputField("Nilai (${unitFor(type)})", value, { value = it }, true)
        if (isFeedPurchase) {
            HorizontalDivider()
            Text("Detail pembelian pakan", color = Green, fontWeight = FontWeight.Bold)
            InputField(if (type == "Stok Awal Pakan") "Nilai stok awal (Rp, opsional)" else "Total nilai pembelian (Rp)", feedPurchaseCostText, { feedPurchaseCostText = it }, true)
            InputField("Supplier / nomor nota (opsional)", feedSupplier, { feedSupplier = it })
            Text(if (type == "Stok Awal Pakan") "Masukkan jumlah kg stok yang sudah tersedia saat mulai memakai aplikasi. Nilai rupiah opsional; jika diisi akan masuk biaya operasional." else "Jumlah kg diisi pada kolom Nilai di atas. Nilai pembelian otomatis masuk biaya operasional dan stok pakan masuk.", color = Muted, fontSize = 11.sp)
        }
        if (isHarvest) {
            HorizontalDivider()
            Text("Detail hasil panen (opsional)", color = Green, fontWeight = FontWeight.Bold)
            InputField("MBW saat panen (gram)", harvestMbw, { harvestMbw = it }, true)
            InputField("Ukuran / grade (mis. 50, 60, 80)", harvestGrade, { harvestGrade = it })
            InputField("Harga jual (Rp/kg)", harvestPrice, { harvestPrice = it }, true)
            Text("Jika harga/kg diisi, omzet panen dihitung otomatis: berat panen × harga/kg. Jangan masukkan omzet yang sama lagi pada catatan Pendapatan.", color = Muted, fontSize = 11.sp)
        }
        InputField("Keterangan (opsional)", note, { note = it })
        Text("Pakan, stok masuk, anco, dan panen=kg; biaya=rupiah; sampling=MBW gram; mortalitas=ekor; perlakuan=dosis sesuai catatan produk; DO=mg/L; pH; suhu=°C; salinitas=ppt. Pembelian pakan dicatat melalui “Stok Pakan Masuk” agar jumlah kg dan biaya pembelian tercatat sekaligus. Jangan catat pembelian yang sama lagi sebagai biaya terpisah.", color = Muted, fontSize = 11.sp)
    }
}

private data class ChartSeries(val name: String, val values: List<Double>, val color: Color)

@Composable
private fun FarmCharts(cycle: Cycle?, rows: List<FarmLog>) {
    if (cycle == null) return
    val samples = rows.filter { it.type == "Sampling" && it.value > 0.0 }.sortedBy { it.date }
    val sampleLabels = samples.map { log ->
        val doc = runCatching { ChronoUnit.DAYS.between(LocalDate.parse(cycle.start), LocalDate.parse(log.date)).toInt() + 1 }.getOrNull()
        doc?.let { "D$it" } ?: log.date.takeLast(5)
    }
    ChartCard("1. Pertumbuhan MBW", "Berat rata-rata hasil sampling terhadap DOC (gram).") {
        if (samples.isEmpty()) ChartEmpty("Belum ada data sampling.")
        else {
            MiniLineChart(sampleLabels, listOf(ChartSeries("MBW", samples.map { it.value }, Green)), "gram")
            Text("MBW terakhir: ${"%.2f".format(samples.last().value)} g • ${samples.last().date}", color = Muted, fontSize = 11.sp)
        }
    }

    val feedByDate = rows.filter { it.type == "Pakan" }.groupBy { it.date }.toSortedMap().mapValues { (_, v) -> v.sumOf { it.value } }
    val feedLabels = feedByDate.keys.map { it.takeLast(5) }
    val feedDaily = feedByDate.values.toList()
    val feedCumulative = feedDaily.runningFold(0.0) { acc, v -> acc + v }.drop(1)
    ChartCard("2. Pakan harian", "Jumlah pakan yang diaplikasikan per hari (kg).") {
        if (feedDaily.isEmpty()) ChartEmpty("Belum ada catatan Pakan.")
        else MiniLineChart(feedLabels, listOf(ChartSeries("Pakan harian", feedDaily, Color(0xFF287A59))), "kg")
    }
    ChartCard("3. Pakan kumulatif & stok", "Akumulasi pemakaian dan rekonsiliasi stok (kg).") {
        if (feedCumulative.isEmpty()) ChartEmpty("Belum ada catatan Pakan.")
        else MiniLineChart(feedLabels, listOf(ChartSeries("Kumulatif", feedCumulative, Color(0xFF3976B8))), "kg")
        ReportLine("Total pakan diaplikasikan", "${"%.1f".format(feedUsedKg(rows))} kg")
        ReportLine("Pakan masuk / dibeli", "${"%.1f".format(feedPurchasedKg(rows))} kg")
        ReportLine("Sisa stok teoritis", "${"%.1f".format(feedStockKg(rows))} kg")
    }

    val costByDate = rows.filter { it.type.startsWith("Biaya") || it.type == "Stok Pakan Masuk" || it.type == "Stok Awal Pakan" }
        .groupBy { it.date }.toSortedMap().mapValues { (_, v) -> v.filter { it.type.startsWith("Biaya") }.sumOf { it.value } + feedPurchaseCost(v) }
    val revenueByDate = rows.groupBy { it.date }.toSortedMap().mapValues { (_, v) -> revenueForLogs(v) }
    val financeDates = (costByDate.keys + revenueByDate.keys).distinct().sorted()
    val cumulativeCost = financeDates.runningFold(0.0) { acc, date -> acc + (costByDate[date] ?: 0.0) }.drop(1)
    val cumulativeRevenue = financeDates.runningFold(0.0) { acc, date -> acc + (revenueByDate[date] ?: 0.0) }.drop(1)
    val financeLabels = financeDates.map { it.takeLast(5) }
    ChartCard("4. Keuangan kumulatif", "Perbandingan biaya operasional dan pendapatan tercatat (Rp).") {
        if (financeDates.isEmpty()) ChartEmpty("Belum ada catatan biaya atau pendapatan.")
        else MiniLineChart(financeLabels, listOf(
            ChartSeries("Biaya", cumulativeCost, Color(0xFFC05A48)),
            ChartSeries("Pendapatan", cumulativeRevenue, Color(0xFF287A59))
        ), "Rp")
        ReportLine("Total biaya", "Rp${Rupiah.format(operatingCost(rows))}")
        ReportLine("Total pendapatan", "Rp${Rupiah.format(revenueForLogs(rows))}")
        ReportLine("Laba / rugi", "Rp${Rupiah.format(revenueForLogs(rows) - operatingCost(rows))}")
    }

    val expenseTypes = rows.filter { it.type.startsWith("Biaya") }.groupBy { it.type.removePrefix("Biaya - ") }
        .mapValues { (_, v) -> v.sumOf { it.value } }.toList().toMutableList()
    if (feedPurchaseCost(rows) > 0.0) expenseTypes.add("Pembelian pakan" to feedPurchaseCost(rows))
    val orderedExpenses = expenseTypes.sortedByDescending { it.second }
    ChartCard("5. Komposisi biaya", "Kategori pengeluaran dari transaksi yang tercatat (Rp).") {
        if (orderedExpenses.isEmpty()) ChartEmpty("Belum ada transaksi biaya.")
        else {
            val maxValue = orderedExpenses.maxOf { it.second }.coerceAtLeast(1.0)
            orderedExpenses.forEach { (name, amount) ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, color = Ink, fontSize = 12.sp)
                        Text("Rp${Rupiah.format(amount)}", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Canvas(Modifier.fillMaxWidth().height(9.dp)) {
                        drawLine(Color(0xFFE7ECE8), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = size.height, cap = StrokeCap.Round)
                        drawLine(Green, Offset(0f, size.height / 2), Offset(size.width * (amount / maxValue).toFloat().coerceIn(0f, 1f), size.height / 2), strokeWidth = size.height, cap = StrokeCap.Round)
                    }
                }
            }
        }
    }
    Text("Cara membaca: MBW berasal dari sampling; pakan harian/kumulatif dari transaksi Pakan; biaya dan pendapatan dari transaksi keuangan. Pembelian pakan dihitung dari catatan stok agar tidak tercatat dua kali. Grafik tidak mengisi data yang belum ada.", color = Muted, fontSize = 11.sp)
}

@Composable
private fun ChartCard(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color(0xFFF9FBF9), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = Muted, fontSize = 11.sp)
            content()
        }
    }
}

@Composable
private fun ChartEmpty(message: String) {
    Text(message, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
private fun MiniLineChart(labels: List<String>, series: List<ChartSeries>, unit: String) {
    val count = series.maxOfOrNull { it.values.size } ?: 0
    if (count == 0) return
    val maxValue = (series.flatMap { it.values }.maxOrNull() ?: 0.0).let { if (it <= 0.0) 1.0 else it * 1.12 }
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val left = 8.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 12.dp.toPx()
        repeat(4) { i ->
            val y = top + (bottom - top) * i / 3f
            drawLine(Color(0xFFE3EAE5), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
        }
        series.forEach { line ->
            val points = line.values.mapIndexed { index, value ->
                val x = if (line.values.size <= 1) (left + right) / 2f else left + (right - left) * index / (line.values.size - 1).toFloat()
                val y = bottom - ((value / maxValue).toFloat().coerceIn(0f, 1f) * (bottom - top))
                Offset(x, y)
            }
            points.zipWithNext().forEach { (a, b) -> drawLine(line.color, a, b, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round) }
            points.forEach { point -> drawCircle(line.color, radius = 4.dp.toPx(), center = point) }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        series.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(Modifier.size(9.dp)) { drawCircle(line.color) }
                Text(line.name, color = Muted, fontSize = 10.sp)
            }
        }
        Text(unit, color = Muted, fontSize = 10.sp)
    }
    if (labels.isNotEmpty()) {
        Text(if (labels.size == 1) labels.first() else "${labels.first()}  •  ${labels[labels.lastIndex / 2]}  •  ${labels.last()}", color = Muted, fontSize = 10.sp)
    }
}
