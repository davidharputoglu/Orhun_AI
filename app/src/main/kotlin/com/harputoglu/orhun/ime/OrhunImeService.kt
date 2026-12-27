package com.harputoglu.orhun.ime

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.HomeActivity
import com.harputoglu.orhun.ui.VoiceInputActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Clavier Android optionnel Orhun.
 * Les claviers natifs restent disponibles : l'utilisateur active ce clavier
 * dans les paramètres Android s'il le souhaite.
 *
 * Barre supérieure : IA (ouvre l'onglet Assistant), Vocal, Coller, Corriger, Traduire,
 * Capture (MediaProjection), thème (auto, clair, sombre, turquoise, vert, violet, contraste).
 * Corriger et Traduire utilisent le modèle local installé (aucune donnée n'est envoyée).
 * Bandeaux : contacts fréquents (répertoire + journal des contacts), historique local
 * des textes validés (effaçable) affiché quand le champ est vide, suggestions
 * orthographiques en direct (SpellCheckerSession) et continuation IA automatique
 * après une courte pause de frappe.
 * Appui long sur une lettre : variante turque (ç, ğ, ı, ö, ş, ü, â).
 */
class OrhunImeService : InputMethodService() {

    private companion object {
        const val DARK_ROOT_BG = 0xFF15171C.toInt()
        const val DARK_KEY_BG = 0xFF2A2F3A.toInt()
        const val DARK_SPECIAL_BG = 0xFF1F232B.toInt()
        const val DARK_ACCENT = 0xFF00897B.toInt()
        const val LIGHT_ROOT_BG = 0xFFECEFF4.toInt()
        const val LIGHT_KEY_BG = 0xFFFFFFFF.toInt()
        const val LIGHT_SPECIAL_BG = 0xFFD8DEE9.toInt()
        const val LIGHT_ACCENT = 0xFF00BFA5.toInt()
        const val LIGHT_TEXT = 0xFF1B1F27.toInt()
        const val PREFS_HISTORY = "ime_history"
        const val HISTORY_MAX = 30
        const val LIVE_DELAY_MS = 700L
        val THEME_ORDER = listOf("system", "light", "dark", "blue", "green", "violet", "high_contrast")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private var keyboardView: View? = null
    private var shift = false
    private var symbols = false
    private var repeatAction: (() -> Unit)? = null
    private var effectiveDark = true

    // Couleurs résolues selon le thème du clavier (préférence keyboardTheme).
    private var rootBg = DARK_ROOT_BG
    private var keyBg = DARK_KEY_BG
    private var specialBg = DARK_SPECIAL_BG
    private var accent = DARK_ACCENT
    private var textColor = Color.WHITE

    /** Noms proposés en puces : contacts du journal + répertoire (max 8). */
    private var contactNames: List<String> = emptyList()
    /** Textes validés récemment (max 30), stockés localement dans les préférences. */
    private var history: List<String> = emptyList()
    /** Texte saisi dans le champ courant (pour l'historique). */
    private val sessionText = StringBuilder()

    // Suggestion de continuation générée par le modèle local.
    private var aiSuggestion: String? = null
    private var aiSuggestionLoading = false
    private var aiSuggestionSource: String = ""
    private var suggestionJob: Job? = null

    // Correction orthographique en direct.
    private var spellSession: SpellCheckerSession? = null
    private var spellWord: String = ""
    private var spellRequestedWord: String = ""
    private var spellSuggestions: List<String> = emptyList()
    private var lastAutoSource: String = ""
    private var autoAssistRunnable: Runnable? = null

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
        loadSuggestionsAsync()
        scheduleLiveAssist()
        return view
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        symbols = false
        sessionText.setLength(0)
        clearAiSuggestionState()
        resetSpellState()
        lastAutoSource = ""
        val type = attribute?.inputType ?: 0
        shift = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            (type and (InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_CAP_WORDS)) != 0
        ScreenshotBridge.consumePending()?.let { (uri, path) ->
            handler.postDelayed({ insertCapturedImage(uri, path) }, 350L)
        }
        if (keyboardView != null) refresh()
        scheduleLiveAssist()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (oldSelStart != newSelStart || oldSelEnd != newSelEnd || candidatesStart != candidatesEnd) {
            scheduleLiveAssist()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        recordHistory(sessionText.toString())
        sessionText.setLength(0)
        clearAiSuggestionState()
        resetSpellState()
        cancelAutoAssist()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        cancelAutoAssist()
        handler.removeCallbacksAndMessages(null)
        runCatching { spellSession?.close() }
        spellSession = null
        ScreenshotBridge.listener = null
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
        applyTheme()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(rootBg)
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }
        root.addView(
            buildToolbar(),
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        buildContactStrip()?.let { strip ->
            root.addView(
                strip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        buildHistoryStrip()?.let { strip ->
            root.addView(
                strip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        buildSpellStrip()?.let { strip ->
            root.addView(
                strip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        buildAiSuggestionStrip()?.let { strip ->
            root.addView(
                strip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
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
        bar.addView(toolButton(getString(R.string.ime_tool_capture), false) { captureScreenshot() })
        bar.addView(toolButton(getString(R.string.sec2_wake_ime_suggest), false) { requestAiSuggestion() })
        bar.addView(
            toolButton(
                getString(themeLabelRes(UserPreferences(this).keyboardTheme)),
                false
            ) { toggleTheme() }
        )
        scroll.addView(bar)
        return scroll
    }

    // ---------- Thème du clavier ----------

    private fun palette(root: Int, key: Int, special: Int, accentColor: Int, text: Int) {
        rootBg = root
        keyBg = key
        specialBg = special
        accent = accentColor
        textColor = text
    }

    private fun applyTheme() {
        val prefs = UserPreferences(this)
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val theme = prefs.keyboardTheme
        effectiveDark = when (theme) {
            "light" -> false
            "dark" -> true
            "blue", "green", "violet", "high_contrast" -> true
            else -> night
        }
        when (theme) {
            "blue" -> palette(0xFF0B1F1C.toInt(), 0xFF1D4A42.toInt(), 0xFF12332E.toInt(), 0xFF00897B.toInt(), Color.WHITE)
            "green" -> palette(0xFF0B1F14.toInt(), 0xFF1D4A2F.toInt(), 0xFF12331F.toInt(), 0xFF2E7D32.toInt(), 0xFFE8F5E9.toInt())
            "violet" -> palette(0xFF1B1030.toInt(), 0xFF3A2466.toInt(), 0xFF261642.toInt(), 0xFF8E5CF7.toInt(), Color.WHITE)
            "high_contrast" -> palette(0xFF000000.toInt(), 0xFF1A1A1A.toInt(), 0xFF0D0D0D.toInt(), 0xFFFFD600.toInt(), Color.WHITE)
            "light" -> palette(LIGHT_ROOT_BG, LIGHT_KEY_BG, LIGHT_SPECIAL_BG, LIGHT_ACCENT, LIGHT_TEXT)
            else -> if (effectiveDark) {
                palette(DARK_ROOT_BG, DARK_KEY_BG, DARK_SPECIAL_BG, DARK_ACCENT, Color.WHITE)
            } else {
                palette(LIGHT_ROOT_BG, LIGHT_KEY_BG, LIGHT_SPECIAL_BG, LIGHT_ACCENT, LIGHT_TEXT)
            }
        }
    }

    private fun themeLabelRes(theme: String): Int = when (theme) {
        "light" -> R.string.ime2_theme_light
        "dark" -> R.string.ime2_theme_dark
        "blue" -> R.string.ime_theme_blue
        "green" -> R.string.ime_theme_green
        "violet" -> R.string.ime_theme_violet
        "high_contrast" -> R.string.ime_theme_high_contrast
        else -> R.string.ime_theme_system
    }

    private fun toggleTheme() {
        val prefs = UserPreferences(this)
        val current = prefs.keyboardTheme.lowercase()
        val index = THEME_ORDER.indexOf(current).let { if (it < 0) 0 else it }
        prefs.keyboardTheme = THEME_ORDER[(index + 1) % THEME_ORDER.size]
        refresh()
    }

    // ---------- Contacts fréquents et historique ----------

    private fun loadSuggestionsAsync() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                // Incognito : aucune suggestion issue de l'historique ou des contacts.
                if (UserPreferences(this@OrhunImeService).incognito) {
                    return@withContext (emptyList<String>() to emptyList<String>())
                }
                val names = LinkedHashSet<String>()
                // 1) Journal des contacts contactés (du plus récent au plus ancien).
                runCatching {
                    val logs = OrhunApp.database.contactLogDao().getAllLogs().first()
                    logs.sortedByDescending { it.timestamp }.forEach { log ->
                        val name = log.contactName.trim()
                        if (name.isNotEmpty()) names.add(name)
                    }
                }
                // 2) Répertoire de l'appareil si la permission est accordée.
                val granted = ContextCompat.checkSelfPermission(
                    this@OrhunImeService,
                    Manifest.permission.READ_CONTACTS
                ) == PackageManager.PERMISSION_GRANTED
                if (granted && names.size < 8) {
                    runCatching {
                        contentResolver.query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
                            null,
                            null,
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
                        )?.use { cursor ->
                            while (cursor.moveToNext() && names.size < 24) {
                                val name = cursor.getString(0)?.trim().orEmpty()
                                if (name.isNotEmpty() && name !in names) names.add(name)
                            }
                        }
                    }
                }
                names.take(8) to parseHistory()
            }
            contactNames = loaded.first
            history = loaded.second
            if (keyboardView != null) refresh()
        }
    }

    private fun parseHistory(): List<String> {
        val raw = UserPreferences(this).prefs.getString(PREFS_HISTORY, "").orEmpty()
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(HISTORY_MAX)
    }

    private fun recordHistory(text: String) {
        // Incognito : le texte saisi n'est pas enregistré.
        if (UserPreferences(this).incognito) return
        val clean = text.trim()
        if (clean.length < 2) return
        val updated = (listOf(clean) + parseHistory()).distinct().take(HISTORY_MAX)
        UserPreferences(this).prefs.edit().putString(PREFS_HISTORY, updated.joinToString("\n")).apply()
        history = updated
    }

    private fun clearHistory() {
        if (UserPreferences(this).incognito) {
            com.harputoglu.orhun.util.IncognitoWriteGate.notifyBlocked(this)
            return
        }
        UserPreferences(this).prefs.edit().remove(PREFS_HISTORY).apply()
        history = emptyList()
        refresh()
    }

    private fun suggestionChip(label: String, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.setTextColor(textColor)
        tv.textSize = 13f
        tv.gravity = Gravity.CENTER
        tv.maxLines = 1
        tv.setPadding(dp(12), dp(6), dp(12), dp(6))
        tv.background = rounded(specialBg, 14)
        tv.isClickable = true
        tv.isFocusable = false
        tv.setOnClickListener { onClick() }
        tv.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(3), dp(2), dp(3), dp(2)) }
        return tv
    }

    private fun buildContactStrip(): View? {
        if (contactNames.isEmpty()) return null
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), 0, dp(2), dp(2))
        }
        contactNames.forEach { name ->
            row.addView(suggestionChip(name) { commit(name) })
        }
        scroll.addView(row)
        return scroll
    }

    private fun buildHistoryStrip(): View? {
        if (history.isEmpty()) return null
        val fieldEmpty = sessionText.isEmpty() &&
            (currentInputConnection?.getTextBeforeCursor(1, 0).isNullOrEmpty())
        if (!fieldEmpty) return null
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), 0, dp(2), dp(2))
        }
        history.take(8).forEach { text ->
            row.addView(suggestionChip(text) { commit(text) })
        }
        row.addView(suggestionChip(getString(R.string.ime2_history_clear)) { clearHistory() })
        scroll.addView(row)
        return scroll
    }

    private fun clearAiSuggestionState() {
        suggestionJob?.cancel()
        suggestionJob = null
        aiSuggestionLoading = false
        aiSuggestion = null
        aiSuggestionSource = ""
    }

    // ---------- Correction orthographique et continuation en direct ----------

    private fun resetSpellState() {
        spellWord = ""
        spellRequestedWord = ""
        spellSuggestions = emptyList()
    }

    private fun cancelAutoAssist() {
        autoAssistRunnable?.let { handler.removeCallbacks(it) }
        autoAssistRunnable = null
    }

    /** Relance après une courte pause l'orthographe et la continuation IA (sans bouton). */
    private fun scheduleLiveAssist() {
        cancelAutoAssist()
        val runnable = Runnable { performLiveAssist() }
        autoAssistRunnable = runnable
        handler.postDelayed(runnable, LIVE_DELAY_MS)
    }

    private fun performLiveAssist() {
        autoAssistRunnable = null
        val prefs = UserPreferences(this)
        if (prefs.incognito) {
            val hadSpell = spellSuggestions.isNotEmpty()
            resetSpellState()
            if (hadSpell && keyboardView != null) refresh()
            return
        }
        requestSpellSuggestions()
        val source = currentInputConnection?.getTextBeforeCursor(2000, 0)?.toString().orEmpty().trim()
        if (source.length >= 3 && (source != lastAutoSource || aiSuggestion == null)) {
            lastAutoSource = source
            requestAiSuggestion(manual = false)
        }
    }

    private fun ensureSpellSession(): SpellCheckerSession? {
        spellSession?.let { return it }
        return runCatching {
            @Suppress("DEPRECATION")
            val tsm = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
            @Suppress("DEPRECATION")
            tsm?.newSpellCheckerSession(null, Locale.getDefault(), spellListener, true)
        }.getOrNull()?.also { spellSession = it }
    }

    @Suppress("DEPRECATION")
    private val spellListener = object : SpellCheckerSession.SpellCheckerSessionListener {
        override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
            val word = spellWord
            val list = results?.firstOrNull()?.let { info ->
                runCatching {
                    (0 until info.suggestionsCount).map { index -> info.getSuggestionAt(index) }
                }.getOrDefault(emptyList())
            }.orEmpty()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(word, ignoreCase = true) }
                .distinct()
                .take(4)
            handler.post {
                if (word != spellWord) return@post
                if (list != spellSuggestions) {
                    spellSuggestions = list
                    if (keyboardView != null) refresh()
                }
            }
        }

        override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {}
    }

    @Suppress("DEPRECATION")
    private fun requestSpellSuggestions() {
        val prefs = UserPreferences(this)
        if (prefs.incognito) {
            if (spellSuggestions.isNotEmpty()) {
                resetSpellState()
                if (keyboardView != null) refresh()
            }
            return
        }
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        val word = Regex("([\\p{L}][\\p{L}’'-]*)$").find(before)?.groupValues?.get(1).orEmpty()
        if (word.length < 2 || word.any { it.isDigit() }) {
            if (spellSuggestions.isNotEmpty()) {
                resetSpellState()
                if (keyboardView != null) refresh()
            }
            return
        }
        if (word == spellRequestedWord) return
        spellRequestedWord = word
        spellWord = word
        val session = ensureSpellSession()
        if (session == null) return
        runCatching { session.getSuggestions(TextInfo(word), 3) }
    }

    private fun replaceSpellWord(suggestion: String) {
        val ic = currentInputConnection ?: return
        val word = spellWord
        if (word.isNotEmpty()) {
            val before = ic.getTextBeforeCursor(word.length, 0)?.toString().orEmpty()
            if (before.equals(word, ignoreCase = true)) {
                ic.deleteSurroundingText(word.length, 0)
            }
        }
        resetSpellState()
        clearAiSuggestionState()
        ic.commitText(suggestion, 1)
        if (sessionText.length + suggestion.length <= 2000) sessionText.append(suggestion)
        if (keyboardView != null) refresh()
        scheduleLiveAssist()
    }

    private fun buildSpellStrip(): View? {
        if (spellSuggestions.isEmpty()) return null
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(2), dp(2))
        }
        val label = TextView(this).apply {
            text = getString(R.string.ime_spell_title)
            setTextColor(textColor)
            textSize = 12f
            setPadding(dp(4), 0, dp(4), 0)
        }
        row.addView(label)
        spellSuggestions.forEach { suggestion ->
            row.addView(suggestionChip(suggestion) { replaceSpellWord(suggestion) })
        }
        scroll.addView(row)
        return scroll
    }

    private fun cancelAiSuggestion(rebuild: Boolean) {
        val had = aiSuggestionLoading || aiSuggestion != null
        clearAiSuggestionState()
        if (rebuild && had && keyboardView != null) refresh()
    }

    private fun buildAiSuggestionStrip(): View? {
        if (UserPreferences(this).incognito) return null
        if (!aiSuggestionLoading && aiSuggestion.isNullOrBlank()) return null
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), 0, dp(2), dp(2))
        }
        if (aiSuggestionLoading) {
            row.addView(suggestionChip(getString(R.string.sec2_wake_ime_suggest_loading)) {})
        } else {
            val text = aiSuggestion.orEmpty()
            if (text.isNotEmpty()) {
                row.addView(suggestionChip(text) {
                    clearAiSuggestionState()
                    commit(text)
                    if (keyboardView != null) refresh()
                })
                row.addView(suggestionChip("✕") { cancelAiSuggestion(rebuild = true) })
            }
        }
        scroll.addView(row)
        return scroll
    }

    private fun requestAiSuggestion(manual: Boolean = true) {
        val prefs = UserPreferences(this)
        if (prefs.incognito) {
            if (manual) Toast.makeText(this, R.string.sec2_wake_ime_suggest_incognito, Toast.LENGTH_SHORT).show()
            return
        }
        val ic = currentInputConnection ?: return
        val source = ic.getTextBeforeCursor(2000, 0)?.toString().orEmpty().trim()
        if (source.length < 3) {
            if (manual) Toast.makeText(this, R.string.sec2_wake_ime_suggest_short, Toast.LENGTH_SHORT).show()
            return
        }
        val model = runCatching { LlmEngine.installedModel(this) }.getOrNull()
        if (model == null) {
            if (manual) Toast.makeText(this, R.string.ime_no_model, Toast.LENGTH_SHORT).show()
            return
        }
        suggestionJob?.cancel()
        aiSuggestion = null
        aiSuggestionSource = source
        aiSuggestionLoading = manual
        if (manual && keyboardView != null) refresh()
        val instruction = "Continue uniquement la phrase suivante dans la même langue, en une seule phrase courte, sans guillemets et sans répéter le début :"
        suggestionJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    LlmEngine.generate(
                        this@OrhunImeService,
                        listOf(ChatTurn("user", "$instruction\n$source")),
                        maxTokens = 40,
                        temperature = 0.5f
                    )
                }.getOrNull()
            }
            if (aiSuggestionSource != source || prefs.incognito) return@launch
            val rawResult = result?.text?.trim()?.lines()?.firstOrNull()?.trim()
                ?.trim('"', '`', '«', '»', '\'')?.trim()
            var continuation = rawResult.orEmpty()
            if (continuation.startsWith(source, ignoreCase = true)) {
                continuation = continuation.substring(source.length).trimStart()
            }
            aiSuggestionLoading = false
            if (continuation.isBlank()) {
                aiSuggestion = null
                if (manual) Toast.makeText(this@OrhunImeService, R.string.sec2_wake_ime_suggest_error, Toast.LENGTH_SHORT).show()
            } else {
                aiSuggestion = continuation.take(160)
            }
            if (keyboardView != null) refresh()
        }
    }

    private fun toolButton(label: String, highlight: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.setTextColor(textColor)
        tv.textSize = 13f
        tv.gravity = Gravity.CENTER
        tv.setPadding(dp(12), dp(7), dp(12), dp(7))
        tv.background = rounded(if (highlight) accent else specialBg, 14)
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
        bgColor: Int = keyBg,
        onClick: () -> Unit,
        onLongClick: (() -> Unit)? = null,
        onRepeat: (() -> Unit)? = null
    ): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.gravity = Gravity.CENTER
        tv.setTextColor(textColor)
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
                bgColor = if (shift) accent else specialBg,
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
                bgColor = specialBg,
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
                bgColor = specialBg,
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
        row.addView(makeKey(label = "↵", weight = 1.5f, bgColor = accent, onClick = { enter() }))
        return row
    }

    // ---------- Saisie ----------

    private fun commit(text: String) {
        val hadSuggestion = aiSuggestionLoading || aiSuggestion != null
        val hadSpell = spellSuggestions.isNotEmpty()
        clearAiSuggestionState()
        resetSpellState()
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        if (sessionText.length + text.length <= 2000) sessionText.append(text)
        var refreshed = false
        if (!symbols && text.length == 1 && text[0].isLetter()) {
            val before = ic.getTextBeforeCursor(3, 0)?.toString().orEmpty()
            val last = before.trimEnd().lastOrNull()
            val autoShift = last == null || last == '.' || last == '!' || last == '?' || last == '\n'
            if (autoShift != shift) {
                shift = autoShift
                refresh()
                refreshed = true
            }
        }
        if ((hadSuggestion || hadSpell) && !refreshed && keyboardView != null) refresh()
        scheduleLiveAssist()
    }

    private fun deleteBack() {
        val hadSuggestion = aiSuggestionLoading || aiSuggestion != null
        val hadSpell = spellSuggestions.isNotEmpty()
        clearAiSuggestionState()
        resetSpellState()
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) {
            ic.deleteSurroundingText(1, 0)
            if (sessionText.isNotEmpty()) sessionText.setLength(sessionText.length - 1)
        } else {
            ic.commitText("", 1)
        }
        if ((hadSuggestion || hadSpell) && keyboardView != null) refresh()
        scheduleLiveAssist()
    }

    private fun enter() {
        val hadSuggestion = aiSuggestionLoading || aiSuggestion != null
        val hadSpell = spellSuggestions.isNotEmpty()
        clearAiSuggestionState()
        resetSpellState()
        recordHistory(sessionText.toString())
        sessionText.setLength(0)
        if ((hadSuggestion || hadSpell) && keyboardView != null) refresh()
        if (!sendDefaultEditorAction(true)) {
            currentInputConnection?.commitText("\n", 1)
        }
        scheduleLiveAssist()
    }

    private fun pasteClipboard() {
        val hadSuggestion = aiSuggestionLoading || aiSuggestion != null
        val hadSpell = spellSuggestions.isNotEmpty()
        clearAiSuggestionState()
        resetSpellState()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
        if (text.isNotEmpty()) {
            currentInputConnection?.commitText(text, 1)
            if (sessionText.length + text.length <= 2000) sessionText.append(text)
        }
        if ((hadSuggestion || hadSpell) && keyboardView != null) refresh()
        scheduleLiveAssist()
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

    // ---------- Capture d'écran depuis le clavier ----------

    private fun captureScreenshot() {
        if (UserPreferences(this).incognito) {
            Toast.makeText(this, R.string.ime_capture_incognito, Toast.LENGTH_SHORT).show()
            return
        }
        ScreenshotBridge.listener = { uri, path -> insertCapturedImage(uri, path) }
        val intent = Intent(this, ScreenshotCaptureActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { startActivity(intent) }.onFailure {
            ScreenshotBridge.listener = null
            Toast.makeText(this, R.string.ime_capture_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun insertCapturedImage(uri: Uri?, path: String) {
        if (path.isBlank()) {
            Toast.makeText(this, R.string.ime_capture_failed, Toast.LENGTH_LONG).show()
            return
        }
        val file = File(path)
        val contentUri = uri ?: runCatching {
            FileProvider.getUriForFile(this, "$packageName.files", file)
        }.getOrNull()
        val ic = currentInputConnection
        var inserted = false
        if (ic != null && contentUri != null) {
            inserted = runCatching {
                val info = InputContentInfo(
                    contentUri,
                    ClipDescription(getString(R.string.ime_capture_channel), arrayOf("image/png")),
                    null
                )
                ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
            }.getOrDefault(false)
        }
        if (inserted) {
            Toast.makeText(this, R.string.ime_capture_inserted, Toast.LENGTH_SHORT).show()
            scheduleLiveAssist()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val copiedImage = contentUri != null && runCatching {
            val clip = ClipData.newUri(contentResolver, getString(R.string.ime_capture_channel), contentUri)
            cm?.setPrimaryClip(clip)
            true
        }.getOrDefault(false)
        if (!copiedImage) {
            runCatching { cm?.setPrimaryClip(ClipData.newPlainText(getString(R.string.ime_capture_channel), path)) }
        }
        val message = if (copiedImage) {
            getString(R.string.ime_capture_copied, path)
        } else {
            getString(R.string.ime_capture_saved_path, path)
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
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
            sessionText.setLength(0)
            if (raw.length <= 2000) sessionText.append(raw)
            resetSpellState()
            clearAiSuggestionState()
            if (keyboardView != null) refresh()
            scheduleLiveAssist()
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
