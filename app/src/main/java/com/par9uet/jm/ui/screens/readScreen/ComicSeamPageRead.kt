package com.par9uet.jm.ui.screens.readScreen

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.ComicChapter
import com.par9uet.jm.ui.components.ComicPicImage
import com.par9uet.jm.ui.theme.LocalAppMotion
import com.par9uet.jm.ui.theme.motionEasing
import com.par9uet.jm.ui.viewModel.ComicReadViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.launch
import kotlin.math.max

private data class PendingSeamSwitch(
    val chapterId: Int,
    val pageIndex: Int,
)

/**
 * 有缝 / 无缝衔接的翻页阅读。
 *
 * Pager 始终只承载当前章节，首尾页继续越界拖动时滑入已预加载的相邻章节边界页：
 * 松手越过阈值才激活相邻章节（此时才写入阅读历史），拖回则回弹取消；有缝模式在
 * 衔接处绘制分割元素，无缝模式不展示。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicSeamPageRead(
    pagerState: PagerState,
    zoomState: ReaderZoomState,
    comicReadViewModel: ComicReadViewModel,
    readableChapters: List<ComicChapter>,
    showDividers: Boolean,
    tapOnly: Boolean = false,
    seekRequest: ReaderSeekRequest? = null,
    onUpdateSliderValue: (Float) -> Unit,
    onChapterSwitched: (chapterId: Int, pageIndex: Int) -> Unit,
) {
    val context = LocalContext.current
    val motion = LocalAppMotion.current
    val scope = rememberCoroutineScope()
    val comicPicState by comicReadViewModel.comicPicState.collectAsState()
    val seamChapters by comicReadViewModel.seamChaptersState.collectAsState()
    val list = comicPicState.data ?: emptyList()
    val activeChapterId = comicReadViewModel.activeChapterId.intValue
    val chapterIndex = remember(readableChapters, activeChapterId) {
        readableChapters.indexOfFirst { it.id == activeChapterId }
    }
    val previousChapter = remember(readableChapters, chapterIndex) {
        if (chapterIndex > 0) readableChapters.getOrNull(chapterIndex - 1) else null
    }
    val nextChapter = remember(readableChapters, chapterIndex) {
        if (chapterIndex >= 0) readableChapters.getOrNull(chapterIndex + 1) else null
    }
    val previousPages = previousChapter?.let { seamChapters[it.id] }
    val nextPages = nextChapter?.let { seamChapters[it.id] }

    var axisWidthPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var dragDirection by remember { mutableIntStateOf(0) }
    var previewChapterId by remember { mutableIntStateOf(-1) }
    var previewPageIndex by remember { mutableIntStateOf(-1) }
    var seamBusy by remember { mutableStateOf(false) }
    var pendingSwitch by remember { mutableStateOf<PendingSeamSwitch?>(null) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var clickTargetIndex by remember { mutableIntStateOf(-1) }

    val latestOnUpdateSliderValue = rememberUpdatedState(onUpdateSliderValue)
    val latestOnChapterSwitched = rememberUpdatedState(onChapterSwitched)
    val latestNextChapter = rememberUpdatedState(nextChapter)
    val latestPreviousChapter = rememberUpdatedState(previousChapter)
    val latestNextPages = rememberUpdatedState(nextPages)
    val latestPreviousPages = rememberUpdatedState(previousPages)
    val latestTapOnly = rememberUpdatedState(tapOnly)
    val latestReadableChapters = rememberUpdatedState(readableChapters)

    fun startSeamCommit(
        targetChapterId: Int,
        targetPageIndex: Int,
        direction: Int,
        fromDrag: Boolean,
    ) {
        if (targetChapterId <= 0 || targetPageIndex < 0) return
        if (seamBusy || pendingSwitch != null) return
        seamBusy = true
        val alreadyPreviewing = fromDrag &&
            previewChapterId == targetChapterId &&
            previewPageIndex == targetPageIndex &&
            dragDirection == direction
        if (!alreadyPreviewing) {
            previewChapterId = targetChapterId
            previewPageIndex = targetPageIndex
            dragDirection = direction
            dragOffsetPx = 0f
        }
        val width = axisWidthPx
        val duration = if (motion.enabled) motion.pageTurnMs else 0
        scope.launch {
            if (width > 0f && duration > 0) {
                animate(
                    initialValue = dragOffsetPx,
                    targetValue = width,
                    animationSpec = tween(durationMillis = duration, easing = motionEasing),
                ) { value, _ -> dragOffsetPx = value }
            } else if (width > 0f) {
                dragOffsetPx = width
            }
            comicReadViewModel.activateSeamChapter(targetChapterId, targetPageIndex, context)
            latestOnChapterSwitched.value(targetChapterId, targetPageIndex)
            pendingSwitch = PendingSeamSwitch(targetChapterId, targetPageIndex)
        }
    }

    fun cancelSeamSwipe() {
        if (pendingSwitch != null) return
        if (dragDirection == 0 && previewChapterId < 0) {
            seamBusy = false
            return
        }
        seamBusy = true
        val duration = if (motion.enabled) motion.pageTurnMs else 0
        scope.launch {
            if (dragOffsetPx > 0f && duration > 0) {
                animate(
                    initialValue = dragOffsetPx,
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = duration, easing = motionEasing),
                ) { value, _ -> dragOffsetPx = value }
            } else {
                dragOffsetPx = 0f
            }
            dragDirection = 0
            previewChapterId = -1
            previewPageIndex = -1
            seamBusy = false
        }
    }

    fun turnPage(delta: Int) {
        if (seamBusy || pendingSwitch != null) return
        if (list.isEmpty()) {
            comicReadViewModel.triggerToolBar()
            return
        }
        val current = pagerState.currentPage.coerceIn(0, list.lastIndex)
        val target = current + delta
        when {
            target in list.indices -> clickTargetIndex = target
            target < 0 -> {
                val prev = previousChapter ?: return
                val prevCount = seamChapters[prev.id]?.size ?: return
                if (prevCount > 0) {
                    startSeamCommit(prev.id, prevCount - 1, -1, fromDrag = false)
                }
            }
            else -> {
                val next = nextChapter ?: return
                val nextCount = seamChapters[next.id]?.size ?: return
                if (nextCount > 0) {
                    startSeamCommit(next.id, 0, 1, fromDrag = false)
                }
            }
        }
    }

    val tapAction = rememberUpdatedState<(Float) -> Unit> { fraction ->
        if (list.isEmpty()) {
            comicReadViewModel.triggerToolBar()
        } else {
            when {
                fraction < 1f / 3f -> turnPage(-1)
                fraction > 2f / 3f -> turnPage(1)
                else -> comicReadViewModel.triggerToolBar()
            }
        }
    }

    LaunchedEffect(readableChapters, activeChapterId) {
        val pageCount = list.size
        if (pageCount > 0) {
            comicReadViewModel.maybePreloadSeamNeighbors(
                activeChapterId,
                pagerState.currentPage.coerceIn(0, pageCount - 1),
                pageCount,
                context,
            )
        }
    }

    fun decodeBoundaryNeighbor(pageIndex: Int, pageCount: Int) {
        if (pageCount <= 0) return
        val chapters = latestReadableChapters.value
        val active = comicReadViewModel.activeChapterId.intValue
        val index = chapters.indexOfFirst { it.id == active }
        if (index < 0) return
        if (pageIndex >= pageCount - 1) {
            chapters.getOrNull(index + 1)?.let {
                comicReadViewModel.decodeSeamBoundary(it.id, useFirstPage = true, context = context)
            }
        }
        if (pageIndex <= 0) {
            chapters.getOrNull(index - 1)?.let {
                comicReadViewModel.decodeSeamBoundary(it.id, useFirstPage = false, context = context)
            }
        }
    }

    LaunchedEffect(seekRequest?.id) {
        val request = seekRequest ?: return@LaunchedEffect
        if (list.isEmpty()) return@LaunchedEffect
        if (request.chapterId != comicReadViewModel.activeChapterId.intValue) return@LaunchedEffect
        val target = request.pageIndex.coerceIn(0, list.lastIndex)
        if (target == pagerState.currentPage) {
            latestOnUpdateSliderValue.value(target.toFloat())
            return@LaunchedEffect
        }
        isProgrammaticScroll = true
        if (request.animate && motion.enabled) {
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = tween(durationMillis = motion.pageTurnMs, easing = motionEasing),
            )
        } else {
            pagerState.scrollToPage(target)
        }
        isProgrammaticScroll = false
        latestOnUpdateSliderValue.value(target.toFloat())
        comicReadViewModel.decodeIndex(target, context)
        comicReadViewModel.maybePreloadSeamNeighbors(
            comicReadViewModel.activeChapterId.intValue,
            target,
            list.size,
            context,
        )
        decodeBoundaryNeighbor(target, list.size)
    }

    LaunchedEffect(clickTargetIndex, motion.enabled, motion.pageTurnMs, list.size) {
        if (clickTargetIndex < 0) return@LaunchedEffect
        if (list.isEmpty()) {
            clickTargetIndex = -1
            return@LaunchedEffect
        }
        val target = clickTargetIndex.coerceIn(0, list.lastIndex)
        if (target == pagerState.currentPage) {
            clickTargetIndex = -1
            return@LaunchedEffect
        }
        isProgrammaticScroll = true
        if (motion.enabled) {
            pagerState.animateScrollToPage(
                page = target,
                animationSpec = tween(durationMillis = motion.pageTurnMs, easing = motionEasing),
            )
        } else {
            pagerState.scrollToPage(target)
        }
        isProgrammaticScroll = false
        latestOnUpdateSliderValue.value(target.toFloat())
        comicReadViewModel.decodeIndex(target, context)
        comicReadViewModel.maybePreloadSeamNeighbors(
            comicReadViewModel.activeChapterId.intValue,
            target,
            list.size,
            context,
        )
        decodeBoundaryNeighbor(target, list.size)
        clickTargetIndex = -1
    }

    LaunchedEffect(activeChapterId, list, pendingSwitch) {
        val pending = pendingSwitch ?: return@LaunchedEffect
        if (activeChapterId != pending.chapterId) return@LaunchedEffect
        if (list.isEmpty() || list.first().comicId != pending.chapterId) return@LaunchedEffect
        val target = pending.pageIndex.coerceIn(0, max(0, list.lastIndex))
        isProgrammaticScroll = true
        pagerState.scrollToPage(target)
        isProgrammaticScroll = false
        dragOffsetPx = 0f
        dragDirection = 0
        previewChapterId = -1
        previewPageIndex = -1
        seamBusy = false
        pendingSwitch = null
        latestOnUpdateSliderValue.value(target.toFloat())
        comicReadViewModel.decodeIndex(target, context)
        decodeBoundaryNeighbor(target, list.size)
    }

    LaunchedEffect(pagerState) {
        launch {
            snapshotFlow { pagerState.isScrollInProgress }
                .filter { it }
                .collect { comicReadViewModel.hideToolBar() }
        }
        launch {
            snapshotFlow { pagerState.currentPage }
                .filterNot { isProgrammaticScroll || seamBusy || pendingSwitch != null }
                .collect { newPage ->
                    val active = comicReadViewModel.activeChapterId.intValue
                    val pageCount = comicReadViewModel.size
                    if (pageCount <= 0) return@collect
                    val safePage = newPage.coerceIn(0, pageCount - 1)
                    latestOnUpdateSliderValue.value(safePage.toFloat())
                    comicReadViewModel.decodeIndex(safePage, context)
                    comicReadViewModel.maybePreloadSeamNeighbors(active, safePage, pageCount, context)
                    decodeBoundaryNeighbor(safePage, pageCount)
                }
        }
    }

    val readerModifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
            translationX = when {
                dragDirection > 0 -> -dragOffsetPx
                dragDirection < 0 -> dragOffsetPx
                else -> 0f
            }
        }
        .readerZoomable(zoomState)

    val clickModifier = Modifier.pointerInput(tapOnly) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitFirstDown(
                    requireUnconsumed = !tapOnly,
                    pass = PointerEventPass.Final,
                )
                val up = waitForUpOrCancellation(pass = PointerEventPass.Final)
                if (up != null && !up.isConsumed) {
                    val distance = (up.position - down.position).getDistance()
                    if (distance < 10.dp.toPx() && size.width > 0) {
                        tapAction.value(up.position.x / size.width)
                    }
                }
            }
        }
    }

    val boundarySwipeModifier = Modifier.pointerInput(pagerState, zoomState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val width = size.width.toFloat()
            if (width <= 0f || latestTapOnly.value || zoomState.isZoomed || seamBusy ||
                pendingSwitch != null || pagerState.isScrollInProgress
            ) {
                return@awaitEachGesture
            }
            val pageCount = comicReadViewModel.size
            if (pageCount <= 0) return@awaitEachGesture
            val currentPage = pagerState.currentPage
            val canForward = currentPage >= pageCount - 1 &&
                latestNextChapter.value != null && !latestNextPages.value.isNullOrEmpty()
            val canBackward = currentPage <= 0 &&
                latestPreviousChapter.value != null && !latestPreviousPages.value.isNullOrEmpty()
            if (!canForward && !canBackward) return@awaitEachGesture

            var direction = 0
            var handled = false
            var released = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) {
                        if (handled) {
                            handled = false
                            cancelSeamSwipe()
                        }
                        released = true
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (handled) {
                            change.consume()
                            released = true
                            if (ChapterSeamSwipeMath.shouldCommit(dragOffsetPx, width)) {
                                startSeamCommit(
                                    previewChapterId,
                                    previewPageIndex,
                                    dragDirection,
                                    fromDrag = true,
                                )
                            } else {
                                cancelSeamSwipe()
                            }
                        }
                        break
                    }
                    val delta = change.positionChange()
                    if (!handled) {
                        direction = when {
                            delta.x < 0f && canForward -> 1
                            delta.x > 0f && canBackward -> -1
                            else -> 0
                        }
                        if (direction == 0) break
                        val targetChapter = if (direction > 0) {
                            latestNextChapter.value
                        } else {
                            latestPreviousChapter.value
                        }
                        if (targetChapter == null) {
                            direction = 0
                            break
                        }
                        val targetPageIndex = if (direction > 0) {
                            0
                        } else {
                            latestPreviousPages.value?.lastIndex ?: 0
                        }
                        previewChapterId = targetChapter.id
                        previewPageIndex = targetPageIndex
                        dragDirection = direction
                        dragOffsetPx = 0f
                        comicReadViewModel.hideToolBar()
                        handled = true
                    }
                    if (handled) {
                        change.consume()
                        val forwardDelta = if (direction > 0) -delta.x else delta.x
                        if (forwardDelta != 0f) {
                            dragOffsetPx = (dragOffsetPx + forwardDelta).coerceIn(0f, width)
                        }
                    }
                }
            } finally {
                if (handled && !released) {
                    cancelSeamSwipe()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { axisWidthPx = it.width.toFloat() }
            .then(boundarySwipeModifier)
    ) {
        HorizontalPager(
            modifier = readerModifier.then(clickModifier),
            state = pagerState,
            userScrollEnabled = !tapOnly && !zoomState.isZoomed,
        ) { page ->
            val item = list.getOrNull(page) ?: return@HorizontalPager
            Box(modifier = Modifier.fillMaxSize()) {
                ComicPicImage(
                    comicPicImageState = item,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        val previewId = previewChapterId
        val previewIndex = previewPageIndex
        if (previewId >= 0 && previewIndex >= 0) {
            val previewState = seamChapters[previewId]?.getOrNull(previewIndex)
            if (previewState != null) {
                val previewOrdinal = readableChapters.indexOfFirst { it.id == previewId }
                val previewName = if (previewOrdinal >= 0) {
                    readableChapters[previewOrdinal].name.ifBlank {
                        "第 " + (previewOrdinal + 1) + " 章"
                    }
                } else {
                    ""
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = if (dragDirection >= 0) {
                                axisWidthPx - dragOffsetPx
                            } else {
                                dragOffsetPx - axisWidthPx
                            }
                        }
                ) {
                    ComicPicImage(
                        comicPicImageState = previewState,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    if (showDividers) {
                        ChapterSeamPreviewOverlay(
                            chapterName = previewName,
                            isNextChapter = dragDirection >= 0,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}
