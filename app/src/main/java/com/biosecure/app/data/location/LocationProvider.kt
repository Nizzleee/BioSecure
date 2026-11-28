package com.biosecure.app.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Ubicación con precisión y antigüedad, para no aceptar GPS viejo o impreciso. */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val ageMs: Long
)

/** Ubicación actual con fallback a la última conocida; null si no hay permiso, GPS apagado o señal inválida. */
object LocationProvider {
    private const val MAX_ACCURACY_METERS = 200f
    private const val MAX_AGE_MS = 600_000L // 10 minutos: permite marcar en interiores
    private const val LAST_RESORT_AGE_MS = 1_800_000L // 30 minutos si no hay nada mejor
    private const val LAST_RESORT_ACC_METERS = 200f

    @SuppressLint("MissingPermission")
    suspend fun currentFix(context: Context): LocationFix? {
        val granted = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER) &&
            !manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        ) return null

        val client = LocationServices.getFusedLocationProviderClient(context)

        // 1. Intentar una nueva ubicación (red primero, que funciona en interiores).
        for (priority in listOf(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            Priority.PRIORITY_HIGH_ACCURACY
        )) {
            val fix = requestFresh(client, priority, MAX_AGE_MS, MAX_ACCURACY_METERS)
            if (fix != null) return fix
        }

        // 2. Reintentar la última conocida varias veces (la caché puede tardar).
        repeat(3) { attempt ->
            val cached = lastKnown(client, manager, MAX_AGE_MS, MAX_ACCURACY_METERS)
            if (cached != null) return cached
            if (attempt < 2) delay(1500)
        }

        // 3. Último recurso: cualquier ubicación guardada, aunque sea más vieja.
        return lastKnown(client, manager, LAST_RESORT_AGE_MS, LAST_RESORT_ACC_METERS)
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFresh(
        client: com.google.android.gms.location.FusedLocationProviderClient,
        priority: Int,
        maxAge: Long,
        maxAcc: Float
    ): LocationFix? = suspendCancellableCoroutine { cont ->
        try {
            client.getCurrentLocation(priority, null)
                .addOnSuccessListener { loc -> cont.resume(valid(loc, maxAge, maxAcc)) }
                .addOnFailureListener { cont.resume(null) }
        } catch (_: Exception) {
            cont.resume(null)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun lastKnown(
        client: com.google.android.gms.location.FusedLocationProviderClient,
        manager: LocationManager,
        maxAge: Long,
        maxAcc: Float
    ): LocationFix? {
        // Fused primero.
        val fused = fusedLastLocation(client)
        val fromFused = valid(fused, maxAge, maxAcc)
        if (fromFused != null) return fromFused

        // Proveedores del sistema (GPS y red) como respaldo.
        val candidates = mutableListOf<Location>()
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                manager.getLastKnownLocation(provider)?.let { candidates += it }
            } catch (_: Exception) {
            }
        }
        return candidates.mapNotNull { valid(it, maxAge, maxAcc) }
            .minByOrNull { it.ageMs }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fusedLastLocation(
        client: com.google.android.gms.location.FusedLocationProviderClient
    ): Location? = suspendCancellableCoroutine { cont ->
        client.lastLocation
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resume(null) }
    }

    private fun valid(loc: Location?, maxAge: Long, maxAcc: Float): LocationFix? {
        if (loc == null) return null
        val accuracy = if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE
        val age = if (loc.elapsedRealtimeNanos > 0) {
            (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000L
        } else {
            System.currentTimeMillis() - loc.time
        }
        if (accuracy > maxAcc || age > maxAge) return null
        return LocationFix(loc.latitude, loc.longitude, accuracy, age)
    }

    /** Compatibilidad con pantallas que sólo necesitan latitud/longitud. */
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Pair<Double, Double>? =
        currentFix(context)?.let { it.latitude to it.longitude }
}
