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
    val imageUrl: String,
    val linkUrl: String,
    val versionName: String,
    val versionCode: Int,
    val forceUpdate: Boolean,
    val dismissible: Boolean,
    val repeatHours: Int,
)

private const val BANNERS_URL = "https://app.cashpay-all.com/api/v1/banners"

private suspend fun fetchBanners(versionCode: Int): List<AppBanner> = withContext(Dispatchers.IO) {
    try {
        val c = URL("$BANNERS_URL?platform=android&version_code=$versionCode").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        if (c.responseCode != 200) return@withContext emptyList()
        val arr = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("banners") ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AppBanner(
                id = o.optInt("id"), placement = o.optString("placement"),
                title = o.optString("title").takeIf { it != "null" } ?: "",
                message = o.optString("message").takeIf { it != "null" } ?: "",
                imageUrl = o.optString("image_url").takeIf { it != "null" } ?: "",
                linkUrl = o.optString("link_url").takeIf { it != "null" } ?: "",
                versionName = o.optString("version_name").takeIf { it != "null" } ?: "",
                versionCode = o.optInt("version_code"), forceUpdate = o.optBoolean("force_update"),
                dismissible = o.optBoolean("dismissible", true), repeatHours = o.optInt("repeat_hours", 24),
            )
        }
    } catch (_: Exception) { emptyList() }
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
    LaunchedEffect(Unit) { banners = fetchBanners(code) }
    return banners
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

/** Bannière publicitaire cliquable sous le statut agent (même largeur que la carte agent). */
@Composable
fun AgentBelowBannerSlot() {
    val context = LocalContext.current
    val list = rememberBanners().filter { it.placement == "agent_below" }
    if (list.isEmpty()) return
    val b = list.first()
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).clickable { openBanner(context, b) },
        shape = RoundedCornerShape(14.dp), color = Color.Transparent, shadowElevation = 2.dp,
    ) {
        AsyncImage(model = b.imageUrl, contentDescription = b.title, contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)))
    }
}

/** Annonce pop-up carrée avec croix ; réaffichée selon l'intervalle défini à la publication. */
@Composable
fun PopupBannerHost() {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val b = rememberBanners().filter { it.placement == "popup" }.firstOrNull { c ->
        val last = prefs(context).getLong("popup_${c.id}", 0L)
        last == 0L || (c.repeatHours > 0 && now - last >= c.repeatHours * 3_600_000L)
    } ?: return
    var open by remember(b.id) { mutableStateOf(true) }
    if (!open) return
    fun close() { prefs(context).edit().putLong("popup_${b.id}", System.currentTimeMillis()).apply(); open = false }
    Dialog(onDismissRequest = { if (b.dismissible) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.padding(24.dp).fillMaxWidth(0.88f)) {
            Surface(shape = RoundedCornerShape(20.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column {
                    AsyncImage(model = b.imageUrl, contentDescription = b.title, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { openBanner(context, b); close() })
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
