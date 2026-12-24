package com.tachionx.orma.sys

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tachionx.orma.MainActivity
import com.tachionx.orma.R
import com.tachionx.orma.core.Body
import com.tachionx.orma.core.Entry
import com.tachionx.orma.core.N
import com.tachionx.orma.data.Store
import com.tachionx.orma.ui.Fmt
import com.tachionx.orma.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Every alert is off until the user turns it on, and each one speaks at most once per day (sitting: once per interval). */
object Alerts {
    fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    private fun open(c: Context): PendingIntent = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    fun channels(c: Context) {
        nm(c).createNotificationChannel(NotificationChannel("alerts", tr("Avvisi", "Alerts"), NotificationManager.IMPORTANCE_DEFAULT))
        nm(c).createNotificationChannel(NotificationChannel("remind", tr("Promemoria e medicine", "Reminders and medicines"), NotificationManager.IMPORTANCE_HIGH))
        nm(c).createNotificationChannel(NotificationChannel("session", tr("Sessione in corso", "Session in progress"), NotificationManager.IMPORTANCE_LOW))
    }
    private fun send(c: Context, id: Int, title: String, text: String) {
        if (!allowed(c)) return
        nm(c).notify(id, NotificationCompat.Builder(c, "alerts").setSmallIcon(R.drawable.ic_mark).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open(c)).setAutoCancel(true).build())
    }
    /** A reminder or a medicine: these are asked for one by one, so they ring louder than the quiet alerts. */
    fun remind(c: Context, id: Int, title: String, text: String) {
        if (!allowed(c)) return
        nm(c).notify(id, NotificationCompat.Builder(c, "remind").setSmallIcon(R.drawable.ic_mark).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(open(c)).setAutoCancel(true).build())
    }
    fun forget(c: Context, id: Int) = nm(c).cancel(id)
    private fun once(k: String): Boolean { val p = Store.sensor; val d = Store.today().toEpochDay(); if (p.getLong("a_$k", -1) == d) return false; p.edit().putLong("a_$k", d).apply(); return true }

    /** Called after something is logged. */
    fun check(c: Context, kinds: Set<String>) {
        val s = Store.s
        if (s.nMoney && Entry.MONEY in kinds) { val b = Store.budget(); if (b.budget > 0 && b.leftToday < 0 && once("money")) send(c, 1, tr("Limite di oggi superato", "Today's limit passed"), tr("Sei oltre di ${Fmt.eur(-b.leftToday)}. Nel mese restano ${Fmt.eur(b.leftMonth)}.", "You are ${Fmt.eur(-b.leftToday)} over. ${Fmt.eur(b.leftMonth)} left this month.")) }
        if (s.nFood && Entry.FOOD in kinds) { val l = kcalLeft(); if (l < 0 && once("food")) send(c, 2, tr("Calorie di oggi superate", "Today's calories passed"), tr("Sei oltre di ${Fmt.n(-l)} kcal.", "You are ${Fmt.n(-l)} kcal over.")) }
    }
    fun kcalLeft(): Double { val d = Store.ledger().day(Store.today()); return Body.goal(Store.s.me).kcal + (if (Store.s.addBurned) d.burn(Store.s.me) else 0.0) - (d.food?.get(N.i("kcal")) ?: 0.0) }

    fun sitting(c: Context, recent: Int?) {
        val s = Store.s; val h = LocalTime.now().hour; if (!s.nSit || recent == null || recent > 60 || h !in 9..20) return
        if (Store.ledger().day(Store.today()).steps < 100) return
        val p = Store.sensor; val now = System.currentTimeMillis(); if (now - p.getLong("sit", 0) < s.sitMin * 60000L) return
        p.edit().putLong("sit", now).apply(); send(c, 3, tr("Due passi?", "A short walk?"), tr("Sei fermo da circa ${s.sitMin} minuti.", "You have been still for about ${s.sitMin} minutes."))
    }
    fun evening(c: Context) {
        if (!Store.s.nEvening || LocalTime.now().hour < 21 || !once("evening")) return
        val d = Store.ledger().day(Store.today()); val kc = d.food?.get(N.i("kcal")) ?: 0.0
        send(c, 4, tr("La tua giornata", "Your day"), tr("Spesi ${Fmt.eur(d.expense)}, mangiate ${Fmt.n(kc)} kcal, ${Fmt.n(d.steps.toDouble())} passi.", "Spent ${Fmt.eur(d.expense)}, ate ${Fmt.n(kc)} kcal, ${Fmt.n(d.steps.toDouble())} steps."))
    }

    fun session(c: Context, name: String?, start: Long) {
        if (name == null) { nm(c).cancel(9); return }; if (!allowed(c)) return
        nm(c).notify(9, NotificationCompat.Builder(c, "session").setSmallIcon(R.drawable.ic_mark).setContentTitle(name).setContentText(tr("Tocca per fermare", "Tap to stop")).setUsesChronometer(true).setWhen(start).setShowWhen(true).setOngoing(true).setCategory(Notification.CATEGORY_WORKOUT).setContentIntent(open(c)).build())
    }

    /** While activities run, one silent notification shows them; without the permission they simply run anyway. */
    fun timers(c: Context) {
        val r = Store.running; if (r.isEmpty()) { nm(c).cancel(8); return }; if (!allowed(c)) return
        nm(c).notify(8, NotificationCompat.Builder(c, "session").setSmallIcon(R.drawable.ic_mark).setContentTitle(r.sortedBy { it.t }.joinToString(", ") { Store.task(it.cat)?.name ?: "" }).setContentText(tr("Tempo in corso", "Timing")).setUsesChronometer(true).setWhen(r.minOf { it.t }).setShowWhen(true).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(c, 8, Intent(c, MainActivity::class.java).setAction("com.tachionx.orma.TIME").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
    }

    fun schedule(c: Context) {
        val s = Store.s; val w = WorkManager.getInstance(c)
        if (s.trackSteps || s.nSit || s.nEvening || Store.x.busy) w.enqueueUniquePeriodicWork("orma", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Tick>(15, TimeUnit.MINUTES).build()) else w.cancelUniqueWork("orma")
    }
}

class Tick(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        withContext(Dispatchers.Main) { Store.init(applicationContext) }
        val recent = Steps.sync(applicationContext, Store.s.sitMin)
        withContext(Dispatchers.Main) { Store.newDay(); Store.book(); Due.check(applicationContext); Alerts.sitting(applicationContext, recent); Alerts.evening(applicationContext); Widget.refresh(applicationContext) }
        return Result.success()
    }
}
