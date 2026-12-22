package com.example

import com.example.data.offline.OfflineSyncPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupSyncTest {

    @Test
    fun testOfflineSyncPolicyTimestampResolution() {
        // Local is newer or equal -> apply local
        assertTrue(OfflineSyncPolicy.shouldApplyLocal(200L, 100L))
        assertTrue(OfflineSyncPolicy.shouldApplyLocal(150L, 150L))

        // Server is newer -> reject local overwrite
        assertFalse(OfflineSyncPolicy.shouldApplyLocal(100L, 200L))
    }
}
