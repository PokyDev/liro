package com.liro.di

import android.content.Context
import androidx.room.Room
import com.liro.data.local.db.LiroDatabase
import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.local.db.dao.FolderDao
import com.liro.data.local.db.dao.LyricsDao
import com.liro.data.local.db.dao.PlayDao
import com.liro.data.local.db.dao.PlaylistDao
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.dao.SongKindDao
import com.liro.data.local.db.dao.SongStatsDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): LiroDatabase =
        Room.databaseBuilder(context, LiroDatabase::class.java, "liro.db")
            .addMigrations(LiroDatabase.MIGRATION_1_3, LiroDatabase.MIGRATION_2_3, LiroDatabase.MIGRATION_3_4, LiroDatabase.MIGRATION_4_5, LiroDatabase.MIGRATION_5_6, LiroDatabase.MIGRATION_6_7, LiroDatabase.MIGRATION_7_8, LiroDatabase.MIGRATION_8_9, LiroDatabase.MIGRATION_9_10, LiroDatabase.MIGRATION_10_11, LiroDatabase.MIGRATION_11_12, LiroDatabase.MIGRATION_12_13, LiroDatabase.MIGRATION_13_14)
            .build()

    @Provides
    fun folderDao(db: LiroDatabase): FolderDao = db.folderDao()

    @Provides
    fun songDao(db: LiroDatabase): SongDao = db.songDao()

    @Provides
    fun playDao(db: LiroDatabase): PlayDao = db.playDao()

    @Provides
    fun favoriteDao(db: LiroDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun playlistDao(db: LiroDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun songKindDao(db: LiroDatabase): SongKindDao = db.songKindDao()

    @Provides
    fun songStatsDao(db: LiroDatabase): SongStatsDao = db.songStatsDao()

    @Provides
    fun lyricsDao(db: LiroDatabase): LyricsDao = db.lyricsDao()
}
