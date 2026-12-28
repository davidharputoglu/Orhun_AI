package com.harputoglu.orhun.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.harputoglu.orhun.data.local.entity.ActionLogEntity
import com.harputoglu.orhun.data.local.entity.AppPermissionEntity
import com.harputoglu.orhun.data.local.entity.ChatEntity
import com.harputoglu.orhun.data.local.entity.ContactCorrectionEntity
import com.harputoglu.orhun.data.local.entity.ContactLogEntity
import com.harputoglu.orhun.data.local.entity.CustomCommandEntity
import com.harputoglu.orhun.data.local.entity.DocumentEntity
import com.harputoglu.orhun.data.local.entity.DocumentVersionEntity
import com.harputoglu.orhun.data.local.entity.MediaEntity
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.NoteVersionEntity
import com.harputoglu.orhun.data.local.entity.NotificationReplyEntity
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.entity.TranslationHistoryEntity
import com.harputoglu.orhun.data.local.dao.ActionLogDao
import com.harputoglu.orhun.data.local.dao.AppPermissionDao
import com.harputoglu.orhun.data.local.dao.ChatDao
import com.harputoglu.orhun.data.local.dao.ContactCorrectionDao
import com.harputoglu.orhun.data.local.dao.ContactLogDao
import com.harputoglu.orhun.data.local.dao.CustomCommandDao
import com.harputoglu.orhun.data.local.dao.DocumentDao
import com.harputoglu.orhun.data.local.dao.DocumentVersionDao
import com.harputoglu.orhun.data.local.dao.MediaDao
import com.harputoglu.orhun.data.local.dao.NoteDao
import com.harputoglu.orhun.data.local.dao.NoteVersionDao
import com.harputoglu.orhun.data.local.dao.NotificationReplyDao
import com.harputoglu.orhun.data.local.dao.ProfileDao
import com.harputoglu.orhun.data.local.dao.ScenarioDao
import com.harputoglu.orhun.data.local.dao.StyleSampleDao
import com.harputoglu.orhun.data.local.dao.TranslationHistoryDao

@Database(
    entities = [
        ChatEntity::class,
        NoteEntity::class,
        MediaEntity::class,
        DocumentEntity::class,
        ContactCorrectionEntity::class,
        ContactLogEntity::class,
        ProfileEntity::class,
        CustomCommandEntity::class,
        ScenarioEntity::class,
        ActionLogEntity::class,
        AppPermissionEntity::class,
        StyleSampleEntity::class,
        NoteVersionEntity::class,
        DocumentVersionEntity::class,
        TranslationHistoryEntity::class,
        NotificationReplyEntity::class
    ],
    version = 11,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun noteDao(): NoteDao
    abstract fun mediaDao(): MediaDao
    abstract fun documentDao(): DocumentDao
    abstract fun contactCorrectionDao(): ContactCorrectionDao
    abstract fun contactLogDao(): ContactLogDao
    abstract fun profileDao(): ProfileDao
    abstract fun customCommandDao(): CustomCommandDao
    abstract fun scenarioDao(): ScenarioDao
    abstract fun actionLogDao(): ActionLogDao
    abstract fun appPermissionDao(): AppPermissionDao
    abstract fun styleSampleDao(): StyleSampleDao
    abstract fun noteVersionDao(): NoteVersionDao
    abstract fun documentVersionDao(): DocumentVersionDao
    abstract fun translationHistoryDao(): TranslationHistoryDao
    abstract fun notificationReplyDao(): NotificationReplyDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profiles` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `kind` TEXT NOT NULL, `aiName` TEXT NOT NULL, " +
                        "`personality` TEXT NOT NULL, `language` TEXT NOT NULL, `theme` TEXT NOT NULL, " +
                        "`wakeWord` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_commands` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `phrase` TEXT NOT NULL, " +
                        "`action` TEXT NOT NULL, `category` TEXT NOT NULL, `enabled` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scenarios` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`conditionType` TEXT NOT NULL, `conditionValue` TEXT NOT NULL, " +
                        "`actionType` TEXT NOT NULL, `actionValue` TEXT NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `action_log` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, `detail` TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `app_permissions` (" +
                        "`packageName` TEXT NOT NULL, `label` TEXT NOT NULL, `decision` TEXT NOT NULL, " +
                        "`decidedAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `style_samples` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
            }
        }

        /** v4 : images/historique des notes, isolation par profil, verrou de profil, traduction et réponses. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `imagePaths` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `documents` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `custom_commands` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `scenarios` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `pinHash` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `dailyLimitMinutes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `note_versions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `noteId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `imagePaths` TEXT NOT NULL DEFAULT '', " +
                        "`savedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_versions_noteId` ON `note_versions` (`noteId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `document_versions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `savedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_versions_documentId` ON `document_versions` (`documentId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `translation_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceText` TEXT NOT NULL, " +
                        "`translatedText` TEXT NOT NULL, `sourceLang` TEXT NOT NULL, `targetLang` TEXT NOT NULL, " +
                        "`favorite` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notification_replies` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `packageName` TEXT NOT NULL, " +
                        "`appLabel` TEXT NOT NULL, `reply` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
            }
        }

        /** v5 : avatar intégré par profil d'IA. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `avatarId` TEXT NOT NULL DEFAULT 'robot_default'")
            }
        }

        /** v6 : permissions et échantillons de style propres à chaque profil. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `app_permissions_new` (" +
                        "`profileId` INTEGER NOT NULL DEFAULT 0, `packageName` TEXT NOT NULL, `label` TEXT NOT NULL, " +
                        "`decision` TEXT NOT NULL, `decidedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`profileId`, `packageName`))"
                )
                val mainProfile = "COALESCE((SELECT `id` FROM `profiles` WHERE `kind` = 'main' ORDER BY `id` LIMIT 1), 1)"
                db.execSQL(
                    "INSERT OR REPLACE INTO `app_permissions_new` (`profileId`, `packageName`, `label`, `decision`, `decidedAt`) " +
                        "SELECT $mainProfile, `packageName`, `label`, `decision`, `decidedAt` FROM `app_permissions`"
                )
                db.execSQL("DROP TABLE `app_permissions`")
                db.execSQL("ALTER TABLE `app_permissions_new` RENAME TO `app_permissions`")
                db.execSQL("ALTER TABLE `style_samples` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("UPDATE `style_samples` SET `profileId` = $mainProfile")
            }
        }

        /** v7 : motif de verrouillage 3x3 par profil. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `profiles` ADD COLUMN `patternHash` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v8 : enregistrements vocaux dans les notes. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `audioPaths` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v9 : dessins et écriture au doigt dans les notes. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `inkPaths` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v10 : vidéos YouTube jointes aux notes (miniature cliquable et lien). */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `youtubeUrls` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v11 : avertissement de document incomplet conservé avec le document. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `documents` ADD COLUMN `writerNotice` TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
