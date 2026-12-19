package com.offlineshare.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import com.offlineshare.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Weather via Open-Meteo (no API key). Needs internet only for this screen.
 */
class WeatherActivity : BaseActivity() {
    private lateinit var tvResult: MaterialTextView
    private lateinit var progress: ProgressBar
    private lateinit var etCity: TextInputEditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF5F7FB.toInt())
        }
        val toolbar = MaterialToolbar(this).apply {
            title = getString(R.string.weather_title)
            setBackgroundColor(0xFF1565C0.toInt())
            setTitleTextColor(0xFFFFFFFF.toInt())
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationIconTint(0xFFFFFFFF.toInt())
            setNavigationOnClickListener { finish() }
        }
        root.addView(toolbar)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val tip = MaterialTextView(this).apply {
            text = getString(R.string.weather_hint)
            setPadding(pad, pad, pad, pad / 2)
            setTextColor(0xFF64748B.toInt())
        }
        root.addView(tip)
        val til = TextInputLayout(this).apply {
            hint = getString(R.string.weather_city)
            setPadding(pad, 0, pad, 0)
        }
        etCity = TextInputEditText(this).apply { setText("Tehran") }
        til.addView(etCity)
        root.addView(til)
        val btn = MaterialButton(this).apply {
            text = getString(R.string.weather_fetch)
            setOnClickListener { fetch() }
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(pad, pad / 2, pad, pad / 2)
        root.addView(btn, lp)
        progress = ProgressBar(this).apply { visibility = android.view.View.GONE }
        root.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        tvResult = MaterialTextView(this).apply {
            setPadding(pad, pad, pad, pad)
            textSize = 16f
            setTextColor(0xFF0F172A.toInt())
        }
        root.addView(tvResult)
        setContentView(root)
    }

    private fun fetch() {
        val city = etCity.text?.toString()?.trim().orEmpty()
        if (city.isEmpty()) {
            Toast.makeText(this, R.string.weather_city, Toast.LENGTH_SHORT).show()
            return
        }
        progress.visibility = android.view.View.VISIBLE
        tvResult.text = ""
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(city, "UTF-8")}&count=1&language=fa"
                    val geo = getJson(geoUrl)
                    val results = geo.optJSONArray("results")
                    if (results == null || results.length() == 0) return@withContext getString(R.string.weather_not_found)
                    val place = results.getJSONObject(0)
                    val lat = place.getDouble("latitude")
                    val lon = place.getDouble("longitude")
                    val name = place.optString("name")
                    val country = place.optString("country")
                    val wUrl =
                        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
                    val w = getJson(wUrl)
                    val cur = w.getJSONObject("current")
                    val temp = cur.getDouble("temperature_2m")
                    val hum = cur.getDouble("relative_humidity_2m")
                    val wind = cur.getDouble("wind_speed_10m")
                    val code = cur.getInt("weather_code")
                    buildString {
                        append("$name, $country\n\n")
                        append("🌡  %.1f °C\n".format(temp))
                        append("💧  %.0f %%\n".format(hum))
                        append("💨  %.1f km/h\n".format(wind))
                        append("☁️  ${wmoLabel(code)}")
                    }
                } catch (e: Exception) {
                    getString(R.string.weather_error, e.message ?: "")
                }
            }
            progress.visibility = android.view.View.GONE
            tvResult.text = text
        }
    }

    private fun getJson(urlStr: String): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { return JSONObject(it.readText()) }
    }

    private fun wmoLabel(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2, 3 -> "Partly cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Code $code"
    }
}
