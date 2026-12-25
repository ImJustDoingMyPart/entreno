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
import entreno.nucleo.Ejercicio
import entreno.nucleo.Escritura
import entreno.nucleo.Grupo
import entreno.nucleo.Mixtas
import entreno.nucleo.Clase
import entreno.nucleo.Nivel
import entreno.nucleo.Notacion
import entreno.nucleo.Periodizacion
import entreno.nucleo.Posturas
import entreno.nucleo.Prescripcion
import entreno.nucleo.Resultado
import entreno.nucleo.Rol
import entreno.nucleo.Sesiones
import entreno.nucleo.Variantes
import entreno.nucleo.fmt
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoPrescripcion
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Grupo as Lista
import entreno.ui.piezas.GrupoBotones
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

private val ORDINALES = listOf("primer", "segundo", "tercer", "cuarto", "quinto", "sexto", "séptimo", "octavo")

/** El título de un grupo de series en la lista: "Principal: 1 serie de 1 a 3". */
private fun tituloGrupo(p: Prescripcion, i: Int, mezcla: Mixtas.Mezcla?): String {
    val cuantas = Escritura.cuantas(p.grupos[i])
    mezcla?.porGrupo?.get(i)?.let { return "${it.replaceFirstChar(Char::uppercase)}: $cuantas" }
    return when (Notacion.rol(p, i)) {
        Rol.TOP -> "Principal: $cuantas"
        Rol.BACKOFF -> "Después: $cuantas"
        Rol.SERIES -> cuantas
    }
}

private fun detalleGrupo(g: Grupo, kilos: Double?, corporal: Boolean): String = listOfNotNull(
    g.rpe?.let { "esfuerzo " + if (it.min == it.max) fmt(it.min) else "${fmt(it.min)} a ${fmt(it.max)}" },
    Escritura.peso(g.carga),
    kilos?.takeIf { g.carga !is entreno.nucleo.Carga.Kg && !(g.segundos == true && it == 0.0) }?.let { if (corporal) "unos ${fmt(it)} kg de lastre" else "unos ${fmt(it)} kg" },
    Escritura.tecnica(g.extra),
    Escritura.variantes(g),
).joinToString(" · ")

