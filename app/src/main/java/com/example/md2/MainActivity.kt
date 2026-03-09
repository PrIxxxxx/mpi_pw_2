@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.md2

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.md2.ui.theme.Md2Theme
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

data class MarkerInfo(val title: String, val description: String, val latLng: LatLng)
data class ApiItem(val id: Int, val title: String, val body: String)



interface PostsApi {
    @GET("posts")
    suspend fun getPosts(): List<ApiItem>
}

class MapViewModel : ViewModel() {
    private val _userLocation = MutableStateFlow<LatLng?>(null)
    val userLocation = _userLocation.asStateFlow()

    private val _markers = MutableStateFlow<List<MarkerInfo>>(emptyList())
    val markers = _markers.asStateFlow()



    private val _posts = MutableStateFlow<List<ApiItem>>(emptyList())
    val posts = _posts.asStateFlow()

    private val _postsLoading = MutableStateFlow(false)
    val postsLoading = _postsLoading.asStateFlow()

    fun setLocation(latLng: LatLng) {
        _userLocation.value = latLng
    }



    fun loadDummyPlaces() {
        val loc = _userLocation.value ?: return

        _markers.value = listOf(
            MarkerInfo(
                "Park",
                "Located in the heart of the area, this park offers beautiful natural surroundings, shaded walking trails, and open spaces for relaxation and recreation. It is a popular spot for locals and visitors looking to enjoy fresh air and quiet moments in nature.",
                LatLng(loc.latitude - 0.0008, loc.longitude - 0.0013)
            )
        )
    }

    fun loadPostsList() {
        viewModelScope.launch {
            _postsLoading.value = true
            _posts.value = try {
                Retrofit.Builder()
                    .baseUrl("https://jsonplaceholder.typicode.com/")
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(PostsApi::class.java)
                    .getPosts()
                    .take(20)
            } catch (e: Exception) {
                emptyList()
            }
            _postsLoading.value = false
        }
    }
}

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MapViewModel>()

    private fun apiKey(): String {
        val appInfo = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        return appInfo.metaData.getString("com.google.android.geo.API_KEY") ?: ""
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) getLocation() else toast("Location permission denied")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val key = apiKey()
        if (key.isNotBlank() && !Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(applicationContext, key)
        }

        enableEdgeToEdge()

        setContent {
            Md2Theme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        AppHeader(navController, currentRoute)
                    }
                ) { padding ->
                    NavHost(
                        navController = navController,
                        startDestination = "map",
                        modifier = Modifier.padding(padding)
                    ) {
                        composable("map") {
                            MapScreen(vm)
                        }
                        composable("api") {
                            ApiListScreen(vm)
                        }
                    }
                }
            }
        }

        permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    @SuppressLint("MissingPermission")
    private fun getLocation() {
        LocationServices.getFusedLocationProviderClient(this).lastLocation
            .addOnSuccessListener { loc: Location? ->
                if (loc != null) {
                    vm.setLocation(LatLng(loc.latitude, loc.longitude))
                } else {
                    toast("Could not get location")
                }
            }
            .addOnFailureListener {
                toast("Location error: ${it.message}")
            }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}

@Composable
fun AppHeader(navController: NavHostController, currentRoute: String?) {
    var expanded by remember { mutableStateOf(false) }

    val title = if (currentRoute == "api") "Reader" else "Map"

    TopAppBar(
        title = { Text(title) },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color(0xFF03A9F4),
            titleContentColor = Color.White,
            actionIconContentColor = Color.White
        ),
        actions = {
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    if (currentRoute == "map") {
                        DropdownMenuItem(
                            text = { Text("Reader") },
                            onClick = {
                                expanded = false
                                navController.navigate("api")
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Map") },
                            onClick = {
                                expanded = false
                                navController.navigate("map")
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun ApiListScreen(vm: MapViewModel) {
    val posts by vm.posts.collectAsState()
    val loading by vm.postsLoading.collectAsState()

    LaunchedEffect(Unit) {
        vm.loadPostsList()
    }

    when {
        loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        posts.isEmpty() -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No data loaded")
            }
        }

        else -> {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(posts) { post ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(post.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(post.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MapScreen(vm: MapViewModel, modifier: Modifier = Modifier) {
    val userLocation by vm.userLocation.collectAsState()
    val markers by vm.markers.collectAsState()
    val camera = rememberCameraPositionState()
    var selectedMarker by remember { mutableStateOf<MarkerInfo?>(null) }

    LaunchedEffect(userLocation) {
        userLocation?.let {
            camera.position = CameraPosition.fromLatLngZoom(it, 15f)
            vm.loadDummyPlaces()

        }
    }

    Box(modifier.fillMaxSize()) {
        if (userLocation == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = camera,
                properties = MapProperties(isMyLocationEnabled = true),
                uiSettings = MapUiSettings(zoomControlsEnabled = true)
            ) {
                Marker(
                    state = rememberMarkerState(position = userLocation!!),
                    title = "You are here",
                    snippet = "Current user location",
                    onClick = { _ ->
                        selectedMarker = MarkerInfo(
                            "You are here",
                            "Current user location",
                            userLocation!!
                        )
                        true
                    }
                )

                markers.forEach { markerInfo ->
                    Marker(
                        state = rememberMarkerState(position = markerInfo.latLng),
                        title = markerInfo.title,
                        snippet = markerInfo.description,
                        onClick = { _ ->
                            selectedMarker = markerInfo
                            true
                        }
                    )
                }
            }


        }
    }

    selectedMarker?.let { marker ->
        AlertDialog(
            onDismissRequest = { selectedMarker = null },
            confirmButton = {
                TextButton(onClick = { selectedMarker = null }) {
                    Text("OK")
                }
            },
            title = { Text(marker.title) },
            text = { Text(marker.description) }
        )
    }
}
