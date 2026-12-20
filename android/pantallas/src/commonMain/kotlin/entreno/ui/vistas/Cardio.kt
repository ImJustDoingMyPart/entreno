package entreno.ui.vistas

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import entreno.nucleo.Calculos
import entreno.nucleo.Cardio
import entreno.nucleo.Chequeos
import entreno.nucleo.Estres
import entreno.nucleo.Formato
import entreno.nucleo.GuionesRotacion
import entreno.nucleo.Lugar
import entreno.nucleo.PlanCarrera
import entreno.nucleo.ProgresoCardio
import entreno.nucleo.TipoRot
import entreno.nucleo.plano
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Icono
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Portada
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Tabla
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo
import kotlinx.datetime.TimeZone

/** Lo que la rotación dice hoy, armado una vez para el inicio, "Antes" y "Registrar". */
class Rotacion(
    val estado: PlanCarrera.EstadoRotacion,
    val propuestas: Map<TipoRot, PlanCarrera.Propuesta>,
    val parametros: PlanCarrera.ParametrosRotacion,
    val noSeEntrena: Boolean,
    /** La velocidad con la que terminó el último umbral en cinta. */
    val kmhUmbral: Double?,
)

@Composable
fun rotacion(e: Estado): Rotacion {
    val carreras by e.carreras.collectAsState()
    val saltos by e.saltosCarrera.collectAsState()
    val chequeos by e.chequeos.collectAsState()
    val estres by e.estres.collectAsState()
    val sesiones by e.sesiones.collectAsState()
    val ahora = e.ahora()
    val zona = TimeZone.currentSystemDefault()
    val dia = Estres.evaluar(estres, sesiones, Calculos.diaLocal(ahora, zona), zona)
    val rot = PlanCarrera.estadoRotacion(
        carreras, saltos,
        PlanCarrera.Opciones(dia.sinCalidad, Chequeos.avisos(chequeos, ahora, zona).sinCalidad, dia.noSeEntrena),
        ahora, zona,
    )
    return Rotacion(
        rot,
        PlanCarrera.propuestas(carreras, dia.sinCalidad, ahora, zona),
        PlanCarrera.parametros(carreras, dia.sinCalidad, ahora, zona),
        dia.noSeEntrena,
        Cardio.velocidadUmbral(carreras),
    )
}

/** Cardio: con una salida en curso, la salida; si no, el inicio. */
@Composable
fun Cardio(e: Estado) {
    val marcha by e.marcha.collectAsState()
    val m = marcha
    if (m != null) CardioEnCurso(e, m) else CardioInicio(e)
}

