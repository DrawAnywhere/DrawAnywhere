package com.shezik.drawanywhere.view.canvas

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RulerPhase { IDLE, SETTING_P1, SETTING_P2 }

data class RulerLine(val start: Offset, val end: Offset)

data class TwoPointRulerState(
    val phase: RulerPhase = RulerPhase.IDLE,
    val point1: Offset? = null,
    val previewPoint: Offset? = null,
    val reticleFinger: Offset? = null,
    val lines: List<RulerLine> = emptyList()
) {
    val isDrawing: Boolean get() = phase != RulerPhase.IDLE
}

class TwoPointRulerController {
    companion object {
        const val FINE_MOVEMENT_SENSITIVITY = 0.35f
    }

    private val _state = MutableStateFlow(TwoPointRulerState())
    val state = _state.asStateFlow()

    private var gestureOrigin: Offset? = null

    fun toggleFromBubble() {
        if (_state.value.phase == RulerPhase.IDLE) {
            _state.value = _state.value.copy(
                phase = RulerPhase.SETTING_P1,
                point1 = null,
                previewPoint = null,
                reticleFinger = null
            )
        } else {
            cancel()
        }
        clearGesture()
    }

    fun onTouchDown(point: Offset) {
        if (!_state.value.isDrawing) return
        gestureOrigin = point
        _state.value = _state.value.copy(
            previewPoint = point,
            reticleFinger = point
        )
    }

    fun onTouchMove(point: Offset) {
        val origin = gestureOrigin ?: return
        val cursor = origin + (point - origin) * FINE_MOVEMENT_SENSITIVITY
        _state.value = _state.value.copy(
            previewPoint = cursor,
            reticleFinger = point
        )
    }

    fun onTouchUp(point: Offset) {
        val origin = gestureOrigin ?: return
        val cursor = origin + (point - origin) * FINE_MOVEMENT_SENSITIVITY
        val current = _state.value
        when (current.phase) {
            RulerPhase.IDLE -> Unit
            RulerPhase.SETTING_P1 -> {
                _state.value = current.copy(
                    phase = RulerPhase.SETTING_P2,
                    point1 = cursor,
                    previewPoint = null,
                    reticleFinger = null
                )
            }
            RulerPhase.SETTING_P2 -> {
                val start = current.point1 ?: return
                _state.value = current.copy(
                    phase = RulerPhase.IDLE,
                    point1 = null,
                    previewPoint = null,
                    reticleFinger = null,
                    lines = current.lines + RulerLine(start, cursor)
                )
            }
        }
        clearGesture()
    }

    fun onTouchCancel() {
        clearGesture()
        _state.value = _state.value.copy(
            previewPoint = null,
            reticleFinger = null
        )
    }

    fun undoLastLine() {
        val lines = _state.value.lines
        if (lines.isNotEmpty()) _state.value = _state.value.copy(lines = lines.dropLast(1))
    }

    private fun cancel() {
        _state.value = _state.value.copy(
            phase = RulerPhase.IDLE,
            point1 = null,
            previewPoint = null,
            reticleFinger = null
        )
    }

    private fun clearGesture() {
        gestureOrigin = null
    }
}
