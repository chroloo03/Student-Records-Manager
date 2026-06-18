package com.example.studentrecordsmanager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationUtils {
    private const val CHANNEL_ID = "teacher_alerts_channel"

    // Initializes the secure channel required by Android 8.0+
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Teacher Alerts"
            val descriptionText = "Notifications for attendance and student grades"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    // Trigger 1: Failing Student Alert
    fun showFailingAlert(context: Context, studentName: String, average: Double) {
        val formatAvg = "%.2f".format(average)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert) // Built-in Android warning icon
            .setContentTitle("Academic Alert: Action Required")
            .setContentText("$studentName has dropped to a failing average ($formatAvg).")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(studentName.hashCode(), builder.build())
    }

    // Trigger 2: Daily Attendance Reminder
    fun showAttendanceReminder(context: Context, className: String) {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle("Daily Reminder")
            .setContentText("Don't forget to take today's attendance for $className!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(className.hashCode(), builder.build())
    }
}