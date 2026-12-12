package fr.pumpalarm

import android.Manifest
import android.content.pm.PackageManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executors
import kotlin.math.acos
import kotlin.math.sqrt

class ChallengeActivity : ComponentActivity() {
    private var ringtone: Ringtone? = null
    private var detector: PoseDetector? = null
    private var provider: ProcessCameraProvider? = null
    private val executor = Executors.newSingleThreadExecutor()
    private var lastCount = 0
    private var onCount: ((Int) -> Unit)? = null
    private var onFinish: (() -> Unit)? = null
    private var targetCount = 5

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) bindCamera()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        targetCount = intent.getIntExtra("target", 5).coerceIn(1, 20)
        ringtone = RingtoneManager.getRingtone(
            this,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        )?.also {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.isLooping = true
            it.play()
        }
        detector = PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build())
        NativeCounter.reset()

        setContent {
            var count by remember { mutableIntStateOf(0) }
            var cameraStarted by remember { mutableStateOf(false) }
            onCount = { n -> runOnUiThread { count = n; if (n >= targetCount) finishChallenge() } }
            onFinish = { finishChallenge() }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFF7139))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF111318)) {
                    Column(Modifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("PUMP ALARM", color = Color.White, fontSize = 28.sp)
                        Text("Objectif : $targetCount pompes", color = Color.LightGray)
                        Spacer(Modifier.height(16.dp))
                        Text("$count / $targetCount", color = Color(0xFFFF7139), fontSize = 52.sp)
                        Text("Place le téléphone de côté pour voir le haut du corps.", color = Color.LightGray, fontSize = 13.sp)
                        Spacer(Modifier.height(14.dp))
                        AndroidView(factory = { ctx -> PreviewView(ctx).also { view ->
                            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                bindCamera(view)
                            } else permission.launch(Manifest.permission.CAMERA)
                        } }, modifier = Modifier.fillMaxWidth().height(300.dp))
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = { finishChallenge() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB63B3B)), modifier = Modifier.fillMaxWidth()) {
                            Text("ARRÊTER LE RÉVEIL", color = Color.White)
                        }
                        Text("Tu peux arrêter à tout moment. Ne force pas si tu ressens une douleur ou un malaise.", color = Color.Gray, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    private fun bindCamera(previewView: PreviewView? = null) {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val p = future.get()
            provider = p
            val preview = Preview.Builder().build()
            previewView?.let { preview.setSurfaceProvider(it.surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }
            try {
                p.unbindAll()
                p.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            } catch (_: Exception) {
                try { p.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) } catch (_: Exception) {}
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(proxy: ImageProxy) {
        val media = proxy.image ?: run { proxy.close(); return }
        val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        detector?.process(image)
            ?.addOnSuccessListener { pose ->
                val left = pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.LEFT_ELBOW)
                val right = pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_ELBOW)
                val ls = pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.LEFT_SHOULDER)
                val lw = pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.LEFT_WRIST)
                val le = pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.LEFT_ELBOW)
                if (left != null && right != null && ls != null && lw != null && le != null) {
                    val angle = (angle(ls.position.x, ls.position.y, le.position.x, le.position.y, lw.position.x, lw.position.y) +
                        angle(
                            pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_SHOULDER)?.position?.x ?: ls.position.x,
                            pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_SHOULDER)?.position?.y ?: ls.position.y,
                            right.position.x, right.position.y,
                            pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_WRIST)?.position?.x ?: lw.position.x,
                            pose.getPoseLandmark(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_WRIST)?.position?.y ?: lw.position.y
                        )) / 2f
                    val count = NativeCounter.processElbowAngle(angle)
                    if (count != lastCount) { lastCount = count; onCount?.invoke(count) }
                }
            }
            ?.addOnCompleteListener { proxy.close() }
    }

    private fun angle(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Float {
        val abx = ax - bx; val aby = ay - by
        val cbx = cx - bx; val cby = cy - by
        val dot = abx * cbx + aby * cby
        val denom = sqrt(abx*abx + aby*aby) * sqrt(cbx*cbx + cby*cby)
        if (denom == 0f) return 180f
        return Math.toDegrees(acos((dot / denom).coerceIn(-1f, 1f)).toDouble()).toFloat()
    }

    private fun finishChallenge() {
        ringtone?.stop()
        NotificationManagerCompat.from(this).cancel(AlarmReceiver.NOTIFICATION_ID)
        provider?.unbindAll()
        finish()
    }

    override fun onDestroy() {
        ringtone?.stop()
        detector?.close()
        executor.shutdown()
        super.onDestroy()
    }
}
