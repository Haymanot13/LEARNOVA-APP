package com.example.domain.usecase

import com.example.domain.repository.WorkspaceRepository
import com.example.model.Workspace
import kotlinx.coroutines.flow.Flow

class GetWorkspacesUseCase(private val workspaceRepository: WorkspaceRepository) {
    operator fun invoke(): Flow<List<Workspace>> {
        return workspaceRepository.getWorkspaces()
    }
}
