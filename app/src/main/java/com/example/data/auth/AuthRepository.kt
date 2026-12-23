package com.example.data.auth

import android.content.Context
import android.util.Patterns
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

class AuthRepository(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val auth: FirebaseAuth?
        get() = runCatching { FirebaseAuth.getInstance() }.getOrNull()

    private val firestore: FirebaseFirestore?
        get() = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var profileLoadJob: Job? = null

    @Volatile
    private var isAuthTransitionInProgress = false

    val hasAuthenticatedUser: Boolean get() = auth?.currentUser != null

    private val _isAuthenticated = MutableStateFlow(auth?.currentUser != null)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    init {
        runCatching {
            auth?.addAuthStateListener { firebaseAuth ->
                if (isAuthTransitionInProgress) return@addAuthStateListener

                val firebaseUser = firebaseAuth.currentUser
                if (firebaseUser == null) {
                    profileLoadJob?.cancel()
                    _isAuthenticated.value = false
                    _currentUser.value = null
                } else {
                    _isAuthenticated.value = true
                    if (_currentUser.value?.id != firebaseUser.uid) {
                        _currentUser.value = null
                    }
                    loadProfileAsync(firebaseUser.uid)
                }
            }
        }
    }

    private fun loadProfileAsync(uid: String) {
        profileLoadJob?.cancel()
        profileLoadJob = scope.launch {
            val profile = try {
                fetchProfile(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (_currentUser.value?.id == uid) _currentUser.value else null
            }
            val currentAuth = auth
            if (currentAuth?.currentUser?.uid == uid) {
                _currentUser.value = profile
            }
        }
    }

    suspend fun register(
        fullName: String,
        username: String,
        studentId: String,
        email: String,
        password: String
    ): AuthResult<User> {
        val currentAuth = auth ?: return AuthResult.Error("Firebase Authentication is not configured (missing google-services.json).")
        val currentFirestore = firestore ?: return AuthResult.Error("Firebase Firestore is not configured (missing google-services.json).")

        val name = fullName.trim()
        val normalizedUsername = username.trim()
        val id = studentId.trim()
        val address = normalizeEmail(email)

        if (name.isBlank()) return AuthResult.Error("Full name is required.")
        if (normalizedUsername.length < 3) return AuthResult.Error("Username must be at least 3 characters.")
        if (!isValidEmail(address)) return AuthResult.Error("Valid email address is required.")
        if (password.length < 6) return AuthResult.Error("Password must be at least 6 characters.")

        profileLoadJob?.cancel()
        isAuthTransitionInProgress = true
        return try {
            val result = currentAuth.createUserWithEmailAndPassword(address, password).await()
            val firebaseUser = result.user ?: return AuthResult.Error("Account could not be created.")
            val uid = firebaseUser.uid
            val canonicalEmail = firebaseUser.email?.trim()?.takeIf { it.isNotBlank() } ?: address
            val profile = hashMapOf(
                "uid" to uid,
                "fullName" to name,
                "username" to normalizedUsername,
                "studentId" to id,
                "email" to canonicalEmail,
                "createdAt" to FieldValue.serverTimestamp()
            )
            try {
                currentFirestore.collection("students").document(uid).set(profile).await()
            } catch (e: CancellationException) {
                runCatching { firebaseUser.delete().await() }.onFailure { currentAuth.signOut() }
                throw e
            } catch (e: Exception) {
                runCatching { firebaseUser.delete().await() }.onFailure { currentAuth.signOut() }
                _isAuthenticated.value = false
                _currentUser.value = null
                return e.toAuthError(isRegistration = true)
            }

            val createdUser = User(uid, name, normalizedUsername, id, canonicalEmail)
            _currentUser.value = createdUser
            _isAuthenticated.value = true
            AuthResult.Success(createdUser)
        } catch (e: Exception) {
            e.toAuthError(isRegistration = true)
        } finally {
            isAuthTransitionInProgress = false
        }
    }

    suspend fun login(email: String, password: String): AuthResult<User> {
        val currentAuth = auth ?: return AuthResult.Error("Firebase Authentication is not configured (missing google-services.json).")
        val address = normalizeEmail(email)
        if (address.isBlank()) return AuthResult.Error("Email address is required.")
        if (!isValidEmail(address)) return AuthResult.Error("Please enter a valid email address.")
        if (password.isBlank()) return AuthResult.Error("Password is required.")

        profileLoadJob?.cancel()
        isAuthTransitionInProgress = true
        return try {
            val result = currentAuth.signInWithEmailAndPassword(address, password).await()
            val uid = result.user?.uid ?: return AuthResult.Error("Sign in failed. Please try again.")
            val profile = try {
                fetchProfile(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentAuth.signOut()
                _isAuthenticated.value = false
                _currentUser.value = null
                return e.toAuthError(isRegistration = false)
            }
            if (profile == null) {
                currentAuth.signOut()
                _isAuthenticated.value = false
                _currentUser.value = null
                return AuthResult.Error("Student profile was not found. Please register again or contact support.")
            }
            _currentUser.value = profile
            _isAuthenticated.value = true
            AuthResult.Success(profile)
        } catch (e: Exception) {
            e.toAuthError(isRegistration = false)
        } finally {
            isAuthTransitionInProgress = false
        }
    }

    suspend fun loadCurrentProfile(): User? {
        val currentAuth = auth ?: return null
        val uid = currentAuth.currentUser?.uid ?: return null
        return try {
            fetchProfile(uid)?.also { profile ->
                if (currentAuth.currentUser?.uid == uid) {
                    _currentUser.value = profile
                    _isAuthenticated.value = true
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (_currentUser.value?.id == uid) _currentUser.value else null
        }
    }

    fun logout() {
        profileLoadJob?.cancel()
        isAuthTransitionInProgress = false
        auth?.signOut()
        _isAuthenticated.value = false
        _currentUser.value = null
    }

    suspend fun sendPasswordResetEmail(email: String): AuthResult<String> {
        val currentAuth = auth ?: return AuthResult.Error("Firebase Authentication is not configured (missing google-services.json).")
        val address = normalizeEmail(email)
        if (!isValidEmail(address)) return AuthResult.Error("Valid email address is required.")
        return try {
            currentAuth.sendPasswordResetEmail(address).await()
            AuthResult.Success("Password reset email sent. Check your inbox.")
        } catch (e: Exception) {
            e.toAuthError(isRegistration = false)
        }
    }

    private suspend fun fetchProfile(uid: String): User? {
        val currentFirestore = firestore ?: return null
        val snapshot = currentFirestore.collection("students").document(uid).get().await()
        if (!snapshot.exists()) return null
        val created = snapshot.getTimestamp("createdAt")?.toDate()?.time ?: 0L
        return User(
            id = uid,
            fullName = snapshot.getString("fullName").orEmpty(),
            username = snapshot.getString("username").orEmpty(),
            studentId = snapshot.getString("studentId").orEmpty(),
            email = snapshot.getString("email").orEmpty(),
            createdAt = created
        )
    }

    private fun isValidEmail(email: String): Boolean {
        return email.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

    private fun Exception.toAuthError(isRegistration: Boolean): AuthResult.Error {
        if (this is CancellationException) throw this
        val message = mapAuthExceptionMessage(this, isRegistration)
        return AuthResult.Error(message)
    }

    companion object {
        internal fun normalizeEmail(email: String): String = email.trim().lowercase(Locale.ROOT)

        internal fun mapAuthExceptionMessage(exception: Exception, isRegistration: Boolean): String = when (exception) {
            is FirebaseAuthWeakPasswordException ->
                "Password is too weak. Use at least 6 characters."
            is FirebaseAuthUserCollisionException ->
                "An account already exists for this email address."
            is FirebaseAuthInvalidUserException ->
                "No account was found for this email address."
            is FirebaseAuthInvalidCredentialsException -> when {
                exception.errorCode == "ERROR_INVALID_EMAIL" ->
                    "Please enter a valid email address."
                isRegistration ->
                    "Please check your email address and password format."
                else ->
                    "Incorrect email or password. Please try again."
            }
            is FirebaseAuthRecentLoginRequiredException ->
                "Please sign in again to complete this action."
            is FirebaseTooManyRequestsException ->
                "Too many attempts. Please wait a moment and try again."
            is FirebaseNetworkException ->
                "No internet connection. Please check your network and try again."
            is FirebaseFirestoreException -> when (exception.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    if (isRegistration) "Could not save your student profile due to permission settings."
                    else "Could not load your student profile due to permission settings."
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Could not reach the server. Check your internet connection and try again."
                else ->
                    if (isRegistration) "Could not save your student profile. Please try again."
                    else "Could not load your student profile. Please try again."
            }
            else ->
                "Authentication could not be completed. Check your connection and try again."
        }
    }
}
