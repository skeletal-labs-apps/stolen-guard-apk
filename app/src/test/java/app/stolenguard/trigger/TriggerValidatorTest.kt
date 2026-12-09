package app.stolenguard.trigger

import org.junit.Assert.assertEquals
import org.junit.Test

class TriggerValidatorTest {
    private val validator = TriggerValidator { it == "2468" }

    @Test
    fun `plain stolen never activates`() {
        assertEquals(TriggerDecision.Ignore, validator.evaluate("+44 7700 900999", "STOLEN"))
    }

    @Test
    fun `any sender can activate with the correct code`() {
        assertEquals(
            TriggerDecision.ActivateStolen,
            validator.evaluate("+44 7700 900999", " stolen 2468 "),
        )
    }

    @Test
    fun `missing with correct code activates calm search`() {
        assertEquals(TriggerDecision.ActivateMissing, validator.evaluate("+44 7700 900999", "MISSING 2468"))
    }

    @Test
    fun `incorrect code is ignored`() {
        assertEquals(TriggerDecision.Ignore, validator.evaluate("+44 7700 900999", "STOLEN 1111"))
    }

    @Test
    fun `partial and malformed commands are ignored`() {
        listOf("PHONE STOLEN", "STOLEN2468", "STOLEN 246", "STOLEN 24680", "STOLEN 24A8", "MISSING", "MISSING2468")
            .forEach { body ->
                assertEquals(body, TriggerDecision.Ignore, validator.evaluate("+44 7700 900999", body))
            }
    }
}
