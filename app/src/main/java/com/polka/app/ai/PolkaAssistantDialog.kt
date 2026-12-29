package com.polka.app.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Dialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.polka.app.data.ShoppingListItem
import com.polka.app.data.StockMovement
import com.polka.app.voice.ParsedAddCommand
import com.polka.app.voice.VoiceCommandParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

private val AssistantInk = Color(0xFF343B30)
private val AssistantMuted = Color(0xFF727A6E)
private val AssistantAccent = Color(0xFF66765D)
private val AssistantPaper = Color(0xFFF9FAF4)
private val AssistantZones = listOf("Холодильник", "Аптечка", "Ванная", "Гараж")

private data class AssistantLine(val fromUser: Boolean, val text: String)

@Composable
fun PolkaAssistantDialog(dao: InventoryDao, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inventory by dao.observeAll().collectAsState(initial = emptyList())
    val messages = remember {
        mutableStateListOf(
            AssistantLine(false, "Привет! Я Полка. Могу проверить запасы, добавить товар или записать покупку. Простые команды работают и без интернета.")
        )
    }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Можно написать или нажать на микрофон.") }
    var pendingAction by remember { mutableStateOf<PolkaAiAction?>(null) }
    var selectedZone by remember { mutableStateOf<String?>(null) }
    var listening by remember { mutableStateOf(false) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) { listening = true; status = "Слушаю…" }
            override fun onBeginningOfSpeech() { status = "Говори команду…" }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { listening = false; status = "Речь распознана." }
            override fun onError(error: Int) {
                listening = false
                status = if (error == SpeechRecognizer.ERROR_NO_MATCH) "Не разобрал фразу. Попробуй ещё раз."
                else "Не удалось распознать речь. Можно написать команду."
            }
            override fun onResults(results: android.os.Bundle?) {
                listening = false
                val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!phrase.isNullOrBlank()) {
                    input = phrase
                    status = "Проверь текст и нажми отправить."
                } else status = "Не расслышал команду."
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
        })
        onDispose {
            recognizer?.cancel()
            recognizer?.destroy()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (recognizer != null) {
                listening = true
                recognizer.startListening(speechIntent)
            } else status = "На устройстве нет сервиса распознавания речи."
        } else status = "Для голосового ввода нужно разрешение на микрофон."
    }

    fun addReply(text: String) {
        messages.add(AssistantLine(false, text))
    }

    fun showLocalQuery(command: ParsedAddCommand) {
        scope.launch {
            val matches = dao.search(command.itemName).first()
            addReply(
                if (matches.isEmpty()) "Не нашёл «${command.itemName}» в запасах."
                else matches.joinToString("\n") {
                    "• ${it.name}: ${formatAssistantQuantity(it.quantity)} ${it.unit} — ${it.zone}"
                }
            )
        }
    }

    fun sendMessage() {
        val message = input.trim()
        if (message.isBlank() || busy) return
        input = ""
        messages.add(AssistantLine(true, message))
        pendingAction = null
        selectedZone = null

        val local = VoiceCommandParser.parseAddCommand(message)
        if (local != null) {
            when (local.action) {
                "QUERY" -> {
                    status = "Проверяю локальные запасы…"
                    showLocalQuery(local)
                }
                "DELETE" -> addReply("Удаление пока выполняется вручную — открой нужную зону и удали позицию.")
                "ADD", "SHOPPING", "TRANSFER", "CONSUME" -> {
                    pendingAction = local.toAssistantAction()
                    addReply("Понял команду. Проверь действие ниже и подтверди внесение.")
                }
                else -> addReply("Эту команду пока лучше выполнить вручную.")
            }
            return
        }

        busy = true
        status = "Подключаю онлайн-помощника…"
        scope.launch {
            try {
                val snapshot = inventory.map {
                    PolkaAiItem(it.name, it.quantity, it.unit, it.zone)
                }
                val answer = PolkaAiClient.ask(context, message, snapshot)
                addReply(answer.reply)
                val action = answer.action
                if (action?.type == "QUERY") {
                    val query = ParsedAddCommand(action.itemName, action.quantity, action.unit, action.zone, action = "QUERY")
                    showLocalQuery(query)
                } else if (action != null) {
                    pendingAction = action
                    selectedZone = action.zone ?: action.sourceZone
                }
                status = "Онлайн-помощник ответил."
            } catch (error: Exception) {
                addReply(error.message ?: "Не удалось связаться с онлайн-помощником. Простые команды продолжают работать офлайн.")
                status = "Можно продолжить простыми командами без интернета."
            } finally {
                busy = false
            }
        }
    }

    fun confirmAction() {
        val action = pendingAction ?: return
        val zone = action.zone ?: selectedZone
        scope.launch {
            try {
                when (action.type) {
                    "ADD" -> {
                        if (zone == null || zone !in AssistantZones) {
                            status = "Сначала выбери место хранения."
                            return@launch
                        }
                        val existing = dao.findMatching(action.itemName, zone!!, action.unit)
                        val itemId = if (existing == null) {
                            dao.insert(InventoryItem(
                                name = action.itemName,
                                quantity = action.quantity,
                                unit = action.unit,
                                zone = zone
                            ))
                        } else {
                            dao.update(existing.copy(
                                quantity = existing.quantity + action.quantity,
                                updatedAt = System.currentTimeMillis()
                            ))
                            existing.id
                        }
                        dao.insertMovement(StockMovement(
                            itemId = itemId,
                            itemName = action.itemName,
                            type = "ADD",
                            quantity = action.quantity,
                            unit = action.unit,
                            fromZone = null,
                            toZone = zone
                        ))
                        addReply("Добавлено: ${action.itemName} · ${formatAssistantQuantity(action.quantity)} ${action.unit} — ${zone}.")
                    }
                    "SHOPPING" -> {
                        dao.insertShoppingItem(ShoppingListItem(
                            name = action.itemName,
                            quantity = action.quantity,
                            unit = action.unit
                        ))
                        addReply("Добавил в покупки: ${action.itemName} · ${formatAssistantQuantity(action.quantity)} ${action.unit}.")
                    }
                    "CONSUME" -> {
                        if (zone !in AssistantZones) {
                            status = "Выбери зону, из которой списать товар."
                            return@launch
                        }
                        val existing = dao.findByNameAndZone(action.itemName, zone!!)
                        if (existing == null) {
                            addReply("Не нашёл «${action.itemName}» в разделе «${zone}».")
                        } else {
                            val actual = action.quantity.coerceAtMost(existing.quantity)
                            dao.updateQuantity(existing.id, (existing.quantity - actual).coerceAtLeast(0.0))
                            dao.insertMovement(StockMovement(
                                itemId = existing.id,
                                itemName = existing.name,
                                type = "CONSUME",
                                quantity = actual,
                                unit = existing.unit,
                                fromZone = zone,
                                toZone = zone
                            ))
                            addReply("Списано: ${existing.name} · ${formatAssistantQuantity(actual)} ${existing.unit}.")
                        }
                    }
                    "TRANSFER" -> {
                        val from = action.sourceZone
                        val to = action.destinationZone
                        if (from == null || to == null || from !in AssistantZones || to !in AssistantZones || from == to) {
                            addReply("Не удалось определить обе зоны переноса. Уточни, откуда и куда перенести товар.")
                        } else {
                            val existing = dao.findByNameAndZone(action.itemName, from!!)
                            if (existing == null) {
                                addReply("Не нашёл «${action.itemName}» в разделе «${from}».")
                            } else {
                                val amount = action.quantity.coerceAtMost(existing.quantity)
                                val destination = dao.findMatching(existing.name, to!!, existing.unit)
                                if (amount >= existing.quantity) {
                                    dao.moveItem(existing.id, to)
                                } else {
                                    dao.updateQuantity(existing.id, existing.quantity - amount)
                                    if (destination == null) {
                                        dao.insert(existing.copy(id = 0, quantity = amount, zone = to, createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
                                    } else {
                                        dao.update(destination.copy(quantity = destination.quantity + amount, updatedAt = System.currentTimeMillis()))
                                    }
                                }
                                dao.insertMovement(StockMovement(
                                    itemId = existing.id,
                                    itemName = existing.name,
                                    type = "TRANSFER",
                                    quantity = amount,
                                    unit = existing.unit,
                                    fromZone = from,
                                    toZone = to
                                ))
                                addReply("Перенёс «${existing.name}» из «${from}» в «${to}».")
                            }
                        }
                    }
                    else -> addReply("Это действие пока не поддерживается.")
                }
                pendingAction = null
                selectedZone = null
                status = "Готово."
            } catch (error: Exception) {
                addReply("Не получилось выполнить действие: ${error.message ?: "ошибка"}")
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f),
            shape = RoundedCornerShape(26.dp),
            color = AssistantPaper,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp).imePadding(),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Спросить Полку", color = AssistantInk, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Простые команды — офлайн, умный помощник — онлайн", color = AssistantMuted, fontSize = 11.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = AssistantInk)
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(messages) { _, line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(0.88f),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (line.fromUser) Color(0xFFE5EBDD) else Color.White
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                            ) {
                                Text(
                                    line.text,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    color = AssistantInk,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    if (busy) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AssistantAccent, strokeWidth = 2.dp)
                                Text("Думаю…", color = AssistantMuted, fontSize = 13.sp)
                            }
                        }
                    }
                }

                pendingAction?.let { action ->
                    val actionZone = action.zone ?: selectedZone
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFECEFE4)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(actionTitle(action), color = AssistantInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if ((action.type == "ADD" || action.type == "CONSUME") && (actionZone == null || actionZone !in AssistantZones)) {
                                Text("Выбери место хранения:", color = AssistantMuted, fontSize = 12.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    AssistantZones.take(2).forEach { zone ->
                                        OutlinedButton(onClick = { selectedZone = zone }, modifier = Modifier.weight(1f)) {
                                            Text(zone, fontSize = 11.sp)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    AssistantZones.drop(2).forEach { zone ->
                                        OutlinedButton(onClick = { selectedZone = zone }, modifier = Modifier.weight(1f)) {
                                            Text(zone, fontSize = 11.sp)
                                        }
                                    }
                                }
                            } else if (action.type == "ADD" || action.type == "CONSUME") {
                                Text("Место: $actionZone", color = AssistantMuted, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { confirmAction() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !busy && (action.type == "SHOPPING" ||
                                    action.type == "TRANSFER" ||
                                    (action.type == "ADD" && actionZone != null && actionZone in AssistantZones) ||
                                    (action.type == "CONSUME" && actionZone != null && actionZone in AssistantZones))
                            ) {
                                Text("Подтвердить и внести")
                            }
                            TextButton(
                                onClick = { pendingAction = null; selectedZone = null },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Отмена", color = AssistantMuted) }
                        }
                    }
                }

                Text(status, color = AssistantMuted, fontSize = 11.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Напиши команду или вопрос") },
                        maxLines = 3,
                        enabled = !busy
                    )
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                if (recognizer != null) {
                                    listening = true
                                    recognizer.startListening(speechIntent)
                                } else status = "На устройстве нет сервиса распознавания речи."
                            } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        enabled = !busy,
                        modifier = Modifier.size(42.dp).background(
                            if (listening) Color(0xFFDCE6D3) else Color(0xFFE8EBDD),
                            CircleShape
                        )
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Голосовой ввод", tint = AssistantAccent)
                    }
                    IconButton(
                        onClick = { sendMessage() },
                        enabled = input.isNotBlank() && !busy,
                        modifier = Modifier.size(42.dp).background(AssistantAccent, CircleShape)
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = "Отправить", tint = Color.White)
                    }
                }
            }
        }
    }
}

private fun ParsedAddCommand.toAssistantAction(): PolkaAiAction = PolkaAiAction(
    type = action,
    itemName = itemName,
    quantity = quantity,
    unit = unit,
    zone = zone,
    sourceZone = sourceZone,
    destinationZone = destinationZone
)

private fun actionTitle(action: PolkaAiAction): String {
    val amount = "${formatAssistantQuantity(action.quantity)} ${action.unit}"
    return when (action.type) {
        "SHOPPING" -> "В покупки: ${action.itemName} · $amount"
        "CONSUME" -> "Списать: ${action.itemName} · $amount"
        "TRANSFER" -> "Перенести: ${action.itemName} · $amount из ${action.sourceZone} в ${action.destinationZone}"
        else -> "Добавить: ${action.itemName} · $amount"
    }
}

private fun formatAssistantQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd(',')
