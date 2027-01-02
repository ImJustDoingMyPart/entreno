package entreno.datos

import androidx.room3.Room
import androidx.room3.withWriteTransaction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import entreno.nucleo.Ajuste
import entreno.nucleo.Ajustes
import entreno.nucleo.Carrera
import entreno.nucleo.Chequeo
import entreno.nucleo.DescansoEnCurso
import entreno.nucleo.DiaEstres
import entreno.nucleo.Ejercicio
import entreno.nucleo.Guion
import entreno.nucleo.MarchaEnCurso
import entreno.nucleo.MetaCardio
import entreno.nucleo.OpcionesPrograma
import entreno.nucleo.PreferenciasCardio
import entreno.nucleo.Periodizacion
import entreno.nucleo.Programa
import entreno.nucleo.Respaldo
import entreno.nucleo.Rutina
import entreno.nucleo.Salto
import entreno.nucleo.SaltoCarrera
import entreno.nucleo.Sesion
import entreno.nucleo.ajustesDe
import entreno.nucleo.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

/** Abre (o crea) la base en `ruta`. */
fun abrirBase(ruta: String): Datos = Datos(
    Room.databaseBuilder<BaseRoom>(ruta)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.Default)
        .build(),
)

/** La base con tipos del núcleo: lo único que ve el resto de la app. */
class Datos(val room: BaseRoom) {
    private val t = room.tablas()

