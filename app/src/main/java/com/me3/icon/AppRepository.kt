package com.me3.icon

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.util.Xml
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PREFS_NAME = "me3_prefs"
private const val KEY_IMPORTED = "imported_components"

/** 读取本机可启动的应用列表（每个包一条，components 为该包的入口 Activity）。 */
fun loadInstalledApps(context: Context): List<AppItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolves: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
    val grouped = LinkedHashMap<String, MutableList<ResolveInfo>>()
    for (ri in resolves) {
        val pkg = ri.activityInfo.packageName
        grouped.getOrPut(pkg) { ArrayList() }.add(ri)
    }
    val result = ArrayList<AppItem>(grouped.size)
    for ((pkg, list) in grouped) {
        val first = list[0]
        val label = first.loadLabel(pm).toString()
        // 桌面启动项的 activity-alias 需要解析到 targetActivity（图标包的 appfilter
        // 通常登记的是 target activity 而不是 alias 名），alias 原名保留用于兼容匹配。
        val primary = LinkedHashSet<String>()
        val aliasSet = LinkedHashSet<String>()
        for (ri in list) {
            val ai = ri.activityInfo
            val p = ai.packageName
            val aliasName = fullClassName(p, ai.name)
            if (aliasName != null) aliasSet.add("$p/$aliasName")
            val targetName = fullClassName(p, ai.targetActivity)
            if (targetName != null) primary.add("$p/$targetName")
            else if (aliasName != null) primary.add("$p/$aliasName")
        }
        val comps = primary.sorted()
        val aliasComps = aliasSet.filter { it !in primary }.sorted()
        val compsFinal = comps
        val pi = try {
            pm.getPackageInfo(pkg, 0)
        } catch (e: Exception) {
            null
        }
        val versionName = pi?.versionName ?: ""
        val versionCode = if (pi == null) {
            0L
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pi.versionCode.toLong()
        }
        val firstInstallTime = pi?.firstInstallTime ?: 0L
        val icon = try {
            first.loadIcon(pm).toBitmap(96, 96).asImageBitmap()
        } catch (e: Exception) {
            null
        }
        result.add(
            AppItem(
                label = label,
                packageName = pkg,
                components = compsFinal,
                versionName = versionName,
                versionCode = versionCode,
                isWebApk = pkg.contains("webapk"),
                firstInstallTime = firstInstallTime,
                icon = icon,
                aliases = aliasComps,
            )
        )
    }
    return result
}

/** 读取内置 appfilter（res/xml/appfilter.xml）中的 ComponentInfo 集合。 */
fun loadBuiltinComponents(context: Context): Set<String> {
    val parser = context.resources.getXml(R.xml.appfilter)
    return try {
        parseAppfilter(parser)
    } finally {
        parser.close()
    }
}

/** 解析外部 appfilter 样式的 XML（<item component="ComponentInfo{pkg/act}" .../>）。 */
fun readAppfilterStream(input: InputStream): Set<String> {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(input, null)
    return parseAppfilter(parser)
}

/** 把 "pkg/.Activity" 这类简写补全为 "pkg/pkg.Activity"。 */
private fun normalizeComponent(raw: String): String {
    val slash = raw.indexOf('/')
    if (slash <= 0 || slash >= raw.length - 1) return raw
    val pkg = raw.substring(0, slash)
    val cls = raw.substring(slash + 1)
    return if (cls.startsWith(".")) "$pkg$cls" else raw
}

/** 把 ActivityInfo 里的类名（可能是 ".Foo" 简写）补全为全限定名。 */
private fun fullClassName(pkg: String, name: String?): String? {
    if (name.isNullOrEmpty()) return null
    return if (name.startsWith(".")) pkg + name else name
}

private fun parseAppfilter(parser: XmlPullParser): Set<String> {
    val set = HashSet<String>()
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name == "item") {
            val comp = parser.getAttributeValue(null, "component")
            if (comp != null && comp.startsWith("ComponentInfo{") && comp.endsWith("}")) {
                set.add(normalizeComponent(comp.substring("ComponentInfo{".length, comp.length - 1)))
            }
        }
        event = parser.next()
    }
    return set
}

