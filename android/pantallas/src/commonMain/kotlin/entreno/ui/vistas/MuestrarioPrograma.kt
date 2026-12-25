package entreno.ui.vistas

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
        GrupoBotones(listOf<Pair<String, () -> Unit>>("Subir" to {}, "Bajar" to {}))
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
        GrupoBotones(listOf<Pair<String, () -> Unit>>("Subir" to {}, "Bajar" to {}))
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
        Column {
            Interruptor("Cinturón", true, {})
            Interruptor("Pines", false, {})
            Interruptor("Pausa", true, {})
            Interruptor("Tempo", false, {})
            Interruptor("Barra alta", false, {})
            Interruptor("Barra baja", true, {})
            Interruptor("Agarre cerrado", false, {})
        }
        AvisoCaja("«Sentadilla con pausa» todavía no existe.")
        Acciones {
            Boton("Volver", {}, Variante.PLANO, icono = Iconos.Deshacer)
            Boton("Crear y usar", {}, Variante.PRIMARIO, icono = Iconos.Mas)
        }
    }
}

@Composable
fun PElegirEjercicio() {
    CuerpoHoja {
        Texto("Elegir ejercicio", Tipo.titulo)
        CampoTexto("sen", {})
        Seccion("Básicos") { Grupo(listOf("Sentadilla barra baja")) { Abre(it) } }
        Seccion("Secundarios") { Grupo(listOf("Sentadilla con pines", "Sentadilla alta")) { Abre(it) } }
        Boton("Ejercicio nuevo", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    }
}

/** La rotación de un día con una superserie y los tres puntos abiertos. */
@Composable
fun PDia() {
    Portada("Programa", "Dosis mínima") { Boton("", {}, Variante.PLANO, icono = Iconos.Opciones) }
    Pestanas(listOf("Día 1", "Día 2", "Día 3", "Día 4"), 0, {})
    Grupo(listOf(0, 1, 2)) { i ->
        when (i) {
            0 -> Abre("Dominadas", "1 serie de 5 a 8, con dropset")
            1 -> FilaLista("Curl supino", "1 serie al fallo con 20 kg", alTocar = {}) { Insignia("superserie") }
            else -> FilaLista("Fondos", "3 series de 8", alTocar = {}) { Insignia("salteable", contorno = true) }
        }
    }
    CuerpoHoja {
        Texto("Programa", Tipo.titulo)
        Rotulado("nombre del bloque") { CampoTexto("Dosis mínima", {}) }
        Rotulado("nombre del día") { CampoTexto("Día 1", {}) }
        Acciones {
            GrupoBotones(listOf<Pair<String, () -> Unit>>("Día antes" to {}, "Día después" to {}))
            Boton("Borrar día", {}, Variante.PELIGRO, chico = true, icono = Iconos.Cerrar)
        }
        Boton("Agregar día", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
        Grupo(listOf("Ejercicios" to "crear, editar y archivar", "Notación" to "cómo se escribe cada cosa")) { (t, d) -> Abre(t, d) }
    }
}

@Composable
fun PEjercicios() {
    Cabecera("Ejercicios", "desde los tres puntos de Programa")
    Seccion("Básicos") {
        Grupo(listOf("Sentadilla barra baja" to "cuádriceps, glúteos · ref 180", "Banca" to "pecho, tríceps ½ · ref 125")) { (n, d) -> Abre(n, d) }
    }
    Seccion("Secundarios") { Grupo(listOf("Sentadilla con pines" to "cuelga de Sentadilla · sin usar")) { (n, d) -> Abre(n, d) } }
    Seccion("Accesorios") { Grupo(listOf("Dominadas" to "espalda, bíceps ½ · corporal")) { (n, d) -> Abre(n, d) } }
    Boton("Ejercicio nuevo", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
}

@Composable
fun PEditarEjercicio() {
    Cabecera("Sentadilla con pines", "secundario")
    Rotulado("nombre") { CampoTexto("Sentadilla con pines", {}) }
    Rotulado("nivel") { Segmentado(listOf("básico", "secundario", "accesorio"), 1, {}) }
    Grupo(listOf("Cuelga de" to "Sentadilla barra baja", "Variantes" to "pines")) { (n, d) -> Abre(n, d) }
    Rotulado("músculos (1 directo, 0,5 indirecto)") { CampoTexto("cuádriceps 1, glúteos 0,5", {}) }
    Fila {
        CampoNumero("e1RM de referencia", "170", {}, 2.5, Modifier.weight(1f))
        CampoNumero("calentar desde", "60", {}, 2.5, Modifier.weight(1f))
    }
    Interruptor("Con peso corporal", false, {})
    Acciones {
        Boton("Archivar", {}, Variante.PLANO)
        Boton("Guardar", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
    }
}

@Composable
fun PNotacion() {
    Cabecera("Notación", "los grupos van separados por coma")
    Tabla(
        listOf("Se escribe", "Quiere decir"),
        listOf(
            listOf("8@7", "una serie de 8 a RPE 7"),
            listOf("1x6-8@9", "rango de reps"),
            listOf("3x8@70%", "% del e1RM del día"),
            listOf("3x5@80%ref", "% del de referencia"),
            listOf("-10% 2x8", "10 % menos que el top"),
            listOf("3x8 @100kg", "kilos fijos"),
            listOf("3x5+", "al menos 5"),
            listOf("7min amrap", "las que salgan en 7 min"),
            listOf("15@9 +myo 4x5", "activación y 4 miniseries"),
            listOf("8@9 +drop 2x20%", "dos bajadas del 20 %"),
            listOf("+cluster 20s", "pausa dentro de la serie"),
            listOf("3x5 pausa", "variante, al final"),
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
