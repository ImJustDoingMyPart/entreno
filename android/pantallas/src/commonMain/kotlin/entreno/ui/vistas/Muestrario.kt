package entreno.ui.vistas

import entreno.ui.piezas.Relevo
import entreno.ui.piezas.Aparece
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.ui.piezas.Atado
import entreno.ui.piezas.Item
import entreno.ui.piezas.Acciones
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Barra
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.CampoPrescripcion
import entreno.ui.piezas.CampoTexto
import entreno.ui.piezas.Caja
import entreno.ui.piezas.CuerpoHoja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.FilaLista
import entreno.ui.piezas.Grafico
import entreno.ui.piezas.Grupo
import entreno.ui.piezas.GrupoBotones
import entreno.ui.piezas.Icono
import entreno.ui.piezas.Insignia
import entreno.ui.piezas.Interruptor
import entreno.ui.piezas.Pestanas
import entreno.ui.piezas.Pila
import entreno.ui.piezas.Portada
import entreno.ui.piezas.Seccion
import entreno.ui.piezas.Segmentado
import entreno.ui.piezas.Tabla
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Esp
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tema
import entreno.ui.tema.Tipo

/**
 * El muestrario: cada pieza de cada familia y las propuestas para lo que la maqueta no resuelve, con
 * datos inventados. Es la puerta de aprobación estética de la etapa 5. Cada lámina también se dibuja en
 * la PC, en claro y oscuro (`MuestrarioTest`).
 */
class Lamina(val nombre: String, val contenido: @Composable () -> Unit)

val laminas = listOf(
    Lamina("01-hoy") { LaminaHoy() },
    Lamina("02-sesion") { LaminaSesion() },
    Lamina("03-registrar") { LaminaRegistrar() },
    Lamina("04-progreso") { LaminaProgreso() },
    Lamina("05-programa") { LaminaPrograma() },
    Lamina("06-editor-fuerza") { BEditorFuerza() },
    Lamina("07-correr") { BInicio() },
    Lamina("08-antes") { BAntes() },
    Lamina("09-umbral-cinta") { BUmbral(true) },
    Lamina("10-umbral-calle") { BUmbral(false) },
    Lamina("11-en-curso") { BEnCurso() },
    Lamina("13-al-terminar") { BFin() },
    Lamina("14-editor-guion") { BEditorCorrer() },
    Lamina("15-paso") { BPasoCorrer() },
    Lamina("17-cadencia") { BCadencia() },
    Lamina("18-ajustes") { LaminaAjustes() },
    Lamina("19-grupo") { PGrupo() },
    Lamina("20-grupo-avanzado") { PGrupoTecnica() },
    Lamina("21-ejercicio-inicial") { PEjercicio() },
    Lamina("22-texto-error") { PTextoError() },
    Lamina("23-variantes") { PVariantes() },
    Lamina("24-elegir-ejercicio") { PElegirEjercicio() },
    Lamina("25-dia-y-menu") { PDia() },
    Lamina("26-ejercicios") { PEjercicios() },
    Lamina("27-editar-ejercicio") { PEditarEjercicio() },
    Lamina("28-notacion") { PNotacion() },
    Lamina("29-peso") { PPeso() },
    Lamina("30-tecnica") { PTecnica() },
    Lamina("31-ejercicio-avanzado") { PEjercicioPro() },
    Lamina("32-nivel") { PNivel() },
    Lamina("33-postura") { PPostura() },
    Lamina("34-semanas") { PSemanas() },
    Lamina("35-avance") { PAvance() },
    Lamina("36-cierre-de-ciclo") { PCierreCiclo() },
    Lamina("37-series-mixtas") { PMixtas() },
    Lamina("38-dias-fijos") { PDiasFijos() },
    Lamina("39-movimiento") { LaminaMovimiento() },
)

@Composable
fun Muestrario() {
    for (l in laminas) {
        Seccion(l.nombre) { Pila { l.contenido() } }
    }
}

