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

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.vyxorix.vynx.domain.model.NoteFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VynxDatabaseMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun migration1To2PreservesExistingRowsAndAppliesDefaults() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = tempFolder.newFile("vynx_migration_test.db")

        // Create a real SQLite v1 database matching Schema v1
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `collections` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL,
                            `parent_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,
                            `sort_order` INTEGER NOT NULL, `color_hex` INTEGER, `icon_name` TEXT,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`parent_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `content_items` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `content_type` TEXT NOT NULL,
                            `text_content` TEXT NOT NULL, `source` TEXT, `collection_id` TEXT,
                            `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `archived` INTEGER NOT NULL,
                            `expires_at` INTEGER, `deleted_at` INTEGER, `protection_scope` TEXT NOT NULL,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`collection_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_parent_id` ON `collections` (`parent_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_sort_order` ON `collections` (`sort_order`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_collection_id` ON `content_items` (`collection_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_content_type` ON `content_items` (`content_type`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_updated_at` ON `content_items` (`updated_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_deleted_at` ON `content_items` (`deleted_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope` ON `content_items` (`protection_scope`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tags` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `color_hex` INTEGER, `created_at` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `item_tag_cross_ref` (
                            `item_id` TEXT NOT NULL, `tag_id` TEXT NOT NULL,
                            PRIMARY KEY(`item_id`, `tag_id`),
                            FOREIGN KEY(`item_id`) REFERENCES `content_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_item_id` ON `item_tag_cross_ref` (`item_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_tag_id` ON `item_tag_cross_ref` (`tag_id`)")

                    // Seed v1 rows
                    db.execSQL(
                        """
                        INSERT INTO collections VALUES ('col-1', 'Saved', 'Legacy', NULL, 100, 100, 0, NULL, NULL, 0, 1)
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO content_items VALUES ('item-1', 'Legacy Clip', 'CLIPBOARD', 'Legacy body', 'clipboard', 'col-1', 100, 100, 100, 1, 0, 0, NULL, NULL, 'STANDARD')
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase // triggers v1 creation + seed
        }

        // Now open with Room v5 + full migration chain
        val migratedDb = Room.databaseBuilder(context, VynxDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                VynxDatabase.MIGRATION_1_2,
                VynxDatabase.MIGRATION_2_3,
                VynxDatabase.MIGRATION_3_4,
                VynxDatabase.MIGRATION_4_5,
                VynxDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        val item = migratedDb.contentItemDao().getById("item-1")
        assertNotNull(item)
        assertEquals("Legacy Clip", item?.title)
        assertEquals("Legacy body", item?.textContent)
        assertEquals(NoteFormat.PLAIN, item?.contentFormat)
        assertNull(item?.languageLabel)
        assertEquals(1, migratedDb.collectionDao().observeCount().first())

        val ftsHits = migratedDb.searchDao().getFtsAndMetadataCandidates(
            ftsQuery = "\"legacy\"*",
            primaryEscapedToken = "legacy",
            includeArchived = 0,
            useContentTypeFilter = 0,
            contentTypes = listOf("NOTE"),
            collectionFilterMode = 0,
            collectionId = "",
            useTagFilter = 0,
            tagId = "",
            limit = 20
        )
        assertEquals(listOf("item-1"), ftsHits.map { it.item.id })

        migratedDb.close()
    }

    @Test
    fun migration2To3RebuildsFtsCreatesHistoryTableAndPreservesData() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = tempFolder.newFile("vynx_migration_v2_v3.db")

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `collections` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL,
                            `parent_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,
                            `sort_order` INTEGER NOT NULL, `color_hex` INTEGER, `icon_name` TEXT,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`parent_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `content_items` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `content_type` TEXT NOT NULL,
                            `text_content` TEXT NOT NULL, `source` TEXT, `collection_id` TEXT,
                            `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `archived` INTEGER NOT NULL,
                            `expires_at` INTEGER, `deleted_at` INTEGER, `protection_scope` TEXT NOT NULL,
                            `content_format` TEXT NOT NULL DEFAULT 'PLAIN', `language_label` TEXT,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`collection_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_parent_id` ON `collections` (`parent_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_sort_order` ON `collections` (`sort_order`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_collection_id` ON `content_items` (`collection_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_content_type` ON `content_items` (`content_type`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_updated_at` ON `content_items` (`updated_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_deleted_at` ON `content_items` (`deleted_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope` ON `content_items` (`protection_scope`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tags` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `color_hex` INTEGER, `created_at` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `item_tag_cross_ref` (
                            `item_id` TEXT NOT NULL, `tag_id` TEXT NOT NULL,
                            PRIMARY KEY(`item_id`, `tag_id`),
                            FOREIGN KEY(`item_id`) REFERENCES `content_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_item_id` ON `item_tag_cross_ref` (`item_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_tag_id` ON `item_tag_cross_ref` (`tag_id`)")

                    db.execSQL(
                        "INSERT INTO collections VALUES ('col-v2', 'Engineering', 'Notes', NULL, 10, 10, 0, NULL, NULL, 0, 0)"
                    )
                    db.execSQL(
                        """
                        INSERT INTO content_items VALUES (
                            'note-v2', 'Architecture ADR', 'CODE_SNIPPET', 'fun runPipeline() {}',
                            'manual', 'col-v2', 100, 200, 200, 0, 0, 0, NULL, NULL, 'STANDARD', 'PLAIN', 'Kotlin'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }

        val migratedDb = Room.databaseBuilder(context, VynxDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                VynxDatabase.MIGRATION_1_2,
                VynxDatabase.MIGRATION_2_3,
                VynxDatabase.MIGRATION_3_4,
                VynxDatabase.MIGRATION_4_5,
                VynxDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        val hits = migratedDb.searchDao().getFtsAndMetadataCandidates(
            ftsQuery = "\"architecture\"*",
            primaryEscapedToken = "architecture",
            includeArchived = 0,
            useContentTypeFilter = 0,
            contentTypes = listOf("NOTE"),
            collectionFilterMode = 0,
            collectionId = "",
            useTagFilter = 0,
            tagId = "",
            limit = 20
        )
        assertEquals(listOf("note-v2"), hits.map { it.item.id })
        assertEquals(emptyList<Any>(), migratedDb.searchDao().observeRecentSearches(10).first())

        migratedDb.close()
    }

    @Test
    fun migration3To4CreatesTemplatesAndWorkflowsTables() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = tempFolder.newFile("vynx_migration_v3_v4.db")

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `collections` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL,
                            `parent_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,
                            `sort_order` INTEGER NOT NULL, `color_hex` INTEGER, `icon_name` TEXT,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`parent_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_parent_id` ON `collections` (`parent_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_sort_order` ON `collections` (`sort_order`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `content_items` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `content_type` TEXT NOT NULL,
                            `text_content` TEXT NOT NULL, `source` TEXT, `collection_id` TEXT,
                            `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `archived` INTEGER NOT NULL,
                            `expires_at` INTEGER, `deleted_at` INTEGER, `protection_scope` TEXT NOT NULL,
                            `content_format` TEXT NOT NULL DEFAULT 'PLAIN', `language_label` TEXT,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`collection_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_collection_id` ON `content_items` (`collection_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_content_type` ON `content_items` (`content_type`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_updated_at` ON `content_items` (`updated_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_deleted_at` ON `content_items` (`deleted_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope` ON `content_items` (`protection_scope`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope_deleted_at_archived_updated_at` ON `content_items` (`protection_scope`, `deleted_at`, `archived`, `updated_at`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tags` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `color_hex` INTEGER, `created_at` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `item_tag_cross_ref` (
                            `item_id` TEXT NOT NULL, `tag_id` TEXT NOT NULL,
                            PRIMARY KEY(`item_id`, `tag_id`),
                            FOREIGN KEY(`item_id`) REFERENCES `content_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_item_id` ON `item_tag_cross_ref` (`item_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_tag_id` ON `item_tag_cross_ref` (`tag_id`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `search_history` (
                            `normalized_query` TEXT NOT NULL, `query` TEXT NOT NULL, `searched_at` INTEGER NOT NULL,
                            PRIMARY KEY(`normalized_query`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_searched_at` ON `search_history` (`searched_at`)")
                    db.execSQL(
                        """
                        CREATE VIRTUAL TABLE IF NOT EXISTS `content_items_fts` USING FTS4(
                            `title` TEXT NOT NULL, `text_content` TEXT NOT NULL, `source` TEXT, `language_label` TEXT,
                            tokenize=unicode61, content=`content_items`
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }

        val migratedDb = Room.databaseBuilder(context, VynxDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                VynxDatabase.MIGRATION_1_2,
                VynxDatabase.MIGRATION_2_3,
                VynxDatabase.MIGRATION_3_4,
                VynxDatabase.MIGRATION_4_5,
                VynxDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        assertEquals(emptyList<Any>(), migratedDb.automationDao().observeTemplates().first())
        assertEquals(emptyList<Any>(), migratedDb.automationDao().observeWorkflows().first())
        assertEquals(0, migratedDb.vaultDao().observeCount().first())

        migratedDb.close()
    }

    @Test
    fun migration4To5CreatesVaultItemsTableAndPreservesTemplates() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = tempFolder.newFile("vynx_migration_v4_v5.db")

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `collections` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL,
                            `parent_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,
                            `sort_order` INTEGER NOT NULL, `color_hex` INTEGER, `icon_name` TEXT,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`parent_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_parent_id` ON `collections` (`parent_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_sort_order` ON `collections` (`sort_order`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `content_items` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `content_type` TEXT NOT NULL,
                            `text_content` TEXT NOT NULL, `source` TEXT, `collection_id` TEXT,
                            `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `archived` INTEGER NOT NULL,
                            `expires_at` INTEGER, `deleted_at` INTEGER, `protection_scope` TEXT NOT NULL,
                            `content_format` TEXT NOT NULL DEFAULT 'PLAIN', `language_label` TEXT,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`collection_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_collection_id` ON `content_items` (`collection_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_content_type` ON `content_items` (`content_type`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_updated_at` ON `content_items` (`updated_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_deleted_at` ON `content_items` (`deleted_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope` ON `content_items` (`protection_scope`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope_deleted_at_archived_updated_at` ON `content_items` (`protection_scope`, `deleted_at`, `archived`, `updated_at`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color_hex` INTEGER, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `item_tag_cross_ref` (`item_id` TEXT NOT NULL, `tag_id` TEXT NOT NULL, PRIMARY KEY(`item_id`, `tag_id`), FOREIGN KEY(`item_id`) REFERENCES `content_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_item_id` ON `item_tag_cross_ref` (`item_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_tag_id` ON `item_tag_cross_ref` (`tag_id`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `search_history` (`normalized_query` TEXT NOT NULL, `query` TEXT NOT NULL, `searched_at` INTEGER NOT NULL, PRIMARY KEY(`normalized_query`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_searched_at` ON `search_history` (`searched_at`)")
                    db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `content_items_fts` USING FTS4(`title` TEXT NOT NULL, `text_content` TEXT NOT NULL, `source` TEXT, `language_label` TEXT, tokenize=unicode61, content=`content_items`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `templates` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `content` TEXT NOT NULL, `category` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_templates_category` ON `templates` (`category`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_templates_updated_at` ON `templates` (`updated_at`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `workflows` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `serialized_steps` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflows_updated_at` ON `workflows` (`updated_at`)")
                    db.execSQL("INSERT INTO templates VALUES ('tpl-v4', 'Reply', 'Hi {{name}}', 'Email', 10, 10, 0, 0)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }

        val migratedDb = Room.databaseBuilder(context, VynxDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                VynxDatabase.MIGRATION_1_2,
                VynxDatabase.MIGRATION_2_3,
                VynxDatabase.MIGRATION_3_4,
                VynxDatabase.MIGRATION_4_5,
                VynxDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        assertEquals(listOf("tpl-v4"), migratedDb.automationDao().observeTemplates().first().map { it.id })
        assertEquals(0, migratedDb.vaultDao().observeCount().first())

        migratedDb.close()
    }

    @Test
    fun migration5To6CreatesWorkspaceAttachmentsTableAndPreservesData() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = tempFolder.newFile("vynx_migration_v5_v6.db")

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `collections` (
                            `id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL,
                            `parent_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL,
                            `sort_order` INTEGER NOT NULL, `color_hex` INTEGER, `icon_name` TEXT,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`parent_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_parent_id` ON `collections` (`parent_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_sort_order` ON `collections` (`sort_order`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_collections_name` ON `collections` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `content_items` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `content_type` TEXT NOT NULL,
                            `text_content` TEXT NOT NULL, `source` TEXT, `collection_id` TEXT,
                            `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL,
                            `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, `archived` INTEGER NOT NULL,
                            `expires_at` INTEGER, `deleted_at` INTEGER, `protection_scope` TEXT NOT NULL,
                            `content_format` TEXT NOT NULL DEFAULT 'PLAIN', `language_label` TEXT,
                            PRIMARY KEY(`id`),
                            FOREIGN KEY(`collection_id`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_collection_id` ON `content_items` (`collection_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_content_type` ON `content_items` (`content_type`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_updated_at` ON `content_items` (`updated_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_deleted_at` ON `content_items` (`deleted_at`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope` ON `content_items` (`protection_scope`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_items_protection_scope_deleted_at_archived_updated_at` ON `content_items` (`protection_scope`, `deleted_at`, `archived`, `updated_at`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `color_hex` INTEGER, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `item_tag_cross_ref` (`item_id` TEXT NOT NULL, `tag_id` TEXT NOT NULL, PRIMARY KEY(`item_id`, `tag_id`), FOREIGN KEY(`item_id`) REFERENCES `content_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_item_id` ON `item_tag_cross_ref` (`item_id`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tag_cross_ref_tag_id` ON `item_tag_cross_ref` (`tag_id`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `search_history` (`normalized_query` TEXT NOT NULL, `query` TEXT NOT NULL, `searched_at` INTEGER NOT NULL, PRIMARY KEY(`normalized_query`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_searched_at` ON `search_history` (`searched_at`)")
                    db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `content_items_fts` USING FTS4(`title` TEXT NOT NULL, `text_content` TEXT NOT NULL, `source` TEXT, `language_label` TEXT, tokenize=unicode61, content=`content_items`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `templates` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `content` TEXT NOT NULL, `category` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, `favorite` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_templates_category` ON `templates` (`category`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_templates_updated_at` ON `templates` (`updated_at`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `workflows` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `serialized_steps` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_workflows_updated_at` ON `workflows` (`updated_at`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `vault_items` (`id` TEXT NOT NULL, `encrypted_payload` BLOB NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_items_updated_at` ON `vault_items` (`updated_at`)")
                    db.execSQL("INSERT INTO content_items VALUES ('item-v5', 'V5 Note', 'NOTE', 'Preserved body', 'user', NULL, 10, 10, 10, 0, 0, 0, NULL, NULL, 'STANDARD', 'PLAIN', NULL)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            helper.writableDatabase
        }

        val migratedDb = Room.databaseBuilder(context, VynxDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                VynxDatabase.MIGRATION_1_2,
                VynxDatabase.MIGRATION_2_3,
                VynxDatabase.MIGRATION_3_4,
                VynxDatabase.MIGRATION_4_5,
                VynxDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        assertEquals("V5 Note", migratedDb.contentItemDao().getById("item-v5")?.title)
        assertEquals(0, migratedDb.attachmentDao().getAllSnapshot().size)
        migratedDb.close()
    }
}
