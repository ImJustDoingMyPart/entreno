package entreno.ui.vistas

import entreno.ui.tema.Iconos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import entreno.nucleo.fmt
import entreno.ui.Estado
import entreno.ui.piezas.AvisoCaja
import entreno.ui.piezas.Boton
import entreno.ui.piezas.CampoNumero
import entreno.ui.piezas.Caja
import entreno.ui.piezas.Fila
import entreno.ui.piezas.Texto
import entreno.ui.piezas.Variante
import entreno.ui.tema.Tipo
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Ajustes: el respaldo (ida y vuelta con la PWA), los permisos del aviso y lo básico de la carga. */
@Composable
fun Ajustes(e: Estado) {
    val a by e.ajustes.collectAsState()

    Caja {
        Texto("Datos", Tipo.rotulo, tenue = true)
        Texto("El respaldo es el mismo JSON de la PWA: se importa de una a la otra en los dos sentidos. Importar un respaldo reemplaza todo; una rutina suelta se suma y no toca el historial.", Tipo.chico, tenue = true)
        Fila {
            Boton("Importar", { e.plataforma.elegirRespaldo() }, icono = Iconos.Importar)
            Boton("Exportar", { e.exportar("entreno-${fechaArchivo(e.ahora())}.json", isoUtc(e.ahora())) }, Variante.PLANO, icono = Iconos.Exportar)
        }
    }

    Caja {
        Texto("Respaldo automático", Tipo.rotulo, tenue = true)
        val r by e.plataforma.respaldoAuto.collectAsState()
        Texto("Al cerrar una sesión se guarda una copia en la carpeta que elijas. Quedan las últimas 30.", Tipo.chico, tenue = true)
        r.carpeta?.let { Texto("Carpeta: $it", Tipo.chico) }
        r.ultimo?.let { Texto("Último: ${fechaHora(it)}", Tipo.chico) }
        r.error?.let { AvisoCaja("Falló: $it", alto = true) }
        Fila {
            Boton(if (r.carpeta == null) "Elegir carpeta" else "Cambiar carpeta", { e.plataforma.elegirCarpeta() })
            if (r.carpeta != null) Boton("Respaldar ahora", { e.plataforma.respaldarAhora() }, Variante.PLANO, icono = Iconos.Exportar)
        }
    }

    Caja {
        Texto("Aviso del descanso", Tipo.rotulo, tenue = true)
        val faltan = e.plataforma.faltantes()
        if (faltan.isEmpty()) Texto("Están todos los permisos que usa el aviso.", Tipo.chico)
        else {
            for (f in faltan) AvisoCaja(f)
            Boton("Pedir permisos", { e.plataforma.pedirPermisos() })
        }
        Texto("Registro de la puerta técnica: ${e.plataforma.rutaRegistro}", Tipo.chico, tenue = true)
    }

    Caja {
        Texto("Carga", Tipo.rotulo, tenue = true)
        var pc by remember(a.pesoCorporal) { mutableStateOf(fmt(a.pesoCorporal)) }
        var inc by remember(a.incremento) { mutableStateOf(fmt(a.incremento)) }
        Fila {
            CampoNumero("peso corporal", pc, { pc = it }, 0.5, Modifier.weight(1f))
            CampoNumero("incremento", inc, { inc = it }, 0.5, Modifier.weight(1f))
        }
        val nuevo = a.copy(
            pesoCorporal = pc.replace(',', '.').toDoubleOrNull() ?: a.pesoCorporal,
            incremento = inc.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: a.incremento,
        )
        if (nuevo != a) Boton("Guardar", { e.guardarAjustes(nuevo) }, Variante.PRIMARIO, chico = true, icono = Iconos.Hecho)
    }

    Boton("Opciones del programa", { e.ir(entreno.ui.Destino.Opciones) }, icono = Iconos.Programa)

    Boton("Muestrario", { e.ir(entreno.ui.Destino.Raiz(entreno.ui.Vista.MUESTRARIO)) }, Variante.PLANO, chico = true)
    Texto("Versión ${e.plataforma.version}", Tipo.chico, tenue = true)
}

private fun isoUtc(t: Long) = kotlin.time.Instant.fromEpochMilliseconds(t).toString()
private fun fechaHora(t: Long) = kotlin.time.Instant.fromEpochMilliseconds(t)
    .toLocalDateTime(TimeZone.currentSystemDefault()).toString().take(16).replace('T', ' ')
private fun fechaArchivo(t: Long) = isoUtc(t).take(10)
