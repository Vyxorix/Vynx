package com.vyxorix.clyro.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vyxorix.clyro.core.database.entity.TemplateEntity
import com.vyxorix.clyro.core.database.entity.WorkflowEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for reusable Templates and ordered local Workflows.
 */
@Dao
interface AutomationDao {

    @Query("SELECT * FROM templates ORDER BY pinned DESC, favorite DESC, updated_at DESC")
    fun observeTemplates(): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateById(id: String): TemplateEntity?

    @Upsert
    suspend fun upsertTemplate(template: TemplateEntity)

    @Query("UPDATE templates SET pinned = :pinned, updated_at = :now WHERE id = :id")
    suspend fun updateTemplatePinned(id: String, pinned: Boolean, now: Long)

    @Query("UPDATE templates SET favorite = :favorite, updated_at = :now WHERE id = :id")
    suspend fun updateTemplateFavorite(id: String, favorite: Boolean, now: Long)

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun deleteTemplate(id: String)

    @Query("SELECT * FROM workflows ORDER BY pinned DESC, updated_at DESC")
    fun observeWorkflows(): Flow<List<WorkflowEntity>>

    @Query("SELECT * FROM workflows WHERE id = :id LIMIT 1")
    suspend fun getWorkflowById(id: String): WorkflowEntity?

    @Upsert
    suspend fun upsertWorkflow(workflow: WorkflowEntity)

    @Query("UPDATE workflows SET pinned = :pinned, updated_at = :now WHERE id = :id")
    suspend fun updateWorkflowPinned(id: String, pinned: Boolean, now: Long)

    @Query("DELETE FROM workflows WHERE id = :id")
    suspend fun deleteWorkflow(id: String)

    @Query("SELECT * FROM templates ORDER BY updated_at DESC")
    suspend fun getAllTemplatesSnapshot(): List<TemplateEntity>

    @Query("SELECT * FROM workflows ORDER BY updated_at DESC")
    suspend fun getAllWorkflowsSnapshot(): List<WorkflowEntity>

    @Query("DELETE FROM templates")
    suspend fun deleteAllTemplates()

    @Query("DELETE FROM workflows")
    suspend fun deleteAllWorkflows()
}