fun loadImportedComponents(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return prefs.getStringSet(KEY_IMPORTED, emptySet())?.toSet() ?: emptySet()
}

fun saveImportedComponents(context: Context, set: Set<String>) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putStringSet(KEY_IMPORTED, set)
        .apply()
}

/**
 * 导出选中/未适配应用：zip 内包含 apps.json、appfilter_add.txt、icons/<pkg>.png、icons/<pkg>_circle.png
 */
fun exportAppsZip(context: Context, apps: List<AppItem>, adapted: Set<String>, out: OutputStream) {
    ZipOutputStream(out).use { zip ->
        val arr = JSONArray()
        for (a in apps) {
            val o = JSONObject()
            o.put("label", a.label)
            o.put("applicationId", a.packageName)
            o.put("components", JSONArray(a.components.map { "ComponentInfo{$it}" }))
            o.put("componentNames", JSONArray(a.components))
            o.put("versionName", a.versionName)
            o.put("versionCode", a.versionCode)
            o.put("isWebApk", a.isWebApk)
            o.put("isMultiUser", false)
            o.put("adapted", a.isAdapted(adapted))
            o.put("firstInstallTime", a.firstInstallTime)
            arr.put(o)
        }
        zip.putNextEntry(ZipEntry("apps.json"))
        zip.write(arr.toString(2).toByteArray(Charsets.UTF_8))
        zip.closeEntry()

        val sb = StringBuilder("<!-- 未适配应用的待添加条目；导入此文件不会被当作已完成映射 -->\n")
        for (a in apps) {
            val comp = a.components.firstOrNull() ?: continue
            val slug = a.packageName.map { if (it.isLetterOrDigit()) it else '_' }.joinToString("")
            sb.append("<item component=\"ComponentInfo{").append(comp).append("}\" drawable=\"")
                .append(slug).append("\" />\n")
        }
        zip.putNextEntry(ZipEntry("appfilter_add.txt"))
        zip.write(sb.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()

        for (a in apps) {
            val bmp = loadAppIconBitmap(context, a.packageName) ?: continue
            zip.putNextEntry(ZipEntry("icons/${a.packageName}.png"))
            bmp.compress(Bitmap.CompressFormat.PNG, 100, zip)
            zip.closeEntry()
            val circle = circleMasked(bmp)
            zip.putNextEntry(ZipEntry("icons/${a.packageName}_circle.png"))
            circle.compress(Bitmap.CompressFormat.PNG, 100, zip)
            zip.closeEntry()
        }
    }
}

private fun loadAppIconBitmap(context: Context, pkg: String): Bitmap? {
    return try {
        context.packageManager.getApplicationIcon(pkg).toBitmap(512, 512)
    } catch (e: Exception) {
        null
    }
}

private fun circleMasked(src: Bitmap): Bitmap {
    val size = src.width
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val r = size / 2f
    canvas.drawCircle(r, r, r, paint)
    return out
}


private const val ICON_BITMAP_SIZE = 144

/**
 * 图标包页面的图标位图缓存：在 IO 线程统一解码/渲染一次并缓存，
 * 列表滚动时只取缓存，避免在主线程逐个 getIdentifier/getDrawable/toBitmap 造成掉帧。
 */
object IconPackBitmapCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    fun snapshot(): Map<String, ImageBitmap> = HashMap(cache)

    suspend fun preload(context: Context, packageName: String, slugs: List<String>): Map<String, ImageBitmap> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val res = appContext.resources
            for (slug in slugs) {
                if (cache.containsKey(slug)) continue
                val bitmap = runCatching {
                    val id = res.getIdentifier(slug, "drawable", packageName)
                    if (id == 0) {
                        null
                    } else {
                        res.getDrawable(id, appContext.theme)?.toBitmap(ICON_BITMAP_SIZE, ICON_BITMAP_SIZE)?.asImageBitmap()
                    }
                }.getOrNull()
                if (bitmap != null) cache[slug] = bitmap
            }
            snapshot()
        }
}
