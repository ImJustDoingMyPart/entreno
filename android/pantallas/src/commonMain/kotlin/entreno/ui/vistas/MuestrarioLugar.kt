package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import entreno.ui.piezas.*
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

@Composable
fun BUmbral(cinta: Boolean) {
    Fila {
        Boton("", {}, Variante.PLANO, icono = Iconos.Atras)
        Column(Modifier.weight(1f)) {
            Texto("Umbral · 2 × 8 min", Tipo.fuerte)
            Texto(if (cinta) "unos 27 min · cinta al 1 %" else "unos 33 min · aire libre", Tipo.chico, tenue = true)
        }
    }
    Segmentado(listOf("Cinta", "Aire libre"), if (cinta) 0 else 1, {})
    Grupo(
        listOf(
            "Rampa" to if (cinta) "2 min a 7 · 2 a 8 · 2 a 8,5 km/h" else "10 min de trote que va apurando",
            "Tramo 1 · 8 min" to if (cinta) "RPE 7 · arrancá en 8,5 y ajustá" else "RPE 7 · oraciones cortas",
            "Pausa · 2 min" to if (cinta) "6 km/h o menos" else "muy suave o caminando",
            "Tramo 2 · 8 min" to "RPE 7",
            "Vuelta a la calma" to if (cinta) "3 min a 6 km/h o menos" else "5 min suaves",
        ),
    ) { (n, d) -> FilaLista(n, d) }
    Seccion("Durante la carrera") {
        Interruptor("Voz", true, {})
        if (cinta) {
            Interruptor("Decir las velocidades", true, {})
            CampoNumero("segundos para que la cinta llegue", "10", {}, 1.0)
        } else {
            Interruptor("Recordar la prueba del habla", true, {})
        }
        Interruptor("Cadencia", false, {})
    }
    Boton("Empezar", {}, Variante.PRIMARIO, icono = Iconos.Empezar, modifier = Modifier.fillMaxWidth())
}
