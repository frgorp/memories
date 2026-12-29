package com.frgorp.memories.data.firebase

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.frgorp.memories.domain.MemoriesException
import com.frgorp.memories.model.FirebaseConfig
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FirebaseRuntimeManagerTest {

    private var manager: FirebaseRuntimeManager? = null

    @After
    fun tearDown() {
        manager?.shutdown()
        manager = null
    }

    @Test
    fun unconfiguredAndRuntimeReconfigureLifecycleWorksWithoutGoogleServicesJson() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val runtime = FirebaseRuntimeManager(context, appName = "memories-sync-test")
        manager = runtime

        // Blank config stays disabled without crashing
        assertFalse(runtime.reconfigure(FirebaseConfig()))
        assertFalse(runtime.isConfigured)
        assertNull(runtime.getApp())
        assertNull(runtime.getAuth())
        assertNull(runtime.getFirestore())

        // Programmatic initialization via FirebaseOptions.Builder
        val configA = FirebaseConfig(
            apiKey = "AIzaSyFakeFirebaseApiKeyForUnitTestA",
            projectId = "memories-test-a",
            appId = "1:111111111111:android:aaaaaaaaaaaaaaaa",
            storageBucket = "memories-test-a.appspot.com",
            messagingSenderId = "111111111111",
        )
        assertTrue(runtime.reconfigure(configA))
        assertTrue(runtime.isConfigured)
        val appA = runtime.getApp()
        assertNotNull(appA)
        assertEquals("memories-sync-test", appA!!.name)
        assertEquals("memories-test-a", appA.options.projectId)
        assertEquals("1:111111111111:android:aaaaaaaaaaaaaaaa", appA.options.applicationId)
        assertNotNull(runtime.getAuth())
        assertNotNull(runtime.getFirestore())

        // Runtime reconfiguration to a second project replaces named FirebaseApp cleanly
        val configB = FirebaseConfig(
            apiKey = "AIzaSyFakeFirebaseApiKeyForUnitTestB",
            projectId = "memories-test-b",
            appId = "1:222222222222:android:bbbbbbbbbbbbbbbb",
        )
        assertTrue(runtime.reconfigure(configB))
        val appB = runtime.getApp()
        assertNotNull(appB)
        assertEquals("memories-test-b", appB!!.options.projectId)
        assertEquals("1:222222222222:android:bbbbbbbbbbbbbbbb", appB.options.applicationId)

        // Reconfiguring back to blank disables cleanly
        assertFalse(runtime.reconfigure(FirebaseConfig()))
        assertFalse(runtime.isConfigured)
        assertNull(runtime.getApp())
    }

    @Test
    fun googleSignInHelperRejectsBlankWebClientIdCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = GoogleSignInHelper()

        val result = helper.requestGoogleIdToken(
            activityContext = context,
            webClientId = "   ",
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is MemoriesException.FirebaseNotConfigured)
    }
}
