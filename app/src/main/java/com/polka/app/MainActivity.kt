package com.polka.app

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.RadioButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import com.polka.app.data.InventoryDao
import com.polka.app.data.InventoryItem
import com.polka.app.data.ShoppingListItem
import com.polka.app.data.StockMovement
import com.polka.app.data.PolkaDatabase
import com.polka.app.voice.VoiceControl
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Paper = Color(0xFFEEF0E5)
private val Ink = Color(0xFF343B30)
private val Muted = Color(0xFF7C8375)
private val Tile = Color(0xFFF9FAF4)
private val Accent = Color(0xFF788568)
private val AccentDeep = Color(0xFF59664D)
private val GlassLine = Color(0xFFFFFFFF).copy(alpha = 0.82f)
private val Warning = Color(0xFFB7834F)
private val Danger = Color(0xFFB56D62)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = PolkaDatabase.getInstance(applicationContext).inventoryDao()
        val prefs = getSharedPreferences("polka_preferences", MODE_PRIVATE)
        setContent {
            var fontScale by remember { mutableStateOf(prefs.getFloat("font_scale", 1.15f)) }
            var themeName by remember { mutableStateOf(prefs.getString("theme", "Оливковая") ?: "Оливковая") }
            val baseDensity = LocalDensity.current
            val dark = themeName == "Тёмная"
            val primaryColor = when (themeName) {
                "Мятная" -> Color(0xFF527C70)
                "Тёмная" -> Color(0xFFB7C99D)
                else -> Accent
            }
            val backgroundColor = when (themeName) {
                "Мятная" -> Color(0xFFE8F1EC)
                "Тёмная" -> Color(0xFF20251F)
                else -> Paper
            }
            val surfaceColor = when (themeName) {
                "Мятная" -> Color(0xFFF6FBF7)
                "Тёмная" -> Color(0xFF30382F)
                else -> Tile
            }
            val textColor = if (dark) Color(0xFFF1F3EA) else Ink
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale)) {
                MaterialTheme(
                    colorScheme = lightColorScheme(
                        primary = primaryColor,
                        onPrimary = if (dark) Color(0xFF20251F) else Color.White,
                        background = backgroundColor,
                        surface = surfaceColor,
                        onSurface = textColor,
                        secondary = primaryColor,
                        surfaceVariant = if (dark) Color(0xFF414B3F) else Color(0xFFE5E9DA)
                    )
                ) {
                    PolkaHome(
                        dao = dao,
                        fontScale = fontScale,
                        themeName = themeName,
                        onFontScaleChange = { fontScale = it; prefs.edit().putFloat("font_scale", it).apply() },
                        onThemeChange = { themeName = it; prefs.edit().putString("theme", it).apply() }
                    )
                }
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
private fun PolkaHome(dao: InventoryDao, fontScale: Float, themeName: String, onFontScaleChange: (Float) -> Unit, onThemeChange: (String) -> Unit) {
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
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var pendingDelete by remember { mutableStateOf<InventoryItem?>(null) }
    var showCostAnalytics by remember { mutableStateOf(false) }
    var showShoppingList by remember { mutableStateOf(false) }
    var showExpiryList by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingMove by remember { mutableStateOf<InventoryItem?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    // Keep the app on its home screen; use Android's back gesture for in-app navigation.
    BackHandler(enabled = true) {
        when {
            showSettings -> showSettings = false
            showAddDialog -> showAddDialog = false
            editingItem != null -> editingItem = null
            pendingDelete != null -> pendingDelete = null
            pendingMove != null -> pendingMove = null
            showCostAnalytics -> showCostAnalytics = false
            showShoppingList -> showShoppingList = false
            showExpiryList -> showExpiryList = false
            selectedZone != null -> selectedZone = null
            else -> Unit
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Paper) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("полка", color = Ink, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
                    Text("ДОМ · ЗАПАСЫ · ПОРЯДОК", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                }
                if (selectedZone != null) {
                    Text(
                        "← Назад",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { selectedZone = null }.padding(8.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Настройки", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))

            if (selectedZone == null) {
                Text("Ваше пространство", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                val soonCount = allItems.count { it.expiresAt != null && isWithinDays(it.expiresAt, 7) && !isExpired(it.expiresAt) }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { showExpiryList = true },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE1E7D5)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Всего позиций", color = Muted, fontSize = 11.sp)
                            Text(allItems.size.toString(), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Скоро истекает", color = Muted, fontSize = 11.sp)
                            Text(soonCount.toString(), color = if (soonCount > 0) Warning else Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Поиск по всем запасам") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { showCostAnalytics = true }, modifier = Modifier.weight(1f)) {
                        Text("Аналитика", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { showShoppingList = true }, modifier = Modifier.weight(1f)) {
                        Text("Покупки", fontSize = 12.sp)
                    }
                }
                if (searchQuery.isNotBlank()) {
                    val results = allItems.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
                    if (results.isEmpty()) {
                        Text("Ничего не найдено", color = Muted, fontSize = 13.sp)
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(results, key = { it.id }) { item ->
                                InventoryItemCard(
                                    item = item,
                                    onEdit = { editingItem = item },
                                    onDelete = { pendingDelete = item },
                                    onMove = { pendingMove = item },
                                    onQuantityChange = { newQuantity ->
                                        scope.launch {
                                            val delta = newQuantity - item.quantity
                                            dao.updateQuantity(item.id, newQuantity.coerceAtLeast(0.0))
                                            if (delta != 0.0) dao.insertMovement(
                                                StockMovement(itemId = item.id, itemName = item.name,
                                                    type = if (delta < 0) "CONSUME" else "ADJUST",
                                                    quantity = kotlin.math.abs(delta), unit = item.unit,
                                                    fromZone = item.zone, toZone = item.zone)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 8.dp),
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
                }
                VoiceControl(dao)
            } else {
                val zoneItems = allItems.filter { it.zone == selectedZone }
                val expiringSoon = zoneItems.count { it.expiresAt != null && isWithinDays(it.expiresAt, 7) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(selectedZone!!, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${zoneItems.size} позиций" + if (expiringSoon > 0) " · скоро истекает: $expiringSoon" else "",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                    TextButton(onClick = { showAddDialog = true }) { Text("+ Добавить") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ZoneScene(zoneName = selectedZone!!, itemCount = zoneItems.size)
                Spacer(modifier = Modifier.height(12.dp))
                if (zoneItems.isEmpty()) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Здесь пока пусто", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("Добавь первый предмет вручную или голосом.", color = Muted, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(onClick = { showAddDialog = true }) { Text("Добавить предмет") }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(zoneItems, key = { it.id }) { item ->
                            InventoryItemCard(
                                item = item,
                                onEdit = { editingItem = item },
                                onDelete = { pendingDelete = item },
                                onMove = { pendingMove = item },
                                onQuantityChange = { newQuantity ->
                                    scope.launch {
                                        val delta = newQuantity - item.quantity
                                        dao.updateQuantity(item.id, newQuantity.coerceAtLeast(0.0))
                                        if (delta != 0.0) dao.insertMovement(
                                            StockMovement(itemId = item.id, itemName = item.name,
                                                type = if (delta < 0) "CONSUME" else "ADJUST",
                                                quantity = kotlin.math.abs(delta), unit = item.unit,
                                                fromZone = item.zone, toZone = item.zone)
                                        )
                                    }
                                }
                            )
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
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Настройки") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Размер шрифта", fontWeight = FontWeight.SemiBold)
                    listOf("Обычный" to 1.0f, "Крупный" to 1.15f, "Очень крупный" to 1.3f, "Максимальный" to 1.5f).forEach { (label, value) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onFontScaleChange(value) }) {
                            RadioButton(selected = fontScale == value, onClick = { onFontScaleChange(value) })
                            Text(label)
                        }
                    }
                    Text("Цвет приложения", fontWeight = FontWeight.SemiBold)
                    listOf("Оливковая", "Мятная", "Тёмная").forEach { name ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onThemeChange(name) }) {
                            RadioButton(selected = themeName == name, onClick = { onThemeChange(name) })
                            Text(name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Готово") } }
        )
    }

    if (showAddDialog && selectedZone != null) {
        ItemEditorDialog(
            zone = selectedZone!!,
            item = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, quantity, unit, expiresAt, note ->
                scope.launch {
                    val existing = dao.findMatching(name, selectedZone!!, unit)
                    val newId = if (existing == null) {
                        dao.insert(
                            InventoryItem(
                                name = name, quantity = quantity, unit = unit,
                                zone = selectedZone!!, expiresAt = expiresAt, note = note
                            )
                        )
                    } else {
                        dao.update(existing.copy(
                            quantity = existing.quantity + quantity,
                            expiresAt = expiresAt ?: existing.expiresAt,
                            note = if (note.isNotBlank()) note else existing.note,
                            updatedAt = System.currentTimeMillis()
                        ))
                        existing.id
                    }
                    dao.insertMovement(StockMovement(
                        itemId = newId, itemName = name, type = "ADD", quantity = quantity,
                        unit = unit, fromZone = null, toZone = selectedZone!!
                    ))
                    showAddDialog = false
                }
            }
        )
    }

    editingItem?.let { item ->
        ItemEditorDialog(
            zone = item.zone,
            item = item,
            onDismiss = { editingItem = null },
            onSave = { name, quantity, unit, expiresAt, note ->
                scope.launch {
                    dao.update(
                        item.copy(
                            name = name,
                            quantity = quantity,
                            unit = unit,
                            expiresAt = expiresAt,
                            note = note,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    editingItem = null
                }
            }
        )
    }

    if (showCostAnalytics) {
        CostAnalyticsDialog(dao = dao, onDismiss = { showCostAnalytics = false })
    }

    if (showShoppingList) {
        ShoppingListDialog(dao = dao, onDismiss = { showShoppingList = false })
    }

    if (showExpiryList) {
        ExpiryDialog(items = allItems.filter { it.expiresAt != null }, onDismiss = { showExpiryList = false })
    }

    pendingMove?.let { item ->
        MoveItemDialog(
            item = item,
            onDismiss = { pendingMove = null },
            onMove = { destination ->
                scope.launch {
                    val target = dao.findMatching(item.name, destination, item.unit)
                    if (target == null) {
                        dao.moveItem(item.id, destination)
                    } else {
                        val mergedCost = when {
                            item.unitCost == null -> target.unitCost
                            target.unitCost == null -> item.unitCost
                            else -> ((target.quantity * target.unitCost) + (item.quantity * item.unitCost)) / (target.quantity + item.quantity)
                        }
                        dao.update(target.copy(
                            quantity = target.quantity + item.quantity,
                            unitCost = mergedCost,
                            updatedAt = System.currentTimeMillis()
                        ))
                        dao.delete(item)
                    }
                    dao.insertMovement(
                        StockMovement(itemId = item.id, itemName = item.name, type = "TRANSFER",
                            quantity = item.quantity, unit = item.unit, fromZone = item.zone, toZone = destination)
                    )
                    pendingMove = null
                }
            }
        )
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить предмет?") },
            text = { Text("«${item.name}» будет удалён из зоны «${item.zone}».") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        dao.insertMovement(StockMovement(
                            itemId = item.id, itemName = item.name, type = "REMOVE",
                            quantity = item.quantity, unit = item.unit,
                            fromZone = item.zone, toZone = null
                        ))
                        dao.delete(item)
                    }
                    pendingDelete = null
                }) { Text("Удалить", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun InventoryItemCard(
    item: InventoryItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onQuantityChange: (Double) -> Unit
) {
    val expiryLabel = item.expiresAt?.let { formatDate(it) }
    val expired = item.expiresAt != null && isExpired(item.expiresAt)
    val expiringSoon = item.expiresAt != null && isWithinDays(item.expiresAt, 7) && !expired

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        colors = CardDefaults.cardColors(containerColor = Tile),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    if (item.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(item.note, color = Muted, fontSize = 12.sp)
                    }
                }
                Row {
                    TextButton(onClick = onMove) { Text("Перенести", color = Accent, fontSize = 11.sp) }
                    TextButton(onClick = onDelete) { Text("Удалить", color = Danger, fontSize = 11.sp) }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "${formatQuantity(item.quantity)} ${item.unit}",
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (expiryLabel != null) {
                        Text(
                            when {
                                expired -> "Срок истёк: $expiryLabel"
                                expiringSoon -> "Скоро истекает: $expiryLabel"
                                else -> "Годен до: $expiryLabel"
                            },
                            color = when {
                                expired -> Danger
                                expiringSoon -> Warning
                                else -> Muted
                            },
                            fontSize = 11.sp
                        )
                    }
                    if (item.unitCost != null) {
                        Text(
                            "Оценка стоимости: ${formatMoney(item.unitCost * item.quantity)}",
                            color = Accent,
                            fontSize = 11.sp
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { onQuantityChange((item.quantity - 1.0).coerceAtLeast(0.0)) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) { Text("−", fontSize = 18.sp) }
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = { onQuantityChange(item.quantity + 1.0) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) { Text("+", fontSize = 18.sp) }
                }
            }
            Text("Нажми на карточку, чтобы изменить данные", color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ItemEditorDialog(
    zone: String,
    item: InventoryItem?,
    onDismiss: () -> Unit,
    onSave: (String, Double, String, Long?, String) -> Unit
) {
    val context = LocalContext.current
    var name by remember(item?.id) { mutableStateOf(item?.name.orEmpty()) }
    var quantity by remember(item?.id) { mutableStateOf(item?.quantity?.let { formatQuantity(it) } ?: "1") }
    var unit by remember(item?.id) { mutableStateOf(item?.unit ?: "шт.") }
    var note by remember(item?.id) { mutableStateOf(item?.note.orEmpty()) }
    var expiresAt by remember(item?.id) { mutableStateOf(item?.expiresAt) }
    val parsedQuantity = quantity.replace(',', '.').toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "Новый предмет" else "Изменить предмет") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Место хранения: $zone", color = Muted, fontSize = 12.sp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Количество") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Единица измерения") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Заметка (необязательно)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val initial = Calendar.getInstance().apply {
                            timeInMillis = expiresAt ?: System.currentTimeMillis()
                        }
                        DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                expiresAt = Calendar.getInstance().apply {
                                    set(year, month, day, 12, 0, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                            },
                            initial.get(Calendar.YEAR),
                            initial.get(Calendar.MONTH),
                            initial.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(expiresAt?.let { "Годен до: ${formatDate(it)}" } ?: "Указать срок годности")
                }
                if (expiresAt != null) {
                    TextButton(onClick = { expiresAt = null }) {
                        Text("Убрать срок годности", color = Muted)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && parsedQuantity != null && parsedQuantity > 0.0 && unit.isNotBlank(),
                onClick = {
                    onSave(name.trim(), parsedQuantity ?: 1.0, unit.trim(), expiresAt, note.trim())
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun ZoneCard(zone: StorageZone, count: Int, onClick: () -> Unit) {
    val tones = when (zone.title) {
        "Холодильник" -> listOf(Color(0xFFF8F5EA), Color(0xFFE7EBDD))
        "Аптечка" -> listOf(Color(0xFFF7F7EE), Color(0xFFE5EBDD))
        "Ванная" -> listOf(Color(0xFFF2F7F1), Color(0xFFDCE9E1))
        else -> listOf(Color(0xFFF5F1E8), Color(0xFFE5DED0))
    }
    Card(
        modifier = Modifier.fillMaxWidth().height(184.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .background(Brush.linearGradient(tones), RoundedCornerShape(28.dp))
                .border(1.2.dp, GlassLine, RoundedCornerShape(28.dp))
                .padding(horizontal = 13.dp, vertical = 10.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                when (zone.title) {
                    "Холодильник" -> {
                        val left = cx - w * 0.19f
                        val top = h * 0.05f
                        val fridgeW = w * 0.38f
                        val fridgeH = h * 0.88f
                        drawRoundRect(Color(0xFFB64E43), Offset(left, top), Size(fridgeW, fridgeH), CornerRadius(22f))
                        drawRoundRect(Color(0xFFD56A5A), Offset(left + 5f, top + 5f), Size(fridgeW - 10f, fridgeH - 10f), CornerRadius(18f))
                        drawLine(Color(0xFF8F3934), Offset(cx, top + 5f), Offset(cx, top + fridgeH - 5f), 4f)
                        drawLine(Color(0xFFFFE6D7), Offset(left + fridgeW * 0.83f, top + 28f), Offset(left + fridgeW * 0.83f, top + fridgeH * 0.39f), 5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(Color(0xFFFFE6D7), Offset(left + fridgeW * 0.83f, top + fridgeH * 0.57f), Offset(left + fridgeW * 0.83f, top + fridgeH * 0.82f), 5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawRoundRect(Color(0xFFFFF8E8), Offset(left + fridgeW * 0.12f, top + fridgeH * 0.68f), Size(fridgeW * 0.22f, fridgeH * 0.12f), CornerRadius(5f))
                        drawCircle(Color(0xFF9EB69B), 8f, Offset(left + fridgeW * 0.58f, top + fridgeH * 0.73f))
                    }
                    "Аптечка" -> {
                        val boxW = w * 0.58f
                        val boxH = h * 0.72f
                        val left = cx - boxW / 2f
                        val top = h * 0.16f
                        drawRoundRect(Color(0xFFB8C8B2), Offset(left - 7f, top + 8f), Size(boxW + 14f, boxH + 10f), CornerRadius(24f))
                        drawRoundRect(Color(0xFFFFFEF7), Offset(left, top), Size(boxW, boxH), CornerRadius(20f))
                        drawRoundRect(Color(0xFFE8EBDD), Offset(left + 8f, top + 8f), Size(boxW - 16f, boxH - 16f), CornerRadius(15f))
                        drawRoundRect(Color(0xFFB85E58), Offset(cx - 8f, top + boxH * 0.25f), Size(16f, boxH * 0.5f), CornerRadius(4f))
                        drawRoundRect(Color(0xFFB85E58), Offset(cx - boxW * 0.22f, top + boxH * 0.43f), Size(boxW * 0.44f, 16f), CornerRadius(4f))
                        drawRoundRect(Color(0xFF9EB69B), Offset(left + boxW * 0.12f, top + boxH * 0.77f), Size(boxW * 0.22f, 9f), CornerRadius(8f))
                        drawRoundRect(Color(0xFFE7C98E), Offset(left + boxW * 0.42f, top + boxH * 0.77f), Size(boxW * 0.28f, 9f), CornerRadius(8f))
                    }
                    "Ванная" -> {
                        val mirrorW = w * 0.46f
                        val mirrorH = h * 0.57f
                        drawRoundRect(Color(0xFFB8D0C6), Offset(cx - mirrorW / 2f, h * 0.05f), Size(mirrorW, mirrorH), CornerRadius(22f))
                        drawRoundRect(Color(0xFFEAF4EF), Offset(cx - mirrorW / 2f + 6f, h * 0.05f + 6f), Size(mirrorW - 12f, mirrorH - 12f), CornerRadius(18f))
                        drawRoundRect(Color(0xFFB7A58D), Offset(cx - w * 0.32f, h * 0.66f), Size(w * 0.64f, h * 0.22f), CornerRadius(12f))
                        drawRoundRect(Color(0xFFF8F7EF), Offset(cx - w * 0.25f, h * 0.59f), Size(w * 0.5f, h * 0.13f), CornerRadius(18f))
                        drawRoundRect(Color(0xFF7FA99A), Offset(cx - w * 0.24f, h * 0.37f), Size(w * 0.12f, h * 0.24f), CornerRadius(7f))
                        drawRoundRect(Color(0xFFD7B98D), Offset(cx + w * 0.10f, h * 0.43f), Size(w * 0.13f, h * 0.18f), CornerRadius(7f))
                        drawRoundRect(Color(0xFF9FB9AF), Offset(cx + w * 0.27f, h * 0.48f), Size(w * 0.09f, h * 0.13f), CornerRadius(6f))
                    }
                    else -> {
                        val doorW = w * 0.66f
                        val doorH = h * 0.70f
                        val left = cx - doorW / 2f
                        val top = h * 0.12f
                        drawRoundRect(Color(0xFF59645D), Offset(left - 9f, top - 4f), Size(doorW + 18f, doorH + 15f), CornerRadius(12f))
                        drawRoundRect(Color(0xFFB8B8A7), Offset(left, top), Size(doorW, doorH), CornerRadius(8f))
                        for (i in 1..4) {
                            val y = top + doorH * i / 5f
                            drawLine(Color(0xFF737E75), Offset(left + 7f, y), Offset(left + doorW - 7f, y), 4f)
                        }
                        drawRoundRect(Color(0xFF8B765B), Offset(left - 20f, top + doorH * 0.52f), Size(15f, doorH * 0.43f), CornerRadius(4f))
                        drawRoundRect(Color(0xFF8B765B), Offset(left + doorW + 5f, top + doorH * 0.52f), Size(15f, doorH * 0.43f), CornerRadius(4f))
                        drawCircle(Color(0xFFE0C99F), 7f, Offset(left + doorW * 0.82f, top + doorH * 0.84f))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(zone.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(zone.subtitle, color = Muted, fontSize = 10.sp, maxLines = 1)
                }
                Text("$count", color = AccentDeep, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ZoneScene(zoneName: String, itemCount: Int) {
    var isOpen by remember(zoneName) { mutableStateOf(false) }
    val reveal by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        label = "zone-opening"
    )
    val scene = when (zoneName) {
        "Холодильник" -> Triple(Color(0xFF8F3934), Color(0xFFB94D43), "КУХНЯ · ХОЛОД")
        "Гараж" -> Triple(Color(0xFF414B49), Color(0xFF788078), "WORKSHOP · GARAGE")
        "Аптечка" -> Triple(Color(0xFFE7E9DE), Color(0xFFB7C7B4), "ЗДОРОВЬЕ · УХОД")
        else -> Triple(Color(0xFFDCE8E2), Color(0xFF9FBDB2), "ВАННАЯ · УХОД")
    }
    Card(
        modifier = Modifier.fillMaxWidth().height(218.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = scene.first),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
                .background(Brush.linearGradient(listOf(scene.first, scene.second)))
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.align(Alignment.TopStart)) {
                Text(scene.third, color = Color.White.copy(alpha = 0.78f), fontSize = 9.sp, letterSpacing = 2.sp)
                Text(
                    when (zoneName) {
                        "Холодильник" -> "Свежие запасы"
                        "Гараж" -> "Твоя мастерская"
                        "Аптечка" -> "Домашняя аптечка"
                        else -> "Пространство ухода"
                    },
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold
                )
            }
            when (zoneName) {
                "Холодильник" -> {
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).width(158.dp).height(132.dp)
                            .background(Color(0xFF4D5550), RoundedCornerShape(13.dp))
                            .border(3.dp, Color(0xFFE7D8C8), RoundedCornerShape(13.dp))
                            .padding(9.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            repeat(3) { shelf ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(27.dp)
                                        .background(Color(0xFFECE9DD).copy(alpha = 0.92f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(4) { n ->
                                        Box(
                                            modifier = Modifier.weight(1f).fillMaxSize()
                                                .background(
                                                    listOf(Color(0xFFE7C77C), Color(0xFF9FB68A), Color(0xFFD78E72), Color(0xFFE8E3D3))[(shelf + n) % 4],
                                                    RoundedCornerShape(4.dp)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).offset(x = (-37 * reveal).dp)
                            .width(76.dp).height(126.dp)
                            .background(Color(0xFFB93F37), RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                    ) {
                        Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).width(4.dp).height(43.dp).background(Color(0xFFFFD8C7), RoundedCornerShape(4.dp)))
                    }
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).offset(x = (37 * reveal).dp)
                            .width(76.dp).height(126.dp)
                            .background(Color(0xFF9F332E), RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                    ) {
                        Box(Modifier.align(Alignment.CenterStart).padding(start = 8.dp).width(4.dp).height(43.dp).background(Color(0xFFFFD8C7), RoundedCornerShape(4.dp)))
                    }
                }
                "Гараж" -> {
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).width(208.dp).height(122.dp)
                            .background(Color(0xFF252D2B), RoundedCornerShape(10.dp))
                            .border(3.dp, Color(0xFFC5B99D), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            repeat(3) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    repeat(3) {
                                        Box(Modifier.width(38.dp).height(5.dp).background(Color(0xFFB3A58A), RoundedCornerShape(2.dp)))
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.align(Alignment.TopCenter).offset(y = (-42 * reveal).dp)
                                .fillMaxWidth().height(68.dp).background(Color(0xFF9BA19A), RoundedCornerShape(7.dp))
                                .padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            repeat(4) {
                                Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF626D68), RoundedCornerShape(3.dp)))
                            }
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier.align(Alignment.BottomCenter).width(176.dp).height(122.dp)
                            .background(Color(0xFFE9E6D9), RoundedCornerShape(12.dp))
                            .border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            repeat(3) { shelf ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().weight(1f)
                                        .background(Color(0xFFD0D8C9), RoundedCornerShape(5.dp))
                                        .padding(5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(4) { n ->
                                        Box(
                                            Modifier.weight(1f).fillMaxSize().background(
                                                if (zoneName == "Аптечка") {
                                                    listOf(Color(0xFFF7F5E9), Color(0xFFB85E58), Color(0xFF83A18C), Color.White)[(shelf + n) % 4]
                                                } else {
                                                    listOf(Color(0xFF9DBDB3), Color(0xFFF1E5CF), Color(0xFFB7A58D), Color(0xFFE8F0E9))[(shelf + n) % 4]
                                                },
                                                RoundedCornerShape(4.dp)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            Modifier.align(Alignment.Center).offset(x = (if (isOpen) 92 else 0).dp)
                                .width(78.dp).height(110.dp)
                                .background(scene.second, RoundedCornerShape(8.dp))
                                .border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalAlignment = Alignment.End
            ) {
                Text("$itemCount позиций внутри", color = Color.White.copy(alpha = 0.9f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(5.dp))
                Text(
                    if (isOpen) "Закрыть пространство  ×" else "Открыть пространство  ↗",
                    color = Ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.background(Color(0xFFF8F7EF), RoundedCornerShape(18.dp))
                        .clickable { isOpen = !isOpen }.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun formatQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd(',', '.')

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(timestamp))

private fun startOfToday(): Calendar = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}

private fun isExpired(timestamp: Long): Boolean {
    return timestamp < startOfToday().timeInMillis
}

private fun isWithinDays(timestamp: Long, days: Int): Boolean {
    val startToday = startOfToday()
    val startLimit = (startToday.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, days)
    }
    startLimit.set(Calendar.HOUR_OF_DAY, 23)
    startLimit.set(Calendar.MINUTE, 59)
    startLimit.set(Calendar.SECOND, 59)
    startLimit.set(Calendar.MILLISECOND, 999)
    return timestamp >= startToday.timeInMillis && timestamp <= startLimit.timeInMillis
}


private fun formatMoney(value: Double): String =
    String.format(Locale.getDefault(), "%.2f ₽", value).replace(",00 ₽", " ₽")


@Composable
private fun ShoppingListDialog(dao: InventoryDao, onDismiss: () -> Unit) {
    val list by dao.observeShoppingList().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("шт.") }
    var purchasedEntry by remember { mutableStateOf<ShoppingListItem?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Список покупок") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Что купить") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity, onValueChange = { quantity = it },
                        label = { Text("Количество") }, modifier = Modifier.weight(1f), singleLine = true
                    )
                    OutlinedTextField(
                        value = unit, onValueChange = { unit = it },
                        label = { Text("Единица") }, modifier = Modifier.weight(1f), singleLine = true
                    )
                }
                Button(
                    enabled = name.isNotBlank() && (quantity.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0 && unit.isNotBlank(),
                    onClick = {
                        scope.launch {
                            dao.insertShoppingItem(
                                ShoppingListItem(
                                    name = name.trim(),
                                    quantity = quantity.replace(',', '.').toDoubleOrNull() ?: 1.0,
                                    unit = unit.trim()
                                )
                            )
                            name = ""
                            quantity = "1"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Добавить в список") }
                Text("Нужно купить: ${list.size}", fontWeight = FontWeight.SemiBold)
                if (list.isEmpty()) {
                    Text("Список пока пуст.", color = Muted, fontSize = 12.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(210.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(list, key = { it.id }) { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                    Text("${formatQuantity(entry.quantity)} ${entry.unit}", color = Muted, fontSize = 11.sp)
                                }
                                TextButton(onClick = { purchasedEntry = entry }) {
                                    Text("В запасы", color = Accent, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )

    purchasedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { purchasedEntry = null },
            title = { Text("Куда положить покупку?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("${entry.name} · ${formatQuantity(entry.quantity)} ${entry.unit}")
                    listOf("Холодильник", "Аптечка", "Ванная", "Гараж").forEach { zone ->
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val existing = dao.findMatching(entry.name, zone, entry.unit)
                                    val id = if (existing == null) {
                                        dao.insert(InventoryItem(name = entry.name, quantity = entry.quantity, unit = entry.unit, zone = zone))
                                    } else {
                                        dao.updateQuantity(existing.id, existing.quantity + entry.quantity)
                                        existing.id
                                    }
                                    dao.insertMovement(StockMovement(
                                        itemId = id, itemName = entry.name, type = "ADD",
                                        quantity = entry.quantity, unit = entry.unit, fromZone = null, toZone = zone
                                    ))
                                    dao.deleteShoppingItem(entry)
                                    purchasedEntry = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(zone) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { purchasedEntry = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun MoveItemDialog(
    item: InventoryItem,
    onDismiss: () -> Unit,
    onMove: (String) -> Unit
) {
    val destinations = listOf("Холодильник", "Аптечка", "Ванная", "Гараж").filter { it != item.zone }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переместить товар") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${item.name} · ${formatQuantity(item.quantity)} ${item.unit}")
                Text("Сейчас: ${item.zone}", color = Muted, fontSize = 12.sp)
                destinations.forEach { destination ->
                    OutlinedButton(onClick = { onMove(destination) }, modifier = Modifier.fillMaxWidth()) {
                        Text(destination)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}


@Composable
private fun ExpiryDialog(items: List<InventoryItem>, onDismiss: () -> Unit) {
    val sorted = items.sortedBy { it.expiresAt }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сроки годности") },
        text = {
            if (sorted.isEmpty()) {
                Text("Пока нет товаров с указанным сроком годности.", color = Muted)
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sorted, key = { it.id }) { item ->
                        val expired = item.expiresAt != null && isExpired(item.expiresAt)
                        val soon = item.expiresAt != null && isWithinDays(item.expiresAt, 7) && !expired
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("${item.quantity} ${item.unit} · ${item.zone}", color = Muted, fontSize = 11.sp)
                            Text(
                                when {
                                    expired -> "Срок истёк: ${formatDate(item.expiresAt!!)}"
                                    soon -> "Скоро истекает: ${formatDate(item.expiresAt!!)}"
                                    else -> "Годен до: ${formatDate(item.expiresAt!!)}"
                                },
                                color = when {
                                    expired -> Danger
                                    soon -> Warning
                                    else -> Muted
                                },
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}