/** Un ejercicio de un día: cuál es, sus series y su lugar en el día. */
@Composable
fun EditorSlot(e: Estado, d: Destino.Slot) {
    val p = e.programaEnEdicion()
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val o by e.opciones.collectAsState()
    val dia = p?.plantillas?.find { it.id == d.dia }
    val i = dia?.slots?.indexOfFirst { it.id == d.slot } ?: -1
    if (p == null || dia == null || i < 0) {
        Cabecera("Ejercicio", "ya no está en el programa", { e.volver() })
        return
    }
    val semana = e.semanaDe(p)
    val s = dia.slots[i].let { it.copy(prescripcion = Periodizacion.de(it, semana)) }
    val seHace = s.prescripcion.isNotBlank()
    val ej = ejercicios[s.ejercicioId]
    val leida = Notacion.interpretar(s.prescripcion)
    val pres = (leida as? Resultado.Ok)?.valor
    // La misma cuenta que arma el play, para decir cuántos kilos serían hoy.
    val previa = remember(p, dia, semana, ejercicios, sesiones, ajustes) {
        val ciclo = Sesiones.ultimoPaso(p, sesiones)?.ciclo
        Sesiones.armarSesion(p, Periodizacion.enSemana(dia, semana), ejercicios, sesiones, ajustes, false, "previa", e.ahora(), semana, ciclo).items.find { it.slotId == s.id }
    }

    Cabecera(ej?.nombre ?: "?", "${dia.nombre} · ${ORDINALES.getOrNull(i) ?: "${i + 1}º"} ejercicio de ${dia.slots.size}", { e.volver() })

    val cambiar = { e.hoja = { ElegirEjercicio(e, d) { id -> e.cambiarPrograma { it.conSlot(d.dia, d.slot) { x -> Periodizacion.enTodas(x) { Posturas.alCambiar(x.copy(prescripcion = it), id, ejercicios) }.copy(ejercicioId = id) } }; e.hoja = null } } }
    val raiz = ej?.let { Variantes.raiz(it, ejercicios) }
    val conVariantes = raiz != null && raiz.nivel != Nivel.ACCESORIO && (o.variantes || ej.variantes.isNotEmpty())
    val filas = buildList {
        add(Triple("Ejercicio", ej?.nombre ?: "?", cambiar))
        if (conVariantes) add(Triple("Variantes", ej!!.variantes.joinToString(", ").ifEmpty { "ninguna" }, { e.hoja = { VariantesEjercicio(e, d) } }))
    }
    Lista(filas) { (t, det, a) -> Entrar(t, det, a) }

    ej?.indicaciones?.let { Texto(it, Tipo.chico, tenue = true) }

    ElegirSemana(e, p)
    if (semana != null) {
        Lista(listOf(0)) { Entrar("Avance por semana", "armar todas las semanas desde la primera") { e.hoja = { HojaAvance(e, d) } } }
        Interruptor("Esta semana se hace", seHace, { v ->
            e.cambiarPrograma { it.conPrescripcion(d, semana, if (v) dia.slots[i].prescripcion else "") }
        })
    }

    // El texto se edita aparte y solo se guarda cuando se entiende.
    var modoTexto by remember(s.id, semana, seHace) { mutableStateOf(pres == null) }
    var borrador by remember(s.id, semana, seHace, modoTexto) { mutableStateOf(s.prescripcion) }
    val ofreceTexto = seHace && (o.texto || pres == null)
    if (ofreceTexto) Segmentado(listOf("Botones", "Texto"), if (modoTexto) 1 else 0, { it?.let { n -> modoTexto = n == 1 } })

    if (!seHace) {
        Texto("Vuelve a aparecer en las semanas en que se hace.", Tipo.chico, tenue = true)
    } else if (modoTexto) {
        CampoPrescripcion(borrador, { v ->
            borrador = v
            if (Notacion.interpretar(v) is Resultado.Ok) e.cambiarPrograma { it.conPrescripcion(d, semana, v) }
        })
        (Notacion.interpretar(borrador) as? Resultado.Error)?.let { AvisoCaja("${it.error.replaceFirstChar(Char::uppercase)}. Queda guardado lo último que se entendió.", alto = true) }
        Lista(listOf(0)) { Entrar("Notación", "cómo se escribe cada cosa") { e.ir(Destino.Notacion) } }
    } else if (pres != null) {
        val mezcla = ej?.let { Mixtas.de(it, s.prescripcion, ejercicios) }
        Seccion(if (mezcla != null) "Series mixtas" else "Series") {
            Lista(pres.grupos.indices.toList()) { g ->
                val kilos = previa?.series?.firstOrNull { it.grupo == g && it.tipo == null }?.objetivo?.peso
                Entrar(tituloGrupo(pres, g, mezcla), detalleGrupo(pres.grupos[g], kilos, ej?.corporal ?: false)) { e.hoja = { HojaGrupo(e, d, g) } }
            }
        }
        Boton("Agregar otras series", {
            // Nacen como la última, sin técnica ni peso, que es lo más común en unas back-off.
            val nuevo = pres.grupos.last().copy(extra = null, carga = null)
            e.cambiarPrograma { it.conPrescripcion(d, semana, Escritura.escribir(pres.copy(grupos = pres.grupos + nuevo))) }
            e.hoja = { HojaGrupo(e, d, pres.grupos.size) }
        }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        // Mismas repeticiones y esfuerzo que la última, y la hoja abierta en lo que cambia.
        if ((o.mixtas || mezcla != null) && ej?.clase != Clase.YOGA) Boton("Agregar series con otra variante", {
            val nuevo = pres.grupos.last().copy(series = 1, extra = null, carga = null, variantes = null, sin = null)
            e.cambiarPrograma { it.conPrescripcion(d, semana, Escritura.escribir(pres.copy(grupos = pres.grupos + nuevo))) }
            e.hoja = { HojaGrupo(e, d, pres.grupos.size, porVariantes = true) }
        }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    }

    Column {
        if (i > 0 && (o.superseries || s.superserie))
            Interruptor("Alternar con el anterior (superserie)", s.superserie, { v -> e.cambiarPrograma { it.conSlot(d.dia, d.slot) { x -> x.copy(superserie = v) } } })
        if (o.salteables || s.opcional == true)
            Interruptor("Se puede saltear", s.opcional == true, { v -> e.cambiarPrograma { it.conSlot(d.dia, d.slot) { x -> x.copy(opcional = v) } } })
    }
    fun mover(n: Int) = e.cambiarPrograma { pr -> pr.conDia(d.dia) { x -> x.copy(slots = x.slots.movido(i, n)) } }
    Acciones {
        GrupoBotones(listOf<Pair<String, () -> Unit>>("Subir" to { mover(-1) }, "Bajar" to { mover(1) }))
        Boton("Quitar", {
            e.volver()
            e.cambiarPrograma { pr -> pr.conDia(d.dia) { x -> x.copy(slots = x.slots.filter { it.id != d.slot }) } }
        }, Variante.PELIGRO, chico = true, icono = Iconos.Cerrar)
    }
}

/** Las casillas de variantes del ejercicio: llevan al de la familia que tiene esa combinación. */
@Composable
internal fun VariantesEjercicio(e: Estado, d: Destino.Slot) {
    val p = e.programaEnEdicion()
    val ejercicios by e.ejercicios.collectAsState()
    val s = p?.plantillas?.find { it.id == d.dia }?.slots?.find { it.id == d.slot } ?: return
    val ej = ejercicios[s.ejercicioId] ?: return
    val raiz = Variantes.raiz(ej, ejercicios)
    // Lo marcado y todavía sin crear queda acá, para no sembrar ejercicios a medio armar.
    var elegidas by remember(s.ejercicioId) { mutableStateOf(ej.variantes) }
    val existe = Variantes.resolver(raiz, elegidas, ejercicios.values)

    fun marcar(vs: List<String>) {
        elegidas = vs
        val otro = Variantes.resolver(raiz, vs, ejercicios.values) ?: return
        if (otro.id != s.ejercicioId) e.cambiarPrograma { it.conSlot(d.dia, d.slot) { x -> x.copy(ejercicioId = otro.id) } }
    }

    Texto("Variantes", Tipo.titulo)
    Casillas(Variantes.casillas(Variantes.familia(raiz, ejercicios.values)), elegidas, ::marcar)
    if (existe == null) {
        val nuevo: Ejercicio = Variantes.derivar(raiz, elegidas, "")
        AvisoCaja("«${nuevo.nombre}» todavía no existe.")
        Acciones {
            Boton("Volver", { elegidas = ej.variantes }, Variante.PLANO, icono = Iconos.Deshacer)
            Boton("Crear y usar", {
                val x = nuevo.copy(id = nuevoId())
                e.guardarEjercicio(x)
                e.cambiarPrograma { it.conSlot(d.dia, d.slot) { y -> y.copy(ejercicioId = x.id) } }
                e.hoja = null
            }, Variante.PRIMARIO, icono = Iconos.Mas)
        }
    } else Boton("Listo", { e.hoja = null }, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
}

/** Un interruptor por casilla. Tempo pide su valor: queda marcado recién cuando se escribe. */
@Composable
internal fun Casillas(casillas: List<String>, elegidas: List<String>, alCambiar: (List<String>) -> Unit) {
    var tempoAbierto by remember { mutableStateOf(false) }
    Column {
        for (c in casillas) {
            val puesta = elegidas.any { Variantes.casilla(it) == c }
            if (c == "tempo") {
                Interruptor("Tempo", puesta || tempoAbierto, { si ->
                    tempoAbierto = si
                    if (!si && puesta) alCambiar(Variantes.alternar(elegidas, c))
                })
                if (puesta || tempoAbierto) {
                    var t by remember { mutableStateOf(elegidas.firstOrNull { Variantes.casilla(it) == "tempo" }?.removePrefix("tempo")?.trim() ?: "") }
                    CampoTexto(t, { v ->
                        t = v
                        if (Regex("""\d+(-\d+)+""").matches(v.trim())) alCambiar(elegidas.filter { Variantes.casilla(it) != "tempo" } + "tempo ${v.trim()}")
                    })
                    Texto("Segundos de cada parte, separados con guion: 3-1-0.", Tipo.chico, tenue = true)
                }
            } else Interruptor(c.replaceFirstChar(Char::uppercase), puesta, { alCambiar(Variantes.alternar(elegidas, c)) })
        }
    }
}

/** El grupo de series que está escrito, o null si ya no está. */
internal fun grupoDe(linea: String, i: Int): Pair<Prescripcion, Grupo>? {
    val p = (Notacion.interpretar(linea) as? Resultado.Ok)?.valor ?: return null
    return p.grupos.getOrNull(i)?.let { p to it }
}
