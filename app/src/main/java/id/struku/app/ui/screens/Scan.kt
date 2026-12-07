package id.struku.app.ui.screens

import id.struku.app.ui.QUOTA_MESSAGE
import id.struku.app.ui.components.loop
import androidx.compose.ui.graphics.StrokeCap
import android.Manifest
import android.app.Activity
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.runtime.mutableStateListOf
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import id.struku.app.security.findActivity
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.view.MotionEvent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import java.util.concurrent.TimeUnit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.data.Source
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.ScanState
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.KawungMark
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import id.struku.app.ui.theme.SkType
import id.struku.app.ui.theme.Mono
import id.struku.app.ui.theme.Serif
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File

/**
 * Scan struk (F-01).
 * - "Pindai otomatis": ML Kit Document Scanner (deteksi tepi + luruskan perspektif, lewat Google Play services).
 * - Tombol jepret: kamera CameraX langsung, cadangan bila Document Scanner tidak tersedia.
 * - Mode "Struk panjang": 2–3 foto digabung jadi satu struk, baris yang terfoto dua kali dibuang.
 */
private const val MAX_LONG_SHOTS = 3

@Composable
fun ScanScreen(vm: MainViewModel, nav: NavController) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scan by vm.scan.collectAsStateWithLifecycle()
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.processImage(context, uri, Source.SCREENSHOT)
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(95)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(0) }
    val shots = remember { mutableStateListOf<Uri>() }
    val scannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(res.data)?.pages?.map { it.imageUri }.orEmpty()
            if (pages.isNotEmpty()) vm.processImages(context, pages, Source.STRUK)
        }
    }
    fun startDocScanner() {
        val activity = context.findActivity() ?: return
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(if (mode == 1) MAX_LONG_SHOTS else 1)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener { sender -> scannerLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener {
                vm.showToast("Pindai otomatis belum tersedia di HP ini. Pakai tombol kamera.")
                if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA)
            }
    }
    fun finishLong() {
        if (shots.isNotEmpty()) vm.processImages(context, shots.toList(), Source.STRUK)
        shots.clear()
    }

    // Layar scan selalu dibuka dengan kamera biasa. Pindai otomatis (deteksi tepi) hanya pilihan lewat tombol di bawah.
    LaunchedEffect(Unit) {
        vm.resetScan()
        if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(scan) {
        if (scan is ScanState.Ready) nav.navigate(Routes.RESULT) { popUpTo(Routes.SCAN) { inclusive = true } }
    }

    Column(Modifier.fillMaxSize().background(Sk.Camera)) {
        // Bilah atas
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBtn(Icons.Rounded.Close, "Tutup kamera", onClick = { nav.popBackStack() }, tint = Sk.Surface)
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    scan == ScanState.Reading -> "Membaca di HP…"
                    mode == 1 -> "Foto ${shots.size + 1} dari $MAX_LONG_SHOTS · mulai dari atas"
                    else -> "Posisikan struk di dalam bingkai"
                },
                Modifier.clip(RoundedCornerShape(50)).background(Sk.Surface).padding(horizontal = 12.dp, vertical = 7.dp),
                color = Sk.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            if (hasPermission && camera?.cameraInfo?.hasFlashUnit() == true) {
                IconBtn(
                    icon = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    label = if (torchOn) "Matikan lampu" else "Nyalakan lampu",
                    onClick = {
                        val next = !torchOn
                        torchOn = next
                        camera?.cameraControl?.enableTorch(next)
                    },
                    tint = if (torchOn) Sk.Stabilo else Sk.Surface,
                )
            }
        }
    // Jendela kamera bersudut lembut di dalam bingkai nila.
    Box(
        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black)
    ) {
        if (hasPermission) {
            val previewView = remember {
                PreviewView(context).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    // Mode kompatibel (TextureView) supaya sudut membulat ikut terpotong.
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
            }
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    view.setOnTouchListener { v, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val pt = view.meteringPointFactory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(pt, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            camera?.cameraControl?.startFocusAndMetering(action)
                            v.performClick()
                        }
                        true
                    }
                },
            )
            DisposableEffect(lifecycleOwner) {
                val providerFuture = ProcessCameraProvider.getInstance(context)
                providerFuture.addListener({
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    runCatching {
                        provider.unbindAll()
                        camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                        if (torchOn) camera?.cameraControl?.enableTorch(true)
                    }
                }, ContextCompat.getMainExecutor(context))
                onDispose {
                    camera = null
                    runCatching { providerFuture.get().unbindAll() }
                }
            }
            // Bingkai panduan: empat siku putih yang diam. Garis baca hanya bergerak saat teks sedang dibaca.
            ScanFrame(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 48.dp), busy = scan == ScanState.Reading)
        } else {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Kamera", style = SkType.Label.copy(color = Sk.Stabilo))
                Spacer(Modifier.height(8.dp))
                Text("Izin kamera dibutuhkan untuk scan struk", style = MaterialTheme.typography.titleLarge, color = Sk.Surface, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Foto tetap di HP. Kamu juga bisa memilih gambar dari galeri atau mencoba struk contoh.",
                    style = MaterialTheme.typography.bodyMedium, color = OnCamera2, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                PaperButton("Izinkan kamera", onClick = { permLauncher.launch(Manifest.permission.CAMERA) })
            }
        }
    }

        // Bilah bawah
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            (scan as? ScanState.Failed)?.let {
                Text(
                    it.message,
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Sk.RedBg).padding(12.dp),
                    color = Sk.Red, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                )
                if (it.message == QUOTA_MESSAGE) {
                    Spacer(Modifier.height(8.dp))
                    PaperButton("Lihat Premium", onClick = { nav.navigate(Routes.PREMIUM) })
                }
                Spacer(Modifier.height(10.dp))
            }
            // Pilihan mode: pil, terpilih = gading.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Satu struk", "Struk panjang").forEachIndexed { i, label ->
                    Text(
                        label,
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (mode == i) Sk.Surface else Color.Transparent)
                            .clickable(role = Role.Tab) { mode = i; shots.clear() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        color = if (mode == i) Sk.Ink else Sk.Surface,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                CameraSideButton(Icons.Rounded.PhotoLibrary, "Galeri") {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Box(
                    Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .border(3.dp, Sk.Surface, CircleShape)
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(if (hasPermission) Sk.Pen else OnCamera3)
                        .clickable(enabled = hasPermission && scan != ScanState.Reading, role = Role.Button) {
                            val file = File(context.cacheDir, "struk_${System.currentTimeMillis()}.jpg")
                            val opts = ImageCapture.OutputFileOptions.Builder(file).build()
                            imageCapture.takePicture(opts, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                    if (mode == 1) {
                                        shots += Uri.fromFile(file)
                                        if (shots.size >= MAX_LONG_SHOTS) finishLong()
                                        else vm.showToast("Foto ${shots.size} tersimpan. Geser ke bagian berikutnya, sisakan sedikit tumpang tindih.")
                                    } else {
                                        vm.processImage(context, Uri.fromFile(file), Source.STRUK)
                                    }
                                }
                                override fun onError(exception: ImageCaptureException) {
                                    vm.showToast("Kamera gagal mengambil foto: ${exception.message}")
                                }
                            })
                        }
                        .semantics { contentDescription = "Ambil foto" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (scan == ScanState.Reading) CircularProgressIndicator(color = Sk.Surface, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                    else if (mode == 1 && shots.isNotEmpty()) Text("${shots.size}", fontFamily = Serif, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Sk.Surface)
                }
                CameraSideButton(Icons.Rounded.Receipt, "Contoh") { vm.useSampleReceipt() }
            }
            Spacer(Modifier.height(14.dp))
            if (mode == 1 && shots.isNotEmpty()) {
                PaperButton("Selesai, baca ${shots.size} foto", onClick = ::finishLong)
            } else {
                GhostButton(
                    "Pindai otomatis (deteksi tepi)", onClick = ::startDocScanner,
                    icon = Icons.Rounded.DocumentScanner, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Teks sekunder di atas kamera gelap. */
private val OnCamera2 = Color(0xFFC9CCE0)
private val OnCamera3 = Color(0xFF3A4675)

/** Tombol utama versi kamera: gading dengan teks nila. */
@Composable
private fun PaperButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(Sk.Surface)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Sk.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

/** Ikon samping tombol jepret, dengan label teks supaya jelas fungsinya. */
@Composable
private fun CameraSideButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Sk.Surface, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = OnCamera2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Bingkai gading yang diam. Saat teks dibaca, satu garis tipis kunyit
 * menyapu bingkai sebagai tanda proses (berhenti begitu selesai, dan diam bila animasi dimatikan).
 */
@Composable
private fun ScanFrame(modifier: Modifier, busy: Boolean) {
    Box(modifier) {
        // Bingkai gading bersudut lembut dengan motif kawung kecil di tiap sudut.
        Canvas(Modifier.fillMaxSize()) {
            val r = 18.dp.toPx()
            drawRoundRect(Sk.Surface, style = Stroke(2.dp.toPx()), cornerRadius = CornerRadius(r, r))
        }
        listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd).forEach { a ->
            KawungMark(Modifier.align(a).padding(10.dp), color = Sk.Stabilo, size = 12.dp)
        }
        if (busy) ReadingLine(Modifier.fillMaxSize())
    }
}

@Composable
private fun ReadingLine(modifier: Modifier) {
    val sweep by loop(900, reverse = true, still = .5f, label = "readLine")
    Canvas(modifier) {
        val y = size.height * sweep
        drawLine(Sk.Stabilo, Offset(8.dp.toPx(), y), Offset(size.width - 8.dp.toPx(), y), strokeWidth = 2.dp.toPx())
    }
}
