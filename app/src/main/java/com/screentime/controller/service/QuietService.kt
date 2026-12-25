package com.screentime.controller.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.screentime.controller.app
import com.screentime.controller.data.Rule
import com.screentime.controller.data.limitedTargets
import com.screentime.controller.data.today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * During focus, holds back notifications from limited apps. Android itself shows them again at the time the timer was
 * set to end, even if focus is ended early. Only the app a notification came from is looked at, never its text.
 */
class QuietService : NotificationListenerService() {
    private var scope: CoroutineScope? = null
    private var stopWatching: (() -> Unit)? = null
    private var rules = emptyList<Rule>()

    override fun onListenerConnected() {
        disconnect()
        stopWatching = app.prefs.watch(::holdAll)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
            it.launch {
                app.dao.rules().collect { list ->
                    rules = list
                    holdAll()
                }
            }
        }
    }

    override fun onListenerDisconnected() = disconnect()

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        stopWatching?.invoke()
        stopWatching = null
        scope?.cancel()
        scope = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = hold(sbn)

    private fun focusLeft(): Long = if (app.prefs.quietFocus) app.prefs.focusUntil - System.currentTimeMillis() else 0

    private fun holdAll() {
        if (focusLeft() > 0) activeNotifications?.forEach(::hold)
    }

    private fun hold(sbn: StatusBarNotification) {
        val left = focusLeft()
        if (left > 0 && canWait(sbn, limitedTargets(rules, today()))) snoozeNotification(sbn.key, left)
    }
}

/** Whether [sbn] is from a limited app and can wait. Calls, alarms and anything still running, such as music, cannot. */
internal fun canWait(sbn: StatusBarNotification, limited: Set<String>) = sbn.packageName in limited && sbn.isClearable &&
    sbn.notification.category != Notification.CATEGORY_CALL && sbn.notification.category != Notification.CATEGORY_ALARM
