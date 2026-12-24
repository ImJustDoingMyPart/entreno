package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals

/** Cada función portada contra lo que da la PWA sobre la misma grilla (`scripts/vectores.test.ts`). */
class VectoresTest {
    private val JsonElement.o get() = jsonObject
    private fun JsonElement?.dbl() = (this as? JsonPrimitive)?.doubleOrNull
    private fun JsonElement?.str() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    @Test
    fun rpe() {
        val v = Vectores.leer("rpe.json").o
        for (c in v["tabla"]!!.jsonArray) {
            val reps = c.o["reps"]!!.jsonPrimitive.int
            val r = c.o["rpe"]!!.jsonPrimitive.double
            val donde = "reps $reps @ $r"
            assertEquals(c.o["enTabla"]!!.jsonPrimitive.boolean, Rpe.enTabla(reps, r), donde)
            Vectores.igual(c.o["fraccion"], JsonPrimitive(Rpe.fraccion(reps, r)), donde)
            Vectores.igual(c.o["e1rm100"], JsonPrimitive(Rpe.e1rm(100.0, reps, r)), donde)
        }
        for (c in v["esperados"]!!.jsonArray) {
            val x = c.o
            Vectores.igual(x["rpe"], JsonPrimitive(Rpe.rpeEsperado(x["peso"].dbl()!!, x["reps"]!!.jsonPrimitive.int, x["unoRM"].dbl()!!)), x.toString())
        }
    }

    @Test
    fun prescripcion() {
        for (c in Vectores.leer("prescripcion.json").jsonArray) {
            val linea = c.o["linea"].str()!!
            val esperado = c.o["resultado"]!!.o
            when (val r = Notacion.interpretar(linea)) {
                is Resultado.Ok -> {
                    assertEquals(true, esperado["ok"]!!.jsonPrimitive.boolean, "\"$linea\" tendría que fallar")
                    Vectores.igual(esperado["valor"], json.encodeToJsonElement(r.valor), "\"$linea\"")
                    val describir = r.valor.grupos.map { JsonPrimitive(Notacion.describir(it)) }
                    Vectores.igual(c.o["describir"], JsonArray(describir), "describir \"$linea\"")
                    val roles = r.valor.grupos.indices.map { JsonPrimitive(Notacion.rol(r.valor, it).texto) }
                    Vectores.igual(c.o["roles"], JsonArray(roles), "rol \"$linea\"")
                }
                is Resultado.Error -> {
                    assertEquals(false, esperado["ok"]!!.jsonPrimitive.boolean, "\"$linea\" falló: ${r.error}")
                    assertEquals(esperado["error"].str(), r.error, "\"$linea\"")
                }
            }
        }
    }

    @Test
    fun carga() {
        val v = Vectores.leer("carga.json").o
        for (c in v["redondeos"]!!.jsonArray) {
            Vectores.igual(c.o["r"], JsonPrimitive(Cargas.redondear(c.o["kg"].dbl()!!, c.o["inc"].dbl()!!)), c.toString())
        }
        for (c in v["casos"]!!.jsonArray) {
            val linea = c.o["linea"].str()!!
            val corporal = c.o["corporal"]!!.jsonPrimitive.boolean
            val p = (Notacion.interpretar(linea) as Resultado.Ok).valor
            var series = Cargas.desplegar(p)
            val hechoTop = c.o["hechoTop"]
            if (hechoTop is JsonObject) series = series.toMutableList().also { it[0] = it[0].copy(hecho = json.decodeFromJsonElement<SerieHecha>(hechoTop)) }
            val b = ContextoBase(190.0, 180.0, corporal, 79.0, 2.5)
            val r = Cargas.asignarCargas(p, series, b) { s ->
                val h = s.hecho
                if (h == null || h.rpe == null || s.tipo != null) null
                else Rpe.e1rm(if (corporal) 79 + (h.peso ?: 0.0) else (h.peso ?: 0.0), h.reps, h.rpe)
            }
            Vectores.igual(c.o["series"], json.encodeToJsonElement(r), "\"$linea\" corporal=$corporal top=$hechoTop")
        }
    }

    @Test
    fun calentamiento() {
        for (c in Vectores.leer("calentamiento.json").jsonArray) {
            val x = c.o
            val r = Calentamiento.calentamiento(
                x["top"].dbl()!!, 20.0, 10.0, x["desde"].dbl(), x["conCinto"]!!.jsonPrimitive.boolean, x["prioritario"]!!.jsonPrimitive.boolean,
            )
            Vectores.igual(x["r"], json.encodeToJsonElement(r), x.toString())
        }
    }

