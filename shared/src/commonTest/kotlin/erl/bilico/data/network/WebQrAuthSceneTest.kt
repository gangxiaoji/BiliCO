package erl.bilico.data.network

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WebQrAuthSceneTest {
    @Test
    fun mapsAuthorizationTargetEnvironmentLocationAndPhoneVerification() {
        val scene = WebQrAuthScenePayload(
            app = WebQrAuthTargetPayload(title = "Browser login", description = "Authorize a browser"),
            transientFlag = JsonPrimitive(true),
            requiresEnvironmentFlag = JsonPrimitive(true),
            environments = listOf(
                WebQrAuthEnvironmentPayload(key = "browser_web", description = "网页浏览器"),
            ),
            locationDiffersFlag = JsonPrimitive(true),
            location = "上海",
            requiresPhoneVerificationFlag = JsonPrimitive(true),
        ).toScene()

        assertEquals("Browser login", scene.targetTitle)
        assertEquals("Authorize a browser", scene.targetDescription)
        assertTrue(scene.allowTransient)
        assertTrue(scene.requiresEnvironment)
        assertEquals("browser_web", scene.environments.single().key)
        assertTrue(scene.locationDiffers)
        assertEquals("上海", scene.location)
        assertTrue(scene.requiresPhoneVerification)
    }

    @Test
    fun malformedSecurityFlagsFailClosed() {
        val scene = WebQrAuthScenePayload(
            transientFlag = JsonPrimitive("not-a-boolean"),
            locationDiffersFlag = JsonPrimitive("not-a-boolean"),
            requiresPhoneVerificationFlag = JsonPrimitive("not-a-boolean"),
        ).toScene()

        assertEquals(false, scene.allowTransient)
        assertTrue(scene.locationDiffers)
        assertTrue(scene.requiresPhoneVerification)
    }

    @Test
    fun malformedEnvironmentRequirementCannotSilentlyProceedWithoutChoice() {
        assertFailsWith<WebQrAuthException> {
            WebQrAuthScenePayload(
                requiresEnvironmentFlag = JsonPrimitive("unknown"),
                environments = emptyList(),
            ).toScene()
        }
    }

    @Test
    fun environmentKeyAndDisplayTextAreConstrained() {
        val scene = WebQrAuthScenePayload(
            app = WebQrAuthTargetPayload(title = "  Browser\nlogin  ", description = "Use\tthis"),
            environments = listOf(
                WebQrAuthEnvironmentPayload(key = "bad key", description = "invalid"),
                WebQrAuthEnvironmentPayload(key = "browser_web", description = "网页\n浏览器"),
            ),
        ).toScene()

        assertEquals("Browser login", scene.targetTitle)
        assertEquals("Use this", scene.targetDescription)
        assertEquals(listOf("browser_web"), scene.environments.map { it.key })
        assertEquals("网页 浏览器", scene.environments.single().description)
    }
}
