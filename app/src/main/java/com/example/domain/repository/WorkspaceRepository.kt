package com.example.domain.repository

import com.example.model.Workspace
import kotlinx.coroutines.flow.Flow

interface WorkspaceRepository {
    fun getWorkspaces(): Flow<List<Workspace>>
    suspend fun getWorkspaceById(workspaceId: String): Workspace?
    suspend fun insertWorkspace(workspace: Workspace)
    suspend fun deleteWorkspace(workspaceId: String)
}
