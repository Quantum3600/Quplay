package com.music.quplayui.ui.immersive.lyrics

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import app.quplay.engine.R
import app.quplay.host.android.Covers
import com.bumptech.glide.integration.compose.CrossFade
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.music.quplayui.data.entity.Lyrics
import com.music.quplayui.di.Haptics
import com.music.quplayui.ui.components.shareLyricLines
import com.music.quplayui.ui.components.spotifyImageUrl
import com.music.quplayui.ui.immersive.Immersive
import com.music.quplayui.ui.immersive.components.immersiveClickable
import com.music.quplayui.ui.immersive.motion.ImmersiveMotion
import com.music.quplayui.ui.look.ImmersiveDisplay
import com.music.quplayui.ui.look.MeshGradientBackground
import com.music.quplayui.ui.look.MeshPalette
import com.music.quplayui.ui.look.rememberArtworkColors
import com.music.quplayui.ui.look.rememberReduceMotion
import com.music.quplayui.ui.viewmodel.LyricsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.max

/** Request payload to open the Apple Music-inspired Lyrics Sharing screen. */
@Immutable
data class LyricsShareRequest(
    val lyrics: Lyrics,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val trackId: String,
    val initialLineIndex: Int? = null,
    val activeLineIndex: Int = -1,
)

/** Global overlay controller so both the lyrics panel and song options sheet can open it seamlessly. */
object LyricsShareOverlay {
    val request = MutableStateFlow<LyricsShareRequest?>(null)

    fun show(req: LyricsShareRequest) {
        request.value = req
    }

    fun dismiss() {
        request.value = null
    }
}

/** Hosted inside ImmersiveShell (App.kt) above the player sheet. */
@Composable
fun ImmersiveLyricsShareHost() {
    val activeRequest by LyricsShareOverlay.request.collectAsState()
    var lastRequest by remember { mutableStateOf<LyricsShareRequest?>(null) }
    if (activeRequest != null) lastRequest = activeRequest

    val reduce = rememberReduceMotion()
    AnimatedVisibility(
        visible = activeRequest != null,
        enter = if (reduce) fadeIn(tween(ImmersiveMotion.FADE_MS))
        else slideInVertically(tween(ImmersiveMotion.MEDIUM_MS, easing = FastOutSlowInEasing)) { it / 5 } +
            fadeIn(tween(ImmersiveMotion.MEDIUM_MS)),
        exit = if (reduce) fadeOut(tween(ImmersiveMotion.FADE_MS))
        else slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it / 6 } +
            fadeOut(tween(220)),
    ) {
        lastRequest?.let { req ->
            ImmersiveLyricsShareScreen(
                request = req,
                onDismiss = { LyricsShareOverlay.dismiss() },
            )
        }
    }
}

private enum class ShareStep {
    SELECT,
    CUSTOMIZE,
}

private data class SelectableLine(
    val sourceIndex: Int,
    val text: String,
    val hasGapBefore: Boolean,
)

