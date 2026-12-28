package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Calculos
import entreno.nucleo.Ejercicio
import entreno.nucleo.Formato
import entreno.nucleo.Nivel
import entreno.nucleo.jsRound
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Barra
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Grafico
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Pestanas
import entreno.ui.piezas.Portada
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Tabla
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo
import kotlinx.datetime.TimeZone

private const val PESTANAS = 3
private const val ULTIMAS = 8
private const val DIA_MS = 86_400_000L
private const val SEMANA_MS = 7 * DIA_MS

private fun medios(x: Double) = jsRound(x * 2) / 2

private fun corta(t: Long, zona: TimeZone) = Calculos.diaLocal(t, zona).let { "${it.day}/${it.month.ordinal + 1}" }

/** La curva del e1RM de un ejercicio, sus últimas veces, lo pedido contra lo hecho y el volumen de la semana. */
@Composable
fun Progreso(e: Estado) {
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val zona = remember { TimeZone.currentSystemDefault() }
    val bw = ajustes.pesoCorporal

    Portada("Progreso")
    // Los que tienen de qué hablar: algo registrado o una referencia. Los básicos más usados van en las pestañas.
    val veces = remember(ejercicios, sesiones) { ejercicios.values.associate { it.id to Calculos.apariciones(it.id, sesiones).size } }
    val conDatos = ejercicios.values
        .filter { it.archivado != true && (it.e1rmRef != null || (veces[it.id] ?: 0) > 0) }
        .sortedWith(compareBy({ it.nivel.ordinal }, { -(veces[it.id] ?: 0) }, { it.nombre }))
    if (conDatos.isEmpty()) {
        Texto("Todavía no hay sesiones registradas.", tenue = true)
        return
    }
    val principales = conDatos.filter { it.nivel == Nivel.BASICO }.take(PESTANAS).ifEmpty { conDatos.take(PESTANAS) }
    var elegido by remember { mutableStateOf<String?>(null) }
    val ej = conDatos.find { it.id == elegido } ?: principales.first()

    Pestanas(principales.map { it.nombre }, principales.indexOfFirst { it.id == ej.id }, { elegido = principales[it].id })
    if (conDatos.size > principales.size) Boton(
        if (ej in principales) "Otro ejercicio" else ej.nombre,
        {
            e.hoja = {
                Texto("Ver el progreso de", Tipo.titulo)
                Grupo(conDatos) { x -> Entrar(x.nombre) { elegido = x.id; e.hoja = null } }
            }
        },
        if (ej in principales) Variante.PLANO else Variante.NORMAL, chico = true, icono = Iconos.Siguiente,
    )

    val puntos = Calculos.serieE1rm(ej, sesiones, bw)
    val sosten = Calculos.serieSosten(ej, sesiones)
    // Lo que solo se sostiene no tiene e1RM: su curva es en segundos.
    if (sosten.isNotEmpty() && puntos.isEmpty()) CurvaSosten(sosten, zona) else Curva(e, ej, puntos, zona)

    for (f in Calculos.senalesFatiga(ej, sesiones, bw)) AvisoCaja("Señal de fatiga: $f.")

    val apariciones = Calculos.apariciones(ej.id, sesiones).take(ULTIMAS)
    if (apariciones.isNotEmpty()) Seccion("Últimas veces") {
        // La columna de las back-offs solo si alguna vez las hubo; los kilos van sin unidad para que entren.
        val conDespues = apariciones.any { (_, item) -> item.series.any { it.grupo > 0 && it.hecho != null } }
        Tabla(
            listOfNotNull("Fecha", (if (sosten.isEmpty()) "Series, en kg" else "Series").takeIf { !conDespues } ?: "Principal", "Después".takeIf { conDespues }, "e1RM"),
            apariciones.map { (s, item) ->
                fun de(top: Boolean?) = item.series.filter { top == null || (it.grupo == 0) == top }.filter { it.hecho != null }
                    .joinToString("\n") { Formato.hecha(it.hecho!!, ej.corporal, it.sostenida).replace(" kg", "") }.ifEmpty { "—" }
                val mejor = Calculos.mejorE1rm(item, ej, s.pesoCorporal ?: bw)
                listOfNotNull(corta(s.inicio, zona), de(true.takeIf { conDespues }), if (conDespues) de(false) else null, mejor?.let { Formato.kg(medios(it)) } ?: "—")
            },
            if (conDespues) listOf(0.7f, 1.6f, 1.6f, 0.7f) else listOf(0.7f, 2.4f, 0.7f),
        )
    }

    val dv = Calculos.desvios(ej, sesiones, bw)
    if (dv.top.n > 0 || dv.backoff.n > 0) Seccion("Pedido contra hecho") {
        Tabla(
            listOf("", "RPE", "reps", "contra la tabla"),
            listOfNotNull(
                listOf("principal", Formato.signo(dv.top.rpe), Formato.signo(dv.top.reps), "—").takeIf { dv.top.n > 0 },
                listOf("después", Formato.signo(dv.backoff.rpe), Formato.signo(dv.backoff.reps), Formato.signo(dv.backoff.contraTabla)).takeIf { dv.backoff.n > 0 },
            ),
            listOf(1.2f, 1f, 1f, 1.2f),
        )
        Texto("Promedio de las últimas 6 sesiones. Positivo: más duro, o más repeticiones, que lo pedido.", Tipo.chico, tenue = true)
    }

    Volumen(e, zona)
}