@Composable
private fun BloqueDia() {
    Caja {
        Acciones {
            Column {
                Texto("Toca en la rotación", Tipo.chico, tenue = true)
                Texto("Día 1", Tipo.titulo)
            }
            Texto("~55 min", Tipo.chico, tenue = true)
        }
        Texto("Sentadilla · Banca · Dominadas · Fondos", Tipo.chico, tenue = true)
        Boton("Empezar", {}, Variante.PRIMARIO, icono = Iconos.Empezar, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun LaminaHoy() {
    var con by remember { mutableStateOf(true) }
    Portada("Hoy", "miércoles 2 de diciembre") { Insignia("semana 49", contorno = true) }
    BloqueDia()
    Interruptor("Con los opcionales (Fondos)", con, { con = it })
    Seccion("Después") {
        Grupo(listOf("Día 2" to "Peso muerto · Sentadilla con pausa · Banca cerrado", "Día 3" to "Sentadilla · Banca · Remo")) { (d, e) ->
            FilaLista(d, e, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
        }
    }
    Seccion("También hoy") {
        Grupo(listOf(0, 1)) { i ->
            if (i == 0) FilaLista("Larga · 55 min suaves", "5 más que la última", glifo = Iconos.Correr)
            else FilaLista("¿Cómo amaneciste?", "Recuperación y agujetas, dos toques", glifo = Iconos.Sueno) { Boton("Responder", {}, chico = true) }
        }
    }
    AvisoCaja("Guardia ayer: una back-off menos por ejercicio.")
}

@Composable
private fun LaminaSesion() {
    val c = Tema.c
    Fila {
        Boton("", {}, Variante.PLANO, icono = Iconos.Atras)
        Column(Modifier.weight(1f)) {
            Texto("Día 1", Tipo.fuerte)
            Texto("31:04 · 4 de 8 series", Tipo.chico, tenue = true)
        }
        Boton("", {}, Variante.PLANO, icono = Iconos.Opciones)
    }
    Barra(0.5f)
    Fila {
        Texto("Sentadilla", Tipo.fuerte)
        Insignia("básico")
    }
    Grupo(listOf(0, 1, 2, 3)) { i ->
        when (i) {
            0 -> FilaLista("160 × 2 @ 8", glifo = Iconos.Resuelta, tinteGlifo = c.bien, tenue = true)
            1 -> FilaLista("162,5 × 2 @ 8,5", glifo = Iconos.Resuelta, tinteGlifo = c.bien, tenue = true)
            2 -> FilaLista("145 × 3–5 @7–9", "back-off · sugerencia 145 × 4", glifo = Iconos.Actual, tinteGlifo = c.texto, actual = true) {
                Boton("Registrar", {}, Variante.PRIMARIO, chico = true)
            }
            else -> FilaLista("145 × 3–5 @7–9", "back-off", glifo = Iconos.Pendiente)
        }
    }
    // Lo encadenado (superserie, dropset): el mismo riel en la tarjeta, la lista, el descanso y Hoy.
    Atado {
        Texto("Superserie · 1 de 3", Tipo.rotulo)
        Item("Remo con mancuerna", "10 @8")
        Item("Press inclinado", "10 @8")
    }
    Caja {
        Fila {
            Icono(Iconos.Descanso)
            Column(Modifier.weight(1f)) {
                Texto("1:47", Tipo.numero)
                Texto("de 3:00 · después del top", Tipo.chico, tenue = true)
            }
            GrupoBotones(listOf<Pair<String, () -> Unit>>("+30 s" to {}, "Listo" to {}))
        }
    }
}

@Composable
private fun LaminaRegistrar() {
    var kg by remember { mutableStateOf("145") }
    var reps by remember { mutableStateOf("4") }
    var rpe by remember { mutableStateOf<Int?>(3) }
    CuerpoHoja {
        Column {
            Texto("Sentadilla · back-off 2 de 2", Tipo.chico, tenue = true)
            Texto("145 kg × 3–5 @ 7–9", Tipo.titulo)
            Texto("La vez anterior llegó a 5 @ 8: misma carga, una rep más o menos RPE.", Tipo.chico, tenue = true)
        }
        Fila {
            CampoNumero("kilos", kg, { kg = it }, 2.5, Modifier.weight(1f))
            CampoNumero("repeticiones", reps, { reps = it }, 1.0, Modifier.weight(1f))
        }
        Column {
            Texto("RPE", Tipo.rotulo, tenue = true)
            Segmentado(listOf("6", "7", "7,5", "8", "8,5", "9", "10"), rpe, { rpe = it })
        }
        Acciones {
            Boton("Saltar", {}, Variante.PLANO, icono = Iconos.Saltar)
            Boton("Guardar y descansar", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
        }
    }
}

@Composable
private fun LaminaProgreso() {
    var t by remember { mutableStateOf(0) }
    Portada("Progreso")
    Pestanas(listOf("Sentadilla", "Banca", "P. muerto"), t, { t = it })
    Acciones {
        Column {
            Texto("e1RM · barra baja con cinturón", Tipo.chico, tenue = true)
            Texto("181 kg", Tipo.cifra)
        }
        Insignia("+13 en 12 sem", glifo = Iconos.Sube)
    }
    Grafico(listOf(168.0, 170.0, 169.5, 172.0, 171.0, 174.5, 173.0, 176.0, 175.5, 178.0, 177.0, 180.5, 181.0), "8 sep", "1 dic")
    Tabla(
        listOf("Fecha", "Top", "Back-offs", "e1RM"),
        listOf(listOf("1 dic", "162,5 × 2 @ 8,5", "145 × 5, 4", "181"), listOf("24 nov", "160 × 2 @ 8", "142,5 × 5, 5", "180,5")),
        listOf(1f, 2f, 1.6f, 0.8f),
    )
}

@Composable
private fun LaminaPrograma() {
    var dia by remember { mutableStateOf(0) }
    Portada("Programa", "Dosis mínima") { Boton("", {}, Variante.PLANO, icono = Iconos.Opciones) }
    Pestanas(listOf("Día 1", "Día 2", "Día 3", "Día 4"), dia, { dia = it })
    Grupo(listOf("Sentadilla" to "1 serie de 1 a 3 y 3 de 3 a 5", "Banca" to "3 series de 3 a 6", "Dominadas" to "1 serie de 5 a 8, con dropset")) { (n, p) ->
        FilaLista(n, p, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
    }
    Boton("Agregar ejercicio", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun LaminaAjustes() {
    var sonido by remember { mutableStateOf(true) }
    var vibra by remember { mutableStateOf(true) }
    var peso by remember { mutableStateOf("79") }
    var inc by remember { mutableStateOf("2,5") }
    var nombre by remember { mutableStateOf("Sentadilla con pines") }
    Portada("Ajustes")
    Seccion("Datos") {
        Grupo(listOf("Respaldo automático" to "Entreno/respaldos · hoy 20:14", "Importar respaldo" to "Reemplaza todo", "Exportar" to "JSON o texto para una IA")) { (t, d) ->
            FilaLista(t, d, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
        }
    }
    Seccion("Aviso del descanso") {
        Interruptor("Sonido", sonido, { sonido = it })
        Interruptor("Vibración", vibra, { vibra = it })
    }
    Seccion("Carga") {
        Fila {
            CampoNumero("peso corporal", peso, { peso = it }, 0.5, Modifier.weight(1f))
            CampoNumero("incremento", inc, { inc = it }, 0.5, Modifier.weight(1f))
        }
        CampoTexto(nombre, { nombre = it })
    }
    Box(Modifier.fillMaxWidth()) { Texto("Versión 0.1", Tipo.chico, tenue = true) }
}

/** Lo que se mueve, para verlo a mano: lo que aparece, lo que se releva y la barra. */
@Composable
private fun LaminaMovimiento() {
    var si by remember { mutableStateOf(false) }
    var n by remember { mutableStateOf(1) }
    Boton(if (si) "Plegar" else "Desplegar", { si = !si }, icono = Iconos.Mas)
    Aparece(si) { Caja { Texto("Esto hizo lugar para entrar.") } }
    Boton("Siguiente", { n = n % 3 + 1 }, icono = Iconos.Siguiente)
    Relevo(n, { it }) { x -> Caja { Texto("Serie $x", Tipo.titulo) } }
    Barra(n / 3f)
}
