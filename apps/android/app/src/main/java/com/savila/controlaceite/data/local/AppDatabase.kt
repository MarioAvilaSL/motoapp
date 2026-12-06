package com.savila.controlaceite.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.savila.controlaceite.data.local.dao.AceiteDao
import com.savila.controlaceite.data.local.dao.MantenimientoDao
import com.savila.controlaceite.data.local.dao.VehiculoDao
import com.savila.controlaceite.data.local.dao.ViajeDao
import com.savila.controlaceite.data.local.entity.AceiteEntity
import com.savila.controlaceite.data.local.entity.MantenimientoEntity
import com.savila.controlaceite.data.local.entity.VehiculoEntity
import com.savila.controlaceite.data.local.entity.ViajeEntity

@Database(
    entities = [
        VehiculoEntity::class,
        AceiteEntity::class,
        MantenimientoEntity::class,
        ViajeEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun vehiculoDao(): VehiculoDao
    abstract fun aceiteDao(): AceiteDao
    abstract fun mantenimientoDao(): MantenimientoDao
    abstract fun viajeDao(): ViajeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instancia = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "control_aceite_db"
                ).build()
                INSTANCE = instancia
                instancia
            }
        }
    }
}
