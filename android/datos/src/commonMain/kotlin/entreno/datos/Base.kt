package entreno.datos

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Las siete tablas de Dexie. Cada fila guarda el objeto entero en `datos` (el JSON del respaldo) y repite
 * aparte las columnas por las que se busca, con los índices de Dexie (`inicio`, `fin`, `plantillaId`,
 * `fecha`). Así una sesión se lee y se escribe entera, como la usa toda la app, y el respaldo sale sin
 * traducción. Principio 4: solo hechos, nada derivado.
 */
@Entity(tableName = "ejercicios", indices = [Index("nombre"), Index("padreId")])
data class FilaEjercicio(@PrimaryKey val id: String, val nombre: String, val padreId: String?, val datos: String)

@Entity(tableName = "programas", indices = [Index("activo")])
data class FilaPrograma(@PrimaryKey val id: String, val activo: Boolean, val datos: String)

@Entity(tableName = "sesiones", indices = [Index("inicio"), Index("fin"), Index("plantillaId")])
data class FilaSesion(@PrimaryKey val id: String, val inicio: Long, val fin: Long?, val plantillaId: String, val datos: String)

@Entity(tableName = "estres")
data class FilaEstres(@PrimaryKey val fecha: String, val datos: String)

@Entity(tableName = "carreras", indices = [Index("fecha")])
data class FilaCarrera(@PrimaryKey val id: String, val fecha: String, val datos: String)

@Entity(tableName = "chequeos")
data class FilaChequeo(@PrimaryKey val fecha: String, val datos: String)

/** `valor` es JSON: lo que en Dexie es `unknown`. */
@Entity(tableName = "ajustes")
data class FilaAjuste(@PrimaryKey val clave: String, val valor: String)

/** Las lecturas completas van en el orden de la clave primaria, como `toArray()` de Dexie: el respaldo sale igual. */
@Dao
interface Tablas {
    @Query("SELECT * FROM ejercicios ORDER BY nombre") fun ejercicios(): Flow<List<FilaEjercicio>>
    @Query("SELECT * FROM programas") fun programas(): Flow<List<FilaPrograma>>
    @Query("SELECT * FROM sesiones ORDER BY inicio DESC") fun sesiones(): Flow<List<FilaSesion>>
    @Query("SELECT * FROM estres ORDER BY fecha DESC") fun estres(): Flow<List<FilaEstres>>
    @Query("SELECT * FROM carreras ORDER BY fecha DESC") fun carreras(): Flow<List<FilaCarrera>>
    @Query("SELECT * FROM chequeos ORDER BY fecha DESC") fun chequeos(): Flow<List<FilaChequeo>>
    @Query("SELECT * FROM ajustes") fun ajustes(): Flow<List<FilaAjuste>>

    @Query("SELECT * FROM ejercicios ORDER BY id") suspend fun todosEjercicios(): List<FilaEjercicio>
    @Query("SELECT * FROM programas ORDER BY id") suspend fun todosProgramas(): List<FilaPrograma>
    @Query("SELECT * FROM sesiones ORDER BY id") suspend fun todasSesiones(): List<FilaSesion>
    @Query("SELECT * FROM estres ORDER BY fecha") suspend fun todoEstres(): List<FilaEstres>
    @Query("SELECT * FROM carreras ORDER BY id") suspend fun todasCarreras(): List<FilaCarrera>
    @Query("SELECT * FROM chequeos ORDER BY fecha") suspend fun todosChequeos(): List<FilaChequeo>
    @Query("SELECT * FROM ajustes ORDER BY clave") suspend fun todosAjustes(): List<FilaAjuste>
    @Query("SELECT * FROM ajustes WHERE clave = :clave") suspend fun ajuste(clave: String): FilaAjuste?
    @Query("SELECT * FROM sesiones WHERE fin IS NULL ORDER BY inicio DESC LIMIT 1") suspend fun sesionAbierta(): FilaSesion?

    @Upsert suspend fun poner(f: FilaSesion)
    @Upsert suspend fun poner(f: FilaAjuste)
    @Upsert suspend fun poner(f: FilaEstres)
    @Upsert suspend fun poner(f: FilaCarrera)
    @Upsert suspend fun poner(f: FilaChequeo)
    @Query("DELETE FROM estres WHERE fecha = :fecha") suspend fun borrarEstres(fecha: String)
    @Query("DELETE FROM carreras WHERE id = :id") suspend fun borrarCarrera(id: String)
    @Query("DELETE FROM sesiones WHERE id = :id") suspend fun borrarSesion(id: String)
    @Query("DELETE FROM programas WHERE id = :id") suspend fun borrarPrograma(id: String)
    @Query("DELETE FROM ajustes WHERE clave = :clave") suspend fun borrarAjuste(clave: String)

    @Upsert suspend fun ponerEjercicios(f: List<FilaEjercicio>)
    @Upsert suspend fun ponerProgramas(f: List<FilaPrograma>)
    @Upsert suspend fun ponerSesiones(f: List<FilaSesion>)
    @Upsert suspend fun ponerEstres(f: List<FilaEstres>)
    @Upsert suspend fun ponerCarreras(f: List<FilaCarrera>)
    @Upsert suspend fun ponerChequeos(f: List<FilaChequeo>)
    @Upsert suspend fun ponerAjustes(f: List<FilaAjuste>)

    @Query("DELETE FROM ejercicios") suspend fun vaciarEjercicios()
    @Query("DELETE FROM programas") suspend fun vaciarProgramas()
    @Query("DELETE FROM sesiones") suspend fun vaciarSesiones()
    @Query("DELETE FROM estres") suspend fun vaciarEstres()
    @Query("DELETE FROM carreras") suspend fun vaciarCarreras()
    @Query("DELETE FROM chequeos") suspend fun vaciarChequeos()
    @Query("DELETE FROM ajustes") suspend fun vaciarAjustes()
}

@Database(
    entities = [FilaEjercicio::class, FilaPrograma::class, FilaSesion::class, FilaEstres::class, FilaCarrera::class, FilaChequeo::class, FilaAjuste::class],
    version = 1,
    exportSchema = true,
)
@ConstructedBy(ConstructorBase::class)
abstract class BaseRoom : RoomDatabase() {
    abstract fun tablas(): Tablas
}

@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object ConstructorBase : RoomDatabaseConstructor<BaseRoom> {
    override fun initialize(): BaseRoom
}