@Composable
private fun Curva(e: Estado, ej: Ejercicio, puntos: List<Calculos.PuntoE1rm>, zona: TimeZone) {
    Acciones {
        Column {
            Texto(if (ej.corporal) "e1RM, total con el cuerpo" else "e1RM", Tipo.chico, tenue = true)
            Texto((puntos.lastOrNull()?.e1rm ?: ej.e1rmRef)?.let { "${Formato.kg(medios(it))} kg" } ?: "—", Tipo.cifra)
        }
        if (puntos.size > 1) {
            val semanas = maxOf(1L, (puntos.last().fecha - puntos.first().fecha) / SEMANA_MS)
            val cambio = medios(puntos.last().e1rm - puntos.first().e1rm)
            Insignia("${Formato.signo(cambio)} en $semanas sem", glifo = Iconos.Sube.takeIf { cambio > 0 })
        }
    }
    if (puntos.isNotEmpty()) Grafico(puntos.map { medios(it.e1rm) }, corta(puntos.first().fecha, zona), corta(puntos.last().fecha, zona))
    else Texto("Todavía no hay series registradas con RPE: el número es la referencia cargada a mano.", Tipo.chico, tenue = true)
    Grupo(listOf(0)) {
        Entrar("Máximo estimado, a mano", ej.e1rmRef?.let { "${Formato.kg(it)} kg" } ?: "sin cargar") { e.ir(Destino.EditarEjercicio(ej.id)) }
    }
}

@Composable
private fun CurvaSosten(puntos: List<Calculos.PuntoSosten>, zona: TimeZone) {
    Column {
        Texto("lo más que la sostuviste la última vez", Tipo.chico, tenue = true)
        Texto("${puntos.last().segundos} s", Tipo.cifra)
    }
    Grafico(puntos.map { it.segundos.toDouble() }, corta(puntos.first().fecha, zona), corta(puntos.last().fecha, zona))
}

@Composable
private fun Volumen(e: Estado, zona: TimeZone) {
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    var anterior by remember { mutableStateOf(false) }
    val semana = Calculos.semanaDe(e.ahora() - if (anterior) SEMANA_MS else 0L, zona)
    val filas = Calculos.volumenSemanal(sesiones, ejercicios, semana, zona).entries.filter { it.value > 0 }.sortedByDescending { it.value }
    Seccion("Series por músculo") {
        Segmentado(listOf("Esta semana", "La anterior"), if (anterior) 1 else 0, { it?.let { n -> anterior = n == 1 } })
        if (filas.isEmpty()) Texto("Sin sesiones cerradas en esa semana.", Tipo.chico, tenue = true)
        val tope = maxOf(1.0, filas.firstOrNull()?.value ?: 1.0)
        for ((musculo, v) in filas) Column {
            Fila(Modifier.fillMaxWidth()) {
                Texto(musculo, Tipo.chico, modifier = Modifier.weight(1f))
                Texto(Formato.kg(v), Tipo.chico, tenue = true)
            }
            Barra((v / tope).toFloat())
        }
        Texto("1 para el músculo que se busca, 0,5 para el que acompaña.", Tipo.chico, tenue = true)
    }
}
