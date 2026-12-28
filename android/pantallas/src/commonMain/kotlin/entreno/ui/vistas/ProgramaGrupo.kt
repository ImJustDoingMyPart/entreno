package entreno.ui.vistas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Carga
import entreno.nucleo.Medida
import entreno.nucleo.Escritura
import entreno.nucleo.Extra
import entreno.nucleo.Grupo
import entreno.nucleo.Periodizacion
import entreno.nucleo.Rango
import entreno.nucleo.Variantes
import entreno.nucleo.fmt
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.Ficha
import entreno.ui.piezas.Fichas
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo as Lista
import entreno.ui.piezas.Marca
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

private enum class Parte { GRUPO, PESO, TECNICA, VARIANTES }

/**
 * Un campo numérico atado a un valor guardado: lo escrito se queda mientras no se entienda, y se pone al
 * día si el valor cambia por otro lado.
 */
@Composable
internal fun Numero(rotulo: String, valor: Double?, paso: Double, modifier: Modifier = Modifier, alCambiar: (Double?) -> Unit) {
    var t by remember { mutableStateOf(valor?.let(::fmt) ?: "") }
    LaunchedEffect(valor) { if (numero(t) != valor) t = valor?.let(::fmt) ?: "" }
    CampoNumero(rotulo, t, { v ->
        t = v
        if (v.isBlank()) alCambiar(null) else numero(v)?.let(alCambiar)
    }, paso, modifier)
}

