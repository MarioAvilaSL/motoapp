package com.savila.motoapp.data.sync

/** Lo que tienen en común las filas que se sincronizan (planes, registros y piezas). */
interface Sincronizable {
    val id: String

    /** Versión que tiene el servidor; 0 = todavía no se ha enviado. */
    val versionServidor: Int

    /** Campos (nombres de la API, separados por coma) cambiados aquí y aún no enviados. */
    val camposPendientes: String

    /** Borrada aquí, pendiente de avisar al servidor. */
    val eliminado: Boolean

    /** Último motivo por el que el servidor rechazó un cambio. */
    val errorSync: String?
}

/** Un registro tal como lo entrega el servidor: sus campos por nombre de la API (números como Long o Double). */
data class RegistroServidor(
    val id: String,
    val version: Int,
    val campos: Map<String, Any?>,
    /** Día de creación en el servidor (`AAAA-MM-DD`). */
    val creadoEl: String?
)

/** Qué hacer en la base local. */
sealed interface AccionSync<out E> {
    data class Guardar<E>(val fila: E) : AccionSync<E>
    data class Quitar(val id: String) : AccionSync<Nothing>
    data object Nada : AccionSync<Nothing>
}

/**
 * Describe cómo se traduce una entidad local a los campos de la API y viceversa.
 * El motor (`MotorSync`) no sabe nada de planes o piezas: solo usa este contrato.
 */
interface EsquemaSync<E : Sincronizable> {
    /** Nombre de la entidad en la API: `plan`, `record` o `part`. */
    val entidad: String

    /** Nombres de campo de la API, en orden fijo. */
    val campos: List<String>

    /** Valor local de cada campo, con el tipo que espera la API (String, Int, Double, Boolean o null). */
    fun valores(fila: E): Map<String, Any?>

    /** Fila con esos valores (sin tocar las columnas de sincronización). `base` es null si no existe localmente. */
    fun construir(id: String, base: E?, valores: Map<String, Any?>, creadoEl: String?): E

    fun conSync(fila: E, version: Int, pendientes: String, eliminado: Boolean, error: String?): E
}

/** Reglas de fusión comunes a todas las entidades. Kotlin puro: se prueba sin Android. */
class MotorSync<E : Sincronizable>(private val esquema: EsquemaSync<E>) {

    val entidad: String get() = esquema.entidad

    fun leerPendientes(csv: String): Set<String> =
        csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Se guarda en el orden fijo del esquema, para que el mismo conjunto dé siempre el mismo texto. */
    fun escribirPendientes(campos: Set<String>): String = esquema.campos.filter { it in campos }.joinToString(",")

    fun todosPendientes(): String = escribirPendientes(esquema.campos.toSet())

    fun camposCambiados(antes: E, despues: E): Set<String> {
        val a = esquema.valores(antes)
        val d = esquema.valores(despues)
        return esquema.campos.filter { a[it] != d[it] }.toSet()
    }

    /** Fila nueva (nunca enviada): lleva todos sus campos pendientes. */
    fun comoNueva(fila: E): E = esquema.conSync(fila, 0, todosPendientes(), eliminado = false, error = null)

    /** Fila editada: se suman los campos cambiados a los que ya estaban pendientes. Null si nada cambió. */
    fun comoEditada(anterior: E, nueva: E): E? {
        val cambiados = camposCambiados(anterior, nueva)
        if (cambiados.isEmpty()) return null
        val pendientes = leerPendientes(anterior.camposPendientes) + cambiados
        return esquema.conSync(nueva, anterior.versionServidor, escribirPendientes(pendientes), anterior.eliminado, null)
    }

    /** Una fila nunca enviada lleva todos sus campos; una ya enviada, solo los pendientes. Un null se envía como null. */
    fun cambiosParaEnviar(fila: E): Map<String, Any?> {
        val enviar = if (fila.versionServidor == 0) esquema.campos.toSet() else leerPendientes(fila.camposPendientes)
        val valores = esquema.valores(fila)
        return esquema.campos.filter { it in enviar }.associateWith { valores[it] }
    }

    /**
     * Resultado de una operación enviada.
     * `enviados` son los valores mandados: un campo que el usuario volvió a cambiar mientras tanto
     * (su valor actual ya no coincide con lo enviado) sigue pendiente y no se pisa.
     */
    fun alResultado(local: E?, enviados: Map<String, Any?>, resultado: ResultadoGenerico): AccionSync<E> {
        if (local == null) return AccionSync.Nada
        return when (resultado) {
            is ResultadoGenerico.Aplicado -> {
                val actuales = esquema.valores(local)
                val conservar = leerPendientes(local.camposPendientes).filter { campo ->
                    campo !in enviados || actuales[campo] != enviados[campo]
                }.toSet()
                AccionSync.Guardar(aplicarServidor(local, resultado.registro, conservar))
            }
            is ResultadoGenerico.Eliminado -> AccionSync.Quitar(local.id)
            is ResultadoGenerico.Rechazado ->
                AccionSync.Guardar(esquema.conSync(local, local.versionServidor, local.camposPendientes, local.eliminado, resultado.mensaje))
        }
    }

    /**
     * Cambio recibido del servidor: el borrado gana; una versión que ya tenemos o más vieja se ignora;
     * una más nueva se toma, salvo los campos con cambios locales pendientes (se enviarán encima).
     */
    fun alCambioRemoto(local: E?, eliminado: Boolean, registro: RegistroServidor?): AccionSync<E> {
        if (eliminado) return if (local != null) AccionSync.Quitar(local.id) else AccionSync.Nada
        if (registro == null) return AccionSync.Nada
        if (local == null) return AccionSync.Guardar(aplicarServidor(null, registro, emptySet(), registro.id))
        if (registro.version <= local.versionServidor) return AccionSync.Nada
        return AccionSync.Guardar(aplicarServidor(local, registro, leerPendientes(local.camposPendientes)))
    }

    private fun aplicarServidor(local: E?, servidor: RegistroServidor, conservar: Set<String>, id: String = servidor.id): E {
        val delLocal = local?.let { esquema.valores(it) }.orEmpty()
        val mezcla = esquema.campos.associateWith { campo ->
            if (campo in conservar && delLocal.containsKey(campo)) delLocal[campo] else servidor.campos[campo]
        }
        val fila = esquema.construir(id, local, mezcla, servidor.creadoEl)
        return esquema.conSync(fila, servidor.version, escribirPendientes(conservar), local?.eliminado ?: false, null)
    }
}

/** Respuesta del servidor a una operación enviada, para cualquier entidad. */
sealed interface ResultadoGenerico {
    val id: String

    data class Aplicado(override val id: String, val registro: RegistroServidor, val fusionado: Boolean) : ResultadoGenerico
    data class Eliminado(override val id: String) : ResultadoGenerico
    data class Rechazado(override val id: String, val codigo: String, val mensaje: String) : ResultadoGenerico
}