    val ejercicios: Flow<List<Ejercicio>> = t.ejercicios().map { l -> l.map { json.decodeFromString(Ejercicio.serializer(), it.datos) } }
    val programas: Flow<List<Programa>> = t.programas().map { l -> l.map { json.decodeFromString(Programa.serializer(), it.datos) } }
    val sesiones: Flow<List<Sesion>> = t.sesiones().map { l -> l.map { json.decodeFromString(Sesion.serializer(), it.datos) } }
    val estres: Flow<List<DiaEstres>> = t.estres().map { l -> l.map { json.decodeFromString(DiaEstres.serializer(), it.datos) } }
    val carreras: Flow<List<Carrera>> = t.carreras().map { l -> l.map { json.decodeFromString(Carrera.serializer(), it.datos) } }
    val chequeos: Flow<List<Chequeo>> = t.chequeos().map { l -> l.map { json.decodeFromString(Chequeo.serializer(), it.datos) } }
    /** La tabla de ajustes, leída una vez por cambio para todos los que la miran. */
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ajustesCrudos: Flow<Map<String, JsonElement>> = t.ajustes()
        .map { l -> l.associate { it.clave to json.parseToJsonElement(it.valor) } }
        .shareIn(alcance, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    /** Un ajuste: se decodifica solo cuando cambia ese. Para leer y volver a escribir van los `leer…`. */
    private fun <T> ajuste(clave: String, f: (JsonElement?) -> T): Flow<T> = ajustesCrudos.map { it[clave] }.distinctUntilChanged().map(f)

    val ajustes: Flow<Ajustes> = ajuste("ajustes") { ajustesDe(it) }
    val saltos: Flow<List<Salto>> = ajuste("saltos") { x -> x?.let { json.decodeFromJsonElement<List<Salto>>(it) } ?: emptyList() }
    val saltosCarrera: Flow<List<SaltoCarrera>> = ajuste("saltosCarrera") { x -> x?.let { json.decodeFromJsonElement<List<SaltoCarrera>>(it) } ?: emptyList() }
    val descanso: Flow<DescansoEnCurso?> = ajuste("descanso") { x -> x?.let { runCatching { json.decodeFromJsonElement<DescansoEnCurso>(it) }.getOrNull() } }

    val guiones: Flow<List<Guion>> = ajuste("guiones") { x -> x?.let { json.decodeFromJsonElement<List<Guion>>(it) } ?: emptyList() }
    val cardio: Flow<PreferenciasCardio> = ajuste("cardio") { x -> x?.let { json.decodeFromJsonElement<PreferenciasCardio>(it) } ?: PreferenciasCardio() }
    val metaCardio: Flow<MetaCardio?> = ajuste("metaCardio") { x -> x?.let { json.decodeFromJsonElement<MetaCardio>(it) } }
    val marcha: Flow<MarchaEnCurso?> = ajuste("marcha") { x -> x?.let { runCatching { json.decodeFromJsonElement<MarchaEnCurso>(it) }.getOrNull() } }

    /** Qué ofrece el editor del programa. Va en su ajuste: la PWA reescribe `ajustes` entero. */
    val opciones: Flow<OpcionesPrograma> = ajuste("opcionesPrograma") { x -> x?.let { json.decodeFromJsonElement<OpcionesPrograma>(it) } ?: OpcionesPrograma() }
    suspend fun guardarOpciones(o: OpcionesPrograma) = t.poner(FilaAjuste("opcionesPrograma", json.encodeToString(OpcionesPrograma.serializer(), o)))
    /** Lo entrenado con ese programa queda en el historial. */
    suspend fun borrarPrograma(id: String) = t.borrarPrograma(id)
    suspend fun guardar(p: Programa) = t.ponerProgramas(listOf(filaPrograma(p)))

    /** El programa junto con lo que cambia con él, en una sola transacción. */
    suspend fun guardarCambioDePrograma(p: Programa, ejercicios: List<Ejercicio> = emptyList(), sesiones: List<Sesion> = emptyList(), saltos: List<Salto>? = null) =
        room.withWriteTransaction {
            t.ponerProgramas(listOf(filaPrograma(p)))
            if (ejercicios.isNotEmpty()) t.ponerEjercicios(ejercicios.map(::filaEjercicio))
            if (sesiones.isNotEmpty()) t.ponerSesiones(sesiones.map(::filaSesion))
            if (saltos != null) guardarSaltos(saltos)
        }

    private suspend fun <T> leerLista(clave: String, de: KSerializer<T>): List<T> =
        t.ajuste(clave)?.let { json.decodeFromString(ListSerializer(de), it.valor) } ?: emptyList()
    suspend fun leerGuiones(): List<Guion> = leerLista("guiones", Guion.serializer())
    suspend fun leerSaltos(): List<Salto> = leerLista("saltos", Salto.serializer())
    suspend fun leerSaltosCarrera(): List<SaltoCarrera> = leerLista("saltosCarrera", SaltoCarrera.serializer())

    suspend fun leerCardio(): PreferenciasCardio = t.ajuste("cardio")?.let { json.decodeFromString(PreferenciasCardio.serializer(), it.valor) } ?: PreferenciasCardio()
    suspend fun leerMarcha(): MarchaEnCurso? = t.ajuste("marcha")?.let { runCatching { json.decodeFromString(MarchaEnCurso.serializer(), it.valor) }.getOrNull() }
    suspend fun guardarCardio(p: PreferenciasCardio) = t.poner(FilaAjuste("cardio", json.encodeToString(PreferenciasCardio.serializer(), p)))
    suspend fun guardarGuiones(g: List<Guion>) = t.poner(FilaAjuste("guiones", json.encodeToString(ListSerializer(Guion.serializer()), g)))
    suspend fun guardarMetaCardio(m: MetaCardio?) =
        if (m == null) t.borrarAjuste("metaCardio") else t.poner(FilaAjuste("metaCardio", json.encodeToString(MetaCardio.serializer(), m)))
    suspend fun guardarMarcha(m: MarchaEnCurso?) =
        if (m == null) t.borrarAjuste("marcha") else t.poner(FilaAjuste("marcha", json.encodeToString(MarchaEnCurso.serializer(), m)))

    suspend fun sesionAbierta(): Sesion? = t.sesionAbierta()?.let { json.decodeFromString(Sesion.serializer(), it.datos) }
    suspend fun todasLasSesiones(): List<Sesion> = t.todasSesiones().map { json.decodeFromString(Sesion.serializer(), it.datos) }
    suspend fun todosLosEjercicios(): Map<String, Ejercicio> = t.todosEjercicios().map { json.decodeFromString(Ejercicio.serializer(), it.datos) }.associateBy { it.id }
    suspend fun todosLosProgramas(): List<Programa> = t.todosProgramas().map { json.decodeFromString(Programa.serializer(), it.datos) }
    suspend fun leerAjustes(): Ajustes = ajustesDe(t.ajuste("ajustes")?.let { json.parseToJsonElement(it.valor) })
    suspend fun leerDescanso(): DescansoEnCurso? = t.ajuste("descanso")?.let { runCatching { json.decodeFromString(DescansoEnCurso.serializer(), it.valor) }.getOrNull() }

    suspend fun guardar(s: Sesion) = t.poner(filaSesion(s))
    suspend fun guardarEjercicios(l: List<Ejercicio>) = t.ponerEjercicios(l.map(::filaEjercicio))
    suspend fun borrarSesion(id: String) = t.borrarSesion(id)
    suspend fun guardarAjustes(a: Ajustes) = t.poner(FilaAjuste("ajustes", json.encodeToString(Ajustes.serializer(), a)))
    suspend fun guardarSaltos(s: List<Salto>) = t.poner(FilaAjuste("saltos", json.encodeToString(ListSerializer(Salto.serializer()), s.takeLast(30))))

    suspend fun guardar(c: Carrera) = t.poner(filaCarrera(c))
    suspend fun borrarCarrera(id: String) = t.borrarCarrera(id)
    suspend fun guardar(c: Chequeo) = t.poner(filaChequeo(c))
    suspend fun guardar(d: DiaEstres) = t.poner(filaEstres(d))
    suspend fun borrarEstres(fecha: String) = t.borrarEstres(fecha)
    suspend fun guardarSaltosCarrera(s: List<SaltoCarrera>) = t.poner(FilaAjuste("saltosCarrera", json.encodeToString(ListSerializer(SaltoCarrera.serializer()), s.takeLast(30))))

    /** El descanso en curso se guarda en la base antes de programar la alarma (PLAN-nativo.md, punto 1). */
    suspend fun guardarDescanso(d: DescansoEnCurso?) =
        if (d == null) t.borrarAjuste("descanso") else t.poner(FilaAjuste("descanso", json.encodeToString(DescansoEnCurso.serializer(), d)))

    /**
     * Un programa guardado con una copia de cada día por semana pasa a tener semanas, con lo entrenado en su
     * lugar. Se corre al abrir la app y al importar un respaldo.
     */
    suspend fun juntarSemanas() = room.withWriteTransaction {
        for (p in todosLosProgramas()) {
            val j = Periodizacion.juntar(p) ?: continue
            val (sesiones, saltos) = Periodizacion.mudar(j, todasLasSesiones(), leerSaltos())
            guardarCambioDePrograma(j.programa, sesiones = sesiones, saltos = saltos)
        }
    }

    /** Reemplaza todo con el contenido de un respaldo, en una sola transacción. */
    suspend fun importar(r: Respaldo) = room.withWriteTransaction {
        t.vaciarEjercicios(); t.vaciarProgramas(); t.vaciarSesiones(); t.vaciarEstres(); t.vaciarCarreras(); t.vaciarChequeos(); t.vaciarAjustes()
        t.ponerEjercicios(r.ejercicios.map(::filaEjercicio))
        t.ponerProgramas(r.programas.map(::filaPrograma))
        t.ponerSesiones(r.sesiones.map(::filaSesion))
        t.ponerEstres(r.estres.map(::filaEstres))
        t.ponerCarreras(r.carreras.map(::filaCarrera))
        t.ponerChequeos(r.chequeos.map(::filaChequeo))
        // Una salida en curso es de otro teléfono, y prendería la guía y el GPS de este.
        t.ponerAjustes(r.ajustes.filter { it.clave != "marcha" }.map { FilaAjuste(it.clave, it.valor.toString()) })
        juntarSemanas()
    }

    /** Suma una rutina suelta ([Rutina]) a lo que hay, en una sola transacción. */
    suspend fun sumarRutina(r: Respaldo): Rutina.Suma = room.withWriteTransaction {
        Rutina.sumar(r, todosLosEjercicios(), todosLosProgramas()).also {
            t.ponerEjercicios(it.ejercicios.map(::filaEjercicio))
            t.ponerProgramas(it.programas.map(::filaPrograma))
        }
    }

    /** Pone en uso otro de los programas guardados. */
    suspend fun usarPrograma(id: String) = room.withWriteTransaction { t.ponerProgramas(Rutina.usar(id, todosLosProgramas()).map(::filaPrograma)) }

    /** Respaldo completo: es lo que se vuelve a importar, en la app o en la PWA. Las siete tablas salen de una misma foto. */
    suspend fun exportar(exportado: String): Respaldo = room.withWriteTransaction { Respaldo(
        formato = "entreno",
        version = 1,
        exportado = exportado,
        ejercicios = t.todosEjercicios().map { json.decodeFromString(Ejercicio.serializer(), it.datos) },
        programas = t.todosProgramas().map { json.decodeFromString(Programa.serializer(), it.datos) },
        sesiones = t.todasSesiones().map { json.decodeFromString(Sesion.serializer(), it.datos) },
        estres = t.todoEstres().map { json.decodeFromString(DiaEstres.serializer(), it.datos) },
        carreras = t.todasCarreras().map { json.decodeFromString(Carrera.serializer(), it.datos) },
        // El descanso y la marcha en curso son estado de este teléfono: no viajan.
        ajustes = t.todosAjustes().filter { it.clave != "descanso" && it.clave != "marcha" }.map { Ajuste(it.clave, json.parseToJsonElement(it.valor)) },
        chequeos = t.todosChequeos().map { json.decodeFromString(Chequeo.serializer(), it.datos) },
    ) }

    private fun filaEjercicio(e: Ejercicio) = FilaEjercicio(e.id, e.nombre, e.padreId, json.encodeToString(Ejercicio.serializer(), e))
    private fun filaPrograma(p: Programa) = FilaPrograma(p.id, p.activo, json.encodeToString(Programa.serializer(), p))
    private fun filaSesion(s: Sesion) = FilaSesion(s.id, s.inicio, s.fin, s.plantillaId, json.encodeToString(Sesion.serializer(), s))
    private fun filaCarrera(c: Carrera) = FilaCarrera(c.id, c.fecha, json.encodeToString(Carrera.serializer(), c))
    private fun filaChequeo(c: Chequeo) = FilaChequeo(c.fecha, json.encodeToString(Chequeo.serializer(), c))
    private fun filaEstres(d: DiaEstres) = FilaEstres(d.fecha, json.encodeToString(DiaEstres.serializer(), d))

    fun cerrar() {
        alcance.cancel()
        room.close()
    }
}
