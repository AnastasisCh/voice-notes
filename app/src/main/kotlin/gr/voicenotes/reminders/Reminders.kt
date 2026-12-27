package gr.voicenotes.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import gr.voicenotes.MainActivity
import gr.voicenotes.NotesApp
import gr.voicenotes.R
import gr.voicenotes.data.NotesDao
import gr.voicenotes.data.toNote
import gr.voicenotes.domain.Note
import gr.voicenotes.domain.label
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private const val CHANNEL = "reminders"
private const val EXTRA_NOTE = "note"

/** A quiet alarm in the system for every note with a time. The Clock app does not list these. */
class Reminders(private val context: Context, private val dao: NotesDao) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    init {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Υπενθυμίσεις", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun enabled(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun sync(note: Note) {
        val time = note.time
        val at = time?.let { note.date.atTime(it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        if (at == null || note.done || at <= System.currentTimeMillis()) return cancel(note.id)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(note.id))
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(note.id))
    }

    fun cancel(noteId: Long) {
        alarms.cancel(intent(noteId))
        NotificationManagerCompat.from(context).cancel(noteId.toInt())
    }

    /** The system forgets alarms when the phone restarts. */
    suspend fun syncAll() = dao.timed(LocalDate.now().toEpochDay()).forEach { sync(it.toNote()) }

    suspend fun show(noteId: Long) {
        val note = dao.note(noteId)?.toNote() ?: return
        if (note.done) return
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val open = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("voicenotes:day/${note.date.toEpochDay()}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setColor(0xFF2447D6.toInt())
            .setContentTitle(note.time?.label().orEmpty())
            .setContentText(note.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(note.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(context, noteId.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            .build()
        NotificationManagerCompat.from(context).notify(noteId.toInt(), notification)
    }

    private fun intent(noteId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        noteId.toInt(),
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_NOTE, noteId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

private fun BroadcastReceiver.work(context: Context, block: suspend (Reminders) -> Unit) {
    val app = context.applicationContext as NotesApp
    val pending = goAsync()
    app.scope.launch {
        try {
            block(app.reminders)
        } finally {
            pending.finish()
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_NOTE, 0)
        if (id != 0L) work(context) { it.show(id) }
    }
}

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { it.syncAll() }
}
