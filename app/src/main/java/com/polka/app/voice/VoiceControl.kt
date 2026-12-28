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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import kotlinx.coroutines.launch

private val VoiceAccent = Color(0xFF66765D)

@Composable
fun VoiceControl(dao: InventoryDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Нажми и скажи, что нужно добавить") }
    var pendingCommand by remember { mutableStateOf<ParsedAddCommand?>(null) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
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
            override fun onReadyForSpeech(params: android.os.Bundle?) {
                status = "Слушаю тебя…"
            }

            override fun onBeginningOfSpeech() {
                status = "Говори команду…"
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                status = "Обрабатываю…"
            }

            override fun onError(error: Int) {
                status = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Не разобрал фразу. Попробуй ещё раз."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Распознавание занято. Повтори чуть позже."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нужно разрешение на микрофон."
                    else -> "Не удалось распознать речь. Попробуй ещё раз."
                }
            }

            override fun onResults(results: android.os.Bundle?) {
                val phrase = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (phrase.isNullOrBlank()) {
                    status = "Не расслышал команду."
                    return
                }

                val command = VoiceCommandParser.parseAddCommand(phrase)
                if (command == null) {
                    pendingCommand = null
                    status = "Услышал: «$phrase». Пока поддерживается добавление предметов в одну из четырёх зон."
                    return
                }

                pendingCommand = command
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
        if (recognizer == null) {
            status = "На устройстве не найден сервис распознавания речи."
        } else {
            status = "Подключаю микрофон…"
            recognizer.startListening(speechIntent)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else status = "Без доступа к микрофону голосовой ввод не работает."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = VoiceAccent)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) startListening()
                        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = "Голосовой ввод", tint = Color.White)
                Column {
                    Text("Сказать Полке", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(status, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                }
            }

            pendingCommand?.let { command ->
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        "Добавить: ${command.itemName} · ${formatVoiceQuantity(command.quantity)} ${command.unit}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text("Место: ${command.zone}", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    dao.insert(
                                        InventoryItem(
                                            name = command.itemName,
                                            quantity = command.quantity,
                                            unit = command.unit,
                                            zone = command.zone
                                        )
                                    )
                                    status = "Добавлено: ${command.itemName}."
                                    pendingCommand = null
                                }
                            }
                        ) {
                            Text("Подтвердить")
                        }
                        OutlinedButton(
                            onClick = {
                                pendingCommand = null
                                status = "Отменено. Ничего не добавлено."
                            }
                        ) {
                            Text("Отмена")
                        }
                    }
                }
            }
        }
    }
}

private fun formatVoiceQuantity(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
