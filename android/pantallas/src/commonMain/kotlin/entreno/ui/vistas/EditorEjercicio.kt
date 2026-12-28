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
import entreno.nucleo.Catalogo
import entreno.nucleo.Clase
import entreno.nucleo.Descansos
import entreno.nucleo.Ejercicio
import entreno.nucleo.Medida
import entreno.nucleo.Nivel
import entreno.nucleo.Patron
import entreno.nucleo.Variantes
import entreno.ui.Destino
import entreno.ui.Estado
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.Cabecera
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Ficha
import entreno.ui.piezas.Fichas
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Marca
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

private fun Ejercicio.limpio() = copy(nombre = nombre.trim(), indicaciones = indicaciones?.trim()?.ifEmpty { null })

/** Uno que ya está se guarda solo, como el resto de Programa; uno nuevo, al crearlo, y mientras tanto queda como borrador. */
@Composable
fun EditorEjercicio(e: Estado, d: Destino.EditarEjercicio) {
    val todos by e.ejercicios.collectAsState()
    val ajustes by e.ajustes.collectAsState()
    val p = e.programaEnEdicion()
    val original = d.id?.let { todos[it] }
    if (d.id != null && original == null) return
    var x by remember(d.id) { mutableStateOf(original ?: e.borrador ?: Ejercicio(nuevoId(), "", Nivel.ACCESORIO, null, emptyList(), false, emptyMap(), null, medida = Medida.PESO)) }
    fun poner(y: Ejercicio) {
        x = y
        if (original == null) e.borrador = y else if (y.nombre.isNotBlank()) e.guardarEjercicio(y.limpio())
    }

    val dia = d.para?.let { u -> p?.plantillas?.find { it.id == u.dia } }
    val padre = x.padreId?.let { todos[it] }
    Cabecera(x.nombre.ifBlank { "Ejercicio nuevo" }, padre?.let { "variante de ${it.nombre}" } ?: Catalogo.nombre(x.clase).lowercase().takeIf { original != null }, { e.volver() })
    FormaEjercicio(x, ajustes.descanso, original != null, ::poner)

    if (original == null) {
        val igual = x.nombre.isNotBlank() && Catalogo.elegibles(todos).any { Catalogo.llano(it.ejercicio.nombre) == Catalogo.llano(x.nombre) }
        if (igual) AvisoCaja("Ya hay un ejercicio que se llama así.")
        Boton(if (dia == null) "Crear" else if (d.para.slot == null) "Crear y agregar a ${dia.nombre}" else "Crear y usar", {
            val listo = x.limpio()
            e.guardarEjercicio(listo)
            e.borrador = null
            val con = todos + (listo.id to listo)
            e.volver()
            d.para?.let { u ->
                if (u.slot == null) e.agregarAlDia(u.dia, e.elegidos + listo.id, con) else e.reemplazar(u, listo.id, con)
                // La lista de donde vino ya cumplió.
                e.volver()
            }
        }, Variante.PRIMARIO, activo = x.nombre.isNotBlank(), icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
    } else {
        val donde = p?.plantillas?.filter { t -> t.slots.any { it.ejercicioId == x.id } }?.map { it.nombre }.orEmpty()
        if (x.archivado != true && donde.isNotEmpty()) Texto("Está en ${donde.joinToString(", ")}. Archivarlo lo saca de las listas para elegir, no de esos días.", Tipo.chico, tenue = true)
        Boton(if (x.archivado == true) "Desarchivar" else "Archivar", { poner(x.copy(archivado = x.archivado != true)) }, Variante.PLANO, modifier = Modifier.fillMaxWidth())
    }
}

private val MEDIDAS = listOf(
    Triple(Medida.PESO, "Con peso", "Kilos y repeticiones. La app sugiere el peso."),
    Triple(Medida.CUERPO, "Con el cuerpo", "Repeticiones, y el lastre si llevás."),
    Triple(Medida.SEGUNDOS, "En segundos", "Cuánto dura cada serie, con cuenta regresiva."),
    Triple(Medida.REPETICIONES, "Repeticiones", "Solo cuántas, sin peso."),
)

private fun minutos(s: Int) = if (s % 60 == 0) "${s / 60} min" else "$s s"

/** Los campos, sin saber si es nuevo: del tipo y de cómo se anota sale cuáles aparecen. */
@Composable
internal fun FormaEjercicio(x: Ejercicio, descansos: Descansos, abierto: Boolean, alCambiar: (Ejercicio) -> Unit) {
    val fuerza = x.clase == null
    var mas by remember(x.id) { mutableStateOf(abierto) }
    Rotulado("nombre") { CampoTexto(x.nombre, { alCambiar(x.copy(nombre = it)) }, pista = "Cómo se llama") }
    // Una variante es del mismo tipo y del mismo movimiento que su raíz.
    if (x.padreId == null) {
        Seccion("Tipo") {
            Fichas {
                for (c in listOf<Clase?>(null) + Clase.entries) Ficha(Catalogo.nombre(c), if (x.clase == c) Marca.SI else Marca.NO) {
                    if (x.clase != c) alCambiar(x.copy(clase = c, nivel = Nivel.ACCESORIO, patron = null, variantes = emptyList()).anotando(Catalogo.medida(c)))
                }
            }
        }
        if (fuerza) Seccion("Movimiento") {
            Fichas {
                val actual = Catalogo.patron(x)
                for (m in Patron.entries) Ficha(m.nombre, if (actual == m) Marca.SI else Marca.NO) { alCambiar(x.copy(patron = m)) }
            }
        }
    }
    Seccion("Cómo se anota") {
        Grupo(MEDIDAS) { (m, t, det) -> Opcion(Eleccion(t, det, x.anota == m) { alCambiar(x.anotando(m)) }) }
    }
    if (fuerza) Seccion("Lugar en el programa") {
        // El calentamiento es de los que llevan barra: ni los corporales ni los accesorios lo tienen.
        val calienta = x.anota == Medida.PESO
        Grupo(
            listOf(
                Triple(Nivel.BASICO, "Básico", if (calienta) "y calentamiento completo" else null),
                Triple(Nivel.SECUNDARIO, "Secundario", if (calienta) "y calentamiento corto" else null),
                Triple(Nivel.ACCESORIO, "Accesorio", if (calienta) "y sin calentamiento" else null),
            ),
        ) { (n, t, det) -> Opcion(Eleccion(t, listOfNotNull("${minutos(descansos.de(n))} de descanso", det).joinToString(" "), x.nivel == n) { alCambiar(x.copy(nivel = n)) }) }
    }
    Seccion("Músculos") {
        Texto("Un toque, el que se busca; dos, el que acompaña (½ serie).", Tipo.chico, tenue = true)
        Fichas {
            for (m in Catalogo.MUSCULOS + x.musculos.keys.filter { it !in Catalogo.MUSCULOS }) {
                val f = x.musculos[m]
                Ficha(if (f != null && f < 1.0) "$m ½" else m, if (f == null) Marca.NO else if (f < 1.0) Marca.MEDIA else Marca.SI) {
                    alCambiar(x.copy(musculos = if (f == null) x.musculos + (m to 1.0) else if (f >= 1.0) x.musculos + (m to 0.5) else x.musculos - m))
                }
            }
        }
    }
    if (!mas) {
        Grupo(listOf(0)) { Entrar("Más opciones", if (fuerza) "cómo se hace, variantes de siempre, máximo" else "cómo se hace") { mas = true } }
        return
    }
    Rotulado("cómo se hace") { CampoTexto(x.indicaciones ?: "", { alCambiar(x.copy(indicaciones = it.ifEmpty { null })) }, largo = true, pista = "Se lee antes de cada serie") }
    if (x.pidePeso) {
        Numero("máximo estimado (kg)", x.e1rmRef, 2.5) { v -> alCambiar(x.copy(e1rmRef = v?.takeIf { it > 0 })) }
        Texto(if (x.corporal) "Con el cuerpo incluido. Vacío, sale de lo que registres." else "Vacío, sale de lo que registres.", Tipo.chico, tenue = true)
    }
    if (x.anota == Medida.PESO && x.nivel != Nivel.ACCESORIO) Numero("calentar desde (kg)", x.calentarDesde, 2.5) { v -> alCambiar(x.copy(calentarDesde = v?.takeIf { it > 0 })) }
    if (fuerza && x.padreId == null) Seccion("Lo hacés siempre con") {
        Column { Casillas(Variantes.ofrecidas(x, listOf(x)), x.variantes) { alCambiar(x.copy(variantes = it)) } }
        Texto("Para una vez sola, la pausa o los pines se tildan en el ejercicio del día.", Tipo.chico, tenue = true)
    }
}
