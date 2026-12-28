package com.shezik.drawanywhere

internal enum class CanvasInput { DIRECT, PASS_THROUGH, STYLUS }

// Keep touches flowing to system settings while the user enables the service.
internal fun canvasInput(penThrough: Boolean, visible: Boolean, passthrough: Boolean, connected: Boolean) =
    when {
        !visible || passthrough -> CanvasInput.PASS_THROUGH
        !penThrough -> CanvasInput.DIRECT
        connected -> CanvasInput.STYLUS
        else -> CanvasInput.PASS_THROUGH
    }
