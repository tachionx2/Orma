package com.tachionx.orma.sys

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tachionx.orma.MainActivity
import com.tachionx.orma.R
import com.tachionx.orma.data.Store
import com.tachionx.orma.ui.Fmt

/** Home screen widget: what is left today, and one tap to speak. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Store.init(c); ids.forEach { m.updateAppWidget(it, view(c)) } }
    companion object {
        fun refresh(c: Context) { val m = AppWidgetManager.getInstance(c) ?: return; val ids = m.getAppWidgetIds(ComponentName(c, Widget::class.java)); if (ids.isNotEmpty()) m.updateAppWidget(ids, view(c)) }
        private fun view(c: Context) = RemoteViews(c.packageName, R.layout.widget).apply {
            fun go(a: String, n: Int) = PendingIntent.getActivity(c, n, Intent(c, MainActivity::class.java).setAction(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            setTextViewText(R.id.w_money, Fmt.eur(Store.budget().leftToday / 100 * 100)); setTextViewText(R.id.w_food, Fmt.n(Alerts.kcalLeft()) + " kcal"); setTextViewText(R.id.w_steps, Fmt.n(Store.ledger().day(Store.today()).steps.toDouble()))
            setOnClickPendingIntent(R.id.w_root, go("open", 10)); setOnClickPendingIntent(R.id.w_mic, go("com.tachionx.orma.VOICE", 11))
        }
    }
}
