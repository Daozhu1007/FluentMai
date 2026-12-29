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
import androidx.compose.ui.graphics.graphicsLayer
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

@Composable
internal fun FluentMaiApp(
    profiles: ProfileStore, regional: RegionalCatalogStore, incoming: SharedPages?, consume: () -> Unit,
    quickAuth: QuickAuthCoordinator,
    requestAuthorization: (Boolean) -> Unit,
    openImportRequest: Long,
    onResetSettings: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChanged: (ThemeMode) -> Unit,
    automaticUpdates: Boolean,
    efficientPc: Boolean,
    onEfficientPcChanged: (Boolean) -> Unit,
    onAutomaticUpdatesChanged: (Boolean) -> Unit,
    experimentalFeatures: Boolean,
    onExperimentalFeaturesChanged: (Boolean) -> Unit,
    repository: FluentMaiRepository,
    loadLocalChartCatalog: suspend () -> SongCatalogSnapshot?,
    refreshChartCatalog: suspend () -> SongCatalogSnapshot,
    loadLocalAliasCatalog: suspend (Set<Int>) -> SongAliasSnapshot?,
    refreshAliasCatalog: suspend (Set<Int>) -> SongAliasSnapshot,
    uploadToDivingFish: suspend (String, (MaimaiUploadProgress) -> Unit) -> MaimaiUploadResult,
    rebuildDivingFish: suspend (String, (MaimaiUploadProgress) -> Unit) -> MaimaiUploadResult,
    uploadToLxns: suspend (String, (MaimaiUploadProgress) -> Unit) -> MaimaiUploadResult,
    uploadTokenStore: UploadTokenStore,
    redactMessage: (String) -> String,
) {
    val context = LocalContext.current
    val profile = LocalProfile.current
    val overseas = profile.region != Region.CN
    val visits = remember { VisitBook(context, profile) }
    var overseasCatalog by remember { mutableStateOf<RegionalCatalog?>(null) }
    var catalogStatus by remember { mutableStateOf("") }
    var showProfiles by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var previous by rememberSaveable { mutableStateOf(AppTab.Home) }
    val componentSettings = LocalComponentSettingsState.current
    var componentEditor by remember { mutableStateOf<ComponentEditor?>(null) }
    val resetChartFilters = rememberResetChartFilters()
    AppUpdatePrompt(automaticUpdates)
    val startupStartedAtMs = remember { SystemClock.elapsedRealtime() }
    val hookStatus by WahlapHookBridge.status.collectAsStateWithLifecycle()
    val isHookRunning by WahlapHookBridge.vpnRunning.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.Home) }
    val openImport = {
        if (selectedTab != AppTab.Import) previous = selectedTab
        selectedTab = AppTab.Import
    }
    val closeImport = { selectedTab = previous }
    BackHandler(selectedTab == AppTab.Import) { if (!writing) closeImport() }
    LaunchedEffect(incoming) {
        if (incoming != null) {
            if (overseas) openImport() else {
                showProfiles = true
                Toast.makeText(context, "请选择国际服或日服档案接收成绩", Toast.LENGTH_LONG).show()
            }
        }
    }
    LaunchedEffect(openImportRequest) {
        if (openImportRequest > 0 && !overseas) openImport()
    }
    var homeSelectedChartKey by rememberSaveable { mutableStateOf<String?>(null) }
    var visitSelectedChartKey by rememberSaveable { mutableStateOf<String?>(null) }
    var chartsSelectedChartKey by rememberSaveable { mutableStateOf<String?>(null) }
    var playerProgressDestination by rememberSaveable { mutableStateOf<PlayerProgressDestination?>(null) }
    var showB50Poster by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(experimentalFeatures) { if (!experimentalFeatures) showB50Poster = false }
    var playedPresetActive by rememberSaveable { mutableStateOf(false) }
    var scrollToTopRequestId by remember { mutableStateOf(0) }
    var scoreCount by remember { mutableStateOf(0) }
    var scores by remember { mutableStateOf<List<ScoreRecord>>(emptyList()) }
    var playCounts by remember { mutableStateOf<List<dev.fluentmai.android.core.model.ChartPlayCount>>(emptyList()) }
    var rawChartRecords by remember { mutableStateOf<List<ChartRecord>>(emptyList()) }
    var fittedSnapshot by remember { mutableStateOf<FittedSnapshot?>(null) }
    var fittedRefreshRequest by remember { mutableStateOf(0) }
    val fittedStore = remember { DivingFishFitStore(context.applicationContext) }
    val japaneseStore = remember { JapaneseConstantStore(context.applicationContext) }
    var japaneseSnapshot by remember { mutableStateOf<JapaneseConstantSnapshot?>(null) }
    var japaneseStatus by remember { mutableStateOf("尚未同步") }
    var chartRecords by remember { mutableStateOf<List<ChartRecord>>(emptyList()) }
    LaunchedEffect(rawChartRecords, fittedSnapshot?.values, japaneseSnapshot?.catalog?.values) {
        val source = rawChartRecords
        val fitted = fittedSnapshot?.values
        val japanese = japaneseSnapshot?.catalog
        chartRecords = withContext(Dispatchers.Default) {
            val task = currentCoroutineContext()
            enrichChartConstants(source, fitted, japanese) { task.ensureActive() }
        }
    }
    val playCountIndex = remember(playCounts) { indexChartPlayCounts(playCounts) }
    componentEditor?.let { editor ->
        ComponentEditorDialog(editor, charts = chartRecords) { componentEditor = null }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, fittedRefreshRequest) {
        if (overseas) return@LaunchedEffect
        withContext(Dispatchers.IO) { japaneseStore.cached() }?.let {
            japaneseSnapshot = it
            japaneseStatus = "已载入缓存，等待联网检查"
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                japaneseStatus = "正在检查日服数据"
                try {
                    japaneseSnapshot = withContext(Dispatchers.IO) { japaneseStore.refresh() }
                    japaneseStatus = "已同步数据源 · ${japaneseSnapshot?.catalog?.values?.size ?: 0} 张定数"
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) {
                    japaneseStatus = if (japaneseSnapshot != null) "同步失败，正在使用缓存" else "同步失败，暂无缓存"
                }
                delay(5 * 60 * 1000L)
            }
        }
    }
    LaunchedEffect(lifecycle, fittedRefreshRequest) {
        if (overseas) return@LaunchedEffect
        withContext(Dispatchers.IO) { fittedStore.cached() }?.let { fittedSnapshot = it }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                try { fittedSnapshot = withContext(Dispatchers.IO) { fittedStore.refresh() } }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { Log.w(TAG, "Fitted constants refresh unavailable; retaining cache") }
                delay(5 * 60 * 1000L)
            }
        }
    }
    var chartMajorVersions by remember { mutableStateOf<List<MaimaiMajorVersion>>(emptyList()) }
    var songAliases by remember { mutableStateOf(SongAliasCatalog.Empty) }
    var songAliasSnapshot by remember { mutableStateOf<SongAliasSnapshot?>(null) }
    var isChartCatalogLoading by remember { mutableStateOf(false) }
    var isScoreStateLoaded by remember { mutableStateOf(false) }
    var isRatingReadyLogged by remember { mutableStateOf(false) }
    var quarantineCount by remember { mutableStateOf(0) }
    var quarantineRecords by remember { mutableStateOf<List<QuarantineRecord>>(emptyList()) }
    var ratingHistory by remember { mutableStateOf<List<RatingHistoryEntry>>(emptyList()) }
    var playRecords by remember { mutableStateOf<List<PlayRecord>>(emptyList()) }
    var lastImport by remember { mutableStateOf<ImportBatch?>(null) }
    var lastRealResult by remember { mutableStateOf<RealWahlapImportResult?>(null) }
    var lastImportError by remember { mutableStateOf<String?>(null) }
    var importDiagnosticDetails by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf(ImportRunStatus.Idle) }
    var importProgress by remember { mutableStateOf<ImportProgress?>(null) }
    var uploadStatus by remember { mutableStateOf(UploadRunStatus.Idle) }
    var divingFishToken by remember { mutableStateOf(uploadTokenStore.divingFishToken) }
    var lxnsToken by remember { mutableStateOf(uploadTokenStore.lxnsToken) }
    var lastUploadResult by remember { mutableStateOf<MaimaiUploadResult?>(null) }
    var lastUploadError by remember { mutableStateOf<String?>(null) }
    var uploadProgressText by remember { mutableStateOf<String?>(null) }
    var uploadProgressFraction by remember { mutableStateOf<Float?>(null) }
    var wahlapCookieInput by remember { mutableStateOf("") }
    val authTask by ImportTaskStore.state.collectAsStateWithLifecycle()
    val diagnosticStore = remember { ImportDiagnosticRuntime.get(context) }
    val diagnosticReport by diagnosticStore.latest.collectAsStateWithLifecycle()
    val diagnosticStorageFailed by diagnosticStore.storageFailed.collectAsStateWithLifecycle()
    val exportDiagnostic = rememberExportImportDiagnostic(context, diagnosticStore)
    val quickAuthState by quickAuth.state.collectAsStateWithLifecycle()
    var isImporting by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var automaticRatingRequestId by remember { mutableStateOf(0) }
    var processedAutomaticRatingRequestId by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    var settingsResetRevision by rememberSaveable { mutableStateOf(0) }
    val screenStateHolder = key(settingsResetRevision) { rememberSaveableStateHolder() }
    val requestNotifications = rememberRequestImportNotifications()
    val batteryAccess = rememberImportBatteryOnboarding(
        importScreenVisible = !overseas && selectedTab == AppTab.Import,
        importBusy = quickAuthState.active || authTask.busy,
    )
    val requestWechatAuthorization: () -> Unit = {
        batteryAccess.runImport {
            requestNotifications()
            requestAuthorization(true)
        }
    }

    suspend fun refreshState() {
        val startedAt = SystemClock.elapsedRealtime()
        val snapshot = withContext(Dispatchers.IO) { PlayerStateSnapshot.load(repository) }
        scoreCount = snapshot.scores.size
        scores = snapshot.scores
        playCounts = snapshot.playCounts
        quarantineCount = snapshot.quarantine.size
        quarantineRecords = snapshot.quarantine
        ratingHistory = snapshot.ratingHistory
        playRecords = snapshot.playRecords
        lastImport = snapshot.lastImport
        isScoreStateLoaded = true
        Log.i(
            TAG,
            "Scores state loaded in ${SystemClock.elapsedRealtime() - startedAt}ms: " +
                "scoreCount=$scoreCount quarantineCount=$quarantineCount",
        )
    }

    fun updateUploadProgress(progress: MaimaiUploadProgress) {
        uploadProgressText = progress.message
        uploadProgressFraction = if (progress.completedSteps <= 0) {
            null
        } else {
            progress.fraction.coerceIn(0f, 1f)
        }
    }

    fun stopCaptureBeforeUpload() {
        ImportForegroundService.cancelWaiting(context)
        if (isHookRunning) {
            stopVpnService(context)
            WahlapHookBridge.setStatus("上传前已停止 Hook 捕获，避免本地 VPN 影响外网上传。")
        }
    }

    fun refreshChartRecords() {
        if (isChartCatalogLoading) return
        if (overseas) {
            scope.launch {
                isChartCatalogLoading = true
                fun publish(value: RegionalCatalog) {
                    overseasCatalog = value
                    rawChartRecords = value.charts
                    chartMajorVersions = value.versions
                    songAliases = value.aliases
                    catalogStatus = value.revision.take(10)
                }
                try {
                    publish(withContext(Dispatchers.IO) { regional.local(profile.region) })
                    publish(withContext(Dispatchers.IO) { regional.refresh(profile.region) })
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) {
                    catalogStatus = if (overseasCatalog != null) "离线 · " + overseasCatalog?.revision?.take(10)
                        else "曲库载入失败，请重试"
                    Log.w(TAG, "Regional catalog unavailable", e)
                } finally { isChartCatalogLoading = false }
            }
            return
        }
        fittedRefreshRequest += 1
        scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            isChartCatalogLoading = true
            val localPrepared = withContext(Dispatchers.IO) { loadLocalChartCatalog()?.let {
                Triple(it, it.catalog.charts(), it.catalog.majorVersions())
            } }
            val localSnapshot = localPrepared?.first
            if (localSnapshot != null) {
                rawChartRecords = localPrepared.second
                chartMajorVersions = localPrepared.third
                Log.i(
                    TAG,
                    "Local song catalog ready in ${SystemClock.elapsedRealtime() - startedAt}ms: " +
                        "source=${localSnapshot.source.logName} songCount=${localSnapshot.songCount} " +
                        "chartCount=${localSnapshot.chartCount} jsonBytes=${localSnapshot.jsonBytes}",
                )
            } else {
                Log.w(TAG, "No local song catalog cache or bundled fallback available")
            }
            val localAliasSnapshot = withContext(Dispatchers.IO) {
                loadLocalAliasCatalog(rawChartRecords.mapTo(mutableSetOf()) { it.songId })
            }
            if (localAliasSnapshot != null) {
                songAliases = localAliasSnapshot.catalog
                songAliasSnapshot = localAliasSnapshot
                Log.i(
                    TAG,
                    "Local alias catalog ready: songCount=${localAliasSnapshot.songCount} " +
                        "aliasCount=${localAliasSnapshot.aliasCount} unmapped=${localAliasSnapshot.unmappedSongIds.size}",
                )
            }
            try {
                val networkStartedAt = SystemClock.elapsedRealtime()
                Log.i(TAG, "LXNS song catalog background refresh started")
                val networkPrepared = withContext(Dispatchers.IO) { refreshChartCatalog().let {
                    Triple(it, it.catalog.charts(), it.catalog.majorVersions())
                } }
                val networkSnapshot = networkPrepared.first
                rawChartRecords = networkPrepared.second
                chartMajorVersions = networkPrepared.third
                Log.i(
                    TAG,
                    "LXNS song catalog background refresh completed in " +
                        "${SystemClock.elapsedRealtime() - networkStartedAt}ms: " +
                        "songCount=${networkSnapshot.songCount} chartCount=${networkSnapshot.chartCount} " +
                        "jsonBytes=${networkSnapshot.jsonBytes}",
                )
            } catch (error: Exception) {
                val safeMessage = redactMessage(error.message ?: error::class.java.simpleName)
                Log.w(
                    TAG,
                    "LXNS song catalog background refresh failed after " +
                        "${SystemClock.elapsedRealtime() - startedAt}ms: $safeMessage; " +
                        "usingChartCount=${rawChartRecords.size}",
                )
            }
            try {
                val aliasSnapshot = withContext(Dispatchers.IO) {
                    refreshAliasCatalog(rawChartRecords.mapTo(mutableSetOf()) { it.songId })
                }
                songAliases = aliasSnapshot.catalog
                songAliasSnapshot = aliasSnapshot
                Log.i(
                    TAG,
                    "Community alias refresh completed: songCount=${aliasSnapshot.songCount} " +
                        "aliasCount=${aliasSnapshot.aliasCount} mapped=${aliasSnapshot.mappedSongCount} " +
                        "unmapped=${aliasSnapshot.unmappedSongIds.size}",
                )
            } catch (error: Exception) {
                val safeMessage = redactMessage(error.message ?: error::class.java.simpleName)
                Log.w(
                    TAG,
                    "Community alias refresh failed: $safeMessage; usingAliasCount=${songAliases.aliasCount}",
                )
            } finally {
                val local = withContext(Dispatchers.Default) {
                    regional.parser.enrichChina(rawChartRecords, chartMajorVersions, songAliases)
                }
                songAliases = local.aliases
                isChartCatalogLoading = false
            }
        }
    }

    fun startDivingFishUpload() {
        if (quickAuth.state.value.active) return
        val capturedToken = divingFishToken.trim()
        if (capturedToken.isBlank()) {
            uploadStatus = UploadRunStatus.Failed
            lastUploadError = "请先填写水鱼 Import Token。"
            return
        }
        if (scoreCount <= 0) {
            uploadStatus = UploadRunStatus.Failed
            lastUploadError = "请先导入成绩，再上传。"
            return
        }
        scope.launch {
            isUploading = true
            uploadStatus = UploadRunStatus.Uploading
            lastUploadError = null
            lastUploadResult = null
            stopCaptureBeforeUpload()
            updateUploadProgress(MaimaiUploadProgress(0, 1, "准备上传到水鱼"))
            try {
                val result = withContext(Dispatchers.IO) {
                    uploadToDivingFish(capturedToken) { progress ->
                        scope.launch { updateUploadProgress(progress) }
                    }
                }
                lastUploadResult = result
                uploadStatus = result.toUploadRunStatus()
                uploadProgressText = result.message
                uploadProgressFraction = if (result.success || result.hasCloudLocalDiff || result.completedWithSkippedScores) 1f else uploadProgressFraction
                Log.i(TAG, "Diving Fish upload completed: ${result.safeSummary()}")
            } catch (error: Exception) {
                val safeMessage = redactMessage(error.message ?: error::class.java.simpleName)
                lastUploadError = safeMessage
                uploadStatus = UploadRunStatus.Failed
                uploadProgressText = "上传失败：$safeMessage"
                Log.e(TAG, "Diving Fish upload failed: $safeMessage")
            } finally {
                isUploading = false
            }
        }
    }

    fun startDivingFishRebuild() {
        if (quickAuth.state.value.active) return
        val capturedToken = divingFishToken.trim()
        if (capturedToken.isBlank()) {
            uploadStatus = UploadRunStatus.Failed
            lastUploadError = "请先填写水鱼 Import Token。"
            return
        }
        if (scoreCount <= 0) {
            uploadStatus = UploadRunStatus.Failed
            lastUploadError = "请先导入成绩，再重建水鱼数据。"
            return
        }
        scope.launch {
            isUploading = true
            uploadStatus = UploadRunStatus.Uploading
            lastUploadError = null
            lastUploadResult = null
            stopCaptureBeforeUpload()
            updateUploadProgress(MaimaiUploadProgress(0, 1, "准备重建水鱼数据"))
            try {
                val result = withContext(Dispatchers.IO) {
                    rebuildDivingFish(capturedToken) { progress ->
                        scope.launch { updateUploadProgress(progress) }
                    }
                }
                lastUploadResult = result
                uploadStatus = result.toUploadRunStatus()
                uploadProgressText = result.message
                uploadProgressFraction = if (result.success || result.hasCloudLocalDiff || result.completedWithSkippedScores) 1f else uploadProgressFraction
                Log.i(TAG, "Diving Fish rebuild completed: ${result.safeSummary()}")
            } catch (error: Exception) {
                val safeMessage = redactMessage(error.message ?: error::class.java.simpleName)
                lastUploadError = safeMessage
                uploadStatus = UploadRunStatus.Failed
                uploadProgressText = "重建失败：$safeMessage"
                Log.e(TAG, "Diving Fish rebuild failed: $safeMessage")
            } finally {
                isUploading = false
            }
        }
    }

    fun startLxnsUpload() {
        if (quickAuth.state.value.active) return
        val capturedToken = lxnsToken.trim()
        if (capturedToken.isBlank()) {
            uploadStatus = UploadRunStatus.Failed
            lastUploadError = "请先填写落雪 LXNS User Token。"
            return
        }
        if (scoreCount <= 0) {
            uploadStatus = UploadRunStatus.Failed
            lastUploadError = "请先导入成绩，再上传。"
            return
        }
        scope.launch {
            isUploading = true
            uploadStatus = UploadRunStatus.Uploading
            lastUploadError = null
            lastUploadResult = null
            stopCaptureBeforeUpload()
            updateUploadProgress(MaimaiUploadProgress(0, 1, "准备上传到 LXNS"))
            try {
                val result = withContext(Dispatchers.IO) {
                    uploadToLxns(capturedToken) { progress ->
                        scope.launch { updateUploadProgress(progress) }
                    }
                }
                lastUploadResult = result
                uploadStatus = result.toUploadRunStatus()
                uploadProgressText = result.message
                uploadProgressFraction = if (result.success || result.completedWithSkippedScores) 1f else uploadProgressFraction
                Log.i(TAG, "LXNS upload completed: ${result.safeSummary()}")
            } catch (error: Exception) {
                val safeMessage = redactMessage(error.message ?: error::class.java.simpleName)
                lastUploadError = safeMessage
                uploadStatus = UploadRunStatus.Failed
                uploadProgressText = "上传失败：$safeMessage"
                Log.e(TAG, "LXNS upload failed: $safeMessage")
            } finally {
                isUploading = false
            }
        }
    }

    fun startManualCookieImport() {
        if (!batteryAccess.importAllowed) return
        if (quickAuth.state.value.active || ImportTaskStore.state.value.busy) return
        if (ImportTaskStore.state.value.busy) {
            Toast.makeText(context, "已有捕获或导入任务，请先结束当前任务", Toast.LENGTH_SHORT).show()
            return
        }
        if (wahlapCookieInput.isBlank()) {
            lastImportError = "请先粘贴 Wahlap Cookie 或 Reqable 请求头。"
            importStatus = ImportRunStatus.Failed
            return
        }
        try {
            ImportForegroundService.start(context, wahlapCookieInput.trim())
            requestNotifications()
        } catch (error: Exception) {
            lastImportError = redactMessage(error.message ?: "无法启动后台导入")
            importStatus = ImportRunStatus.Failed
        }
    }

    var handledImportExecution by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        ImportTaskStore.state.collect { task ->
            if (overseas || task.profileId != profile.id) return@collect
            isImporting = task.phase == ImportTaskPhase.Running
            importProgress = task.progress
            lastRealResult = task.result
            lastImportError = task.error
            importDiagnosticDetails = task.diagnostics
            importStatus = when (task.phase) {
                ImportTaskPhase.Idle, ImportTaskPhase.Waiting -> ImportRunStatus.Idle
                ImportTaskPhase.Running -> ImportRunStatus.Importing
                ImportTaskPhase.AuthRetryAvailable -> ImportRunStatus.Failed
                ImportTaskPhase.Finished -> when {
                    task.complete -> ImportRunStatus.Success
                    task.succeeded -> ImportRunStatus.PartialSuccess
                    else -> ImportRunStatus.Failed
                }
            }
            if (task.phase == ImportTaskPhase.Finished && task.executionId != handledImportExecution) {
                refreshState()
                handledImportExecution = task.executionId
                if (task.succeeded) automaticRatingRequestId += 1
            }
        }
        }
    }

    fun stopHookCapture() {
        quickAuth.cancel()
        ImportForegroundService.cancelWaiting(context)
        stopVpnService(context)
        WahlapHookHttpService.stop(context)
    }

    LaunchedEffect(Unit) {
        refreshState()
        refreshChartRecords()
    }


    val pending by produceState<List<ScoreRecord>>(emptyList(), scores, chartRecords) {
        value = if (chartRecords.isEmpty() || scores.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            val linked = matchChartsForScores(chartRecords, scores)
            scores.filterNot { it.id in linked }
        }
    }
    LaunchedEffect(isScoreStateLoaded, scores, chartRecords, pending) {
        if (!isScoreStateLoaded) return@LaunchedEffect
        val unmatchedScoreCount = if (chartRecords.isEmpty()) scores.size else pending.size
        val ratingReady = scores.isNotEmpty() && chartRecords.isNotEmpty() && unmatchedScoreCount < scores.size
        Log.i(
            TAG,
            "Scores startup rating state: scoreCount=${scores.size} " +
                "cachedChartCount=${chartRecords.size} unmatchedScoreCount=$unmatchedScoreCount " +
                "ratingReady=$ratingReady elapsedMs=${SystemClock.elapsedRealtime() - startupStartedAtMs}",
        )
        if (ratingReady && !isRatingReadyLogged) {
            isRatingReadyLogged = true
            Log.i(
                TAG,
                "Scores startup rating ready in ${SystemClock.elapsedRealtime() - startupStartedAtMs}ms: " +
                    "scoreCount=${scores.size} chartCount=${chartRecords.size} unmatchedScoreCount=$unmatchedScoreCount",
            )
        }
    }

    val computed by produceState<VisitSnapshot?>(null, scores, chartRecords, chartMajorVersions, lastImport, isScoreStateLoaded) {
        value = if (chartRecords.isEmpty() || !isScoreStateLoaded) null else withContext(Dispatchers.Default) {
            visitSnapshot(scores, chartRecords, chartMajorVersions, lastImport?.id)
        }
    }
    val snapshot = computed?.takeIf { it.batchId == lastImport?.id }
    LaunchedEffect(automaticRatingRequestId, snapshot) {
        if (automaticRatingRequestId <= 0 || automaticRatingRequestId == processedAutomaticRatingRequestId) {
            return@LaunchedEffect
        }
        if (scores.isEmpty() || chartRecords.isEmpty()) return@LaunchedEffect
        val rating = snapshot?.rating?.takeIf { it > 0 } ?: return@LaunchedEffect
        val inserted = withContext(Dispatchers.IO) {
            repository.recordAutomaticRating(
                recordedAtEpochMillis = System.currentTimeMillis(),
                rating = rating,
            )
        }
        ratingHistory = withContext(Dispatchers.IO) { repository.ratingHistory() }
        processedAutomaticRatingRequestId = automaticRatingRequestId
        Log.i(TAG, "Rating history automatic snapshot completed: inserted=$inserted rating=$rating")
    }

    val selectedChartKey = when (selectedTab) {
        AppTab.Home -> homeSelectedChartKey
        AppTab.Charts -> chartsSelectedChartKey
        AppTab.Visit -> visitSelectedChartKey
        AppTab.Import, AppTab.Tools -> null
    }
    val selectedChartIdentity = ChartIdentity.parseStableKey(selectedChartKey)
    val currentVersionId = remember(chartMajorVersions, chartRecords) {
        resolveCurrentMaimaiVersion(chartMajorVersions, chartRecords)?.majorVersion?.id
    }
    val clearSelectedChart: () -> Unit = {
        when (selectedTab) {
            AppTab.Home -> homeSelectedChartKey = null
            AppTab.Charts -> chartsSelectedChartKey = null
            AppTab.Visit -> visitSelectedChartKey = null
            AppTab.Import, AppTab.Tools -> Unit
        }
    }
    val selectChart: (ChartIdentity) -> Unit = { identity ->
        when (selectedTab) {
            AppTab.Home -> homeSelectedChartKey = identity.stableKey()
            AppTab.Charts -> chartsSelectedChartKey = identity.stableKey()
            AppTab.Visit -> visitSelectedChartKey = identity.stableKey()
            AppTab.Import, AppTab.Tools -> Unit
        }
    }
    BackHandler(enabled = selectedChartIdentity != null, onBack = clearSelectedChart)
    BackHandler(
        enabled = selectedChartIdentity == null && selectedTab == AppTab.Home && playerProgressDestination != null,
    ) {
        playerProgressDestination = null
    }
    BackHandler(
        enabled = selectedChartIdentity == null && selectedTab == AppTab.Tools && isSettingsOpen,
    ) {
        isSettingsOpen = false
    }

    val onTabSelected: (AppTab) -> Unit = select@{ tab ->
        if (writing) return@select
        if (tab != AppTab.Charts) playedPresetActive = false
        selectedTab = tab
    }
    ChartQueryPrewarmer(
        charts = chartRecords,
        scores = scores,
        majorVersions = chartMajorVersions,
        aliases = songAliases,
        playedPresetActive = playedPresetActive,
    )
    // Give every tab destination its own saveable-state registry so switching tabs does not reset its UI.
    val screenStateKey = when {
        selectedChartKey != null -> "${selectedTab.name}:chart:$selectedChartKey"
        selectedTab == AppTab.Home && showB50Poster && experimentalFeatures -> "Home:b50-poster"
        selectedTab == AppTab.Home && playerProgressDestination != null ->
            "${AppTab.Home.name}:progress:${requireNotNull(playerProgressDestination).name}"
        selectedTab == AppTab.Tools && isSettingsOpen -> "${AppTab.Tools.name}:settings"
        else -> "${selectedTab.name}:root"
    }
    val recap by produceState<VisitRecap?>(null, snapshot, visits.active, visits.goals, authTask.complete) {
        val latest = snapshot
        value = if (!visits.active || latest == null) null else withContext(Dispatchers.Default) {
            visits.baseline()?.let { before ->
                compareVisit(before, latest, visits.goals, lastImport?.source?.endsWith(":partial") == true ||
                    (!overseas && authTask.succeeded && !authTask.complete))
            }
        }
    }
    var reviewing by remember { mutableStateOf(false) }
    if (reviewing) ReviewScores(pending, chartRecords, { score, chart ->
        scope.launch {
            val ok = withContext(Dispatchers.IO) { repository.resolveLegacy(score, chart) }
            if (ok) refreshState()
            Toast.makeText(context, if (ok) "已匹配谱面" else "目标已有成绩或记录已变化，保留原记录", Toast.LENGTH_SHORT).show()
        }
    }) { reviewing = false }
    val browse: @Composable (Modifier) -> Unit = { pane ->
        CompositionLocalProvider(LocalChartPlayCounts provides playCounts,
                    LocalChartPlayCountIndex provides playCountIndex) { ChartQueryScreen(
                    charts = chartRecords,
                    scores = scores,
                    majorVersions = chartMajorVersions,
                    aliases = songAliases,
                    isLoading = isChartCatalogLoading,
                    onRefresh = ::refreshChartRecords,
                    playedPresetActive = playedPresetActive,
                    onDismissPlayedPreset = { playedPresetActive = false },
                    scrollToTopRequestId = scrollToTopRequestId,
                    onChartSelected = selectChart,
                    modifier = pane,
                ) }

    }
    val locked = authTask.busy || quickAuthState.active || isUploading || writing || isHookRunning
    val recent = recap?.gain?.let { "本次出勤 " + (if (it > 0) "+" else "") + it }
        ?: lastImport?.let { "新增 " + it.inserted + "  ·  更新 " + it.updated } ?: ""
    val actions = SongActions(
        planned = visits.goals.mapTo(mutableSetOf()) { it.key },
        add = { chart, target ->
            visits.add(chart, target)
            Toast.makeText(context, "已加入出勤 · " + chart.title, Toast.LENGTH_SHORT).show()
        },
        compare = { chart -> AcrossServers(chart, profiles, scores, regional, loadLocalChartCatalog) },
        openImport = openImport, recent = recent, status = catalogStatus, missing = pending.size, openMissing = { reviewing = true },
    )
    CompositionLocalProvider(LocalSongActions provides actions) {
    AdaptiveNavigationScaffold(
        topBar = {
            ProfileBar(profiles, locked, selectedTab == AppTab.Import, showProfiles, {
                showProfiles = it
                if (!it && !overseas && profiles.current.id == profile.id) consume()
            }, openImport, { if (!writing) closeImport() })
        },
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        onSelectedTabReselected = { scrollToTopRequestId += 1 },
    ) { innerPadding ->
        val modifier = Modifier.padding(innerPadding)
        val dual = LocalConfiguration.current.screenWidthDp >= 840 && selectedTab == AppTab.Charts
        Row(modifier.fillMaxSize()) {
            if (dual && selectedChartIdentity != null) {
                screenStateHolder.SaveableStateProvider("Charts:root") { browse(Modifier.weight(1f)) }
                androidx.compose.material3.VerticalDivider()
            }
        val entrance = remember(screenStateKey) { androidx.compose.animation.core.Animatable(.0f) }
        LaunchedEffect(entrance) {
            entrance.animateTo(1f, androidx.compose.animation.core.tween(145))
        }
        val modifier = Modifier.weight(1f).graphicsLayer {
            alpha = .74f + .26f * entrance.value
            translationY = (1f - entrance.value) * 6.dp.toPx()
        }
        screenStateHolder.SaveableStateProvider(screenStateKey) {
            if (selectedChartIdentity != null) {
                CompositionLocalProvider(LocalConstantSyncStatus provides ConstantSyncStatus(
                    fittedSnapshot?.updatedAt, japaneseSnapshot?.checkedAt,
                    japaneseSnapshot?.sourceModifiedAt?.takeIf { it > 0 }, japaneseStatus,
                )) {
                ChartDetailScreen(
                    playCounts = playCounts,
                    identity = selectedChartIdentity,
                    charts = chartRecords,
                    scores = scores,
                    aliases = songAliases,
                    aliasStatus = songAliasSnapshot?.let { snapshot ->
                        AliasDataStatus(
                            sourceLabel = when (snapshot.source) {
                                SongAliasSource.Network -> "社区别名在线刷新"
                                SongAliasSource.FileCache -> "社区别名本地缓存"
                            },
                            fetchedAtEpochMillis = snapshot.fetchedAtEpochMillis,
                            contentVersion = snapshot.contentVersion,
                            songCount = snapshot.songCount,
                            aliasCount = snapshot.aliasCount,
                            unmappedSongCount = snapshot.unmappedSongIds.size,
                        )
                    },
                    currentVersionId = currentVersionId,
                    scrollToTopRequestId = scrollToTopRequestId,
                    onBack = clearSelectedChart,
                    onChartSelected = selectChart,
                    modifier = modifier,
                )
                }
            } else if (selectedTab == AppTab.Home && showB50Poster && experimentalFeatures) {
                B50PosterScreen(
                    scores = scores, charts = chartRecords, majorVersions = chartMajorVersions,
                    loadProfile = { B50PlayerStore(context, profile.suffix).load() },
                    profileRevision = B50PlayerStore(context, profile.suffix).revision,
                    onBack = { showB50Poster = false },
                    scrollToTopRequestId = scrollToTopRequestId, modifier = modifier,
                )
            } else if (selectedTab == AppTab.Home && playerProgressDestination != null) {
                PlayerProgressScreen(
                    destination = requireNotNull(playerProgressDestination),
                    scores = scores,
                    charts = chartRecords,
                    majorVersions = chartMajorVersions,
                    onDestinationChanged = { playerProgressDestination = it },
                    onBack = { playerProgressDestination = null },
                    onChartSelected = selectChart,
                    scrollToTopRequestId = scrollToTopRequestId,
                    modifier = modifier,
                )
            } else when (selectedTab) {
                AppTab.Home -> ScoresScreen(
                    calculated = snapshot?.bestSet,
                    isLoading = !isScoreStateLoaded || (scores.isNotEmpty() && snapshot == null),
                    onOpenB50Poster = if (!overseas && experimentalFeatures) ({ showB50Poster = true }) else null,
                    scores = scores,
                    charts = chartRecords,
                    majorVersions = chartMajorVersions,
                    onOpenPlayedCharts = {
                        playedPresetActive = true
                        chartsSelectedChartKey = null
                        selectedTab = AppTab.Charts
                    },
                    onOpenPlates = {
                        playerProgressDestination = PlayerProgressDestination.PLATES
                    },
                    onOpenRecommendations = {
                        playerProgressDestination = PlayerProgressDestination.RECOMMENDATIONS
                    },
                    onChartSelected = selectChart,
                    scrollToTopRequestId = scrollToTopRequestId,
                    modifier = modifier,
                )

                AppTab.Import -> if (overseas) {
                    OfflineImportScreen(profile, overseasCatalog.takeIf { isScoreStateLoaded }, regional, repository,
                        scores, incoming, consume, { writing = it }, {
                            refreshState()
                            Toast.makeText(context, if (it) "部分成绩已导入" else "导入完成", Toast.LENGTH_SHORT).show()
                            automaticRatingRequestId++
                            selectedTab = if (visits.active) AppTab.Visit else AppTab.Home
                        }, modifier)
                } else ImportScreen(
                    diagnosticReport = diagnosticReport,
                    diagnosticStorageFailed = diagnosticStorageFailed,
                    onExportDiagnostic = exportDiagnostic,
                    onCopyDiagnosticSummary = {
                        diagnosticReport?.let { report ->
                            copyTextToClipboard(context, "FluentMai 导入诊断摘要",
                                dev.fluentmai.android.feature.importflow.diagnosticSummary(report))
                            Toast.makeText(context, "已复制诊断摘要", Toast.LENGTH_SHORT).show()
                        }
                    },
                    moduleBackgroundColor = chartCardContainerColor(),
                    realImportSummary = if (isImporting) importProgress?.detail
                        else if (authTask.busy || quickAuthState.active) null else lastRealResult?.summaryText(),
                    importProgress = importProgress,
                    importStatus = if (quickAuthState.active && !authTask.busy) "正在准备授权" else importStatus.label,
                    errorMessage = if (quickAuthState.active && !authTask.busy) null else lastImportError,
                    onCopyImportError = importDiagnosticDetails?.takeIf { !authTask.busy && !quickAuthState.active && it.isNotBlank() }?.let { details ->
                        {
                            copyTextToClipboard(context, "FluentMai 导入详细报错", sanitizeImportDiagnostic(details))
                            Toast.makeText(context, "已复制详细报错（已移除敏感信息）", Toast.LENGTH_SHORT).show()
                        }
                    },
                    hookStatus = quickAuthState.message ?: hookStatus,
                    isHookRunning = isHookRunning,
                    divingFishToken = divingFishToken,
                    lxnsToken = lxnsToken,
                    uploadStatus = uploadStatus.label,
                    uploadSummary = lastUploadResult?.summaryText(),
                    uploadErrorMessage = lastUploadError,
                    uploadProgressText = uploadProgressText,
                    uploadProgressFraction = uploadProgressFraction,
                    scoreCount = scoreCount,
                    isImporting = isImporting,
                    isUploading = isUploading,
                    authRetryAvailable = authTask.phase == ImportTaskPhase.AuthRetryAvailable,
                    isAuthorizing = authTask.phase == ImportTaskPhase.Waiting,
                    quickAuthActive = quickAuthState.quick && quickAuthState.active && quickAuthState.phase != QuickAuthPhase.ManualWaiting,
                    capturePreparing = quickAuthState.phase in setOf(QuickAuthPhase.RequestingVpnPermission, QuickAuthPhase.StartingCapture, QuickAuthPhase.WaitingCaptureReady),
                    onQuickAuthorization = requestWechatAuthorization,
                    wahlapCookieInput = wahlapCookieInput,
                    onStopHookCapture = ::stopHookCapture,
                    onWahlapCookieInputChanged = { value -> wahlapCookieInput = value },
                    onImportWahlapCookie = ::startManualCookieImport,
                    onDivingFishTokenChanged = { token ->
                        divingFishToken = token
                        runCatching { uploadTokenStore.divingFishToken = token }
                            .onFailure {
                                Toast.makeText(context, "水鱼 Token 保存失败，请重新输入或粘贴后重试。", Toast.LENGTH_LONG).show()
                            }
                    },
                    onLxnsTokenChanged = { token ->
                        lxnsToken = token
                        runCatching { uploadTokenStore.lxnsToken = token }
                            .onFailure {
                                Toast.makeText(context, "落雪 Token 保存失败，请重新输入或粘贴后重试。", Toast.LENGTH_LONG).show()
                            }
                    },
                    onUploadDivingFish = ::startDivingFishUpload,
                    onRebuildDivingFish = ::startDivingFishRebuild,
                    onUploadLxns = ::startLxnsUpload,
                    scrollToTopRequestId = scrollToTopRequestId,
                    modifier = modifier,
                )

                AppTab.Charts -> browse(modifier)
                AppTab.Visit -> VisitScreen(visits, chartRecords, snapshot, recap, selectChart,
                    { selectedTab = AppTab.Charts }, openImport, modifier)
                AppTab.Tools -> if (isSettingsOpen) {
                    SettingsScreen(
                        showChinaOptions = !overseas,
                        importBatteryStatus = batteryAccess.status,
                        onOpenImportBatterySettings = batteryAccess.openSettings,
                        importBatterySettingsEnabled = !quickAuthState.active && !authTask.busy &&
                            !batteryAccess.savingChoice && !batteryAccess.settingsPending,
                        onEditThumbnail = { componentEditor = ComponentEditor.Thumbnail },
                        onEditDetails = { componentEditor = ComponentEditor.Details },
                        onResetSettings = {
                            onResetSettings()
                            componentSettings.reset()
                            resetChartFilters()
                            playedPresetActive = false
                            settingsResetRevision += 1
                            Toast.makeText(context, "已恢复默认设置", Toast.LENGTH_SHORT).show()
                        },
                        efficientPc = efficientPc,
                        onEfficientPcChanged = onEfficientPcChanged,
                        themeMode = themeMode,
                        experimentalFeatures = experimentalFeatures,
                        onExperimentalFeaturesChanged = onExperimentalFeaturesChanged,
                        onThemeModeChanged = onThemeModeChanged,
                        automaticUpdates = automaticUpdates,
                        onAutomaticUpdatesChanged = onAutomaticUpdatesChanged,
                        appVersion = APP_VERSION,
                        quarantineCount = quarantineCount,
                        records = quarantineRecords,
                        onBack = { isSettingsOpen = false },
                        scrollToTopRequestId = scrollToTopRequestId,
                        modifier = modifier,
                    )
                } else {
                    ToolboxScreen(
                        showChinaOptions = !overseas,
                        charts = chartRecords,
                        majorVersions = chartMajorVersions,
                        ratingHistory = ratingHistory,
                        playRecords = playRecords,
                        onAddManualRating = { recordedAt, rating, note ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    repository.addManualRating(recordedAt, rating, note)
                                }
                                ratingHistory = withContext(Dispatchers.IO) { repository.ratingHistory() }
                            }
                        },
                        onUpdateManualRating = { id, recordedAt, rating, note ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    repository.updateManualRating(id, recordedAt, rating, note)
                                }
                                ratingHistory = withContext(Dispatchers.IO) { repository.ratingHistory() }
                            }
                        },
                        onDeleteManualRating = { id ->
                            scope.launch {
                                withContext(Dispatchers.IO) { repository.deleteManualRating(id) }
                                ratingHistory = withContext(Dispatchers.IO) { repository.ratingHistory() }
                            }
                        },
                        onOpenSettings = { isSettingsOpen = true },
                        scrollToTopRequestId = scrollToTopRequestId,
                        modifier = modifier,
                    )
                }
            }
        }
    }
        }
    }
}