@Composable
private fun ImmersiveLyricsShareScreen(
    request: LyricsShareRequest,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(view) {
        val was = view.isSoundEffectsEnabled
        view.isSoundEffectsEnabled = false
        onDispose { view.isSoundEffectsEnabled = was }
    }

    val resolvedCover = remember(request.coverUrl) {
        spotifyImageUrl(request.coverUrl)?.let { Covers.large(it) }
    }
    val albumPalette = rememberArtworkColors(resolvedCover)

    val selectableLines = remember(request.lyrics) {
        val out = ArrayList<SelectableLine>(request.lyrics.lines.size)
        var pendingGap = false
        request.lyrics.lines.forEachIndexed { idx, line ->
            val trimmed = line.text.trim()
            if (trimmed.isEmpty() || trimmed == "♪") {
                if (out.isNotEmpty()) pendingGap = true
            } else {
                out += SelectableLine(sourceIndex = idx, text = trimmed, hasGapBefore = pendingGap)
                pendingGap = false
            }
        }
        out
    }

    var selectedRange by remember(request) {
        val initialPos = request.initialLineIndex?.let { src ->
            selectableLines.indexOfFirst { it.sourceIndex == src }.takeIf { it >= 0 }
        }
        mutableStateOf(initialPos?.let { it..it })
    }
    var step by remember(request) { mutableStateOf(ShareStep.SELECT) }

    // Default background gradient is the album art color gradient; custom starts seeded from it too.
    var bgStyle by remember(request) { mutableStateOf<LyricsBackgroundStyle>(LyricsBackgroundStyle.AlbumArt) }
    val defaultCustomTop = albumPalette.colors.getOrNull(0) ?: Color(0xFFE6485C)
    val defaultCustomBottom = albumPalette.colors.getOrNull(2) ?: Color(0xFF2D48B5)
    var customTopColor by remember(request) { mutableStateOf(defaultCustomTop) }
    var customBottomColor by remember(request) { mutableStateOf(defaultCustomBottom) }
    var customInitialized by remember(request) { mutableStateOf(false) }
    LaunchedEffect(albumPalette) {
        if (!customInitialized && albumPalette.colors.size >= 3) {
            customTopColor = albumPalette.colors[0]
            customBottomColor = albumPalette.colors[2]
            customInitialized = true
        }
    }

    BackHandler {
        if (step == ShareStep.CUSTOMIZE) step = ShareStep.SELECT
        else onDismiss()
    }

    val effectiveStyle = when (val s = bgStyle) {
        is LyricsBackgroundStyle.Custom -> LyricsBackgroundStyle.Custom(customTopColor, customBottomColor)
        else -> s
    }
    val gradientSpec = remember(effectiveStyle, albumPalette) {
        resolveGradientSpec(effectiveStyle, albumPalette)
    }

    val selectedLines = remember(selectedRange, selectableLines) {
        selectedRange?.mapNotNull { selectableLines.getOrNull(it)?.text }.orEmpty()
    }

    val reduce = rememberReduceMotion()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (reduce) {
                    fadeIn(tween(ImmersiveMotion.FADE_MS)) togetherWith fadeOut(tween(ImmersiveMotion.FADE_MS))
                } else if (targetState == ShareStep.CUSTOMIZE) {
                    (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 5 } + fadeOut(tween(200)))
                } else {
                    (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(240))) togetherWith
                        (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeOut(tween(200)))
                }
            },
            label = "lyricsShareStep",
        ) { currentStep ->
            when (currentStep) {
                ShareStep.SELECT -> {
                    val maxLinesMsg = stringResource(R.string.lyrics_select_max, LyricsViewModel.MAX_SHARED_LINES)
                    LineSelectionStep(
                        request = request,
                        albumPalette = albumPalette,
                        lines = selectableLines,
                        selectedRange = selectedRange,
                        onToggleLine = { idx ->
                            Haptics.click()
                            val run = selectedRange
                            when {
                                run == null -> selectedRange = idx..idx
                                idx == run.first && idx == run.last -> selectedRange = null
                                idx == run.first -> selectedRange = (idx + 1)..run.last
                                idx == run.last -> selectedRange = run.first..(idx - 1)
                                idx in run -> selectedRange = run.first..(idx - 1)
                                else -> {
                                    val wider = minOf(run.first, idx)..maxOf(run.last, idx)
                                    if (wider.last - wider.first + 1 <= LyricsViewModel.MAX_SHARED_LINES) {
                                        selectedRange = wider
                                    } else if (run.first == run.last) {
                                        selectedRange = idx..idx
                                    } else {
                                        Toast.makeText(context, maxLinesMsg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                    onClear = {
                        Haptics.click()
                        selectedRange = null
                    },
                    onShareText = {
                        val range = selectedRange ?: return@LineSelectionStep
                        val firstSrc = selectableLines.getOrNull(range.first)?.sourceIndex ?: return@LineSelectionStep
                        val lastSrc = selectableLines.getOrNull(range.last)?.sourceIndex ?: return@LineSelectionStep
                        shareLyricLines(context, request.lyrics, firstSrc..lastSrc, request.title, request.artist)
                        onDismiss()
                    },
                    onContinue = {
                        Haptics.click()
                        step = ShareStep.CUSTOMIZE
                    },
                    onClose = onDismiss,
                )
                }

                ShareStep.CUSTOMIZE -> CardCustomizeStep(
                    request = request,
                    resolvedCover = resolvedCover,
                    albumPalette = albumPalette,
                    selectedLines = selectedLines,
                    bgStyle = effectiveStyle,
                    gradientSpec = gradientSpec,
                    customTopColor = customTopColor,
                    customBottomColor = customBottomColor,
                    onSelectStyle = { style ->
                        Haptics.click()
                        bgStyle = style
                    },
                    onCustomColorsChange = { top, bottom ->
                        customTopColor = top
                        customBottomColor = bottom
                        bgStyle = LyricsBackgroundStyle.Custom(top, bottom)
                    },
                    onBack = { step = ShareStep.SELECT },
                    onClose = onDismiss,
                )
            }
        }
    }
}

// ─── Step 1: Select Lines ────────────────────────────────────────────────────────────────

@Composable
private fun LineSelectionStep(
    request: LyricsShareRequest,
    albumPalette: MeshPalette,
    lines: List<SelectableLine>,
    selectedRange: IntRange?,
    onToggleLine: (Int) -> Unit,
    onClear: () -> Unit,
    onShareText: () -> Unit,
    onContinue: () -> Unit,
    onClose: () -> Unit,
) {
    val selectedCount = selectedRange?.let { it.last - it.first + 1 } ?: 0
    val listState = rememberLazyListState()
    val keepScroll = remember(listState) { keepScrollInList(listState) }

    LaunchedEffect(request) {
        val targetSource = request.initialLineIndex ?: request.activeLineIndex.takeIf { it >= 0 }
        val targetIdx = targetSource?.let { src ->
            lines.indexOfFirst { it.sourceIndex == src }.takeIf { it >= 0 }
        }
        if (targetIdx != null) {
            snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
            val offset = -(listState.layoutInfo.viewportSize.height * 0.28f).toInt()
            listState.scrollToItem(targetIdx, offset)
        }
    }

    Box(Modifier.fillMaxSize()) {
        MeshGradientBackground(
            palette = albumPalette,
            trackKey = request.trackId,
            colorFadeMillis = 600,
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShareCircleButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.bottom_actions_close),
                    onClick = onClose,
                )
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.lyrics_share_title),
                        style = Immersive.Headline.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        text = if (selectedCount > 0) {
                            stringResource(R.string.lyrics_share_selected_count, selectedCount, LyricsViewModel.MAX_SHARED_LINES)
                        } else {
                            stringResource(R.string.lyrics_share_select_hint, LyricsViewModel.MAX_SHARED_LINES)
                        },
                        style = Immersive.Caption,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                }
                if (selectedCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .immersiveClickable(onClick = onClear)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_share_clear),
                            style = Immersive.Caption.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                            color = Color.White,
                        )
                    }
                } else {
                    Spacer(Modifier.size(38.dp))
                }
            }

            // Song mini pill context
            Text(
                text = "${request.title} · ${request.artist}",
                style = Immersive.Subhead.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )

            // Selectable lyrics lines
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(keepScroll)
                    .fadingEdges(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(lines, key = { _, item -> item.sourceIndex }) { index, line ->
                    if (line.hasGapBefore) {
                        Spacer(Modifier.height(14.dp))
                    }
                    SelectableLyricRow(
                        text = line.text,
                        selected = selectedRange?.let { index in it } == true,
                        onClick = { onToggleLine(index) },
                    )
                }
            }

            // Bottom floating bar — dark gradient extends behind the system navigation bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.85f)),
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(visible = selectedCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .immersiveClickable(onClick = onShareText)
                                .semantics {
                                    // Accessibility description for text sharing
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Notes,
                                contentDescription = stringResource(R.string.lyrics_share_text),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    val enabled = selectedCount > 0
                    val fillColor by animateColorAsState(
                        if (enabled) Color.White else Color.White.copy(alpha = 0.14f),
                        tween(180),
                        label = "continueFill",
                    )
                    val contentColor by animateColorAsState(
                        if (enabled) Color.Black else Color.White.copy(alpha = 0.38f),
                        tween(180),
                        label = "continueContent",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(CircleShape)
                            .background(fillColor)
                            .immersiveClickable(enabled = enabled, onClick = onContinue)
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_share_continue),
                            style = Immersive.BodyStrong.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = contentColor,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableLyricRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rtl = remember(text) { isRtlText(text) }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            selected -> 1f
            else -> 0.985f
        },
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "lineScale",
    )
    val fill by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.20f) else Color.Transparent,
        animationSpec = tween(180),
        label = "lineFill",
    )
    val stroke by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.34f) else Color.Transparent,
        animationSpec = tween(180),
        label = "lineStroke",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.50f),
        animationSpec = tween(180),
        label = "lineTextColor",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
            }
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .border(1.dp, stroke, RoundedCornerShape(18.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = text,
            style = Immersive.Lyric.copy(
                fontSize = 23.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
            ),
            color = textColor,
            modifier = Modifier.weight(1f),
        )
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(150)) + androidx.compose.animation.scaleIn(tween(180)),
            exit = fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