@Composable
private fun CardioInicio(e: Estado) {
    val r = rotacion(e)
    val carreras by e.carreras.collectAsState()
    val guiones by e.guiones.collectAsState()
    val meta by e.metaCardio.collectAsState()
    Portada("Cardio") { Insignia("${r.estado.enLaSemana}/2 esta semana", contorno = true) }

    CajaRotacion(e, r)

    val m = meta
    if (m != null) {
        val zona = TimeZone.currentSystemDefault()
        CajaMeta(m.nombre, ProgresoCardio.meta(m, carreras, Calculos.diaLocal(e.ahora(), zona))) { e.ir(Destino.Meta) }
    } else {
        Boton("Poner una meta con fecha", { e.ir(Destino.Meta) }, Variante.PLANO, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    }

    Seccion("Del reloj") {
        Texto("Exportá la carrera desde Zepp y compartila con Entreno, o elegí el archivo. Si hoy hubo una salida guiada, la completa.", Tipo.chico, tenue = true)
        Boton("Importar .fit", { e.plataforma.elegirFit() }, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
    }

    Seccion("Mis guiones") {
        if (guiones.isNotEmpty()) Grupo(guiones) { g ->
            val lugar = lugarDeGuion(g)
            val total = runCatching { Cardio.total(plano(g, lugar, 0)) }.getOrDefault(0)
            FilaLista(g.nombre, "${Cardio.aproximado(total)} · ${Cardio.DEPORTES.getValue(g.deporte).lowercase()}", alTocar = { e.ir(Destino.Antes(guion = g.id)) }) {
                Icono(Iconos.Siguiente, tenue = true)
            }
        }
        Boton("Guion nuevo", { e.ir(Destino.Editor(null)) }, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    }

    Seccion("Últimas") {
        val ultimas = Cardio.recientes(carreras).take(ULTIMAS)
        if (ultimas.isEmpty()) Texto("Todavía no hay salidas registradas.", Tipo.chico, tenue = true)
        else TablaCarreras(ultimas)
        Acciones {
            Boton("Registrar", { e.ir(Destino.Registrar()) }, Variante.PLANO, icono = Iconos.Hecho)
            Boton("Progreso", { e.ir(Destino.Progreso) }, Variante.PLANO, icono = Iconos.Progreso)
        }
    }
}

private const val ULTIMAS = 5

@Composable
fun TablaCarreras(l: List<entreno.nucleo.Carrera>) = Tabla(
    listOf("Fecha", "Tipo", "Distancia", "Ritmo", "Cadencia"),
    l.map { c ->
        listOf(
            c.fecha.substring(5).split('-').let { (mes, dia) -> "${dia.toInt()}/${mes.toInt()}" },
            Cardio.nombre(c),
            if (c.distancia > 0) Cardio.km(c.distancia) else "—",
            Formato.ritmo(c.distancia, c.tiempo).removeSuffix("/km"),
            c.cadencia?.let { Formato.kg(entreno.nucleo.jsRound(it)) } ?: "—",
        )
    },
    listOf(0.8f, 1f, 1.1f, 0.8f, 1f),
)

/** Lo que toca hoy en la rotación: empezar con voz, registrar o saltear. */
@Composable
private fun CajaRotacion(e: Estado, r: Rotacion) {
    val tipo = r.estado.sugerida
    Caja(destacada = tipo != null) {
        Texto("Toca en la rotación", Tipo.chico, tenue = true)
        if (tipo == null) {
            Texto(if (r.noSeEntrena) "Hoy no se entrena." else "Hoy ya hay una salida registrada.", Tipo.titulo)
            Texto("Después: ${r.estado.cola.joinToString(" · ") { r.propuestas.getValue(it).nombre }}", Tipo.chico, tenue = true)
            return@Caja
        }
        val p = r.propuestas.getValue(tipo)
        val lugar = GuionesRotacion.lugarDe(tipo, r.parametros)
        val conGuion = Lugar.entries.any { GuionesRotacion.guionDe(tipo, it, r.parametros, r.kmhUmbral) != null }
        val guion = GuionesRotacion.guionDe(tipo, lugar, r.parametros, r.kmhUmbral)
        Texto(p.nombre + (p.tramos?.let { " · ${it.reps} × ${it.metros} m" } ?: ""), Tipo.titulo)
        Texto(
            listOfNotNull(p.donde, guion?.let { Cardio.aproximado(Cardio.total(plano(it, lugar, 0))) }).joinToString(" · "),
            Tipo.chico, tenue = true,
        )
        r.estado.bloqueo?.let { Texto("Las exigentes no van hoy: $it.", Tipo.chico, tenue = true) }
        Texto(p.progresion, Tipo.chico, tenue = true)
        if (conGuion) Boton("Empezar con voz", { e.ir(Destino.Antes(tipo = tipo)) }, Variante.PRIMARIO, icono = Iconos.Empezar, modifier = Modifier.fillMaxWidth())
        Acciones {
            Boton("Registrar", { e.ir(Destino.Registrar(tipo = tipo)) }, if (conGuion) Variante.PLANO else Variante.PRIMARIO, icono = Iconos.Hecho)
            // Como en la PWA, se saltea la primera de la cola.
            if (tipo == r.estado.cola.first()) Boton("Saltear", { e.hacer { saltearCarrera(tipo) } }, Variante.PLANO, chico = true, icono = Iconos.Saltar)
        }
    }
    r.estado.ultimoSalto?.let { s ->
        Fila {
            Texto("Salteaste ${r.propuestas.getValue(s.tipo).nombre.lowercase()}.", Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
            Boton("Deshacer", { e.hacer { deshacerSaltoCarrera(s) } }, Variante.PLANO, chico = true, icono = Iconos.Deshacer)
        }
    }
}

/** La meta con fecha: cuánto falta, el tiempo meta con su ritmo y el último test. */
@Composable
fun CajaMeta(nombre: String, m: ProgresoCardio.EstadoMeta, alTocar: (() -> Unit)? = null) {
    Caja(alTocar = alTocar) {
        Acciones {
            Texto(nombre, Tipo.chico, tenue = true)
            Insignia(if (m.dias > 0) "faltan ${m.dias} días" else if (m.dias == 0) "es hoy" else "pasó", contorno = true)
        }
        Texto(m.objetivo, Tipo.titulo)
        Texto(m.ultimo?.let { "Último test: $it" } ?: "Todavía no hay un test de 2.400 m.", Tipo.chico, tenue = true)
        m.falta?.let { Texto(it, Tipo.chico) }
    }
}
