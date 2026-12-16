package com.vanshavali.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.theme.genderTint
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.layout.TreeLayout
import com.vanshavali.core.layout.TreeLayouter

enum class TreeMode { DESCENDANTS, ANCESTORS }

private val ZOOM_LEVELS = listOf(0.6f, 0.8f, 1f, 1.25f, 1.5f)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TreeScreen(
    vm: FamilyViewModel,
    personId: Long,
    initialMode: TreeMode,
    onBack: () -> Unit,
    onOpenPerson: (Long) -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var fromEldest by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (mode == TreeMode.DESCENDANTS) R.string.family_tree else R.string.ancestors)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    val i = ZOOM_LEVELS.indexOf(zoom).coerceAtLeast(0)
                    TextButton(onClick = { zoom = ZOOM_LEVELS[(i - 1).coerceAtLeast(0)] }, enabled = i > 0) { Text("−", fontSize = 22.sp) }
                    TextButton(onClick = { zoom = ZOOM_LEVELS[(i + 1).coerceAtMost(ZOOM_LEVELS.lastIndex)] }, enabled = i < ZOOM_LEVELS.lastIndex) { Text("+", fontSize = 22.sp) }
                },
            )
        },
    ) { padding ->
        val g = graph
        if (g == null || g[personId] == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
        } else {
            val eldest = g.patrilinealRoot(personId)
            val rootId = if (mode == TreeMode.DESCENDANTS && fromEldest) eldest?.id ?: personId else personId
            val layout = remember(g, rootId, mode) {
                if (mode == TreeMode.DESCENDANTS) TreeLayouter.descendants(g, rootId) else TreeLayouter.ancestors(g, rootId)
            }
            Column(Modifier.padding(padding)) {
                FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mode == TreeMode.DESCENDANTS, { mode = TreeMode.DESCENDANTS }, { Text(stringResource(R.string.descendants)) })
                    FilterChip(mode == TreeMode.ANCESTORS, { mode = TreeMode.ANCESTORS }, { Text(stringResource(R.string.ancestors)) })
                    if (mode == TreeMode.DESCENDANTS && eldest != null && eldest.id != personId) {
                        FilterChip(fromEldest, { fromEldest = !fromEldest }, { Text(stringResource(R.string.from_eldest, eldest.givenName)) })
                    }
                }
                Text(
                    stringResource(R.string.tree_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                TreeCanvas(g, layout, upward = mode == TreeMode.ANCESTORS, highlightId = personId, zoom = zoom, onOpenPerson = onOpenPerson)
            }
        }
    }
}

@Composable
private fun TreeCanvas(
    graph: FamilyGraph,
    layout: TreeLayout,
    upward: Boolean,
    highlightId: Long,
    zoom: Float,
    onOpenPerson: (Long) -> Unit,
) {
    val boxW: Dp = 116.dp * zoom
    val boxH: Dp = 60.dp * zoom
    val rowH: Dp = 100.dp * zoom
    val inset: Dp = 4.dp * zoom
    val margin: Dp = 16.dp
    val rows = layout.depthCount
    val totalW = boxW * layout.width.toFloat() + margin * 2
    val totalH = rowH * (rows - 1).coerceAtLeast(0).toFloat() + boxH + margin * 2

    fun rowOf(depth: Int) = if (upward) rows - 1 - depth else depth
    fun top(depth: Int): Dp = margin + rowH * rowOf(depth).toFloat()

    val lineColor = MaterialTheme.colorScheme.outline
    val highlight = MaterialTheme.colorScheme.primary
    val dark = isSystemInDarkTheme()
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportW = maxWidth
        val viewportH = maxHeight
        // Bring the highlighted person into view when the tree changes.
        LaunchedEffect(layout, zoom) {
            val node = layout.nodes.firstOrNull { it.personId == highlightId || highlightId in it.partnerIds } ?: return@LaunchedEffect
            withFrameNanos { }
            with(density) {
                val cx = (margin + boxW * (node.x.toFloat() + 0.5f)) - viewportW / 2
                val cy = (top(node.depth) + boxH / 2) - viewportH / 2
                hScroll.scrollTo(cx.roundToPx().coerceAtLeast(0))
                vScroll.scrollTo(cy.roundToPx().coerceAtLeast(0))
            }
        }

        Box(Modifier.fillMaxSize().horizontalScroll(hScroll).verticalScroll(vScroll)) {
            Box(Modifier.size(totalW, totalH)) {
                Canvas(Modifier.matchParentSize()) {
                    val bw = boxW.toPx()
                    val bh = boxH.toPx()
                    val m = margin.toPx()
                    val stroke = Stroke(width = 1.5.dp.toPx())
                    for (edge in layout.edges) {
                        val parent = layout.node(edge.from) ?: continue
                        val child = layout.node(edge.to) ?: continue
                        // Lines leave a couple from between them and reach the child's own box.
                        val px = m + parent.anchorX.toFloat() * bw
                        val cx = m + (child.x.toFloat() + 0.5f) * bw
                        val pTop = top(parent.depth).toPx()
                        val cTop = top(child.depth).toPx()
                        val (upperX, upperBottom, lowerX, lowerTop) =
                            if (pTop < cTop) listOf(px, pTop + bh, cx, cTop) else listOf(cx, cTop + bh, px, pTop)
                        val midY = (upperBottom + lowerTop) / 2
                        val path = Path().apply {
                            moveTo(upperX, upperBottom)
                            lineTo(upperX, midY)
                            lineTo(lowerX, midY)
                            lineTo(lowerX, lowerTop)
                        }
                        drawPath(path, lineColor, style = stroke)
                    }
                    // Marriage connectors between a person and the spouses shown beside them.
                    for (node in layout.nodes) {
                        for (i in 1..node.partnerIds.size) {
                            val x = m + (node.x.toFloat() + i) * bw
                            val y = top(node.depth).toPx() + bh / 2
                            val half = inset.toPx() + 2.dp.toPx()
                            drawLine(lineColor, Offset(x - half, y - 3f), Offset(x + half, y - 3f), strokeWidth = 2f)
                            drawLine(lineColor, Offset(x - half, y + 3f), Offset(x + half, y + 3f), strokeWidth = 2f)
                        }
                    }
                }
                for (node in layout.nodes) {
                    (listOf(node.personId) + node.partnerIds).forEachIndexed { i, id ->
                        val person = graph[id] ?: return@forEachIndexed
                        val shape = RoundedCornerShape(10.dp * zoom)
                        Column(
                            modifier = Modifier
                                .offset(x = margin + boxW * (node.x.toFloat() + i) + inset, y = top(node.depth))
                                .size(boxW - inset * 2, boxH)
                                .clip(shape)
                                .background(genderTint(person.gender, dark))
                                .then(if (id == highlightId) Modifier.border(2.dp, highlight, shape) else Modifier)
                                .clickable { onOpenPerson(id) }
                                .padding(horizontal = 6.dp * zoom, vertical = 4.dp * zoom),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                person.displayName,
                                fontSize = (12 * zoom).sp, lineHeight = (14 * zoom).sp,
                                fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            )
                            if (person.lifeSpan.isNotEmpty()) {
                                Text(person.lifeSpan, fontSize = (10 * zoom).sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
