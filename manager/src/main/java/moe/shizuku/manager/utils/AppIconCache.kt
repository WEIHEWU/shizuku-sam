package moe.shizuku.manager.utils

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.collection.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import moe.shizuku.manager.manage.InstalledPackages
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * 轻量级应用图标与名称缓存（严格防 .apk mmap、Bitmap 堆积与 Native Heap 碎片化）：
 *
 * 1. 绝不缓存或持有任何 Drawable / Resources / AssetManager 引用，避免钉死底层 ApkAssets；
 * 2. 统一将图标光栅化为 <= 128px 纯像素 Bitmap（ARGB_8888），存入上限 4 MB 的共享 LruCache；
 * 3. 最大并发解码数限制为 2（Dispatchers.IO.limitedParallelism(2) + Semaphore(2)），
 *    绘制后立即 canvas.setBitmap(null) 解除原生 SkCanvas 绑定，并每解码 16 个图标做一次后台原生回收，
 *    防止 AdaptiveIconDrawable 临时层/遮罩 Bitmap 堆积成数百张撑大 scudo Native Heap；
 * 4. 在 MainActivity.onStop()（三星 do_freezer_trap 冻结之前）同步清空缓存并触发原生回收，
 *    同时保留 Application.onTrimMemory 兜底，且绝不触碰任何 Compose 状态。
 */
object AppIconCache {

    private const val MAX_BITMAP_CACHE_KB = 4 * 1024 // 4 MB 硬上限
    private const val MAX_LABEL_CACHE_ENTRIES = 512
    private const val MIN_ICON_PX = 48
    private const val MAX_ICON_PX = 128
    private const val NATIVE_SWEEP_BATCH = 16

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val decodeSemaphore = Semaphore(2)
    private val decodedSinceSweep = AtomicInteger(0)
    private val dirtyNativeAllocations = AtomicBoolean(false)

