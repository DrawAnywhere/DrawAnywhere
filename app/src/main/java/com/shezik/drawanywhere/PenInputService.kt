package com.shezik.drawanywhere

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** All calls run on the main thread. Never subscribe to touchscreen events. */
class PenInputService : AccessibilityService() {
    companion object {
        private var instance: PenInputService? = null
        private val availability = MutableStateFlow(false)
        val connected = availability.asStateFlow()
        private var receiver: ((MotionEvent) -> Unit)? = null

        fun listen(handler: ((MotionEvent) -> Unit)?) {
            receiver = handler
            instance?.syncSources()
        }
    }

    override fun onServiceConnected() {
        instance = this
        syncSources()
        availability.value = Build.VERSION.SDK_INT >= 34
    }

    private fun syncSources() {
        if (Build.VERSION.SDK_INT < 34) return
        val info = serviceInfo ?: return
        val sources = if (receiver == null) 0 else InputDevice.SOURCE_STYLUS
        if (info.motionEventSources != sources) {
            info.motionEventSources = sources
            serviceInfo = info
        }
    }

    private fun disconnect() {
        if (instance === this) {
            instance = null
            availability.value = false
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    override fun onMotionEvent(event: MotionEvent) {
        if (event.pointerCount != 1) return
        when (event.getToolType(0)) {
            MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> receiver?.invoke(event)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
