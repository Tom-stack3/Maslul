package com.maslul.app.live

import com.maslul.app.i18n.S

/** What to say aloud as the trip goes on ("read out alerts"): each of the trip's alerts, once. */
object Speech {
    /**
     * What to say on going from [before] to [now] (null: the first look), if anything: an alert when
     * one comes up.
     */
    fun say(before: GuideState?, now: GuideState): String? {
        if (now.alertKey != null && now.alertKey != before?.alertKey) return when (now.alert) {
            GuideAlert.BOARD_SOON -> S.sayBoardSoon(now.text)
            GuideAlert.GET_OFF_NEXT -> S.sayGetOffNext(now.text)
            GuideAlert.GET_OFF_NOW -> S.sayGetOffNow(now.text)
            GuideAlert.ARRIVED -> S.youveArrived
            null -> null
        }
        return null
    }
}
