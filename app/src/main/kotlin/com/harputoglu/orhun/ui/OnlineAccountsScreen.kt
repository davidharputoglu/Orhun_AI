package com.harputoglu.orhun.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.AiErrors
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.ai.OnlineOAuth
import com.harputoglu.orhun.ai.OnlineService
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.net.Http
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Écran « Mes comptes » : plusieurs comptes (clés API) chez le même fournisseur,
 * choix du compte utilisé par défaut, ajout, modification et suppression.
 * Toutes les clés restent chiffrées sur ce téléphone.
 */
@Composable
fun OnlineAccountsScreen(
    prefs: UserPreferences,
    onClose: () -> Unit,
    onChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val services = remember(version) { OnlineLlm.loadServices(context) }
    val selected = remember(version) { OnlineLlm.selectedServiceId(context) }
    val allowLocalHttp = remember(version) { OnlineLlm.isLocalHttpAllowed(context) }
    var message by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<OnlineService?>(null) }

    // Formulaire d'ajout ou de modification.
    var formProvider by remember { mutableStateOf("qwen") }
    var formName by remember { mutableStateOf("") }
    var formKey by remember { mutableStateOf("") }
    var formEndpoint by remember { mutableStateOf("") }
    var formModel by remember { mutableStateOf("") }
    var formAdvanced by remember { mutableStateOf(false) }
    var formMessage by remember { mutableStateOf("") }
    var formMessageIsError by remember { mutableStateOf(false) }
    var providerMenu by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsMenu by remember { mutableStateOf(false) }
    var modelsBusy by remember { mutableStateOf(false) }
    var keyBusy by remember { mutableStateOf(false) }
    var oauthBusy by remember { mutableStateOf(false) }
    var oauthJob by remember { mutableStateOf<Job?>(null) }

    fun cancelOAuth() {
        oauthJob?.cancel()
        oauthJob = null
        oauthBusy = false
    }

    fun showFormError(text: String) {
        formMessage = text
        formMessageIsError = true
    }

    fun showFormStatus(text: String) {
        formMessage = text
        formMessageIsError = false
    }

    fun clearFormMessage() {
        formMessage = ""
        formMessageIsError = false
    }

    fun onlineErrorText(error: Throwable?): String =
        context.getString(AiErrors.messageRes(GenerateResult("", errorCode = OnlineLlm.failureCode(error))))

    fun openAdd() {
        cancelOAuth()
        val def = OnlineLlm.defaultService("qwen")
        formProvider = def.id
        formName = ""
        formKey = ""
        formEndpoint = def.endpoint
        formModel = def.model
        formAdvanced = false
        providerMenu = false
        models = emptyList()
        modelsMenu = false
        modelsBusy = false
        keyBusy = false
        clearFormMessage()
        editingId = null
        adding = true
        message = ""
    }

    fun openEdit(account: OnlineService) {
        cancelOAuth()
        val provider = OnlineLlm.providerOf(account)
        val def = OnlineLlm.defaultService(provider)
        formProvider = def.id
        formName = account.name
        formKey = account.apiKey
        formEndpoint = account.endpoint.ifBlank { def.endpoint }
        formModel = account.model
        formAdvanced = false
        providerMenu = false
        models = emptyList()
        modelsMenu = false
        modelsBusy = false
        keyBusy = false
        clearFormMessage()
        editingId = account.id
        adding = false
        message = ""
    }

    fun closeForm() {
        cancelOAuth()
        adding = false
        editingId = null
        providerMenu = false
        modelsMenu = false
        models = emptyList()
        keyBusy = false
        clearFormMessage()
    }

    fun formService(): OnlineService {
        val id = editingId ?: OnlineLlm.newAccountId(formProvider, services.map { it.id })
        return OnlineService(
            id = id,
            label = OnlineLlm.accountLabel(formProvider, formName),
            endpoint = formEndpoint.trim(),
            model = formModel.trim(),
            apiKey = formKey.trim(),
            provider = formProvider,
            name = formName.trim()
        )
    }

    fun startKeyTest() {
        when {
            prefs.incognito -> showFormError(context.getString(R.string.finsearch_blocked))
            OnlineLlm.preset(formProvider)?.requiresKey == true && formKey.isBlank() ->
                showFormError(context.getString(R.string.online_service_key_needed))
            !OnlineLlm.isUrlAllowed(formEndpoint, allowLocalHttp) ->
                showFormError(context.getString(R.string.online_http_blocked))
            !OnlineLlm.canUseInternet(context, prefs) ->
                showFormError(context.getString(R.string.ai_error_online_disabled))
            else -> {
                keyBusy = true
                clearFormMessage()
                scope.launch {
                    try {
                        val res = OnlineLlm.testKey(context, formService())
                        res.onSuccess {
                            showFormStatus(context.getString(R.string.online_key_valid))
                        }.onFailure { error ->
                            showFormError(onlineErrorText(error))
                        }
                    } finally {
                        keyBusy = false
                    }
                }
            }
        }
    }

    fun startOAuth() {
        if (prefs.incognito) {
            showFormError(context.getString(R.string.finsearch_blocked))
            return
        }
        if (oauthBusy) return
        if (!OnlineLlm.canUseInternet(context, prefs)) {
            showFormError(context.getString(R.string.ai_error_online_disabled))
            return
        }
        if (Http.quotaExceeded()) {
            showFormError(context.getString(R.string.ai_error_online_quota))
            return
        }
        clearFormMessage()
        oauthBusy = true
        oauthJob = scope.launch {
            try {
                val result = OnlineOAuth.signInWithOpenRouter(context) { url ->
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        true
                    } catch (e: Exception) {
                        false
                    }
                }
                result.onSuccess { key ->
                    formKey = key
                    showFormStatus(context.getString(R.string.online_oauth_done))
                }.onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    showFormError(context.getString(R.string.online_oauth_failed))
                }
            } finally {
                oauthBusy = false
                oauthJob = null
            }
        }
    }

    fun chooseAccount(id: String) {
        if (prefs.incognito) {
            message = context.getString(R.string.finsearch_blocked)
            return
        }
        OnlineLlm.setSelectedServiceId(context, id)
        message = ""
        version++
        onChanged()
    }

    fun saveForm() {
        if (prefs.incognito) {
            showFormError(context.getString(R.string.finsearch_blocked))
            return
        }
        val preset = OnlineLlm.preset(formProvider)
        val current = OnlineLlm.normalizeService(formService())
        when {
            preset?.requiresKey == true && current.apiKey.isBlank() -> {
                showFormError(context.getString(R.string.online_service_key_needed))
                return
            }
            OnlineLlm.endpointUrl(current.endpoint).isEmpty() || current.model.isBlank() -> {
                showFormError(context.getString(R.string.finsearch_online_unconfigured))
                return
            }
            !OnlineLlm.isUrlAllowed(current.endpoint, allowLocalHttp) -> {
                showFormError(context.getString(R.string.online_http_blocked))
                return
            }
        }
        val existing = OnlineLlm.loadServices(context)
        val accountId = editingId ?: OnlineLlm.newAccountId(formProvider, existing.map { it.id })
        val toSave = OnlineLlm.normalizeService(
            current.copy(
                id = accountId,
                label = OnlineLlm.accountLabel(formProvider, formName),
                provider = formProvider,
                name = formName.trim()
            )
        )
        val nextList = if (editingId != null) {
            existing.map { if (it.id == editingId) toSave else it }
        } else {
            existing + toSave
        }
        var nextSelection = OnlineLlm.selectedServiceId(context)
        if (nextSelection != OnlineLlm.AUTO_ID && nextList.none { it.id == nextSelection }) {
            nextSelection = OnlineLlm.AUTO_ID
        }
        if (!OnlineLlm.saveServices(context, nextList, nextSelection)) {
            showFormError(context.getString(R.string.finsearch_save_failed))
            return
        }
        closeForm()
        message = context.getString(R.string.online_accounts_saved)
        version++
        onChanged()
    }

    fun deleteAccount(account: OnlineService) {
        deleting = null
        if (prefs.incognito) {
            message = context.getString(R.string.finsearch_blocked)
            return
        }
        val remaining = OnlineLlm.loadServices(context).filter { it.id != account.id }
        var nextSelection = OnlineLlm.selectedServiceId(context)
        if (nextSelection == account.id) nextSelection = OnlineLlm.AUTO_ID
        if (!OnlineLlm.saveServices(context, remaining, nextSelection)) {
            message = context.getString(R.string.finsearch_save_failed)
            return
        }
        if (editingId == account.id) closeForm()
        message = context.getString(R.string.online_accounts_deleted)
        version++
        onChanged()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
                Text(
                    text = stringResource(R.string.online_accounts_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = stringResource(R.string.online_accounts_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            // Choix Automatique : Orhun prend un compte prêt selon la question.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !prefs.incognito) { chooseAccount(OnlineLlm.AUTO_ID) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected == OnlineLlm.AUTO_ID || selected.isBlank(),
                        onClick = { chooseAccount(OnlineLlm.AUTO_ID) },
                        enabled = !prefs.incognito
                    )
                    Column(modifier = Modifier.padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.online_auto),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.online_accounts_auto_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (services.isEmpty()) {
                Text(
                    text = stringResource(R.string.online_accounts_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            services.forEach { account ->
                val provider = OnlineLlm.providerOf(account)
                val providerLabel = OnlineLlm.preset(provider)?.label ?: provider
                val isSelected = selected == account.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !prefs.incognito) { chooseAccount(account.id) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { chooseAccount(account.id) },
                                enabled = !prefs.incognito
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(
                                    text = account.label.ifBlank { OnlineLlm.accountLabel(provider, account.name) },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "$providerLabel · ${account.model}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { openEdit(account) }, enabled = !prefs.incognito) {
                                Text(stringResource(R.string.online_accounts_edit))
                            }
                            TextButton(onClick = { deleting = account }, enabled = !prefs.incognito) {
                                Text(stringResource(R.string.action_delete))
                            }
                        }
                    }
                }
            }

            if (!adding && editingId == null) {
                Button(onClick = { openAdd() }, enabled = !prefs.incognito) {
                    Text(stringResource(R.string.online_accounts_add))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (adding || editingId != null) {
        Dialog(
            onDismissRequest = { if (!oauthBusy && !modelsBusy && !keyBusy) closeForm() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f),
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (editingId != null) R.string.online_accounts_edit_title
                                    else R.string.online_accounts_add
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { if (!oauthBusy && !modelsBusy && !keyBusy) closeForm() }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_cancel)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.online_simple_provider),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Box {
                                TextButton(onClick = { providerMenu = true }, enabled = !prefs.incognito) {
                                    Text(
                                        OnlineLlm.preset(formProvider)?.label
                                            ?: stringResource(R.string.online_simple_custom)
                                    )
                                }
                                DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                                    OnlineLlm.PRESETS.forEach { provider ->
                                        DropdownMenuItem(
                                            text = { Text(provider.label) },
                                            onClick = {
                                                providerMenu = false
                                                cancelOAuth()
                                                formProvider = provider.id
                                                val def = OnlineLlm.defaultService(provider.id)
                                                formEndpoint = def.endpoint
                                                formModel = def.model
                                                formAdvanced = false
                                                models = emptyList()
                                                modelsMenu = false
                                                clearFormMessage()
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = formName,
                                onValueChange = { formName = it.take(40) },
                                label = { Text(stringResource(R.string.online_accounts_name)) },
                                singleLine = true,
                                enabled = !prefs.incognito,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.online_simple_key_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = formKey,
                                onValueChange = {
                                    formKey = it.trim().take(300)
                                    if (formMessage.isNotBlank()) clearFormMessage()
                                },
                                label = { Text(stringResource(R.string.online_simple_key)) },
                                singleLine = true,
                                enabled = !prefs.incognito,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (OnlineLlm.preset(formProvider)?.requiresKey != false || formKey.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { startKeyTest() },
                                    enabled = !prefs.incognito && !keyBusy && !modelsBusy && !oauthBusy,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (keyBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(stringResource(R.string.online_test_key))
                                }
                            }
                            if (OnlineLlm.preset(formProvider)?.oauth == true) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.online_oauth_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = { startOAuth() },
                                    enabled = !prefs.incognito && !oauthBusy,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (oauthBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(stringResource(R.string.online_oauth_signin))
                                }
                                if (oauthBusy) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stringResource(R.string.online_oauth_wait),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { cancelOAuth() }) {
                                            Text(stringResource(R.string.action_cancel))
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = formEndpoint,
                                onValueChange = { formEndpoint = it.take(200) },
                                label = { Text(stringResource(R.string.finsearch_online_url)) },
                                singleLine = true,
                                enabled = !prefs.incognito && (formAdvanced || formProvider == "custom"),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = formModel,
                                    onValueChange = { formModel = it.take(120) },
                                    label = { Text(stringResource(R.string.finsearch_online_model)) },
                                    singleLine = true,
                                    enabled = !prefs.incognito,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Box {
                                    TextButton(
                                        onClick = {
                                            when {
                                                prefs.incognito -> showFormError(context.getString(R.string.finsearch_blocked))
                                                OnlineLlm.preset(formProvider)?.requiresKey == true && formKey.isBlank() ->
                                                    showFormError(context.getString(R.string.online_service_key_needed))
                                                !OnlineLlm.isUrlAllowed(formEndpoint, allowLocalHttp) ->
                                                    showFormError(context.getString(R.string.online_http_blocked))
                                                !OnlineLlm.canUseInternet(context, prefs) ->
                                                    showFormError(context.getString(R.string.ai_error_online_disabled))
                                                else -> {
                                                    modelsBusy = true
                                                    clearFormMessage()
                                                    scope.launch {
                                                        try {
                                                            val res = OnlineLlm.listModels(context, formService())
                                                            res.onSuccess { list ->
                                                                models = list
                                                                modelsMenu = true
                                                            }.onFailure { error ->
                                                                models = emptyList()
                                                                showFormError(onlineErrorText(error))
                                                            }
                                                        } finally {
                                                            modelsBusy = false
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !prefs.incognito && !modelsBusy && !keyBusy && !oauthBusy
                                    ) {
                                        if (modelsBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Text(stringResource(R.string.online_choose_model))
                                        }
                                    }
                                    DropdownMenu(expanded = modelsMenu, onDismissRequest = { modelsMenu = false }) {
                                        models.forEach { modelId ->
                                            DropdownMenuItem(
                                                text = { Text(modelId) },
                                                onClick = {
                                                    formModel = modelId
                                                    modelsMenu = false
                                                    clearFormMessage()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp,
                            shadowElevation = 6.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                if (formMessage.isNotBlank()) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (formMessageIsError) {
                                            MaterialTheme.colorScheme.errorContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                        contentColor = if (formMessageIsError) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    ) {
                                        Text(
                                            text = formMessage,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                if (formProvider != "custom") {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        TextButton(
                                            onClick = { formAdvanced = !formAdvanced },
                                            enabled = !prefs.incognito
                                        ) {
                                            Text(
                                                if (formAdvanced) stringResource(R.string.online_simple_advanced_hide)
                                                else stringResource(R.string.online_simple_advanced)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { closeForm() },
                                        enabled = !prefs.incognito,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.action_cancel))
                                    }
                                    Button(
                                        onClick = { saveForm() },
                                        enabled = !prefs.incognito,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.finsearch_save), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.online_accounts_delete_title)) },
            text = { Text(stringResource(R.string.online_accounts_delete_note)) },
            confirmButton = {
                TextButton(onClick = { deleteAccount(target) }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
