package com.focusforge

import com.focusforge.ui.home.Protection
import com.focusforge.ui.home.protectionState
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionTest {
    @Test fun permissionLossOverridesCachedConnection() {
        assertEquals(Protection.ACCESS, protectionState(false, true, true, 1))
        assertEquals(Protection.RECONNECT, protectionState(true, false, true, 1))
    }

    @Test fun recoveryOnlyReportsReadyAfterConfiguration() {
        assertEquals(Protection.OVERLAY, protectionState(true, true, false, 1))
        assertEquals(Protection.EMPTY, protectionState(true, true, true, 0))
        assertEquals(Protection.READY, protectionState(true, true, true, 1))
    }
}
