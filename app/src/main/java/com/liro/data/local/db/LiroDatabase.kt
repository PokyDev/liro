package com.liro.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.entity.SongEntity

@Database(entities = [SongEntity::class], version = 1, exportSchema = false)
abstract class LiroDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
}
