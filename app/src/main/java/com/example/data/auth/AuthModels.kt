package com.example.data.auth

data class User(
    val id: String,
    val fullName: String,
    val username: String,
    val studentId: String = "",
    val email: String,
    val createdAt: Long = 0L
)

sealed class AuthResult<out T> {
    data class Success<out T>(val data: T) : AuthResult<T>()
    data class Error(val message: String) : AuthResult<Nothing>()
}

data class AuthUiState(
    val isLoading: Boolean = false,
    val currentUser: User? = null,
    val isAuthenticated: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)
