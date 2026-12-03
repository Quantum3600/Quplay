package com.music.quplayui.ui.immersive.lyrics

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import app.quplay.engine.R
import app.quplay.host.android.Covers
import com.bumptech.glide.Glide
import com.music.quplayui.ui.components.spotifyImageUrl
import com.music.quplayui.ui.look.MeshPalette
import com.music.quplayui.ui.look.artworkMeshColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Resolved 4-corner + linear gradient specification shared by both the live Compose preview and
 * the 1080x1920 PNG card renderer so the preview and exported photo match 1:1.
 */
@Immutable
internal data class LyricsGradientSpec(
    val baseColor: Color,
    val linearTop: Color,
    val linearBottom: Color,
    val blobs: List<Color>,
)

internal enum class LyricsBgPreset(
    val id: String,
    val label: String,
    val colors: List<Color>,
) {
    MIDNIGHT(
        id = "midnight",
        label = "Midnight",
        colors = listOf(Color(0xFF1E2270), Color(0xFF2D48B5), Color(0xFF5D34B0), Color(0xFF10133C)),
    ),
    SUNSET(
        id = "sunset",
        label = "Sunset",
        colors = listOf(Color(0xFFE6485C), Color(0xFFF5824E), Color(0xFFA82468), Color(0xFF471242)),
    ),
    OCEAN(
        id = "ocean",
        label = "Ocean",
        colors = listOf(Color(0xFF0E7A72), Color(0xFF1898B8), Color(0xFF29B89A), Color(0xFF0B2C52)),
    ),
    AMETHYST(
        id = "amethyst",
        label = "Amethyst",
        colors = listOf(Color(0xFF6E28D9), Color(0xFFB34AE8), Color(0xFFD645E6), Color(0xFF2B1061)),
    ),
    CRIMSON(
        id = "crimson",
        label = "Crimson",
        colors = listOf(Color(0xFFB91C2E), Color(0xFFE12454), Color(0xFFC75B1E), Color(0xFF470818)),
    ),
    FOREST(
        id = "forest",
        label = "Forest",
        colors = listOf(Color(0xFF077858), Color(0xFF15A879), Color(0xFF3A6B19), Color(0xFF062C20)),
    ),
    GOLD(
        id = "gold",
        label = "Gold",
        colors = listOf(Color(0xFFD17812), Color(0xFFE59A24), Color(0xFF8F3E12), Color(0xFF2B1608)),
    ),
    OBSIDIAN(
        id = "obsidian",
        label = "Obsidian",
        colors = listOf(Color(0xFF334155), Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0B0F17)),
    ),
}

internal sealed class LyricsBackgroundStyle {
    data object AlbumArt : LyricsBackgroundStyle()
    data class Preset(val preset: LyricsBgPreset) : LyricsBackgroundStyle()
    data class Custom(val topColor: Color, val bottomColor: Color) : LyricsBackgroundStyle()
}

private val DefaultFallbackColors = listOf(
    Color(0xFF3A1C71),
    Color(0xFFD76D77),
    Color(0xFF2B5876),
    Color(0xFFFFAF7B),
)

internal fun resolveGradientSpec(
    style: LyricsBackgroundStyle,
    albumPalette: MeshPalette,
): LyricsGradientSpec = when (style) {
    is LyricsBackgroundStyle.AlbumArt -> {
        val raw = (albumPalette.colors.ifEmpty { DefaultFallbackColors } + DefaultFallbackColors).take(4)
        val tuned = raw.map { it.tunedForShare() }
        LyricsGradientSpec(
            baseColor = tuned.first().dimmedForShare(),
            linearTop = tuned[0].dimmedForShare(0.24f),
            linearBottom = tuned[2].dimmedForShare(0.14f),
            blobs = tuned,
        )
    }
    is LyricsBackgroundStyle.Preset -> {
        val c = style.preset.colors
        LyricsGradientSpec(
            baseColor = c.last().dimmedForShare(0.14f),
            linearTop = c[0].dimmedForShare(0.32f),
            linearBottom = c[3].dimmedForShare(0.16f),
            blobs = c,
        )
    }
    is LyricsBackgroundStyle.Custom -> {
        val top = style.topColor
        val bottom = style.bottomColor
        val mid1 = lerp(top, bottom, 0.35f)
        val mid2 = lerp(top, bottom, 0.72f)
        LyricsGradientSpec(
            baseColor = lerp(top, bottom, 0.5f).dimmedForShare(0.16f),
            linearTop = top.dimmedForShare(0.34f),
            linearBottom = bottom.dimmedForShare(0.20f),
            blobs = listOf(top, mid1, bottom, mid2),
        )
    }
}

