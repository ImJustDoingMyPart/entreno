package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import entreno.nucleo.Programa
import entreno.nucleo.Rutina
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

private fun n(x: Int, uno: String, varios: String) = if (x == 1) "1 $uno" else "$x $varios"

internal fun cuantosDias(p: Programa): String =
    listOfNotNull(n(p.plantillas.size, "día", "días"), p.semanas?.let { n(it, "semana", "semanas") }).joinToString(", ")

/** Qué trae una rutina suelta y qué va a pasar, antes de sumarla. */
@Composable
internal fun HojaRutina(s: Rutina.Suma, alCancelar: () -> Unit, alSumar: () -> Unit) {
    Column {
        Texto("Importar rutina", Tipo.chico, tenue = true)
        Texto(s.principal.nombre, Tipo.titulo)
        Texto(cuantosDias(s.principal), Tipo.chico, tenue = true)
    }
    Grupo(s.principal.plantillas) { d -> FilaLista(d.nombre, n(d.slots.size, "ejercicio", "ejercicios")) }
    val otros = s.programas.filter { p -> !p.activo && p.id != s.anterior?.id && s.pisados.none { it.id == p.id } }
    if (otros.isNotEmpty()) Texto("También trae: ${otros.joinToString { it.nombre }}.", Tipo.chico, tenue = true)
    for (p in s.pisados) AvisoCaja("Ya tenés «${p.nombre}». Se reemplaza por la del archivo, y lo que le hayas cambiado acá se pierde.")
    if (s.dudosas.isNotEmpty()) AvisoCaja("Hay series que la app no entiende:\n${s.dudosas.joinToString("\n")}", alto = true)
    Texto(
        listOfNotNull(
            "Tu historial no se toca.",
            s.ejercicios.size.takeIf { it > 0 }?.let { "Se ${if (it == 1) "agrega" else "agregan"} ${n(it, "ejercicio", "ejercicios")}." },
            s.conocidos.takeIf { it > 0 }?.let { if (it == 1) "1 ya lo tenés y queda como está." else "$it ya los tenés y quedan como están." },
            s.anterior?.let { "«${it.nombre}» queda guardada: para volver, tocá el nombre de la rutina en Programa." },
        ).joinToString(" "),
        Tipo.chico, tenue = true,
    )
    Acciones {
        Boton("Cancelar", alCancelar, Variante.PLANO)
        Boton("Usar esta rutina", alSumar, Variante.PRIMARIO, icono = Iconos.Hecho)
    }
}
