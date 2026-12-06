package com.savila.controlaceite.util

import android.content.Context
import android.net.Uri
import com.savila.controlaceite.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * RF18: exporta e importa el archivo de base de datos SQLite completo,
 * para conservar la información al cambiar de dispositivo.
 *
 * Nota de diseño: tras importar, se le pide al usuario reiniciar la app
 * en vez de intentar reabrir la conexión Room en caliente — así se evita
 * dejar el AppContainer con referencias a una conexión de base de datos
 * obsoleta.
 */
object RespaldoHelper {

    private const val NOMBRE_BD = "control_aceite_db"

    suspend fun exportar(context: Context, destino: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Fuerza a volcar el WAL a la base principal antes de copiar (evita datos incompletos)
            val db = AppDatabase.getInstance(context)
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()

            val archivoOrigen = context.getDatabasePath(NOMBRE_BD)
            context.contentResolver.openOutputStream(destino)?.use { salida ->
                archivoOrigen.inputStream().use { entrada -> entrada.copyTo(salida) }
            } ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir el destino"))

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importar(context: Context, origen: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val archivoDestino = context.getDatabasePath(NOMBRE_BD)
            // Limpia también los archivos auxiliares de WAL para no mezclar datos viejos
            File(archivoDestino.path + "-wal").delete()
            File(archivoDestino.path + "-shm").delete()

            context.contentResolver.openInputStream(origen)?.use { entrada ->
                archivoDestino.outputStream().use { salida -> entrada.copyTo(salida) }
            } ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir el archivo seleccionado"))

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
