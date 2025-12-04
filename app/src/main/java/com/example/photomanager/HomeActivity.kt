package com.example.photomanager

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicBlur
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.ktor.client.call.body
import io.ktor.client.request.accept
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.contentType
import io.ktor.http.path
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


class HomeActivity : AppCompatActivity() {
    private lateinit var bottomPanel: LinearLayout
    private lateinit var iconGallery: ImageView
    private lateinit var iconAdmin: ImageView

    private var showingGallery = true

    private val pickImage = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            lifecycleScope.launch{
                uploadImage(it)
                loadImages()
            }
        }
    }
    private lateinit var linlay_imageContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        bottomPanel = findViewById(R.id.bottomPanel)
        iconGallery = findViewById(R.id.iconGallery)
        iconAdmin = findViewById(R.id.iconAdmin)
        linlay_imageContainer = findViewById(R.id.linlay_ImageContainer)
        val btn_Upload = findViewById<Button>(R.id.btn_Upload)

        val isAdmin = APIClient.isAdmin

        if (!isAdmin) {
            iconAdmin.visibility = View.GONE
            iconGallery.visibility = View.GONE
            bottomPanel.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }

        iconGallery.setOnClickListener {
            if (!showingGallery) {
                linlay_imageContainer.removeAllViews()
                lifecycleScope.launch { loadImages() }
                showingGallery = true
            }
        }

        iconAdmin.setOnClickListener {
            if (isAdmin && showingGallery) {
                linlay_imageContainer.removeAllViews()
                lifecycleScope.launch { loadAdminPanel() }
                showingGallery = false
            }
        }

        btn_Upload.setOnClickListener {
            pickImage.launch("image/*")
        }

        lifecycleScope.launch { loadImages() }
    }
    suspend fun uploadImage(uri: Uri, isPublic: Boolean = false) {
        val bytes = contentResolver.openInputStream(uri)?.readBytes()
            ?: throw IllegalStateException("Cannot open image")
        val imageName = getImageName(uri)
        Log.d("DEBUG", "Image name: $imageName")

        val response = APIClient.client.submitFormWithBinaryData(
            formData = formData {
                append(
                    "photo",
                    bytes,
                    Headers.build {
                        append(HttpHeaders.ContentType, "image/jpeg")
                        append(HttpHeaders.ContentDisposition, "filename=\"$imageName\"")
                    }
                )
                append("public", if (isPublic) "1" else "0")
            }
        ) {
            url {
                protocol = URLProtocol.HTTP
                host = AppConfig.HOST
                path("api/add-photo")
                port = AppConfig.PORT
            }
        }
        Log.d("UPLOAD", "Backend response: $response")
    }

    fun getImageName(uri: Uri): String {
        val extension = when {
            uri.scheme == "content" -> {
                val mime = contentResolver.getType(uri)
                mime?.substringAfterLast("/") ?: "jpg"
            }
            else -> {
                val path = uri.path
                val dot = path?.lastIndexOf('.')
                if (dot != null && dot != -1) path.substring(dot + 1) else "jpg"
            }
        }

        val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault()).format(Date())

        return "photo_$timestamp.$extension"
    }

    @kotlinx.serialization.Serializable
    data class Photo(
        val filename: String,
        var public: Boolean
    )

    private fun blurBitmap(context: Context, image: Bitmap, radius: Float = 10f): Bitmap {
        val output = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        val rs = RenderScript.create(context)
        val input = Allocation.createFromBitmap(rs, image)
        val outputAlloc = Allocation.createFromBitmap(rs, output)
        val script = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs))
        script.setRadius(radius)
        script.setInput(input)
        script.forEach(outputAlloc)
        outputAlloc.copyTo(output)
        rs.destroy()
        return output
    }

    private suspend fun loadImages() {
        linlay_imageContainer.removeAllViews()
        try {
            val photos: List<Photo> = APIClient.client.get {
                url {
                    protocol = URLProtocol.HTTP
                    host = AppConfig.HOST
                    port = AppConfig.PORT
                    path("api/photos/${APIClient.userLogin}")
                }
                accept(ContentType.Application.Json)
            }.body() ?: emptyList()

            for (photo in photos) {
                val cardView = com.google.android.material.card.MaterialCardView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    radius = 0f
                    cardElevation = 0f
                }

                val imageView = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }

                val byteArray = APIClient.client.get {
                    url {
                        protocol = URLProtocol.HTTP
                        host = AppConfig.HOST
                        port = AppConfig.PORT
                        path("api/photos/${APIClient.userLogin}/${photo.filename}")
                    }
                    accept(ContentType.Image.Any)
                }.body<ByteArray>()
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)
                imageView.setImageBitmap(bitmap)

                cardView.addView(imageView)
                linlay_imageContainer.addView(cardView)

                imageView.setOnClickListener {
                    val rootLayout = findViewById<FrameLayout>(android.R.id.content)

                    val overlay = FrameLayout(this).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(0xAA000000.toInt())
                    }

                    val blurredBitmap = blurBitmap(this, bitmap, 20f)
                    val backgroundImage = ImageView(this).apply {
                        setImageBitmap(blurredBitmap)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    }
                    overlay.addView(backgroundImage)

                    val focusedImage = ImageView(this).apply {
                        setImageBitmap(bitmap)
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                        scaleX = 0.8f
                        scaleY = 0.8f
                        alpha = 0f
                    }
                    overlay.addView(focusedImage)

                    val panel = com.google.android.material.card.MaterialCardView(this).apply {
                        radius = 16f
                        cardElevation = 16f
                        setCardBackgroundColor(android.graphics.Color.WHITE)
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                            bottomMargin = (resources.displayMetrics.heightPixels * 0.2).toInt()
                        }
                        setContentPadding(32, 16, 32, 16)
                        translationY = 200f
                        alpha = 0f
                    }

                    val iconsLayout = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }

                    val lockIcon = ImageView(this).apply {
                        setImageResource(if(photo.public) R.drawable.lock_open_right_24px else R.drawable.lock_24px)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = 64 }
                        setOnClickListener {
                            val oldState = photo.public
                            val newState = !oldState
                            photo.public = newState
                            lifecycleScope.launch {
                                val success = updatePhotoPublicState(photo)
                                if (success) setImageResource(if(newState) R.drawable.lock_open_right_24px else R.drawable.lock_24px)
                                else photo.public = oldState
                            }
                        }
                    }

                    val deleteIcon = ImageView(this).apply {
                        setImageResource(R.drawable.cancel_24px)
                        setOnClickListener {
                            AlertDialog.Builder(this@HomeActivity)
                                .setTitle(R.string.delete_photo_confirmation_title)
                                .setMessage(R.string.delete_photo_confirmation_message)
                                .setPositiveButton(R.string.yes) { _, _ ->
                                    lifecycleScope.launch {
                                        deletePhoto(photo.filename)
                                        linlay_imageContainer.removeView(cardView)
                                        rootLayout.removeView(overlay)
                                    }
                                }
                                .setNegativeButton(R.string.no, null)
                                .show()
                        }
                    }

                    iconsLayout.addView(lockIcon)
                    iconsLayout.addView(deleteIcon)
                    panel.addView(iconsLayout)
                    overlay.addView(panel)
                    rootLayout.addView(overlay)

                    focusedImage.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300).start()
                    panel.animate().translationY(0f).alpha(1f).setDuration(300).start()

                    overlay.setOnClickListener { rootLayout.removeView(overlay) }
                }
            }

        } catch (e: Exception) {
            Log.e("LOAD_IMAGES", "Error when downloading images: ${e.message}")
        }
    }

    @kotlinx.serialization.Serializable
    data class UpdatePublicRequest(
        val filename: String,
        val public: Int
    )

    private suspend fun updatePhotoPublicState(photo: Photo): Boolean {
        return try {
            val requestBody = UpdatePublicRequest(
                filename = photo.filename,
                public = if (photo.public) 1 else 0
            )

            val response = APIClient.client.post {
                url {
                    protocol = URLProtocol.HTTP
                    host = AppConfig.HOST
                    port = AppConfig.PORT
                    path("api/toggle-public")
                }
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }

            val respText = response.bodyAsText()
            Log.d("UPDATE_PUBLIC", "Server response: $respText")

            response.status.value in 200..299
        } catch (e: Exception) {
            Log.e("UPDATE_PUBLIC", "Error updating photo public state: ${e.message}")
            false
        }
    }

    private suspend fun deletePhoto(filename: String) {
        try {
            val resp = APIClient.client.request {
                url {
                    protocol = URLProtocol.HTTP
                    host = AppConfig.HOST
                    port = AppConfig.PORT
                    path("api/delete-photo/${APIClient.userLogin}/$filename")
                }
                method = HttpMethod.Delete
            }
            Log.d("DELETE_PHOTO", "Response: $resp")
        } catch (e: Exception) {
            Log.e("DELETE_PHOTO", "Error deleting photo: ${e.message}")
        }
    }

    @kotlinx.serialization.Serializable
    data class User(
        val login: String,
        val isBanned: Boolean
    )

    @kotlinx.serialization.Serializable
    data class BanRequest(
        val login: String,
        val banned: Int
    )


    private suspend fun loadAdminPanel() {
        linlay_imageContainer.removeAllViews()

        try {
            val users: List<User> = APIClient.client.get {
                url {
                    protocol = URLProtocol.HTTP
                    host = AppConfig.HOST
                    port = AppConfig.PORT
                    path("api/users")
                }
                accept(ContentType.Application.Json)
            }.body()

            val bannedUsers = users.filter { it.isBanned }
            val unbannedUsers = users.filter { !it.isBanned }

            Log.d("USERS", "B$ {bannedUsers.size} UB$ {unbannedUsers.size}")

            fun addUsersSection(title: String, userList: List<User>) {
                val titleView = TextView(this@HomeActivity).apply {
                    text = title
                    textSize = 18f
                    setPadding(16, 16, 16, 16)
                }
                linlay_imageContainer.addView(titleView)

                for (user in userList) {
                    val userLayout = LinearLayout(this@HomeActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(16, 16, 16, 16)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    }

                    val userName = TextView(this@HomeActivity).apply {
                        text = user.login
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        )
                    }

                    val toggleBan = ImageView(this@HomeActivity).apply {
                        setImageResource(if (user.isBanned) R.drawable.undo_24px else R.drawable.block_24px)
                        setOnClickListener {
                            lifecycleScope.launch {
                                manageBan(user.login, !user.isBanned)
                                loadAdminPanel()
                            }
                        }
                    }

                    userLayout.addView(userName)
                    userLayout.addView(toggleBan)
                    linlay_imageContainer.addView(userLayout)
                }
            }

            addUsersSection(getString(R.string.unbanned_users), unbannedUsers)
            addUsersSection(getString(R.string.banned_users), bannedUsers)

        } catch (e: Exception) {
            Log.e("ADMIN_PANEL", "Error loading admin panel: ${e.message}")
        }
    }

    private suspend fun manageBan(login: String, ban: Boolean) {
        try {
            val requestBody = BanRequest(login = login, banned = if (ban) 1 else 0)
            val response = APIClient.client.post {
                url {
                    protocol = URLProtocol.HTTP
                    host = AppConfig.HOST
                    port = AppConfig.PORT
                    path("api/manage-ban")
                }
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }
            Log.d("MANAGE_BAN", "Response: ${response.bodyAsText()}")
        } catch (e: Exception) {
            Log.e("MANAGE_BAN", "Error: ${e.message}")
        }
    }
}

