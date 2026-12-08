/*
 * Vynx — Private Workspace for Android
 * Copyright (C) 2026 Vyxorix (https://github.com/Vyxorix)
 *
 * This program is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software
 * Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://github.com/Vyxorix/Vynx
 */

package com.vyxorix.vynx.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.vyxorix.vynx.core.database.dao.AttachmentDao
import com.vyxorix.vynx.core.database.dao.AutomationDao
import com.vyxorix.vynx.core.database.dao.CollectionDao
import com.vyxorix.vynx.core.database.dao.ContentItemDao
import com.vyxorix.vynx.core.database.dao.SearchDao
import com.vyxorix.vynx.core.database.dao.TagDao
import com.vyxorix.vynx.core.database.dao.VaultDao
import com.vyxorix.vynx.core.database.entity.AttachmentEntity
import com.vyxorix.vynx.core.database.entity.CollectionEntity
import com.vyxorix.vynx.core.database.entity.ContentItemEntity
import com.vyxorix.vynx.core.database.entity.ContentItemFtsEntity
import com.vyxorix.vynx.core.database.entity.ItemTagCrossRefEntity
import com.vyxorix.vynx.core.database.entity.SearchHistoryEntity
import com.vyxorix.vynx.core.database.entity.TagEntity
import com.vyxorix.vynx.core.database.entity.TemplateEntity
import com.vyxorix.vynx.core.database.entity.VaultItemEntity
import com.vyxorix.vynx.core.database.entity.WorkflowEntity

/**
 * Primary Room database for VYNX.
 * Schema exports and explicit migrations are enforced for user data safety.
 */
@Database(
    entities = [
        ContentItemEntity::class,
        ContentItemFtsEntity::class,
        CollectionEntity::class,
        TagEntity::class,
        ItemTagCrossRefEntity::class,
        SearchHistoryEntity::class,
        TemplateEntity::class,
        WorkflowEntity::class,
        VaultItemEntity::class,
        AttachmentEntity::class
    ],
    version = 6,
    exportSchema = true
)
@TypeConverters(VynxTypeConverters::class)
abstract class VynxDatabase : RoomDatabase() {

    abstract fun contentItemDao(): ContentItemDao
    abstract fun collectionDao(): CollectionDao
    abstract fun tagDao(): TagDao
    abstract fun searchDao(): SearchDao
    abstract fun automationDao(): AutomationDao
    abstract fun vaultDao(): VaultDao
    abstract fun attachmentDao(): AttachmentDao

    companion object {
        const val DATABASE_NAME: String = "vynx_workspace.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE content_items ADD COLUMN content_format TEXT NOT NULL DEFAULT 'PLAIN'"
                )
                db.execSQL(
                    "ALTER TABLE content_items ADD COLUMN language_label TEXT"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)"
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope_deleted_at_archived_updated_at`
                    ON `content_items` (`protection_scope`, `deleted_at`, `archived`, `updated_at`)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `search_history` (
                        `normalized_query` TEXT NOT NULL,
                        `query` TEXT NOT NULL,
                        `searched_at` INTEGER NOT NULL,
                        PRIMARY KEY(`normalized_query`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_search_history_searched_at` ON `search_history` (`searched_at`)"
                )
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS `content_items_fts` USING FTS4(
                        `title` TEXT NOT NULL,
                        `text_content` TEXT NOT NULL,
                        `source` TEXT,
                        `language_label` TEXT,
                        tokenize=unicode61,
                        content=`content_items`
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_content_items_fts_BEFORE_UPDATE
                    BEFORE UPDATE ON `content_items`
                    BEGIN
                        DELETE FROM `content_items_fts` WHERE `docid`=OLD.`rowid`;
                    END
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_content_items_fts_BEFORE_DELETE
                    BEFORE DELETE ON `content_items`
                    BEGIN
                        DELETE FROM `content_items_fts` WHERE `docid`=OLD.`rowid`;
                    END
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_content_items_fts_AFTER_UPDATE
                    AFTER UPDATE ON `content_items`
                    BEGIN
                        INSERT INTO `content_items_fts`(`docid`, `title`, `text_content`, `source`, `language_label`)
                        VALUES (NEW.`rowid`, NEW.`title`, NEW.`text_content`, NEW.`source`, NEW.`language_label`);
                    END
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_content_items_fts_AFTER_INSERT
                    AFTER INSERT ON `content_items`
                    BEGIN
                        INSERT INTO `content_items_fts`(`docid`, `title`, `text_content`, `source`, `language_label`)
                        VALUES (NEW.`rowid`, NEW.`title`, NEW.`text_content`, NEW.`source`, NEW.`language_label`);
                    END
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO `content_items_fts`(`content_items_fts`) VALUES('rebuild')")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `templates` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `pinned` INTEGER NOT NULL,
                        `favorite` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_templates_category` ON `templates` (`category`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_templates_updated_at` ON `templates` (`updated_at`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workflows` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `serialized_steps` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `pinned` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workflows_updated_at` ON `workflows` (`updated_at`)"
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_items` (
                        `id` TEXT NOT NULL,
                        `encrypted_payload` BLOB NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `last_accessed_at` INTEGER NOT NULL,
                        `pinned` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_vault_items_updated_at` ON `vault_items` (`updated_at`)"
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workspace_attachments` (
                        `id` TEXT NOT NULL,
                        `item_id` TEXT NOT NULL,
                        `blob_file_name` TEXT NOT NULL,
                        `original_file_name` TEXT NOT NULL,
                        `mime_type` TEXT NOT NULL,
                        `size_bytes` INTEGER NOT NULL,
                        `checksum_sha256` TEXT NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`item_id`) REFERENCES `content_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workspace_attachments_item_id` ON `workspace_attachments` (`item_id`)"
                )
            }
        }

        fun create(context: Context): VynxDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VynxDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6
                )
                .build()
    }
}
