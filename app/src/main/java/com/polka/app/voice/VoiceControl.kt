package com.polka.app.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.polka.app.data.InventoryDao
import com.polka.app.data.InventoryItem
import com.polka.app.data.PurchaseRecord
import com.polka.app.data.StockMovement
import com.polka.app.data.ShoppingListItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val VoiceAccent = Color(0xFF66765D)
private val VoiceInk = Color(0xFF343B30)
private val VoiceMuted = Color(0xFF727A6E)
private val storageZones = listOf("Холодильник", "Аптечка", "Ванная", "Гараж")

@Composable
fun VoiceControl(dao: InventoryDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var includePrice by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Нажми и скажи, что нужно добавить") }
    var pendingCommand by remember { mutableStateOf<ParsedAddCommand?>(null) }
    var selectedZone by remember { mutableStateOf<String?>(null) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
    }

    DisposableEffect(recognizer, dao) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) { status = "Слушаю тебя…" }
            override fun onBeginningOfSpeech() { status = "Говори команду…" }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { status = "Обрабатываю…" }
            override fun onError(error: Int) {
                status = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Не разобрал фразу. Попробуй ещё раз."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Распознавание занято. Повтори чуть позже."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нужно разрешение на микрофон."
                    else -> "Не удалось распознать речь. Попробуй ещё раз."
                }
            }
            override fun onResults(results: android.os.Bundle?) {
                val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (phrase.isNullOrBlank()) {
                    status = "Не расслышал команду."
                    return
                }
                val command = VoiceCommandParser.parseAddCommand(phrase)
                if (command == null) {
                    pendingCommand = null
                    status = "Услышал: «$phrase». Попробуй: «Добавь литр молока за 100 рублей»."
                    return
                }
                if (command.action == "QUERY") {
                    scope.launch {
                        val matches = dao.search(command.itemName).first()
                        status = if (matches.isEmpty()) "Не нашёл товар «${command.itemName}»."
                        else matches.joinToString(" · ") { "${it.name}: ${formatVoiceQuantity(it.quantity)} ${it.unit} (${it.zone})" }
                    }
                    pendingCommand = null
                    return
                }
                pendingCommand = command
                includePrice = command.action == "ADD" && command.totalPrice != null
                priceText = command.totalPrice?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: ""
                selectedZone = if (command.action == "SHOPPING") "__SHOPPING__" else (command.sourceZone ?: command.zone)
                status = "Проверь, правильно ли я понял команду."
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
        })
        onDispose {
            recognizer?.cancel()
            recognizer?.destroy()
        }
    }

    fun startListening() {
        pendingCommand = null
        if (recognizer == null) status = "На устройстве не найден сервис распознавания речи."
        else {
            status = "Подключаю микрофон…"
            recognizer.startListening(speechIntent)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else status = "Без доступа к микрофону голосовой ввод не работает."
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(status, color = VoiceMuted, fontSize = 12.sp)
    Card(
        modifier = Modifier.size(72.dp),
        shape = CircleShape,
        colors = CardDefaults.cardColors(containerColor = VoiceAccent),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().clickable {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = "Голосовой ввод", tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }

    pendingCommand?.let { command ->
                Card(
                    modifier = Modifier.fillMaxWidth().imePadding(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAF4)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        when (command.action) {
                            "SHOPPING" -> "В список покупок: ${command.itemName} · ${formatVoiceQuantity(command.quantity)} ${command.unit}"
                            "CONSUME" -> "Списать: ${command.itemName} · ${formatVoiceQuantity(command.quantity)} ${command.unit}"
                            "DELETE" -> "Удалить из ${command.zone ?: "выбранного раздела"}: ${command.itemName}"
                            "TRANSFER" -> "Перенести: ${command.itemName} · ${formatVoiceQuantity(command.quantity)} ${command.unit} в ${command.destinationZone}"
                            else -> "Добавить: ${command.itemName} · ${formatVoiceQuantity(command.quantity)} ${command.unit}"
                        },
                        color = VoiceInk, fontWeight = FontWeight.Bold, fontSize = 15.sp
                    )
                    if (command.action == "ADD") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Добавить цену", color = VoiceInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Switch(checked = includePrice, onCheckedChange = { includePrice = it })
                        }
                        if (includePrice) {
                            OutlinedTextField(
                                value = priceText,
                                onValueChange = { value -> priceText = value.filter { it.isDigit() || it == '.' || it == ',' } },
                                label = { Text("Сумма покупки, ₽", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                            )

                        }
                    }
                    if (selectedZone == null) {
                        Text("Выбери место хранения:", color = VoiceInk, fontSize = 15.sp)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            storageZones.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { zone ->
                                        OutlinedButton(onClick = { selectedZone = zone; status = "Выбрано место: $zone. Нажми «Внести» для подтверждения." }, modifier = Modifier.weight(1f)) {
                                            Text(zone, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (command.action != "SHOPPING") {
                        Text("Место: $selectedZone", color = VoiceMuted, fontSize = 14.sp)
                    }
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = selectedZone != null || command.action == "SHOPPING",
                            onClick = {
                                scope.launch {
                                    if (command.action == "ADD" && includePrice && (priceText.replace(',', '.').toDoubleOrNull() ?: 0.0) <= 0.0) {
                                        status = "Укажи сумму покупки в рублях."
                                        return@launch
                                    }
                                    if (command.action == "SHOPPING") {
                                        dao.insertShoppingItem(ShoppingListItem(
                                            name = command.itemName, quantity = command.quantity, unit = command.unit
                                        ))
                                        status = "Добавлено в список покупок: ${command.itemName}."
                                        pendingCommand = null
                                        return@launch
                                    }
                                    val zone = selectedZone ?: run { status = "Сначала выбери раздел хранения."; return@launch }
                                    when (command.action) {
                                        "DELETE" -> {
                                            val zoneItems = dao.getItemsInZone(zone)
                                            val requested = normalizeForVoiceMatch(command.itemName)
                                            val exact = zoneItems.firstOrNull {
                                                normalizeForVoiceMatch(it.name) == requested
                                            }
                                            val closeMatches = if (exact == null) zoneItems.filter {
                                                voiceEditDistanceAtMostOne(normalizeForVoiceMatch(it.name), requested)
                                            } else emptyList()
                                            val existing = exact ?: closeMatches.singleOrNull()
                                            when {
                                                existing != null -> {
                                                    dao.insertMovement(StockMovement(
                                                        itemId = existing.id, itemName = existing.name, type = "DELETE",
                                                        quantity = existing.quantity, unit = existing.unit,
                                                        fromZone = zone, toZone = null
                                                    ))
                                                    dao.delete(existing)
                                                    status = "Удалено из «$zone»: ${existing.name}."
                                                }
                                                closeMatches.size > 1 -> {
                                                    status = "Нашёл несколько похожих названий. Уточни название товара."
                                                }
                                                else -> {
                                                    status = "Не нашёл «${command.itemName}» в «$zone». Проверь название в списке."
                                                }
                                            }
                                        }
                                        "CONSUME" -> {
                                            val existing = dao.findMatching(command.itemName, zone, command.unit)
                                            if (existing == null) {
                                                status = "Не нашёл ${command.itemName} в зоне «$zone»."
                                            } else if (existing.quantity < command.quantity) {
                                                status = "Недостаточно запаса: есть ${formatVoiceQuantity(existing.quantity)} ${existing.unit}."
                                            } else {
                                                val remaining = existing.quantity - command.quantity
                                                dao.updateQuantity(existing.id, remaining)
                                                dao.insertMovement(StockMovement(
                                                    itemId = existing.id, itemName = existing.name, type = "CONSUME",
                                                    quantity = command.quantity, unit = command.unit,
                                                    fromZone = zone, toZone = zone
                                                ))
                                                status = "Списано. Осталось ${formatVoiceQuantity(remaining)} ${existing.unit}."
                                            }
                                        }
                                        "TRANSFER" -> {
                                            val destination = command.destinationZone
                                            val source = dao.findMatching(command.itemName, zone, command.unit)
                                            if (destination == null || source == null) {
                                                status = "Не удалось найти товар или место перемещения."
                                            } else if (source.quantity < command.quantity) {
                                                status = "Недостаточно запаса для перемещения."
                                            } else {
                                                val target = dao.findMatching(command.itemName, destination, command.unit)
                                                val remaining = source.quantity - command.quantity
                                                if (remaining <= 0.000001) {
                                                    if (target == null) dao.moveItem(source.id, destination)
                                                    else {
                                                        val oldCost = target.unitCost
                                                        val addCost = source.unitCost
                                                        val mergedCost = when {
                                                            addCost == null -> oldCost
                                                            oldCost == null -> addCost
                                                            else -> ((target.quantity * oldCost) + (command.quantity * addCost)) / (target.quantity + command.quantity)
                                                        }
                                                        dao.addPurchasedQuantity(target.id, command.quantity, mergedCost)
                                                        dao.delete(source)
                                                    }
                                                } else {
                                                    dao.updateQuantity(source.id, remaining)
                                                    if (target == null) {
                                                        dao.insert(InventoryItem(
                                                            name = source.name, quantity = command.quantity, unit = source.unit,
                                                            zone = destination, expiresAt = source.expiresAt, note = source.note,
                                                            unitCost = source.unitCost
                                                        ))
                                                    } else {
                                                        val oldCost = target.unitCost
                                                        val addCost = source.unitCost
                                                        val mergedCost = when {
                                                            addCost == null -> oldCost
                                                            oldCost == null -> addCost
                                                            else -> ((target.quantity * oldCost) + (command.quantity * addCost)) / (target.quantity + command.quantity)
                                                        }
                                                        dao.addPurchasedQuantity(target.id, command.quantity, mergedCost)
                                                    }
                                                }
                                                dao.insertMovement(StockMovement(
                                                    itemId = source.id, itemName = source.name, type = "TRANSFER",
                                                    quantity = command.quantity, unit = source.unit,
                                                    fromZone = zone, toZone = destination
                                                ))
                                                status = "Перемещено в «$destination»."
                                            }
                                        }
                                        else -> {
                                            val price = if (includePrice) priceText.replace(',', '.').toDoubleOrNull() else null
                                            val existing = dao.findMatching(command.itemName, zone, command.unit)
                                            val oldQty = existing?.quantity ?: 0.0
                                            val oldUnitCost = existing?.unitCost
                                            val newUnitPrice = price?.div(command.quantity)
                                            val weightedCost = when {
                                                newUnitPrice == null -> oldUnitCost
                                                oldQty <= 0.0 || oldUnitCost == null -> newUnitPrice
                                                else -> ((oldQty * oldUnitCost) + (command.quantity * newUnitPrice)) / (oldQty + command.quantity)
                                            }
                                            val itemId = if (existing == null) {
                                                dao.insert(InventoryItem(
                                                    name = command.itemName, quantity = command.quantity, unit = command.unit,
                                                    zone = zone, unitCost = newUnitPrice
                                                ))
                                            } else {
                                                dao.addPurchasedQuantity(existing.id, command.quantity, weightedCost)
                                                existing.id
                                            }
                                            if (price != null && price > 0.0) {
                                                dao.insertPurchase(PurchaseRecord(
                                                    itemName = command.itemName, quantity = command.quantity, unit = command.unit,
                                                    totalPrice = price, unitPrice = price / command.quantity, zone = zone
                                                ))
                                            }
                                            dao.insertMovement(StockMovement(
                                                itemId = itemId, itemName = command.itemName, type = "ADD",
                                                quantity = command.quantity, unit = command.unit,
                                                fromZone = null, toZone = zone
                                            ))
                                            status = if (price != null && price > 0.0) "Добавлено. Покупка записана: ${formatMoney(price)}."
                                            else "Добавлено: ${command.itemName}."
                                        }
                                    }
                                    pendingCommand = null
                                }
                            }
                        ) { Text("Внести", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {

                        OutlinedButton(
                            onClick = {
                                pendingCommand = null
                                status = "Отменено. Ничего не добавлено."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Отмена", fontSize = 12.sp) }
                    }
                }
                }
            }
    }
}

private fun formatVoiceQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

private fun formatMoney(value: Double): String =
    String.format(java.util.Locale.getDefault(), "%.2f ₽", value).replace(",00 ₽", " ₽")


private fun normalizeForVoiceMatch(value: String): String =
    value.lowercase().replace("ё", "е").trim().replace(Regex("\\s+"), " ")

private fun voiceEditDistanceAtMostOne(first: String, second: String): Boolean {
    if (kotlin.math.abs(first.length - second.length) > 1) return false
    var i = 0
    var j = 0
    var edits = 0
    while (i < first.length && j < second.length) {
        if (first[i] == second[j]) {
            i++
            j++
        } else {
            edits++
            if (edits > 1) return false
            if (first.length > second.length) i++
            else if (second.length > first.length) j++
            else { i++; j++ }
        }
    }
    if (i < first.length || j < second.length) edits++
    return edits <= 1
}
