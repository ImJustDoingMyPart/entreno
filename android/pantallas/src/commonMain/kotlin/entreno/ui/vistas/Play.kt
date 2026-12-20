package entreno.ui.vistas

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
import entreno.nucleo.Entradas
import entreno.nucleo.Formato
import entreno.nucleo.Sesiones
import entreno.nucleo.fmt
import entreno.ui.Estado
import entreno.ui.Sonido
import entreno.ui.Vista
import entreno.ui.piezas.Barra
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

    if (cerrando) {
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
    descanso?.let { d ->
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
        }
    }

    // ─── La serie actual ───
    if (paso != null) {
        val item = s.items[paso.item]
        val serie = item.series[paso.serie]
        val ej = ejercicios[item.ejercicioId]
        if (ej != null) {
            val iniciales = remember(s.id, paso, serie.hecho, serie.objetivo) { Entradas.iniciales(s, paso, ej, sesiones, ajustes, ejercicios) }
            var peso by remember(s.id, paso) { mutableStateOf(iniciales.peso?.let(::fmt) ?: "") }
            var reps by remember(s.id, paso) { mutableStateOf(iniciales.reps?.toString() ?: "") }
            var rpe by remember(s.id, paso) { mutableStateOf(iniciales.rpe?.let(::fmt) ?: "") }

            Caja(destacada = descanso == null) {
                Texto("${Entradas.etiqueta(s, paso)} · ${item.prescripcion}", Tipo.rotulo, tenue = true)
                val suya = Sesiones.suya(serie, ej, ejercicios)
                Texto(suya.nombre, Tipo.titulo)
                Texto(Formato.objetivo(serie.objetivo, ej.corporal), Tipo.cuerpo)
                iniciales.sugerencia?.let { Texto(it.motivo, Tipo.chico, tenue = true) }

                // Calentamiento antes del top de un ejercicio con barra, si todavía no se hizo ninguna serie.
                val cal = Calentamiento.antes(ej, item, paso.serie, ajustes, suya)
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

                Fila {
                    CampoNumero(if (ej.corporal) "lastre" else "kg", peso, { peso = it }, ajustes.incremento, Modifier.weight(1f))
                    CampoNumero("reps", reps, { reps = it }, 1.0, Modifier.weight(1f))
                }
                // El RPE, lo que se toca en todas las series, de un toque: siete medios puntos.
                Texto("RPE", Tipo.rotulo, tenue = true)
                val actual = rpe.replace(',', '.').toDoubleOrNull()
                val escala = remember(actual) { Entradas.escalaRpe(actual) }
                Segmentado(escala.map(::fmt), escala.indexOf(actual).takeIf { it >= 0 }, { i -> rpe = i?.let { fmt(escala[it]) } ?: "" })
                Acciones {
                    val r = reps.toIntOrNull()
                    Boton(if (serie.hecho != null) "Corregir" else "Hecho", {
                        if (r != null) {
                            val p = paso
                            e.hacer { registrar(p, peso.replace(',', '.').toDoubleOrNull(), r, rpe.replace(',', '.').toDoubleOrNull()) }
                            cursor = null
                        }
                    }, Variante.PRIMARIO, activo = r != null, icono = Iconos.Hecho)
                    if (serie.hecho == null) Boton("Saltar", { val p = paso; e.hacer { saltar(p) }; cursor = null }, Variante.PLANO, icono = Iconos.Saltar)
                    else Boton("Deshacer", { val p = paso; e.hacer { deshacer(p) } }, Variante.PLANO, icono = Iconos.Deshacer)
                }
            }
        }
    } else {
        Caja { Texto("No quedan series pendientes."); Boton("Terminar", { cerrando = true }, Variante.PRIMARIO) }
    }

    // ─── Todas las series, en orden ───
    var anterior = -1
    for (p in pasos) {
        val item = s.items[p.item]
        val x = item.series[p.serie]
        val ej = ejercicios[item.ejercicioId]
        if (p.item != anterior) {
            Texto(ej?.nombre ?: "?", Tipo.rotulo, tenue = true)
            anterior = p.item
        }
        Renglon(alTocar = { cursor = p }, marcado = p == paso) {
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
            val otra = x.ejercicioId?.let { ejercicios[it]?.nombre }
            Texto(listOfNotNull(Entradas.etiqueta(s, p), otra).joinToString(" · "), Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
            val h = x.hecho
            Texto(
                when {
                    h != null -> Formato.hecha(h, ej?.corporal ?: false)
                    x.saltada == true -> "saltada"
                    else -> Formato.objetivo(x.objetivo, ej?.corporal ?: false)
                },
                Tipo.chico,
                tenue = h == null,
            )
        }
    }
}
