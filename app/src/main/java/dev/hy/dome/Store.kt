package dev.hy.dome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object Store {
    private fun file(ctx: Context) = File(ctx.filesDir, "state.json")

    fun load(ctx: Context): State {
        val f = file(ctx)
        if (f.exists()) {
            runCatching { return stateFromJson(f.readText()) }
        }
        // основной файл повреждён — пробуем последнюю автокопию
        Backups.list(ctx).forEach { b ->
            runCatching { return stateFromJson(b.readText()) }
        }
        return State()
    }

    @Synchronized
    fun save(ctx: Context, st: State) {
        val f = file(ctx)
        val tmp = File(ctx.filesDir, "state.json.tmp")
        tmp.writeText(st.toJson().toString())
        Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

object Backups {
    private fun dir(ctx: Context) = File(ctx.filesDir, "backups").apply { mkdirs() }

    fun list(ctx: Context): List<File> =
        dir(ctx).listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()

    /** Автокопия не чаще раза в 10 минут; хранятся 5 последних. */
    fun auto(ctx: Context, st: State) {
        val last = list(ctx).firstOrNull()
        if (last != null && System.currentTimeMillis() - last.lastModified() < 10 * 60 * 1000L) return
        force(ctx, st)
    }

    fun force(ctx: Context, st: State) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        File(dir(ctx), "layout-$stamp.json").writeText(st.toJson().toString())
        list(ctx).drop(5).forEach { it.delete() }
    }

    fun read(f: File): State? = runCatching { stateFromJson(f.readText()) }.getOrNull()

    fun label(f: File): String {
        val n = f.name.removePrefix("layout-").removeSuffix(".json")
        return runCatching {
            val d = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(n)!!
            SimpleDateFormat("d MMM, HH:mm", Locale("ru")).format(d)
        }.getOrDefault(n)
    }
}

/** Экспорт/импорт раскладки одним zip-файлом (layout.json + картинки). */
object Archive {
    fun export(ctx: Context, st: State, out: OutputStream) {
        val clean = st.withoutSecrets()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("layout.json"))
            z.write(clean.toJson().toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
            val rels = (clean.nodes.flatMap { listOfNotNull(it.iconPath, it.bgPath) } +
                listOfNotNull(clean.s.rootBg)).distinct()
            for (rel in rels) {
                val f = File(ctx.filesDir, rel)
                if (!f.exists()) continue
                z.putNextEntry(ZipEntry(rel))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    /** Возвращает новое состояние или null, если файл не похож на архив раскладки. */
    fun import(ctx: Context, input: InputStream): State? {
        var json: String? = null
        val base = ctx.filesDir.canonicalFile
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                if (e.name == "layout.json") {
                    json = z.readBytes().toString(Charsets.UTF_8)
                } else if (e.name.startsWith("icons/") || e.name.startsWith("bg/")) {
                    val target = File(ctx.filesDir, e.name).canonicalFile
                    if (!target.path.startsWith(base.path + File.separator)) continue // защита от ../
                    target.parentFile?.mkdirs()
                    target.outputStream().use { z.copyTo(it) }
                }
            }
        }
        val text = json ?: return null
        return runCatching { stateFromJson(text).sanitizedForImport() }.getOrNull()
    }
}

/** Картинки для иконок и фонов: копируются в приватную папку и уменьшаются. */
object Pics {
    fun decode(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val big = maxOf(info.size.width, info.size.height)
            if (big > maxSide) {
                val k = maxSide.toFloat() / big
                dec.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            }
        }
    }.getOrNull()

    /** Сохраняет bitmap; возвращает путь относительно filesDir. */
    fun save(ctx: Context, bmp: Bitmap, folder: String, key: Long): String? = runCatching {
        val dir = File(ctx.filesDir, folder).apply { mkdirs() }
        val name = "$key-${System.currentTimeMillis()}.webp"
        File(dir, name).outputStream().use {
            @Suppress("DEPRECATION")
            bmp.compress(Bitmap.CompressFormat.WEBP, 90, it)
        }
        "$folder/$name"
    }.getOrNull()

    fun delete(ctx: Context, rel: String?) {
        if (rel == null) return
        runCatching { File(ctx.filesDir, rel).delete() }
    }

    fun exists(ctx: Context, rel: String?): Boolean = rel != null && File(ctx.filesDir, rel).exists()
}
