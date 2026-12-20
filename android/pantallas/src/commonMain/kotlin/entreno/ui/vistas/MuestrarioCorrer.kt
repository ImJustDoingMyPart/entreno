package entreno.ui.vistas

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import entreno.ui.piezas.*
import entreno.ui.tema.Iconos
import entreno.ui.tema.Tipo

@Composable
private fun Cabeza(titulo: String, detalle: String) = Fila {
    Boton("", {}, Variante.PLANO, icono = Iconos.Atras)
    Column(Modifier.weight(1f)) {
        Texto(titulo, Tipo.fuerte)
        Texto(detalle, Tipo.chico, tenue = true)
    }
    Boton("", {}, Variante.PLANO, icono = Iconos.Opciones)
}

/** Cardio (PLAN-cardio.md): dibujos del muestrario con datos inventados; nada suena ni responde. */
@Composable
fun BInicio() {
    Portada("Cardio") { Insignia("1/2 esta semana", contorno = true) }
    Caja(destacada = true) {
        Texto("Toca en la rotación", Tipo.chico, tenue = true)
        Texto("Específica · 6 × 400 m", Tipo.titulo)
        Texto("Cinta al 1 % · unos 35 min", Tipo.chico, tenue = true)
        Boton("Empezar con voz", {}, Variante.PRIMARIO, icono = Iconos.Empezar, modifier = Modifier.fillMaxWidth())
        Acciones {
            Boton("Registrar", {}, Variante.PLANO, icono = Iconos.Hecho)
            Boton("Saltear", {}, Variante.PLANO, chico = true, icono = Iconos.Saltar)
        }
    }
    CajaMeta(
        "Prueba de 2.400 m",
        entreno.nucleo.ProgresoCardio.EstadoMeta(81, "12:00 · 5:00/km", "15:50 · 6:36/km (2026-11-24)", "Faltan 3:50 para la meta."),
    )
    Seccion("Del reloj") {
        Texto("Exportá la carrera desde Zepp y compartila con Entreno, o elegí el archivo. Si hoy hubo una salida guiada, la completa.", Tipo.chico, tenue = true)
        Boton("Importar .fit", {}, icono = Iconos.Importar, modifier = Modifier.fillMaxWidth())
    }
    Seccion("Mis guiones") {
        Grupo(listOf("Cuestas cortas" to "8 × (30 s fuerte / 90 s caminando)", "Trote con cadencia" to "30 min · 172 pasos por minuto")) { (n, d) ->
            FilaLista(n, d, alTocar = {}) { Icono(Iconos.Siguiente, tenue = true) }
        }
        Boton("Guion nuevo", {}, icono = Iconos.Mas, modifier = Modifier.fillMaxWidth())
    }
    Seccion("Últimas") {
        Tabla(
            listOf("Fecha", "Tipo", "Distancia", "Ritmo", "Cadencia"),
            listOf(listOf("3 dic", "Fácil", "5,3 km", "7:32", "164"), listOf("24 nov", "Test", "2,4 km", "6:36", "168")),
            listOf(1f, 0.8f, 1.1f, 0.7f, 1.1f),
        )
    }
}

@Composable
fun BAntes() {
    Cabeza("Específica · 6 × 400 m", "unos 35 min · cinta")
    Segmentado(listOf("Cinta", "Calle"), 0, {})
    Grupo(listOf(
        "Rampa" to "2 min a 7 · 2 a 8 · 2 a 8,5 km/h",
        "Pasada de prueba" to "20 s a 10,3 km/h",
        "Pausa" to "2 min a 6 km/h o menos",
        "6 × tramo y pausa" to "2:20 a 10,3 km/h · 2 min a 6",
        "Vuelta a la calma" to "3 min suaves",
    )) { (n, d) -> FilaLista(n, d) }
    Seccion("Durante la carrera") {
        Interruptor("Voz", true, {})
        Interruptor("Decir las velocidades", true, {})
        CampoNumero("segundos para que la cinta llegue", "10", {}, 1.0)
        Interruptor("Metrónomo en los tramos", false, {})
    }
    Boton("Empezar", {}, Variante.PRIMARIO, icono = Iconos.Empezar, modifier = Modifier.fillMaxWidth())
}

@Composable
fun BEnCurso() {
    val g = entreno.nucleo.Guion(
        "m", "Específica",
        bloques = listOf(
            entreno.nucleo.Paso("Rampa", entreno.nucleo.Fin.Tiempo(360), kmh = 8.0),
            entreno.nucleo.Repetir(6, listOf(entreno.nucleo.Paso("Tramo", entreno.nucleo.Fin.Tiempo(140), kmh = 10.3, cuenta = true), entreno.nucleo.Paso("Pausa", entreno.nucleo.Fin.Tiempo(120), kmh = 6.0)), sinUltimo = true),
            entreno.nucleo.Paso("Vuelta a la calma", entreno.nucleo.Fin.Tiempo(180), kmh = 6.0, calma = true),
        ),
    )
    val pasos = entreno.nucleo.plano(g, entreno.nucleo.Lugar.CINTA, 0)
    EnCurso("Específica", pasos, entreno.nucleo.Posicion(5, 68, enPausa = false, terminada = false, totalActivo = 1120), true, entreno.nucleo.TipoEvento.SALTAR)
}

@Composable
fun BCadencia() {
    Texto("Metrónomo en los tramos, encendido", Tipo.chico, tenue = true)
    CuerpoHoja {
        Column {
            Texto("Cadencia", Tipo.titulo)
            Texto("En tu última fácil fueron 164. Un 5 % más son 172.", Tipo.chico, tenue = true)
        }
        CampoNumero("pasos por minuto", "172", {}, 1.0)
        Texto("Un clic cada dos pasos: cae siempre en el mismo pie.", Tipo.chico, tenue = true)
        Acciones {
            Boton("Probar", {}, Variante.PLANO, icono = Iconos.Empezar)
            Boton("Listo", {}, Variante.PRIMARIO, icono = Iconos.Hecho)
        }
    }
}

@Composable
fun BFin() {
    Portada("Listo", "Específica · hoy")
    Caja {
        CampoNumero("tramos completos de 400 m", "5", {}, 1.0)
        CampoNumero("metros del tramo cortado", "250", {}, 50.0)
        Texto("2.250 m a ritmo. Con 6 completos pasás a 600 m.", Tipo.chico, tenue = true)
    }
    CampoNumero("kilómetros", "4,9", {}, 0.1)
    Column {
        Texto("RPE DE LA SESIÓN", Tipo.rotulo, tenue = true)
        Segmentado(listOf("5", "6", "7", "8", "9", "10"), 3, {})
    }
    Texto("Pulso y cadencia se completan al importar la carrera del reloj.", Tipo.chico, tenue = true)
    Boton("Guardar carrera", {}, Variante.PRIMARIO, icono = Iconos.Hecho, modifier = Modifier.fillMaxWidth())
}
