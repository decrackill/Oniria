package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.alarm.LucidAlarmScheduler
import com.example.data.local.FullBackupImportResult
import com.example.domain.model.DreamType
import com.example.domain.model.ImportResult
import com.example.domain.model.SuggestionTargetCategory
import com.example.ui.components.dreamTypeVisuals
import com.example.ui.security.AppLockManager
import com.example.ui.theme.StarlightGold
import com.example.ui.theme.SyncedEmerald
import com.example.ui.util.formatShortTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onDefaultTypeSelected: (DreamType) -> Unit,
    onShowStatsBannerChange: (Boolean) -> Unit,
    onApiBaseUrlChange: (String) -> Unit,
    onAltApiBaseUrlChange: (String) -> Unit,
    onApiTokenChange: (String) -> Unit,
    onAutoSyncChange: (Boolean) -> Unit,
    onTestConnectionClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onAppLockToggle: (Boolean) -> Unit,
    onSaveAppPin: (String) -> Unit,
    onClearAppPin: (Boolean) -> Unit,
    onLockNowClick: () -> Unit,
    onRestoreDream: (String) -> Unit,
    onPermanentDeleteDream: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    onExportJson: suspend () -> String,
    onImportJson: suspend (String) -> Result<ImportResult>,
    onExportAllZip: suspend (OutputStream) -> Result<Unit> = { Result.failure(IllegalStateException()) },
    onBuildShareableZip: suspend () -> Result<File> = { Result.failure(IllegalStateException()) },
    onExportAllZipWithOptions: (suspend (OutputStream, Boolean) -> Result<Unit>)? = null,
    onBuildShareableZipWithOptions: (suspend (Boolean) -> Result<File>)? = null,
    onImportAllZip: suspend (InputStream) -> Result<FullBackupImportResult> = { Result.failure(IllegalStateException()) },
    onAddAlias: (String, String, SuggestionTargetCategory) -> Unit = { _, _, _ -> },
    onUpdateAlias: (String, String, String, SuggestionTargetCategory) -> Unit = { _, _, _, _ -> },
    onDeleteAlias: (String) -> Unit = {},
    onRenameCustomEmotion: (String, String) -> Unit = { _, _ -> },
    onDeleteCustomEmotion: (String) -> Unit = {},
    onCreateCustomDreamType: (String, String) -> Unit = { _, _ -> },
    onUpdateCustomDreamType: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteCustomDreamType: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val biometricAvailable = remember(context) {
        AppLockManager.canUseSystemBiometricOrCredential(context)
    }
    var permissionsStatus by remember { mutableStateOf(AppPermissionsHelper.checkStatus(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionsStatus = AppPermissionsHelper.checkStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionsStatus = AppPermissionsHelper.checkStatus(context)
        if (!granted) {
            AppPermissionsHelper.launchSettingsSafely(
                context,
                AppPermissionsHelper.createNotificationSettingsIntent(context)
            )
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionsStatus = AppPermissionsHelper.checkStatus(context)
        if (!granted) {
            AppPermissionsHelper.launchSettingsSafely(
                context,
                AppPermissionsHelper.createAppDetailsSettingsIntent(context)
            )
        }
    }

    var urlDraft by remember { mutableStateOf(uiState.settings.apiBaseUrl) }
    var altUrlDraft by remember { mutableStateOf(uiState.settings.altApiBaseUrl) }
    var tokenDraft by remember { mutableStateOf(uiState.settings.apiToken) }
    var showToken by remember { mutableStateOf(false) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showExportAllOptionsDialog by remember { mutableStateOf(false) }
    var exportIncludeSleepSounds by remember { mutableStateOf(false) }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            val exportCall = onExportAllZipWithOptions
                            if (exportCall != null) {
                                exportCall(stream, exportIncludeSleepSounds).getOrThrow()
                            } else {
                                onExportAllZip(stream).getOrThrow()
                            }
                        } ?: error("No se pudo abrir el archivo destino.")
                    }
                }
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "Respaldo completo .zip guardado en el celular."
                    else (res.exceptionOrNull()?.message ?: "No se pudo guardar el .zip.")
                )
            }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val message = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val r = onImportAllZip(stream).getOrThrow()
                            "Respaldo restaurado: ${r.dreamsImported} sueños, ${r.meditationsImported} meditaciones, ${r.realityLogsImported} pruebas."
                        } ?: error("No se pudo abrir el archivo .zip.")
                    }.getOrElse { err ->
                        err.message ?: "No se pudo importar el archivo .zip."
                    }
                }
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val success = runCatching {
                    val json = onExportJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("No se pudo abrir el archivo destino.")
                    }
                }.isSuccess
                snackbarHostState.showSnackbar(
                    if (success) "Copia de seguridad JSON exportada."
                    else "No se pudo exportar el archivo."
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val message = runCatching {
                    val jsonText = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: error("No se pudo leer el archivo seleccionado.")
                    }
                    val result = onImportJson(jsonText).getOrThrow()
                    "Importación lista: ${result.insertedCount} nuevos, ${result.updatedCount} actualizados, ${result.skippedCount} omitidos."
                }.getOrElse { error ->
                    error.message ?: "El archivo JSON no tiene un formato válido."
                }
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    LaunchedEffect(uiState.settings.apiBaseUrl) {
        if (urlDraft.trim() != uiState.settings.apiBaseUrl) {
            urlDraft = uiState.settings.apiBaseUrl
        }
    }
    LaunchedEffect(uiState.settings.altApiBaseUrl) {
        if (altUrlDraft.trim() != uiState.settings.altApiBaseUrl) {
            altUrlDraft = uiState.settings.altApiBaseUrl
        }
    }
    LaunchedEffect(uiState.settings.apiToken) {
        if (tokenDraft.trim() != uiState.settings.apiToken) {
            tokenDraft = uiState.settings.apiToken
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.nav_settings),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Privacidad, copias de seguridad, alias, tipos y sincronización.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("settings_screen_subtitle")
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Preferencias del diario
                SettingsSectionCard(
                    icon = Icons.Outlined.Tune,
                    title = "Preferencias del diario"
                ) {
                    Text(
                        text = "Tipo predeterminado al crear un sueño",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DreamType.entries.forEach { type ->
                            val visuals = dreamTypeVisuals(type)
                            val selected = uiState.settings.defaultDreamType == type
                            FilterChip(
                                selected = selected,
                                onClick = { onDefaultTypeSelected(type) },
                                label = { Text(type.labelEs) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = visuals.container,
                                    selectedLabelColor = visuals.accent
                                ),
                                modifier = Modifier.testTag("default_type_${type.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Mostrar resumen en la lista",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Contadores rápidos de sueños, lúcidos y pendientes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.settings.showStatsBanner,
                            onCheckedChange = onShowStatsBannerChange,
                            modifier = Modifier.testTag("toggle_stats_banner")
                        )
                    }
                }

                // Alias de sugerencias y Emociones propias
                AliasesSettingsCard(
                    aliases = uiState.aliases,
                    onAddAlias = onAddAlias,
                    onUpdateAlias = onUpdateAlias,
                    onDeleteAlias = onDeleteAlias
                )

                CustomEmotionsSettingsCard(
                    customEmotions = uiState.customEmotions,
                    onRenameCustomEmotion = onRenameCustomEmotion,
                    onDeleteCustomEmotion = onDeleteCustomEmotion
                )

                CustomDreamTypesSettingsCard(
                    customDreamTypes = uiState.customDreamTypes,
                    onCreateCustomDreamType = onCreateCustomDreamType,
                    onUpdateCustomDreamType = onUpdateCustomDreamType,
                    onDeleteCustomDreamType = onDeleteCustomDreamType
                )

                // Seguridad y privacidad (Huella o PIN)
                SettingsSectionCard(
                    icon = Icons.Outlined.Lock,
                    title = "Seguridad y bloqueo"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Bloqueo con huella o PIN",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    biometricAvailable && uiState.settings.hasAppPin ->
                                        "Biometría del dispositivo y PIN de la app activos"
                                    biometricAvailable ->
                                        "Usa la huella o bloqueo de tu dispositivo"
                                    uiState.settings.hasAppPin ->
                                        "Protegido con tu PIN de acceso"
                                    else ->
                                        "Configura un PIN o usa la huella del dispositivo"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.settings.appLockEnabled,
                            onCheckedChange = { enable ->
                                if (enable && !biometricAvailable && !uiState.settings.hasAppPin) {
                                    showPinDialog = true
                                } else {
                                    onAppLockToggle(enable)
                                }
                            },
                            modifier = Modifier.testTag("toggle_app_lock")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showPinDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("configure_pin_button")
                        ) {
                            Text(if (uiState.settings.hasAppPin) "Cambiar PIN" else "Configurar PIN")
                        }

                        if (uiState.settings.hasAppPin) {
                            TextButton(
                                onClick = { onClearAppPin(!biometricAvailable) },
                                modifier = Modifier.testTag("clear_pin_button")
                            ) {
                                Text("Quitar PIN", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    if (uiState.settings.appLockEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onLockNowClick,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lock_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Bloquear ahora")
                        }
                    }
                }

                // Copia de seguridad JSON y respaldo completo .zip
                SettingsSectionCard(
                    icon = Icons.Outlined.Download,
                    title = "Copia de seguridad local"
                ) {
                    Text(
                        text = "Exporta todo (.zip con JSON, sueños en Markdown, meditación, Noche lúcida y adjuntos sin borrados ni token) o un respaldo JSON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { showExportAllOptionsDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_all_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exportar todo")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            importZipLauncher.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_all_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importar todo (.zip)")
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    OutlinedButton(
                        onClick = { exportLauncher.launch("oniria_suenos_respaldo.json") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exportar diario a JSON (${uiState.activeDreamCount} activos)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importar JSON sin duplicar")
                    }
                }

                // Sincronización REST
                SettingsSectionCard(
                    icon = Icons.Outlined.CloudSync,
                    title = "Sincronización con API REST"
                ) {
                    Text(
                        text = "Arquitectura offline-first con Room y patrón Repository lista para conectar tu servidor REST.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Registros pendientes de sincronizar: ${uiState.pendingSyncCount}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = uiState.settings.lastSyncAt?.let {
                                    "Última sincronización: ${formatShortTimestamp(it)}"
                                } ?: "Última sincronización: Nunca (modo local)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = {
                            urlDraft = it
                            onApiBaseUrlChange(it)
                        },
                        label = { Text("URL principal") },
                        placeholder = { Text("http://192.168.1.10:8000 o https://...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_url_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = altUrlDraft,
                        onValueChange = {
                            altUrlDraft = it
                            onAltApiBaseUrlChange(it)
                        },
                        label = { Text("URL alternativa (respaldo)") },
                        placeholder = { Text("https://respaldo.tudominio.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alt_api_url_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = {
                            tokenDraft = it
                            onApiTokenChange(it)
                        },
                        label = { Text("Token (Bearer)") },
                        placeholder = { Text("Tu token de autenticación") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showToken = !showToken },
                                modifier = Modifier.testTag("toggle_token_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showToken) "Ocultar token" else "Mostrar token"
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_token_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Sincronización automática",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Si falla la URL principal, se intentará la alternativa",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.settings.autoSyncEnabled,
                            onCheckedChange = onAutoSyncChange,
                            modifier = Modifier.testTag("toggle_auto_sync")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onTestConnectionClick,
                        enabled = !uiState.isTestingConnection && !uiState.isSyncing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_connection_button")
                    ) {
                        if (uiState.isTestingConnection) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Probando conexión…")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.WifiFind,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Probar conexión")
                        }
                    }

                    uiState.connectionTestStatus?.let { testStatus ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = if (testStatus.isSuccess) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (testStatus.isSuccess) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                }
                            )
                        ) {
                            Text(
                                text = testStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (testStatus.isSuccess) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                                    .testTag("connection_test_result")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = onSyncNowClick,
                        enabled = !uiState.isSyncing && !uiState.isTestingConnection,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_now_button")
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sincronizando…")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.CloudSync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sincronizar ahora")
                        }
                    }

                    uiState.syncStatusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                                    .testTag("sync_status_message")
                            )
                        }
                    }
                }

                // Papelera (borrado lógico)
                SettingsSectionCard(
                    icon = Icons.Outlined.DeleteSweep,
                    title = "Papelera (${uiState.deletedDreams.size})"
                ) {
                    if (uiState.deletedDreams.isEmpty()) {
                        Text(
                            text = "No hay sueños marcados como eliminados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.deletedDreams.forEach { deletedDream ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = deletedDream.titulo.ifBlank { "Sueño sin título" },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Eliminado el ${formatShortTimestamp(deletedDream.updatedAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row {
                                            IconButton(
                                                onClick = { onRestoreDream(deletedDream.id) },
                                                modifier = Modifier.testTag("restore_dream_${deletedDream.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.RestoreFromTrash,
                                                    contentDescription = stringResource(R.string.restore),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            TextButton(
                                                onClick = { onPermanentDeleteDream(deletedDream.id) },
                                                modifier = Modifier.testTag("hard_delete_${deletedDream.id}")
                                            ) {
                                                Text(
                                                    text = "Borrar",
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            TextButton(
                                onClick = { showEmptyTrashDialog = true },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("empty_trash_button")
                            ) {
                                Text(
                                    text = "Vaciar papelera",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Permisos de la app
                SettingsSectionCard(
                    icon = Icons.Outlined.Security,
                    title = "Permisos"
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_permissions_section"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Estado de los permisos necesarios para alarmas lúcidas, meditación con pantalla apagada y dictado de sueños.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        PermissionStatusRow(
                            icon = Icons.Outlined.NotificationsActive,
                            title = "Notificaciones",
                            description = "Alertas de alarmas lúcidas y controles de meditación.",
                            granted = permissionsStatus.notificationsGranted,
                            actionLabel = if (permissionsStatus.notificationsGranted) "Ajustes" else "Activar",
                            statusTag = "perm_status_notifications",
                            buttonTag = "perm_notifications_button",
                            onActionClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !AppPermissionsHelper.hasRuntimeNotificationPermission(context)
                                ) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    AppPermissionsHelper.launchSettingsSafely(
                                        context,
                                        AppPermissionsHelper.createNotificationSettingsIntent(context)
                                    )
                                }
                            }
                        )

                        PermissionStatusRow(
                            icon = Icons.Outlined.Mic,
                            title = "Micrófono",
                            description = "Grabación de voz para dictar relatos de sueños.",
                            granted = permissionsStatus.microphoneGranted,
                            actionLabel = if (permissionsStatus.microphoneGranted) "Ajustes" else "Activar",
                            statusTag = "perm_status_microphone",
                            buttonTag = "perm_microphone_button",
                            onActionClick = {
                                if (!permissionsStatus.microphoneGranted) {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    AppPermissionsHelper.launchSettingsSafely(
                                        context,
                                        AppPermissionsHelper.createAppDetailsSettingsIntent(context)
                                    )
                                }
                            }
                        )

                        PermissionStatusRow(
                            icon = Icons.Outlined.Alarm,
                            title = "Alarma exacta",
                            description = "Disparar despertares WBTB/MILD a la hora exacta sin conexión.",
                            granted = permissionsStatus.exactAlarmGranted,
                            actionLabel = if (permissionsStatus.exactAlarmGranted) "Ajustes" else "Activar",
                            statusTag = "perm_status_exact_alarm",
                            buttonTag = "perm_exact_alarm_button",
                            onActionClick = {
                                AppPermissionsHelper.launchSettingsSafely(
                                    context,
                                    LucidAlarmScheduler.createExactAlarmSettingsIntent(context)
                                )
                            }
                        )

                        PermissionStatusRow(
                            icon = Icons.Outlined.Fullscreen,
                            title = "Pantalla completa",
                            description = "Mostrar la alarma lúcida sobre la pantalla bloqueada.",
                            granted = permissionsStatus.fullScreenGranted,
                            actionLabel = if (permissionsStatus.fullScreenGranted) "Ajustes" else "Activar",
                            statusTag = "perm_status_fullscreen",
                            buttonTag = "perm_fullscreen_button",
                            onActionClick = {
                                AppPermissionsHelper.launchSettingsSafely(
                                    context,
                                    LucidAlarmScheduler.createFullScreenSettingsIntent(context)
                                )
                            }
                        )

                        PermissionStatusRow(
                            icon = Icons.Outlined.BatterySaver,
                            title = "Batería sin restricciones",
                            description = "Evitar cortes en meditación y alarmas con pantalla apagada.",
                            granted = permissionsStatus.unrestrictedBatteryGranted,
                            actionLabel = if (permissionsStatus.unrestrictedBatteryGranted) "Ajustes" else "Permitir",
                            statusTag = "perm_status_battery",
                            buttonTag = "perm_battery_button",
                            onActionClick = {
                                AppPermissionsHelper.launchSettingsSafely(
                                    context,
                                    AppPermissionsHelper.createBatteryOptimizationSettingsIntent()
                                )
                            }
                        )
                    }
                }

                // Acerca de
                SettingsSectionCard(
                    icon = Icons.Outlined.Info,
                    title = "Acerca de Oniria"
                ) {
                    Text(
                        text = "Diario de sueños privado y offline-first con Room. Sin Firebase, sin anuncios y sin pagos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showPinDialog) {
        SetupPinDialog(
            onDismiss = { showPinDialog = false },
            onSavePin = { pin ->
                onSaveAppPin(pin)
                showPinDialog = false
            }
        )
    }

    if (showExportAllOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showExportAllOptionsDialog = false },
            title = { Text("Exportar todo (.zip)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Incluye sueños (JSON y Markdown), meditaciones, Noche lúcida, pruebas de realidad, adjuntos y LEEME. Se excluyen borrados y tu token.")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = exportIncludeSleepSounds,
                            onCheckedChange = { exportIncludeSleepSounds = it },
                            modifier = Modifier.testTag("export_include_sleep_sounds_checkbox")
                        )
                        Text(
                            text = "Incluir fragmentos del monitor de sonidos nocturnos (opcional)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExportAllOptionsDialog = false
                        exportZipLauncher.launch("oniria_respaldo_completo.zip")
                    },
                    modifier = Modifier.testTag("export_zip_save_phone_button")
                ) {
                    Text("Guardar en el celular")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showExportAllOptionsDialog = false }) {
                        Text("Cancelar")
                    }
                    TextButton(
                        onClick = {
                            showExportAllOptionsDialog = false
                            scope.launch {
                                val fileResult = onBuildShareableZipWithOptions?.invoke(
                                    exportIncludeSleepSounds
                                ) ?: onBuildShareableZip()
                                fileResult.fold(
                                    onSuccess = { zipFile ->
                                        val shareUri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            zipFile
                                        )
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/zip"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(sendIntent, "Compartir respaldo Oniria")
                                            )
                                        }.onFailure {
                                            snackbarHostState.showSnackbar("No se encontró app para compartir el .zip.")
                                        }
                                    },
                                    onFailure = { err ->
                                        snackbarHostState.showSnackbar(
                                            err.message ?: "No se pudo preparar el archivo .zip."
                                        )
                                    }
                                )
                            }
                        },
                        modifier = Modifier.testTag("export_zip_share_button")
                    ) {
                        Text("Compartir")
                    }
                }
            }
        )
    }

    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            title = { Text("Vaciar papelera") },
            text = {
                Text("Se eliminarán definitivamente los sueños de la papelera de la base de datos local.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmptyTrashDialog = false
                        onEmptyTrash()
                    }
                ) {
                    Text("Vaciar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SetupPinDialog(
    onDismiss: () -> Unit,
    onSavePin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurar PIN (4 a 6 dígitos)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() }) {
                            pin = input
                            error = null
                        }
                    },
                    label = { Text("Nuevo PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.testTag("setup_pin_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() }) {
                            confirmPin = input
                            error = null
                        }
                    },
                    label = { Text("Repetir PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.testTag("setup_pin_confirm_input")
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        pin.length < 4 -> error = "El PIN debe tener al menos 4 dígitos."
                        pin != confirmPin -> error = "Los PIN no coinciden."
                        else -> onSavePin(pin)
                    }
                },
                modifier = Modifier.testTag("save_pin_button")
            ) {
                Text("Guardar PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    statusTag: String,
    buttonTag: String,
    onActionClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (granted) SyncedEmerald.copy(alpha = 0.45f) else StarlightGold.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) SyncedEmerald else StarlightGold,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (granted) "Activo" else "Pendiente",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (granted) SyncedEmerald else StarlightGold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag(statusTag)
                    )
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onActionClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag(buttonTag)
            ) {
                Text(
                    text = actionLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
