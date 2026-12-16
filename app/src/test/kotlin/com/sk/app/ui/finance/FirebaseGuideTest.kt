package com.sk.app.ui.finance

import org.junit.Assert.assertEquals
import org.junit.Test

class FirebaseGuideTest {
    @Test fun opensConfiguredProject() {
        assertEquals("https://console.firebase.google.com/project/sk-shared-finance/overview",
            firebaseConsoleUrl("sk-shared-finance"))
        assertEquals("https://console.firebase.google.com/project/other-project/overview",
            firebaseConsoleUrl("other-project"))
    }

    @Test fun unconfiguredBuildOpensProjectPicker() {
        assertEquals("https://console.firebase.google.com/", firebaseConsoleUrl(""))
    }
}
