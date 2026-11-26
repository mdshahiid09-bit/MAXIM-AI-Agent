package com.maxim.jarvis.core.agent.persona

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmotionEngineTest {

    private val engine = EmotionEngine()

    @Test
    fun `analyzeContext detects positive and negative emotions with vocal cues`() {
        val excited = engine.analyzeContext("Whoa! We won! Let's celebrate!")
        assertEquals(ExpressiveEmotion.Celebration, excited.emotion)
        assertEquals(VocalEnergyLevel.EXTREME, excited.energyLevel)
        assertNotNull(excited.vocalCue)

        val confused = engine.analyzeContext("I am confused, what do you mean?")
        assertEquals(ExpressiveEmotion.Confusion, confused.emotion)
        assertEquals("Umm...", confused.vocalCue)
    }

    @Test
    fun `all expressive emotions produce bounded voice modifiers`() {
        ExpressiveEmotion.entries.forEach { emotion ->
            val state = ExpressiveEmotionState(
                emotion = emotion,
                energyLevel = VocalEnergyLevel.NORMAL,
                intensity = 0.7f,
                vocalCue = emotion.vocalCue,
            )
            val modifiers = engine.getVoiceModifiers(state)
            assertTrue(modifiers.pitchMultiplier in 0.6f..1.6f)
            assertTrue(modifiers.speedMultiplier in 0.65f..1.6f)
            assertTrue(modifiers.volumeScale in 0.6f..1.0f)
        }
    }
}
