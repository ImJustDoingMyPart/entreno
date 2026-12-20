package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import entreno.ui.piezas.*
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

@Composable
private fun Titulo(t: String, d: String) = Fila {
    Boton("", {}, Variante.PLANO, icono = Iconos.Atras)
    Column(Modifier.weight(1f)) {
        Texto(t, Tipo.fuerte)
        Texto(d, Tipo.chico, tenue = true)
    }
}

@Composable
fun BEditorCorrer() {
    Titulo("Intervalos de prueba", "unos 33 min · cinta")
    Grupo(listOf("2 min" to "7 km/h", "2 min" to "8 km/h")) { (n, d) ->
        FilaLista(n, d, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
    }
    Seccion("Se repite 6 veces") {
        Grupo(listOf("2:20" to "10,3 km/h", "2 min" to "6 km/h")) { (n, d) ->
            FilaLista(n, d, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
        }
    }
    Grupo(listOf("3 min" to "suave")) { (n, d) -> FilaLista(n, d, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) } }
    Acciones {
        Boton("Paso", {}, icono = Iconos.Mas)
        Boton("Repetición", {}, icono = Iconos.Mas)
        Boton("Guardar", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
    }
}

@Composable
fun BPasoCorrer() {
    Texto("Hoja al tocar un paso", Tipo.chico, tenue = true)
    CuerpoHoja {
        Texto("Paso", Tipo.titulo)
        Fila {
            CampoNumero("minutos", "2", {}, 1.0, Modifier.weight(1f))
            CampoNumero("segundos", "20", {}, 5.0, Modifier.weight(1f))
        }
        Segmentado(listOf("km/h", "RPE", "texto", "nada"), 0, {})
        CampoNumero("velocidad", "10,3", {}, 0.1)
        Acciones {
            Boton("Quitar", {}, Variante.PELIGRO, icono = Iconos.Cerrar)
            Boton("Listo", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
        }
    }
}

@Composable
fun BEditorFuerza() {
    Titulo("Sentadilla", "Día 1")
    Segmentado(listOf("Botones", "Texto"), 0, {})
    Grupo(listOf("Top · 1 serie" to "1–3 reps @ 7–9", "Back-off · 3 series" to "3–5 reps @ 7–9")) { (n, d) ->
        FilaLista(n, d, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
    }
    Acciones {
        Boton("Grupo de series", {}, icono = Iconos.Mas)
        Boton("Guardar", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
    }
    Seccion("Queda escrito así") { CampoPrescripcion("1x1-3 @7-9, 3x3-5 @7-9", {}) }
}