// ─── Step 2: Card Preview & Gradient Customizer ──────────────────────────────────────────

@Composable
private fun CardCustomizeStep(
    request: LyricsShareRequest,
    resolvedCover: String?,
    albumPalette: MeshPalette,
    selectedLines: List<String>,
    bgStyle: LyricsBackgroundStyle,
    gradientSpec: LyricsGradientSpec,
    customTopColor: Color,
    customBottomColor: Color,
    onSelectStyle: (LyricsBackgroundStyle) -> Unit,
    onCustomColorsChange: (Color, Color) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTarget by remember { mutableStateOf<ShareDestination?>(null) }
    val chooserTitle = stringResource(R.string.lyrics_share)
    val failedText = stringResource(R.string.lyrics_share_failed)
    val whatsappLabel = stringResource(R.string.lyrics_share_whatsapp)
    val instagramLabel = stringResource(R.string.lyrics_share_instagram)
    val twitterLabel = stringResource(R.string.lyrics_share_twitter)
    val moreLabel = stringResource(R.string.lyrics_share_more)
    val whatsappMissing = stringResource(R.string.lyrics_share_app_not_installed, whatsappLabel)
    val instagramMissing = stringResource(R.string.lyrics_share_app_not_installed, instagramLabel)
    val twitterMissing = stringResource(R.string.lyrics_share_app_not_installed, twitterLabel)

    val whatsappAvailable = remember(context) {
        LyricsShareCardRenderer.resolveTargetPackage(context, ShareDestination.WHATSAPP) != null
    }
    val instagramAvailable = remember(context) {
        LyricsShareCardRenderer.resolveTargetPackage(context, ShareDestination.INSTAGRAM) != null
    }
    val twitterAvailable = remember(context) {
        LyricsShareCardRenderer.resolveTargetPackage(context, ShareDestination.TWITTER) != null
    }

    fun triggerShare(destination: ShareDestination, missingMessage: String?) {
        if (activeTarget != null) return
        Haptics.confirm()
        activeTarget = destination
        scope.launch {
            val outcome = LyricsShareCardRenderer.share(
                context = context,
                title = request.title,
                artist = request.artist,
                coverUri = request.coverUrl,
                lines = selectedLines,
                style = bgStyle,
                albumPalette = albumPalette,
                chooserTitle = chooserTitle,
                destination = destination,
            )
            activeTarget = null
            when (outcome) {
                ShareOutcome.APP_NOT_INSTALLED -> {
                    Toast.makeText(context, missingMessage ?: failedText, Toast.LENGTH_SHORT).show()
                }
                ShareOutcome.RENDER_FAILED -> {
                    Toast.makeText(context, failedText, Toast.LENGTH_SHORT).show()
                }
                ShareOutcome.SENT -> Unit
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Ambient blurred-feeling backdrop matching the chosen card gradient.
        ShareGradientCanvas(gradientSpec, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShareCircleButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.immersive_shell_back),
                    onClick = onBack,
                )
                Text(
                    text = stringResource(R.string.lyrics_share_title),
                    style = Immersive.Headline.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                ShareCircleButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.bottom_actions_close),
                    onClick = onClose,
                )
            }

            // Full-Screen 9:16 Photo Live Preview
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val ratio = 9f / 16f
                val previewW = minOf(maxWidth, maxHeight * ratio).coerceAtLeast(1.dp)
                val previewH = previewW / ratio
                FullScreenPhotoPreview(
                    title = request.title,
                    artist = request.artist,
                    coverUrl = resolvedCover,
                    lines = selectedLines,
                    gradientSpec = gradientSpec,
                    modifier = Modifier.size(previewW, previewH),
                )
            }

            // Bottom Customization + Direct Share Targets — dark gradient extends behind system nav bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.36f), Color.Black.copy(alpha = 0.68f)),
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(top = 6.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Inline Custom Gradient Editor when Custom is active
                AnimatedVisibility(
                    visible = bgStyle is LyricsBackgroundStyle.Custom,
                    enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150)),
                ) {
                    CustomGradientEditor(
                        topColor = customTopColor,
                        bottomColor = customBottomColor,
                        onColorsChange = onCustomColorsChange,
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }

                // Gradient Preset Swatches
                GradientSwatchRow(
                    albumCoverUrl = resolvedCover,
                    albumPalette = albumPalette,
                    selectedStyle = bgStyle,
                    customTopColor = customTopColor,
                    customBottomColor = customBottomColor,
                    onSelectStyle = onSelectStyle,
                )

                // Direct Share Row: WhatsApp, Instagram, Twitter, More
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DirectShareTargetButton(
                        label = whatsappLabel,
                        brush = Brush.linearGradient(listOf(Color(0xFF25D366), Color(0xFF128C7E))),
                        available = whatsappAvailable,
                        loading = activeTarget == ShareDestination.WHATSAPP,
                        enabled = activeTarget == null,
                        onClick = { triggerShare(ShareDestination.WHATSAPP, whatsappMissing) },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share_whatsapp),
                            contentDescription = whatsappLabel,
                            tint = Color.White,
                            modifier = Modifier.size(25.dp),
                        )
                    }
                    DirectShareTargetButton(
                        label = instagramLabel,
                        brush = Brush.linearGradient(
                            listOf(
                                Color(0xFFF58529),
                                Color(0xFFDD2A7B),
                                Color(0xFF8134AF),
                                Color(0xFF515BD4),
                            ),
                        ),
                        available = instagramAvailable,
                        loading = activeTarget == ShareDestination.INSTAGRAM,
                        enabled = activeTarget == null,
                        onClick = { triggerShare(ShareDestination.INSTAGRAM, instagramMissing) },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share_instagram),
                            contentDescription = instagramLabel,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    DirectShareTargetButton(
                        label = twitterLabel,
                        brush = Brush.linearGradient(listOf(Color(0xFF1DA1F2), Color(0xFF0D8BD9))),
                        available = twitterAvailable,
                        loading = activeTarget == ShareDestination.TWITTER,
                        enabled = activeTarget == null,
                        onClick = { triggerShare(ShareDestination.TWITTER, twitterMissing) },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share_twitter),
                            contentDescription = twitterLabel,
                            tint = Color.White,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    DirectShareTargetButton(
                        label = moreLabel,
                        brush = Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.14f)),
                        ),
                        available = true,
                        loading = activeTarget == ShareDestination.SYSTEM,
                        enabled = activeTarget == null,
                        onClick = { triggerShare(ShareDestination.SYSTEM, null) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = moreLabel,
                            tint = Color.White,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectShareTargetButton(
    label: String,
    brush: Brush,
    available: Boolean,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .graphicsLayer { alpha = if (available) 1f else 0.48f }
            .immersiveClickable(enabled = enabled, onClick = onClick, pressedScale = 0.90f),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .shadow(10.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(brush)
                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                iconContent()
            }
        }
        Text(
            text = label,
            style = Immersive.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
        )
    }
}

