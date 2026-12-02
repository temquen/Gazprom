package ru.gazpromtrader.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            var price by remember { mutableStateOf("Загрузка...") }
            var signal by remember { mutableStateOf("Ожидание данных") }
            var loading by remember { mutableStateOf(false) }

            fun update() {
                loading = true
                thread {
                    try {
                        val url = URL(
                            "https://iss.moex.com/iss/engines/stock/markets/shares/securities/GAZP.json?iss.meta=off&iss.only=marketdata"
                        )
                        val connection = url.openConnection() as HttpURLConnection
                        connection.connectTimeout = 10000
                        connection.readTimeout = 10000

                        val json = JSONObject(
                            connection.inputStream.bufferedReader().use { it.readText() }
                        )

                        val market = json.getJSONObject("marketdata")
                        val columns = market.getJSONArray("columns")
                        val data = market.getJSONArray("data")

                        val lastIndex = (0 until columns.length())
                            .first { columns.getString(it) == "LAST" }

                        val lastPrice = data.getJSONArray(0)
                            .optDouble(lastIndex, 0.0)

                        runOnUiThread {
                            price = if (lastPrice > 0)
                                "%.2f ₽".format(lastPrice)
                            else "Нет котировки"

                            signal = "Получена последняя доступная цена. Для сигнала нужен анализ истории."
                            loading = false
                        }

                        connection.disconnect()

                    } catch (e: Exception) {
                        runOnUiThread {
                            price = "Нет данных"
                            signal = "Ошибка соединения. Попробуй позже."
                            loading = false
                        }
                    }
                }
            }

            MaterialTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("GAZPROM TRADER",
                        style = MaterialTheme.typography.headlineMedium)

                    Spacer(Modifier.height(30.dp))

                    Text("Акции Газпрома (GAZP)",
                        style = MaterialTheme.typography.titleLarge)

                    Spacer(Modifier.height(15.dp))

                    Text("Последняя цена:",
                        style = MaterialTheme.typography.bodyLarge)

                    Text(price,
                        style = MaterialTheme.typography.headlineLarge)

                    Spacer(Modifier.height(25.dp))

                    Text("Анализ рынка",
                        style = MaterialTheme.typography.titleLarge)

                    Spacer(Modifier.height(10.dp))

                    Text(signal)

                    Spacer(Modifier.height(30.dp))

                    Button(
                        onClick = { update() },
                        enabled = !loading
                    ) {
                        Text(if (loading) "Загрузка..." else "Обновить котировку")
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        "Информация предоставляется Московской биржей. " +
                        "Не является инвестиционной рекомендацией.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
