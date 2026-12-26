package com.bondhu.agent.ui.providers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.provider.ProviderConfig
import com.bondhu.agent.data.provider.ProviderId
import com.bondhu.agent.data.provider.ProviderRegistry
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface TestResult {
    data class Success(val reply: String) : TestResult
    data class Failure(val message: String) : TestResult
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProvidersScreen(
    settings: AppSettings,
    repository: SettingsRepository
) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val secureStore = container.secureKeyStore
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    val selected = settings.provider
    var keyInput by remember(selected) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var modelInput by remember(selected, settings.modelFor(selected)) {
        mutableStateOf(settings.modelFor(selected))
    }
    var baseUrlInput by remember(selected, settings.baseUrlFor(selected)) {
        mutableStateOf(settings.baseUrlFor(selected))
    }
    var savedFlash by remember { mutableStateOf(false) }
    var saveError by remember(selected) { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TestResult?>(null) }
    // The screen reads the key from storage into state, so the pill and the test
    // button always use the same value the store just returned.
    var savedKey by remember(selected) { mutableStateOf(secureStore.key(selected)) }
    val hasSavedKey = savedKey.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.providers_current))
                Text(
                    text = stringResource(R.string.providers_default_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProviderId.entries.forEach { provider ->
                        FilterChip(
                            selected = provider == selected,
                            onClick = { scope.launch { repository.setProvider(provider) } },
                            label = { Text(provider.label) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(
                        text = stringResource(R.string.providers_key_title),
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(
                        text = stringResource(
                            if (hasSavedKey) R.string.providers_key_saved
                            else R.string.providers_key_empty
                        ),
                        container = if (hasSavedKey) scheme.secondaryContainer else scheme.surfaceVariant,
                        content = if (hasSavedKey) scheme.onSecondaryContainer else scheme.onSurfaceVariant
                    )
                }
                secureStore.initError?.let { error ->
                    Text(
                        text = stringResource(R.string.providers_key_error, error),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it; savedFlash = false },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.providers_key_hint)) },
                    placeholder = { Text(selected.keyHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    visualTransformation = if (showKey) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.RemoveRedEye
                                else Icons.Rounded.Visibility,
                                contentDescription = null
                            )
                        }
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val ok = secureStore.setKey(selected, keyInput)
                            // Read the key back, so the screen only says "saved"
                            // when the value is really in storage.
                            val stored = secureStore.key(selected)
                            if (ok && stored.isNotBlank()) {
                                savedKey = stored
                                keyInput = ""
                                savedFlash = true
                                saveError = null
                            } else {
                                savedFlash = false
                                saveError = secureStore.initError
                            }
                        },
                        enabled = keyInput.isNotBlank(),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.providers_key_save))
                    }
                    OutlinedButton(
                        onClick = {
                            secureStore.clear(selected)
                            savedKey = ""
                            savedFlash = false
                            saveError = null
                        },
                        enabled = hasSavedKey,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.providers_key_clear))
                    }
                }
                if (savedFlash) {
                    Text(
                        text = stringResource(R.string.providers_key_saved_now),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.secondary
                    )
                }
                saveError?.let { error ->
                    Text(
                        text = stringResource(R.string.providers_key_error, error),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionTitle(stringResource(R.string.providers_model))
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    placeholder = { Text(selected.defaultModel) }
                )
                if (selected.needsBaseUrl) {
                    SectionTitle(stringResource(R.string.providers_base_url))
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        placeholder = { Text(stringResource(R.string.providers_base_url_hint)) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val model = modelInput
                            val baseUrl = baseUrlInput
                            scope.launch {
                                repository.setProviderModel(selected, model)
                                repository.setProviderBaseUrl(selected, baseUrl)
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.providers_save_model))
                    }
                    Button(
                        onClick = {
                            val keyToUse = keyInput.ifBlank { savedKey }
                            val config = ProviderConfig(
                                provider = selected,
                                apiKey = keyToUse,
                                model = modelInput.ifBlank { selected.defaultModel },
                                baseUrl = baseUrlInput
                            )
                            scope.launch {
                                testing = true
                                result = null
                                val outcome = withContext(Dispatchers.IO) {
                                    runCatching {
                                        ProviderRegistry.get(selected).test(config)
                                    }
                                }
                                result = outcome.fold(
                                    onSuccess = { TestResult.Success(it) },
                                    onFailure = {
                                        TestResult.Failure(it.message ?: it.javaClass.simpleName)
                                    }
                                )
                                testing = false
                            }
                        },
                        enabled = !testing && keyInput.isNotBlank() || !testing && hasSavedKey,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.providers_test))
                    }
                }
                if (testing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.providers_testing),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                when (val current = result) {
                    is TestResult.Success -> Card(
                        colors = CardDefaults.cardColors(containerColor = scheme.secondaryContainer),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.providers_test_ok, current.reply.take(200)),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    is TestResult.Failure -> Card(
                        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.providers_test_fail, current.message),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    null -> Unit
                }
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = { scope.launch { repository.setProvider(selected) } },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.providers_use))
                }
            }
        }
    }
}
