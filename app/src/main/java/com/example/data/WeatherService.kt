package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Fetches live weather using Open-Meteo (free public API, zero API key required).
 */
class WeatherService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchWeatherByCity(city: String): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val cleanCity = city.trim().ifEmpty { "New Delhi" }
            val encoded = URLEncoder.encode(cleanCity, "UTF-8")
            val geoRequest = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
                .build()

            val geoBody = client.newCall(geoRequest).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("City lookup failed (HTTP ${resp.code})"))
                }
                resp.body?.string().orEmpty()
            }

            val results = JSONObject(geoBody).optJSONArray("results")
            if (results == null || results.length() == 0) {
                return@withContext Result.failure(Exception("City '$cleanCity' not found."))
            }
            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name", cleanCity)
            val country = first.optString("country_code", "")
            val displayCity = if (country.isNotBlank()) "$resolvedName, $country" else resolvedName

            fetchWeatherByCoordinates(lat, lon, displayCity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Weather city fetch failed", e)
            Result.failure(e)
        }
    }

    suspend fun fetchWeatherByCoordinates(
        latitude: Double,
        longitude: Double,
        displayCity: String = "Current Location"
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val url =
                "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto"
            val request = Request.Builder().url(url).build()
            val body = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("Weather unavailable (HTTP ${resp.code})"))
                }
                resp.body?.string().orEmpty()
            }
            val current = JSONObject(body).getJSONObject("current")
            val temp = current.optDouble("temperature_2m", 0.0)
            val feels = current.optDouble("apparent_temperature", temp)
            val humidity = current.optInt("relative_humidity_2m", 0)
            val wind = current.optDouble("wind_speed_10m", 0.0)
            val code = current.optInt("weather_code", 0)
            val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())

            Result.success(
                WeatherSnapshot(
                    city = displayCity,
                    temperatureC = temp,
                    feelsLikeC = feels,
                    humidityPercent = humidity,
                    windKmh = wind,
                    condition = weatherCodeToLabel(code),
                    updatedAtLabel = timeFormat.format(Date())
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Weather coordinate fetch failed", e)
            Result.failure(e)
        }
    }

    private fun weatherCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75 -> "Snowfall"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Moderate weather"
    }

    private companion object {
        const val TAG = "WeatherService"
    }
}
