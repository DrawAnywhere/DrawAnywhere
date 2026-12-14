/*
DrawAnywhere: An Android application that lets you draw on top of other apps.
Copyright (C) 2025-2026 shezik

This program is free software: you can redistribute it and/or modify it under the
terms of the GNU Affero General Public License as published by the Free Software
Foundation, either version 3 of the License, or any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY
WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.

You should have received a copy of the GNU Affero General Public License along
with this program. If not, see <https://www.gnu.org/licenses/>.
*/

package com.shezik.drawanywhere.view.canvas

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import com.shezik.drawanywhere.DrawController
import com.shezik.drawanywhere.DrawViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NativeDrawCanvasView(
    context: Context,
    private val drawController: DrawController,
    private val viewModel: DrawViewModel,
) : View(context) {

    companion object {
        private const val FRAME_INTERVAL_MS = 16L          // ~60fps
        private const val HUD_MARGIN_DP = 24f
        private const val HUD_BOTTOM_OFFSET_PX = 48f
        private const val HUD_PADDING_DP = 8f
        private const val HUD_TEXT_SIZE_SP = 18f
        private const val HUD_TEXT_COLOR = 0xCC_FFFFFF.toInt()
        private const val HUD_BG_COLOR = 0x80_000000.toInt()
    }

    // ── Touch input (delegated) ───────────────────────────────────

    private val touchHandler = CanvasTouchHandler(
        viewModel = viewModel,
        onInvalidate = { invalidate() },
        onTwoFingerDoubleTap = {
            if (viewModel.lockMode.value == LockMode.NONE) {
                viewModel.resetViewport(Offset(width / 2f, height / 2f))
            }
        },
        onTwoFingerTripleTap = {
            val lm = viewModel.lockMode.value
            when (lm) {
                LockMode.NONE -> viewModel.setViewport(CanvasViewport())
                LockMode.ZOOM -> viewModel.setViewport(CanvasViewport(zoom = viewModel.viewport.value.zoom))
                LockMode.ALL -> {}  // ignored
            }
        },
        onThreeFingerDoubleTap = { viewModel.toggleCanvasPassthrough() },
        onThreeFingerTripleTap = { viewModel.setCanvasVisibility(false) },
        fingerDrawingEnabled = { viewModel.uiState.value.fingerDrawingEnabled },
    )

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!viewModel.ruler.state.value.isDrawing) {
            return touchHandler.handleEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> viewModel.ruler.onTouchDown(Offset(event.x, event.y))
            MotionEvent.ACTION_MOVE -> viewModel.ruler.onTouchMove(Offset(event.x, event.y))
            MotionEvent.ACTION_UP -> viewModel.ruler.onTouchUp(Offset(event.x, event.y))
            MotionEvent.ACTION_CANCEL -> viewModel.ruler.onTouchCancel()
        }
        return true
    }

    // ── Hover (stylus/mouse size preview) ──────────────────────

    override fun onHoverEvent(event: MotionEvent): Boolean =
        touchHandler.handleEvent(event)

    override fun onGenericMotionEvent(event: MotionEvent): Boolean =
        touchHandler.handleEvent(event)

    // ── Rendering ─────────────────────────────────────────────────

    private val pathPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }

    private val hudPaint = Paint().apply {
        color = HUD_TEXT_COLOR
        textSize = HUD_TEXT_SIZE_SP * context.resources.displayMetrics.density
        isAntiAlias = true
    }

    private val hudBgPaint = Paint().apply {
        color = HUD_BG_COLOR
        isAntiAlias = true
    }

    private val hoverPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    private val hoverFillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val rulerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val rulerShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66000000
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val rulerNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }

    private val reticleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC101820.toInt()
        style = Paint.Style.FILL
    }

    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF63F2FF.toInt()
        style = Paint.Style.STROKE
    }

    private val reticleCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val vp = viewModel.viewport.value

        drawController.removeExpiredStrokes(System.currentTimeMillis())

        canvas.save()
        canvas.translate(-vp.panX * vp.zoom, -vp.panY * vp.zoom)
        canvas.scale(vp.zoom, vp.zoom)

        for (stroke in drawController.strokeList) {
            stroke.render(canvas, pathPaint)
        }
        canvas.restore()

        drawRuler(canvas)

        // ── Hover size preview (screen space, constant border) ────
        touchHandler.hoverState?.let { state ->
            val config = viewModel.uiState.value.currentPenConfig

            val alpha = if (state.isFading) {
                val elapsed = System.currentTimeMillis() - state.fadeStartTimeMs - state.delayMs
                (1f - elapsed / state.fadeMs.toFloat()).coerceIn(0f, 1f)
            } else 1f

            if (alpha > 0f) {
                val penColor = config.color
                val penAlpha = config.alpha
                val rgb = penColor.toArgb() and 0x00FFFFFF
                val colorAlpha = (penColor.toArgb() ushr 24) and 0xFF

                val outlineAlpha = (alpha * (colorAlpha / 255f) * penAlpha * 255).toInt().coerceIn(0, 255)
                val fillAlpha = (outlineAlpha / 2).coerceIn(0, 255)

                hoverFillPaint.alpha = fillAlpha
                hoverFillPaint.color = rgb or (fillAlpha shl 24)
                hoverPaint.alpha = outlineAlpha
                hoverPaint.color = rgb or (outlineAlpha shl 24)

                val screenR = (config.width * vp.zoom - hoverPaint.strokeWidth) / 2f
                if (screenR > 0f) {
                    canvas.drawCircle(state.point.x, state.point.y, screenR, hoverFillPaint)
                    canvas.drawCircle(state.point.x, state.point.y, screenR, hoverPaint)
                }
            }

            if (state.isFading && alpha > 0f) {
                postInvalidateDelayed(FRAME_INTERVAL_MS)
            }
        }

        // ── Zoom HUD ─────────────────────────────────────────────
        val zoomPct = (vp.zoom * 100).toInt()
        val label = if (zoomPct == 100) "" else "${zoomPct}%"
        val lockIcon = when (viewModel.lockMode.value) {
            LockMode.NONE -> ""
            LockMode.ZOOM -> " 🔒🔍"
            LockMode.ALL -> " 🔒"
        }
        if (label.isNotEmpty() || viewModel.lockMode.value != LockMode.NONE) {
            val text = "$label$lockIcon"
            val density = context.resources.displayMetrics.density
            val pad = HUD_PADDING_DP * density
            val x = HUD_MARGIN_DP * density
            val y = height - HUD_BOTTOM_OFFSET_PX
            val fm = hudPaint.fontMetrics
            val rect = android.graphics.RectF(
                x - pad,
                y + fm.ascent - pad,
                x + hudPaint.measureText(text) + pad,
                y + fm.descent + pad
            )
            canvas.drawRoundRect(rect, pad, pad, hudBgPaint)
            canvas.drawText(text, x, y, hudPaint)
        }

        // Keep refreshing while ephemeral strokes are fading
        if (drawController.strokeList.any { it.penType.isEphemeral }) {
            postInvalidateDelayed(FRAME_INTERVAL_MS)
        }
    }

    private fun drawRuler(canvas: Canvas) {
        val density = context.resources.displayMetrics.density
        val state = viewModel.ruler.state.value
        rulerLinePaint.color = 0xFF63F2FF.toInt()
        rulerLinePaint.strokeWidth = 1.5f * density
        rulerShadowPaint.strokeWidth = 3.5f * density

        state.lines.forEach { drawRulerLine(canvas, it.start, it.end, density) }

        val point1 = state.point1
        val preview = state.previewPoint
        if (state.phase == RulerPhase.SETTING_P1 && preview != null) {
            drawNode(canvas, preview, density)
        } else if (point1 != null) {
            if (preview != null) drawRulerLine(canvas, point1, preview, density)
            else drawNode(canvas, point1, density)
        }

        state.reticleFinger?.let { finger ->
            val centerX = finger.x
            val centerY = finger.y - 120f * density
            val radius = 22f * density
            canvas.drawCircle(centerX, centerY, radius, reticleFillPaint)
            reticlePaint.strokeWidth = 1.5f * density
            canvas.drawCircle(centerX, centerY, radius, reticlePaint)
            canvas.drawLine(centerX - radius * 0.72f, centerY, centerX + radius * 0.72f, centerY, reticlePaint)
            canvas.drawLine(centerX, centerY - radius * 0.72f, centerX, centerY + radius * 0.72f, reticlePaint)
            canvas.drawCircle(centerX, centerY, 2f * density, reticleCenterPaint)
        }
    }

    private fun drawRulerLine(canvas: Canvas, start: Offset, end: Offset, density: Float) {
        canvas.drawLine(start.x, start.y, end.x, end.y, rulerShadowPaint)
        canvas.drawLine(start.x, start.y, end.x, end.y, rulerLinePaint)
        drawNode(canvas, start, density)
        drawNode(canvas, end, density)

        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = kotlin.math.hypot(dx, dy)
        if (length > 0f) {
            val midX = (start.x + end.x) / 2f
            val midY = (start.y + end.y) / 2f
            val halfTick = 4f * density
            val perpendicularX = -dy / length * halfTick
            val perpendicularY = dx / length * halfTick
            canvas.drawLine(
                midX - perpendicularX,
                midY - perpendicularY,
                midX + perpendicularX,
                midY + perpendicularY,
                rulerLinePaint
            )
        }
    }

    private fun drawNode(canvas: Canvas, point: Offset, density: Float) {
        canvas.drawCircle(point.x, point.y, 3f * density, rulerNodePaint)
    }

    // ── Viewport observation (for HUD updates) ────────────────────

    private var viewportScope: CoroutineScope? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewportScope = CoroutineScope(Dispatchers.Main).apply {
            launch { viewModel.viewport.collect { invalidate() } }
            launch { viewModel.lockMode.collect { invalidate() } }
            launch { viewModel.ruler.state.collect { invalidate() } }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        viewportScope?.cancel()
        removeCallbacks(null)
    }

}