    @Test
    fun formato() {
        val v = Vectores.leer("formato.json").o
        for (c in v["kg"]!!.jsonArray) assertEquals(c.o["r"].str(), Formato.kg(c.o["n"].dbl()), c.toString())
        for (c in v["carga"]!!.jsonArray) assertEquals(c.o["r"].str(), Formato.carga(c.o["n"].dbl(), c.o["corporal"]!!.jsonPrimitive.boolean), c.toString())
        for (c in v["hecha"]!!.jsonArray)
            assertEquals(c.o["r"].str(), Formato.hecha(json.decodeFromJsonElement(c.o["h"]!!), c.o["corporal"]!!.jsonPrimitive.boolean), c.toString())
        for (c in v["hechaSegundos"]!!.jsonArray)
            assertEquals(c.o["r"].str(), Formato.hecha(json.decodeFromJsonElement(c.o["h"]!!), c.o["corporal"]!!.jsonPrimitive.boolean, true), c.toString())
        for (c in v["objetivo"]!!.jsonArray)
            assertEquals(c.o["r"].str(), Formato.objetivo(json.decodeFromJsonElement(c.o["o"]!!), c.o["corporal"]!!.jsonPrimitive.boolean), c.toString())
        for (c in v["reloj"]!!.jsonArray) assertEquals(c.o["r"].str(), Formato.reloj(c.o["s"].dbl()!!), c.toString())
    }

    @Test
    fun estres() {
        // Los vectores salen con la zona de la máquina que corrió vitest; se usa la misma.
        val zona = TimeZone.currentSystemDefault()
        for (c in Vectores.leer("estres.json").jsonArray) {
            val estres = json.decodeFromJsonElement<List<DiaEstres>>(c.o["estres"]!!)
            val sesiones = c.o["fuerza"]!!.jsonArray.mapIndexed { i, f ->
                val dia = LocalDate.parse(f.str()!!)
                val t = { h: Int -> LocalDateTime(dia.year, dia.month, dia.day, h, 0).toInstant(zona).toEpochMilliseconds() }
                Sesion("f$i", "", "", "", t(10), t(11), null, "", emptyList())
            }
            val r = Estres.evaluar(estres, sesiones, LocalDate.parse(c.o["hoy"].str()!!), zona)
            Vectores.igual(c.o["r"], json.encodeToJsonElement(r), c.o["estres"].toString())
        }
    }

    @Test
    fun sugerencia() {
        val v = Vectores.leer("sugerencia.json").o
        val ejs = json.decodeFromJsonElement<List<Ejercicio>>(v["ejercicios"]!!).associateBy { it.id }
        // Las mismas historias que arma el script, reconstruidas desde sus parámetros.
        fun serie(grupo: Int, peso: Double?, reps: Int, r: Double?, drop: Boolean = false) = SerieRegistro(
            grupo, if (drop) TipoSerie.DROP else null, Objetivo(Rango(1.0, 10.0), false, null, null, null), SerieHecha(peso, reps, r, 1),
        )
        for (c in v["casos"]!!.jsonArray) {
            val x = c.o
            val ej = ejs[x["ej"].str()]!!
            val linea = x["linea"].str()!!
            val p = (Notacion.interpretar(linea) as Resultado.Ok).valor
            val peso = if (ej.corporal) 10.0 else ej.cargaFija ?: 100.0
            val sesiones = when (x["historia"].str()) {
                "mismoSlot" -> (0..1).map { k ->
                    Sesion("h$k", "p", "d", "D", 1000L * (k + 1), 1000L * (k + 1) + 1, 80.0, "", listOf(ItemSesion("slot", ej.id, linea, false, listOf(
                        serie(0, peso, if (k == 0) 3 else 10, if (k == 0) 8.0 else 9.5), serie(0, peso, 10, 8.0), serie(1, peso, 6, 10.0), serie(1, peso / 2, 9, null, true),
                    ))))
                }
                "otroSlot" -> listOf(Sesion("h9", "p", "d", "D", 5000, 5001, null, "", listOf(ItemSesion("otro", ej.id, "8@8", false, listOf(serie(0, peso, 8, 7.5))))))
                "tope" -> listOf(Sesion("h7", "p", "d", "D", 7000, 7001, 79.0, "", listOf(ItemSesion("slot", ej.id, linea, false,
                    listOf(0, 0, 1, 1).map { serie(it, peso, 12, 7.0) }))))
                "incompleta" -> listOf(Sesion("h8", "p", "d", "D", 6000, 6001, 79.0, "", listOf(ItemSesion("slot", ej.id, linea, false, listOf(
                    serie(0, peso, 2, 9.0), SerieRegistro(0, null, Objetivo(null, false, null, null, null), null),
                )))))
                else -> emptyList()
            }
            val hoy = when (x["hoy"].str()) {
                "bien" -> listOf(serie(0, peso, 3, 8.0))
                "pasada" -> listOf(serie(0, peso, 3, 10.0))
                else -> emptyList()
            }
            val grupo = x["grupo"]!!.jsonPrimitive.int
            val d = DatosSugerencia(ej, "slot", linea, "hoy", sesiones, 79.0, 2.5)
            val r = Sugerencias.sugerir(d, grupo, p.grupos[grupo], hoy)
            val obtenido = r?.let { buildJsonObject { put("peso", it.peso); put("reps", it.reps); put("motivo", it.motivo) } } ?: JsonNull
            Vectores.igual(x["r"], obtenido, x.toString())
        }
    }

