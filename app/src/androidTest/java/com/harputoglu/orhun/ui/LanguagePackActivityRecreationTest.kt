package com.harputoglu.orhun.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalContext
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.LanguagePacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Vérifie que la recréation de l'activité fonctionne quand `LocalContext.current`
 * est enveloppé par un pack de langue (LocalizedApp / PackContext).
 */
@RunWith(AndroidJUnit4::class)
class LanguagePackActivityRecreationTest {

    @Test
    fun localContextWrappedByLanguagePackFindsAndRecreatesActivity() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val targetContext = instrumentation.targetContext
        val application = targetContext.applicationContext as Application

        val createdActivities = AtomicInteger(0)
        val firstActivity = AtomicReference<Activity?>()
        val recreatedActivity = AtomicReference<Activity?>()
        val recreatedResumed = CountDownLatch(1)

        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity !is ComponentActivity) return
                if (createdActivities.incrementAndGet() == 2) {
                    recreatedActivity.set(activity)
                }
            }

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) {
                if (activity === recreatedActivity.get()) recreatedResumed.countDown()
            }

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }

        application.registerActivityLifecycleCallbacks(callbacks)
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        try {
            val wrappedContext = AtomicReference<Context?>()

            scenario.onActivity { activity ->
                firstActivity.set(activity)
                activity.setContent {
                    LocalizedApp(uiLanguage = "es") {
                        wrappedContext.set(LocalContext.current)
                    }
                }
            }

            waitUntil { wrappedContext.get() != null }
            val context = wrappedContext.get()!!
            val activity = firstActivity.get()!!

            val expectedBack = LanguagePacks.strings(targetContext, "es")?.get("action_back")
            assertNotNull("Pack espagnol présent dans l'APK", expectedBack)
            assertEquals("Texte du pack affiché", expectedBack, context.getString(R.string.action_back))
            assertTrue("Contexte enveloppé par le pack", context is ContextWrapper)
            assertFalse("Le contexte du pack n'est pas l'activité elle-même", context is Activity)
            assertEquals("findActivity retrouve l'activité derrière le pack", activity, context.findActivity())

            // Même enchaînement que le sélecteur de langue après un changement de langue.
            scenario.onActivity {
                context.findActivity()?.recreate()
            }

            assertTrue("Activité recréée", recreatedResumed.await(5, TimeUnit.SECONDS))
            val recreated = recreatedActivity.get()
            assertNotNull("Nouvelle instance d'activité", recreated)
            assertNotSame("L'activité a bien été recréée", activity, recreated)
            assertEquals(2, createdActivities.get())
        } finally {
            scenario.close()
            application.unregisterActivityLifecycleCallbacks(callbacks)
        }
    }

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("Délai dépassé en attendant la composition")
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(20)
        }
    }
}