/** La hoja de un grupo de series: lo básico a la vista y lo demás en filas que dicen qué está elegido. */
@Composable
internal fun HojaGrupo(e: Estado, d: Destino.Slot, i: Int, porVariantes: Boolean = false) {
    val p = e.programaEnEdicion()
    val o by e.opciones.collectAsState()
    val ejercicios by e.ejercicios.collectAsState()
    val semana = e.semanaDe(p)
    val s = p?.plantillas?.find { it.id == d.dia }?.slots?.find { it.id == d.slot }?.let { it.copy(prescripcion = Periodizacion.de(it, semana)) } ?: return
    val (pres, g) = grupoDe(s.prescripcion, i) ?: return
    val ej = ejercicios[s.ejercicioId]
    val sostenida = g.segundos == true
    var parte by remember { mutableStateOf(if (porVariantes) Parte.VARIANTES else Parte.GRUPO) }

    fun guardar(x: Grupo) = e.cambiarPrograma { pr ->
        // Por fatiga hacen falta los dos: sin RPE o sin repeticiones la línea no se entendería.
        if (x.extra is Extra.Fatiga && (x.rpe == null || x.reps == null)) return@cambiarPrograma pr
        pr.conPrescripcion(d, semana, Escritura.escribir(pres.copy(grupos = pres.grupos.mapIndexed { j, z -> if (j == i) x else z })))
    }

    when (parte) {
        Parte.GRUPO -> {
            Column {
                Texto((ej?.nombre ?: "?") + (semana?.let { " · semana $it" } ?: ""), Tipo.chico, tenue = true)
                Texto(Escritura.cuantas(g), Tipo.titulo)
                Texto(Escritura.peso(g.carga)?.replaceFirstChar(Char::uppercase) ?: if (sostenida || ej?.pidePeso == false) "Sin peso" else "El peso lo calcula la app", Tipo.chico, tenue = true)
            }
            if (o.fallo || sostenida || ej?.anota == Medida.SEGUNDOS || g.reps == null || g.alMenos || g.tiempo != null) ElegirObjetivo(g, ::guardar)
            if (g.tiempo == null) Numero("series", g.series.toDouble(), 1.0) { v ->
                v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(series = it)) }
            }
            val t = g.tiempo
            if (t != null) Numero("minutos", t / 60.0, 1.0) { v -> v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(tiempo = it * 60)) } }
            g.reps?.let { r ->
                val que = if (sostenida) "segundos" else "repeticiones"
                val salto = if (sostenida) 5.0 else 1.0
                if (o.rangos || r.min != r.max) Fila {
                    Numero("$que, desde", r.min, salto, Modifier.weight(1f)) { v -> v?.takeIf { it >= 1 }?.let { guardar(g.copy(reps = Rango(it, maxOf(it, r.max)))) } }
                    Numero("hasta", r.max, salto, Modifier.weight(1f)) { v -> v?.takeIf { it >= r.min }?.let { guardar(g.copy(reps = Rango(r.min, it))) } }
                } else Numero(que, r.min, salto) { v -> v?.takeIf { it >= 1 }?.let { guardar(g.copy(reps = Rango(it))) } }
            }
            val r = g.rpe
            Column(verticalArrangement = Arrangement.spacedBy(Esp.x1)) {
                if (r != null && (o.rangos || r.min != r.max)) Fila {
                    Numero("esfuerzo, desde", r.min, 0.5, Modifier.weight(1f)) { v ->
                        guardar(g.copy(rpe = v?.takeIf { it <= 10 }?.let { Rango(it, maxOf(it, r.max)) } ?: if (v == null) null else r))
                    }
                    Numero("hasta", r.max, 0.5, Modifier.weight(1f)) { v -> v?.takeIf { it >= r.min && it <= 10 }?.let { guardar(g.copy(rpe = Rango(r.min, it))) } }
                } else Numero("esfuerzo (RPE)", r?.min, 0.5) { v ->
                    if (v == null) guardar(g.copy(rpe = null)) else if (v in 1.0..10.0) guardar(g.copy(rpe = Rango(v)))
                }
                val quedan = r?.takeIf { it.min == it.max }?.let { 10 - it.min }
                if (r == null) Texto("Sin esfuerzo pedido.", Tipo.chico, tenue = true)
                else if (sostenida) Texto("10 quiere decir que no aguantabas ni un segundo más.", Tipo.chico, tenue = true)
                else if (quedan != null) Texto("${fmt(r.min)} quiere decir que al terminar te quedaban ${fmt(quedan)} repeticiones.", Tipo.chico, tenue = true)
            }
            val filas = buildList {
                if ((ej?.pidePeso != false && (o.kilos || o.porcentajes)) || g.carga != null) add(Triple("Peso", Escritura.peso(g.carga) ?: if (sostenida) "Sin peso pedido" else "Lo calcula la app", Parte.PESO))
                if ((o.tecnicas && !sostenida) || g.extra != null) add(Triple("Técnica", tecnica(g.extra), Parte.TECNICA))
                if ((o.mixtas && ej?.clase == null) || g.variantes != null || g.sin != null) add(Triple("Variantes de estas series", Escritura.variantes(g) ?: "las del ejercicio", Parte.VARIANTES))
            }
            if (filas.isNotEmpty()) Lista(filas) { (t2, det, a) -> Entrar(t2, det) { parte = a } }
            Acciones {
                if (pres.grupos.size > 1) Boton("Quitar", {
                    e.hoja = null
                    e.quitar("Quitaste ${Escritura.cuantas(g)}.") { pr -> pr.conPrescripcion(d, semana, Escritura.escribir(pres.copy(grupos = pres.grupos.filterIndexed { j, _ -> j != i }))) }
                }, Variante.PELIGRO, icono = Iconos.Cerrar) else Texto("")
                Boton("Listo", { e.hoja = null }, Variante.PRIMARIO, icono = Iconos.Hecho)
            }
        }
        Parte.PESO -> {
            Texto("Peso", Tipo.titulo)
            val c = g.carga
            val dia = c is Carga.Pct && c.base == Carga.Base.DIA
            val ref = c is Carga.Pct && c.base == Carga.Base.REF
            Lista(
                buildList {
                    add(Eleccion(if (sostenida) "Sin peso pedido" else "Lo calcula la app", if (sostenida) "Con el cuerpo, o lo que uses ese día" else "Según tu historial y el esfuerzo pedido", c == null) { guardar(g.copy(carga = null)) })
                    if (o.kilos || c is Carga.Kg) add(Eleccion("Kilos fijos", "Siempre el peso que pongas", c is Carga.Kg) { guardar(g.copy(carga = Carga.Kg(c?.takeIf { it is Carga.Kg }?.valor ?: 20.0))) })
                    if ((o.porcentajes && !sostenida) || dia) add(Eleccion("% de tu máximo de hoy", "Sale de la primera serie pesada del día", dia) { guardar(g.copy(carga = Carga.Pct(70.0, Carga.Base.DIA))) })
                    if ((o.porcentajes && !sostenida) || ref) add(Eleccion("% de tu máximo de referencia", "El que anotaste en el ejercicio", ref) { guardar(g.copy(carga = Carga.Pct(70.0, Carga.Base.REF))) })
                    if (i > 0 && (o.porcentajes || c is Carga.Rel)) add(Eleccion("Respecto de la serie principal", "Por ejemplo, 10 % menos que la de hoy", c is Carga.Rel) { guardar(g.copy(carga = Carga.Rel(-10.0))) })
                },
            ) { Opcion(it) }
            when (c) {
                is Carga.Kg -> Numero(if (ej?.corporal == true) "kilos de lastre" else "kilos", c.valor, 2.5) { v -> v?.takeIf { it >= 0 }?.let { guardar(g.copy(carga = Carga.Kg(it))) } }
                is Carga.Pct -> Numero("%", c.valor, 2.5) { v -> v?.takeIf { it > 0 }?.let { guardar(g.copy(carga = c.copy(valor = it))) } }
                is Carga.Rel -> Numero("% de diferencia (negativo es menos)", c.valor, 2.5) { v -> v?.takeIf { it != 0.0 }?.let { guardar(g.copy(carga = Carga.Rel(it))) } }
                null -> {}
            }
            Volver { parte = Parte.GRUPO }
        }
        Parte.TECNICA -> {
            Texto("Técnica", Tipo.titulo)
            val x = g.extra
            Lista(
                listOf(
                    Eleccion("Ninguna", "Series comunes", x == null) { guardar(g.copy(extra = null)) },
                    Eleccion("Dropset", "Sin descansar, bajás el peso y seguís", x is Extra.Drop) { guardar(g.copy(extra = Extra.Drop(2, 20.0))) },
                    Eleccion("Myo-reps", "Una serie larga y varias cortas casi sin pausa", x is Extra.Myo) { guardar(g.copy(extra = Extra.Myo(4, 5))) },
                    Eleccion("Cluster", "Pausas cortas dentro de la misma serie", x is Extra.Cluster) { guardar(g.copy(extra = Extra.Cluster(20))) },
                    Eleccion("Por fatiga", "Con menos peso, hasta que te cueste como la primera", x is Extra.Fatiga) {
                        if (x !is Extra.Fatiga) guardar(g.copy(extra = Extra.Fatiga(5.0), reps = g.reps ?: Rango(5.0), rpe = g.rpe ?: Rango(8.0), tiempo = null, alMenos = false))
                    },
                ),
            ) { Opcion(it) }
            when (x) {
                is Extra.Drop -> Fila {
                    Numero("bajadas", x.veces.toDouble(), 1.0, Modifier.weight(1f)) { v -> v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(extra = x.copy(veces = it))) } }
                    Numero("% que baja", x.pct, 5.0, Modifier.weight(1f)) { v -> v?.takeIf { it > 0 && it <= 100 }?.let { guardar(g.copy(extra = x.copy(pct = it))) } }
                }
                is Extra.Myo -> Fila {
                    Numero("miniseries", x.series.toDouble(), 1.0, Modifier.weight(1f)) { v -> v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(extra = x.copy(series = it))) } }
                    Numero("repeticiones", x.reps.toDouble(), 1.0, Modifier.weight(1f)) { v -> v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(extra = x.copy(reps = it))) } }
                }
                is Extra.Cluster -> Numero("segundos de pausa", x.pausa.toDouble(), 5.0) { v -> v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(extra = Extra.Cluster(it))) } }
                is Extra.Fatiga -> {
                    Fila {
                        Numero("% de fatiga", x.pct, 2.5, Modifier.weight(1f)) { v -> v?.takeIf { it > 0 && it <= 30 }?.let { guardar(g.copy(extra = x.copy(pct = it))) } }
                        Numero("máximo de series", x.max.toDouble(), 1.0, Modifier.weight(1f)) { v -> v?.toInt()?.takeIf { it >= 1 }?.let { guardar(g.copy(extra = x.copy(max = it))) } }
                    }
                    Texto("Se agregan con un ${fmt(x.pct)} % menos de peso, de a una, hasta que la fuerza estimada caiga ese porcentaje.", Tipo.chico, tenue = true)
                }
                null -> {}
            }
            Volver { parte = Parte.GRUPO }
        }
        Parte.VARIANTES -> {
            Texto("Variantes de estas series", Tipo.titulo)
            val base = ej?.variantes.orEmpty().map(Variantes::normal)
            Casillas(ej?.let { x -> Variantes.raiz(x, ejercicios).let { Variantes.ofrecidas(it, listOf(it, x)) } }.orEmpty().filter { it in Variantes.CATALOGO }, ej?.let { Variantes.aplicar(it.variantes, g) }.orEmpty()) { vs ->
                val puestas = vs.map(Variantes::normal)
                guardar(g.copy(variantes = puestas.filter { it !in base }.ifEmpty { null }, sin = base.filter { it !in puestas }.ifEmpty { null }))
            }
            Volver { parte = Parte.GRUPO }
        }
    }
}

