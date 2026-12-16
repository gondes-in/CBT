package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.isAllowedFormNavigationUrl
import com.example.data.normalizeExamFormUrl

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LockedGoogleFormWebView(
    formUrl: String,
    isHiddenForSecurity: Boolean,
    reloadNonce: Int,
    onFormSubmittedDetected: () -> Unit,
    onBlockedNavigation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val initialUrl = remember(formUrl) { normalizeExamFormUrl(formUrl) }
    val effectiveLoadUrl = remember(initialUrl) { resolveEmbeddableExamUrl(initialUrl) }
    var loadProgress by remember(effectiveLoadUrl) { mutableIntStateOf(0) }
    var isLoading by remember(effectiveLoadUrl) { mutableStateOf(true) }
    var loadError by remember(effectiveLoadUrl) { mutableStateOf<String?>(null) }
    var isFormSubmitted by remember(effectiveLoadUrl) { mutableStateOf(false) }

    val webView = remember(effectiveLoadUrl) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            // Prevent long-press text copy, OS "Web Search" menu, and obscured overlay taps during locked exam
            isLongClickable = false
            setOnLongClickListener { true }
            isHapticFeedbackEnabled = false
            filterTouchesWhenObscured = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                saveFormData = false
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
            }

            runCatching {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(this, true)
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress.coerceIn(0, 100)
                    if (newProgress >= 100) {
                        isLoading = false
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString()
                    return if (isAllowedFormNavigationUrl(target, initialUrl)) {
                        false
                    } else {
                        onBlockedNavigation(target.orEmpty())
                        true
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    return if (isAllowedFormNavigationUrl(url, initialUrl)) {
                        false
                    } else {
                        onBlockedNavigation(url.orEmpty())
                        true
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isLoading = true
                    loadError = null
                    if (url != null && url.contains("/formResponse", ignoreCase = true)) {
                        isFormSubmitted = true
                        onFormSubmittedDetected()
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    // Disable text selection, context menu, and copy/cut/paste inside exam WebView
                    runCatching {
                        view?.evaluateJavascript(
                            """
                            (function() {
                              try {
                                var style = document.getElementById('cbt_anti_copy_style');
                                if (!style) {
                                  style = document.createElement('style');
                                  style.id = 'cbt_anti_copy_style';
                                  style.innerHTML = '* { -webkit-user-select: none !important; user-select: none !important; -webkit-touch-callout: none !important; } input, textarea { -webkit-user-select: text !important; user-select: text !important; }';
                                  document.head.appendChild(style);
                                }
                                ['copy','cut','paste','contextmenu','dragstart'].forEach(function(evt) {
                                  document.addEventListener(evt, function(e) { e.preventDefault(); }, true);
                                });
                              } catch(e) {}
                            })();
                            """.trimIndent(),
                            null,
                        )
                    }
                    if (url != null && url.contains("/formResponse", ignoreCase = true)) {
                        isFormSubmitted = true
                        onFormSubmittedDetected()
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    if (url != null && url.contains("/formResponse", ignoreCase = true)) {
                        isFormSubmitted = true
                        onFormSubmittedDetected()
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        isLoading = false
                        loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                            ?: "Gagal memuat halaman Google Form. Periksa koneksi internet."
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onReceivedError(
                    view: WebView?,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String?,
                ) {
                    isLoading = false
                    loadError = description?.takeIf { it.isNotBlank() }
                        ?: "Gagal memuat halaman Google Form. Periksa koneksi internet."
                }
            }

            if (effectiveLoadUrl.isNotBlank()) {
                loadUrl(effectiveLoadUrl)
            }
        }
    }

    LaunchedEffect(reloadNonce) {
        if (reloadNonce > 0 && effectiveLoadUrl.isNotBlank()) {
            loadError = null
            isLoading = true
            if (webView.url.isNullOrBlank()) {
                webView.loadUrl(effectiveLoadUrl)
            } else {
                webView.reload()
            }
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { webView.onPause() }
                Lifecycle.Event.ON_RESUME -> runCatching { webView.onResume() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (isFormSubmitted) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Formulir Google Form sudah dikirim. Tekan tombol 'Selesai Ujian' di bawah untuk mengakhiri sesi.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { webView },
                update = { view ->
                    // Explicitly hide WebView View surface during violation shield across Android 7-16
                    view.visibility = if (isHiddenForSecurity) View.INVISIBLE else View.VISIBLE
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("locked_google_form_webview"),
            )

            if (loadError != null && !isHiddenForSecurity) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Gagal memuat formulir",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.size(12.dp))
                        Text(
                            text = "Formulir Ujian Tidak Dapat Dimuat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = loadError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.size(16.dp))
                        Button(
                            onClick = {
                                loadError = null
                                isLoading = true
                                if (webView.url.isNullOrBlank()) {
                                    webView.loadUrl(effectiveLoadUrl)
                                } else {
                                    webView.reload()
                                }
                            },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("reload_form_button"),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Muat Ulang Formulir")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Converts direct PDF links and Google Drive file URLs into WebView-renderable preview URLs
 * so Android WebView never fails or triggers a blank download screen for PDF exam files.
 */
internal fun resolveEmbeddableExamUrl(rawUrl: String): String {
    val clean = rawUrl.trim()
    if (clean.isEmpty()) return ""
    val lower = clean.lowercase()
    if (lower.contains("docs.google.com/gview")) return clean

    val driveFileMatch = Regex(
        "drive\\.google\\.com/file/(?:u/\\d+/)?d/([a-zA-Z0-9_-]+)",
        RegexOption.IGNORE_CASE,
    ).find(clean)
    if (driveFileMatch != null) {
        val fileId = driveFileMatch.groupValues[1]
        return "https://drive.google.com/file/d/$fileId/preview"
    }
    val driveIdQueryMatch = if (lower.contains("drive.google.com") && !lower.contains("/folders/")) {
        Regex("(?:^|[?&#])id=([a-zA-Z0-9_-]+)").find(clean)
    } else null
    if (driveIdQueryMatch != null) {
        val fileId = driveIdQueryMatch.groupValues[1]
        return "https://drive.google.com/file/d/$fileId/preview"
    }

    val pathWithoutQuery = clean.substringBefore('?').substringBefore('#').lowercase()
    if (pathWithoutQuery.endsWith(".pdf")) {
        val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
        return "https://docs.google.com/gview?embedded=true&url=$encoded"
    }
    return clean
}
