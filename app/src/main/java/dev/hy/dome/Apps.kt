package dev.hy.dome

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val pkg: String, val cls: String, val label: String)

object Apps {
    fun load(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { AppInfo(it.activityInfo.packageName, it.activityInfo.name, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg + "/" + it.cls }
            .sortedBy { it.label.lowercase() }
    }

    fun launch(ctx: Context, pkg: String, cls: String): Boolean = try {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(pkg, cls))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        ctx.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    fun appSettings(ctx: Context, pkg: String) {
        runCatching {
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun uninstall(ctx: Context, pkg: String) {
        runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_DELETE).setData(android.net.Uri.parse("package:$pkg"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private val cache = LruCache<String, ImageBitmap>(300)

    fun icon(ctx: Context, pkg: String, cls: String): ImageBitmap? {
        val key = "$pkg/$cls"
        cache.get(key)?.let { return it }
        return runCatching {
            val d = ctx.packageManager.getActivityIcon(ComponentName(pkg, cls))
            d.toBitmap(144, 144).asImageBitmap()
        }.getOrNull()?.also { cache.put(key, it) }
    }

    fun dropIcon(pkg: String) {
        cache.snapshot().keys.filter { it.startsWith("$pkg/") }.forEach { cache.remove(it) }
    }
}

@Composable
fun AppIcon(pkg: String, cls: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(initialValue = null, pkg, cls) {
        value = withContext(Dispatchers.Default) { Apps.icon(ctx, pkg, cls) }
    }
    val b = bmp
    if (b != null) {
        Image(bitmap = b, contentDescription = null, modifier = modifier.size(size))
    } else {
        androidx.compose.foundation.layout.Box(modifier.size(size))
    }
}
