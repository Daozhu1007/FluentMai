package dev.fluentmai.android

import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import dev.fluentmai.android.core.model.*
import dev.fluentmai.android.core.importer.RegionalCatalog
import dev.fluentmai.android.feature.scores.*
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import dev.fluentmai.android.core.model.PlayRecord
import dev.fluentmai.android.core.model.fittedChartKey
import dev.fluentmai.android.core.importer.WahlapPlayCountIndex
import dev.fluentmai.android.core.database.FluentMaiDatabase
import dev.fluentmai.android.core.database.FluentMaiRepository
import dev.fluentmai.android.core.database.RoomImportPersistence
import dev.fluentmai.android.core.importer.MaimaiSongCatalog
import dev.fluentmai.android.core.importer.RealWahlapImportAdapter
import dev.fluentmai.android.core.importer.RealWahlapImportResult
import dev.fluentmai.android.core.importer.WahlapScorePageProvider
import dev.fluentmai.android.core.importer.WahlapFixtureParser
import dev.fluentmai.android.core.importer.WahlapSupplementalPageProvider
import dev.fluentmai.android.core.model.ChartRecord
import dev.fluentmai.android.core.model.ChartIdentity
import dev.fluentmai.android.core.model.Difficulty
import dev.fluentmai.android.core.model.ImportBatch
import dev.fluentmai.android.core.model.ImportResult
import dev.fluentmai.android.core.model.ImportProgress
import dev.fluentmai.android.core.model.ImportStage
import dev.fluentmai.android.core.model.ImportPageState
import dev.fluentmai.android.core.model.MaimaiMajorVersion
import dev.fluentmai.android.core.model.QuarantineRecord
import dev.fluentmai.android.core.model.RatingHistoryEntry
import dev.fluentmai.android.core.model.ScoreRecord
import dev.fluentmai.android.core.model.SongAliasCatalog
import dev.fluentmai.android.core.model.buildPlayerBestSet
import dev.fluentmai.android.core.model.resolveCurrentMaimaiVersion
import dev.fluentmai.android.core.privacy.PrivacyRedactor
import dev.fluentmai.android.core.upload.MaimaiScoreUploader
import dev.fluentmai.android.core.upload.MaimaiUploadProgress
import dev.fluentmai.android.core.upload.MaimaiUploadResult
import dev.fluentmai.android.feature.importflow.ImportScreen
import dev.fluentmai.android.feature.scores.ChartQueryScreen
import dev.fluentmai.android.feature.scores.ChartQueryPrewarmer
import dev.fluentmai.android.feature.scores.ChartDetailScreen
import dev.fluentmai.android.feature.scores.AliasDataStatus
import dev.fluentmai.android.feature.scores.PlayerProgressDestination
import dev.fluentmai.android.feature.scores.PlayerProgressScreen
import dev.fluentmai.android.feature.scores.ScoresScreen
import dev.fluentmai.android.feature.scores.B50PosterScreen
import dev.fluentmai.android.feature.scores.ComponentEditor
import dev.fluentmai.android.feature.scores.ComponentEditorDialog
import dev.fluentmai.android.feature.scores.LocalChartPlayCounts
import dev.fluentmai.android.feature.scores.LocalChartPlayCountIndex
import dev.fluentmai.android.feature.scores.indexChartPlayCounts
import dev.fluentmai.android.feature.scores.ConstantSyncStatus
import dev.fluentmai.android.feature.scores.LocalConstantSyncStatus
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import dev.fluentmai.android.feature.scores.LocalComponentSettingsState
import dev.fluentmai.android.feature.scores.ProvideComponentSettings
import dev.fluentmai.android.feature.scores.rememberResetChartFilters
import dev.fluentmai.android.feature.scores.chartCardContainerColor
import dev.fluentmai.android.feature.settings.SettingsScreen
import dev.fluentmai.android.feature.settings.ThemeMode
import dev.fluentmai.android.feature.tools.ToolboxScreen
import dev.fluentmai.android.vpn.core.LocalVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.Normalizer
import kotlinx.coroutines.withContext

internal const val TAG = "FluentMaiImport"
internal val APP_VERSION = BuildConfig.VERSION_NAME