// ─── Full-Screen Photo Preview (9:16 proportional match to 1080x1920 export) ───────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun FullScreenPhotoPreview(
    title: String,
    artist: String,
    coverUrl: String?,
    lines: List<String>,
    gradientSpec: LyricsGradientSpec,
    modifier: Modifier = Modifier,
) {
    val frameShape = RoundedCornerShape(22.dp)
    BoxWithConstraints(
        modifier = modifier
            .shadow(24.dp, frameShape, clip = false)
            .clip(frameShape)
            .border(1.dp, Color.White.copy(alpha = 0.16f), frameShape),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val frameW = maxWidth
        val frameWPx = with(density) { frameW.toPx() }
        val cardW = frameW * 0.86f
        val cardRadius = frameW * 0.068f
        val cardPad = frameW * 0.065f
        val coverSide = frameW * 0.136f
        val coverRadius = frameW * 0.024f
        val coverGap = frameW * 0.034f
        val headerToLyricsGap = frameW * 0.058f
        val lyricsToLogoGap = frameW * 0.052f
        val logoSize = frameW * 0.115f

        val titleSp = with(density) { (frameWPx * 0.042f).toSp() }
        val artistSp = with(density) { (frameWPx * 0.034f).toSp() }
        val baseLyricFraction = shareLyricFontScale(lines)
        val totalChars = lines.sumOf { it.length }
        val lyricFraction = if (totalChars > 260) (baseLyricFraction * 0.88f) else baseLyricFraction
        val lyricSp = with(density) { (frameWPx * lyricFraction).toSp() }
        val lyricGap = with(density) { (frameWPx * lyricFraction * 0.36f).toDp() }

        // Background gradient matching LyricsShareCardRenderer
        ShareGradientCanvas(gradientSpec, Modifier.fillMaxSize())

        // Centered Apple Music-style Lyrics Card
        val cardShape = RoundedCornerShape(cardRadius)
        val tintedCardFill = lerp(gradientSpec.baseColor, Color.Black, 0.45f).copy(alpha = 0.52f)
        Box(
            modifier = Modifier
                .width(cardW)
                .drawBehind {
                    val radiusPx = cardRadius.toPx()
                    val blurPx = (frameW * 0.045f).toPx().coerceAtLeast(1f)
                    val offsetYPx = (frameW * 0.020f).toPx()
                    val cardPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = size.width,
                                bottom = size.height,
                                cornerRadius = CornerRadius(radiusPx, radiusPx),
                            ),
                        )
                    }
                    clipPath(cardPath, ClipOp.Difference) {
                        drawIntoCanvas { canvas ->
                            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.argb(95, 0, 0, 0)
                                maskFilter = android.graphics.BlurMaskFilter(
                                    blurPx,
                                    android.graphics.BlurMaskFilter.Blur.NORMAL,
                                )
                            }
                            canvas.nativeCanvas.drawRoundRect(
                                0f,
                                offsetYPx,
                                size.width,
                                size.height + offsetYPx,
                                radiusPx,
                                radiusPx,
                                paint,
                            )
                        }
                    }
                }
                .clip(cardShape)
                .background(tintedCardFill, cardShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.05f)),
                    ),
                    cardShape,
                )
                .border(1.dp, Color.White.copy(alpha = 0.23f), cardShape)
                .padding(cardPad),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header: Album Art + Song & Artist
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(coverSide)
                            .clip(RoundedCornerShape(coverRadius))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(coverRadius)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverUrl != null) {
                            GlideImage(
                                model = coverUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                transition = CrossFade,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxSize(0.45f),
                            )
                        }
                    }
                    Spacer(Modifier.width(coverGap))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = ImmersiveDisplay,
                            fontWeight = FontWeight.Bold,
                            fontSize = titleSp,
                            lineHeight = titleSp * 1.15f,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = artist,
                            fontFamily = Immersive.Body.fontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = artistSp,
                            lineHeight = artistSp * 1.2f,
                            color = Color.White.copy(alpha = 0.74f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.height(headerToLyricsGap))

                // Bold Lyrics
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(lyricGap),
                ) {
                    lines.forEach { line ->
                        val rtl = isRtlText(line)
                        Text(
                            text = line,
                            fontFamily = ImmersiveDisplay,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = lyricSp,
                            lineHeight = lyricSp * 1.20f,
                            color = Color.White,
                            textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                            style = Immersive.Lyric.copy(
                                textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(lyricsToLogoGap))

                // App Logo at the bottom-right of the card
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.msp_ic_notification),
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(logoSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareGradientCanvas(spec: LyricsGradientSpec, modifier: Modifier = Modifier) {
    val base by animateColorAsState(spec.baseColor, tween(320), label = "shareBgBase")
    val linearTop by animateColorAsState(spec.linearTop, tween(320), label = "shareBgTop")
    val linearBottom by animateColorAsState(spec.linearBottom, tween(320), label = "shareBgBottom")
    val blobs = spec.blobs.take(4).mapIndexed { i, c ->
        animateColorAsState(c, tween(320), label = "shareBgBlob$i").value
    }

    Canvas(modifier = modifier) {
        drawRect(base)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(linearTop, linearBottom),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val anchors = listOf(
            Offset(0.18f, 0.22f),
            Offset(0.84f, 0.18f),
            Offset(0.78f, 0.80f),
            Offset(0.22f, 0.78f),
        )
        val radius = max(size.width, size.height) * 0.72f
        blobs.forEachIndexed { i, color ->
            val center = Offset(anchors[i].x * size.width, anchors[i].y * size.height)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.85f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.28f)),
            ),
        )
    }
}

