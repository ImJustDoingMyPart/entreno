package entreno.ui.vistas

import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Item
import androidx.compose.ui.Modifier
import entreno.ui.tema.Iconos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import entreno.datos.Acciones
import entreno.nucleo.Calendario
import entreno.nucleo.Estres
import entreno.nucleo.Formato
import entreno.nucleo.Mixtas
import entreno.nucleo.Periodizacion
import entreno.nucleo.Plantilla
import entreno.nucleo.Sesion
import entreno.nucleo.Sesiones
import entreno.nucleo.Ejercicio
import entreno.nucleo.ItemSesion
import entreno.nucleo.TipoSerie
import entreno.ui.piezas.Atado
import entreno.ui.Estado
import entreno.ui.Vista
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Pestanas
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Tipo

/** Hoy: lo que toca de la rotación, con la vista previa armada con la misma función que el play. */
@Composable
fun Hoy(e: Estado) {
    val abierta by e.abierta.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val programas by e.programas.collectAsState()
    val saltos by e.saltos.collectAsState()
    val estres by e.estres.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val ejercicios by e.ejercicios.collectAsState()

    var hoy by remember { mutableStateOf<Acciones.Hoy?>(null) }
    var elegida by remember { mutableStateOf<String?>(null) }
    var semanaElegida by remember { mutableStateOf<Int?>(null) }
    var conOpcionales by remember { mutableStateOf(true) }
    var previa by remember { mutableStateOf<Sesion?>(null) }

    LaunchedEffect(sesiones, programas, saltos, estres) { hoy = e.acciones.hoy() }
    val plantilla = hoy?.let { h -> h.programa.plantillas.find { it.id == elegida } ?: h.plantilla }
    val semana = hoy?.semana?.let { semanaElegida ?: it }
    LaunchedEffect(plantilla, semana, conOpcionales, sesiones, ajustes, ejercicios) { previa = plantilla?.let { e.acciones.previa(it, conOpcionales, semana) } }

    // Un respaldo que falla en silencio es como no tenerlo: se avisa donde se mira siempre.
    val respaldo by e.plataforma.respaldoAuto.collectAsState()
    respaldo.error?.let { AvisoCaja("El respaldo automático falló: $it. Revisalo en Ajustes.", alto = true) }

    abierta?.let { s ->
        Caja(destacada = true, alTocar = { e.vista = Vista.PLAY }) {
            Texto("Sesión en curso", Tipo.rotulo, tenue = true)
            Texto(s.nombre, Tipo.titulo)
            Boton("Seguir", { e.vista = Vista.PLAY }, Variante.PRIMARIO, icono = Iconos.Empezar)
        }
        return
    }

    val h = hoy
    if (h == null || plantilla == null) {
        // Mientras se lee la base no hay nada para decir.
        if (h == null && programas.any { it.plantillas.isNotEmpty() }) return
        Texto(if (programas.isEmpty()) "Todavía no hay ninguna rutina." else "La rutina en uso no tiene días.", tenue = true)
        Boton("Armar la rutina", { e.vista = Vista.PROGRAMA }, Variante.PRIMARIO, icono = Iconos.Programa)
        if (programas.isEmpty()) Boton("Importar un respaldo", { e.plataforma.elegirRespaldo() }, icono = Iconos.Importar)
        return
    }

    for (a in h.avisos) AvisoCaja(a.texto, a.nivel == Estres.NivelAviso.ALTO)

    val juntado = remember(h.programa) { Periodizacion.juntar(h.programa)?.takeIf { it.porNombre } }
    if (juntado != null) Caja {
        Texto("Los programas ahora tienen semanas", Tipo.titulo)
        JuntarSemanas(juntado) { elegida = null; e.juntarSemanas(juntado) }
    }

    h.subidas?.let { CierreCiclo(e, h.programa, h.ciclo!!, it, ejercicios) }

    val cal = h.calendario
    val empezar = { p: Plantilla -> e.hacer { empezar(p, conOpcionales, semana) }; elegida = null; semanaElegida = null }
    // Lo que quedó de otro día: debajo de lo de hoy, o primero si hoy no toca nada.
    @Composable
    fun quedaron() {
        for (t in cal?.quedaron.orEmpty()) TurnoDelDia("quedó del ${Calendario.nombre(t.fecha)}", t.plantilla, ejercicios) {
            Boton("Hacerlo hoy", { empezar(t.plantilla) }, icono = Iconos.Empezar)
            Boton("Saltear", { e.hacer { saltear(h.programa, t.plantilla, semana, t.fecha.toString()) } }, Variante.PLANO, chico = true, icono = Iconos.Saltar)
        }
    }
    if (cal != null && cal.tocan.isEmpty() && elegida == null) {
        quedaron()
        NadaHoy(cal) { elegida = plantilla.id }
        Deshecho(e, h)
        return
    }

    val turno = cal?.tocan?.find { it.plantilla.id == plantilla.id }
    Caja(destacada = true) {
        Texto(if (cal == null) h.programa.nombre else if (turno != null) "toca hoy" else "fuera de su día", Tipo.rotulo, tenue = true)
        Texto(plantilla.nombre, Tipo.titulo)
        if (h.programa.plantillas.size > 1) Pestanas(h.programa.plantillas.map { it.nombre }, h.programa.plantillas.indexOfFirst { it.id == plantilla.id }, { elegida = h.programa.plantillas[it].id })
        if (semana != null) Boton("Semana $semana de ${h.programa.semanas}", {
            e.hoja = { HojaSemana(h.programa.semanas!!, semana, h.semana!!) { semanaElegida = it; e.hoja = null } }
        }, Variante.PLANO, chico = true)
        if (plantilla.slots.any { it.opcional == true }) {
            Boton(if (conOpcionales) "Con los salteables" else "Sin los salteables", { conOpcionales = !conOpcionales }, Variante.PLANO, chico = true)
        }
        previa?.let { p ->
            for (i in p.items.indices) {
                if (p.items[i].superserie) continue
                val bloque = Sesiones.bloque(p, i)
                if (bloque.size == 1) Previa(p.items[i], ejercicios)
                else Atado {
                    Texto("Superserie", Tipo.rotulo)
                    for (j in bloque) Previa(p.items[j], ejercicios)
                }
            }
        }
        Acciones {
            Boton("Empezar", { empezar(plantilla) }, Variante.PRIMARIO, icono = Iconos.Empezar)
            // Con días fijos solo se saltea lo que toca; lo demás no está pendiente.
            if (cal == null || turno != null) Boton("Saltear ${plantilla.nombre}", { e.hacer { saltear(h.programa, plantilla, semana, turno?.fecha?.toString()) }; elegida = null; semanaElegida = null }, Variante.PLANO, chico = true, icono = Iconos.Saltar)
        }
    }
    // Si hoy tocan dos, el otro se ofrece aparte.
    for (t in cal?.tocan.orEmpty()) if (t.plantilla.id != plantilla.id) TurnoDelDia("también hoy", t.plantilla, ejercicios) {
        Boton("Ver", { elegida = t.plantilla.id })
        Boton("Saltear", { e.hacer { saltear(h.programa, t.plantilla, semana, t.fecha.toString()) } }, Variante.PLANO, chico = true, icono = Iconos.Saltar)
    }
    quedaron()
    Deshecho(e, h)
}

