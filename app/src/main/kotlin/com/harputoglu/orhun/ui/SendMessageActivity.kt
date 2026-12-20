package com.harputoglu.orhun.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.MessageSender

/**
 * Petite activité invisible lancée par la notification d'un message programmé :
 * ouvre WhatsApp ou SMS sur la conversation avec le texte pré-rempli, puis se ferme.
 */
class SendMessageActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = intent.getStringExtra(EXTRA_APP).orEmpty()
        val number = intent.getStringExtra(EXTRA_NUMBER).orEmpty()
        val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
        val opened = MessageSender.open(this, app, number, message)
        if (!opened) {
            Toast.makeText(
                this,
                getString(R.string.sched_msg_open_failed, MessageSender.appLabel(app)),
                Toast.LENGTH_LONG
            ).show()
        }
        finish()
    }

    companion object {
        const val EXTRA_APP = "msg_app"
        const val EXTRA_NUMBER = "msg_number"
        const val EXTRA_MESSAGE = "msg_text"
    }
}
