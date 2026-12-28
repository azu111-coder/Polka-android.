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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
    var status by remember { mutableStateOf("Нажми и скажи: «Добавь две упаковки батареек в гараж»") }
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
                    status = "Услышал: «$phrase». Пока понимаю команды вида «Добавь 2 молока в холодильник»."
                    return
                }
                scope.launch {
                    dao.insert(
                        InventoryItem(
                            name = command.itemName,
                            quantity = command.quantity,
                            unit = command.unit,
                            zone = command.zone
                        )
                    )
                    status = "Добавил: ${command.itemName} — ${command.quantity} ${command.unit}, ${command.zone}."
                }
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
        if (granted) startListening() else status = "Без доступа к микрофону голосовой ввод не работает."
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = VoiceAccent)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = "Голосовой ввод", tint = Color.White)
            Column {
                Text("Сказать Полке", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(status, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp)
            }
        }
    }
}
