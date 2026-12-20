package com.harputoglu.orhun.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.VoiceInputActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Clavier Android optionnel Orhun.
 * Les claviers natifs restent disponibles : l'utilisateur active ce clavier
 * dans les paramètres Android s'il le souhaite.
 *
 * Barre supérieure : IA (ouvre l'onglet Assistant), Vocal, Coller, Corriger, Traduire.
 * Corriger et Traduire utilisent le modèle local installé (aucune donnée n'est envoyée).
 * Appui long sur une lettre : variante turque (ç, ğ, ı, ö, ş, ü, â).
 */
class OrhunImeService : InputMethodService() {

    private companion object {
        const val ROOT_BG = 0xFF15171C.toInt()
        const val KEY_BG = 0xFF2A2F3A.toInt()
        const val SPECIAL_BG = 0xFF1F232B.toInt()
        const val ACCENT = 0xFF2979FF.toInt()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private var keyboardView: View? = null
    private var shift = false
    private var symbols = false
    private var repeatAction: (() -> Unit)? = null

    private val repeatRunnable = object : Runnable {
        override fun run() {
            repeatAction?.invoke()
            handler.postDelayed(this, 80)
        }
    }

    /** Variantes accessibles par appui long : lettres turques. */
    private val longPressVariants = mapOf(
        "a" to "â",
        "c" to "ç",
        "g" to "ğ",
        "i" to "ı",
        "o" to "ö",
        "s" to "ş",
        "u" to "ü"
    )

    override fun onCreateInputView(): View {
        val view = buildKeyboard()
        keyboardView = view
        return view
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        symbols = false
        val type = attribute?.inputType ?: 0
        shift = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            (type and (InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_CAP_WORDS)) != 0
        if (keyboardView != null) refresh()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        keyboardView = null
        super.onDestroy()
    }

    // ---------- Construction du clavier ----------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun refresh() {
        val view = buildKeyboard()
        keyboardView = view
        setInputView(view)
    }

    private fun buildKeyboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ROOT_BG)
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }
        root.addView(
            buildToolbar(),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        val rows = if (symbols) symbolRows() else letterRows()
        for (row in rows) {
            root.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        return root
    }

    private fun buildToolbar(): View {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), 0, dp(2), dp(2))
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        bar.addView(toolButton(getString(R.string.ime_tool_ai), true) { openHome(HomeActivity.TAB_AI) })
        bar.addView(toolButton(getString(R.string.ime_tool_voice), false) { openVoice() })
        bar.addView(toolButton(getString(R.string.ime_tool_paste), false) { pasteClipboard() })
        bar.addView(toolButton(getString(R.string.ime_tool_fix), false) { aiTransform(correct = true) })
        bar.addView(toolButton(getString(R.string.ime_tool_translate), false) { aiTransform(correct = false) })
        scroll.addView(bar)
        return scroll
    }

    private fun toolButton(label: String, accent: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.setTextColor(Color.WHITE)
        tv.textSize = 13f
        tv.gravity = Gravity.CENTER
        tv.setPadding(dp(12), dp(7), dp(12), dp(7))
        tv.background = rounded(if (accent) ACCENT else SPECIAL_BG, 14)
        tv.isClickable = true
        tv.isFocusable = false
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(3), dp(2), dp(3), dp(2)) }
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun makeKey(
        label: String,
        weight: Float = 1f,
        heightDp: Int = 46,
        textSizeSp: Float = 17f,
        bgColor: Int = KEY_BG,
        onClick: () -> Unit,
        onLongClick: (() -> Unit)? = null,
        onRepeat: (() -> Unit)? = null
    ): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.gravity = Gravity.CENTER
        tv.setTextColor(Color.WHITE)
        tv.textSize = textSizeSp
        tv.isClickable = true
        tv.isFocusable = false
        tv.includeFontPadding = false
        tv.background = rounded(bgColor, 8)
        tv.layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        if (onRepeat != null) {
            tv.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.alpha = 0.6f
                        repeatAction = onRepeat
                        onRepeat()
                        handler.postDelayed(repeatRunnable, 400)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.alpha = 1f
                        handler.removeCallbacks(repeatRunnable)
                        true
                    }
                    else -> false
                }
            }
        } else {
            tv.setOnClickListener { onClick() }
            if (onLongClick != null) {
                tv.setOnLongClickListener {
                    onLongClick()
                    true
                }
            }
        }
        return tv
    }

    /** Majuscule correcte pour les lettres turques (i → İ, ı → I). */
    private fun display(base: String): String {
        if (!shift) return base
        return when (base) {
            "i" -> "İ"
            "ı" -> "I"
            else -> base.uppercase()
        }
    }

    private fun addLetterKey(row: LinearLayout, base: String) {
        val variant = longPressVariants[base]
        row.addView(
            makeKey(
                label = display(base),
                onClick = { commit(display(base)) },
                onLongClick = if (variant != null) {
                    { commit(display(variant)) }
                } else {
                    null
                }
            )
        )
    }

    private fun letterRows(): List<LinearLayout> {
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (ch in "qwertyuiop") addLetterKey(row1, ch.toString())

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), 0)
        }
        for (ch in "asdfghjkl") addLetterKey(row2, ch.toString())

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(
            makeKey(
                label = "⇧",
                weight = 1.4f,
                bgColor = if (shift) ACCENT else SPECIAL_BG,
                onClick = {
                    shift = !shift
                    refresh()
                }
            )
        )
        for (ch in "zxcvbnm") addLetterKey(row3, ch.toString())
        row3.addView(
            makeKey(
                label = "⌫",
                weight = 1.4f,
                bgColor = SPECIAL_BG,
                onClick = {},
                onRepeat = { deleteBack() }
            )
        )

        return listOf(row1, row2, row3, bottomRow("?123", toSymbols = true))
    }

    private fun symbolRows(): List<LinearLayout> {
        val row1 = symbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"))
        val row2 = symbolRow(listOf("@", "#", "$", "%", "&", "*", "-", "+", "(", ")"))
        val row3 = symbolRow(listOf("=", "/", "\"", "'", ":", ";", "!", "?", "_", "%"))
        return listOf(row1, row2, row3, bottomRow("ABC", toSymbols = false))
    }

    private fun symbolRow(items: List<String>): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (s in items) {
            row.addView(makeKey(label = s, onClick = { commit(s) }))
        }
        return row
    }

    private fun bottomRow(modeLabel: String, toSymbols: Boolean): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(
            makeKey(
                label = modeLabel,
                weight = 1.5f,
                textSizeSp = 14f,
                bgColor = SPECIAL_BG,
                onClick = {
                    symbols = toSymbols
                    shift = false
                    refresh()
                }
            )
        )
        row.addView(makeKey(label = ",", weight = 1f, onClick = { commit(",") }))
        row.addView(
            makeKey(
                label = getString(R.string.ime_space),
                weight = 4f,
                textSizeSp = 14f,
                onClick = { commit(" ") }
            )
        )
        row.addView(makeKey(label = ".", weight = 1f, onClick = { commit(".") }))
        row.addView(makeKey(label = "↵", weight = 1.5f, bgColor = ACCENT, onClick = { enter() }))
        return row
    }

    // ---------- Saisie ----------

    private fun commit(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        if (!symbols && text.length == 1 && text[0].isLetter()) {
            val before = ic.getTextBeforeCursor(3, 0)?.toString().orEmpty()
            val last = before.trimEnd().lastOrNull()
            val autoShift = last == null || last == '.' || last == '!' || last == '?' || last == '\n'
            if (autoShift != shift) {
                shift = autoShift
                refresh()
            }
        }
    }

    private fun deleteBack() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) {
            ic.deleteSurroundingText(1, 0)
        } else {
            ic.commitText("", 1)
        }
    }

    private fun enter() {
        if (!sendDefaultEditorAction(true)) {
            currentInputConnection?.commitText("\n", 1)
        }
    }

    private fun pasteClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
        if (text.isNotEmpty()) currentInputConnection?.commitText(text, 1)
    }

    private fun openHome(tab: String) {
        val intent = Intent(this, HomeActivity::class.java).apply {
            putExtra(HomeActivity.EXTRA_TAB, tab)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun openVoice() {
        val intent = Intent(this, VoiceInputActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }

    // ---------- Correction et traduction hors ligne ----------

    private fun aiTransform(correct: Boolean) {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val beforeRaw = if (selected.isNotBlank()) "" else ic.getTextBeforeCursor(4096, 0)?.toString().orEmpty()
        val source = if (selected.isNotBlank()) selected else beforeRaw.trim()
        if (source.isBlank()) {
            Toast.makeText(this, R.string.ime_no_text, Toast.LENGTH_SHORT).show()
            return
        }
        val model = runCatching { LlmEngine.installedModel(this) }.getOrNull()
        if (model == null) {
            Toast.makeText(this, R.string.ime_no_model, Toast.LENGTH_SHORT).show()
            return
        }
        val prefs = UserPreferences(this)
        val targetName = languageName(prefs.translateLang)
        val instruction = if (correct) {
            "Corrige uniquement l’orthographe et la grammaire du texte suivant, sans commentaire et sans guillemets. Renvoie seulement le texte corrigé :"
        } else {
            "Traduis uniquement le texte suivant en $targetName, sans commentaire et sans guillemets. Renvoie seulement la traduction :"
        }
        val replaceText = if (selected.isNotBlank()) selected else beforeRaw
        Toast.makeText(this, R.string.ime_working, Toast.LENGTH_SHORT).show()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    LlmEngine.generate(
                        this@OrhunImeService,
                        listOf(ChatTurn("user", "$instruction\n$source")),
                        maxTokens = 256,
                        temperature = 0.2f
                    )
                }.getOrNull()
            }
            val raw = result?.text?.trim()?.trim('"', '`', '«', '»', '\'')?.trim()
            if (raw.isNullOrEmpty()) {
                Toast.makeText(this@OrhunImeService, R.string.ime_error, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val current = currentInputConnection
            if (current == null) {
                Toast.makeText(this@OrhunImeService, R.string.ime_error, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val tail = current.getTextBeforeCursor(replaceText.length, 0)?.toString().orEmpty()
            if (replaceText.isNotEmpty() && tail == replaceText) {
                current.deleteSurroundingText(replaceText.length, 0)
            }
            current.commitText(raw, 1)
        }
    }

    private fun languageName(code: String): String = when (code) {
        "fr" -> "français"
        "en" -> "anglais"
        "tr" -> "turc"
        "az" -> "azéri"
        "kk" -> "kazakh"
        "uz" -> "ouzbek"
        "tk" -> "turkmène"
        "ky" -> "kirghize"
        "tt" -> "tatar"
        "ba" -> "bachkir"
        "ug" -> "ouïghour"
        "sah" -> "iakoute"
        "crh" -> "tatar de Crimée"
        "gag" -> "gagaouze"
        "ar" -> "arabe"
        "ru" -> "russe"
        "de" -> "allemand"
        "es" -> "espagnol"
        "it" -> "italien"
        "pt" -> "portugais"
        "zh" -> "chinois"
        "ja" -> "japonais"
        "ko" -> "coréen"
        "hi" -> "hindi"
        else -> code
    }
}
