package dev.fluentmai.android.feature.importflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

const val DIVING_FISH_REBUILD_CONFIRMATION_PHRASE = "我确认清空云端"

fun isDivingFishRebuildConfirmationAccepted(input: String): Boolean =
    input.trim() == DIVING_FISH_REBUILD_CONFIRMATION_PHRASE

@Composable
fun ImportScreen(
    realImportSummary: String?,
    importStatus: String,
    errorMessage: String?,
    hookStatus: String,
    isHookRunning: Boolean,
    divingFishToken: String,
    lxnsToken: String,
    uploadStatus: String,
    uploadSummary: String?,
    uploadErrorMessage: String?,
    uploadProgressText: String?,
    uploadProgressFraction: Float?,
    scoreCount: Int,
    isImporting: Boolean,
    isUploading: Boolean,
    wahlapCookieInput: String,
    onStopHookCapture: () -> Unit,
    onWahlapCookieInputChanged: (String) -> Unit,
    onImportWahlapCookie: () -> Unit,
    onDivingFishTokenChanged: (String) -> Unit,
    onLxnsTokenChanged: (String) -> Unit,
    onUploadDivingFish: () -> Unit,
    onRebuildDivingFish: () -> Unit,
    onUploadLxns: () -> Unit,
    scrollToTopRequestId: Int = 0,
    modifier: Modifier = Modifier,
    moduleBackgroundColor: Color = MaterialTheme.colorScheme.surface,
    onCopyImportError: (() -> Unit)? = null,
    importProgress: dev.fluentmai.android.core.model.ImportProgress? = null,
    authRetryAvailable: Boolean = false,
    isAuthorizing: Boolean = false,
    quickAuthActive: Boolean = false,
    capturePreparing: Boolean = false,
    onQuickAuthorization: () -> Unit = {},
    diagnosticReport: dev.fluentmai.android.core.model.ImportDiagnosticReport? = null,
    diagnosticStorageFailed: Boolean = false,
    onExportDiagnostic: () -> Unit = {},
    onCopyDiagnosticSummary: () -> Unit = {},
) {
    val isBusy = isImporting || isUploading || quickAuthActive || capturePreparing
    val otherActionsBlocked = isBusy || isAuthorizing
    var showRebuildConfirmation by remember { mutableStateOf(false) }
    var rebuildConfirmationInput by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    var handledScrollToTopRequestId by remember { mutableStateOf(scrollToTopRequestId) }
    LaunchedEffect(scrollToTopRequestId) {
        if (scrollToTopRequestId != handledScrollToTopRequestId) {
            handledScrollToTopRequestId = scrollToTopRequestId
            scrollState.animateScrollTo(0)
        }
    }

    if (showRebuildConfirmation) {
        AlertDialog(
            onDismissRequest = {
                showRebuildConfirmation = false
                rebuildConfirmationInput = ""
            },
            title = { Text(text = "重建水鱼数据") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "此操作将删除水鱼云端你的全部 maimai 成绩，并用本地 $scoreCount 条重建。此操作不可撤销。仅用于清理云端脏数据，日常同步请用“上传到水鱼”按钮。",
                    )
                    OutlinedTextField(
                        value = rebuildConfirmationInput,
                        onValueChange = { rebuildConfirmationInput = it },
                        label = { Text(text = "输入：$DIVING_FISH_REBUILD_CONFIRMATION_PHRASE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRebuildConfirmation = false
                        rebuildConfirmationInput = ""
                        onRebuildDivingFish()
                    },
                    enabled = isDivingFishRebuildConfirmationAccepted(rebuildConfirmationInput),
                ) {
                    Text(text = "清空并重建")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRebuildConfirmation = false
                        rebuildConfirmationInput = ""
                    },
                ) {
                    Text(text = "取消")
                }
            },
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1000.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = moduleBackgroundColor,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "微信授权", style = MaterialTheme.typography.titleMedium)
                if (authRetryAvailable) {
                    Text(text = "华立登录未成功", style = MaterialTheme.typography.titleMedium)
                    Text(text = "本次授权已失效，请重新授权")
                }
                Text(text = hookStatus)
                Button(
                    onClick = onQuickAuthorization,
                    enabled = !otherActionsBlocked,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = if (authRetryAvailable) "重新授权并打开微信" else "立即微信授权")
                }
                Text(text = "授权链接会自动复制并打开微信，请粘贴发送后立即点开。", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = onStopHookCapture,
                    enabled = (isHookRunning || isAuthorizing || capturePreparing) && !isImporting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Filled.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "停止捕获")
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = moduleBackgroundColor,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "导入状态", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    onCopyImportError?.let { copy ->
                        TextButton(onClick = copy) {
                            Text("复制详细报错", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Text(text = importStatus)
                importProgress?.let { ImportProgressPanel(it, isImporting) }
                if (!isImporting || importProgress == null) Text(text = realImportSummary ?: "点击“立即微信授权”后，按提示在微信完成授权，成绩将自动导入。")
                errorMessage?.let { Text(text = it, color = MaterialTheme.colorScheme.error) }
            }
        }

        var manual by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.material3.TextButton(onClick = { manual = !manual }) {
            Text(if (manual) "收起手动导入" else "使用 Cookie 手动导入")
        }
        if (manual) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = moduleBackgroundColor,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = "手动导入", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = wahlapCookieInput,
                    onValueChange = onWahlapCookieInputChanged,
                    enabled = !otherActionsBlocked,
                    label = { Text(text = "Cookie / Reqable 请求头") },
                    visualTransformation = PasswordVisualTransformation(),
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = onImportWahlapCookie,
                    enabled = !otherActionsBlocked && wahlapCookieInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = if (isImporting) "导入中" else "使用 Cookie 导入本地成绩")
                }
            }
        }

        }
        ImportDiagnosticPanel(diagnosticReport, diagnosticStorageFailed,
            onExportDiagnostic, onCopyDiagnosticSummary)

        Text(text = "上传", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = divingFishToken,
            onValueChange = onDivingFishTokenChanged,
            enabled = !otherActionsBlocked,
            label = { Text(text = "水鱼 Import Token") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onUploadDivingFish,
            enabled = !otherActionsBlocked && scoreCount > 0 && divingFishToken.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Filled.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = if (isUploading) "上传中" else "上传到水鱼")
        }
        OutlinedButton(
            onClick = {
                rebuildConfirmationInput = ""
                showRebuildConfirmation = true
            },
            enabled = !otherActionsBlocked && scoreCount > 0 && divingFishToken.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Filled.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "重建水鱼数据（清理异常）")
        }
        OutlinedTextField(
            value = lxnsToken,
            onValueChange = onLxnsTokenChanged,
            enabled = !otherActionsBlocked,
            label = { Text(text = "落雪 LXNS User Token") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onUploadLxns,
            enabled = !otherActionsBlocked && scoreCount > 0 && lxnsToken.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Filled.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = if (isUploading) "上传中" else "上传到落雪")
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = moduleBackgroundColor,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = "上传状态", style = MaterialTheme.typography.titleMedium)
                Text(text = uploadStatus)
                if (isUploading || uploadProgressText != null) {
                    val progress = uploadProgressFraction?.coerceIn(0f, 1f)
                    if (progress == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    uploadProgressText?.let { text ->
                        val prefix = progress?.let { "${(it * 100).toInt()}% · " }.orEmpty()
                        Text(text = prefix + text, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(text = uploadSummary ?: "本地已有 $scoreCount 条成绩可上传。")
                    uploadErrorMessage?.let { Text(text = it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}
