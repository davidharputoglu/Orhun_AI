package com.harputoglu.orhun.util

import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MessageAutoSendDecisionTest {

    @Test
    fun whatsAppAutoSendDecisionCoversAutoAndNotificationFallback() {
        val allow = UserPreferences.PERMISSION_ALLOW
        val once = UserPreferences.PERMISSION_ONCE
        assertTrue(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, allow, false, false, true))
        assertTrue(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, once, false, false, true))

        // Sans permission, sans accessibilité, sans application ou cible injoignable :
        // l'appelant affiche la notification de secours.
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, UserPreferences.PERMISSION_ASK, false, false, true))
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, UserPreferences.PERMISSION_DENY, false, false, true))
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", true, false, allow, false, false, true))
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", false, true, allow, false, false, true))
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, allow, false, false, false))
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, allow, true, false, true))
        assertFalse(MessageSender.shouldAttemptAutoSend("whatsapp", true, true, allow, false, true, true))

        // SMS : pas d'envoi automatique, notification avec message prêt.
        assertFalse(MessageSender.shouldAttemptAutoSend("sms", true, true, allow, false, false, true))
        assertTrue(MessageSender.shouldAttemptAutoSend("telegram", true, true, allow, false, false, true))
    }

    @Test
    fun nearTimeWhatsAppAutomationRoundTrip() {
        val schedule = ScenarioEngine.formatWeekly((1..7).toSet(), listOf("15:42"))
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 26, 15, 40, 30)
        }
        val trigger = ScenarioScheduler.nextWeeklyTrigger(schedule, now)
        assertNotNull(trigger)
        val fire = Calendar.getInstance().apply { timeInMillis = trigger!! }
        val iso = if (fire.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) 7
        else fire.get(Calendar.DAY_OF_WEEK) - 1
        assertTrue(
            ScenarioEngine.matchesWeeklyNear(
                schedule,
                iso,
                fire.get(Calendar.HOUR_OF_DAY),
                fire.get(Calendar.MINUTE)
            )
        )

        val action = "whatsapp|+33612345678|30 ou 45 ?"
        val spec = ScenarioEngine.parseMessageAction(action)
        assertNotNull(spec)
        assertEquals("whatsapp", spec!!.app)
        assertEquals("+33612345678", spec.target)
        assertEquals("30 ou 45 ?", spec.message)
        val uri = PreferredApps.conversationUri(spec.app, spec.target, spec.message)
        assertNotNull(uri)
        assertTrue(uri!!.startsWith("https://wa.me/33612345678?text="))
    }
}
