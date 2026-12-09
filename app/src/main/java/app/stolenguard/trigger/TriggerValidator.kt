package app.stolenguard.trigger

/**
 * Pure command authorization logic. It performs no SMS reads, logging, persistence,
 * networking, or Android service work.
 */
class TriggerValidator(
    private val recoveryCodeMatches: (String) -> Boolean,
) {
    fun evaluate(sender: String?, body: String?): TriggerDecision {
        val normalizedSender = sender?.filter(Char::isDigit).orEmpty()
        val normalizedBody = body?.trim().orEmpty()

        if (normalizedSender.isEmpty() || normalizedBody.isEmpty()) {
            return TriggerDecision.Ignore
        }

        val command = COMMAND_WITH_CODE.matchEntire(normalizedBody) ?: return TriggerDecision.Ignore
        val keyword = command.groupValues[1].uppercase()
        val code = command.groupValues[2]
        if (!recoveryCodeMatches(code)) return TriggerDecision.Ignore
        return if (keyword == "STOLEN") TriggerDecision.ActivateStolen else TriggerDecision.ActivateMissing
    }

    private companion object {
        val COMMAND_WITH_CODE = Regex("^(STOLEN|MISSING)\\s+([0-9]{4})$", RegexOption.IGNORE_CASE)
    }
}
