package app.tab.aid.notify

import kotlinx.coroutines.flow.MutableStateFlow

/** Where a tapped notification asked to go, held until the signed-in shell can go there. */
object PendingNavigation {
    const val EXTRA_OPEN_ACTIVITY = "app.tab.aid.OPEN_ACTIVITY"

    val activity = MutableStateFlow(false)
}
