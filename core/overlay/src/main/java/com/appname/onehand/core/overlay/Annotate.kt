package com.appname.onehand.core.overlay

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import java.io.File
import java.util.UUID

/** How the screens opened from outside reach the running overlay. */
object OverlayBridge {
    var annotate: ((Bitmap) -> Unit)? = null
    var hidePins: ((Boolean) -> Unit)? = null
    var picked: ((Bitmap) -> Unit)? = null
    var pickClosed: (() -> Unit)? = null
}

/** Reads a picture the right way up, shrunk only when it is too large to draw on. */
internal fun loadPicture(context: Context, uri: Uri): Bitmap? = runCatching {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val long = maxOf(info.size.width, info.size.height)
            if (long > MAX_EDGE) {
                decoder.setTargetSize(info.size.width * MAX_EDGE / long, info.size.height * MAX_EDGE / long)
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2
        val decoded = resolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }!!
        // Cameras often store the picture on its side with a note saying so.
        val turn = runCatching {
            when (resolver.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (turn == 0f) decoded
        else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(turn) }, true)
    }
}.getOrNull()

private const val MAX_EDGE = 4096

/** Loads the picture while this screen still may read it, hands it to the editor, and closes. */
private fun Activity.annotateAndFinish(uri: Uri, cleanUp: () -> Unit = {}) {
    val app = applicationContext
    Thread {
        val picture = loadPicture(app, uri)
        cleanUp()
        runOnUiThread {
            val editor = OverlayBridge.annotate
            when {
                picture == null -> Toast.makeText(app, R.string.annotate_failed, Toast.LENGTH_LONG).show()
                editor == null -> {
                    Toast.makeText(app, R.string.annotate_needs_service, Toast.LENGTH_LONG).show()
                    runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
                else -> editor(picture)
            }
            finish()
        }
    }.start()
}

/** "Annotate with OneHand" in the share sheet. */
class AnnotateActivity : Activity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { finish(); return }
        val uri = intent?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        // Only content of other apps; a file path could point back into this app's own data.
        if (uri == null || uri.scheme != "content" || uri.authority == "$packageName.shelf") {
            Toast.makeText(applicationContext, R.string.annotate_failed, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        annotateAndFinish(uri)
    }
}

/** Takes a photo with the phone's camera app and opens it in the editor. Nothing is added to the gallery. */
class CameraAnnotateActivity : Activity() {
    private var name: String? = null

    private fun uri(file: String) = Uri.parse("content://$packageName.shelf/snip/$file")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        name = savedInstanceState?.getString(KEY)
        if (savedInstanceState != null) return
        val file = "photo-" + UUID.randomUUID().toString().take(8) + ".jpg"
        name = file
        val ok = runCatching {
            File(SnipImages.dir(this), file).createNewFile()
            val target = uri(file)
            val camera = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, target)
            camera.clipData = ClipData.newRawUri(null, target)
            camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivityForResult(camera, REQUEST)
        }.isSuccess
        if (!ok) {
            Toast.makeText(applicationContext, R.string.annotate_no_camera, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY, name)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val file = name?.let { File(SnipImages.dir(this), it) }
        if (requestCode != REQUEST || resultCode != RESULT_OK || file == null || file.length() == 0L) {
            file?.delete()
            finish()
            return
        }
        annotateAndFinish(uri(file.name)) { file.delete() }
    }

    private companion object {
        const val REQUEST = 7
        const val KEY = "photo"
    }
}

/** The system's picture chooser, for a second picture to join to the one being edited. */
class PickPictureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val pick = Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        if (runCatching { startActivityForResult(pick, 8) }.isFailure) finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) { finish(); return }
        val app = applicationContext
        Thread {
            val picture = loadPicture(app, uri)
            runOnUiThread {
                if (picture == null) Toast.makeText(app, R.string.annotate_failed, Toast.LENGTH_LONG).show()
                else OverlayBridge.picked?.invoke(picture)
                finish()
            }
        }.start()
    }

    override fun onDestroy() {
        // Whatever happened, the editor comes back.
        if (isFinishing) OverlayBridge.pickClosed?.invoke()
        super.onDestroy()
    }
}
