package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Bannière publiée depuis l'application Admin (route /api/v1/banners). */
data class AppBanner(
    val id: Int,
    val placement: String,
    val title: String,
    val message: String,
    val mediaType: String,
    val imageUrl: String,
    val videoUrl: String,
    val linkUrl: String,
    val versionName: String,
    val versionCode: Int,
    val forceUpdate: Boolean,
    val dismissible: Boolean,
    val repeatHours: Int,
)

private const val BANNERS_URL = "https://app.cashpay-all.com/api/v1/banners"

private fun parseBanners(text: String): List<AppBanner> {
    val arr = JSONObject(text).optJSONArray("banners") ?: return emptyList()
    fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
    return (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        AppBanner(
            id = o.optInt("id"), placement = o.str("placement"), title = o.str("title"), message = o.str("message"),
            mediaType = o.str("media_type").ifBlank { "image" }, imageUrl = o.str("image_url"), videoUrl = o.str("video_url"),
            linkUrl = o.str("link_url"), versionName = o.str("version_name"), versionCode = o.optInt("version_code"),
            forceUpdate = o.optBoolean("force_update"), dismissible = o.optBoolean("dismissible", true),
            repeatHours = o.optInt("repeat_hours", 24),
        )
    }
}

/** Récupération unique, partagée par tous les emplacements : cache mémoire + disque (10 min) et ETag. */
object BannerRepo {
    private const val TTL_MS = 10 * 60 * 1000L
    @Volatile private var memory: List<AppBanner>? = null
    @Volatile private var memoryAt = 0L
    /** Le pop-up n'apparaît qu'une fois par ouverture de l'application (à la connexion), jamais à chaque écran. */
    @Volatile var popupHandled = false

    private val lock = kotlinx.coroutines.sync.Mutex()

    suspend fun get(context: Context, versionCode: Int): List<AppBanner> = lock.withLock { withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        memory?.let { if (now - memoryAt < TTL_MS) return@withContext it }
        val p = prefs(context)
        val cachedText = p.getString("cache_body", null)
        val cachedAt = p.getLong("cache_at", 0L)
        if (cachedText != null && now - cachedAt < TTL_MS && p.getInt("cache_vc", -1) == versionCode) {
            return@withContext try { parseBanners(cachedText).also { memory = it; memoryAt = now } } catch (_: Exception) { emptyList() }
        }
        try {
            val c = URL("$BANNERS_URL?platform=android&version_code=$versionCode").openConnection() as HttpURLConnection
            c.connectTimeout = 6000; c.readTimeout = 6000
            p.getString("cache_etag", null)?.let { if (cachedText != null) c.setRequestProperty("If-None-Match", it) }
            when (c.responseCode) {
                304 -> { p.edit().putLong("cache_at", now).apply(); return@withContext cachedText?.let { parseBanners(it) } ?: emptyList() }
                200 -> {
                    val body = c.inputStream.bufferedReader().readText()
                    p.edit().putString("cache_body", body).putString("cache_etag", c.getHeaderField("ETag"))
                        .putLong("cache_at", now).putInt("cache_vc", versionCode).apply()
                    parseBanners(body).also { memory = it; memoryAt = now }
                }
                else -> cachedText?.let { parseBanners(it) } ?: emptyList()
            }
        } catch (_: Exception) {
            try { cachedText?.let { parseBanners(it) } ?: emptyList() } catch (_: Exception) { emptyList() }
        }
    } }
}

private fun openBanner(context: Context, b: AppBanner) {
    if (b.linkUrl.isBlank()) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(b.linkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread { try { (URL(BANNERS_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; setRequestProperty("Content-Type", "application/json")
            outputStream.write("""{"id":${b.id}}""".toByteArray()); responseCode } } catch (_: Exception) {} }.start()
    } catch (_: Exception) {}
}

private fun prefs(context: Context) = context.getSharedPreferences("app_banners", Context.MODE_PRIVATE)

@Composable
private fun rememberBanners(): List<AppBanner> {
    val context = LocalContext.current
    val code = remember {
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
        } catch (_: Exception) { 0 }
    }
    var banners by remember { mutableStateOf(emptyList<AppBanner>()) }
    LaunchedEffect(Unit) { banners = BannerRepo.get(context, code) }
    return banners
}

/** Photo ou vidéo : la vidéo démarre seule, en boucle et sans son. */
@Composable
private fun BannerMedia(b: AppBanner, modifier: Modifier, contentScale: ContentScale) {
    if (b.mediaType == "video" && b.videoUrl.isNotBlank()) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = modifier,
            factory = { ctx ->
                android.widget.VideoView(ctx).apply {
                    setVideoURI(Uri.parse(b.videoUrl))
                    setOnPreparedListener { mp -> mp.isLooping = true; mp.setVolume(0f, 0f); start() }
                    setOnErrorListener { _, _, _ -> true }
                }
            },
            onRelease = { it.stopPlayback() },
        )
    } else {
        AsyncImage(model = b.imageUrl, contentDescription = b.title, contentScale = contentScale, modifier = modifier)
    }
}

