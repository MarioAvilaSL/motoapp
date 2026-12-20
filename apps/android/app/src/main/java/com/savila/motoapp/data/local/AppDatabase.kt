package com.savila.motoapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.savila.motoapp.data.local.dao.PiezaDao
import com.savila.motoapp.data.local.dao.PlanDao
import com.savila.motoapp.data.local.dao.RegistroDao
import com.savila.motoapp.data.local.dao.VehiculoDao
import com.savila.motoapp.data.local.dao.ViajeDao
import com.savila.motoapp.data.local.entity.PiezaEntity
import com.savila.motoapp.data.local.entity.PlanEntity
import com.savila.motoapp.data.local.entity.RegistroEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.data.local.entity.ViajeEntity

@Database(
    entities = [
        VehiculoEntity::class,
        PlanEntity::class,
        RegistroEntity::class,
        PiezaEntity::class,
        ViajeEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun vehiculoDao(): VehiculoDao
    abstract fun planDao(): PlanDao
    abstract fun registroDao(): RegistroDao
    abstract fun piezaDao(): PiezaDao
    abstract fun viajeDao(): ViajeDao

    companion object {
        const val NOMBRE = "motoapp_v2.db"
        private const val NOMBRE_ANTERIOR = "motoapp_db"

        /**
         * Versión 3: el mantenimiento pasa a planes, registros y piezas (con sus columnas de sincronización).
         * Las tablas antiguas de aceites y mantenimientos se descartan (los datos de prueba locales se pierden;
         * las motos se conservan). La sincronización vuelve a pedir todo al servidor (ver `SesionStore.alActualizarEsquema`).
         */
        val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `mantenimientos`")
                db.execSQL("DROP TABLE IF EXISTS `aceites`")
                for (sentencia in SENTENCIAS_V3) db.execSQL(sentencia)
            }
        }

        /** Tablas nuevas de la versión 3; deben coincidir exactamente con lo que Room espera de las entidades. */
        val SENTENCIAS_V3 = listOf(
            "CREATE TABLE IF NOT EXISTS `planes` (`id` TEXT NOT NULL, `vehiculoId` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                "`descripcion` TEXT, `categoria` TEXT NOT NULL, `consumible` TEXT, `cadaKm` REAL, `cadaDias` INTEGER, " +
                "`venceEl` TEXT, `avisoKm` REAL NOT NULL, `avisoDias` INTEGER NOT NULL, `activo` INTEGER NOT NULL, " +
                "`creadoEl` TEXT NOT NULL, `versionServidor` INTEGER NOT NULL, `camposPendientes` TEXT NOT NULL, " +
                "`eliminado` INTEGER NOT NULL, `errorSync` TEXT, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`vehiculoId`) REFERENCES `vehiculos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_planes_vehiculoId` ON `planes` (`vehiculoId`)",
            "CREATE TABLE IF NOT EXISTS `registros` (`id` TEXT NOT NULL, `vehiculoId` TEXT NOT NULL, `planId` TEXT, " +
                "`tipo` TEXT NOT NULL, `fecha` TEXT NOT NULL, `kilometraje` REAL NOT NULL, `costo` REAL, `problema` TEXT, " +
                "`trabajo` TEXT, `notas` TEXT, `versionServidor` INTEGER NOT NULL, `camposPendientes` TEXT NOT NULL, " +
                "`eliminado` INTEGER NOT NULL, `errorSync` TEXT, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`vehiculoId`) REFERENCES `vehiculos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_registros_vehiculoId` ON `registros` (`vehiculoId`)",
            "CREATE INDEX IF NOT EXISTS `index_registros_planId` ON `registros` (`planId`)",
            "CREATE TABLE IF NOT EXISTS `piezas` (`id` TEXT NOT NULL, `registroId` TEXT NOT NULL, `tipo` TEXT NOT NULL, " +
                "`marca` TEXT, `nombre` TEXT NOT NULL, `viscosidad` TEXT, `tipoAceite` TEXT, `cantidad` REAL, `unidad` TEXT, " +
                "`costo` REAL, `versionServidor` INTEGER NOT NULL, `camposPendientes` TEXT NOT NULL, " +
                "`eliminado` INTEGER NOT NULL, `errorSync` TEXT, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`registroId`) REFERENCES `registros`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_piezas_registroId` ON `piezas` (`registroId`)"
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                // La versión 2 cambia las claves a UUID. Como no había datos que conservar, empieza una base nueva
                // (otro archivo) y se borra la anterior. Desde aquí, cada cambio de esquema llevará su Migration.
                context.applicationContext.deleteDatabase(NOMBRE_ANTERIOR)
                val instancia = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    NOMBRE
                ).addMigrations(MIGRACION_2_3).build()
                INSTANCE = instancia
                instancia
            }
        }
    }
}
