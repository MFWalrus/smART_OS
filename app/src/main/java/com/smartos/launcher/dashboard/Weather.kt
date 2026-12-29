package com.smartos.launcher.dashboard

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@Composable fun WeatherScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("weather", Context.MODE_PRIVATE) }
    var latitude by remember { mutableStateOf(prefs.getString("lat", "") ?: "") }
    var longitude by remember { mutableStateOf(prefs.getString("lon", "") ?: "") }
    var weather by remember { mutableStateOf(prefs.getString("last_reading", null) ?: "No weather loaded. Enter coordinates and refresh.") }
    var updatedAt by remember { mutableLongStateOf(prefs.getLong("last_reading_at", 0L)) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("WEATHER // OPTIONAL ONLINE SERVICE")
        Text("Coordinates are saved on this device and sent to Open-Meteo only when refreshed.")
        OutlinedTextField(latitude, { latitude = it }, label = { Text("Latitude") }, singleLine = true)
        OutlinedTextField(longitude, { longitude = it }, label = { Text("Longitude") }, singleLine = true)
        Button(enabled = !busy, onClick = {
            val lat = latitude.toDoubleOrNull(); val lon = longitude.toDoubleOrNull()
            if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) weather = "Enter valid latitude and longitude."
            else { prefs.edit().putString("lat", latitude).putString("lon", longitude).apply(); busy = true; scope.launch {
                val outcome = withContext(Dispatchers.IO) { runCatching {
                    val connection = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,wind_speed_10m&temperature_unit=fahrenheit&wind_speed_unit=mph").openConnection() as HttpURLConnection
                    try { connection.connectTimeout = 10000; connection.readTimeout = 15000; require(connection.responseCode in 200..299) { "HTTP ${connection.responseCode}" }; val current = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current"); "${current.getDouble("temperature_2m")}°F  •  WIND ${current.getDouble("wind_speed_10m")} mph\nWeather code: ${current.getInt("weather_code")}" } finally { connection.disconnect() }
                } }
                weather = outcome.getOrElse { "Weather unavailable: ${it.message}" }
                outcome.onSuccess { reading -> updatedAt = System.currentTimeMillis(); prefs.edit().putString("last_reading", reading).putLong("last_reading_at", updatedAt).apply() }
                busy = false
            } }
        }) { Text(if (busy) "LOADING…" else "REFRESH WEATHER") }
        Text(weather, modifier = Modifier.padding(top = 12.dp))
        if (updatedAt > 0) Text("Last successful update: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(updatedAt))}")
    }
}
