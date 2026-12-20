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
import com.harputoglu.orhun.data.local.entity.MediaEntity
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.entity.ProfileEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.entity.StyleSampleEntity
import com.harputoglu.orhun.data.local.dao.ActionLogDao
import com.harputoglu.orhun.data.local.dao.AppPermissionDao
import com.harputoglu.orhun.data.local.dao.ChatDao
import com.harputoglu.orhun.data.local.dao.ContactCorrectionDao
import com.harputoglu.orhun.data.local.dao.ContactLogDao
import com.harputoglu.orhun.data.local.dao.CustomCommandDao
import com.harputoglu.orhun.data.local.dao.DocumentDao
import com.harputoglu.orhun.data.local.dao.MediaDao
import com.harputoglu.orhun.data.local.dao.NoteDao
import com.harputoglu.orhun.data.local.dao.ProfileDao
import com.harputoglu.orhun.data.local.dao.ScenarioDao
import com.harputoglu.orhun.data.local.dao.StyleSampleDao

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
        StyleSampleEntity::class
    ],
    version = 3,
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
    }
}
