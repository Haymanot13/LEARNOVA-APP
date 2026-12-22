package com.example

import com.example.data.auth.AuthRepository
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthRepositoryTest {

    @Test
    fun normalizeEmailTrimsAndLowercases() {
        assertEquals(
            "student@dilla.edu.et",
            AuthRepository.normalizeEmail("  Student@DILLA.EDU.ET  ")
        )
        assertEquals(
            "gech03622@gmail.com",
            AuthRepository.normalizeEmail("GECH03622@GMAIL.COM")
        )
    }

    @Test
    fun mapsWeakPasswordBeforeInvalidCredentials() {
        val ex = FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "Weak password", "Too short")
        val msg = AuthRepository.mapAuthExceptionMessage(ex, isRegistration = true)
        assertTrue(msg.contains("weak", ignoreCase = true))
    }

    @Test
    fun mapsInvalidEmailAndLoginCredentialsSeparately() {
        val invalidEmail = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "Badly formatted")
        val wrongCreds = FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "Wrong password")

        assertTrue(
            AuthRepository.mapAuthExceptionMessage(invalidEmail, isRegistration = true)
                .contains("valid email", ignoreCase = true)
        )
        assertTrue(
            AuthRepository.mapAuthExceptionMessage(wrongCreds, isRegistration = false)
                .contains("Incorrect email or password", ignoreCase = true)
        )
    }

    @Test
    fun mapsUserCollisionAndInvalidUser() {
        val collision = FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "Exists")
        val missingUser = FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "Missing")

        assertTrue(
            AuthRepository.mapAuthExceptionMessage(collision, isRegistration = true)
                .contains("already exists", ignoreCase = true)
        )
        assertTrue(
            AuthRepository.mapAuthExceptionMessage(missingUser, isRegistration = false)
                .contains("No account was found", ignoreCase = true)
        )
    }

    @Test
    fun mapsNetworkAndFirestoreErrorsClearly() {
        val networkEx = FirebaseNetworkException("Network down")
        val permissionEx = FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        val unavailableEx = FirebaseFirestoreException("Unavailable", FirebaseFirestoreException.Code.UNAVAILABLE)

        assertTrue(
            AuthRepository.mapAuthExceptionMessage(networkEx, isRegistration = false)
                .contains("internet connection", ignoreCase = true)
        )
        assertTrue(
            AuthRepository.mapAuthExceptionMessage(permissionEx, isRegistration = true)
                .contains("permission", ignoreCase = true)
        )
        assertTrue(
            AuthRepository.mapAuthExceptionMessage(unavailableEx, isRegistration = false)
                .contains("server", ignoreCase = true)
        )
    }
}
