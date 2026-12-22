package com.example.domain.usecase

import com.example.domain.repository.DocumentRepository
import com.example.model.Document
import kotlinx.coroutines.flow.Flow

class GetDocumentsUseCase(private val documentRepository: DocumentRepository) {
    operator fun invoke(workspaceId: String): Flow<List<Document>> {
        return documentRepository.getDocumentsForWorkspace(workspaceId)
    }
}
