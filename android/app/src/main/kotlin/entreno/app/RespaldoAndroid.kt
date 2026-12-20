package entreno.app

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.content.edit
import entreno.datos.Carpeta
import entreno.datos.EstadoRespaldo
import entreno.datos.RespaldoAuto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

/**
 * El respaldo automático en el teléfono. La carpeta y el resultado van en las preferencias y no en la
 * base: son de este aparato, no viajan en el respaldo y sobreviven a una importación.
 */
class RespaldoAndroid(private val app: EntrenoApp) {
    private val prefs = app.getSharedPreferences("respaldo", Context.MODE_PRIVATE)
    private val turno = Mutex()
    val estado = MutableStateFlow(leer())

    private fun arbol(): Uri? = prefs.getString(ARBOL, null)?.let(Uri::parse)

    private fun leer() = EstadoRespaldo(
        carpeta = arbol()?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':') },
        ultimo = prefs.getLong(ULTIMO, 0).takeIf { it > 0 },
        error = prefs.getString(ERROR, null),
    )

    /** La carpeta recién elegida: se guarda el permiso y se respalda en el momento, para ver que anda. */
    suspend fun elegir(uri: Uri) {
        val permisos = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        app.contentResolver.takePersistableUriPermission(uri, permisos)
        arbol()?.takeIf { it != uri }?.let { runCatching { app.contentResolver.releasePersistableUriPermission(it, permisos) } }
        prefs.edit { putString(ARBOL, uri.toString()).remove(ULTIMO).remove(ERROR) }
        guardar()
    }

    /** No tira: un respaldo que falla no puede impedir cerrar la sesión. El error queda a la vista. */
    suspend fun guardar() = turno.withLock {
        val uri = arbol() ?: return@withLock
        withContext(Dispatchers.IO) {
            val t = System.currentTimeMillis()
            try {
                RespaldoAuto.escribir(app.datos, CarpetaSaf(app.contentResolver, uri), t, TimeZone.currentSystemDefault())
                prefs.edit { putLong(ULTIMO, t).remove(ERROR) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                prefs.edit { putString(ERROR, e.message ?: e.javaClass.simpleName) }
            }
        }
        estado.value = leer()
    }

    private companion object {
        const val ARBOL = "arbol"
        const val ULTIMO = "ultimo"
        const val ERROR = "error"
    }
}

/** Una carpeta elegida con el selector del sistema. */
private class CarpetaSaf(private val cr: ContentResolver, private val arbol: Uri) : Carpeta {
    private val id = DocumentsContract.getTreeDocumentId(arbol)

    private fun hijos(): Map<String, Uri> {
        val consulta = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, id)
        val columnas = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME)
        val cursor = cr.query(consulta, columnas, null, null, null) ?: error("no se puede leer la carpeta")
        return cursor.use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(1), DocumentsContract.buildDocumentUriUsingTree(arbol, c.getString(0))) }
        }
    }

    override fun nombres() = hijos().keys.toList()

    override fun escribir(nombre: String, contenido: String) {
        val raiz = DocumentsContract.buildDocumentUriUsingTree(arbol, id)
        val uri = DocumentsContract.createDocument(cr, raiz, "application/json", nombre) ?: error("no se pudo crear el archivo")
        try {
            val salida = cr.openOutputStream(uri, "wt") ?: error("no se pudo abrir el archivo")
            salida.use { it.write(contenido.toByteArray()) }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(cr, uri) }
            throw e
        }
    }

    override fun borrar(nombre: String) {
        hijos()[nombre]?.let { DocumentsContract.deleteDocument(cr, it) }
    }
}
