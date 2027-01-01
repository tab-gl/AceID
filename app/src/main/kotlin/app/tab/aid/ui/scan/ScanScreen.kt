package app.tab.aid.ui.scan

import tab.aid.design.aceHeading
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import app.tab.aid.R
import app.tab.aid.ui.failureMessage
import tab.aid.core.LoginApprovalOutcome
import tab.aid.design.AceBackButton
import tab.aid.design.AceCircleShape
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceSecondaryButton
import tab.aid.design.AceShapeLarge
import tab.aid.design.AceSheet
import tab.aid.design.AceTextButton
import tab.aid.design.AceTextField
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * Scan a sign-in QR code from another device and approve it.
 *
 * The camera fills the screen behind a viewfinder frame while scanning; once a code is
 * recognised the scanner is taken down and a sheet asks for the six-digit number the
 * other screen shows — the same match-the-number step the website runs, which is what
 * makes an approval prove someone is looking at the device that started the sign-in.
 *
 * The camera is the only thing on this screen that needs a permission, and it is asked
 * for when the screen opens. Denied, the screen says what the camera is for and offers
 * to ask again rather than showing a black rectangle.
 */
@Composable
fun ScanScreen(
    state: ScanViewModel.UiState,
    onClose: () -> Unit,
    onScanned: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onScanAgain: () -> Unit,
    onReauthenticate: () -> Unit,
    modifier: Modifier = Modifier,
    reauthenticating: Boolean = false,
) {
    val palette = AceTheme.palette
    Box(modifier.fillMaxSize()) {
        if (state.request == null) {
            CameraScanner(onScanned = onScanned, modifier = Modifier.fillMaxSize())
            // The viewfinder sits over the preview: a dark wash everywhere except the
            // square the code has to be inside.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.scrim.copy(alpha = 0.55f)),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 320.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .border(2.dp, Color.White, AceShapeLarge),
                )
                Spacer(Modifier.height(AceTheme.spacing.section))
                Text(
                    text = stringResource(R.string.scan_hint),
                    style = AceTypeScale.Body,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .systemBarsPadding()
                .padding(AceTheme.spacing.tight),
        ) {
            AceBackButton(
                onClick = onClose,
                contentDescription = stringResource(R.string.scan_close),
                modifier = Modifier
                    .background(palette.surface, AceCircleShape),
            )
        }

        if (state.request != null) {
            ApprovalSheet(
                state = state,
                onCodeChange = onCodeChange,
                onApprove = onApprove,
                onDeny = onDeny,
                onScanAgain = onScanAgain,
                onClose = onClose,
                onReauthenticate = onReauthenticate,
                reauthenticating = reauthenticating,
            )
        }
    }
}

/** The sheet that decides a scanned request: the number, then the answer. */
@Composable
private fun ApprovalSheet(
    state: ScanViewModel.UiState,
    onCodeChange: (String) -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onScanAgain: () -> Unit,
    onClose: () -> Unit,
    onReauthenticate: () -> Unit,
    reauthenticating: Boolean,
) {
    val palette = AceTheme.palette
    // A finished decision cannot be dismissed by swiping it away: the person closes it
    // with the button, so the outcome is read before the sheet disappears.
    AceSheet(onDismissRequest = { if (state.outcome == null && !state.submitting) onScanAgain() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AceTheme.spacing.card)
                .padding(bottom = AceTheme.spacing.section),
        ) {
            when (val outcome = state.outcome) {
                null -> {
                    Text(
                        text = aceHeading(stringResource(R.string.scan_sheet_title)),
                        style = AceTypeScale.Title,
                        color = palette.ink,
                    )
                    Spacer(Modifier.height(AceTheme.spacing.step))
                    Text(
                        text = stringResource(R.string.scan_sheet_body),
                        style = AceTypeScale.Body,
                        color = palette.muted,
                    )
                    Spacer(Modifier.height(AceTheme.spacing.card))
                    AceTextField(
                        value = state.code,
                        onValueChange = onCodeChange,
                        label = stringResource(R.string.scan_code_label),
                        enabled = !state.submitting,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                    )
                    if (state.failureKind != null) {
                        Spacer(Modifier.height(AceTheme.spacing.tight))
                        AceNotice(
                            text = failureMessage(kind = state.failureKind),
                            tone = AceNoticeTone.Error,
                        )
                    }
                    Spacer(Modifier.height(AceTheme.spacing.card))
                    AcePrimaryButton(
                        text = stringResource(R.string.scan_approve),
                        onClick = onApprove,
                        enabled = state.codeComplete,
                        loading = state.submitting,
                    )
                    Spacer(Modifier.height(AceTheme.spacing.step))
                    AceSecondaryButton(
                        text = stringResource(R.string.scan_deny),
                        onClick = onDeny,
                        enabled = !state.submitting,
                    )
                }

                LoginApprovalOutcome.Approved -> ScanResult(
                    title = stringResource(R.string.scan_approved_title),
                    body = stringResource(R.string.scan_approved_body),
                    action = stringResource(R.string.scan_done),
                    onAction = onClose,
                )

                LoginApprovalOutcome.Denied -> ScanResult(
                    title = stringResource(R.string.scan_denied_title),
                    body = stringResource(R.string.scan_denied_body),
                    action = stringResource(R.string.scan_done),
                    onAction = onClose,
                )

                LoginApprovalOutcome.NotMatched -> ScanResult(
                    title = stringResource(R.string.scan_mismatch_title),
                    body = stringResource(R.string.scan_mismatch_body),
                    action = stringResource(R.string.scan_scan_again),
                    onAction = onScanAgain,
                )

                LoginApprovalOutcome.ReauthRequired -> {
                    ScanResult(
                        title = stringResource(R.string.scan_reauth_title),
                        body = stringResource(R.string.scan_reauth_body),
                        action = stringResource(R.string.scan_reauth_action),
                        onAction = onReauthenticate,
                        busy = reauthenticating,
                    )
                    Spacer(Modifier.height(AceTheme.spacing.step))
                    AceTextButton(
                        text = stringResource(R.string.scan_scan_again),
                        onClick = onScanAgain,
                        bordered = true,
                    )
                }
            }
        }
    }
}