// ─── Background Gradient Swatch Picker & Custom Gradient Editor ──────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun GradientSwatchRow(
    albumCoverUrl: String?,
    albumPalette: MeshPalette,
    selectedStyle: LyricsBackgroundStyle,
    customTopColor: Color,
    customBottomColor: Color,
    onSelectStyle: (LyricsBackgroundStyle) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Default: Album Art gradient
        item(key = "album_art") {
            val selected = selectedStyle is LyricsBackgroundStyle.AlbumArt
            val albumColors = (albumPalette.colors.ifEmpty { listOf(Color(0xFF3A1C71), Color(0xFFD76D77)) }).take(2)
            SwatchItem(
                label = stringResource(R.string.lyrics_share_bg_album),
                selected = selected,
                onClick = { onSelectStyle(LyricsBackgroundStyle.AlbumArt) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(albumColors)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (albumCoverUrl != null) {
                        GlideImage(
                            model = albumCoverUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // 2. Curated gradient presets
        items(LyricsBgPreset.entries, key = { it.id }) { preset ->
            val selected = selectedStyle is LyricsBackgroundStyle.Preset && selectedStyle.preset == preset
            SwatchItem(
                label = preset.label,
                selected = selected,
                onClick = { onSelectStyle(LyricsBackgroundStyle.Preset(preset)) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(preset.colors[0], preset.colors[1], preset.colors[2]))),
                )
            }
        }

        // 3. Custom gradient builder
        item(key = "custom") {
            val selected = selectedStyle is LyricsBackgroundStyle.Custom
            SwatchItem(
                label = stringResource(R.string.lyrics_share_bg_custom),
                selected = selected,
                onClick = { onSelectStyle(LyricsBackgroundStyle.Custom(customTopColor, customBottomColor)) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (selected) Brush.linearGradient(listOf(customTopColor, customBottomColor))
                            else Brush.sweepGradient(
                                listOf(
                                    Color(0xFFFF3B30),
                                    Color(0xFFFFCC00),
                                    Color(0xFF34C759),
                                    Color(0xFF00C7BE),
                                    Color(0xFF007AFF),
                                    Color(0xFFAF52DE),
                                    Color(0xFFFF2D55),
                                    Color(0xFFFF3B30),
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SwatchItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    swatchContent: @Composable () -> Unit,
) {
    val ringColor by animateColorAsState(
        if (selected) Color.White else Color.White.copy(alpha = 0.20f),
        tween(160),
        label = "swatchRing",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.immersiveClickable(onClick = onClick, pressedScale = 0.92f),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .border(if (selected) 2.5.dp else 1.dp, ringColor, CircleShape)
                .padding(if (selected) 4.dp else 2.dp)
                .clip(CircleShape),
        ) {
            swatchContent()
        }
        Text(
            text = label,
            style = Immersive.Caption.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
            maxLines = 1,
        )
    }
}

@Composable
private fun CustomGradientEditor(
    topColor: Color,
    bottomColor: Color,
    onColorsChange: (Color, Color) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingTop by remember { mutableStateOf(true) }
    val activeColor = if (editingTop) topColor else bottomColor
    val hsl = remember(activeColor) {
        FloatArray(3).also { ColorUtils.colorToHSL(activeColor.toArgb(), it) }
    }
    var hue by remember(editingTop) { mutableFloatStateOf(hsl[0]) }
    var sat by remember(editingTop) { mutableFloatStateOf(hsl[1].coerceIn(0.25f, 1f)) }
    var light by remember(editingTop) { mutableFloatStateOf(hsl[2].coerceIn(0.14f, 0.72f)) }

    // Keep sliders synced if colors are swapped externally.
    LaunchedEffect(activeColor) {
        val fresh = FloatArray(3)
        ColorUtils.colorToHSL(activeColor.toArgb(), fresh)
        if (fresh[1] > 0.02f) hue = fresh[0]
        sat = fresh[1].coerceIn(0.20f, 1f)
        light = fresh[2].coerceIn(0.14f, 0.72f)
    }

    fun emitColor(newHue: Float, newSat: Float, newLight: Float) {
        val c = Color(ColorUtils.HSLToColor(floatArrayOf(newHue, newSat, newLight)))
        if (editingTop) onColorsChange(c, bottomColor) else onColorsChange(topColor, c)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ColorStopChip(
                label = stringResource(R.string.lyrics_share_bg_top),
                color = topColor,
                selected = editingTop,
                onClick = { editingTop = true },
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .immersiveClickable(
                        onClick = {
                            Haptics.click()
                            onColorsChange(bottomColor, topColor)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = stringResource(R.string.lyrics_share_bg_swap),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            ColorStopChip(
                label = stringResource(R.string.lyrics_share_bg_bottom),
                color = bottomColor,
                selected = !editingTop,
                onClick = { editingTop = false },
                modifier = Modifier.weight(1f),
            )
        }

        // Hue Spectrum Slider
        ColorBarSlider(
            fraction = (hue / 360f).coerceIn(0f, 1f),
            brush = Brush.horizontalGradient(
                listOf(
                    Color.Red,
                    Color.Yellow,
                    Color.Green,
                    Color.Cyan,
                    Color.Blue,
                    Color.Magenta,
                    Color.Red,
                ),
            ),
            thumbColor = Color(ColorUtils.HSLToColor(floatArrayOf(hue, 0.90f, 0.52f))),
            onFractionChange = { f ->
                hue = (f * 360f).coerceIn(0f, 359.9f)
                sat = max(sat, 0.72f)
                emitColor(hue, sat, light)
            },
        )

        // Tone / Brightness Slider
        val minTone = Color(ColorUtils.HSLToColor(floatArrayOf(hue, sat, 0.14f)))
        val midTone = Color(ColorUtils.HSLToColor(floatArrayOf(hue, sat, 0.44f)))
        val maxTone = Color(ColorUtils.HSLToColor(floatArrayOf(hue, sat, 0.72f)))
        ColorBarSlider(
            fraction = ((light - 0.14f) / (0.72f - 0.14f)).coerceIn(0f, 1f),
            brush = Brush.horizontalGradient(listOf(minTone, midTone, maxTone)),
            thumbColor = activeColor,
            onFractionChange = { f ->
                light = 0.14f + f * (0.72f - 0.14f)
                emitColor(hue, sat, light)
            },
        )
    }
}

@Composable
private fun ColorStopChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.40f) else Color.Transparent, CircleShape)
            .immersiveClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = Immersive.Caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.70f),
        )
    }
}

@Composable
private fun ColorBarSlider(
    fraction: Float,
    brush: Brush,
    thumbColor: Color,
    onFractionChange: (Float) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onFractionChange((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onFractionChange((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val barHeight = 16.dp
        val thumbSize = 22.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(CircleShape)
                .background(brush)
                .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        )
        val travel = (maxWidth - thumbSize).coerceAtLeast(0.dp)
        Box(
            modifier = Modifier
                .padding(start = travel * fraction.coerceIn(0f, 1f))
                .size(thumbSize)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(thumbColor)
                .border(2.5.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun ShareCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .immersiveClickable(onClick = onClick, pressedScale = 0.9f),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}
