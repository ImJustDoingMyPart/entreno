package entreno.app

import android.net.ConnectivityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import entreno.nucleo.PuntoPista
import entreno.ui.ColoresMapa
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** OpenFreeMap: sin cuenta ni clave. Son los únicos pedidos de red de la app. */
private const val CLARO = "https://tiles.openfreemap.org/styles/liberty"
private const val OSCURO = "https://tiles.openfreemap.org/styles/dark"

private const val MARGEN_DP = 28
private const val ZOOM_MAXIMO = 17.0
private const val TRAZO = 4f
private const val MARCA = 5f
private const val ESPERA_MS = 1_500L

/**
 * El recorrido sobre el mapa, encuadrado. Dibuja sobre una textura para poder ir recortado y dentro de una
 * hoja que se desliza. Sin red y sin el estilo guardado, queda la línea sobre fondo liso.
 */
@Composable
fun MapaRecorrido(lineas: List<List<PuntoPista>>, colores: ColoresMapa, interactivo: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val vista = remember {
        MapLibre.getInstance(ctx.applicationContext)
        MapView(ctx, MapLibreMapOptions.createFromAttributes(ctx).textureMode(true).foregroundLoadColor(colores.fondo.toArgb())).apply { onCreate(null) }
    }
    DisposableEffect(vista, ciclo) {
        // Al suscribirse llegan los eventos que ya pasaron, así que arranca en el estado en que está la pantalla.
        val oyente = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> vista.onStart()
                Lifecycle.Event.ON_RESUME -> vista.onResume()
                Lifecycle.Event.ON_PAUSE -> vista.onPause()
                Lifecycle.Event.ON_STOP -> vista.onStop()
                else -> Unit
            }
        }
        ciclo.addObserver(oyente)
        onDispose {
            ciclo.removeObserver(oyente)
            if (ciclo.currentState.isAtLeast(Lifecycle.State.RESUMED)) vista.onPause()
            if (ciclo.currentState.isAtLeast(Lifecycle.State.STARTED)) vista.onStop()
            vista.onDestroy()
        }
    }
    LaunchedEffect(vista, lineas, colores, interactivo) {
        var cargado = false
        var listo: MapLibreMap? = null
        fun lisoSiFalta() {
            val mapa = listo ?: return
            if (cargado) return
            cargado = true
            mapa.setStyle(Style.Builder().fromJson(fondoLiso(colores))) { dibujar(it, lineas, colores) }
        }
        vista.getMapAsync { mapa ->
            mapa.uiSettings.apply {
                setAllGesturesEnabled(interactivo)
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isCompassEnabled = false
                isLogoEnabled = false
                // La atribución va escrita debajo del mapa (`ATRIBUCION_MAPA`).
                isAttributionEnabled = false
            }
            encuadrar(mapa, lineas, (MARGEN_DP * ctx.resources.displayMetrics.density).toInt())
            vista.addOnDidFailLoadingMapListener { lisoSiFalta() }
            mapa.setStyle(Style.Builder().fromUri(if (colores.oscuro) OSCURO else CLARO)) { cargado = true; dibujar(it, lineas, colores) }
            listo = mapa
        }
        // Sin conexión no hay error: el pedido queda esperando. Si el estilo no estaba guardado, va el fondo liso.
        delay(ESPERA_MS)
        if (ctx.getSystemService(ConnectivityManager::class.java).activeNetwork == null) lisoSiFalta()
    }
    AndroidView({ vista }, modifier)
}

private fun encuadrar(mapa: MapLibreMap, lineas: List<List<PuntoPista>>, margen: Int) {
    val puntos = lineas.flatten().map { LatLng(it.lat, it.lon) }
    if (puntos.size < 2) return
    mapa.setMaxZoomPreference(ZOOM_MAXIMO)
    mapa.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(puntos).build(), margen))
}

private fun fondoLiso(c: ColoresMapa) =
    """{"version":8,"sources":{},"layers":[{"id":"fondo","type":"background","paint":{"background-color":"${"#%06X".format(c.fondo.toArgb() and 0xFFFFFF)}"}}]}"""

private fun dibujar(estilo: Style, lineas: List<List<PuntoPista>>, c: ColoresMapa) {
    if (lineas.isEmpty()) return
    fun punto(p: PuntoPista) = Point.fromLngLat(p.lon, p.lat)
    estilo.addSource(GeoJsonSource("recorrido", FeatureCollection.fromFeatures(lineas.map { l -> Feature.fromGeometry(LineString.fromLngLats(l.map(::punto))) })))
    estilo.addSource(GeoJsonSource("largada", Feature.fromGeometry(punto(lineas.first().first()))))
    estilo.addSource(GeoJsonSource("llegada", Feature.fromGeometry(punto(lineas.last().last()))))
    fun linea(id: String, color: Int, ancho: Float) = LineLayer(id, "recorrido").withProperties(
        PropertyFactory.lineColor(color), PropertyFactory.lineWidth(ancho),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    // Un reborde del color del fondo la separa de las calles.
    estilo.addLayer(linea("reborde", c.fondo.toArgb(), TRAZO * 2))
    estilo.addLayer(linea("linea", c.linea.toArgb(), TRAZO))
    fun marca(id: String, relleno: Int) = CircleLayer(id, id).withProperties(
        PropertyFactory.circleRadius(MARCA), PropertyFactory.circleColor(relleno),
        PropertyFactory.circleStrokeWidth(TRAZO / 2), PropertyFactory.circleStrokeColor(c.linea.toArgb()),
    )
    // Largada hueca, llegada llena.
    estilo.addLayer(marca("largada", c.fondo.toArgb()))
    estilo.addLayer(marca("llegada", c.linea.toArgb()))
}
