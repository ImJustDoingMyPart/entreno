"""Genera los íconos de la app desde Lucide (ISC), la versión que usa la maqueta.

- `pantallas/.../ui/tema/Iconos.kt`: cada ícono como `ImageVector` (trazo de 2, puntas redondeadas).
- `app/src/main/res/drawable/icono.xml` y `lanzador_frente.xml`: la marca (la cuenta de cinco), para la barra de estado, la notificación y el lanzador.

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
# La marca propia (la cuenta de cinco), no sale de Lucide.
(AQUI.parent / "app/src/main/res/drawable/icono.xml").write_text('''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por pantallas/glifos.py: la marca de Entreno, la cuenta de cinco. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="240" android:viewportHeight="240">
    <group android:translateX="-8" android:translateY="-8">
        <path android:fillColor="#FFFFFFFF" android:pathData="M50 58A14 14 0 0 1 78 58V124.52L50 138.96ZM50 197.46L78 183.02V198A14 14 0 0 1 50 198ZM93 58A14 14 0 0 1 121 58V102.36L93 116.79ZM93 175.29L121 160.86V198A14 14 0 0 1 93 198ZM135 58A14 14 0 0 1 163 58V80.71L135 95.14ZM135 153.64L163 139.21V198A14 14 0 0 1 135 198ZM178 58A14 14 0 0 1 206 58V58.54L178 72.98ZM178 131.48L206 117.04V198A14 14 0 0 1 178 198Z" />
        <path android:strokeColor="#FFFFFFFF" android:strokeWidth="28" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M31 178L225 78" />
    </group>
</vector>
''')
(AQUI.parent / "app/src/main/res/drawable/lanzador_frente.xml").write_text('''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado por pantallas/glifos.py: la marca en la zona segura de un ícono adaptativo. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="25.84" android:translateY="25.84" android:scaleX="0.22" android:scaleY="0.22">
        <path android:fillColor="#FFFFFFFF" android:pathData="M50 58A14 14 0 0 1 78 58V124.52L50 138.96ZM50 197.46L78 183.02V198A14 14 0 0 1 50 198ZM93 58A14 14 0 0 1 121 58V102.36L93 116.79ZM93 175.29L121 160.86V198A14 14 0 0 1 93 198ZM135 58A14 14 0 0 1 163 58V80.71L135 95.14ZM135 153.64L163 139.21V198A14 14 0 0 1 135 198ZM178 58A14 14 0 0 1 206 58V58.54L178 72.98ZM178 131.48L206 117.04V198A14 14 0 0 1 178 198Z" />
        <path android:strokeColor="#FFFFFFFF" android:strokeWidth="28" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="M31 178L225 78" />
    </group>
</vector>
''')
