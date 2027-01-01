package com.liro.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.liro.data.local.db.dao.FavoriteDao
import com.liro.data.local.db.dao.FolderDao
import com.liro.data.local.db.entity.FavoriteEntity
import com.liro.data.local.db.entity.FolderEntity
import com.liro.data.local.db.dao.LyricsDao
import com.liro.data.local.db.dao.PlayDao
import com.liro.data.local.db.dao.PlaylistDao
import com.liro.data.local.db.entity.LyricsEntity
import com.liro.data.local.db.entity.PlaylistEntity
import com.liro.data.local.db.entity.PlaylistSongEntity
import com.liro.data.local.db.dao.SongDao
import com.liro.data.local.db.entity.PlayEntity
import com.liro.data.local.db.dao.SongKindDao
import com.liro.data.local.db.dao.SongStatsDao
import com.liro.data.local.db.entity.SongEntity
import com.liro.data.local.db.entity.SongKindEntity
import com.liro.data.local.db.entity.SongStatsEntity

@Database(
    entities = [SongEntity::class, PlayEntity::class, FolderEntity::class, FavoriteEntity::class, PlaylistEntity::class, PlaylistSongEntity::class, SongKindEntity::class, SongStatsEntity::class, LyricsEntity::class],
    version = 14,
    exportSchema = false,
)
abstract class LiroDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playDao(): PlayDao
    abstract fun folderDao(): FolderDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun songKindDao(): SongKindDao
    abstract fun songStatsDao(): SongStatsDao
    abstract fun lyricsDao(): LyricsDao

    companion object {
        /** v14: el orden de las favoritas. Las que ya había quedan como se veían (la más reciente arriba) y las nuevas, detrás. */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `favorites` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `favorites` SET `position` = -`addedAt`")
            }
        }

        /** v13: el orden de la Biblioteca. Lo ya descargado queda por fecha de descarga, lo primero arriba. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `songs` SET `position` = `downloadedAt`")
            }
        }

        /** v12: de qué canción sacar los tiempos. Las letras sin sincronizar se buscan de nuevo, para saberlo. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `lyrics` ADD COLUMN `reference` TEXT")
                db.execSQL("DELETE FROM `lyrics` WHERE `synced` = 0")
            }
        }

        /** v11: letras. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lyrics` (`url` TEXT NOT NULL, `lrc` TEXT NOT NULL, " +
                        "`synced` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))",
                )
            }
        }

        /** v10: vistas y likes de cualquier canción. Los de las descargadas ya se tenían: valen hasta que se pidan otra vez. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `song_stats` (`url` TEXT NOT NULL, `views` INTEGER NOT NULL, " +
                        "`likes` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))",
                )
                db.execSQL("INSERT INTO `song_stats` SELECT `url`, `viewCount`, `likeCount`, 0 FROM `songs`")
            }
        }

        /** v9: qué canciones son videos musicales. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `song_kinds` (`url` TEXT NOT NULL, `isVideo` INTEGER NOT NULL, PRIMARY KEY(`url`))")
            }
        }

        /** v8: listas de reproducción de favoritas. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL COLLATE NOCASE, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_playlists_name` ON `playlists` (`name`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `playlist_songs` (`playlistId` INTEGER NOT NULL, `url` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, PRIMARY KEY(`playlistId`, `url`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_songs_url` ON `playlist_songs` (`url`)")
            }
        }

        /** v7: canciones favoritas. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorites` (`url` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                        "`durationSeconds` INTEGER NOT NULL, `thumbnailUrl` TEXT, `artworkUrl` TEXT, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`url`))",
                )
            }
        }

        /** v6: Buscar deja el ranking mundial por el historial del usuario; sus tablas se van. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `chart_songs`")
                db.execSQL("DROP TABLE IF EXISTS `chart_artists`")
            }
        }

        /** v5: carpetas dentro de carpetas y canciones dentro de carpetas. El nombre pasa a ser único entre hermanas. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `folders` ADD COLUMN `parentId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("DROP INDEX IF EXISTS `index_folders_name`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_folders_parentId_name` ON `folders` (`parentId`, `name`)")
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `folderId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_folderId` ON `songs` (`folderId`)")
            }
        }

        /** v4: carpetas de la Biblioteca. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL COLLATE NOCASE, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_folders_name` ON `folders` (`name`)")
            }
        }

        /** v3: escuchas y ranking mundial para Buscar. Las descargas (tabla songs) no se tocan. */
        val MIGRATION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = createListeningTables(db)
        }

        /** La v2 solo existió en desarrollo: sus escuchas de prueba se descartan. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `artists`")
                db.execSQL("DROP TABLE IF EXISTS `plays`")
                createListeningTables(db)
            }
        }

        private fun createListeningTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `plays` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, " +
                    "`thumbnailUrl` TEXT, `artworkUrl` TEXT, `playedAt` INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_plays_playedAt` ON `plays` (`playedAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chart_songs` (`position` INTEGER NOT NULL, `url` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, `artist` TEXT NOT NULL, `thumbnailUrl` TEXT, `artworkUrl` TEXT, " +
                    "`viewCount` INTEGER NOT NULL, PRIMARY KEY(`position`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chart_artists` (`position` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                    "`imageUrl` TEXT, `viewCount` INTEGER NOT NULL, PRIMARY KEY(`position`))",
            )
        }
    }
}
