package com.murchik.pet

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private var overlayPermissionGranted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overlayPermissionGranted = Settings.canDrawOverlays(this)
        setContent {
            val bg = Color(0xFF171714)
            val panel = Color(0xFF25251F)
            val cream = Color(0xFFF2E8D5)
            var running by remember { mutableStateOf(false) }
            val overlayAllowed = overlayPermissionGranted
            MaterialTheme(colorScheme = darkColorScheme(
                background = bg, surface = panel, primary = Color(0xFFD9A66F),
                onBackground = cream, onSurface = cream
            )) {
                Surface(Modifier.fillMaxSize(), color = bg) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(30.dp))
                        Text("МУРЧИК", fontSize = 30.sp, fontWeight = FontWeight.Black, color = cream, letterSpacing = 4.sp)
                        Text("Маленький друг всегда рядом", color = Color(0xFFB7AA96), fontSize = 14.sp)
                        Spacer(Modifier.height(34.dp))
                        Box(
                            Modifier.size(190.dp).background(panel, RoundedCornerShape(38.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🐈", fontSize = 104.sp)
                        }
                        Spacer(Modifier.height(28.dp))
                        Text(
                            if (running) "Мурчик гуляет по экрану" else "Мурчик ждёт, когда его позовут",
                            color = cream, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(18.dp))
                        if (!overlayAllowed) {
                            Text("Чтобы котик был виден поверх других приложений, разреши показ поверх окон.",
                                color = Color(0xFFB7AA96), fontSize = 14.sp)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = {
                                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:$packageName")))
                            }, modifier = Modifier.fillMaxWidth()) { Text("Разрешить поверх приложений") }
                        } else {
                            Button(
                                onClick = {
                                    val action = if (running) PetOverlayService.ACTION_STOP else PetOverlayService.ACTION_START
                                    val intent = Intent(this@MainActivity, PetOverlayService::class.java).setAction(action)
                                    if (running) startService(intent)
                                    else ContextCompat.startForegroundService(this@MainActivity, intent)
                                    running = !running
                                },
                                modifier = Modifier.fillMaxWidth().height(54.dp),
                                shape = RoundedCornerShape(18.dp)
                            ) { Text(if (running) "Убрать Мурчика" else "Выпустить Мурчика", fontSize = 16.sp) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp)) {
                            Column(Modifier.padding(18.dp)) {
                                Text("Как это работает", fontWeight = FontWeight.Bold, color = cream)
                                Spacer(Modifier.height(8.dp))
                                Text("Котик бегает по экрану, иногда умывается и засыпает. Нажми на него — он подпрыгнет и покажет сердечко. Его можно перетаскивать пальцем. Остальные нажатия по телефону работают как обычно.",
                                    color = Color(0xFFB7AA96), fontSize = 14.sp, lineHeight = 20.sp)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text("МУРЧИК · ПЕРВАЯ ВЕРСИЯ", color = Color(0xFF817B6D), fontSize = 11.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overlayPermissionGranted = Settings.canDrawOverlays(this)
    }
}
