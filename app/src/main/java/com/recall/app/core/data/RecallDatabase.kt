package com.recall.app.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        IndexedPhotoEntity::class,
        IndexedPhotoFtsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class RecallDatabase : RoomDatabase() {
    abstract fun indexedPhotoDao(): IndexedPhotoDao

    companion object {
        private const val DB_NAME = "recall.db"

        fun build(context: Context): RecallDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RecallDatabase::class.java,
                DB_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
