package entreno.ui.vistas

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import entreno.ui.piezas.Interruptor
import entreno.ui.Estado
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
internal fun HojaRutina(s: Rutina.Suma, nuevos: List<String>, alCancelar: () -> Unit, alSumar: () -> Unit) {
    Column {
        Texto("Importar rutina", Tipo.chico, tenue = true)
        Texto(s.principal.nombre, Tipo.titulo)
        Texto(cuantosDias(s.principal), Tipo.chico, tenue = true)
    }
    Grupo(s.principal.plantillas) { d -> FilaLista(d.nombre, n(d.slots.size, "ejercicio", "ejercicios")) }
    val otros = s.programas.filter { p -> !p.activo && p.id != s.anterior?.id && s.pisados.none { it.id == p.id } }
    if (otros.isNotEmpty()) Texto("También trae: ${otros.joinToString { it.nombre }}.", Tipo.chico, tenue = true)
    for (p in s.pisados) AvisoCaja("Ya tenés «${p.nombre}». Se reemplaza por la del archivo, y lo que le hayas cambiado acá se pierde.")
    if (nuevos.isNotEmpty()) AvisoCaja("La app no conocía ${nuevos.joinToString()}. Se ${if (nuevos.size == 1) "crea como ejercicio nuevo" else "crean como ejercicios nuevos"}.")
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

/** Cómo pedirle una rutina a una IA, y la vuelta. */
@Composable
internal fun HojaIA(e: Estado) {
    var historial by remember { mutableStateOf(false) }
    Texto("Armar con una IA", Tipo.titulo)
    Texto("1. Copiá el pedido y pegalo en el chat que uses. Te va a preguntar qué buscás.", Tipo.chico)
    Texto("2. Cuando la rutina te convenza, copiá su respuesta y tocá «Pegar la respuesta».", Tipo.chico)
    Interruptor("Incluir lo que entrené en las últimas 8 semanas", historial, { historial = it })
    Texto("La app no usa internet: lo que copiás va solo adonde lo pegues.", Tipo.chico, tenue = true)
    Boton("Copiar el pedido", { e.copiarPedido(historial) }, Variante.PRIMARIO, icono = Iconos.Duplicar, modifier = Modifier.fillMaxWidth())
    Boton("Pegar la respuesta", { e.pegarRutina() }, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
}

/** Lo que no se entendió de la respuesta, para devolvérselo a la IA. */
@Composable
internal fun HojaProblemas(problemas: List<String>, alCopiar: () -> Unit, alCerrar: () -> Unit) {
    Texto("La respuesta tiene problemas", Tipo.titulo)
    AvisoCaja(problemas.joinToString("\n"), alto = true)
    Texto("Copiá la corrección, pegala en el mismo chat y después pegá la respuesta nueva.", Tipo.chico, tenue = true)
    Acciones {
        Boton("Cerrar", alCerrar, Variante.PLANO)
        Boton("Copiar la corrección", alCopiar, Variante.PRIMARIO, icono = Iconos.Duplicar)
    }
}
