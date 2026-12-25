package com.focusforge.ui.home

internal enum class Protection(val title: String, val detail: String) {
    ACCESS("Set up blocking", "Enable Accessibility to detect distractions. The timer works on its own."),
    RECONNECT("Service disconnected", "Open Accessibility and reconnect FocusForge to resume blocking."),
    OVERLAY("Allow the blocker", "Allow display over other apps to show the pause screen."),
    EMPTY("Choose distractions", "Access is ready. Add an app, feature or website rule."),
    READY("Blocker connected", "Enabled rules follow their own schedules.")
}

internal fun protectionState(access: Boolean, connected: Boolean, overlay: Boolean, rules: Int) = when {
    !access -> Protection.ACCESS
    !connected -> Protection.RECONNECT
    !overlay -> Protection.OVERLAY
    rules == 0 -> Protection.EMPTY
    else -> Protection.READY
}
