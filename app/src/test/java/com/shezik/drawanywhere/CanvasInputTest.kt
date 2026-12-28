package com.shezik.drawanywhere

import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasInputTest {
    @Test fun regularCanvasKeepsItsOwnInputEvenWithServiceConnected() {
        assertEquals(CanvasInput.DIRECT, canvasInput(false, true, false, true))
    }

    @Test fun waitingForPermissionDoesNotBlockSettings() {
        assertEquals(CanvasInput.PASS_THROUGH, canvasInput(true, true, false, false))
        assertEquals(CanvasInput.STYLUS, canvasInput(true, true, false, true))
    }

    @Test fun hidingOrEnablingFullPassthroughReleasesThePen() {
        assertEquals(CanvasInput.PASS_THROUGH, canvasInput(true, false, false, true))
        assertEquals(CanvasInput.PASS_THROUGH, canvasInput(true, true, true, true))
    }
}
