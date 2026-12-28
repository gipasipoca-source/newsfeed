package com.example.feed

/** Meteo attuale: codice WMO di Open-Meteo e temperatura già arrotondata. */
data class WeatherNow(val code: Int, val temp: String)