class MainActivity : ComponentActivity() {
    private val quickAuth by lazy { QuickAuthRuntime.get(this) }
    private var vpnPermissionRequestId = 0L
    private val vpnPermissionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val requestId = vpnPermissionRequestId
        vpnPermissionRequestId = 0
        quickAuth.permissionResult(requestId, result.resultCode == Activity.RESULT_OK)
    }
    private fun requestAuthorization(quick: Boolean) {
        if (vpnPermissionRequestId != 0L) return
        val permission = try { VpnService.prepare(this) } catch (_: Exception) {
            WahlapHookBridge.setStatus("无法请求 VPN 权限，请重新开始")
            return
        }
        val requestId = quickAuth.request(quick, permission != null) ?: return
        if (permission != null) {
            vpnPermissionRequestId = requestId
            try { vpnPermissionLauncher.launch(permission) } catch (_: Exception) {
                vpnPermissionRequestId = 0
                quickAuth.permissionResult(requestId, false)
            }
        }
    }
    override fun onResume() {
        super.onResume()
        quickAuth.attachHost(this) { WechatLauncher.launch(this) }
    }
    override fun onPause() {
        quickAuth.detachHost(this)
        super.onPause()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("vpn_permission_request_id", vpnPermissionRequestId)
        super.onSaveInstanceState(outState)
    }
    private var openImportRequest by mutableStateOf(0L)
    private var incoming by mutableStateOf<SharedPages?>(null)
    private val privacyRedactor by lazy { PrivacyRedactor() }
    private val themePreferences by lazy { ThemePreferences(this) }
    private val scoreUploader by lazy {
        MaimaiScoreUploader(transport = AndroidNetworkMaimaiUploadTransport(this))
    }
    private val songCatalogClient by lazy { LxnsMaimaiSongCatalogClient(privacyRedactor) }
    private val songCatalogStore by lazy {
        SongCatalogStore(
            context = this,
            client = songCatalogClient,
            redactor = privacyRedactor,
        )
    }
    private val songAliasStore by lazy {
        SongAliasStore(
            context = this,
            client = songCatalogClient,
            redactor = privacyRedactor,
        )
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vpnPermissionRequestId = savedInstanceState?.getLong("vpn_permission_request_id") ?: 0
        incoming = intent.sharedPages()
        if (intent.getBooleanExtra(ImportForegroundService.OPEN_IMPORT, false)) openImportRequest++
        setContent {
            var themeMode by remember { mutableStateOf(themePreferences.mode) }
            var experimentalFeatures by remember { mutableStateOf(themePreferences.experimentalFeatures) }
            var automaticUpdates by remember { mutableStateOf(themePreferences.automaticUpdates) }
            var efficientPc by remember { mutableStateOf(themePreferences.efficientPc) }
            FluentMaiTheme(themeMode) {
                ProvideComponentSettings {
                    val profiles = remember { ProfileStore(this) }
                    val regional = androidx.lifecycle.viewmodel.compose.viewModel<RegionalCatalogModel>().store
                    val profile = profiles.current
                    key(profile.id) {
                        val database = remember { FluentMaiDatabase.create(this, profile) }
                        val repository = remember { FluentMaiRepository(database) }
                        DisposableEffect(database) { onDispose { database.close() } }
                        CompositionLocalProvider(LocalProfile provides profile) {
                            FluentMaiApp(
                                profiles = profiles, regional = regional, incoming = incoming,
                                consume = { incoming = null; setIntent(Intent(this, MainActivity::class.java)) },
                                quickAuth = quickAuth,
                                requestAuthorization = ::requestAuthorization,
                                openImportRequest = openImportRequest,
                                onResetSettings = {
                                    themePreferences.reset()
                                    themeMode = themePreferences.mode
                                    automaticUpdates = themePreferences.automaticUpdates
                                    efficientPc = themePreferences.efficientPc
                                    experimentalFeatures = themePreferences.experimentalFeatures
                                },
                                themeMode = themeMode,
                                automaticUpdates = automaticUpdates,
                                efficientPc = efficientPc,
                                onEfficientPcChanged = { efficientPc = it; themePreferences.efficientPc = it },
                                onAutomaticUpdatesChanged = { automaticUpdates = it; themePreferences.automaticUpdates = it },
                                experimentalFeatures = experimentalFeatures,
                                onExperimentalFeaturesChanged = { enabled ->
                                    experimentalFeatures = enabled
                                    themePreferences.experimentalFeatures = enabled
                                },
                                onThemeModeChanged = { mode ->
                                    themeMode = mode
                                    themePreferences.mode = mode
                                },
                                repository = repository,
                                loadLocalChartCatalog = { songCatalogStore.loadLocalCatalog() },
                                refreshChartCatalog = { songCatalogStore.refreshFromNetwork() },
                                loadLocalAliasCatalog = { knownSongIds -> songAliasStore.loadLocalCatalog(knownSongIds) },
                                refreshAliasCatalog = { knownSongIds -> songAliasStore.refreshFromNetwork(knownSongIds) },
                                uploadToDivingFish = { token, onProgress -> require(profile.region == Region.CN); uploadToDivingFish(repository, token, onProgress) },
                                rebuildDivingFish = { token, onProgress -> require(profile.region == Region.CN); rebuildDivingFish(repository, token, onProgress) },
                                uploadToLxns = { token, onProgress -> require(profile.region == Region.CN); uploadToLxns(repository, token, onProgress) },
                                uploadTokenStore = remember { UploadTokenStore(this, profile.suffix) },
                                redactMessage = privacyRedactor::redact,
                            )
                        }
                    }
                }
            }
        }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incoming = intent.sharedPages()
        if (intent.getBooleanExtra(ImportForegroundService.OPEN_IMPORT, false)) openImportRequest++
    }

    private suspend fun uploadToDivingFish(
        repository: FluentMaiRepository,
        token: String,
        onProgress: (MaimaiUploadProgress) -> Unit,
    ): MaimaiUploadResult {
        onProgress(MaimaiUploadProgress(0, 1, "正在读取本地成绩"))
        val currentScores = repository.scores()
        return scoreUploader.uploadToDivingFish(
            importToken = token,
            scores = currentScores,
            onProgress = onProgress,
        )
    }

    private suspend fun rebuildDivingFish(
        repository: FluentMaiRepository,
        token: String,
        onProgress: (MaimaiUploadProgress) -> Unit,
    ): MaimaiUploadResult {
        onProgress(MaimaiUploadProgress(0, 1, "正在读取本地成绩"))
        val currentScores = repository.scores()
        return scoreUploader.rebuildDivingFishRecords(
            importToken = token,
            freshScores = currentScores,
            recordsToRemove = emptyList(),
            onProgress = onProgress,
        )
    }

    private suspend fun uploadToLxns(
        repository: FluentMaiRepository,
        token: String,
        onProgress: (MaimaiUploadProgress) -> Unit,
    ): MaimaiUploadResult {
        val catalog = fetchSongCatalogOrEmpty()
        val currentScores = repository.scores().withCatalogSongIds(catalog)
        return scoreUploader.uploadToLxns(
            userToken = token,
            scores = currentScores,
            onProgress = onProgress,
        )
    }


    private fun fetchSongCatalogOrEmpty(): MaimaiSongCatalog =
        runCatching { songCatalogClient.fetchCatalog() }.getOrElse { MaimaiSongCatalog.Empty }

    private fun List<ScoreRecord>.withCatalogSongIds(catalog: MaimaiSongCatalog): List<ScoreRecord> =
        map { score ->
            if (score.songId != null) {
                score
            } else {
                score.copy(songId = catalog.idForTitle(score.title))
            }
        }

}