    /** La misma regla fija con que `scripts/vectores.test.ts` registra cada serie. */
    private fun registrar(s: Sesion, k: Int, idx: Int, p: Sesiones.Paso, corporal: Boolean): Sesion {
        val x = Sesiones.serie(s, p)
        val nueva = if (k == 3 && idx % 5 == 4) x.copy(saltada = true)
        else {
            val o = x.objetivo
            val peso = o.peso ?: if (corporal) 0.0 else 40.0
            val reps = o.reps?.let { (if (k % 2 == 0) it.max else it.min).toInt() } ?: if (o.tiempo != null) 50 else 12
            val rpe = o.rpe?.let { minOf(10.0, it.max + if (idx % 3 == 0) 0.5 else 0.0) } ?: if (x.tipo != null) null else 8.0
            x.copy(hecho = SerieHecha(peso, reps, rpe, s.inicio + (idx + 1) * 60_000L))
        }
        val items = s.items.toMutableList()
        items[p.item] = items[p.item].copy(series = items[p.item].series.toMutableList().also { it[p.serie] = nueva })
        return s.copy(items = items)
    }

    @Test
    fun sesionesSimuladas() {
        val respaldo = Respaldo.leer(Vectores.texto("respaldo.json"))
        val ejercicios = respaldo.ejercicios.associateBy { it.id }
        val programa = respaldo.programas.first { it.activo }
        val v = Vectores.leer("sesiones.json").o
        val ajustes = json.decodeFromJsonElement<Ajustes>(v["ajustes"]!!)
        assertEquals(Ajustes(), ajustes, "los ajustes iniciales tienen que ser los de la PWA")

        val base = 1_793_624_400_000L // 2026-11-02T13:00:00Z, el BASE del script
        val sesiones = mutableListOf<Sesion>()
        for ((k, paso) in v["pasos"]!!.jsonArray.withIndex()) {
            val plantilla = Sesiones.siguientePlantilla(programa, sesiones)!!
            assertEquals(paso.o["plantillaId"].str(), plantilla.id, "sesión $k: la rotación")
            val pl = if (k % 2 == 0) Sesiones.sinOpcionales(plantilla) else plantilla
            var s = Sesiones.armarSesion(programa, pl, ejercicios, sesiones, ajustes, k == 4, "s$k", base + k * 2 * 86_400_000L)
            Vectores.igual(paso.o["armada"], json.encodeToJsonElement(s.items), "sesión $k armada")
            val ord = Sesiones.orden(s)
            Vectores.igual(paso.o["orden"], json.encodeToJsonElement(ord.map { buildJsonObject { put("item", it.item); put("serie", it.serie) } }), "sesión $k orden")
            ord.forEachIndexed { idx, p ->
                val ej = ejercicios[s.items[p.item].ejercicioId]!!
                s = registrar(s, k, idx, p, ej.corporal)
                if (Sesiones.serie(s, p).hecho != null) s = Sesiones.recalcular(s, p.item, ej, sesiones, ajustes)
            }
            Vectores.igual(paso.o["final"], json.encodeToJsonElement(s.items), "sesión $k registrada")
            sesiones += s.copy(fin = s.inicio + 3_600_000L)
        }
    }

    @Test
    fun respaldoIdaYVuelta() {
        val original = Vectores.leer("respaldo.json")
        val vuelta = json.parseToJsonElement(Respaldo.leer(Vectores.texto("respaldo.json")).escribir())
        val sinFecha = { e: JsonElement -> JsonObject(e.jsonObject - "exportado") }
        Vectores.igual(sinFecha(original), sinFecha(vuelta), "el respaldo cambió al pasar por la app")
    }
}
