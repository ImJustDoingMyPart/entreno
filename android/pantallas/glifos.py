"""Genera los íconos de la app desde Lucide (ISC), la versión que usa la maqueta.

- `pantallas/.../ui/tema/Iconos.kt`: cada ícono como `ImageVector` (trazo de 2, puntas redondeadas).
- `app/src/main/res/drawable/icono.xml` y `lanzador_frente.xml`: la mancuerna, para la barra de estado, la notificación y el lanzador.

La lista sale de los íconos que la maqueta usa en Entreno y su barra (`Entreno.svelte`, `Telefono.svelte`),
más los que la app necesita y la maqueta no dibuja (deshacer, cerrar, subir, bajar).
Se corre a mano al agregar uno: python3 pantallas/glifos.py
"""
import json, pathlib, re

LUCIDE = pathlib.Path.home() / "Proyectos/rediseno-maqueta/maqueta/node_modules/@lucide/svelte/dist/icons"
AQUI = pathlib.Path(__file__).parent
ICONOS = {
    # nombre en Kotlin: nombre en Lucide
    "Atras": "arrow-left", "Hecho": "check", "Mas": "plus", "Menos": "minus", "Siguiente": "chevron-right",
    "Pendiente": "circle", "Resuelta": "circle-check", "Actual": "circle-dot", "Opciones": "ellipsis",
    "Correr": "footprints", "Sueno": "moon-star", "Empezar": "play", "Saltar": "skip-forward",
    "Descanso": "timer", "Sube": "trending-up", "Hoy": "calendar", "Progreso": "chart-line",
    "Programa": "dumbbell", "Ajustes": "settings",
    "Deshacer": "undo-2", "Cerrar": "x", "Importar": "download", "Exportar": "upload",
}

def nodos(nombre):
    t = (LUCIDE / f"{nombre}.svelte").read_text()
    return json.loads(re.search(r"__iconData = (\{.*?\});\n", t).group(1))["node"]

def a_trazo(tipo, a):
    """Cada elemento de SVG como un trazo `d`."""
    f = lambda k, d=0: float(a.get(k, d))
    if tipo == "path": return a["d"]
    if tipo == "line": return f"M{f('x1')} {f('y1')}L{f('x2')} {f('y2')}"
    if tipo in ("polyline", "polygon"):
        p = re.split(r"[\s,]+", a["points"].strip())
        d = "M" + " L".join(f"{p[i]} {p[i+1]}" for i in range(0, len(p), 2))
        return d + ("Z" if tipo == "polygon" else "")
    if tipo == "circle":
        cx, cy, r = f("cx"), f("cy"), f("r")
        return f"M{cx - r} {cy}a{r} {r} 0 1 0 {2*r} 0a{r} {r} 0 1 0 {-2*r} 0"
    if tipo == "rect":
        x, y, w, h, rx = f("x"), f("y"), f("width"), f("height"), f("rx", a.get("ry", 0))
        if not rx: return f"M{x} {y}h{w}v{h}h{-w}Z"
        return (f"M{x+rx} {y}h{w-2*rx}a{rx} {rx} 0 0 1 {rx} {rx}v{h-2*rx}a{rx} {rx} 0 0 1 {-rx} {rx}"
                f"h{-(w-2*rx)}a{rx} {rx} 0 0 1 {-rx} {-rx}v{-(h-2*rx)}a{rx} {rx} 0 0 1 {rx} {-rx}Z")
    raise ValueError(tipo)

trazos = {k: [a_trazo(t, a) for t, a in nodos(v)] for k, v in ICONOS.items()}

kt = ['''package entreno.ui.tema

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
object Iconos {''']
for k, v in ICONOS.items():
    args = ", ".join(json.dumps(d) for d in trazos[k])
    kt.append(f'    /** `{v}` */\n    val {k} by lazy {{ lucide("{v}", {args}) }}')
kt.append("}\n")
(AQUI / "src/commonMain/kotlin/entreno/ui/tema/Iconos.kt").write_text("\n".join(kt))

# La mancuerna para la barra de estado: blanco sobre transparente, como pide Android.
paths = "\n".join(
    f'    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="2" android:strokeLineCap="round" '
    f'android:strokeLineJoin="round" android:pathData="{d}" />' for d in trazos["Programa"])
(AQUI.parent / "app/src/main/res/drawable/icono.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por pantallas/glifos.py: `dumbbell` de Lucide (ISC). -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
{paths}
</vector>
''')
print(len(ICONOS), "íconos")

# La misma mancuerna en el ícono del lanzador, escalada a la zona segura de 66 dp de un adaptativo de 108.
(AQUI.parent / "app/src/main/res/drawable/lanzador_frente.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por pantallas/glifos.py: la mancuerna de icono.xml en la zona segura de un ícono adaptativo. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="24" android:translateY="24" android:scaleX="2.5" android:scaleY="2.5">
{paths}
    </group>
</vector>
''')
