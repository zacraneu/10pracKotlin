package com.example.a10practika

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.example.a10practika.ui.theme._10practikaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.*

class MainActivity : ComponentActivity() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        setContent {
             _10practikaTheme{
                AppUI(this, fusedLocationClient)
            }
        }
    }
}

@Composable
fun AppUI(activity: ComponentActivity, fusedClient: FusedLocationProviderClient) {

    var isLoading by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var coords by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val fine = result[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarse = result[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false

        if (fine || coarse) {
            getLocation(activity, fusedClient,
                onLoading = { isLoading = it },
                onAddress = { address = it },
                onCoords = { coords = it },
                onError = { status = it }
            )
        } else {
            status = "Разрешение на геолокацию отклонено"
            isLoading = false
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Button(onClick = {
                address = ""
                coords = ""
                status = ""
                isLoading = true

                if (!isLocationEnabled(activity)) {
                    status = "GPS выключен"
                    isLoading = false
                    return@Button
                }

                val fine = ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                val coarse = ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                if (!fine && !coarse) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                } else {
                    getLocation(activity, fusedClient,
                        onLoading = { isLoading = it },
                        onAddress = { address = it },
                        onCoords = { coords = it },
                        onError = { status = it }
                    )
                }

            }) {
                Text("Получить мой адрес")
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (isLoading) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (status.isNotEmpty()) {
                Text(text = status, color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (address.isNotEmpty()) {
                Text(
                    text = address,
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (coords.isNotEmpty()) {
                Text(
                    text = coords,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
private fun getLocation(
    activity: ComponentActivity,
    fusedClient: FusedLocationProviderClient,
    onLoading: (Boolean) -> Unit,
    onAddress: (String) -> Unit,
    onCoords: (String) -> Unit,
    onError: (String) -> Unit
) {
    fusedClient.lastLocation
        .addOnSuccessListener { location ->
            if (location == null) {
                onError("Не удалось получить координаты")
                onLoading(false)
                return@addOnSuccessListener
            }

            val lat = location.latitude
            val lng = location.longitude

            onCoords("lat: %.6f\nlng: %.6f".format(lat, lng))

            activity.lifecycleScope.launchWhenStarted {
                try {
                    val address = withContext(Dispatchers.IO) {
                        val geocoder = Geocoder(activity, Locale.getDefault())
                        val list = geocoder.getFromLocation(lat, lng, 1)
                        if (list.isNullOrEmpty()) null else list[0]
                    }

                    onLoading(false)

                    if (address == null) {
                        onError("Адрес не найден")
                    } else {
                        val text = buildString {
                            if (!address.thoroughfare.isNullOrEmpty()) append(address.thoroughfare).append(", ")
                            if (!address.locality.isNullOrEmpty()) append(address.locality).append(", ")
                            if (!address.countryName.isNullOrEmpty()) append(address.countryName)
                        }
                        onAddress(if (text.isEmpty()) "Адрес не определён" else text)
                    }

                } catch (e: IOException) {
                    onLoading(false)
                    onError("Нет интернета или ошибка геокодирования")
                }
            }
        }
        .addOnFailureListener {
            onLoading(false)
            onError("Ошибка получения координат")
        }
}

private fun isLocationEnabled(context: Context): Boolean {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
}