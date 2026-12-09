package app.stolenguard.trigger

sealed interface TriggerDecision {
    data object ActivateStolen : TriggerDecision
    data object ActivateMissing : TriggerDecision
    data object Ignore : TriggerDecision
}
