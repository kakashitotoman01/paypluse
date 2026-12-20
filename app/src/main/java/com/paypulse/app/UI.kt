@file:OptIn(ExperimentalMaterial3Api::class)

package com.paypulse.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val dateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")
private val isoFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val GREEN = Color(0xFF2E9E5B)
private val RED = Color(0xFFD64545)

@Composable
fun PayPulseApp(listenerOn: Boolean, openAccess: () -> Unit, vm: MainVM = viewModel()) {
    var dark by rememberSaveable { mutableStateOf(false) }
    val sys = isSystemInDarkTheme()
    var init by rememberSaveable { mutableStateOf(false) }
    if (!init) { dark = sys; init = true }
    val txns by vm.txns.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Scaffold(topBar = {
            TopAppBar(title = { Text("PayPulse") },
                actions = { TextButton({ dark = !dark }) { Text(if (dark) "Light" else "Dark") } })
        }) { pad ->
            Column(Modifier.padding(pad)) {
                TabRow(tab) {
                    Tab(tab == 0, { tab = 0 }) { Text("Summary", Modifier.padding(12.dp)) }
                    Tab(tab == 1, { tab = 1 }) { Text("History", Modifier.padding(12.dp)) }
                }
                if (tab == 0) SummaryTab(txns, listenerOn, openAccess) else HistoryTab(txns, vm)
            }
        }
    }
}

@Composable
fun SummaryTab(all: List<Txn>, on: Boolean, open: () -> Unit) {
    var period by rememberSaveable { mutableIntStateOf(0) }
    val from = Calc.start(period)
    val list = all.filter { it.time >= from }
    val s = Calc.sum(list)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!on) item {
            Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Notification access is off, so PayPulse can't see payment alerts yet.")
                Button(open) { Text("Enable notification access") }
            } }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Today", "Week", "Month").forEachIndexed { i, l ->
                    FilterChip(period == i, { period = i }, { Text(l) })
                }
            }
        }
        item {
            Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatRow("Money received", inr(s.recv), GREEN)
                StatRow("Money sent", inr(s.sent), RED)
                StatRow("Net", (if (s.net >= 0) "+" else "-") + inr(abs(s.net)), if (s.net >= 0) GREEN else RED)
                StatRow("Successful transactions", "${s.ok}")
                if (s.failed > 0) StatRow("Failed", "${s.failed}", RED)
                if (s.pending > 0) StatRow("Pending", "${s.pending}", Color(0xFFE0A100))
            } }
        }
        if (list.isEmpty()) item { Text("No payments yet for this period.") }
        items(list, key = { it.id }) { TxnRow(it) }
    }
}

@Composable
private fun StatRow(label: String, value: String, c: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label); Text(value, color = c, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun TxnRow(t: Txn) {
    val merchant = remember(t.id, t.merchantEnc) { Crypto.dec(t.merchantEnc) }
    val whenStr = Instant.ofEpochMilli(t.time).atZone(ZoneId.systemDefault()).format(dateFmt)
    val recv = t.type == "RECEIVED"
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.app + (merchant?.let { " · $it" } ?: ""), style = MaterialTheme.typography.titleSmall)
                Text(whenStr + if (t.status != "SUCCESS") "  ·  ${t.status.lowercase()}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (t.status == "FAILED") RED else Color.Unspecified)
            }
            Text((if (recv) "+" else "-") + inr(t.amountPaise), color = if (recv) GREEN else RED,
                style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun HistoryTab(all: List<Txn>, vm: MainVM) {
    var q by rememberSaveable { mutableStateOf("") }
    var f by rememberSaveable { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val needle = q.trim().lowercase().replace(",", "")
    val list = all.filter { t ->
        (f == 0 || (f == 1 && t.type == "RECEIVED") || (f == 2 && t.type == "SENT")) &&
        (needle.isEmpty() || run {
            val z = Instant.ofEpochMilli(t.time).atZone(ZoneId.systemDefault())
            val amount = "%.2f".format(t.amountPaise / 100.0)
            t.app.lowercase().contains(needle) || amount.contains(needle) ||
                z.format(isoFmt).contains(needle) || z.format(dateFmt).lowercase().contains(needle) ||
                (Crypto.dec(t.merchantEnc)?.lowercase()?.contains(needle) ?: false)
        })
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
            label = { Text("Search amount, app, date (2026-12-20), name") })
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Received", "Sent").forEachIndexed { i, l -> FilterChip(f == i, { f = i }, { Text(l) }) }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { TxnRow(it) }
        }
        TextButton({ confirm = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Delete all history", color = RED) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete all history?") },
        text = { Text("This permanently removes every stored transaction from this phone.") },
        confirmButton = { TextButton({ vm.clearAll(); confirm = false }) { Text("Delete") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } }
    )
}