internal enum class AppTab(
    val label: String,
    val icon: ImageVector,
) {
    Home("成绩", Icons.Filled.Leaderboard),
    Import("导入", Icons.Filled.PlayArrow),
    Charts("曲库", Icons.Filled.LibraryMusic),
    Visit("出勤", Icons.Filled.EventAvailable),
    Tools("工具", Icons.Filled.Widgets),
}

private enum class ImportRunStatus(val label: String) {
    Idle("未开始"),
    Importing("导入中"),
    Success("成功"),
    PartialSuccess("成绩已导入，PC 或游玩记录未完整同步"),
    Failed("失败"),
}

private enum class UploadRunStatus(val label: String) {
    Idle("未开始"),
    Uploading("上传中"),
    Success("成功"),
    PartialUpload("部分上传，部分谱面平台暂不支持"),
    Unsupported("未上传，平台暂不支持这些谱面"),
    CloudMismatch("已上传，校验不一致"),
    Failed("失败"),
}

private fun ImportResult.safeSummary(): String =
    "inserted=$inserted duplicate=$skippedDuplicate quarantined=$quarantined rejected=$rejected"

private fun RealWahlapImportResult.safeSummary(): String =
    "${importResult.safeSummary()} parsed=$parsedRecordCount " +
        "fetchedDifficulties=$fetchedDifficultyCount failedDifficulties=$failedDifficultyCount " +
        "supplementalPages=$fetchedSupplementalPageCount supplementalParsed=$parsedSupplementalRecordCount"

