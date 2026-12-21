package com.harputoglu.orhun.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reçoit une image ou une capture d'écran partagée vers Orhun (ACTION_SEND, type image).
 * L'image est copiée dans le dossier privé des notes et une nouvelle note est créée
 * dans le profil actif. L'onglet Notes est ensuite ouvert.
 */
class NoteShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent
        val uri: Uri? = if (shared?.action == Intent.ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                shared.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                shared.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
        } else {
            null
        }
        if (uri == null) {
            Toast.makeText(applicationContext, R.string.notes2_image_failed, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val sharedTitle = shared?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val app = applicationContext
        val prefs = UserPreferences(app)
        if (prefs.incognito) {
            Toast.makeText(app, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) { copyImageToNoteDir(app, uri) }
            if (name == null) {
                Toast.makeText(app, R.string.notes2_image_failed, Toast.LENGTH_SHORT).show()
            } else {
                val title = sharedTitle.take(60).ifBlank { app.getString(R.string.notes2_shared_image_title) }
                withContext(Dispatchers.IO) {
                    runCatching {
                        OrhunApp.database.noteDao().insertNote(
                            NoteEntity(
                                title = title,
                                content = "",
                                imagePaths = name,
                                profileId = prefs.activeProfileId
                            )
                        )
                    }
                }
                Toast.makeText(app, R.string.notes2_image_shared, Toast.LENGTH_SHORT).show()
                val open = Intent(app, HomeActivity::class.java).apply {
                    putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_NOTES)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                runCatching { startActivity(open) }
            }
            finish()
        }
    }
}
