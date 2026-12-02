package ru.gazpromtrader.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class Candle(val close: Double, val high: Double, val low: Double, val volume: Double, val date: String)
data class Analysis(val price: Double, val shortScore: Int, val longScore: Int, val rsi: Double,
                    val ema20: Double, val ema50: Double, val shortText: String, val longText: String,
                    val target: Double, val stop: Double, val updated: String, val candles: List<Candle>)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GazpromApp() }
    }
}

@Composable
fun GazpromApp() {
    var analysis by remember { mutableStateOf<Analysis?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                analysis = withContext(Dispatchers.IO) { loadAnalysis() }
            } catch (e: Exception) {
                error = e.message ?: "Не удалось получить данные"
            } finally { loading = false }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF55D6A0),
        background = androidx.compose.ui.graphics.Color(0xFF10151B),
        surface = androidx.compose.ui.graphics.Color(0xFF1A222B)
    )) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("GAZPROM TRADER", fontSize = 23.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
                Text("Аналитика акций Газпрома · GAZP", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (analysis == null) {
                    CardBlock {
                        Text(if (loading) "Загружаем котировки Московской биржи…" else "Данные пока не загружены")
                        if (error != null) Text("Ошибка: $error", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    val a = analysis!!
                    CardBlock {
                        Text("Последняя доступная цена", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${fmt(a.price)} ₽", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text("Обновлено: ${a.updated}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScoreCard("КРАТКОСРОЧНО", a.shortScore, a.shortText, Modifier.weight(1f))
                        ScoreCard("ДОЛГОСРОЧНО", a.longScore, a.longText, Modifier.weight(1f))
                    }
                    CardBlock {
                        Text("График дневных закрытий", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        PriceChart(a.candles.takeLast(70))
                    }
                    CardBlock {
                        Text("Торговый план (ориентир)", fontWeight = FontWeight.SemiBold)
                        Metric("RSI (14)", "%.1f".format(Locale.US, a.rsi))
                        Metric("EMA 20", "${fmt(a.ema20)} ₽")
                        Metric("EMA 50", "${fmt(a.ema50)} ₽")
                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .35f))
                        Metric("Расчётная цель +5%", "${fmt(a.target)} ₽")
                        Metric("Контрольный уровень −3%", "${fmt(a.stop)} ₽")
                        Text("Цель и стоп рассчитаны от последней цены как учебные ориентиры, а не персональная рекомендация.",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    CardBlock {
                        Text("Как читать сигналы", fontWeight = FontWeight.SemiBold)
                        Text("Оценка 0–100 объединяет RSI, MACD, EMA и динамику цены. Высокий балл означает более позитивную техническую картину, но не гарантирует рост.")
                        Text("Краткосрочный модуль использует дневные свечи как базу первой версии; долгосрочный — недельные свечи.")
                    }
                }
                if (error != null && analysis != null) Text("Не удалось обновить данные: $error", color = MaterialTheme.colorScheme.error)
                Button(onClick = { refresh() }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Text(if (loading) "Обновление…" else "Обновить анализ")
                }
                Text("Источник: MOEX ISS. Бесплатные данные могут задерживаться примерно на 15 минут. Не является инвестиционной рекомендацией.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun CardBlock(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)
    }
}

@Composable
fun ScoreCard(title: String, score: Int, label: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$score/100", fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PriceChart(data: List<Candle>) {
    val lineColor = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        if (data.size < 2) return@Canvas
        val values = data.map { it.close }
        val lo = values.minOrNull() ?: return@Canvas
        val hi = values.maxOrNull() ?: return@Canvas
        val range = max(hi - lo, 0.01)
        val points = values.mapIndexed { i, v ->
            Offset(size.width * i / (values.size - 1), size.height - ((v - lo) / range * (size.height - 12) + 6).toFloat())
        }
        for (i in 0 until points.lastIndex) {
            drawLine(lineColor, points[i], points[i + 1], 3.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

fun fmt(v: Double) = "%.2f".format(Locale.US, v)

suspend fun loadAnalysis(): Analysis {
    val daily = fetchCandles(24, 260)
    val weekly = fetchCandles(7, 180)
    if (daily.size < 55 || weekly.size < 30) error("Недостаточно исторических свечей")
    val closes = daily.map { it.close }
    val price = closes.last()
    val e20 = ema(closes, 20)
    val e50 = ema(closes, 50)
    val rsi = rsi(closes, 14)
    val macdLine = ema(closes, 12) - ema(closes, 26)
    val macdPrev = ema(closes.dropLast(1), 12) - ema(closes.dropLast(1), 26)
    val macdSignal = macdLine > macdPrev
    val momentum = closes.last() > closes[closes.size - 6]
    val shortScore = score(rsi, e20 > e50, macdSignal, momentum)
    val w = weekly.map { it.close }
    val longScore = score(rsi(w, 14), ema(w, 20) > ema(w, 50), w.last() > w[w.size - 5], w.last() > w[w.size - 13])
    val shortLabel = when {
        shortScore >= 75 -> "Позитивный сигнал"
        shortScore >= 60 -> "Скорее позитивно"
        shortScore >= 40 -> "Наблюдать"
        shortScore >= 25 -> "Слабость рынка"
        else -> "Негативный сигнал"
    }
    val longLabel = when {
        longScore >= 70 -> "Накопление возможно"
        longScore >= 50 -> "Ждать подтверждения"
        else -> "Не спешить с покупкой"
    }
    return Analysis(price, shortScore, longScore, rsi, e20, e50, shortLabel, longLabel,
        price * 1.05, price * 0.97,
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru")).format(Date()), daily)
}

fun fetchCandles(interval: Int, count: Int): List<Candle> {
    val url = URL("https://iss.moex.com/iss/engines/stock/markets/shares/boards/TQBR/securities/GAZP/candles.json?interval=$interval&iss.meta=off&limit=$count")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000; readTimeout = 15000
        setRequestProperty("User-Agent", "GazpromTrader/1.0")
    }
    try {
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val block = json.getJSONObject("candles")
        val cols = block.getJSONArray("columns")
        val idx = (0 until cols.length()).associate { cols.getString(it) to it }
        val rows = block.getJSONArray("data")
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.getJSONArray(i)
            val close = row.optDouble(idx["close"] ?: -1, Double.NaN)
            if (!close.isFinite()) null else Candle(
                close, row.optDouble(idx["high"] ?: -1, close),
                row.optDouble(idx["low"] ?: -1, close),
                row.optDouble(idx["volume"] ?: -1, 0.0),
                row.optString(idx["begin"] ?: -1, "")
            )
        }
    } finally { conn.disconnect() }
}

fun ema(values: List<Double>, period: Int): Double {
    if (values.isEmpty()) return 0.0
    val k = 2.0 / (period + 1)
    var result = values.first()
    for (v in values.drop(1)) result = v * k + result * (1 - k)
    return result
}

fun rsi(values: List<Double>, period: Int): Double {
    if (values.size <= period) return 50.0
    val changes = values.zipWithNext { a, b -> b - a }
    val recent = changes.takeLast(period)
    val gains = recent.filter { it > 0 }.sum() / period
    val losses = -recent.filter { it < 0 }.sum() / period
    if (losses == 0.0) return 100.0
    val rs = gains / losses
    return 100.0 - 100.0 / (1.0 + rs)
}

fun score(rsi: Double, trendUp: Boolean, macdUp: Boolean, momentumUp: Boolean): Int {
    var s = 50
    s += when { rsi in 40.0..65.0 -> 15; rsi < 30 -> 10; rsi > 75 -> -15; rsi > 65 -> -5; else -> 0 }
    if (trendUp) s += 15 else s -= 10
    if (macdUp) s += 10 else s -= 5
    if (momentumUp) s += 10 else s -= 5
    return s.coerceIn(0, 100)
}
