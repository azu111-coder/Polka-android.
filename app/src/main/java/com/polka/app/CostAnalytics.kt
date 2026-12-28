package com.polka.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.polka.app.data.InventoryDao
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CostAnalyticsDialog(dao: InventoryDao, onDismiss: () -> Unit) {
    val items by dao.observeAll().collectAsState(initial = emptyList())
    val purchases by dao.observePurchases().collectAsState(initial = emptyList())
    val movements by dao.observeMovements().collectAsState(initial = emptyList())
    val stockValue = items.sumOf { (it.unitCost ?: 0.0) * it.quantity }
    val totalSpent = purchases.sumOf { it.totalPrice }
    val monthStart = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.DAY_OF_MONTH, 1)
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val monthSpent = purchases.filter { it.purchasedAt >= monthStart }.sumOf { it.totalPrice }
    val zones = listOf("Холодильник", "Аптечка", "Ванная", "Гараж")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Аналитика запасов") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF2F3ED))
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Оценочная стоимость текущих запасов", fontSize = 12.sp, color = Color(0xFF777D73))
                        Text(money(stockValue), fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color(0xFF52664A))
                        Text("Покупок в этом месяце: ${money(monthSpent)}", fontSize = 12.sp)
                        Text("Всего зафиксировано покупок: ${money(totalSpent)}", fontSize = 12.sp)
                    }
                }
                Text("Стоимость по зонам", fontWeight = FontWeight.SemiBold)
                zones.forEach { zone ->
                    val value = items.filter { it.zone == zone }.sumOf { (it.unitCost ?: 0.0) * it.quantity }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(zone, fontSize = 13.sp)
                        Text(money(value), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Divider()
                Text("История покупок", fontWeight = FontWeight.SemiBold)
                if (purchases.isEmpty()) {
                    Text("Пока нет покупок с указанной ценой.", fontSize = 12.sp, color = Color(0xFF777D73))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(purchases.take(30), key = { it.id }) { purchase ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(purchase.itemName, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                    Text(money(purchase.totalPrice), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                                Text(
                                    "${purchase.quantity} ${purchase.unit} · ${money(purchase.unitPrice)} за единицу · ${purchase.zone} · ${SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(Date(purchase.purchasedAt))}",
                                    fontSize = 10.sp, color = Color(0xFF777D73)
                                )
                            }
                        }
                    }
                }
                Divider()
                Text("Последние изменения запасов", fontWeight = FontWeight.SemiBold)
                if (movements.isEmpty()) {
                    Text("История пока пуста.", fontSize = 12.sp, color = Color(0xFF777D73))
                } else {
                    movements.take(6).forEach { movement ->
                        val description = when (movement.type) {
                            "CONSUME" -> "Израсходовано"
                            "TRANSFER" -> "Перемещено: ${movement.fromZone} → ${movement.toZone}"
                            "REMOVE" -> "Удалено из запасов"
                            else -> "Добавлено"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("${movement.itemName} · ${movement.quantity} ${movement.unit}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("$description · ${SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault()).format(Date(movement.createdAt))}", fontSize = 10.sp, color = Color(0xFF777D73))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}

private fun money(value: Double): String =
    String.format(Locale.getDefault(), "%.2f ₽", value).replace(",00 ₽", " ₽")
