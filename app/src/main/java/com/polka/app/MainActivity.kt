package com.polka.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.polka.app.data.InventoryDao
import com.polka.app.data.InventoryItem
import com.polka.app.data.PolkaDatabase
import kotlinx.coroutines.launch

private val Paper = Color(0xFFF6F4EF)
private val Ink = Color(0xFF252923)
private val Muted = Color(0xFF777D73)
private val Tile = Color(0xFFFFFFFF)
private val Accent = Color(0xFF66765D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = PolkaDatabase.getInstance(applicationContext).inventoryDao()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Accent,
                    onPrimary = Color.White,
                    background = Paper,
                    surface = Tile,
                    onSurface = Ink
                )
            ) {
                PolkaHome(dao)
            }
        }
    }
}

private data class StorageZone(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
private fun PolkaHome(dao: InventoryDao) {
    val zones = listOf(
        StorageZone("Холодильник", "Продукты и сроки годности", Icons.Rounded.Kitchen),
        StorageZone("Аптечка", "Лекарства и полезные запасы", Icons.Rounded.MedicalServices),
        StorageZone("Ванная", "Уход и бытовая химия", Icons.Rounded.WaterDrop),
        StorageZone("Гараж", "Инструменты и всё остальное", Icons.Rounded.Inventory2)
    )
    var selectedZone by remember { mutableStateOf<String?>(null) }
    val allItems by dao.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = Paper) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("ПОЛКА", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("Всё по местам. Всё под контролем.", color = Muted, fontSize = 14.sp)
                }
                Text(
                    text = if (selectedZone == null) " " else "← Назад",
                    color = Accent,
                    modifier = Modifier.clickable { selectedZone = null }.padding(8.dp),
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(24.dp))

            if (selectedZone == null) {
                Text("Мои места хранения", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(zones.size) { index ->
                        val zone = zones[index]
                        ZoneCard(zone, allItems.count { it.zone == zone.title }) {
                            selectedZone = zone.title
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Accent)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 17.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Голос", tint = Color.White)
                        Column {
                            Text("Голосовое управление", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text("Скоро можно будет добавлять запасы голосом", color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp)
                        }
                    }
                }
            } else {
                Text(selectedZone!!, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                val zoneItems = allItems.filter { it.zone == selectedZone }
                if (zoneItems.isEmpty()) {
                    Text("Пока здесь пусто. Добавим первый предмет?", color = Muted, fontSize = 14.sp)
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(zoneItems, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Tile),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, color = Ink, fontWeight = FontWeight.SemiBold)
                                    Text("${item.quantity} ${item.unit}", color = Muted, fontSize = 13.sp)
                                    if (item.note.isNotBlank()) Text(item.note, color = Muted, fontSize = 12.sp)
                                }
                                TextButton(onClick = { scope.launch { dao.delete(item) } }) {
                                    Text("Удалить", color = Accent)
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Добавить предмет")
                }
            }
        }
    }

    if (showAddDialog && selectedZone != null) {
        AddItemDialog(
            zone = selectedZone!!,
            onDismiss = { showAddDialog = false },
            onSave = { name, quantity, unit ->
                scope.launch {
                    dao.insert(InventoryItem(name = name, quantity = quantity, unit = unit, zone = selectedZone!!))
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun AddItemDialog(
    zone: String,
    onDismiss: () -> Unit,
    onSave: (String, Double, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("шт.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый предмет") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Место: $zone", color = Muted, fontSize = 13.sp)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(value = quantity, onValueChange = { quantity = it }, label = { Text("Количество") }, singleLine = true)
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Единица измерения") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && (quantity.toDoubleOrNull() ?: 0.0) > 0.0 && unit.isNotBlank(),
                onClick = { onSave(name.trim(), quantity.toDoubleOrNull() ?: 1.0, unit.trim()) }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun ZoneCard(zone: StorageZone, count: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().height(174.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Tile),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(modifier = Modifier.background(Paper, RoundedCornerShape(14.dp)).padding(11.dp)) {
                Icon(imageVector = zone.icon, contentDescription = null, tint = Accent)
            }
            Column {
                Text(zone.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(zone.subtitle, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
                Text("$count предметов", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
