package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import entreno.nucleo.Cardio
import entreno.nucleo.Carrera
import entreno.nucleo.Formato
import entreno.nucleo.MetaCardio
import entreno.nucleo.ProgresoCardio
import entreno.nucleo.PuntoPista
import entreno.nucleo.fmt
import entreno.ui.ATRIBUCION_MAPA
import entreno.ui.ColoresMapa
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grafico
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Pestanas
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Tabla
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Alto
import entreno.ui.tema.Iconos
import entreno.ui.tema.Radio
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo
import kotlinx.datetime.LocalDate

/** "3 dic" desde "2026-12-03". */
private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
fun fechaCorta(iso: String): String = iso.split('-').let { (_, m, d) -> "${d.toInt()} ${MESES[m.toInt() - 1]}" }

/**
 * El progreso de Cardio: metros a ritmo de la específica, la larga llevada al mismo tiempo y los tests de
 * 2.400 m, cada uno con su curva y su tabla. Abajo, todas las salidas, para corregir o borrar.
 */
@Composable
fun PantallaProgreso(e: Estado) {
    val carreras by e.carreras.collectAsState()
    var t by remember { mutableStateOf(0) }
    Cabecera("Progreso", "Cardio", alVolver = { e.volver() })
    Pestanas(listOf("Específica", "Larga", "Test"), t, { t = it })
    when (t) {
        0 -> Curva("metros a ritmo objetivo", ProgresoCardio.especifica(carreras)) { fmtMiles(it.toInt()) + " m" }
        1 -> {
            val l = ProgresoCardio.larga(carreras)
            Curva("metros en ${l?.first ?: 0} min, al ritmo de cada larga", l?.second ?: emptyList()) { fmtMiles(it.toInt()) + " m" }
        }
        else -> Curva("2.400 m", ProgresoCardio.tests(carreras)) { Formato.reloj(it) }
    }
    Seccion("Todas las salidas") {
        val todas = Cardio.recientes(carreras)
        if (todas.isEmpty()) Texto("Todavía no hay salidas.", Tipo.chico, tenue = true)
        else Grupo(todas) { c ->
            FilaLista(
                "${fechaCorta(c.fecha)} · ${Cardio.nombre(c)}",
                listOfNotNull(c.distancia.takeIf { it > 0 }?.let(Cardio::km), c.tiempo.takeIf { it > 0 }?.let(Formato::reloj), c.rpe?.let { "RPE ${fmt(it)}" }).joinToString(" · "),
                alTocar = { e.hoja = { HojaCarrera(e, c) } },
            )
        }
    }
}

@Composable
private fun Curva(titulo: String, puntos: List<ProgresoCardio.Punto>, valor: (Double) -> String) {
    if (puntos.isEmpty()) {
        Texto("Todavía no hay datos.", Tipo.chico, tenue = true)
        return
    }
    Column {
        Texto(titulo, Tipo.chico, tenue = true)
        Texto(valor(puntos.last().valor), Tipo.cifra)
    }
    Grafico(puntos.map { it.valor }, fechaCorta(puntos.first().fecha), fechaCorta(puntos.last().fecha))
    Tabla(
        listOf("Fecha", "Detalle", "Valor"),
        puntos.reversed().map { listOf(fechaCorta(it.fecha), it.detalle, valor(it.valor)) },
        listOf(0.8f, 2f, 1f),
    )
}

