package com.sk.nexora;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.RemoteViews;

public class Widget extends AppWidgetProvider {
  // Only our immutable pending intents may trigger voice capture or a widget action.
  private static synchronized String token(Context context) {
    android.content.SharedPreferences prefs = context.getSharedPreferences("widget", 0);
    String value = prefs.getString("id", null);
    if (value == null) {
      value = java.util.UUID.randomUUID().toString();
      prefs.edit().putString("id", value).apply();
    }
    return value;
  }

  static boolean isShortcut(Context context, Intent intent) {
    return token(context).equals(intent.getStringExtra("widgetToken"));
  }

  static PendingIntent launch(Context context, String str) {
    return PendingIntent.getActivity(
        context,
        str.hashCode(),
        new Intent(context, (Class<?>) Main.class)
            .setAction("nexora." + str)
            .putExtra("widgetToken", token(context)),
        201326592);
  }

  @Override
  public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] iArr) {
    for (int i : iArr) {
      onAppWidgetOptionsChanged(
          context, appWidgetManager, i, appWidgetManager.getAppWidgetOptions(i));
    }
  }

  @Override
  public void onAppWidgetOptionsChanged(
      Context context, AppWidgetManager appWidgetManager, int i, Bundle bundle) {
    RemoteViews remoteViews = new RemoteViews(context.getPackageName(), R.layout.widget);
    int i2 = bundle.getInt("appWidgetMinWidth");
    int i3 = bundle.getInt("appWidgetMinHeight");
    remoteViews.setViewVisibility(R.id.quick, i2 < 180 ? 8 : 0);
    remoteViews.setViewVisibility(R.id.more, (i3 < 145 || i2 < 180) ? 8 : 0);
    remoteViews.setViewVisibility(R.id.wordmark, i2 >= 180 ? 0 : 8);
    int[] iArr = {
      R.id.launch, R.id.create, R.id.voice, R.id.vision, R.id.news, R.id.history, R.id.modes
    };
    String[] strArr = {"ask", "new", "voice", "vision", "news", "history", "modes"};
    for (int i4 = 0; i4 < 7; i4++) {
      remoteViews.setOnClickPendingIntent(iArr[i4], launch(context, strArr[i4]));
    }
    appWidgetManager.updateAppWidget(i, remoteViews);
  }
}
