package com.prabhu.kaalam

import android.content.Context
import com.prabhu.kaalam.data.DateMath
import com.prabhu.kaalam.data.Repo
import com.prabhu.kaalam.data.TamilCalendar
import com.prabhu.kaalam.security.Prefs
import com.prabhu.kaalam.widget.Widgets

/** One place that starts everything, used by the app, the activity, the background worker and the widgets. */
object Boot {
    fun init(ctx: Context) {
        Prefs.init(ctx)
        applyStarSettings()
        Repo.widgetRefresher = { c -> Widgets.refreshAll(c) }
        Repo.init(ctx)
    }

    fun applyStarSettings() {
        DateMath.starPlace = TamilCalendar.place(Prefs.placeName)
        DateMath.starSecondIfTwice = Prefs.starTwiceRule != "FIRST"
    }
}
