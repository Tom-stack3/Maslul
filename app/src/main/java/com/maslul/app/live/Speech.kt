package com.maslul.app.live

import com.maslul.app.i18n.S

/** What to say aloud as the trip goes on ("read out stops"): each new stop ahead, and each alert, once. */
object Speech {
    /**
     * What to say on going from [before] to [now] (null: the first look), if anything: an alert when
     * one comes up, else the next stop when it changes on a ride.
     */
    fun say(before: GuideState?, now: GuideState): String? {
        if (now.alertKey != null && now.alertKey != before?.alertKey) return when (now.alert) {
            GuideAlert.BOARD_SOON -> S.sayBoardSoon(now.text)
            GuideAlert.GET_OFF_NEXT -> S.sayGetOffNext(now.text)
            GuideAlert.GET_OFF_NOW -> S.sayGetOffNow(now.text)
            GuideAlert.ARRIVED -> S.youveArrived
            null -> null
        }
        val stop = now.nextStop ?: return null
        // A new ride, or a stop passed.
        if (before?.nextStop == stop && before.legIndex == now.legIndex) return null
        return S.sayNextStop(stop)
    }
}
