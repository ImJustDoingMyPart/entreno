package entreno.ui.vistas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import entreno.nucleo.Ejercicio
import entreno.nucleo.Nivel
import entreno.nucleo.Periodizacion
import entreno.ui.piezas.*
import entreno.ui.tema.Iconos

/** Un programa con semanas: los mismos días, y las series de la semana elegida. */
@Composable
fun PSemanas() {
    var semana by remember { mutableStateOf(1) }
    Portada("Programa", "Fuerza y yoga") { Boton("", {}, Variante.PLANO, icono = Iconos.Opciones) }
    Pestanas(listOf("Día 1", "Día 2", "Día 3"), 0, {})
    Seccion("Semana") { Pestanas(listOf("1", "2", "3", "4", "5"), semana, { semana = it }) }
    Grupo(listOf("Sentadilla" to "4 series de 5", "Banca cerrada" to "3 series de 8", "Puente" to "esta semana no se hace")) { (n, p) ->
        FilaLista(n, p, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
    }
    CuerpoHoja { HojaSemana(5, 3, 2) {} }
}

@Composable
fun PAvance() {
    var a by remember { mutableStateOf(Periodizacion.Avance(series = 1, carga = 2.5, descarga = true)) }
    CuerpoHoja { FormaAvance("Sentadilla", "3x5@7 70%ref", 5, a, 2.5, { a = it }, {}) {} }
    CuerpoHoja { FormaAvance("Remo", "3x8@8", 4, Periodizacion.Avance(series = 1, descarga = true), 2.5, {}, {}) {} }
}

@Composable
fun PCierreCiclo() {
    val dias = (1..2).flatMap { w -> (1..3).map { d -> entreno.nucleo.Plantilla("$w$d", "$w.$d", listOf(entreno.nucleo.Slot("$w$d", "e$d", "${w + 2}x5@8", false))) } }
    Caja {
        Texto("Los programas ahora tienen semanas", entreno.ui.tema.Tipo.titulo)
        JuntarSemanas(Periodizacion.juntar(entreno.nucleo.Programa("p", "P", true, dias))!!) {}
    }
    val ejs = listOf("Sentadilla", "Press militar").associateWith { Ejercicio(it, it, Nivel.BASICO, null, emptyList(), false, emptyMap(), null) }
    FormaCierre(2, listOf(Periodizacion.Subida("Sentadilla", null, 170.0, 175.0, 5.0), Periodizacion.Subida("Press militar", "s", null, null, 2.5)), ejs) {}
    FormaCierre(3, emptyList(), ejs) {}
}

/** Lo que distingue a unas series mixtas: la insignia rellena, el aviso del cambio y el riel que las junta. */
@Composable
fun PMixtas() {
    Caja(destacada = true) {
        Texto("serie 2/3 · 1x5@8 pausa, 2x5@8", entreno.ui.tema.Tipo.rotulo, tenue = true)
        Texto("Sentadilla", entreno.ui.tema.Tipo.titulo)
        AvisoMixta(entreno.nucleo.Mixtas.Turno("Sentadilla", "sin pausa", "con pausa", false))
    }
    Caja { AvisoMixta(entreno.nucleo.Mixtas.Turno("Sentadilla", "con pausa", null, true)) }
    Atado {
        Texto("Sentadilla", entreno.ui.tema.Tipo.rotulo)
        Fila { Insignia("con pausa", contorno = true); Texto("serie 1/3", entreno.ui.tema.Tipo.chico, tenue = true) }
        Fila { Insignia("sin pausa", fuerte = true); Texto("serie 2/3", entreno.ui.tema.Tipo.chico, tenue = true) }
    }
}
