package entreno.ui.vistas

import entreno.ui.piezas.Acciones
import entreno.ui.tema.Alto
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import entreno.nucleo.Slot
import entreno.nucleo.Variantes
import entreno.nucleo.Programa
import entreno.nucleo.Plantilla
import entreno.nucleo.Nivel
import entreno.nucleo.Ejercicio
import entreno.nucleo.Descansos
import entreno.nucleo.Catalogo
import entreno.nucleo.Calendario
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import entreno.ui.piezas.*
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/**
 * Lo que se abre desde Programa. La lista (05) y el editor de un ejercicio (06) ya están aprobados; estas
 * láminas proponen el resto, con piezas que ya existen.
 */
@Composable
private fun Cabecera(titulo: String, detalle: String) = Fila {
    Boton("", {}, Variante.PLANO, icono = Iconos.Atras)
    Column(Modifier.weight(1f)) {
        Texto(titulo, Tipo.fuerte)
        Texto(detalle, Tipo.chico, tenue = true)
    }
}

@Composable
private fun Cierre(quitar: String = "Quitar") = Acciones {
    Boton(quitar, {}, Variante.PELIGRO, icono = Iconos.Cerrar)
    Boton("Listo", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
}

@Composable
private fun Abre(titulo: String, detalle: String? = null) =
    FilaLista(titulo, detalle, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }

/** La hoja de un grupo de series en el nivel inicial: tres números y el peso lo pone la app. */
@Composable
fun PGrupo() {
    CuerpoHoja {
        Column {
            Texto("Sentadilla", Tipo.chico, tenue = true)
            Texto("3 series de 8", Tipo.titulo)
            Texto("La app calcula el peso: unos 120 kg.", Tipo.chico, tenue = true)
        }
        CampoNumero("series", "3", {}, 1.0)
        CampoNumero("repeticiones", "8", {}, 1.0)
        Column(verticalArrangement = Arrangement.spacedBy(Esp.x1)) {
            CampoNumero("esfuerzo (RPE)", "8", {}, 0.5)
            Texto("8 quiere decir que al terminar te quedaban 2 repeticiones.", Tipo.chico, tenue = true)
        }
        Cierre()
    }
}

/** La misma hoja con todo prendido: los rangos aparecen y lo demás es una fila que dice qué está elegido. */
@Composable
fun PGrupoTecnica() {
    CuerpoHoja {
        Column {
            Texto("Dominadas", Tipo.chico, tenue = true)
            Texto("1 serie de 5 a 8", Tipo.titulo)
            Texto("Con 15 kg de lastre y 2 bajadas de peso.", Tipo.chico, tenue = true)
        }
        CampoNumero("series", "1", {}, 1.0)
        Fila {
            CampoNumero("repeticiones, desde", "5", {}, 1.0, Modifier.weight(1f))
            CampoNumero("hasta", "8", {}, 1.0, Modifier.weight(1f))
        }
        Fila {
            CampoNumero("esfuerzo, desde", "8", {}, 0.5, Modifier.weight(1f))
            CampoNumero("hasta", "9", {}, 0.5, Modifier.weight(1f))
        }
        Grupo(listOf("Cómo se cuentan" to "Por repeticiones", "Peso" to "Kilos fijos: 15", "Técnica" to "Dropset: 2 bajadas del 20 %")) { (t, d) ->
            Abre(t, d)
        }
        Cierre()
    }
}

/** Una opción de una elección: el nombre, qué hace y la marca en la elegida. */
@Composable
private fun Opcion(titulo: String, detalle: String, elegida: Boolean) =
    FilaLista(titulo, detalle, glifo = if (elegida) Iconos.Resuelta else Iconos.Pendiente, tinteGlifo = if (elegida) Tema.c.texto else null, alTocar = {})

@Composable
fun PPeso() {
    CuerpoHoja {
        Texto("Peso", Tipo.titulo)
        Grupo(
            listOf(
                "Lo calcula la app" to "Según tu historial y el esfuerzo pedido",
                "Kilos fijos" to "Siempre el peso que pongas",
                "% de tu máximo de hoy" to "Sale de la primera serie pesada del día",
                "% de tu máximo de referencia" to "El que anotaste en el ejercicio",
                "Respecto de la serie principal" to "Por ejemplo, 10 % menos que la de hoy",
            ).withIndex().toList(),
        ) { (i, o) -> Opcion(o.first, o.second, i == 0) }
    }
}

@Composable
fun PTecnica() {
    CuerpoHoja {
        Texto("Técnica", Tipo.titulo)
        Grupo(
            listOf(
                "Ninguna" to "Series comunes",
                "Dropset" to "Sin descansar, bajás el peso y seguís",
                "Myo-reps" to "Una serie larga y varias cortas casi sin pausa",
                "Cluster" to "Pausas cortas dentro de la misma serie",
            ).withIndex().toList(),
        ) { (i, o) -> Opcion(o.first, o.second, i == 1) }
        Fila {
            CampoNumero("bajadas", "2", {}, 1.0, Modifier.weight(1f))
            CampoNumero("% que baja", "20", {}, 5.0, Modifier.weight(1f))
        }
        Boton("Listo", {}, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
    }
}

/** El editor de un ejercicio del día en el nivel inicial. */
@Composable
fun PEjercicio() {
    Cabecera("Sentadilla", "Día 1 · primer ejercicio de 4")
    Grupo(listOf(0)) { Abre("Cambiar de ejercicio") }
    Seccion("Series") { Grupo(listOf(0)) { Abre("3 series de 8", "esfuerzo 8 · unos 120 kg") } }
    Boton("Agregar otras series", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    Acciones {
        GrupoBotones(listOf<Pair<String, (() -> Unit)?>>("Subir" to {}, "Bajar" to null))
        Boton("Quitar", {}, Variante.PELIGRO, chico = true, icono = Iconos.Cerrar)
    }
}

/** El mismo editor con todo prendido. */
@Composable
fun PEjercicioPro() {
    Cabecera("Sentadilla", "Día 1 · primer ejercicio de 4")
    Grupo(listOf("Ejercicio" to "Sentadilla", "Variantes" to "barra baja, cinturón")) { (t, d) -> Abre(t, d) }
    Segmentado(listOf("Botones", "Texto"), 0, {})
    Seccion("Series") {
        Grupo(listOf("Principal: 1 serie de 1 a 3" to "esfuerzo 7 a 9 · unos 150 kg", "Después: 3 series de 3 a 5" to "esfuerzo 7 a 9 · unos 137,5 kg")) { (t, d) ->
            Abre(t, d)
        }
    }
    Boton("Agregar otras series", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    Column {
        Interruptor("Alternar con el anterior (superserie)", false, {})
        Interruptor("Se puede saltear", false, {})
    }
    Acciones {
        GrupoBotones(listOf<Pair<String, (() -> Unit)?>>("Subir" to {}, "Bajar" to null))
        Boton("Quitar", {}, Variante.PELIGRO, chico = true, icono = Iconos.Cerrar)
    }
}

/** En Ajustes: el nivel prende un juego de opciones; tocar una sola pasa a "Personalizado". */
@Composable
fun PNivel() {
    Cabecera("Opciones del programa", "qué se puede poner en un ejercicio")
    Grupo(
        listOf(
            "Inicial" to "Series, repeticiones y esfuerzo",
            "Intermedio" to "Suma rangos, kilos, superseries y variantes",
            "Avanzado" to "Todo",
            "Personalizado" to "Lo que prendas abajo",
        ).withIndex().toList(),
    ) { (i, o) -> Opcion(o.first, o.second, i == 3) }
    Seccion("Series") {
        Column {
            Interruptor("Rangos (de 5 a 8)", true, {})
            Interruptor("Al fallo, mínimo, por tiempo o en segundos", false, {})
            Interruptor("Elegir el peso en kilos", true, {})
            Interruptor("Peso por porcentajes", false, {})
            Interruptor("Técnicas (dropset y otras)", true, {})
        }
    }
    Seccion("Ejercicios") {
        Column {
            Interruptor("Superseries", true, {})
            Interruptor("Salteables", true, {})
            Interruptor("Variantes", true, {})
            Interruptor("Series mixtas", true, {})
            Texto("Un ejercicio con variantes distintas en sus series: una con pausa y otra sin.", Tipo.chico, tenue = true)
            Interruptor("Escribir como texto", false, {})
        }
    }
    Texto("Si una rutina ya usa algo apagado, se muestra igual en ese ejercicio.", Tipo.chico, tenue = true)
}

/** Pestaña "Texto" con una línea que no se entiende. */
@Composable
fun PTextoError() {
    Cabecera("Sentadilla", "Día 1 · 1 de 4")
    Segmentado(listOf("Botones", "Texto"), 1, {})
    CampoPrescripcion("1x1-3 @7-9, 3x5 sumo", {})
    AvisoCaja("No entiendo \"sumo\".", alto = true)
    Grupo(listOf(0)) { Abre("Notación", "cómo se escribe cada cosa") }
}

@Composable
fun PVariantes() {
    CuerpoHoja {
        Texto("Variantes", Tipo.titulo)
        Casillas(Variantes.ofrecidas(deMuestra.getValue("fuerza-banca"), emptyList()), listOf("bloques")) {}
        Texto("Va a llevar su propio historial, como «Press banca con bloques».", Tipo.chico, tenue = true)
        Boton("Listo", {}, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
    }
}

private val deMuestra = Catalogo.TODO.map { it.ejercicio }.associateBy { it.id }

/** Elegir varios para un día: los de la rutina primero, y lo buscado por músculo. */
@Composable
fun PElegirEjercicio() {
    val opciones = Catalogo.elegibles(emptyMap()).filter { it.ejercicio.id in listOf("fuerza-sentadilla", "fuerza-hip-thrust", "fuerza-puente-gluteos", "estirar-pancake", "yoga-paloma") }
    Box(Modifier.height(Alto.muestra)) {
        FormaElegir("Agregar a Día 1", opciones, setOf("fuerza-sentadilla"), listOf("fuerza-hip-thrust", "estirar-pancake"), {}, {}, {}, {})
    }
}

private val diaDeMuestra = Plantilla(
    "d", "Día 1",
    listOf(
        Slot("a", "fuerza-sentadilla", "1x5@8, 3x5@7", false), Slot("b", "fuerza-dominadas", "3x5-8@8", false),
        Slot("c", "fuerza-curl", "3x10@9", true), Slot("d", "estirar-pancake", "2x45s", false, opcional = true),
    ),
)

/** Un día con una superserie, el asa para ordenar y la tira de días con el +; y la de una rutina de días fijos. */
@Composable
fun PDia() {
    Portada("Programa", "Dosis mínima", {}) { Boton("", {}, Variante.PLANO, icono = Iconos.Opciones) }
    Pestanas((1..7).map { "Día $it" }, 0, {}, alAgregar = {})
    DiaDelPrograma(diaDeMuestra, null, deMuestra, mapOf("a" to mapOf(0 to 160.0, 1 to 145.0), "c" to mapOf(0 to 30.0)), {}) { _, _ -> }
    Acciones {
        Texto("Quitaste Remo con barra.", Tipo.chico, tenue = true, modifier = Modifier.weight(1f))
        Boton("Deshacer", {}, chico = true, icono = Iconos.Deshacer)
    }
    Pestanas(listOf("Fuerza", "Yoga", "Jiu-jitsu"), 1, {}, detalles = listOf("Lun y Jue", "Mar", "sin día"), alAgregar = {})
}

/** Los días fijos: cómo se eligen y los tres casos de Hoy. */
@Composable
fun PDiasFijos() {
    val yoga = Plantilla("y", "Yoga", listOf(Slot("e", "yoga-paloma", "1x60s", false)), listOf(2))
    FormaCuando(Programa("p", "P", true, listOf(diaDeMuestra.copy(dias = listOf(1, 4)), yoga), fijos = true), deMuestra) {}
    TurnoDelDia("quedó del lunes", diaDeMuestra, deMuestra) {
        Boton("Hacerlo hoy", {}, icono = Iconos.Empezar)
        Boton("Saltear", {}, Variante.PLANO, chico = true, icono = Iconos.Saltar)
    }
    NadaHoy(Calendario.Estado(emptyList(), emptyList(), listOf(Calendario.Turno(yoga, kotlinx.datetime.LocalDate(2026, 12, 29))), 1, 3)) {}
}

@Composable
fun PEjercicios() {
    Cabecera("Ejercicios", "los que ya usaste o creaste")
    val pausa = Ejercicio("v", "Sentadilla con pausa", Nivel.SECUNDARIO, "fuerza-sentadilla", listOf("pausa"), false, mapOf("cuádriceps" to 1.0), null)
    ListaEjercicios(deMuestra.filterKeys { it in listOf("fuerza-sentadilla", "fuerza-rumano", "yoga-paloma", "estirar-pancake") } + ("v" to pausa)) {}
}

@Composable
fun PEditarEjercicio() {
    Cabecera("Hip thrust con barra", "fuerza")
    FormaEjercicio(deMuestra.getValue("fuerza-hip-thrust"), Descansos(), true) {}
}

@Composable
fun PNotacion() {
    Cabecera("Notación", "los grupos van separados por coma")
    Tabla(
        listOf("Se escribe", "Quiere decir"),
        listOf(
            listOf("8@7", "una serie de 8 a RPE 7"),
            listOf("1x6-8@9", "rango de reps"),
            listOf("3x8@70%", "% del máximo del día"),
            listOf("3x5@80%ref", "% del de referencia"),
            listOf("-10% 2x8", "10 % menos que el top"),
            listOf("3x8 @100kg", "kilos fijos"),
            listOf("3x5+", "al menos 5"),
            listOf("7min amrap", "las que salgan en 7 min"),
            listOf("15@9 +myo 4x5", "activación y 4 miniseries"),
            listOf("8@9 +drop 2x20%", "dos bajadas del 20 %"),
            listOf("+cluster 20s", "pausa dentro de la serie"),
            listOf("3x5 pausa", "variante, al final: también pines, bloques, tempo 3-1-0…"),
            listOf("2x3 sin cinto", "sin una del ejercicio"),
            listOf("# dormí mal", "nota"),
        ),
        listOf(1f, 1.4f),
    )
}

/** Una serie sostenida en el play: lista para arrancar, acomodándose y corriendo. */
@Composable
fun PPostura() {
    val silla = entreno.nucleo.Posturas.CATALOGO.first()
    Caja(destacada = true) {
        Texto("serie 2/4 · 4x20-40s@8", Tipo.rotulo, tenue = true)
        Texto(silla.nombre, Tipo.titulo)
        Texto("20–40 s @8")
        Texto("unos segundos más que la vez anterior", Tipo.chico, tenue = true)
        Texto(silla.indicaciones!!, Tipo.chico)
        RelojSosten(null, 35) {}
        CampoNumero("segundos", "35", {}, 5.0)
        Texto("RPE", Tipo.rotulo, tenue = true)
        Segmentado(listOf("7", "7,5", "8", "8,5", "9", "9,5", "10"), 2, {})
        Acciones {
            Boton("Hecho", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
            Boton("Saltar", {}, Variante.PLANO, icono = Iconos.Saltar)
        }
    }
    Caja { RelojSosten(entreno.nucleo.Sosten.cuenta(2_000, 35, false), 35) {} }
    Caja { RelojSosten(entreno.nucleo.Sosten.cuenta(17_000, 35, false), 35) {} }
}
