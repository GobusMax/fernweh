package net.fernweh.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether the platform sees a network the app may use. Implemented per platform. */
interface NetworkMonitor {
    val available: StateFlow<Boolean>
}

/** For tests and platforms without a monitor: always assume a network. */
object AlwaysOnline : NetworkMonitor {
    override val available: StateFlow<Boolean> = MutableStateFlow(true)
}

/** Why the map cannot load what it needs, as the no-connection banner explains it. */
enum class ConnectionProblem {
    /** The user turned on "Work offline". */
    WORK_OFFLINE,

    /** No network is visible to the app: no connection, or the app's network access is off (as on GrapheneOS). */
    NO_NETWORK,

    /** A network is up, but requests fail: a firewall may block the app, or the server is down. */
    UNREACHABLE,
}

/** The likeliest cause, in this order of precedence; null when none applies. */
fun connectionProblem(workOffline: Boolean, networkVisible: Boolean, requestsFailing: Boolean): ConnectionProblem? = when {
    workOffline -> ConnectionProblem.WORK_OFFLINE
    !networkVisible -> ConnectionProblem.NO_NETWORK
    requestsFailing -> ConnectionProblem.UNREACHABLE
    else -> null
}
