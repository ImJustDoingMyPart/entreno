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
import entreno.nucleo.Estres
import entreno.nucleo.Formato
import entreno.nucleo.Mixtas
import entreno.nucleo.Periodizacion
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
        Texto(if (programas.isEmpty()) "No hay programas. Importá un respaldo de la PWA desde Ajustes." else "El programa activo no tiene días.", tenue = true)
        if (programas.isEmpty()) Boton("Ir a Ajustes", { e.vista = Vista.AJUSTES })
        return
    }

    for (a in h.avisos) AvisoCaja(a.texto, a.nivel == Estres.NivelAviso.ALTO)

    val juntado = remember(h.programa) { Periodizacion.juntar(h.programa)?.takeIf { it.porNombre } }
    if (juntado != null) Caja {
        Texto("Los programas ahora tienen semanas", Tipo.titulo)
        JuntarSemanas(juntado) { elegida = null; e.juntarSemanas(juntado) }
    }

    h.subidas?.let { CierreCiclo(e, h.programa, h.ciclo!!, it, ejercicios) }

    Caja(destacada = true) {
        Texto(h.programa.nombre, Tipo.rotulo, tenue = true)
        Texto(plantilla.nombre, Tipo.titulo)
        Fila {
            for (p in h.programa.plantillas) Boton(p.nombre, { elegida = p.id }, if (p.id == plantilla.id) Variante.NORMAL else Variante.PLANO, chico = true)
        }
        if (semana != null) Boton("Semana $semana de ${h.programa.semanas}", {
            e.hoja = { HojaSemana(h.programa.semanas!!, semana, h.semana!!) { semanaElegida = it; e.hoja = null } }
        }, Variante.PLANO, chico = true)
        if (plantilla.slots.any { it.opcional == true }) {
            Boton(if (conOpcionales) "Con los opcionales" else "Sin los opcionales", { conOpcionales = !conOpcionales }, Variante.PLANO, chico = true)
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
            Boton("Empezar", { e.hacer { empezar(plantilla, conOpcionales, semana) }; semanaElegida = null }, Variante.PRIMARIO, icono = Iconos.Empezar)
            Boton("Saltear ${plantilla.nombre}", { e.hacer { saltear(h.programa, plantilla, semana) }; elegida = null; semanaElegida = null }, Variante.PLANO, chico = true, icono = Iconos.Saltar)
        }
    }
    h.salto?.let { s ->
        val nombre = h.programa.plantillas.find { it.id == s.plantillaId }?.nombre ?.let { Periodizacion.nombre(it, s.semana) } ?: "un día"
        Fila {
            Texto("Salteaste $nombre.", Tipo.chico, tenue = true)
            Boton("Deshacer", { e.hacer { deshacerSalto(s) } }, Variante.PLANO, chico = true, icono = Iconos.Deshacer)
        }
    }
}

@Composable
private fun Previa(it: ItemSesion, ejercicios: Map<String, Ejercicio>) {
    val ej = ejercicios[it.ejercicioId]
    val primera = it.series.firstOrNull()
    val objetivo = primera?.let { s -> Formato.objetivo(s.objetivo, ej?.corporal ?: false) } ?: it.prescripcion
    val extra = when {
        it.series.any { s -> s.tipo == TipoSerie.DROP } -> " · dropset"
        it.series.any { s -> s.tipo == TipoSerie.MYO } -> " · myo-reps"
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
