package entreno.ui.tema

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// Generado por pantallas/glifos.py desde Lucide (ISC): no se edita a mano.

private fun lucide(nombre: String, vararg trazos: String): ImageVector {
    val b = ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f)
    for (d in trazos) b.addPath(
        addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
    return b.build()
}

/** Los glifos de la app: monocromos, se tiñen con el color del texto (`Icono` en `ui/piezas`). */
object Iconos {
    /** `arrow-left` */
    val Atras by lazy { lucide("arrow-left", "m12 19-7-7 7-7", "M19 12H5") }
    /** `check` */
    val Hecho by lazy { lucide("check", "M20 6 9 17l-5-5") }
    /** `plus` */
    val Mas by lazy { lucide("plus", "M5 12h14", "M12 5v14") }
    /** `minus` */
    val Menos by lazy { lucide("minus", "M5 12h14") }
    /** `chevron-right` */
    val Siguiente by lazy { lucide("chevron-right", "m9 18 6-6-6-6") }
    /** `chevron-down` */
    val Abajo by lazy { lucide("chevron-down", "m6 9 6 6 6-6") }
    /** `equal`: de acá se arrastra una fila */
    val Mover by lazy { lucide("equal", "M5 9h14", "M5 15h14") }
    /** `copy` */
    val Duplicar by lazy { lucide("copy", "M10.0 8.0h10.0a2.0 2.0 0 0 1 2.0 2.0v10.0a2.0 2.0 0 0 1 -2.0 2.0h-10.0a2.0 2.0 0 0 1 -2.0 -2.0v-10.0a2.0 2.0 0 0 1 2.0 -2.0Z", "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2") }
    /** `circle` */
    val Pendiente by lazy { lucide("circle", "M2.0 12.0a10.0 10.0 0 1 0 20.0 0a10.0 10.0 0 1 0 -20.0 0") }
    /** `circle-check` */
    val Resuelta by lazy { lucide("circle-check", "M2.0 12.0a10.0 10.0 0 1 0 20.0 0a10.0 10.0 0 1 0 -20.0 0", "m16 9-5.5 5.5L8 12") }
    /** `circle-dot` */
    val Actual by lazy { lucide("circle-dot", "M11.0 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0", "M2.0 12.0a10.0 10.0 0 1 0 20.0 0a10.0 10.0 0 1 0 -20.0 0") }
    /** `ellipsis` */
    val Opciones by lazy { lucide("ellipsis", "M11.0 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0", "M18.0 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0", "M4.0 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0") }
    /** `footprints` */
    val Correr by lazy { lucide("footprints", "M4 16v-2.38C4 11.5 2.97 10.5 3 8c.03-2.72 1.49-6 4.5-6C9.37 2 10 3.8 10 5.5c0 3.11-2 5.66-2 8.68V16a2 2 0 1 1-4 0", "M20 20v-2.38c0-2.12 1.03-3.12 1-5.62-.03-2.72-1.49-6-4.5-6C14.63 6 14 7.8 14 9.5c0 3.11 2 5.66 2 8.68V20a2 2 0 1 0 4 0", "M16 17h4", "M4 13h4") }
    /** `moon-star` */
    val Sueno by lazy { lucide("moon-star", "M18 5h4", "M20 3v4", "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401") }
    /** `play` */
    val Empezar by lazy { lucide("play", "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z") }
    /** `skip-forward` */
    val Saltar by lazy { lucide("skip-forward", "M21 4v16", "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z") }
    /** `timer` */
    val Descanso by lazy { lucide("timer", "M10.0 2.0L14.0 2.0", "M12.0 14.0L15.0 11.0", "M4.0 14.0a8.0 8.0 0 1 0 16.0 0a8.0 8.0 0 1 0 -16.0 0") }
    /** `trending-up` */
    val Sube by lazy { lucide("trending-up", "M16 7h6v6", "m22 7-8.5 8.5-5-5L2 17") }
    /** `calendar` */
    val Hoy by lazy { lucide("calendar", "M8 2v3", "M16 2v3", "M5.0 3.0h14.0a2.0 2.0 0 0 1 2.0 2.0v14.0a2.0 2.0 0 0 1 -2.0 2.0h-14.0a2.0 2.0 0 0 1 -2.0 -2.0v-14.0a2.0 2.0 0 0 1 2.0 -2.0Z", "M3 9h18") }
    /** `chart-line` */
    val Progreso by lazy { lucide("chart-line", "M3 3v16a2 2 0 0 0 2 2h16", "m19 9-5 5-4-4-3 3") }
    /** `dumbbell` */
    val Programa by lazy { lucide("dumbbell", "M17.596 12.768a2 2 0 1 0 2.829-2.829l-1.768-1.767a2 2 0 0 0 2.828-2.829l-2.828-2.828a2 2 0 0 0-2.829 2.828l-1.767-1.768a2 2 0 1 0-2.829 2.829z", "m2.5 21.5 1.4-1.4", "m20.1 3.9 1.4-1.4", "M5.343 21.485a2 2 0 1 0 2.829-2.828l1.767 1.768a2 2 0 1 0 2.829-2.829l-6.364-6.364a2 2 0 1 0-2.829 2.829l1.768 1.767a2 2 0 0 0-2.828 2.829z", "m9.6 14.4 4.8-4.8") }
    /** `settings` */
    val Ajustes by lazy { lucide("settings", "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915", "M9.0 12.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0") }
    /** `undo-2` */
    val Deshacer by lazy { lucide("undo-2", "M9 14 4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5 5.5 5.5 0 0 1-5.5 5.5H11") }
    /** `x` */
    val Cerrar by lazy { lucide("x", "M18 6 6 18", "m6 6 12 12") }
    /** `download` */
    val Importar by lazy { lucide("download", "M12 15V3", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "m7 10 5 5 5-5") }
    /** `upload` */
    val Exportar by lazy { lucide("upload", "M12 3v12", "m17 8-5-5-5 5", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4") }
}
