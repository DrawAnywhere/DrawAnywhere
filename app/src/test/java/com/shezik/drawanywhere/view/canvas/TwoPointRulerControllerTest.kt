package com.shezik.drawanywhere.view.canvas

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TwoPointRulerControllerTest {
    @Test
    fun twoTouchesCommitLineAndReturnToIdle() {
        val ruler = TwoPointRulerController()
        ruler.toggleFromBubble()

        ruler.onTouchDown(Offset(10f, 20f))
        ruler.onTouchMove(Offset(30f, 60f))
        assertEquals(Offset(17f, 34f), ruler.state.value.previewPoint)
        ruler.onTouchUp(Offset(30f, 60f))
        assertEquals(RulerPhase.SETTING_P2, ruler.state.value.phase)
        assertEquals(Offset(17f, 34f), ruler.state.value.point1)

        ruler.onTouchDown(Offset(100f, 100f))
        ruler.onTouchMove(Offset(120f, 140f))
        assertTrue(ruler.state.value.lines.isEmpty())
        assertEquals(Offset(107f, 114f), ruler.state.value.previewPoint)

        ruler.onTouchUp(Offset(120f, 140f))
        assertEquals(RulerPhase.IDLE, ruler.state.value.phase)
        assertFalse(ruler.state.value.isDrawing)
        assertEquals(listOf(RulerLine(Offset(17f, 34f), Offset(107f, 114f))), ruler.state.value.lines)
    }

    @Test
    fun bubbleCancelsPendingLineWithoutSaving() {
        val ruler = TwoPointRulerController()
        ruler.toggleFromBubble()
        ruler.onTouchDown(Offset(5f, 8f))
        ruler.onTouchUp(Offset(5f, 8f))
        ruler.onTouchDown(Offset(20f, 30f))
        ruler.onTouchMove(Offset(40f, 50f))

        ruler.toggleFromBubble()

        assertEquals(RulerPhase.IDLE, ruler.state.value.phase)
        assertEquals(null, ruler.state.value.point1)
        assertEquals(null, ruler.state.value.previewPoint)
        assertTrue(ruler.state.value.lines.isEmpty())
    }

    @Test
    fun canceledTouchKeepsCurrentPhaseAndDoesNotCommit() {
        val ruler = TwoPointRulerController()
        ruler.toggleFromBubble()
        ruler.onTouchDown(Offset(0f, 0f))
        ruler.onTouchUp(Offset(0f, 0f))
        ruler.onTouchDown(Offset(10f, 10f))
        ruler.onTouchCancel()

        assertEquals(RulerPhase.SETTING_P2, ruler.state.value.phase)
        assertTrue(ruler.state.value.lines.isEmpty())
        assertEquals(null, ruler.state.value.reticleFinger)
    }

    @Test
    fun undoRemovesOnlyMostRecentConfirmedLine() {
        val ruler = TwoPointRulerController()
        repeat(2) { index ->
            ruler.toggleFromBubble()
            ruler.onTouchDown(Offset(index.toFloat(), 0f))
            ruler.onTouchUp(Offset(index.toFloat(), 0f))
            ruler.onTouchDown(Offset(index.toFloat(), 10f))
            ruler.onTouchUp(Offset(index.toFloat(), 10f))
        }

        ruler.undoLastLine()

        assertEquals(1, ruler.state.value.lines.size)
        assertEquals(RulerLine(Offset(0f, 0f), Offset(0f, 10f)), ruler.state.value.lines.single())
    }
}
