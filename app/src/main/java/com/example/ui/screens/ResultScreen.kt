package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.AiProviderFactory
import com.example.data.remote.DebugPreviewSimulationMode
import com.example.domain.AiDeepScanError
import com.example.domain.AiDeepScanResult
import com.example.domain.AppLanguage
import com.example.domain.HybridRiskCombiner
import com.example.domain.RiskAnalysisResult
import com.example.domain.RiskFlag
import com.example.domain.RiskVerdict
import com.example.ui.components.LanguageSwitcherPill
import com.example.ui.components.VerdictBadge
import com.example.ui.localization.appString
import com.example.ui.theme.SafeLinkTheme
import com.example.viewmodel.AiDeepScanUiState
import com.example.viewmodel.SafeLinkUiState
import kotlinx.coroutines.launch

@Composable
fun ResultScreen(
    result: RiskAnalysisResult,
    language: AppLanguage,
    uiState: SafeLinkUiState,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRequestAiDeepScan: () -> Unit,
    onConfirmAiDeepScan: (redactSensitiveDigits: Boolean) -> Unit,
    onDismissAiConsent: () -> Unit,
    onSelectDebugPreviewMode: (DebugPreviewSimulationMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val aiSuccess = (uiState.aiDeepScanState as? AiDeepScanUiState.Success)?.assessment
    val hybridAssessment = remember(result, aiSuccess) {
        aiSuccess ?: HybridRiskCombiner.combine(result, null)
    }
    val displayedVerdict = hybridAssessment.combinedVerdict

    val semantic = SafeLinkTheme.colors
    val verdictLabel = when (displayedVerdict) {
        RiskVerdict.SAFE -> appString(R.string.verdict_safe)
        RiskVerdict.SUSPICIOUS -> appString(R.string.verdict_suspicious)
        RiskVerdict.HIGH_RISK -> appString(R.string.verdict_high_risk)
    }
    val verdictSummary = when (displayedVerdict) {
        RiskVerdict.SAFE -> appString(R.string.verdict_safe_summary)
        RiskVerdict.SUSPICIOUS -> appString(R.string.verdict_suspicious_summary)
        RiskVerdict.HIGH_RISK -> appString(R.string.verdict_high_risk_summary)
    }
    val linksSummaryForShare = if (result.extractedUrls.isEmpty()) {
        appString(R.string.result_no_links)
    } else {
        result.extractedUrls.joinToString(", ")
    }
    val shareMessage = appString(
        R.string.share_warning_template,
        verdictLabel,
        result.score,
        linksSummaryForShare
    )
    val shareChooserTitle = appString(R.string.share_chooser_title)
    val copiedToast = appString(R.string.copied_warning_toast)

    if (uiState.isAiConsentDialogVisible) {
        AiConsentDialog(
            hasSensitiveDigits = uiState.hasSensitiveDigitsWarning,
            onDismiss = onDismissAiConsent,
            onConfirmSend = onConfirmAiDeepScan
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("result_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = appString(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = appString(R.string.result_screen_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }

            // Instant trilingual toggle right on the Result screen
            LanguageSwitcherPill(
                selectedLanguage = language,
                onSelectLanguage = onSelectLanguage
            )

            // Risk Score Gauge Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder),
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedRiskGauge(
                        score = result.score,
                        verdict = displayedVerdict
                    )
                    if (hybridAssessment.aiResult != null) {
                        Text(
                            text = appString(R.string.ai_combined_verdict_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    VerdictBadge(
                        verdict = displayedVerdict,
                        modifier = Modifier.testTag("result_verdict_badge")
                    )
                    Text(
                        text = verdictSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (hybridAssessment.wasConservativelyHeld) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semantic.highRiskContainer
                        ) {
                            Text(
                                text = appString(R.string.ai_conservative_override_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.highRiskAccent,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Extracted Link / Domain Preview Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = appString(R.string.result_links_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Never auto-opens notice pill
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = appString(R.string.result_never_auto_opens),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    if (result.extractedLinks.isEmpty()) {
                        Text(
                            text = appString(R.string.result_no_links),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        result.extractedLinks.forEach { linkInfo ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = appString(R.string.result_domain_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = linkInfo.domain,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = linkInfo.normalizedUrl,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional AI Deep Scan Card
            AiDeepScanCard(
                uiState = uiState,
                onRequestAiDeepScan = onRequestAiDeepScan,
                onSelectDebugPreviewMode = onSelectDebugPreviewMode
            )

            // Detected Red Flags Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = appString(R.string.result_flags_title, result.flags.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                if (result.flags.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = semantic.safeContainer,
                        border = BorderStroke(1.dp, semantic.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = semantic.safeAccent,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = appString(R.string.result_no_flags),
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.safeAccent
                            )
                        }
                    }
                } else {
                    result.flags.forEach { flag ->
                        RedFlagCard(flag = flag, language = language)
                    }
                }
            }

            // Recommended Next Steps
            val nextSteps = when (displayedVerdict) {
                RiskVerdict.SAFE -> listOf(
                    appString(R.string.step_safe_1),
                    appString(R.string.step_safe_2)
                )
                RiskVerdict.SUSPICIOUS -> listOf(
                    appString(R.string.step_suspicious_1),
                    appString(R.string.step_suspicious_2)
                )
                RiskVerdict.HIGH_RISK -> listOf(
                    appString(R.string.step_high_risk_1),
                    appString(R.string.step_high_risk_2),
                    appString(R.string.step_high_risk_3)
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, semantic.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = appString(R.string.result_next_steps_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    nextSteps.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Copy & Share Warning Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(shareMessage))
                        scope.launch {
                            snackbarHostState.showSnackbar(copiedToast)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("copy_warning_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = appString(R.string.btn_copy_warning),
                        maxLines = 2
                    )
                }

                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareMessage)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, shareChooserTitle))
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("share_warning_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = appString(R.string.btn_share_warning),
                        maxLines = 2
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiDeepScanCard(
    uiState: SafeLinkUiState,
    onRequestAiDeepScan: () -> Unit,
    onSelectDebugPreviewMode: (DebugPreviewSimulationMode) -> Unit
) {
    val semantic = SafeLinkTheme.colors
    val aiState = uiState.aiDeepScanState
    val isLoading = aiState is AiDeepScanUiState.Loading
    val quota = uiState.aiQuotaCache

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_deep_scan_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appString(R.string.ai_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = appString(R.string.ai_card_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quota & Reset Badge Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (quota.remainingQuota > 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        semantic.suspiciousContainer
                    }
                ) {
                    Text(
                        text = appString(
                            R.string.ai_quota_badge,
                            quota.remainingQuota,
                            quota.monthlyLimit
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (quota.remainingQuota > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            semantic.suspiciousAccent
                        },
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("ai_quota_badge")
                    )
                }

                if (quota.resetAt.isNotBlank()) {
                    val displayDate = quota.resetAt.substringBefore('T')
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = appString(R.string.ai_reset_at_label, displayDate),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Debug-only preview mode switcher when proxy URL is unconfigured
            if (AiProviderFactory.isDebugPreviewSimulationAvailable) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = appString(R.string.ai_debug_preview_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DebugModeChip(
                            label = appString(R.string.ai_debug_preview_off),
                            selected = uiState.debugPreviewMode == DebugPreviewSimulationMode.DISABLED,
                            onClick = { onSelectDebugPreviewMode(DebugPreviewSimulationMode.DISABLED) }
                        )
                        DebugModeChip(
                            label = appString(R.string.ai_debug_preview_success),
                            selected = uiState.debugPreviewMode == DebugPreviewSimulationMode.SUCCESS,
                            onClick = { onSelectDebugPreviewMode(DebugPreviewSimulationMode.SUCCESS) }
                        )
                        DebugModeChip(
                            label = appString(R.string.ai_debug_preview_quota),
                            selected = uiState.debugPreviewMode == DebugPreviewSimulationMode.QUOTA_EXHAUSTED,
                            onClick = { onSelectDebugPreviewMode(DebugPreviewSimulationMode.QUOTA_EXHAUSTED) }
                        )
                    }
                }
            }

            if (!uiState.isAiConfigured) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = appString(R.string.ai_error_not_configured),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = onRequestAiDeepScan,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("run_ai_deep_scan_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = appString(R.string.ai_scanning_progress),
                            maxLines = 2
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = appString(R.string.btn_run_ai_deep_scan),
                            maxLines = 2
                        )
                    }
                }
            }

            when (aiState) {
                is AiDeepScanUiState.Success -> {
                    val aiResult = aiState.assessment.aiResult
                    if (aiResult != null) {
                        HorizontalDivider(color = semantic.cardBorder)
                        AiDeepScanSuccessContent(aiResult = aiResult)
                    }
                }

                is AiDeepScanUiState.Error -> {
                    val errorText = when (aiState.error) {
                        AiDeepScanError.NotConfigured -> appString(R.string.ai_error_not_configured)
                        AiDeepScanError.InputTooLong -> appString(R.string.ai_error_input_too_long)
                        is AiDeepScanError.QuotaExhausted -> appString(R.string.ai_error_quota_exhausted)
                        AiDeepScanError.RateLimited -> appString(R.string.ai_error_rate_limited)
                        AiDeepScanError.ServiceUnavailable -> appString(R.string.ai_error_service_unavailable)
                        AiDeepScanError.BadRequest -> appString(R.string.ai_error_bad_request)
                        AiDeepScanError.Timeout -> appString(R.string.ai_error_timeout)
                        AiDeepScanError.NetworkOffline -> appString(R.string.ai_error_offline)
                        AiDeepScanError.InvalidResponse -> appString(R.string.ai_error_invalid_response)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_error_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.suspiciousContainer
                    ) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.suspiciousAccent,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                AiDeepScanUiState.Idle,
                AiDeepScanUiState.Loading -> Unit
            }
        }
    }
}

@Composable
private fun AiDeepScanSuccessContent(aiResult: AiDeepScanResult) {
    // All AI text is rendered strictly as plain Text() composables (zero HTML / zero clickable auto-links)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_result_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = appString(R.string.ai_result_verdict_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                VerdictBadge(verdict = aiResult.aiVerdict)
            }
            Text(
                text = appString(R.string.ai_result_score_label, aiResult.aiRiskScore),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (aiResult.summary.isNotBlank()) {
            Text(
                text = aiResult.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (aiResult.keyReasons.isNotEmpty()) {
            Text(
                text = appString(R.string.ai_reasons_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            aiResult.keyReasons.forEach { reason ->
                Text(
                    text = "• $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (aiResult.safetyAdvice.isNotEmpty()) {
            Text(
                text = appString(R.string.ai_advice_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            aiResult.safetyAdvice.forEach { advice ->
                Text(
                    text = "• $advice",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AiConsentDialog(
    hasSensitiveDigits: Boolean,
    onDismiss: () -> Unit,
    onConfirmSend: (redactSensitiveDigits: Boolean) -> Unit
) {
    val semantic = SafeLinkTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = appString(R.string.ai_consent_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = appString(R.string.ai_consent_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasSensitiveDigits) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.suspiciousContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = appString(R.string.ai_sensitive_warning_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = semantic.suspiciousAccent
                            )
                            Text(
                                text = appString(R.string.ai_sensitive_warning_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.suspiciousAccent
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (hasSensitiveDigits) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Button(
                        onClick = { onConfirmSend(true) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_redact_and_send_button")
                    ) {
                        Text(appString(R.string.btn_redact_and_send))
                    }
                    TextButton(
                        onClick = { onConfirmSend(false) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_send_anyway_button")
                    ) {
                        Text(appString(R.string.btn_send_without_redacting))
                    }
                }
            } else {
                Button(
                    onClick = { onConfirmSend(false) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_send_securely_button")
                ) {
                    Text(appString(R.string.btn_send_securely))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(appString(R.string.dialog_cancel))
            }
        }
    )
}

@Composable
private fun DebugModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else SafeLinkTheme.colors.cardBorder
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2
            )
        }
    }
}

@Composable
private fun AnimatedRiskGauge(
    score: Int,
    verdict: RiskVerdict
) {
    val semantic = SafeLinkTheme.colors
    val gaugeColor = when (verdict) {
        RiskVerdict.SAFE -> semantic.safeAccent
        RiskVerdict.SUSPICIOUS -> semantic.suspiciousAccent
        RiskVerdict.HIGH_RISK -> semantic.highRiskAccent
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    var targetProgress by remember(score) { mutableStateOf(0f) }
    LaunchedEffect(score) {
        targetProgress = score.coerceIn(0, 100) / 100f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "risk_gauge_progress"
    )
    val animatedScore by animateIntAsState(
        targetValue = score,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "risk_gauge_score"
    )

    Box(
        modifier = Modifier.size(144.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 14.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = gaugeColor,
                startAngle = 135f,
                sweepAngle = 270f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = animatedScore.toString(),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = gaugeColor
            )
            Text(
                text = appString(R.string.result_score_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RedFlagCard(
    flag: RiskFlag,
    language: AppLanguage
) {
    val semantic = SafeLinkTheme.colors
    val accentColor = when (flag.severity) {
        com.example.domain.FlagSeverity.CRITICAL,
        com.example.domain.FlagSeverity.HIGH -> semantic.highRiskAccent
        com.example.domain.FlagSeverity.MEDIUM -> semantic.suspiciousAccent
        com.example.domain.FlagSeverity.LOW -> MaterialTheme.colorScheme.primary
    }
    val containerColor = when (flag.severity) {
        com.example.domain.FlagSeverity.CRITICAL,
        com.example.domain.FlagSeverity.HIGH -> semantic.highRiskContainer
        com.example.domain.FlagSeverity.MEDIUM -> semantic.suspiciousContainer
        com.example.domain.FlagSeverity.LOW -> MaterialTheme.colorScheme.primaryContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = containerColor
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
                Text(
                    text = flag.titleFor(language),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = flag.explanationFor(language),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (flag.matchedText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${appString(R.string.result_matched_label)} ${flag.matchedText}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