/** A finished state: what happened, and the one thing to do next. */
@Composable
private fun ScanResult(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    busy: Boolean = false,
) {
    Text(text = aceHeading(title), style = AceTypeScale.Title, color = AceTheme.palette.ink)
    Spacer(Modifier.height(AceTheme.spacing.step))
    Text(text = body, style = AceTypeScale.Body, color = AceTheme.palette.muted)
    Spacer(Modifier.height(AceTheme.spacing.card))
    AcePrimaryButton(text = action, onClick = onAction, loading = busy)
}

/**
 * The camera preview plus the QR analyzer, with the permission asked for on entry.
 *
 * The analyzer reads the luminance plane straight from the YUV frame and hands it to
 * ZXing — no bitmap allocation per frame, which is what keeps the preview smooth on a
 * cheap phone. Only one code is reported: the first frame that decodes wins and the
 * analyzer goes quiet until the screen starts scanning again.
 */
@Composable
private fun CameraScanner(
    onScanned: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }
    if (!granted) {
        Column(
            modifier = modifier
                .background(palette.background)
                .padding(AceTheme.spacing.section),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = aceHeading(stringResource(R.string.scan_camera_denied_title)),
                style = AceTypeScale.Title,
                color = palette.ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = stringResource(R.string.scan_camera_denied_body),
                style = AceTypeScale.Body,
                color = palette.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(AceTheme.spacing.section))
            AcePrimaryButton(
                text = stringResource(R.string.scan_camera_allow),
                onClick = { launcher.launch(Manifest.permission.CAMERA) },
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // TextureView rather than the default SurfaceView: the page transition scales
            // the whole screen, and a SurfaceView sits in its own window layer, so it would
            // not scale with it. The cost is a frame of latency on a viewfinder nobody is
            // recording.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val currentOnScanned by rememberUpdatedState(onScanned)
    DisposableEffect(lifecycleOwner) {
        val executor = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val listener = Runnable {
            val resolved = runCatching { future.get() }.getOrNull() ?: return@Runnable
            provider = resolved
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(executor, QrAnalyzer { value -> currentOnScanned(value) }) }
            runCatching {
                resolved.unbindAll()
                resolved.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            }
        }
        future.addListener(listener, executor)
        onDispose { runCatching { provider?.unbindAll() } }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * Decodes QR codes from the camera's analysis frames.
 *
 * The Y plane of a YUV_420_888 frame is already a luminance map, which is exactly what
 * ZXing's [PlanarYUVLuminanceSource] wants; the chroma planes carry colour the decoder
 * ignores. Rows can be padded (`rowStride > width`), so the plane is copied row by row
 * rather than read as one block.
 */
private class QrAnalyzer(private val onResult: (String) -> Unit) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }
    private var reported = false

    override fun analyze(image: ImageProxy) {
        try {
            if (reported) return
            val value = decode(image) ?: return
            reported = true
            onResult(value)
        } finally {
            image.close()
        }
    }

    private fun decode(image: ImageProxy): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val data = ByteArray(width * height)
        if (rowStride == width) {
            buffer.rewind()
            val count = minOf(data.size, buffer.remaining())
            if (count > 0) buffer.get(data, 0, count)
        } else {
            val row = ByteArray(rowStride)
            for (y in 0 until height) {
                val start = y * rowStride
                if (start >= buffer.limit()) break
                buffer.position(start)
                val read = minOf(rowStride, buffer.remaining())
                if (read <= 0) break
                buffer.get(row, 0, read)
                System.arraycopy(row, 0, data, y * width, minOf(width, read))
            }
        }
        val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (error: ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }
}
