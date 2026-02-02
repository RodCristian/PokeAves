package com.example.pokeaves

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.ScaleGestureDetector
import android.view.View
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.example.pokeaves.data.BirdDatabase
import com.example.pokeaves.data.BirdEntity
import com.google.android.material.card.MaterialCardView
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
class MainActivity : AppCompatActivity() {

    // =========================
    //  OPENAI (NO PEGUES LA KEY AQUÍ)
    // =========================
    private val OPENAI_API_KEY = "PON LA KEY ACA :D"
    private val OPENAI_MODEL = "gpt-4o"

    // Sonidos (FX)
    private lateinit var soundClick: MediaPlayer
    private lateinit var soundScan: MediaPlayer
    private lateinit var soundOpen: MediaPlayer

    // CameraX
    private lateinit var imageCapture: ImageCapture
    private lateinit var previewView: PreviewView
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: androidx.camera.core.Camera? = null

    // Zoom (pinch)
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    // UI
    private lateinit var capturedImageView: ImageView
    private lateinit var resultPanel: MaterialCardView
    private lateinit var btnBack: ImageView
    private lateinit var btnTakePhoto: ImageView
    private lateinit var btnStartCamera: ImageView

    // Coroutines (Room)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // OkHttp (timeouts)
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    // Permiso cámara
    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) iniciarCameraX()
            else Toast.makeText(this, "Permiso de cámara requerido", Toast.LENGTH_LONG).show()
        }

    // Galería
    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@registerForActivityResult

            val photosDir = File(getExternalFilesDir("photos"), "")
            if (!photosDir.exists()) photosDir.mkdirs()

            val file = File(photosDir, "import_${System.currentTimeMillis()}.jpg")

            contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }

            mostrarFotoCapturada(file)
            identifyBirdDirect(file)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Views
        previewView = findViewById(R.id.previewView)
        capturedImageView = findViewById(R.id.img_captured)
        resultPanel = findViewById(R.id.result_panel)

        btnBack = findViewById(R.id.btn_back)
        btnTakePhoto = findViewById(R.id.btn_take_photo)
        btnStartCamera = findViewById(R.id.btn_start_camera)

        // Evita preview “encajado”
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

        // Botones extra
        findViewById<ImageView>(R.id.btn_gallery).setOnClickListener {
            pickImageLauncher.launch("image/*")
        }
        findViewById<ImageView>(R.id.btn_pokedex).setOnClickListener {
            startActivity(Intent(this, PokedexActivity::class.java))
        }

        // Clicks
        btnStartCamera.setOnClickListener { abrirCamara() }
        btnTakePhoto.setOnClickListener { takePhoto() }

        // Back: foto -> cámara / cámara -> menú
        btnBack.setOnClickListener {
            when {
                capturedImageView.visibility == View.VISIBLE -> volverACamara()
                previewView.visibility == View.VISIBLE -> volverAlMenu()
                else -> volverAlMenu()
            }
        }

        // Cerrar panel resultado
        findViewById<ImageView>(R.id.btn_close_result).setOnClickListener {
            resultPanel.visibility = View.GONE
        }

        // Pinch-to-zoom
        scaleGestureDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val currentZoom = camera?.cameraInfo?.zoomState?.value?.linearZoom ?: 0f
                    val delta = (detector.scaleFactor - 1f) * 0.12f
                    val newZoom = (currentZoom + delta).coerceIn(0f, 1f)
                    camera?.cameraControl?.setLinearZoom(newZoom)
                    return true
                }
            }
        )
        previewView.setOnTouchListener { _, event ->
            scaleGestureDetector.onTouchEvent(event)
            true
        }

        // Sonidos FX
        soundClick = MediaPlayer.create(this, R.raw.camara_click)
        soundScan = MediaPlayer.create(this, R.raw.scanner)
        soundOpen = MediaPlayer.create(this, R.raw.open_ball)

        soundClick.setVolume(0.9f, 0.9f)
        soundScan.setVolume(0.6f, 0.6f)
        soundOpen.setVolume(0.8f, 0.8f)

        // Estado inicial: menú principal
        volverAlMenu()
    }

    private fun iniciarCameraX() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

            imageCapture = ImageCapture.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider?.unbindAll()
                camera = cameraProvider?.bindToLifecycle(this, cameraSelector, preview, imageCapture)

                // Anti ultra-wide suave
                camera?.cameraControl?.setZoomRatio(1.2f)

            } catch (e: Exception) {
                Toast.makeText(this, "Error al abrir cámara: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun mostrarCamara() {
        btnStartCamera.visibility = View.GONE

        previewView.visibility = View.VISIBLE
        capturedImageView.visibility = View.GONE
        resultPanel.visibility = View.GONE

        btnTakePhoto.visibility = View.VISIBLE
        btnBack.visibility = View.VISIBLE
        btnBack.bringToFront()

        iniciarCameraX()
    }

    private fun abrirCamara() {
        val anim = AnimationUtils.loadAnimation(this, R.anim.pokeball_open)

        anim.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {}
            override fun onAnimationEnd(animation: Animation?) {
                btnStartCamera.visibility = View.GONE
                mostrarCamara()
            }
            override fun onAnimationRepeat(animation: Animation?) {}
        })

        try {
            soundOpen.seekTo(0)
            soundOpen.start()
        } catch (_: Exception) {}

        btnStartCamera.startAnimation(anim)
    }

    private fun volverAlMenu() {
        stopScanSound()
        try { cameraProvider?.unbindAll() } catch (_: Exception) {}

        previewView.visibility = View.GONE
        capturedImageView.visibility = View.GONE
        resultPanel.visibility = View.GONE

        btnTakePhoto.visibility = View.GONE
        btnStartCamera.visibility = View.VISIBLE
        btnBack.visibility = View.GONE
    }

    private fun volverACamara() {
        stopScanSound()

        btnStartCamera.visibility = View.GONE

        previewView.visibility = View.VISIBLE
        capturedImageView.visibility = View.GONE
        resultPanel.visibility = View.GONE

        btnTakePhoto.visibility = View.VISIBLE
        btnBack.visibility = View.VISIBLE
        btnBack.bringToFront()

        iniciarCameraX()
    }

    private fun takePhoto() {
        val photosDir = File(getExternalFilesDir("photos"), "")
        if (!photosDir.exists()) photosDir.mkdirs()

        val file = File(photosDir, "ave_${System.currentTimeMillis()}.jpg")
        Log.d("PokeAves", "Ruta del archivo: ${file.absolutePath}")

        val options = ImageCapture.OutputFileOptions.Builder(file).build()

        try {
            soundClick.seekTo(0)
            soundClick.start()
        } catch (_: Exception) {}

        imageCapture.takePicture(
            options,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    mostrarFotoCapturada(file)
                    identifyBirdDirect(file)
                }

                override fun onError(exception: ImageCaptureException) {
                    showResult("Error al tomar foto: ${exception.message}")
                }
            }
        )
    }

    private fun mostrarFotoCapturada(file: File) {
        runOnUiThread {
            previewView.visibility = View.GONE
            capturedImageView.visibility = View.VISIBLE
            capturedImageView.setImageURI(Uri.fromFile(file))

            cameraProvider?.unbindAll()

            btnTakePhoto.visibility = View.VISIBLE
            btnBack.visibility = View.VISIBLE
            btnBack.bringToFront()
        }
    }

    private fun identifyBirdDirect(photo: File) {
        if (!photo.exists()) {
            showResult("Error: foto no encontrada: ${photo.absolutePath}")
            return
        }

        showResult("🔎 Analizando ave…")
        try {
            soundScan.seekTo(0)
            soundScan.start()
        } catch (_: Exception) {}

        thread {
            try {
                if (OPENAI_API_KEY.isBlank() || OPENAI_API_KEY.startsWith("PON_")) {
                    showResult("⚠️ Falta configurar OPENAI_API_KEY.")
                    stopScanSound()
                    return@thread
                }

                val jpegBytes = downscaleFixRotateAndCompress(photo, maxSide = 1280, jpegQuality = 82)
                val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                val dataUrl = "data:image/jpeg;base64,$base64"

                val body = buildOpenAIRequest(dataUrl)

                val request = Request.Builder()
                    .url("https://api.openai.com/v1/responses")
                    .addHeader("Authorization", "Bearer $OPENAI_API_KEY")
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).execute().use { response ->
                    val respStr = response.body?.string().orEmpty()

                    if (!response.isSuccessful) {
                        Log.e("PokeAves", "API ERROR ${response.code}: $respStr")
                        showResult("❌ Error API (${response.code}).")
                        stopScanSound()
                        return@use
                    }

                    val json = extractJsonFromResponses(respStr)
                    saveToPokedex(json, Uri.fromFile(photo).toString())

                    val pretty = formatForUI(json)
                    val conf = json.optInt("confianza", 0)
                    val extra = if (conf in 0..59) "\n\n📸 Tip: otra foto más cerca, con más luz." else ""

                    showResult(pretty + extra)
                    stopScanSound()
                }

            } catch (e: SocketTimeoutException) {
                Log.e("PokeAves", "TIMEOUT", e)
                showResult("⏳ Timeout. Prueba con WiFi / foto más liviana.")
                stopScanSound()
            } catch (e: Exception) {
                Log.e("PokeAves", "GPT ERROR", e)
                showResult("Error GPT: ${e.message}")
                stopScanSound()
            }
        }
    }

    // ---- TODO: desde aquí hacia abajo lo dejé igual que tu versión ----

    private fun buildOpenAIRequest(imageDataUrl: String): JSONObject {
        val promptSistema = """
Eres una Pokédex de AVES de Chile.

Contexto:
- País: Chile
- Región: Quinta Región (Valparaíso)

Reglas:
- Prioriza aves comunes de la zona.
- Si no estás seguro, baja confianza y entrega alternativas.
- No inventes especies inexistentes en Chile.
- Devuelve SOLO JSON.
        """.trimIndent()

        val promptUsuario = """
Analiza el ave de la imagen.

Regla CRÍTICA:
Si el ave es pequeña tipo “pajarito de patio”, evalúa primero:
- Chincol (Zonotrichia capensis)
- Gorrión (Passer domesticus)
- Diuca (Diuca diuca)
- Tenca (Mimus thenca)
- Zorzal (Turdus falcklandii)

Devuelve SOLO este JSON EXACTO:
{
  "nombre_comun": "",
  "nombre_cientifico": "",
  "confianza": 0-100,
  "descripcion_corta": "",
  "datos_interesantes": ["", "", ""],
  "como_distinguir": ["", ""],
  "candidatos": [
    { "nombre": "", "confianza": 0-100 },
    { "nombre": "", "confianza": 0-100 }
  ]
}
        """.trimIndent()

        return JSONObject().apply {
            put("model", OPENAI_MODEL)
            put(
                "input",
                JSONArray()
                    .put(JSONObject().apply {
                        put("role", "system")
                        put("content", promptSistema)
                    })
                    .put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "input_text")
                                put("text", promptUsuario)
                            })
                            put(JSONObject().apply {
                                put("type", "input_image")
                                put("image_url", imageDataUrl)
                            })
                        })
                    })
            )
            put("temperature", 0.15)
            put("max_output_tokens", 520)
        }
    }

    private fun downscaleFixRotateAndCompress(file: File, maxSide: Int, jpegQuality: Int): ByteArray {
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, optsBounds)

        val w = optsBounds.outWidth
        val h = optsBounds.outHeight
        var inSampleSize = 1
        val halfW = w / 2
        val halfH = h / 2
        while ((halfW / inSampleSize) >= maxSide || (halfH / inSampleSize) >= maxSide) {
            inSampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inJustDecodeBounds = false
            this.inSampleSize = inSampleSize
        }

        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: throw IllegalStateException("No pude leer la imagen")

        val rotated = fixRotationIfNeeded(file, decoded)
        val scaled = scaleToMaxSide(rotated, maxSide)

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)

        if (scaled != rotated) rotated.recycle()
        scaled.recycle()

        return out.toByteArray()
    }

    private fun fixRotationIfNeeded(file: File, bmp: Bitmap): Bitmap {
        val exif = ExifInterface(file.absolutePath)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )

        val rotate = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotate == 0f) return bmp

        val matrix = Matrix()
        matrix.postRotate(rotate)
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        bmp.recycle()
        return rotated
    }

    private fun scaleToMaxSide(src: Bitmap, maxSide: Int): Bitmap {
        val w = src.width
        val h = src.height
        val max = maxOf(w, h)
        if (max <= maxSide) return src

        val ratio = maxSide.toFloat() / max.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }

    private fun extractJsonFromResponses(responseStr: String): JSONObject {
        val root = JSONObject(responseStr)

        val outputText = root.optString("output_text", "").trim()
        if (outputText.contains("{")) {
            val s = outputText.indexOf('{')
            val e = outputText.lastIndexOf('}')
            if (s >= 0 && e > s) return JSONObject(outputText.substring(s, e + 1))
        }

        val outputArr = root.optJSONArray("output") ?: JSONArray()
        for (i in 0 until outputArr.length()) {
            val outObj = outputArr.optJSONObject(i) ?: continue
            val contentArr = outObj.optJSONArray("content") ?: continue
            for (j in 0 until contentArr.length()) {
                val c = contentArr.optJSONObject(j) ?: continue
                val text = c.optString("text", "").trim()
                val s = text.indexOf('{')
                val e = text.lastIndexOf('}')
                if (s >= 0 && e > s) return JSONObject(text.substring(s, e + 1))
            }
        }

        val s = responseStr.indexOf('{')
        val e = responseStr.lastIndexOf('}')
        if (s >= 0 && e > s) return JSONObject(responseStr.substring(s, e + 1))

        throw IllegalStateException("No pude extraer JSON.")
    }

    private fun formatForUI(obj: JSONObject): String {
        val nombre = obj.optString("nombre_comun", "No seguro")
        val cientifico = obj.optString("nombre_cientifico", "")
        val conf = obj.optInt("confianza", 0)
        val desc = obj.optString("descripcion_corta", "")

        val datos = obj.optJSONArray("datos_interesantes") ?: JSONArray()
        val distinguir = obj.optJSONArray("como_distinguir") ?: JSONArray()
        val candidatos = obj.optJSONArray("candidatos") ?: JSONArray()

        fun list(arr: JSONArray): String {
            val sb = StringBuilder()
            for (i in 0 until arr.length()) sb.append("• ").append(arr.optString(i)).append("\n")
            return sb.toString().trim()
        }

        val candSb = StringBuilder()
        for (i in 0 until candidatos.length()) {
            val c = candidatos.optJSONObject(i) ?: continue
            candSb.append("• ")
                .append(c.optString("nombre"))
                .append(" (")
                .append(c.optInt("confianza", 0))
                .append("%)\n")
        }

        return buildString {
            append("🦜 ").append(nombre).append(" (").append(conf).append("%)\n")
            if (cientifico.isNotBlank()) append("🔬 ").append(cientifico).append("\n")
            if (desc.isNotBlank()) append("\n").append(desc).append("\n\n")
            if (datos.length() > 0) append("⭐ Datos:\n").append(list(datos)).append("\n\n")
            if (distinguir.length() > 0) append("👀 Cómo distinguir:\n").append(list(distinguir)).append("\n\n")
            if (candidatos.length() > 0) append("🤔 Alternativas:\n").append(candSb.toString().trim())
        }.trim()
    }

    private fun saveToPokedex(json: JSONObject, photoPath: String?) {
        val nombre = json.optString("nombre_comun", "No seguro").trim()
        val cient = json.optString("nombre_cientifico", "").trim().ifBlank { null }
        val conf = json.optInt("confianza", 0)
        val now = System.currentTimeMillis()

        fun arrToBullets(arr: JSONArray?): String? {
            if (arr == null || arr.length() == 0) return null
            val sb = StringBuilder()
            for (i in 0 until arr.length()) sb.append("• ").append(arr.optString(i)).append("\n")
            return sb.toString().trim().ifBlank { null }
        }

        val desc = json.optString("descripcion_corta", "").takeIf { it.isNotBlank() }
        val datos = arrToBullets(json.optJSONArray("datos_interesantes"))
        val distinguir = arrToBullets(json.optJSONArray("como_distinguir"))

        val baseKey = (nombre.lowercase().replace(" ", "_") + "_" + (cient ?: ""))
            .replace("__", "_")
            .take(60)
            .ifBlank { "unknown" }

        scope.launch {
            val dao = BirdDatabase.get(this@MainActivity).birdDao()
            val existing = withContext(Dispatchers.IO) { dao.getByKey(baseKey) }

            val entity = if (existing == null) {
                BirdEntity(
                    key = baseKey,
                    nombreComun = nombre,
                    nombreCientifico = cient,
                    descripcion = desc,
                    datos = datos,
                    distinguir = distinguir,
                    fotoPath = photoPath,
                    mejorConfianza = conf,
                    firstSeenAt = now,
                    lastSeenAt = now,
                    seenCount = 1
                )
            } else {
                existing.copy(
                    lastSeenAt = now,
                    seenCount = existing.seenCount + 1,
                    mejorConfianza = maxOf(existing.mejorConfianza, conf),
                    fotoPath = photoPath ?: existing.fotoPath,
                    descripcion = desc ?: existing.descripcion,
                    datos = datos ?: existing.datos,
                    distinguir = distinguir ?: existing.distinguir,
                    nombreCientifico = cient ?: existing.nombreCientifico
                )
            }

            withContext(Dispatchers.IO) { dao.upsert(entity) }
        }
    }

    private fun stopScanSound() {
        runOnUiThread {
            try { if (::soundScan.isInitialized && soundScan.isPlaying) soundScan.pause() } catch (_: Exception) {}
        }
    }

    private fun showResult(text: String) {
        runOnUiThread {
            val txt = findViewById<TextView>(R.id.txt_result)
            txt.text = text
            resultPanel.visibility = View.VISIBLE
            btnBack.visibility = View.VISIBLE
            btnBack.bringToFront()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { soundClick.release() } catch (_: Exception) {}
        try { soundScan.release() } catch (_: Exception) {}
        try { soundOpen.release() } catch (_: Exception) {}
    }
}
