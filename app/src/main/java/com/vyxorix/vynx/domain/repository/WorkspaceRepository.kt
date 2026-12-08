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

package com.vyxorix.vynx.domain.repository

import com.vyxorix.vynx.domain.model.DashboardSummary
import kotlinx.coroutines.flow.Flow

/**
 * Contract for reading workspace content summaries from local storage.
 * All queries exposed here strictly exclude Vault-protected items.
 */
interface WorkspaceRepository {
    fun observeDashboardSummary(limit: Int = 10): Flow<DashboardSummary>
    fun observeActiveItemCount(): Flow<Int>
    fun observeCollectionCount(): Flow<Int>
}
