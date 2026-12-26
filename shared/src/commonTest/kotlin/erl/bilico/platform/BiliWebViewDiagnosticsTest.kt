package erl.bilico.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BiliWebViewDiagnosticsTest {
    @Test
    fun logsAreAvailableOnlyDuringAToyDiagnosticsSession() {
        val controller = BiliWebViewController()

        controller.appendToyDiagnosticLog("ignored")
        assertTrue(controller.diagnosticLogs.isEmpty())

        controller.setToyDiagnosticsEnabled(true)
        controller.appendToyDiagnosticLog("page-start")
        assertEquals(listOf("page-start"), controller.diagnosticLogs)

        controller.setToyDiagnosticsEnabled(false)
        assertTrue(controller.diagnosticLogs.isEmpty())
    }

    @Test
    fun logBufferIsBoundedAndCanBeCleared() {
        val controller = BiliWebViewController()
        controller.setToyDiagnosticsEnabled(true)
        repeat(501) { controller.appendToyDiagnosticLog("event-$it") }

        assertEquals(500, controller.diagnosticLogs.size)
        assertEquals("event-1", controller.diagnosticLogs.first())
        assertEquals("event-500", controller.diagnosticLogs.last())

        controller.clearDiagnosticLogs()
        assertTrue(controller.diagnosticLogs.isEmpty())
    }
}