private fun RealWahlapImportResult.summaryText(): String =
    "新增 ${importResult.inserted} 条，跳过重复 ${importResult.skippedDuplicate} 条，" +
        "隔离 ${importResult.quarantined} 条，拒绝 ${importResult.rejected} 条，" +
        "失败难度 $failedDifficultyCount 个，解析 $parsedRecordCount 条，" +
        "补充页 $fetchedSupplementalPageCount 个，补充解析 $parsedSupplementalRecordCount 条" +
        (if (activityCaptureAttempted) "\n本次读取 $fetchedPlayRecordCount 条最近游玩记录（重复记录不会重复保存），同步 $fetchedPlayCountCharts 张谱面的 PC" else "") +
        (if (activityWarnings.isNotEmpty()) "\n部分记录未同步，原有数据已保留：\n${activityWarnings.joinToString("\n")}" else "")

private fun MaimaiUploadResult.safeSummary(): String =
    "platform=${platform.name} success=$success status=$statusCode uploaded=$uploadedScoreCount " +
        "updated=$updatedCount created=$createdCount " +
        "unsupported=${skippedScores.size} compatibilityComplete=$completedWithSkippedScores " +
        "cloudOnly=${syncDiff?.cloudOnly?.size ?: 0} localOnly=${syncDiff?.localOnly?.size ?: 0} " +
        "mismatched=${syncDiff?.valueMismatches?.size ?: 0}"

