package com.sk.app.finance.sync

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class VersionTest {
    private val request = Change(newId(),2,mapOf("token" to newId()))
    @Test fun createOnlyIfAbsent() {
        assertEquals("write",decide(request.copy(base=0),null))
        assertEquals("conflict",decide(request,null))
    }
    @Test fun staleEditsRequireResolution() {
        assertEquals("write",decide(request,mapOf("version" to 2L)))
        assertEquals("conflict",decide(request,mapOf("version" to 3L)))
        assertEquals("conflict",decide(request,mapOf("version" to 3L,"deleted" to true)))
    }
    @Test fun retryIsAnAcknowledgement() {
        assertEquals("ack",decide(request,request.value + ("version" to 3L)))
    }
    @Test fun stablePaymentIdentity() {
        val template = newId()
        val first = stableId("bill/$template/2026-12-01")
        val second = stableId("bill/$template/2026-12-01")
        assertEquals(UUID.fromString(first),UUID.fromString(second))
        assertEquals(stableId("expense/$first"),stableId("expense/$second"))
        assertNotEquals(first,stableId("bill/$template/2027-01-01"))
        assertNotEquals(first,stableId("bill/${newId()}/2026-12-01"))
    }
}
