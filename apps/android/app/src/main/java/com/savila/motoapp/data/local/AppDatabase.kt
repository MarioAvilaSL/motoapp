package com.savila.motoapp.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.savila.motoapp.data.local.dao.AceiteDao
import com.savila.motoapp.data.local.dao.MantenimientoDao
import com.savila.motoapp.data.local.dao.VehiculoDao
import com.savila.motoapp.data.local.dao.ViajeDao
import com.savila.motoapp.data.local.entity.AceiteEntity
import com.savila.motoapp.data.local.entity.MantenimientoEntity
import com.savila.motoapp.data.local.entity.VehiculoEntity
import com.savila.motoapp.data.local.entity.ViajeEntity

@Database(
    entities = [
        VehiculoEntity::class,
        AceiteEntity::class,
        MantenimientoEntity::class,
        ViajeEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun vehiculoDao(): VehiculoDao
    abstract fun aceiteDao(): AceiteDao
    abstract fun mantenimientoDao(): MantenimientoDao
    abstract fun viajeDao(): ViajeDao

    companion object {
        const val NOMBRE = "motoapp_v2.db"
        private const val NOMBRE_ANTERIOR = "motoapp_db"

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
                ).build()
                INSTANCE = instancia
                instancia
            }
        }
    }
}
