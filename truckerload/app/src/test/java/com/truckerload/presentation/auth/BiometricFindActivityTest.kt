package com.truckerload.presentation.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ContextThemeWrapper
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import com.truckerload.data.preferences.AuthProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BiometricFindActivityTest {

    @Test
    fun unwrapsNestedContextWrappersToTheFragmentActivity() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val once = ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault)
        val twice = ContextThemeWrapper(once, android.R.style.Theme_DeviceDefault)
        assertSame(activity, activity.findActivity())
        assertSame(activity, twice.findActivity())
    }

    @Test
    fun returnsNullWhenTheWrapperIsNotAFragmentActivity() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertNull(ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault).findActivity())
    }

    @Test
    fun stopsWhenAWrapperPointsAtItself() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val looping = object : ContextWrapper(activity) {
            override fun getBaseContext(): Context = this
        }
        assertNull(looping.findActivity())
    }

    @Test
    fun localOnlyHasNoPasswordFallback() {
        assertFalse(allowsPasswordFallback(AuthProvider.LOCAL))
        assertFalse(allowsPasswordFallback(AuthProvider.GOOGLE))
        assertTrue(allowsPasswordFallback(AuthProvider.EMAIL))
    }

    @Test
    fun missingDeviceCredentialsClearAppLock() {
        assertTrue(shouldClearAppLock(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED))
        assertTrue(shouldClearAppLock(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE))
        assertFalse(shouldClearAppLock(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE))
        assertFalse(shouldClearAppLock(BiometricManager.BIOMETRIC_SUCCESS))
    }
}
