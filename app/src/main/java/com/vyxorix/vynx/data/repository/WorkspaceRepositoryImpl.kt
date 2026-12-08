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

package com.vyxorix.vynx.data.repository

import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.database.dao.CollectionDao
import com.vyxorix.vynx.core.database.dao.ContentItemDao
import com.vyxorix.vynx.core.database.dao.TagDao
import com.vyxorix.vynx.data.local.toDomain
import com.vyxorix.vynx.domain.model.DashboardSummary
import com.vyxorix.vynx.domain.repository.WorkspaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * Room-backed implementation of [WorkspaceRepository].
 */
class WorkspaceRepositoryImpl(
    private val contentItemDao: ContentItemDao,
    private val collectionDao: CollectionDao,
    private val tagDao: TagDao,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : WorkspaceRepository {

    override fun observeDashboardSummary(limit: Int): Flow<DashboardSummary> {
        val countsFlow = combine(
            contentItemDao.observeActiveCount(),
            collectionDao.observeCount(),
            tagDao.observeCount()
        ) { activeItems, collections, tags ->
            Triple(activeItems, collections, tags)
        }

        return combine(
            countsFlow,
            contentItemDao.observePinnedItems(limit),
            contentItemDao.observeRecentItems(limit),
            collectionDao.observeFavoriteCollections(limit)
        ) { counts, pinned, recent, favoriteCollections ->
            DashboardSummary(
                totalActiveItems = counts.first,
                totalCollections = counts.second,
                totalTags = counts.third,
                pinnedItems = pinned.map { it.toDomain() },
                recentItems = recent.map { it.toDomain() },
                favoriteCollections = favoriteCollections.map { it.toDomain() }
            )
        }
            .flowOn(dispatchers.default)
            .distinctUntilChanged()
    }

    override fun observeActiveItemCount(): Flow<Int> =
        contentItemDao.observeActiveCount().distinctUntilChanged()

    override fun observeCollectionCount(): Flow<Int> =
        collectionDao.observeCount().distinctUntilChanged()
}