/** Bannière de mise à jour (haut de l'accueil) : visible tant que la version installée est plus ancienne. */
@Composable
fun UpdateBannerSlot() {
    val context = LocalContext.current
    val b = rememberBanners().firstOrNull { it.placement == "update" } ?: return
    var hidden by remember(b.id) { mutableStateOf(!b.forceUpdate && prefs(context).getInt("upd_skip", -1) == b.versionCode) }
    if (hidden) return
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).clickable { openBanner(context, b) },
        shape = RoundedCornerShape(14.dp), color = Color(0xFF16A34A), shadowElevation = 2.dp,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SystemUpdate, null, tint = Color.White, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(b.title.ifBlank { "Mise à jour disponible" } + if (b.versionName.isNotBlank()) " ${b.versionName}" else "",
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                if (b.message.isNotBlank()) Text(b.message, fontSize = 11.sp, color = Color.White.copy(alpha = 0.92f), maxLines = 2)
            }
            Surface(shape = RoundedCornerShape(12.dp), color = Color.White) {
                Text("Mettre à jour", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF16A34A),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            }
            if (!b.forceUpdate) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.Close, "Plus tard", tint = Color.White, modifier = Modifier.size(20.dp).clickable {
                    prefs(context).edit().putInt("upd_skip", b.versionCode).apply(); hidden = true
                })
            }
        }
    }
}

/** Bande défilante sous le statut agent : 1 bannière fixe, 2 ou plus défilent seules toutes les 5 secondes. */
@Composable
fun AgentBelowBannerSlot() {
    val context = LocalContext.current
    val list = rememberBanners().filter { it.placement == "agent_below" }
    if (list.isEmpty()) return
    @Composable
    fun Card(b: AppBanner) {
        Surface(
            modifier = Modifier.fillMaxWidth().clickable { openBanner(context, b) },
            shape = RoundedCornerShape(14.dp), color = Color.Transparent, shadowElevation = 2.dp,
        ) {
            BannerMedia(b, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).let { if (b.mediaType == "video") it.aspectRatio(2f) else it }, ContentScale.FillWidth)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        if (list.size == 1) {
            Card(list[0])
        } else {
            val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { list.size })
            LaunchedEffect(list.size) {
                while (true) {
                    kotlinx.coroutines.delay(5000)
                    pager.animateScrollToPage((pager.currentPage + 1) % list.size)
                }
            }
            androidx.compose.foundation.pager.HorizontalPager(state = pager, pageSpacing = 12.dp, verticalAlignment = Alignment.Top) { i -> Card(list[i]) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
                list.indices.forEach { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp)
                        .background(if (i == pager.currentPage) Color(0xFF7C3AED) else Color(0xFFCBC3D6), CircleShape))
                }
            }
        }
    }
}

/** Annonce pop-up carrée avec croix ; réaffichée selon l'intervalle défini à la publication. */
@Composable
fun PopupBannerHost() {
    val context = LocalContext.current
    val all = rememberBanners()
    var queue by remember { mutableStateOf(emptyList<AppBanner>()) }
    var current by remember { mutableStateOf<AppBanner?>(null) }
    LaunchedEffect(all) {
        if (queue.isNotEmpty() || BannerRepo.popupHandled || all.isEmpty()) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val eligible = all.filter { it.placement == "popup" }.filter { c ->
            val last = prefs(context).getLong("popup_${c.id}", 0L)
            last == 0L || (c.repeatHours > 0 && now - last >= c.repeatHours * 3_600_000L)
        }
        BannerRepo.popupHandled = true
        queue = eligible
    }
    // Les pop-up défilent l'un après l'autre : le suivant apparaît 1,5 s après la fermeture du précédent.
    LaunchedEffect(queue, current) {
        if (current == null && queue.isNotEmpty()) {
            kotlinx.coroutines.delay(1500)
            val next = queue.first()
            queue = queue.drop(1)
            // Marqué dès l'affichage : fermer l'application avec le pop-up ouvert ne le fait pas revenir à chaque session.
            prefs(context).edit().putLong("popup_${next.id}", System.currentTimeMillis()).apply()
            current = next
        }
    }
    val b = current ?: return
    fun close() { current = null }
    Dialog(onDismissRequest = { if (b.dismissible) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.padding(24.dp).fillMaxWidth(0.88f)) {
            Surface(shape = RoundedCornerShape(20.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clickable { openBanner(context, b); close() }) {
                        BannerMedia(b, Modifier.fillMaxSize(), ContentScale.Crop)
                    }
                    if (b.title.isNotBlank() || b.message.isNotBlank()) Column(Modifier.padding(14.dp)) {
                        if (b.title.isNotBlank()) Text(b.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF190A28))
                        if (b.message.isNotBlank()) Text(b.message, fontSize = 12.sp, color = Color(0xFF4B4558))
                    }
                }
            }
            if (b.dismissible) Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .clickable { close() }, contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Close, "Fermer", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
    }
}
