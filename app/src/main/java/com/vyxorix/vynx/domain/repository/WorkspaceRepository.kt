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