private fun Color.tunedForShare(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.35f).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceIn(0.28f, 0.58f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.dimmedForShare(lightness: Float = 0.14f): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[2] = lightness.coerceIn(0.06f, 0.45f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Adaptive lyric font size (in logical dp/sp at 360dp reference width, scaled to canvas). */
internal fun shareLyricFontScale(lines: List<String>): Float {
    val totalChars = lines.sumOf { it.length }
    val count = lines.size
    return when {
        count <= 2 && totalChars <= 70 -> 0.060f
        count <= 3 && totalChars <= 120 -> 0.053f
        count <= 4 && totalChars <= 170 -> 0.046f
        totalChars <= 240 -> 0.041f
        else -> 0.036f
    }
}

internal fun isRtlText(text: String): Boolean {
    var rtl = 0
    var ltr = 0
    for (ch in text) {
        if (ch.code in 0xFB1D..0xFB4F) return true
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
        }
    }
    return rtl > ltr
}

internal enum class ShareDestination(val packages: List<String>) {
    WHATSAPP(listOf("com.whatsapp", "com.whatsapp.w4b")),
    INSTAGRAM(listOf("com.instagram.android")),
    TWITTER(listOf("com.twitter.android", "com.twitter.android.lite")),
    SYSTEM(emptyList()),
}

internal enum class ShareOutcome {
    SENT,
    APP_NOT_INSTALLED,
    RENDER_FAILED,
}

/**
 * Renders the 1080x1920 Apple Music-inspired full-screen lyrics photo and launches either a
 * direct app share intent (WhatsApp, Instagram, Twitter) or Android's system share sheet via FileProvider.
 */
internal object LyricsShareCardRenderer {
    private const val W = 1080
    private const val H = 1920

    fun resolveTargetPackage(context: Context, destination: ShareDestination): String? {
        if (destination == ShareDestination.SYSTEM) return null
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_SEND).apply { type = "image/png" }
        return destination.packages.firstOrNull { pkg ->
            probe.setPackage(pkg)
            pm.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY) != null
        }
    }

    suspend fun share(
        context: Context,
        title: String,
        artist: String,
        coverUri: String,
        lines: List<String>,
        style: LyricsBackgroundStyle,
        albumPalette: MeshPalette,
        chooserTitle: String,
        destination: ShareDestination = ShareDestination.SYSTEM,
    ): ShareOutcome {
        val targetPackage = if (destination != ShareDestination.SYSTEM) {
            resolveTargetPackage(context, destination) ?: return ShareOutcome.APP_NOT_INSTALLED
        } else {
            null
        }

        val file = withContext(Dispatchers.IO) {
            runCatching {
                val cover = loadCover(context, coverUri)
                val effectivePalette = if (style is LyricsBackgroundStyle.AlbumArt && cover != null) {
                    val small = Bitmap.createScaledBitmap(cover, 112, 112, true)
                    MeshPalette(artworkMeshColors(small))
                } else {
                    albumPalette
                }
                val spec = resolveGradientSpec(style, effectivePalette)
                val bitmap = render(context, title, artist, cover, lines, spec)
                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                File(dir, "quplay_lyrics.png").also { outFile ->
                    outFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }.getOrNull()
        } ?: return ShareOutcome.RENDER_FAILED

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        return if (targetPackage != null) {
            send.setPackage(targetPackage)
            if (context !is android.app.Activity) send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                context.grantUriPermission(targetPackage, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                context.startActivity(send)
                ShareOutcome.SENT
            } catch (_: ActivityNotFoundException) {
                ShareOutcome.APP_NOT_INSTALLED
            }
        } else {
            val chooser = Intent.createChooser(send, chooserTitle).apply {
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            ShareOutcome.SENT
        }
    }

    private fun loadCover(context: Context, rawUri: String): Bitmap? {
        val resolved = spotifyImageUrl(rawUri)?.let { Covers.large(it) } ?: return null
        val bmp = runCatching {
            Glide.with(context.applicationContext)
                .asBitmap()
                .load(resolved)
                .submit(800, 800)
                .get()
        }.getOrNull() ?: return null
        return if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    }

    private fun render(
        context: Context,
        title: String,
        artist: String,
        cover: Bitmap?,
        lines: List<String>,
        spec: LyricsGradientSpec,
    ): Bitmap {
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // 1. Full-screen atmospheric gradient background.
        c.drawColor(spec.baseColor.toArgb())
        paint.shader = LinearGradient(
            0f, 0f, W.toFloat(), H.toFloat(),
            spec.linearTop.toArgb(), spec.linearBottom.toArgb(),
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint)
        paint.shader = null

        val anchors = listOf(
            0.18f to 0.22f,
            0.84f to 0.18f,
            0.78f to 0.80f,
            0.22f to 0.78f,
        )
        val radius = max(W, H) * 0.72f
        spec.blobs.take(4).forEachIndexed { i, blob ->
            val (ax, ay) = anchors[i]
            val cx = ax * W
            val cy = ay * H
            val argb = blob.toArgb()
            val edge = AndroidColor.argb(0, AndroidColor.red(argb), AndroidColor.green(argb), AndroidColor.blue(argb))
            val center = AndroidColor.argb(218, AndroidColor.red(argb), AndroidColor.green(argb), AndroidColor.blue(argb))
            paint.shader = RadialGradient(cx, cy, radius, intArrayOf(center, edge), null, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, radius, paint)
        }
        paint.shader = null

        // Soft vertical scrim so the card always reads cleanly.
        paint.shader = LinearGradient(
            0f, 0f, 0f, H.toFloat(),
            intArrayOf(AndroidColor.argb(22, 0, 0, 0), AndroidColor.argb(72, 0, 0, 0)),
            null, Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint)
        paint.shader = null

        // 2. Typefaces (Inter variable font when available).
        val baseInter = runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull()
        val boldDisplay = Typeface.create(baseInter ?: Typeface.DEFAULT, Typeface.BOLD)
        val mediumSans = Typeface.create(baseInter ?: Typeface.DEFAULT, Typeface.NORMAL)

        // 3. Measure card internals so the card is vertically centered in the 1080x1920 frame.
        val cardW = W * 0.86f
        val cardLeft = (W - cardW) / 2f
        val cardPad = W * 0.065f
        val innerW = (cardW - cardPad * 2f).toInt()
        val coverSide = W * 0.136f
        val coverGap = W * 0.034f
        val headerTextW = (innerW - coverSide - coverGap).toInt().coerceAtLeast(100)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = W * 0.042f
            typeface = boldDisplay
            fontVariationSettings = "'wght' 700, 'opsz' 32"
        }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(188, 255, 255, 255)
            textSize = W * 0.034f
            typeface = mediumSans
            fontVariationSettings = "'wght' 500, 'opsz' 14"
        }
        val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, headerTextW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        val artistLayout = StaticLayout.Builder.obtain(artist, 0, artist.length, artistPaint, headerTextW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        val headerTextH = titleLayout.height + 6f + artistLayout.height
        val headerH = max(coverSide, headerTextH)

        // Adaptive lyrics font size; shrinks smoothly if very long lines would crowd the 9:16 frame.
        val maxCardH = H - 220f
        val headerToLyricsGap = W * 0.058f
        val lyricsToLogoGap = W * 0.052f
        val logoSize = W * 0.115f
        val baseLyricSize = W * shareLyricFontScale(lines)

        var lyricFontSize = baseLyricSize
        var lyricLayouts: List<StaticLayout>
        var lyricGap: Float
        var lyricsTotalH: Float
        while (true) {
            val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                textSize = lyricFontSize
                typeface = boldDisplay
                fontVariationSettings = "'wght' 800, 'opsz' 32"
            }
            lyricGap = lyricFontSize * 0.36f
            lyricLayouts = lines.map { line ->
                val align = if (isRtlText(line)) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                StaticLayout.Builder.obtain(line, 0, line.length, lyricPaint, innerW)
                    .setAlignment(align)
                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                    .setLineSpacing(0f, 1.20f)
                    .build()
            }
            lyricsTotalH = lyricLayouts.sumOf { it.height.toDouble() }.toFloat() +
                lyricGap * (lyricLayouts.size - 1).coerceAtLeast(0)
            val candidateH = cardPad * 2f + headerH + headerToLyricsGap + lyricsTotalH + lyricsToLogoGap + logoSize
            if (candidateH <= maxCardH || lyricFontSize <= W * 0.026f) break
            lyricFontSize *= 0.90f
        }

        val cardH = cardPad * 2f + headerH + headerToLyricsGap + lyricsTotalH + lyricsToLogoGap + logoSize
        val cardTop = (H - cardH) / 2f
        val cardRect = RectF(cardLeft, cardTop, cardLeft + cardW, cardTop + cardH)
        val cardRadius = W * 0.068f

        // 4. Frosted card container (outer-only drop shadow + tinted glass fill + sheen + crisp border).
        c.save()
        val cardPath = Path().apply { addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW) }
        c.clipOutPath(cardPath)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(95, 0, 0, 0)
            maskFilter = BlurMaskFilter(W * 0.045f, BlurMaskFilter.Blur.NORMAL)
        }
        val shadowRect = RectF(cardRect).apply { offset(0f, W * 0.020f) }
        c.drawRoundRect(shadowRect, cardRadius, cardRadius, shadowPaint)
        c.restore()

        val tintedBase = lerp(spec.baseColor, Color.Black, 0.45f).toArgb()
        paint.color = AndroidColor.argb(
            132,
            AndroidColor.red(tintedBase),
            AndroidColor.green(tintedBase),
            AndroidColor.blue(tintedBase),
        )
        c.drawRoundRect(cardRect, cardRadius, cardRadius, paint)

        paint.shader = LinearGradient(
            cardRect.left, cardRect.top, cardRect.left, cardRect.bottom,
            AndroidColor.argb(38, 255, 255, 255),
            AndroidColor.argb(12, 255, 255, 255),
            Shader.TileMode.CLAMP,
        )
        c.drawRoundRect(cardRect, cardRadius, cardRadius, paint)
        paint.shader = null

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = AndroidColor.argb(58, 255, 255, 255)
        }
        c.drawRoundRect(cardRect, cardRadius, cardRadius, borderPaint)

        // 5. Card Header: Album Art + Song & Artist.
        val innerLeft = cardLeft + cardPad
        var y = cardTop + cardPad
        val coverTop = y + (headerH - coverSide) / 2f
        val coverBox = RectF(innerLeft, coverTop, innerLeft + coverSide, coverTop + coverSide)
        val coverRadius = W * 0.024f
        if (cover != null) {
            val layer = c.saveLayer(coverBox, null)
            paint.color = AndroidColor.BLACK
            c.drawRoundRect(coverBox, coverRadius, coverRadius, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            c.drawBitmap(cover, null, coverBox, paint)
            paint.xfermode = null
            c.restoreToCount(layer)
        } else {
            paint.color = AndroidColor.argb(90, 255, 255, 255)
            c.drawRoundRect(coverBox, coverRadius, coverRadius, paint)
        }
        val coverBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = AndroidColor.argb(46, 255, 255, 255)
        }
        c.drawRoundRect(coverBox, coverRadius, coverRadius, coverBorder)

        val textLeft = innerLeft + coverSide + coverGap
        val textTop = y + (headerH - headerTextH) / 2f
        c.save()
        c.translate(textLeft, textTop)
        titleLayout.draw(c)
        c.translate(0f, titleLayout.height + 6f)
        artistLayout.draw(c)
        c.restore()

        // 6. Selected Lyrics in bold font.
        y += headerH + headerToLyricsGap
        lyricLayouts.forEachIndexed { idx, layout ->
            c.save()
            c.translate(innerLeft, y)
            layout.draw(c)
            c.restore()
            y += layout.height + if (idx < lyricLayouts.lastIndex) lyricGap else 0f
        }

        // 7. App Logo at the bottom-right of the card.
        y += lyricsToLogoGap
        val logoDrawable = ContextCompat.getDrawable(context, R.drawable.msp_ic_notification)?.mutate()
        val logoTint = AndroidColor.argb(224, 255, 255, 255)
        if (logoDrawable != null) {
            logoDrawable.colorFilter = PorterDuffColorFilter(logoTint, PorterDuff.Mode.SRC_IN)
            val iconTop = y.toInt()
            val iconSide = logoSize.toInt()
            val iconLeft = (innerLeft + innerW - logoSize).toInt().coerceAtLeast(innerLeft.toInt())
            logoDrawable.setBounds(iconLeft, iconTop, iconLeft + iconSide, iconTop + iconSide)
            logoDrawable.draw(c)
        }

        return out
    }
}