    private val bitmapCache = object : LruCache<String, Bitmap>(MAX_BITMAP_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private val labelCache = LruCache<String, String>(MAX_LABEL_CACHE_ENTRIES)
    private val packageLabelCache = LruCache<String, String>(MAX_LABEL_CACHE_ENTRIES)

    private fun bitmapKey(packageName: String, userId: Int, sizePx: Int): String =
        "$packageName#$userId@$sizePx"

    private fun labelKey(packageName: String, userId: Int, lastUpdateTime: Long): String =
        "$packageName#$userId:$lastUpdateTime"

    private fun packageLabelKey(packageName: String, userId: Int): String =
        "$packageName#$userId"

    private fun sweepNativeIfNeeded() {
        if (decodedSinceSweep.incrementAndGet() >= NATIVE_SWEEP_BATCH) {
            decodedSinceSweep.set(0)
            Runtime.getRuntime().gc()
            System.runFinalization()
        }
    }

    fun getBitmap(packageName: String, userId: Int, sizePx: Int): Bitmap? {
        val targetSize = sizePx.coerceIn(MIN_ICON_PX, MAX_ICON_PX)
        return bitmapCache[bitmapKey(packageName, userId, targetSize)]
    }

    suspend fun loadBitmap(
        context: Context,
        packageName: String,
        userId: Int,
        sizePx: Int,
        appInfo: ApplicationInfo? = null
    ): Bitmap? {
        val targetSize = sizePx.coerceIn(MIN_ICON_PX, MAX_ICON_PX)
        val key = bitmapKey(packageName, userId, targetSize)
        bitmapCache[key]?.let { return it }

        val appCtx = context.applicationContext
        return withContext(decodeDispatcher) {
            decodeSemaphore.withPermit {
                bitmapCache[key]?.let { return@withPermit it }
                val pm = appCtx.packageManager
                val ai = appInfo ?: runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
                    ?: return@withPermit null
                val rawDrawable = runCatching { ai.loadUnbadgedIcon(pm) }.getOrNull()
                    ?: runCatching { ai.loadIcon(pm) }.getOrNull()
                    ?: return@withPermit null

                var out: Bitmap? = null
                val canvas = Canvas()
                val bitmap = runCatching {
                    val target = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
                    out = target
                    canvas.setBitmap(target)
                    rawDrawable.setBounds(0, 0, targetSize, targetSize)
                    rawDrawable.draw(canvas)
                    target
                }.onFailure {
                    out?.recycle()
                }.getOrNull()
                canvas.setBitmap(null)
                rawDrawable.callback = null

                dirtyNativeAllocations.set(true)
                if (bitmap != null) {
                    bitmapCache.put(key, bitmap)
                }

                // 滚动批量解码期间，每 16 个图标触发一次后台原生回收，及时释放 AdaptiveIconDrawable 临时层位图
                sweepNativeIfNeeded()
                bitmap
            }
        }
    }

    /**
     * 非阻塞读取已缓存名称或 PackageInfo 内置的 nonLocalizedLabel，绝不触发 loadLabel / .apk mmap。
     */
    fun peekLabel(pi: PackageInfo): String? {
        val ai = pi.applicationInfo ?: return pi.packageName
        val userId = UserHandleCompat.getUserId(ai.uid)
        val key = labelKey(pi.packageName, userId, pi.lastUpdateTime)
        labelCache[key]?.let { return it }

        val nonLocalized = ai.nonLocalizedLabel?.toString()?.takeIf { it.isNotBlank() }
        if (nonLocalized != null) {
            labelCache.put(key, nonLocalized)
            packageLabelCache.put(packageLabelKey(pi.packageName, userId), nonLocalized)
            return nonLocalized
        }
        return null
    }

    /**
     * 非阻塞读取按包名缓存的名称，绝不触发 IPC 或 .apk mmap。
     */
    fun peekLabel(packageName: String, userId: Int = UserHandleCompat.myUserId()): String? {
        return packageLabelCache[packageLabelKey(packageName, userId)]
    }

    /**
     * 在受限并发的 decodeDispatcher 上异步解析应用名称，按 16 项节奏触发原生回收，防止批量 loadLabel 堆积 ApkAssets。
     */
    suspend fun loadLabelAsync(
        context: Context,
        packageName: String,
        pi: PackageInfo? = null,
        userId: Int = UserHandleCompat.getUserId(pi?.applicationInfo?.uid ?: (UserHandleCompat.myUserId() * 100000))
    ): String {
        if (pi != null) {
            peekLabel(pi)?.let { return it }
        } else {
            peekLabel(packageName, userId)?.let { return it }
        }

        val appCtx = context.applicationContext
        return withContext(decodeDispatcher) {
            if (pi != null) {
                peekLabel(pi)?.let { return@withContext it }
                val resolved = resolveLabel(appCtx.packageManager, pi)
                sweepNativeIfNeeded()
                resolved
            } else {
                peekLabel(packageName, userId)?.let { return@withContext it }
                val resolvedPi = InstalledPackages.one(appCtx, packageName, 0)
                if (resolvedPi == null) {
                    packageLabelCache.put(packageLabelKey(packageName, userId), packageName)
                    return@withContext packageName
                }
                val resolved = resolveLabel(appCtx.packageManager, resolvedPi)
                packageLabelCache.put(packageLabelKey(packageName, userId), resolved)
                sweepNativeIfNeeded()
                resolved
            }
        }
    }

    fun resolveLabel(pm: PackageManager, pi: PackageInfo): String {
        val ai = pi.applicationInfo ?: return pi.packageName
        val userId = UserHandleCompat.getUserId(ai.uid)
        val key = labelKey(pi.packageName, userId, pi.lastUpdateTime)
        labelCache[key]?.let { return it }

        // 若包自带非本地化字面量名称，直接读取，零 APK 资源映射
        val nonLocalized = ai.nonLocalizedLabel?.toString()?.takeIf { it.isNotBlank() }
        val resolved = nonLocalized
            ?: run {
                dirtyNativeAllocations.set(true)
                runCatching { ai.loadLabel(pm).toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
            }
            ?: pi.packageName

        labelCache.put(key, resolved)
        packageLabelCache.put(packageLabelKey(pi.packageName, userId), resolved)
        return resolved
    }

    fun resolveLabel(context: Context, packageName: String): String {
        val appCtx = context.applicationContext
        val pi = InstalledPackages.one(appCtx, packageName, 0) ?: return packageName
        return resolveLabel(appCtx.packageManager, pi)
    }

    /**
     * 在 MainActivity.onStop() 内同步调用：
     * 抢在 ActivityClient.activityStopped() 通知系统及三星 do_freezer_trap 冻结进程之前，
     * 立即清空图标缓存并触发 NativeAllocationRegistry 回收，确保不留存 4 MB 缓存与临时原生 Bitmap。
     */
    fun onUiStopped() {
        val hadItems = bitmapCache.size() > 0 || labelCache.size() > 0 || packageLabelCache.size() > 0
        val hadDirtyNative = dirtyNativeAllocations.getAndSet(false)
        decodedSinceSweep.set(0)
        bitmapCache.evictAll()
        labelCache.evictAll()
        packageLabelCache.evictAll()
        if (hadItems || hadDirtyNative) {
            Runtime.getRuntime().gc()
            System.runFinalization()
        }
    }

    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            @Suppress("DEPRECATION") level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            bitmapCache.evictAll()
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            labelCache.evictAll()
            packageLabelCache.evictAll()
        }
    }

    fun evictAll() {
        bitmapCache.evictAll()
        labelCache.evictAll()
        packageLabelCache.evictAll()
    }
}
