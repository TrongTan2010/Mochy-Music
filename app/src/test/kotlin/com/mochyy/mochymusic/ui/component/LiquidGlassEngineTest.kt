package com.mochyy.mochymusic.ui.component

import com.mochyy.mochymusic.modules.security.ShaderSecurityGuard
import com.mochyy.mochymusic.modules.skin.NativePearLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassEngineTest {

    @Test
    fun `optical shader passes security guard and transpiles cleanly for GLES fallback`() {
        val guardError = ShaderSecurityGuard.validate(LiquidGlassEngine.OpticalGlassAgsl)
        assertNull("Optical AGSL shader must pass ShaderSecurityGuard: $guardError", guardError)

        val transpiled = AgslTranspiler.transpile(LiquidGlassEngine.OpticalGlassAgsl)
        assertNotNull("Optical AGSL shader must transpile to GLSL ES 3.00", transpiled)
        val declared = transpiled!!.declaredUniforms
        listOf(
            "size", "margin", "radius", "density", "quality", "chrome",
            "kind", "pill", "pillShown", "pillLift", "press", "pull", "morph",
            "refraction", "frost", "dispersion", "tintBase", "rimStrength", "sheenStrength",
        ).forEach { uniform ->
            assertTrue("Expected uniform '$uniform' in transpiled shader", uniform in declared)
        }
        assertEquals(listOf("content"), transpiled.shaderInputs)
    }

    @Test
    fun `presets match exact curated optical profiles and detect custom tuning`() {
        assertEquals(
            LiquidGlassPreset.FROSTED,
            LiquidGlassPreset.matching(LiquidGlassPreset.FROSTED.refraction, LiquidGlassPreset.FROSTED.blur),
        )
        assertEquals(
            LiquidGlassPreset.BALANCED,
            LiquidGlassPreset.matching(LiquidGlassEngine.DefaultRefraction, LiquidGlassEngine.DefaultBlur),
        )
        assertEquals(
            LiquidGlassPreset.CRYSTAL,
            LiquidGlassPreset.matching(LiquidGlassPreset.CRYSTAL.refraction, LiquidGlassPreset.CRYSTAL.blur),
        )
        assertNull(LiquidGlassPreset.matching(0.50f, 0.50f))
    }

    @Test
    fun `optical parameters scale monotonically and clamp out-of-range inputs`() {
        val crystal = LiquidGlassEngine.computeOpticalParams(refraction = 1.5f, blur = -0.5f)
        val frosted = LiquidGlassEngine.computeOpticalParams(refraction = -0.5f, blur = 1.5f)

        assertTrue("Crystal blur should be crisp (< 3dp)", crystal.blurDp < 3f)
        assertTrue("Frosted blur should be deep (> 20dp)", frosted.blurDp > 20f)
        assertTrue(
            "Higher refraction must increase optical dispersion",
            crystal.uniforms.getValue("dispersion") > frosted.uniforms.getValue("dispersion"),
        )
        assertTrue(
            "Higher blur must deepen base glass absorption",
            frosted.uniforms.getValue("tintBase") > crystal.uniforms.getValue("tintBase"),
        )
        assertEquals(1f, crystal.uniforms.getValue("refraction"), 0.0001f)
        assertEquals(0f, crystal.uniforms.getValue("frost"), 0.0001f)
    }

    @Test
    fun `legacy liquidness migrates smoothly to blur range`() {
        val fromCrystal = NativePearLook.migrateLegacyBlur(1.0f)
        val fromFrosted = NativePearLook.migrateLegacyBlur(0.0f)
        assertTrue("High legacy liquidness maps to low blur", fromCrystal < 0.25f)
        assertTrue("Low legacy liquidness maps to high blur", fromFrosted > 0.80f)
    }
}