/** Hasta dónde va cada serie. Elegir uno cambia los números de abajo. */
@Composable
internal fun ElegirObjetivo(g: Grupo, alCambiar: (Grupo) -> Unit) {
    val sostenida = g.segundos == true
    val reps = g.reps?.takeIf { !sostenida } ?: Rango(8.0)
    val opciones = listOf(
        Eleccion("Repeticiones", null, g.reps != null && !g.alMenos && !sostenida) { alCambiar(g.copy(reps = reps, alMenos = false, tiempo = null, segundos = null)) },
        Eleccion("Mínimo", "Esas repeticiones o más.", g.alMenos && !sostenida) { alCambiar(g.copy(reps = reps, alMenos = true, tiempo = null, segundos = null)) },
        Eleccion("Al fallo", "Hasta que no salga otra.", g.reps == null && g.tiempo == null) { alCambiar(g.copy(reps = null, alMenos = false, tiempo = null, segundos = null)) },
        // Sin técnica ni porcentajes, que no existen para una posición sostenida.
        Eleccion("Segundos", null, sostenida) {
            if (!sostenida) alCambiar(g.copy(reps = Rango(30.0), alMenos = false, tiempo = null, segundos = true, extra = null, carga = g.carga.takeIf { it is Carga.Kg }))
        },
        Eleccion("AMRAP", "Todas las repeticiones que salgan en ese tiempo.", g.tiempo != null) { alCambiar(g.copy(series = 1, reps = null, alMenos = false, tiempo = g.tiempo ?: (7 * 60), segundos = null)) },
    )
    Rotulado("objetivo") {
        Fichas { for (x in opciones) Ficha(x.titulo, if (x.elegida) Marca.SI else Marca.NO, x.alTocar) }
    }
    opciones.find { it.elegida }?.detalle?.let { Texto(it, Tipo.chico, tenue = true) }
}

private fun tecnica(x: Extra?) = when (x) {
    null -> "Ninguna"
    is Extra.Drop -> "Dropset: ${x.veces} bajadas del ${fmt(x.pct)} %"
    is Extra.Myo -> "Myo-reps: ${x.series} miniseries de ${x.reps}"
    is Extra.Cluster -> "Cluster: pausas de ${x.pausa} s"
    is Extra.Fatiga -> "Por fatiga: ${fmt(x.pct)} %, máximo ${x.max}"
}

/** Una opción de una elección: el nombre, qué hace y la marca en la elegida. */
internal data class Eleccion(val titulo: String, val detalle: String?, val elegida: Boolean, val alTocar: () -> Unit)

@Composable
internal fun Opcion(o: Eleccion) =
    FilaLista(o.titulo, o.detalle, glifo = if (o.elegida) Iconos.Resuelta else Iconos.Pendiente, tinteGlifo = if (o.elegida) Tema.c.texto else null, alTocar = o.alTocar)

@Composable
private fun Volver(alTocar: () -> Unit) = Boton("Listo", alTocar, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
