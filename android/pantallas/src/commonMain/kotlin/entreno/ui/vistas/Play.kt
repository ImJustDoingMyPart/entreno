package entreno.ui.vistas

import entreno.ui.piezas.Aparece
import entreno.ui.piezas.Relevo
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Icono
import entreno.ui.tema.TamIcono
import entreno.ui.tema.Iconos
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Calentamiento
import entreno.nucleo.Clase
import entreno.nucleo.Entradas
import entreno.nucleo.Fatiga
import entreno.nucleo.Formato
import entreno.nucleo.Mixtas
import entreno.nucleo.Sesiones
import entreno.nucleo.fmt
import entreno.ui.Estado
import entreno.ui.Sonido
import entreno.ui.Vista
import entreno.ui.tema.Esp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import entreno.ui.piezas.Separador
import entreno.ui.piezas.Atado
import entreno.nucleo.TipoSerie
import entreno.nucleo.Sesion
import entreno.nucleo.Ejercicio
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Barra
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Renglon
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo
import kotlinx.coroutines.delay

/**
 * El play: el descanso arriba, la serie actual con lo que se registra y la lista de todas en el orden
 * en que se hacen. Interfaz provisoria de la etapa 2: el diseño de la maqueta entra en la etapa 5.
 */
@Composable
fun Play(e: Estado) {
    val abierta by e.abierta.collectAsState()
    val descanso by e.descanso.collectAsState()
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ajustes by e.ajustes.collectAsState()

    var ahora by remember { mutableLongStateOf(e.ahora()) }
    LaunchedEffect(Unit) {
        while (true) {
            ahora = e.ahora()
            delay(250)
        }
    }

    // Pantalla encendida mientras se ve la sesión.
    androidx.compose.runtime.DisposableEffect(Unit) {
        e.plataforma.pantallaEncendida(true)
        onDispose { e.plataforma.pantallaEncendida(false) }
    }

    // Tic en los tres últimos segundos del descanso y el triple pitido al terminar. Con la app a la vista
    // suena acá; con la app cerrada o la pantalla apagada suena la alarma (FinDescanso).
    val restan = descanso?.let { ((it.fin - ahora + 999) / 1000).toInt() }
    var ultimoSonado by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    LaunchedEffect(restan, descanso?.fin) {
        val d = descanso ?: return@LaunchedEffect
        val r = restan ?: return@LaunchedEffect
        if (r > 3 || r < 0 || ultimoSonado == d.fin to r) return@LaunchedEffect
        // Un descanso abierto ya vencido (al volver a la app) no suena de nuevo.
        if (r == 0 && ahora - d.fin > 2000) return@LaunchedEffect
        ultimoSonado = d.fin to r
        if (r > 0) e.plataforma.sonar(Sonido.TIC)
        else {
            e.plataforma.sonar(Sonido.FIN)
            e.plataforma.vibrar()
        }
    }

    val s = abierta
    if (s == null) {
        // Al cerrarla, esta pantalla todavía se está yendo: no tiene nada que anunciar.
        if (e.vista != Vista.PLAY) return
        Texto("No hay ninguna sesión en curso.", tenue = true)
        Boton("Ir a Hoy", { e.vista = Vista.HOY }, icono = Iconos.Hoy)
        return
    }

    val pasos = remember(s) { Sesiones.orden(s) }
    val pendiente = Sesiones.pendiente(s)
    var cursor by remember(s.id) { mutableStateOf<Sesiones.Paso?>(null) }
    val paso = cursor ?: pendiente
    val hechas = pasos.count { Sesiones.serie(s, it).hecho != null }

    // ─── Encabezado ───
    var cerrando by remember { mutableStateOf(false) }
    Fila {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Texto(s.nombre, Tipo.titulo)
            Texto("${Formato.reloj((ahora - s.inicio) / 1000.0)} · $hechas/${pasos.size} series", Tipo.chico, tenue = true)
        }
        Boton("Terminar", { cerrando = true }, chico = true)
    }
    Barra(if (pasos.isEmpty()) 0f else hechas.toFloat() / pasos.size)

    Aparece(cerrando) {
        var descartando by remember { mutableStateOf(false) }
        val sinRegistrar = pasos.count { Sesiones.serie(s, it).hecho == null }
        Caja {
            Texto(if (sinRegistrar > 0) "Quedan $sinRegistrar series sin registrar. Se guardan como no registradas." else "Sesión completa.")
            Acciones {
                Boton("Cerrar sesión", { e.hacer { terminar() }; cerrando = false; e.vista = Vista.HOY }, Variante.PRIMARIO, icono = Iconos.Hecho)
                Boton("Seguir", { cerrando = false }, Variante.PLANO)
            }
            if (descartando) Boton("Sí, borrarla", { e.hacer { descartar() }; cerrando = false; e.vista = Vista.HOY }, Variante.PELIGRO)
            else Boton("Descartar", { descartando = true }, Variante.PLANO, chico = true, icono = Iconos.Cerrar)
        }
    }

    // ─── Descanso ───
    Aparece(descanso) { d ->
        val resta = (d.fin - ahora) / 1000.0
        Caja(destacada = true) {
            Fila {
                Icono(Iconos.Descanso, tamano = TamIcono.chico, tenue = true)
                Texto(d.motivo, Tipo.rotulo, tenue = true)
            }
            Texto(Formato.reloj(resta), Tipo.reloj, color = if (resta <= 0) Tema.c.bien else null, modifier = Modifier.fillMaxWidth(), centrado = true)
            Barra(if (d.total > 0) (resta / d.total).toFloat() else 0f)
            Fila {
                Boton("−15 s", { e.hacer { correrDescanso(-15) } }, chico = true)
                Boton("+30 s", { e.hacer { correrDescanso(30) } }, chico = true)
                Boton("Listo", { e.hacer { terminarDescanso() } }, Variante.PRIMARIO, chico = true, icono = Iconos.Saltar)
            }
            pendiente?.let { Sesiones.tandaDe(s, it) }?.takeIf { it.cadena != Sesiones.Cadena.SERIE }?.let { Sigue(e, s, it) }
                ?: pendiente?.let { Mixtas.turno(s, it, ejercicios) }?.let { SigueMixta(it) }
        }
    }

    // ─── La serie actual, o la tanda entera si va encadenada ───
    val tanda = paso?.let { Sesiones.tandaDe(s, it) }
    // La sesión viaja con la tanda: la que se está yendo se sigue dibujando con la suya.
    Relevo(s to tanda, { (x, t) -> x.id to t?.pasos }) { (x, t) ->
        if (t != null) TarjetaTanda(e, x, t, destacada = descanso == null, alAnotar = { cursor = null })
        else Caja { Texto("No quedan series pendientes."); Boton("Terminar", { cerrando = true }, Variante.PRIMARIO) }
    }

    // ─── Todas las series, en orden ───
    var enMezcla = -1
    val tandas = Sesiones.tandas(s)
    for (t in tandas) {
        // Las series mixtas de un ejercicio van juntas, con un solo nombre.
        val unico = t.pasos.map { it.item }.distinct().singleOrNull()?.takeIf { !Sesiones.enSuperserie(s, it) }
        val mezcla = unico?.let { Mixtas.de(s.items[it], ejercicios) }
        if (mezcla != null) {
            if (unico == enMezcla) continue
            enMezcla = unico
            Atado {
                Fila {
                    Texto(mezcla.nombre, Tipo.rotulo, modifier = Modifier.weight(1f))
                    Insignia("series mixtas", fuerte = true)
                }
                for (x in tandas) if (x.pasos.all { it.item == unico }) FilasSeries(s, x, ejercicios, paso, conNombre = false) { cursor = it }
            }
        } else if (t.cadena == Sesiones.Cadena.SERIE) FilasSeries(s, t, ejercicios, paso) { cursor = it }
        else Atado {
            Texto(listOfNotNull(nombreCadena(t.cadena), if (t.rondas > 1) "${t.ronda} de ${t.rondas}" else null).joinToString(" · "), Tipo.rotulo)
            FilasSeries(s, t, ejercicios, paso) { cursor = it }
        }
    }
}

