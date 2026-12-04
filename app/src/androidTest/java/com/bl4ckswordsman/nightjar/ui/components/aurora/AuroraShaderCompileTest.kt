package com.bl4ckswordsman.nightjar.ui.components.aurora

import android.graphics.RuntimeShader
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuroraShaderCompileTest {

    @Test
    fun auroraFullAgslCompiles() {
        val shader = RuntimeShader(buildAuroraAgsl(octaves = 3, layers = 3))
        assertNotNull(shader)
    }

    @Test
    fun auroraReducedAgslCompiles() {
        val shader = RuntimeShader(buildAuroraAgsl(octaves = 2, layers = 2))
        assertNotNull(shader)
    }
}
