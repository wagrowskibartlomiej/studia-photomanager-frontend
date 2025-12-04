package com.example.photomanager

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import coil.load
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.contentType
import io.ktor.http.path
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class MainActivity : AppCompatActivity() {

    private lateinit var imgGallery: ImageView
    private lateinit var txtUser: TextView
    private lateinit var etxtLogin: EditText
    private lateinit var etxtPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var btnRegister: Button

    private var slideshowRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        imgGallery = findViewById(R.id.imgv_publicSlideshow)
        txtUser = findViewById(R.id.txtv_publicSlideshowUser)
        etxtLogin = findViewById(R.id.etxt_Login)
        etxtPassword = findViewById(R.id.etxt_Password)
        btnLogin = findViewById(R.id.btn_Login)
        btnRegister = findViewById(R.id.btn_Register)

        val client = APIClient.client

        btnLogin.setOnClickListener {
            val login = etxtLogin.text.toString()
            val password = etxtPassword.text.toString()
            lifecycleScope.launch {
                try {
                    val resp = signIn(client, login, password)
                    if (resp.status.value in 200..299) {
                        APIClient.userLogin = login

                        val respBodyText = resp.bodyAsText()
                        val json = Json { ignoreUnknownKeys = true }
                        val parsed = json.parseToJsonElement(respBodyText).jsonObject
                        APIClient.isAdmin = parsed["isAdmin"]?.jsonPrimitive?.booleanOrNull ?: false

                        startActivity(Intent(this@MainActivity, HomeActivity::class.java))
                    } else {
                        Toast.makeText(this@MainActivity, R.string.log_in_fail, Toast.LENGTH_SHORT).show()
                        Log.e("RESPONSE STATUS", "${resp.status}")
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, getString(R.string.conn_err) + e.message, Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnRegister.setOnClickListener {
            val login = etxtLogin.text.toString()
            val password = etxtPassword.text.toString()
            lifecycleScope.launch {
                try {
                    val resp = registerIn(client, login, password)
                    if (resp.status.value in 200..299) {
                        Toast.makeText(this@MainActivity, R.string.register_success, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@MainActivity, R.string.register_fail, Toast.LENGTH_SHORT).show()
                        Log.e("RESPONSE STATUS", "${resp.status}")
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, getString(R.string.conn_err) + e.message, Toast.LENGTH_SHORT).show()
                }
            }
        }

        loadGalleryData()
    }

    override fun onResume() {
        super.onResume()
        loadGalleryData()
    }


    private fun loadGalleryData() {
        lifecycleScope.launch {
            try {
                val photos = fetchPublicGallery(APIClient.client)
                updateGalleryUI(photos)
            } catch (e: Exception) {
                Log.e("GALLERY", "error: ${e.message}")
                updateGalleryUI(emptyList())
            }
        }
    }


    private fun updateGalleryUI(photos: List<PublicPhoto>) {
        slideshowRunnable?.let { imgGallery.removeCallbacks(it) }

        if (photos.isNotEmpty()) {
            imgGallery.visibility = View.VISIBLE
            txtUser.visibility = View.VISIBLE
            startPublicSlideshow(imgGallery, txtUser, photos)
        } else {
            imgGallery.visibility = View.GONE
            txtUser.visibility = View.GONE
        }
    }

    suspend fun signIn(client: HttpClient, login: String, password: String): HttpResponse {
        return client.request {
            contentType(ContentType.Application.Json)
            url {
                protocol = URLProtocol.HTTP
                host = AppConfig.HOST
                path("api/login")
                port = AppConfig.PORT
            }
            method = HttpMethod.Post
            setBody(LoginRequest(login, password))
        }
    }

    suspend fun registerIn(client: HttpClient, login: String, password: String): HttpResponse {
        return client.request {
            contentType(ContentType.Application.Json)
            url {
                protocol = URLProtocol.HTTP
                host = AppConfig.HOST
                path("api/register")
                port = AppConfig.PORT
            }
            method = HttpMethod.Post
            setBody(LoginRequest(login, password))
        }
    }

    @kotlinx.serialization.Serializable
    data class PublicPhoto(
        val user: String,
        val filename: String
    )

    suspend fun fetchPublicGallery(client: HttpClient): List<PublicPhoto> {
        return try {
            client.request {
                url {
                    protocol = URLProtocol.HTTP
                    host = AppConfig.HOST
                    port = AppConfig.PORT
                    path("api/public-gallery")
                }
                method = HttpMethod.Get
            }.body()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun startPublicSlideshow(
        imageView: ImageView,
        userView: TextView,
        photos: List<PublicPhoto>
    ) {
        if (photos.isEmpty()) return

        val singlePhoto = photos.size == 1
        var index = 0

        fun showNext() {
            if (imageView.visibility != View.VISIBLE) return

            val photo = photos[index]
            val url = "http://${AppConfig.HOST}:${AppConfig.PORT}/api/photos/${photo.user}/${photo.filename}"

            imageView.animate().alpha(0f).setDuration(500).withEndAction {
                imageView.load(url)
                userView.text = photo.user

                imageView.animate().alpha(1f).setDuration(500).withEndAction {
                    if (!singlePhoto) {
                        index = (index + 1) % photos.size
                        slideshowRunnable = Runnable { showNext() }
                        slideshowRunnable?.let { imageView.postDelayed(it, 3000) }
                    }
                }
            }
        }

        showNext()
    }

    @kotlinx.serialization.Serializable
    data class LoginRequest(
        val login: String,
        val password: String
    )
}

object APIClient {
    val client = HttpClient(CIO) {
        install(io.ktor.client.plugins.contentnegotiation.ContentNegotiation) {
            json()
        }
        install(io.ktor.client.plugins.cookies.HttpCookies) {
            storage = io.ktor.client.plugins.cookies.AcceptAllCookiesStorage()
        }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
    var userLogin: String? = null
    var isAdmin: Boolean = false
}