@Composable
internal fun FluentMaiTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val darkTheme = themeMode.isDark(isSystemInDarkTheme())
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFF7CE3C2),
            onPrimary = Color(0xFF10291F),
            primaryContainer = Color(0xFF204B3F), onPrimaryContainer = Color(0xFFB3F6DE),
            secondaryContainer = Color(0xFF274B40), onSecondaryContainer = Color(0xFFB7F7DE),
            surfaceContainer = Color(0xFF18211F), surfaceContainerHigh = Color(0xFF22312D),
            surfaceContainerLow = Color(0xFF1B2522), surfaceContainerHighest = Color(0xFF24312E),
            onBackground = Color(0xFFEFF6F2),
            secondary = Color(0xFFF1C15E),
            tertiary = Color(0xFFFFB0CB),
            background = Color(0xFF101716),
            surface = Color(0xFF18211F),
            surfaceVariant = Color(0xFF24312E),
            onSurface = Color(0xFFEFF6F2),
            onSurfaceVariant = Color(0xFFB2C4BC),
            outline = Color(0xFF8A949D),
            outlineVariant = Color(0xFF374641),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF006B51),
            onPrimary = Color.White, onBackground = Color(0xFF16221F),
            primaryContainer = Color(0xFFD0F6E7), onPrimaryContainer = Color(0xFF08372C),
            secondaryContainer = Color(0xFFCBF2E2), onSecondaryContainer = Color(0xFF03523D),
            surfaceContainer = Color(0xFFF5F5EF), surfaceContainerHigh = Color(0xFFF1F3EF),
            surfaceContainerLow = Color(0xFFF7F6F0), surfaceContainerHighest = Color(0xFFEDEFEA),
            secondary = Color(0xFF805805),
            tertiary = Color(0xFF7A405A),
            background = Color(0xFFFBFAF6),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFEDEFEA),
            onSurface = Color(0xFF16221F),
            onSurfaceVariant = Color(0xFF51625C),
            outline = Color(0xFF707C86),
            outlineVariant = Color(0xFFD8E0DB),
        )
    }
    val activity = LocalContext.current as? Activity
    SideEffect {
        activity?.window?.let { window ->
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