private fun nombreCadena(c: Sesiones.Cadena) = when (c) {
    Sesiones.Cadena.SUPERSERIE -> "Superserie"
    Sesiones.Cadena.DROPSET -> "Dropset"
    Sesiones.Cadena.MYO -> "Myo-reps"
    Sesiones.Cadena.SERIE -> "Serie"
}

/** Los renglones de una tanda en la lista, cada ejercicio con su nombre arriba. */
@Composable
private fun FilasSeries(s: Sesion, t: Sesiones.Tanda, ejercicios: Map<String, Ejercicio>, paso: Sesiones.Paso?, conNombre: Boolean = true, alTocar: (Sesiones.Paso) -> Unit) {
    var anterior = -1
    for (p in t.pasos) {
        val item = s.items[p.item]
        val x = item.series[p.serie]
        val ej = ejercicios[item.ejercicioId]
        if (conNombre && p.item != anterior) {
            Texto(ej?.nombre ?: "?", Tipo.rotulo, tenue = true)
            anterior = p.item
        }
        Renglon(alTocar = { alTocar(p) }, marcado = p == paso) {
            Icono(
                when {
                    x.hecho != null -> Iconos.Resuelta
                    p == paso -> Iconos.Actual
                    else -> Iconos.Pendiente
                },
                tamano = TamIcono.chico,
                tenue = x.hecho == null && p != paso,
                color = if (x.hecho != null) Tema.c.bien else null,
            )
            val turno = Mixtas.turno(s, p, ejercicios)
            val otra = x.ejercicioId?.takeIf { turno == null }?.let { ejercicios[it]?.nombre }
            turno?.let { Insignia(it.lleva, contorno = p != paso, fuerte = p == paso) }
            Texto(listOfNotNull(Mixtas.etiqueta(s, p, ejercicios), otra).joinToString(" · "), Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
            val h = x.hecho
            Texto(
                when {
                    h != null -> Formato.hecha(h, ej?.corporal ?: false, x.sostenida)
                    x.saltada == true -> "saltada"
                    else -> Formato.objetivo(x.objetivo, ej?.corporal ?: false)
                },
                Tipo.chico,
                tenue = h == null,
            )
        }
    }
}

/** Debajo del reloj del descanso: si lo que sigue va encadenado, qué ejercicios y con cuánto. */
@Composable
private fun Sigue(e: Estado, s: Sesion, t: Sesiones.Tanda) {
    Separador()
    Texto("Sigue: ${nombreCadena(t.cadena).lowercase()}", Tipo.rotulo, tenue = true)
    Resumen(e, s, t)
}

/** En series mixtas, lo que lleva la próxima: durante el descanso todavía hay tiempo de preparar los pines o el cinturón. */
@Composable
private fun SigueMixta(t: Mixtas.Turno) {
    Separador()
    Fila {
        Texto("Sigue", Tipo.rotulo, tenue = true)
        Texto(t.lleva.replaceFirstChar(Char::uppercase), Tipo.fuerte)
    }
}

/** Cómo va esta serie en unas series mixtas. El cambio respecto de la anterior va en una caja de aviso. */
@Composable
internal fun AvisoMixta(t: Mixtas.Turno) = Column(verticalArrangement = Arrangement.spacedBy(Esp.x2)) {
    Insignia(t.lleva, fuerte = true)
    if (t.cambia) AvisoCaja("Cambia: esta va ${t.lleva}. La anterior fue ${t.antes}.")
    else if (t.primera) AvisoCaja("Son series mixtas: cambian de una a otra. Empezás ${t.lleva}.")
}

/** Los ejercicios de una tanda con sus kilos, de un vistazo. */
@Composable
private fun Resumen(e: Estado, s: Sesion, t: Sesiones.Tanda) {
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    Atado {
        for ((_, pasos) in t.pasos.groupBy { it.item }) {
            val ej = ejercicios[s.items[pasos[0].item].ejercicioId] ?: continue
            val pesos = pasos.mapNotNull { Entradas.iniciales(s, it, ej, sesiones, ajustes, ejercicios).peso }.distinct()
            Fila {
                Texto(Sesiones.suya(Sesiones.serie(s, pasos[0]), ej, ejercicios).nombre, modifier = Modifier.weight(1f))
                if (pesos.isNotEmpty()) Texto(pesos.joinToString(" → ") { Formato.carga(it, ej.corporal) }, Tipo.fuerte)
            }
        }
    }
}

/** Lo que se está por anotar de una serie, como texto de los campos. */
private class Campos(peso: String, reps: String, rpe: String) {
    var peso by mutableStateOf(peso)
    var reps by mutableStateOf(reps)
    var rpe by mutableStateOf(rpe)
    fun numeroPeso() = peso.replace(',', '.').toDoubleOrNull()
    fun numeroRpe() = rpe.replace(',', '.').toDoubleOrNull()
}

/**
 * La tarjeta de lo que toca. Una serie suelta es un solo bloque; una superserie o un dropset son el mismo
 * bloque repetido dentro de la misma caja, atado, y se anota todo con un toque: en el medio no se toca nada.
 */
@Composable
private fun TarjetaTanda(e: Estado, s: Sesion, t: Sesiones.Tanda, destacada: Boolean, alAnotar: () -> Unit) {
    val ejercicios by e.ejercicios.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    if (t.pasos.any { ejercicios[s.items[it.item].ejercicioId] == null }) return

    val series = t.pasos.map { Sesiones.serie(s, it) }
    val iniciales = remember(s.id, t.pasos, series.map { it.hecho to it.objetivo }) {
        t.pasos.map { Entradas.iniciales(s, it, ejercicios.getValue(s.items[it.item].ejercicioId), sesiones, ajustes, ejercicios) }
    }
    val campos = remember(s.id, t.pasos) {
        iniciales.map { Campos(it.peso?.let(::fmt) ?: "", it.reps?.toString() ?: "", it.rpe?.let(::fmt) ?: "") }
    }
    val suelta = t.cadena == Sesiones.Cadena.SERIE
    val hecha = series.all { it.hecho != null }
    // Por fatiga, sin RPE no hay cómo saber si se termina.
    val completa = campos.indices.all { campos[it].reps.toIntOrNull() != null && (series[it].tipo != TipoSerie.FATIGA || campos[it].numeroRpe() != null) }

    Caja(destacada = destacada) {
        val primero = t.pasos.first()
        val item = s.items[primero.item]
        if (suelta) {
            Tramo(e, s, primero, "${Mixtas.etiqueta(s, primero, ejercicios)} · ${item.prescripcion}", null, campos[0], iniciales[0].sugerencia?.motivo, conRpe = true)
        } else {
            val cual = if (t.cadena == Sesiones.Cadena.SUPERSERIE) "ronda ${t.ronda} de ${t.rondas}"
            else "serie ${t.ronda} de ${t.rondas} · ${ejercicios.getValue(item.ejercicioId).nombre}"
            Texto(cual, Tipo.rotulo, tenue = true)
            Texto(nombreCadena(t.cadena), Tipo.titulo)
            // Con calentamiento en el medio, el segundo ejercicio queda fuera de la pantalla: se adelanta.
            val calienta = t.cadena == Sesiones.Cadena.SUPERSERIE && t.pasos.any { p ->
                val x = s.items[p.item]
                val ej = ejercicios.getValue(x.ejercicioId)
                Calentamiento.antes(ej, x, p.serie, ajustes, Sesiones.suya(x.series[p.serie], ej, ejercicios)).isNotEmpty()
            }
            if (calienta) {
                Resumen(e, s, t)
                Separador()
            }
            Atado {
                t.pasos.forEachIndexed { i, p ->
                    if (i > 0) Separador()
                    val x = series[i]
                    val titulo = when (x.tipo) {
                        TipoSerie.DROP -> "Bajás · al fallo"
                        TipoSerie.MYO -> "Miniserie"
                        TipoSerie.FATIGA -> "Otra serie, por fatiga"
                        null -> if (t.cadena == Sesiones.Cadena.SUPERSERIE) null else "Arrancás"
                    }
                    // Cambiar los kilos de la primera serie de un dropset mueve las bajadas que sigan como estaban.
                    val alPeso: (String) -> Unit = { nuevo ->
                        val antes = campos[i].numeroPeso()?.let { Entradas.bajadas(s, t, it, sesiones, ajustes, ejercicios) }.orEmpty()
                        campos[i].peso = nuevo
                        val despues = campos[i].numeroPeso()?.let { Entradas.bajadas(s, t, it, sesiones, ajustes, ejercicios) }.orEmpty()
                        if (i == 0) t.pasos.forEachIndexed { j, q ->
                            val d = despues[q] ?: return@forEachIndexed
                            val previsto = antes[q]?.let(::fmt)
                            if (campos[j].peso == (previsto ?: "") || campos[j].peso == (iniciales[j].peso?.let(::fmt) ?: "")) campos[j].peso = fmt(d)
                        }
                    }
                    Tramo(e, s, p, null, titulo, campos[i], iniciales[i].sugerencia?.motivo, conRpe = x.tipo == null || x.tipo == TipoSerie.FATIGA, alPeso = alPeso)
                }
            }
        }
        Acciones {
            val boton = when {
                hecha -> "Corregir"
                suelta -> "Hecho"
                t.cadena == Sesiones.Cadena.SUPERSERIE && t.pasos.size == 2 -> "Hice las dos"
                else -> "Hice todo"
            }
            Boton(boton, {
                if (completa) {
                    val anotadas = t.pasos.mapIndexed { i, p -> entreno.datos.Acciones.Anotacion(p, campos[i].numeroPeso(), campos[i].reps.toInt(), campos[i].numeroRpe()) }
                    e.hacer { registrar(anotadas) }
                    alAnotar()
                }
            }, Variante.PRIMARIO, activo = completa, icono = Iconos.Hecho)
            if (series.none { it.hecho != null }) Boton("Saltar", { e.hacer { saltar(t.pasos) }; alAnotar() }, Variante.PLANO, icono = Iconos.Saltar)
            else Boton("Deshacer", { e.hacer { deshacer(t.pasos) } }, Variante.PLANO, icono = Iconos.Deshacer)
        }
    }
}

/** Una serie para registrar: nombre, objetivo, calentamiento, kilos, reps y RPE. */
@Composable
private fun Tramo(
    e: Estado,
    s: Sesion,
    p: Sesiones.Paso,
    rotulo: String?,
    titulo: String?,
    campos: Campos,
    motivo: String?,
    conRpe: Boolean,
    alPeso: (String) -> Unit = { campos.peso = it },
) {
    val ejercicios by e.ejercicios.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val item = s.items[p.item]
    val serie = item.series[p.serie]
    val ej = ejercicios[item.ejercicioId] ?: return
    val suya = Sesiones.suya(serie, ej, ejercicios)

    Column(verticalArrangement = Arrangement.spacedBy(Esp.x2)) {
        rotulo?.let { Texto(it, Tipo.rotulo, tenue = true) }
        // En una tanda suelta el nombre es el título de la caja; atado, es un renglón fuerte.
        val turno = Mixtas.turno(s, p, ejercicios)?.takeIf { serie.tipo == null }
        Texto(titulo ?: turno?.nombre ?: suya.nombre, if (rotulo != null) Tipo.titulo else Tipo.fuerte)
        turno?.let { AvisoMixta(it) }
        // Una bajada no pide nada: el título ya dice que es al fallo.
        if (serie.tipo != TipoSerie.DROP) Texto(Formato.objetivo(serie.objetivo, ej.corporal), if (rotulo != null) Tipo.cuerpo else Tipo.chico, tenue = rotulo == null)
        (motivo ?: Fatiga.motivo(item, serie, suya, s.pesoCorporal ?: ajustes.pesoCorporal))?.let { Texto(it, Tipo.chico, tenue = true) }
        suya.indicaciones?.let { Texto(it, Tipo.chico) }

        // Calentamiento antes del top de un ejercicio con barra, si todavía no se hizo ninguna serie.
        val cal = Calentamiento.antes(ej, item, p.serie, ajustes, suya)
        if (cal.isNotEmpty()) {
            val tildadas = e.calentadas[item.slotId] ?: 0
            Texto("Calentamiento", Tipo.rotulo, tenue = true)
            cal.forEachIndexed { i, k ->
                Renglon(alTocar = {
                    e.calentadas[item.slotId] = if (tildadas == i + 1) i else i + 1
                    e.plataforma.alCambiar()
                }, marcado = i < tildadas) {
                    Icono(if (i < tildadas) Iconos.Resuelta else Iconos.Pendiente, tamano = TamIcono.chico, tenue = i >= tildadas)
                    Texto("${if (k.porLado != 0.0) Formato.kg(k.peso) + " kg" else "barra"} × ${k.reps}${if (k.cinto) " · cinturón" else ""}")
                }
            }
        }

        if (serie.sostenida && serie.hecho == null) CuentaSosten(
            e, s.id to p, campos.reps.toIntOrNull() ?: serie.objetivo.reps?.min?.toInt() ?: 0, sigue = serie.objetivo.alMenos, postura = suya.clase != Clase.JIUJITSU && suya.clase != Clase.OTRO,
        ) { campos.reps = it.toString() }

        Fila {
            // Lo que se anota sin peso lo guarda en cero.
            if (suya.pidePeso) CampoNumero(if (ej.corporal) "lastre" else "kg", campos.peso, alPeso, ajustes.incremento, Modifier.weight(1f))
            CampoNumero(if (serie.sostenida) "segundos" else "reps", campos.reps, { campos.reps = it }, if (serie.sostenida) 5.0 else 1.0, Modifier.weight(1f))
        }
        if (conRpe) {
            // El RPE, lo que se toca en todas las series, de un toque: siete medios puntos.
            Texto("RPE", Tipo.rotulo, tenue = true)
            val actual = campos.numeroRpe()
            val escala = remember(actual) { Entradas.escalaRpe(actual) }
            Segmentado(escala.map(::fmt), escala.indexOf(actual).takeIf { it >= 0 }, { i -> campos.rpe = i?.let { fmt(escala[it]) } ?: "" })
        }
    }
}
