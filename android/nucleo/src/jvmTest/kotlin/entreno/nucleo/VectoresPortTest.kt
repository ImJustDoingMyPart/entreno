package entreno.nucleo

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals

/** Los vectores de lo portado en la etapa 3: historial, chequeo, running, variantes y textos. */
class VectoresPortTest {
    private val zona = TimeZone.of("America/Argentina/Buenos_Aires")

    private val JsonElement.o get() = jsonObject
    private val JsonElement.a get() = jsonArray
    private fun JsonObject.en(k: String): JsonElement = getValue(k)
    private fun JsonObject.str(k: String) = en(k).jsonPrimitive.content
    private fun JsonObject.long(k: String) = en(k).jsonPrimitive.long
    private inline fun <reified T> de(e: JsonElement): T = json.decodeFromJsonElement(e)
    private inline fun <reified T> igual(esperado: JsonElement?, obtenido: T, contexto: String = "") =
        Vectores.igual(esperado, json.encodeToJsonElement(obtenido), contexto)

    @Test
    fun formatoDeFechasRitmoYSigno() {
        val v = Vectores.leer("formato2.json").o
        for (c in v.en("fecha").a) assertEquals(c.o.str("r"), Formato.fecha(LocalDate.parse(c.o.str("f"))))
        for (c in v.en("aSegundos").a) igual(c.o["r"], Formato.aSegundos(c.o.str("s")), c.toString())
        for (c in v.en("ritmo").a) assertEquals(c.o.str("r"), Formato.ritmo(c.o.en("m").jsonPrimitive.double, c.o.en("s").jsonPrimitive.double), c.toString())
        for (c in v.en("signo").a) assertEquals(c.o.str("r"), Formato.signo((c.o.en("n") as JsonPrimitive).doubleOrNull), c.toString())
    }

    @Test
    fun calculos() {
        val v = Vectores.leer("calculos.json").o
        val ejercicios = de<List<Ejercicio>>(v.en("ejercicios")).associateBy { it.id }
        for (c in v.en("semanas").a) assertEquals(c.o.str("r"), Calculos.semanaDe(c.o.long("t"), zona), c.toString())
        for (h in v.en("historias").a) {
            val sesiones = de<List<Sesion>>(h.o.en("sesiones"))
            for (x in h.o.en("porEjercicio").a) {
                val ej = ejercicios.getValue(x.o.str("id"))
                val puntos = Calculos.serieE1rm(ej, sesiones, 79.0)
                val esperados = x.o.en("puntos").a
                assertEquals(esperados.size, puntos.size, ej.nombre)
                puntos.zip(esperados).forEach { (p, e) ->
                    assertEquals(e.o.long("fecha"), p.fecha)
                    Vectores.igual(e.o["e1rm"], JsonPrimitive(p.e1rm), ej.nombre)
                }
                igual(x.o["desvios"], Calculos.desvios(ej, sesiones, 79.0), ej.nombre)
                igual(x.o["senales"], Calculos.senalesFatiga(ej, sesiones, 79.0), ej.nombre)
            }
            for (s in h.o.en("volumen").a) igual(s.o["r"], Calculos.volumenSemanal(sesiones, ejercicios, s.o.str("semana"), zona), s.o.str("semana"))
        }
    }

    @Test
    fun combinaciones() {
        val v = Vectores.leer("combinaciones.json").o
        val ej = de<Ejercicio>(v.en("ejercicio"))
        val todos = mapOf(ej.id to ej)
        for (c in v.en("casos").a) {
            val linea = c.o.str("linea")
            val r = Notacion.interpretar(linea)
            val esperado = c.o.en("resultado").o
            assertEquals(esperado.en("ok").jsonPrimitive.boolean, r is Resultado.Ok, linea)
            if (r is Resultado.Ok) {
                igual(esperado["valor"], r.valor, linea)
                igual(c.o["describir"], r.valor.grupos.map(Notacion::describir), linea)
            } else assertEquals(esperado.str("error"), (r as Resultado.Error).error, linea)
            assertEquals(c.o.en("resaltado").a.map { it.o.str("tipo") to it.o.str("texto") }, Resaltar.resaltar(linea).map { it.tipo.texto to it.texto }, linea)
            val plantilla = Plantilla("d1", "D", listOf(Slot("s1", ej.id, linea, false)))
            val programa = Programa("p", "P", true, listOf(plantilla))
            igual(c.o["nuevas"], Sesiones.combinacionesNuevas(plantilla, todos), linea)
            val sesion = Sesiones.armarSesion(programa, plantilla, todos, emptyList(), Ajustes(), false, "x", 0)
            igual(c.o["items"], sesion.items, linea)
        }
    }

