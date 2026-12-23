package tech.mmarca.openvitals.features.planner.reminders

/** What the planner screen may do with its reminder; the controller behind it needs a Context. */
interface FastingReminderSettings {

    /** Re-plans the alarm from the stored plan, or cancels it. */
    fun applyStoredConfig()
}
