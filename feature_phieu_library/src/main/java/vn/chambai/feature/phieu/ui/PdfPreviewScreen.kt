package vn.chambai.feature.phieu.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.chambai.feature.phieu.data.CustomPhieuRepository
import vn.chambai.feature.phieu.engine.PhieuPdfGenerator
import vn.chambai.feature.phieu.model.PhieuLibrary
import vn.chambai.feature.phieu.model.PhieuTemplate
import java.io.File
import java.io.FileOutputStream

/**
 * In-app preview of a bundled PDF using the system PdfRenderer (API 21+).
 * Renders each page to a bitmap and shows them in a scroll list. No
 * external PDF viewer required, no internet hit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfPreviewScreen(
    templateId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val template = remember(templateId) {
        val builtIn = PhieuLibrary.all.firstOrNull { it.id == templateId }
        builtIn ?: CustomPhieuRepository(context).items.value
            .firstOrNull { it.id == templateId }
    }

    if (template == null) {
        Scaffold(topBar = {
            TopAppBar(
                title = { Text("Phiếu") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                }
            )
        }) { p -> Text("Không tìm thấy phiếu", modifier = Modifier.padding(p).padding(16.dp)) }
        return
    }

    val pages by produceState<List<Bitmap>?>(initialValue = null, key1 = template.id) {
        value = withContext(Dispatchers.IO) {
            runCatching { renderPdf(context, template) }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(template.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { share(context, template) },
                    modifier = Modifier.fillMaxWidth().padding(end = 4.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Chia sẻ")
                }
                OutlinedButton(
                    onClick = { openExternal(context, template) },
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Mở để in")
                }
            }
        }
    ) { padding ->
        when (val bms = pages) {
            null -> Box(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }

            else -> if (bms.isEmpty()) {
                Box(
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Không tạo được phiếu cho mẫu này.",
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(bms) { bitmap ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            androidx.compose.foundation.Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.FillWidth
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun renderPdf(context: android.content.Context, template: PhieuTemplate): List<Bitmap> {
    val cached = copyAssetToCache(context, template) ?: return emptyList()
    val pfd = ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = PdfRenderer(pfd)
    val out = ArrayList<Bitmap>(renderer.pageCount)
    try {
        for (i in 0 until renderer.pageCount) {
            renderer.openPage(i).use { page ->
                // Render at ~150 DPI for legible text without ballooning RAM.
                val scale = 1.7f
                val bm = Bitmap.createBitmap(
                    (page.width * scale).toInt(),
                    (page.height * scale).toInt(),
                    Bitmap.Config.ARGB_8888
                )
                bm.eraseColor(Color.WHITE)
                page.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                out.add(bm)
            }
        }
    } finally {
        renderer.close()
        pfd.close()
    }
    return out
}

/**
 * Resolves a PDF file for the template. Tries bundled assets first
 * (if a future build ships official BGD scans), then falls back to
 * generating a BGD-spec answer sheet on-device.
 *
 * For the runtime-generated path, the OMR-scanner descriptor JSON is
 * also written as a sidecar at `<cacheDir>/<id>.descriptor.json` so
 * the scanner can resolve bubble positions for any template — built-in
 * or user-customised.
 */
private fun copyAssetToCache(
    context: android.content.Context,
    template: PhieuTemplate
): File? {
    val outFile = File(context.cacheDir, "${template.id}.pdf")
    val fromAsset = runCatching {
        context.assets.open(template.assetPath).use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        outFile
    }.getOrNull()
    if (fromAsset != null) return fromAsset

    val generated = runCatching {
        PhieuPdfGenerator.generateWithDescriptor(context, template)
    }.getOrNull() ?: return null

    // Sidecar descriptor for the scanner.
    runCatching {
        File(context.cacheDir, "${template.id}.descriptor.json")
            .writeText(generated.descriptor.toJson())
    }
    return generated.pdf
}

private fun share(context: android.content.Context, template: PhieuTemplate) {
    val file = copyAssetToCache(context, template) ?: return
    val uri = FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, template.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Chia sẻ phiếu"))
}

private fun openExternal(context: android.content.Context, template: PhieuTemplate) {
    val file = copyAssetToCache(context, template) ?: return
    val uri = FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Mở để in"))
}
