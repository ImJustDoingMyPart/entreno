package entreno.nucleo

/**
 * El texto que se copia para que cualquier IA arme una rutina en el formato de [RutinaIA]. Ofrece lo que
 * permite el nivel elegido en Opciones del programa, para que a quien recién empieza no le lleguen porcentajes.
 */
object PedidoIA {
    fun notacion(o: OpcionesPrograma): List<Pair<String, String>> = buildList {
        add("3x8@8" to "tres series de ocho a RPE 8")
        add("3x10" to "tres series de diez, sin esfuerzo pedido")
        add("1x3@8, 3x5@7" to "grupos separados por coma: un triple y después tres series de cinco")
        add("3x8@8 # bajar lento" to "lo que sigue a # es una nota para quien entrena")
        if (o.rangos) {
            add("3x8-12@8" to "rango de repeticiones")
            add("3x6@7-8" to "rango de RPE")
        }
        if (o.kilos) add("5x5 60kg" to "peso fijo en kilos (en ejercicios con el cuerpo, es el lastre)")
        if (o.variantes || o.mixtas) add("3x5@8 pausa" to "variante al final del grupo: cinturón, pausa, pines, bloques, tempo 3-1-0, barra alta, barra baja, agarre cerrado")
        if (o.porcentajes) {
            add("2x8 70%" to "70 % del máximo estimado de ese día, que sale de la primera serie pesada")
            add("5x3 80% ref" to "80 % del máximo de referencia que la persona anotó en el ejercicio")
            add("1x3@8, 3x5 -10%" to "10 % menos que la primera serie")
        }
        if (o.fallo) {
            add("3x8+@8" to "ocho como mínimo")
            add("1xamrap@9" to "todas las repeticiones que salgan")
            add("10min amrap" to "todas las que salgan en diez minutos")
            add("4x40s@8" to "segundos sosteniendo la posición")
        }
        if (o.tecnicas) {
            add("1x12@9 +myo 4x4" to "myo-reps: cuatro miniseries de cuatro")
            add("2x10@9 +drop 2x20%" to "dropset: dos bajadas del 20 %")
            add("3x6@8 +cluster 20s" to "pausas de 20 segundos dentro de la serie")
            add("1x5@8 +fatiga 5%" to "series con 5 % menos hasta que la fuerza caiga 5 %")
        }
    }

    fun correccion(problemas: List<String>) =
        "La app no pudo leer la rutina:\n\n${problemas.joinToString("\n") { "- $it" }}\n\nCorregilo y devolveme el JSON completo."

    val EJEMPLO = """
{
  "formato": "entreno-rutina",
  "nombre": "Fuerza, tres días",
  "dias": [
    {
      "nombre": "Día A",
      "ejercicios": [
        { "ejercicio": "Sentadilla", "series": "3x5@7" },
        { "ejercicio": "Press banca", "series": "3x5@7" },
        { "ejercicio": "Remo con mancuerna", "series": "3x10@8", "musculos": ["dorsales", "bíceps ½"] },
        { "ejercicio": "Curl con barra", "series": "3x12@8", "superserie": true, "opcional": true }
      ]
    }
  ]
}
""".trim()

    fun texto(guardados: Map<String, Ejercicio>, o: OpcionesPrograma, registro: String?): String = buildString {
        appendLine("# Armame una rutina para la app Entreno")
        appendLine()
        appendLine("Sos mi entrenador. Antes de escribir la rutina, preguntame lo que te falte: objetivo, cuántos días por semana, cuánto dura cada sesión, qué equipo tengo, experiencia y lesiones o molestias. Cuando la acordemos, contestá con un solo bloque de código JSON con el formato de abajo, que voy a pegar en la app.")
        appendLine()
        appendLine("## Formato")
        appendLine()
        appendLine("```json")
        appendLine(EJEMPLO)
        appendLine("```")
        appendLine()
        appendLine("- Los días se hacen en rotación. Para atarlos a días de la semana, agregá a cada día \"dias_fijos\": [1, 4] (1 es lunes).")
        appendLine("- \"superserie\": true alterna el ejercicio con el anterior. \"opcional\": true deja saltearlo.")
        appendLine("- Para un bloque de varias semanas, poné \"semanas\": 4 en la rutina y, en cada ejercicio, reemplazá \"series\" por \"semanas\": una lista con una línea por semana. Una línea vacía \"\" es que esa semana no se hace.")
        appendLine("- En un ejercicio que no esté en la lista de abajo, sumá \"musculos\" (de: ${Catalogo.MUSCULOS.joinToString(", ")}; con \" ½\" el que ayuda) y, si hace falta, \"nivel\" (basico, secundario o accesorio), \"tipo\" (yoga, estiramiento, jiujitsu u otro; sin tipo es fuerza), \"anota\" (peso, cuerpo, segundos o repeticiones) e \"indicaciones\".")
        appendLine("- No uses otras claves.")
        appendLine()
        appendLine("## Cómo se escriben las series")
        appendLine()
        appendLine("RPE es el esfuerzo de 1 a 10: 10 es no poder hacer ni una repetición más con buena técnica, 8 es haber podido hacer dos más. Usá solo estas formas:")
        appendLine()
        for ((linea, que) in notacion(o)) appendLine("- `$linea`: $que")
        appendLine()
        appendLine("El tiempo va siempre en segundos: tres minutos es `180s`, no `3min`.")
        appendLine()
        appendLine("Si no escribís un peso, la app lo sugiere según lo que se entrenó antes y el RPE pedido. Es lo preferible cuando no sabés cuánto levanto.")
        appendLine()
        appendLine("## Ejercicios que la app ya conoce")
        appendLine()
        appendLine("Usá estos nombres tal cual. Las variantes van en la línea de series, no en el nombre.")
        appendLine()
        Catalogo.elegibles(guardados).filter { !Variantes.soloCasillas(it.ejercicio) }.groupBy { it.grupo }
            .forEach { (grupo, l) -> appendLine("- $grupo: ${l.joinToString("; ") { it.ejercicio.nombre }}") }
        if (registro != null) {
            appendLine()
            appendLine("## Lo que vengo entrenando")
            appendLine()
            appendLine(registro.trim())
        }
    }
}