/** Lo último que se salteó, mientras sea lo último que pasó. */
@Composable
private fun Deshecho(e: Estado, h: Acciones.Hoy) {
    h.salto?.let { s ->
        val nombre = h.programa.plantillas.find { it.id == s.plantillaId }?.nombre ?.let { Periodizacion.nombre(it, s.semana) } ?: "un día"
        Fila {
            Texto("Salteaste $nombre.", Tipo.chico, tenue = true)
            Boton("Deshacer", { e.hacer { deshacerSalto(s) } }, Variante.PLANO, chico = true, icono = Iconos.Deshacer)
        }
    }
}

/** Un día fijo que se ofrece además del principal: cuál, qué lleva y qué hacer con él. */
@Composable
internal fun TurnoDelDia(cuando: String, p: Plantilla, ejercicios: Map<String, Ejercicio>, acciones: @Composable () -> Unit) = Caja {
    Texto(cuando, Tipo.rotulo, tenue = true)
    Texto(p.nombre, Tipo.titulo)
    Texto(p.slots.joinToString(" · ") { ejercicios[it.ejercicioId]?.nombre ?: "?" }, Tipo.chico, tenue = true)
    Acciones { acciones() }
}

/** Con días fijos, cuando hoy no queda nada: qué sigue y cómo viene la semana. */
@Composable
internal fun NadaHoy(cal: Calendario.Estado, alEntrenar: () -> Unit) = Caja(destacada = cal.quedaron.isEmpty()) {
    val sigue = cal.proximos.firstOrNull()
    Texto("hoy no toca nada más".takeIf { cal.hechos > 0 } ?: "hoy no toca nada", Tipo.rotulo, tenue = true)
    if (sigue == null) Texto("Ningún día de la rutina tiene día de la semana. Para elegirlo, en Programa tocá los tres puntos del día.")
    else {
        Texto("El ${Calendario.nombre(sigue.fecha)}, ${cal.proximos.joinToString(" y ") { it.plantilla.nombre }}", Tipo.titulo)
        if (cal.total > 0) Texto("Esta semana hiciste ${cal.hechos} de ${cal.total}.", Tipo.chico, tenue = true)
    }
    Boton("Entrenar igual", alEntrenar, icono = Iconos.Empezar)
}

@Composable
private fun Previa(it: ItemSesion, ejercicios: Map<String, Ejercicio>) {
    val ej = ejercicios[it.ejercicioId]
    val primera = it.series.firstOrNull()
    val objetivo = primera?.let { s -> Formato.objetivo(s.objetivo, ej?.corporal ?: false) } ?: it.prescripcion
    val extra = when {
        it.series.any { s -> s.tipo == TipoSerie.DROP } -> " · dropset"
        it.series.any { s -> s.tipo == TipoSerie.MYO } -> " · myo-reps"
        it.series.any { s -> s.tipo == TipoSerie.FATIGA } -> " · más por fatiga"
        else -> ""
    }
    val mezcla = Mixtas.de(it, ejercicios)
    if (mezcla == null) Item(ej?.nombre ?: "?", objetivo + extra)
    else Atado {
        Fila {
            Texto(mezcla.nombre, modifier = Modifier.weight(1f))
            Insignia("series mixtas", fuerte = true)
        }
        for ((g, lleva) in mezcla.porGrupo) {
            val series = it.series.filter { s -> s.grupo == g && s.tipo == null }
            Texto("${series.size} $lleva · ${Formato.objetivo(series.first().objetivo, ej?.corporal ?: false)}", Tipo.chico, tenue = true)
        }
    }
}