@Composable
private fun HojaCarrera(e: Estado, c: Carrera) {
    var borrando by remember { mutableStateOf(false) }
    Column {
        Texto("${fechaCorta(c.fecha)} · ${Cardio.nombre(c)}", Tipo.titulo)
        Texto(
            listOfNotNull(
                c.distancia.takeIf { it > 0 }?.let(Cardio::km),
                c.tiempo.takeIf { it > 0 }?.let(Formato::reloj),
                Formato.ritmo(c.distancia, c.tiempo).takeIf { c.distancia > 0 && c.tiempo > 0 },
                c.fc?.let { "${fmt(it.media)} ppm" },
                c.cadencia?.let { "cadencia ${fmt(entreno.nucleo.jsRound(it))}" },
            ).joinToString(" · "),
            Tipo.chico, tenue = true,
        )
    }
    c.tramos?.let { Texto("${it.reps} × ${it.metros} m" + (it.cortado?.let { x -> " y $x m del cortado" } ?: "") + ", pausa ${Cardio.duracion(it.pausa)}", Tipo.chico) }
    c.nota.takeIf { it.isNotBlank() }?.let { Texto(it, Tipo.chico) }
    CajaRecorrido(e, c)
    Acciones {
        if (borrando) Boton("Sí, borrarla", { e.hacerCardio { borrar(c) }; e.hoja = null }, Variante.PELIGRO, icono = Iconos.Cerrar)
        else Boton("Borrar", { borrando = true }, Variante.PLANO, icono = Iconos.Cerrar)
        Boton("Listo", { e.hoja = null }, Variante.PRIMARIO, icono = Iconos.Hecho)
    }
}

/** Por dónde fue, si hay recorrido. La atribución es obligatoria donde se muestre el mapa. */
@Composable
private fun CajaRecorrido(e: Estado, c: Carrera) {
    val lineas by produceState(emptyList<List<PuntoPista>>(), c.id) { value = e.accionesCardio.recorrido(c) }
    if (lineas.isEmpty()) return
    val t = Tema.c
    Column {
        e.plataforma.Mapa(lineas, ColoresMapa(t.primario, t.fondo, isSystemInDarkTheme()), interactivo = false, Modifier.fillMaxWidth().height(Alto.mapa).clip(Radio.lg))
        Texto(ATRIBUCION_MAPA, Tipo.rotulo, tenue = true)
    }
}

/** La meta con fecha (ajuste `metaCardio`): por defecto, la prueba de 2.400 m. */
@Composable
fun PantallaMeta(e: Estado) {
    val meta by e.metaCardio.collectAsState()
    val m = meta
    var nombre by remember(m) { mutableStateOf(m?.nombre ?: "Prueba de 2.400 m") }
    var fecha by remember(m) { mutableStateOf(m?.fecha ?: "") }
    var metros by remember(m) { mutableStateOf((m?.metros ?: ProgresoCardio.METROS_TEST.toInt()).toString()) }
    var tiempo by remember(m) { mutableStateOf(m?.segundos?.let { Formato.reloj(it.toDouble()) } ?: "") }
    Cabecera("Meta", "una prueba con fecha", alVolver = { e.volver() })
    Column {
        Texto("NOMBRE", Tipo.rotulo, tenue = true)
        CampoTexto(nombre, { nombre = it })
    }
    Column {
        Texto("FECHA (AAAA-MM-DD)", Tipo.rotulo, tenue = true)
        CampoTexto(fecha, { fecha = it })
    }
    CampoNumero("metros", metros, { metros = it }, 100.0)
    Column {
        Texto("TIEMPO META", Tipo.rotulo, tenue = true)
        CampoTexto(tiempo, { tiempo = it })
    }
    val seg = Formato.aSegundos(tiempo)?.takeIf { it > 0 }
    val mts = metros.toIntOrNull()?.takeIf { it > 0 }
    if (seg != null && mts != null) Texto("Ritmo ${Formato.ritmo(mts.toDouble(), seg)}", Tipo.chico, tenue = true)
    val valida = runCatching { LocalDate.parse(fecha) }.isSuccess && seg != null && mts != null && nombre.isNotBlank()
    Acciones {
        if (m != null) Boton("Quitar meta", { e.hacerCardio { meta(null) }; e.volver() }, Variante.PLANO, icono = Iconos.Cerrar)
        Boton("Guardar", {
            e.hacerCardio { meta(MetaCardio(nombre.trim(), fecha.trim(), mts!!, entreno.nucleo.jsRound(seg!!).toInt())) }
            e.volver()
        }, Variante.PRIMARIO, icono = Iconos.Hecho, activo = valida, modifier = Modifier.fillMaxWidth())
    }
}