    @Test
    fun chequeo() {
        val v = Vectores.leer("chequeo.json").o
        val sesiones = de<List<Sesion>>(v.en("sesiones"))
        val carreras = de<List<Carrera>>(v.en("carreras"))
        for (c in v.en("casos").a) {
            val chequeos = de<List<Chequeo>>(c.o.en("chequeos"))
            val hoy = c.o.long("hoy")
            val donde = "${c.o["chequeos"]} $hoy"
            igual(c.o["ayer"], Chequeos.actividadDeAyer(sesiones, carreras, hoy, zona), donde)
            assertEquals(c.o.en("toca").jsonPrimitive.boolean, Chequeos.toca(chequeos, sesiones, carreras, hoy, zona), donde)
            igual(c.o["dia"], Chequeos.avisos(chequeos, hoy, zona), donde)
        }
    }

    @Test
    fun planDeCarrera() {
        Vectores.leer("plancarrera.json").a.forEachIndexed { i, h ->
            val carreras = de<List<Carrera>>(h.o.en("carreras"))
            val saltos = de<List<SaltoCarrera>>(h.o.en("saltos"))
            igual(h.o["cola"], PlanCarrera.cola(carreras, saltos, zona), "historia $i")
            for (d in h.o.en("hoys").a) {
                val hoy = d.o.long("hoy")
                for (e in d.o.en("estados").a) {
                    val o = e.o.en("opciones").o
                    fun si(k: String) = o.en(k).jsonPrimitive.boolean
                    val opciones = PlanCarrera.Opciones(si("sinExigentePorGuardia"), si("sinExigentePorAgujetas"), si("noSeEntrena"))
                    igual(e.o["r"], PlanCarrera.estadoRotacion(carreras, saltos, opciones, hoy, zona), "historia $i, hoy $hoy, $opciones")
                }
                for (p in d.o.en("propuestas").a) {
                    val guardia = p.o.en("guardia").jsonPrimitive.boolean
                    igual(p.o["r"], PlanCarrera.propuestas(carreras, guardia, hoy, zona), "historia $i, hoy $hoy, guardia $guardia")
                }
            }
        }
    }

    @Test
    fun variantes() {
        val v = Vectores.leer("variantes.json").o
        val todos = de<List<Ejercicio>>(v.en("todos"))
        val raiz = todos.first()
        for (c in v.en("combos").a) {
            val vs = de<List<String>>(c.o.en("vs"))
            igual(c.o["resuelve"], Variantes.resolver(raiz, vs, todos)?.id, vs.toString())
            assertEquals(c.o.str("nombre"), Variantes.nombrar(raiz, vs), vs.toString())
            igual(c.o["derivada"], Variantes.derivar(raiz, vs, "nueva"), vs.toString())
            assertEquals(c.o.en("mismas").jsonPrimitive.boolean, Variantes.mismas(vs, raiz.variantes), vs.toString())
        }
        for (c in v.en("alternadas").a) igual(c.o["r"], Variantes.alternar(de(c.o.en("vs")), c.o.str("c"), c.o.str("valor")), c.toString())
        igual(v["casillas"], Variantes.casillas(todos))
    }

    @Test
    fun resaltado() {
        for (c in Vectores.leer("resaltar.json").a) {
            val linea = c.o.str("linea")
            val tramos = Resaltar.resaltar(linea).map { it.tipo.texto to it.texto }
            assertEquals(c.o.en("tramos").a.map { it.o.str("tipo") to it.o.str("texto") }, tramos, linea)
        }
    }

    @Test
    fun textos() {
        val v = Vectores.leer("texto.json").o
        val ejercicios = de<List<Ejercicio>>(v.en("ejercicios")).associateBy { it.id }
        val sesiones = de<List<Sesion>>(v.en("sesiones"))
        for (c in v.en("markdown").a) {
            val datos = ParaIA.Datos(
                sesiones = sesiones,
                ejercicios = ejercicios,
                carreras = de(v.en("carreras")),
                estres = de(v.en("estres")),
                chequeos = de(v.en("chequeos")),
                programa = if (c.o.en("conPrograma").jsonPrimitive.boolean) de<Programa>(v.en("programa")) else null,
                pesoCorporal = 79.0,
                desde = (c.o.en("desde") as JsonPrimitive).takeIf { it.isString }?.content,
                hoy = LocalDate.parse(v.str("hoy")),
                zona = zona,
            )
            mismoTexto(c.o.str("r"), ParaIA.exportarMarkdown(datos))
        }
        mismoTexto(v.str("plano"), TextoPlano.exportar(sesiones, ejercicios, zona))
    }

    /** Falla mostrando la primera línea distinta, no los dos textos enteros. */
    private fun mismoTexto(esperado: String, obtenido: String) {
        val e = esperado.split('\n')
        val o = obtenido.split('\n')
        for (i in 0 until maxOf(e.size, o.size)) assertEquals(e.getOrNull(i), o.getOrNull(i), "línea ${i + 1}")
    }
}
