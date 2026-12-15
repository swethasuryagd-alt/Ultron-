package com.ultron.app

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

object Friends {
    var action: Notification.Action? = null
    var draft = ""
    var from = ""

    fun sendPending(ctx: Context): String {
        val a = action ?: return "No message is waiting, boss."
        val inputs = a.remoteInputs
        if (inputs.isNullOrEmpty()) return "That message can't be replied to from here."
        val bundle = Bundle().apply { putCharSequence(inputs[0].resultKey, draft) }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, bundle)
        return try {
            a.actionIntent.send(ctx, 0, intent)
            action = null
            "Reply sent to $from, boss."
        } catch (e: Exception) {
            "Couldn't send that: ${e.message}"
        }
    }
}

class NotifListener : NotificationListenerService() {
    private val messagingApps = setOf(
        "com.whatsapp", "com.instagram.android", "org.telegram.messenger",
        "com.google.android.apps.messaging", "com.facebook.orca"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (UltronService.mode != "friend") return
        if (sbn.packageName !in messagingApps) return
        val extras = sbn.notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE) ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        val action = sbn.notification.actions?.firstOrNull { it.remoteInputs?.isNotEmpty() == true } ?: return

        Thread {
            val draft = Brain.ask(
                this,
                "Write one short, friendly reply for the boss to send to $title who wrote: \"$text\". Output only the reply text, no quotes.",
                false
            )
            Friends.action = action
            Friends.draft = draft
            Friends.from = title
            if (Prefs.get(this, "friend_auto") == "yes") {
                val result = Friends.sendPending(this)
                UltronService.say(result)
            } else {
                UltronService.say("Message from $title: $text. Draft reply: $draft. Say send it to reply.")
            }
        }.start()
    }
}
