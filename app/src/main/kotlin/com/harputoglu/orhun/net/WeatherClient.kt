package com.harputoglu.orhun.net

import org.json.JSONObject

/** Météo actuelle pour une ville (Open-Meteo, sans clé d'API). */
data class WeatherInfo(
    val city: String,
    val temperatureC: Double,
    val description: String,
    val windKmh: Double,
    val ok: Boolean,
    val message: String = ""
)

object WeatherClient {
    private const val GEO_URL = "https://geocoding-api.open-meteo.com/v1/search"
    private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"

    fun forCity(city: String, language: String = "fr"): WeatherInfo {
        val name = city.trim()
        if (name.isEmpty()) return fail()
        return runCatching {
            val geoRaw = Http.get(
                "$GEO_URL?name=${Http.encode(name)}&count=1&language=${Http.encode(language)}&format=json"
            ) ?: return fail()
            val results = JSONObject(geoRaw).optJSONArray("results") ?: return fail()
            if (results.length() == 0) return fail()
            val place = results.getJSONObject(0)
            val lat = place.optDouble("latitude")
            val lon = place.optDouble("longitude")
            val placeName = place.optString("name", name).ifBlank { name }
            val forecastRaw = Http.get(
                "$FORECAST_URL?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code,wind_speed_10m&timezone=auto"
            ) ?: return fail()
            val current = JSONObject(forecastRaw).optJSONObject("current") ?: return fail()
            val temp = current.optDouble("temperature_2m")
            val wind = current.optDouble("wind_speed_10m")
            val code = current.optInt("weather_code", -1)
            WeatherInfo(
                city = placeName,
                temperatureC = temp,
                description = describe(code, language),
                windKmh = wind,
                ok = true
            )
        }.getOrElse { fail() }
    }

    private fun fail(): WeatherInfo =
        WeatherInfo("", 0.0, "", 0.0, ok = false, message = "unavailable")

    /** Traduction simple des codes météo WMO. */
    fun describe(code: Int, language: String = "fr"): String {
        val fr = when (code) {
            0 -> "Ciel dégagé"
            1 -> "Généralement dégagé"
            2 -> "Partiellement nuageux"
            3 -> "Couvert"
            45, 48 -> "Brouillard"
            51, 53, 55 -> "Bruine"
            56, 57 -> "Bruine verglaçante"
            61, 63, 65 -> "Pluie"
            66, 67 -> "Pluie verglaçante"
            71, 73, 75 -> "Neige"
            77 -> "Grains de neige"
            80, 81, 82 -> "Averses de pluie"
            85, 86 -> "Averses de neige"
            95 -> "Orage"
            96, 99 -> "Orage avec grêle"
            else -> "Temps inconnu"
        }
        if (language == "fr") return fr
        val en = when (code) {
            0 -> "Clear sky"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing drizzle"
            61, 63, 65 -> "Rain"
            66, 67 -> "Freezing rain"
            71, 73, 75 -> "Snow"
            77 -> "Snow grains"
            80, 81, 82 -> "Rain showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm with hail"
            else -> "Unknown weather"
        }
        if (language == "en") return en
        if (language == "kk") return when (code) {
            0 -> "Ашық аспан"
            1 -> "Негізінен ашық"
            2 -> "Ішінара бұлтты"
            3 -> "Бұлтты"
            45, 48 -> "Тұман"
            51, 53, 55 -> "Сіркіреу"
            56, 57 -> "Мұздай сіркіреу"
            61, 63, 65 -> "Жаңбыр"
            66, 67 -> "Мұздай жаңбыр"
            71, 73, 75 -> "Қар"
            77 -> "Қар түйіршіктері"
            80, 81, 82 -> "Жаңбыр жауыны"
            85, 86 -> "Қар жауыны"
            95 -> "Найзағай"
            96, 99 -> "Бұршақты найзағай"
            else -> "Белгісіз ауа райы"
        }
        if (language == "es") return when (code) {
            0 -> "Cielo despejado"
            1 -> "Mayormente despejado"
            2 -> "Parcialmente nublado"
            3 -> "Cubierto"
            45, 48 -> "Niebla"
            51, 53, 55 -> "Llovizna"
            56, 57 -> "Llovizna helada"
            61, 63, 65 -> "Lluvia"
            66, 67 -> "Lluvia helada"
            71, 73, 75 -> "Nieve"
            77 -> "Granos de nieve"
            80, 81, 82 -> "Chubascos de lluvia"
            85, 86 -> "Chubascos de nieve"
            95 -> "Tormenta"
            96, 99 -> "Tormenta con granizo"
            else -> "Tiempo desconocido"
        }
        return when (code) {
            0 -> "Açık"
            1 -> "Çoğunlukla açık"
            2 -> "Parçalı bulutlu"
            3 -> "Kapalı"
            45, 48 -> "Sis"
            51, 53, 55 -> "Çisenti"
            56, 57 -> "Dondurucu çisenti"
            61, 63, 65 -> "Yağmur"
            66, 67 -> "Dondurucu yağmur"
            71, 73, 75 -> "Kar"
            77 -> "Kar taneleri"
            80, 81, 82 -> "Yağmur sağanağı"
            85, 86 -> "Kar sağanağı"
            95 -> "Fırtına"
            96, 99 -> "Dolulu fırtına"
            else -> "Bilinmeyen hava"
        }
    }
}
