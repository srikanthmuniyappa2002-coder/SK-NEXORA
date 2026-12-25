package com.sk.nexora;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;

public class Reminder extends BroadcastReceiver {
  static PendingIntent ticket(Context context, int i) {
    return PendingIntent.getBroadcast(
        context,
        i,
        new Intent(context, (Class<?>) Reminder.class).setAction("note").putExtra("id", i),
        201326592);
  }

  static void set(Context context, int i, long j) {
    AlarmManager alarmManager = (AlarmManager) context.getSystemService(AlarmManager.class);
    if (j > 0) {
      alarmManager.setAndAllowWhileIdle(0, j, ticket(context, i));
    } else {
      alarmManager.cancel(ticket(context, i));
    }
  }

  @Override
  public void onReceive(Context context, Intent intent) {
    JSONArray optJSONArray;
    Vault vault = new Vault(context);
    try {
      if ("android.intent.action.BOOT_COMPLETED".equals(intent.getAction())) {
        JSONArray optJSONArray2 = vault.state().optJSONArray("reminders");
        if (optJSONArray2 != null) {
          for (int i = 0; i < optJSONArray2.length(); i++) {
            JSONObject jSONObject = optJSONArray2.getJSONObject(i);
            if (jSONObject.getLong("at") > System.currentTimeMillis()) {
              set(context, jSONObject.getInt("id"), jSONObject.getLong("at"));
            }
          }
          return;
        }
        return;
      }
      int intExtra = intent.getIntExtra("id", 0);
      String str = "Open your reminder";
      if (!vault.pref.getBoolean("hide", true)
          && !vault.locked()
          && (optJSONArray = vault.state().optJSONArray("reminders")) != null) {
        for (int i2 = 0; i2 < optJSONArray.length(); i2++) {
          JSONObject jSONObject2 = optJSONArray.getJSONObject(i2);
          if (jSONObject2.getInt("id") == intExtra) {
            str = jSONObject2.getString("text");
          }
        }
      }
      NotificationManager notificationManager =
          (NotificationManager) context.getSystemService(NotificationManager.class);
      notificationManager.createNotificationChannel(new NotificationChannel("due", "Reminders", 3));
      notificationManager.notify(
          intExtra,
          new Notification.Builder(context, "due")
              .setSmallIcon(R.drawable.nexora)
              .setContentTitle("SK NEXORA")
              .setContentText(str)
              .setVisibility(0)
              .setContentIntent(Widget.launch(context, "reminders"))
              .setAutoCancel(true)
              .build());
    } catch (Exception unused) {
    }
  }
}