private fun MaimaiUploadResult.summaryText(): String =
    "${platform.displayName}: ${displayStatusText()}，" +
        "$uploadedScoreCount 条成绩，HTTP $statusCode，$message"

private fun MaimaiUploadResult.toUploadRunStatus(): UploadRunStatus =
    when {
        success -> UploadRunStatus.Success
        completedWithSkippedScores && uploadedScoreCount > 0 -> UploadRunStatus.PartialUpload
        completedWithSkippedScores -> UploadRunStatus.Unsupported
        hasCloudLocalDiff -> UploadRunStatus.CloudMismatch
        else -> UploadRunStatus.Failed
    }

private fun MaimaiUploadResult.displayStatusText(): String =
    when {
        success -> "成功"
        completedWithSkippedScores && uploadedScoreCount > 0 -> "部分上传"
        completedWithSkippedScores -> "平台暂不支持"
        hasCloudLocalDiff -> "已上传，校验不一致"
        else -> "失败"
    }

private fun startVpnService(context: Context) {
    val intent = Intent(context, LocalVpnService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

private fun stopVpnService(context: Context) {
    context.startService(Intent(context, LocalVpnService::class.java).apply {
        action = LocalVpnService.DISCONNECT_INTENT
    })
    WahlapHookBridge.setVpnRunning(false)
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
