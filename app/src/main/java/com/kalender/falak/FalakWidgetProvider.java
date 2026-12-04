package com.kalender.falak;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

public class FalakWidgetProvider extends AppWidgetProvider {

    public static final String PREFS_NAME = "kalender_falak_widget_prefs";
    public static final String KEY_PAYLOAD = "widget_json_payload";
    public static final String ACTION_REFRESH = "com.kalender.falak.ACTION_REFRESH_WIDGET";
    public static final String EXTRA_OPEN_TAB = "open_tab";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
        ensureBackgroundSchedules(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        updateAppWidget(context, appWidgetManager, appWidgetId);
        ensureBackgroundSchedules(context);
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        updateAllWidgets(context);
        ensureBackgroundSchedules(context);
    }

    @Override
    public void onDisabled(Context context) {
        super.onDisabled(context);
        cancelRefresh(context);
        FalakWidgetJobService.cancelWatchdog(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_REFRESH.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_USER_PRESENT.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || Intent.ACTION_DATE_CHANGED.equals(action)) {
            updateAllWidgets(context);
            ensureBackgroundSchedules(context);
            PrayerAlarmScheduler.scheduleNextAlarm(context);
        }
    }

    public static void ensureBackgroundSchedules(Context context) {
        FalakWidgetJobService.scheduleWatchdog(context);
    }

    public static void updateAllWidgets(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        ComponentName cn = new ComponentName(context, FalakWidgetProvider.class);
        int[] ids = mgr.getAppWidgetIds(cn);
        if (ids != null && ids.length > 0) {
            for (int id : ids) {
                updateAppWidget(context, mgr, id);
            }
        }
    }

    private static void scheduleExactRefreshAt(Context context, long triggerAtEpochMs) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(context, FalakWidgetProvider.class);
            i.setAction(ACTION_REFRESH);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, 1001, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            long minFuture = System.currentTimeMillis() + 5000L;
            long target = Math.max(minFuture, triggerAtEpochMs);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, target, pi);
            }
        } catch (Exception ignored) {
        }
    }

    private static void cancelRefresh(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(context, FalakWidgetProvider.class);
            i.setAction(ACTION_REFRESH);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, 1001, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
        } catch (Exception ignored) {
        }
    }

    private static JSONObject findDayInArray(JSONArray daysArr, String iso) {
        if (daysArr == null || iso == null) return null;
        for (int i = 0; i < daysArr.length(); i++) {
            JSONObject obj = daysArr.optJSONObject(i);
            if (obj != null && iso.equals(obj.optString("dateIso", ""))) {
                return obj;
            }
        }
        return null;
    }

    static void updateAppWidget(Context context, AppWidgetManager mgr, int appWidgetId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PAYLOAD, null);

        String location = "Sarang, Rembang";
        double latDeg = -(6.0 + 44.0 / 60.0);
        double lonDeg = 111.0 + 40.0 / 60.0;
        int tz = 7;
        String zonaStr = "WIB";
        boolean isWis = false;
        double korTotalHours = 0.0;
        int hijriCorr = 0;

        double hSubuh = -19.0;
        double hMaghrib = -(1.0 + 13.0 / 60.0);
        double hIsya = -18.0;
        int ihtSub = 120, ihtDzu = 120, ihtAsh = 120, ihtMag = 120, ihtIsy = 120;

        String agendaTitle = "";
        String agendaTime = "";
        String agendaDayLabel = "";
        String agendaDateIso = "";
        JSONArray daysArr = null;
        JSONObject rootJson = null;

        if (raw != null && !raw.isEmpty()) {
            try {
                rootJson = new JSONObject(raw);
                location = rootJson.optString("location", location);
                latDeg = rootJson.optDouble("latDeg", latDeg);
                lonDeg = rootJson.optDouble("lonDeg", lonDeg);
                tz = rootJson.optInt("tz", tz);
                zonaStr = rootJson.optString("zonaStr", tz == 7 ? "WIB" : (tz == 8 ? "WITA" : "WIT"));
                isWis = "wis".equals(rootJson.optString("mode", "zona"));
                korTotalHours = rootJson.optDouble("korTotalHours", 0.0);
                hijriCorr = rootJson.optInt("hijriCorr", 0);

                hSubuh = rootJson.optDouble("hSubuh", hSubuh);
                hMaghrib = rootJson.optDouble("hMaghrib", hMaghrib);
                hIsya = rootJson.optDouble("hIsya", hIsya);
                ihtSub = rootJson.optInt("ihtSub", 120);
                ihtDzu = rootJson.optInt("ihtDzu", 120);
                ihtAsh = rootJson.optInt("ihtAsh", 120);
                ihtMag = rootJson.optInt("ihtMag", 120);
                ihtIsy = rootJson.optInt("ihtIsy", 120);

                agendaTitle = rootJson.optString("nearestAgendaTitle", "");
                agendaTime = rootJson.optString("nearestAgendaTime", "");
                agendaDayLabel = rootJson.optString("nearestAgendaDayLabel", "");
                agendaDateIso = rootJson.optString("nearestAgendaDateIso", "");
                daysArr = rootJson.optJSONArray("days");
            } catch (Exception ignored) {
            }
        }

        String unitLabel = isWis ? "WIS" : zonaStr;

        Calendar mkNow = FalakMiniCalc.getCalendarForTz(tz);
        int tY = mkNow.get(Calendar.YEAR);
        int tM = mkNow.get(Calendar.MONTH) + 1;
        int tD = mkNow.get(Calendar.DAY_OF_MONTH);
        String todayIso = String.format(Locale.US, "%04d-%02d-%02d", tY, tM, tD);
        long todayStartMs = FalakMiniCalc.dayStartEpochMs(tY, tM, tD, tz);

        Calendar mkTom = FalakMiniCalc.getCalendarForTz(tz);
        mkTom.add(Calendar.DAY_OF_MONTH, 1);
        int tomY = mkTom.get(Calendar.YEAR);
        int tomM = mkTom.get(Calendar.MONTH) + 1;
        int tomD = mkTom.get(Calendar.DAY_OF_MONTH);
        String tomIso = String.format(Locale.US, "%04d-%02d-%02d", tomY, tomM, tomD);
        long tomStartMs = FalakMiniCalc.dayStartEpochMs(tomY, tomM, tomD, tz);

        String hijriStr = null;
        String masehiStr = null;
        int[] prayerSecs = new int[5];
        String[] prayerStrs = new String[5];
        boolean usedSyncedToday = false;

        JSONObject syncedToday = findDayInArray(daysArr, todayIso);
        if (syncedToday == null && rootJson != null && todayIso.equals(rootJson.optString("dateIso", ""))) {
            syncedToday = rootJson;
        }
        if (syncedToday != null) {
            korTotalHours = syncedToday.optDouble("korTotalHours", korTotalHours);
            hijriStr = syncedToday.optString("hijriStr", null);
            masehiStr = syncedToday.optString("masehiStr", null);
            prayerSecs[0] = syncedToday.optInt("subuhSec", 0);
            prayerSecs[1] = syncedToday.optInt("dzuhurSec", 0);
            prayerSecs[2] = syncedToday.optInt("asharSec", 0);
            prayerSecs[3] = syncedToday.optInt("maghribSec", 0);
            prayerSecs[4] = syncedToday.optInt("isyaSec", 0);
            prayerStrs[0] = syncedToday.optString("subuhStr", FalakMiniCalc.formatHHMM(prayerSecs[0], isWis, korTotalHours));
            prayerStrs[1] = syncedToday.optString("dzuhurStr", FalakMiniCalc.formatHHMM(prayerSecs[1], isWis, korTotalHours));
            prayerStrs[2] = syncedToday.optString("asharStr", FalakMiniCalc.formatHHMM(prayerSecs[2], isWis, korTotalHours));
            prayerStrs[3] = syncedToday.optString("maghribStr", FalakMiniCalc.formatHHMM(prayerSecs[3], isWis, korTotalHours));
            prayerStrs[4] = syncedToday.optString("isyaStr", FalakMiniCalc.formatHHMM(prayerSecs[4], isWis, korTotalHours));
            usedSyncedToday = (prayerSecs[1] > 0);
        }

        if (!usedSyncedToday) {
            FalakMiniCalc.DayData calc = FalakMiniCalc.computeForDate(
                    tY, tM, tD, latDeg, lonDeg, tz, hijriCorr,
                    hSubuh, hMaghrib, hIsya,
                    ihtSub, ihtDzu, ihtAsh, ihtMag, ihtIsy);
            hijriStr = calc.hijriStr;
            masehiStr = calc.masehiStr;
            korTotalHours = calc.korTotalHours;
            prayerSecs[0] = calc.subuhSec;
            prayerSecs[1] = calc.dzuhurSec;
            prayerSecs[2] = calc.asharSec;
            prayerSecs[3] = calc.maghribSec;
            prayerSecs[4] = calc.isyaSec;
            for (int i = 0; i < 5; i++) {
                prayerStrs[i] = FalakMiniCalc.formatHHMM(prayerSecs[i], isWis, korTotalHours);
            }
        }

        int tomSubuhSec;
        String tomSubuhStr;
        JSONObject syncedTom = findDayInArray(daysArr, tomIso);
        if (syncedTom != null && syncedTom.optInt("subuhSec", 0) > 0) {
            double tomKor = syncedTom.optDouble("korTotalHours", korTotalHours);
            tomSubuhSec = syncedTom.optInt("subuhSec", prayerSecs[0]);
            tomSubuhStr = syncedTom.optString("subuhStr", FalakMiniCalc.formatHHMM(tomSubuhSec, isWis, tomKor));
        } else {
            FalakMiniCalc.DayData calcTom = FalakMiniCalc.computeForDate(
                    tomY, tomM, tomD, latDeg, lonDeg, tz, hijriCorr,
                    hSubuh, hMaghrib, hIsya,
                    ihtSub, ihtDzu, ihtAsh, ihtMag, ihtIsy);
            tomSubuhSec = calcTom.subuhSec;
            tomSubuhStr = FalakMiniCalc.formatHHMM(tomSubuhSec, isWis, calcTom.korTotalHours);
        }

        long nowEpochMs = System.currentTimeMillis();
        String[] namesUpper = {"SUBUH", "DZUHUR", "ASHAR", "MAGHRIB", "ISYA'"};
        int nextIdx = -1;
        long nextPrayerEpochMs = 0L;

        for (int i = 0; i < 5; i++) {
            long candEpochMs = todayStartMs + prayerSecs[i] * 1000L;
            if (candEpochMs > nowEpochMs) {
                nextIdx = i;
                nextPrayerEpochMs = candEpochMs;
                break;
            }
        }

        String nextHeader;
        if (nextIdx == -1) {
            nextPrayerEpochMs = tomStartMs + tomSubuhSec * 1000L;
            nextHeader = "MENUJU SUBUH BESOK • " + tomSubuhStr;
        } else {
            nextHeader = "MENUJU " + namesUpper[nextIdx] + " • " + prayerStrs[nextIdx];
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_falak);

        if (isWis) {
            int wisOffsetMin = (int) Math.round((tz - korTotalHours) * 60.0);
            String sign = wisOffsetMin >= 0 ? "+" : "-";
            int absMin = Math.abs(wisOffsetMin);
            int offH = Math.min(23, absMin / 60);
            int offM = absMin % 60;
            String wisTzId = String.format(Locale.US, "GMT%s%02d:%02d", sign, offH, offM);
            views.setString(R.id.tcWidgetClock, "setTimeZone", wisTzId);
            views.setCharSequence(R.id.tcWidgetClock, "setFormat12Hour", "hh:mm");
            views.setCharSequence(R.id.tcWidgetClock, "setFormat24Hour", "hh:mm");
        } else {
            String stdTzId = (tz == 7) ? "Asia/Jakarta"
                    : (tz == 8 ? "Asia/Makassar"
                    : (tz == 9 ? "Asia/Jayapura" : String.format(Locale.US, "GMT%+03d:00", tz)));
            views.setString(R.id.tcWidgetClock, "setTimeZone", stdTzId);
            views.setCharSequence(R.id.tcWidgetClock, "setFormat12Hour", "HH:mm");
            views.setCharSequence(R.id.tcWidgetClock, "setFormat24Hour", "HH:mm");
        }
        views.setTextViewText(R.id.tvWidgetZone, unitLabel);

        views.setTextViewText(R.id.tvWidgetNextHeader, nextHeader);
        long remainingMs = Math.max(0L, nextPrayerEpochMs - nowEpochMs);
        long baseElapsed = SystemClock.elapsedRealtime() + remainingMs;
        views.setChronometerCountDown(R.id.chrWidgetCountdown, true);
        views.setChronometer(R.id.chrWidgetCountdown, baseElapsed, "-%s", true);

        long nextTransitionMs = Math.min(nextPrayerEpochMs + 1000L, tomStartMs + 2000L);
        scheduleExactRefreshAt(context, nextTransitionMs);

        views.setTextViewText(R.id.tvWSubuh, prayerStrs[0]);
        views.setTextViewText(R.id.tvWDzuhur, prayerStrs[1]);
        views.setTextViewText(R.id.tvWAshar, prayerStrs[2]);
        views.setTextViewText(R.id.tvWMaghrib, prayerStrs[3]);
        views.setTextViewText(R.id.tvWIsya, prayerStrs[4]);

        views.setTextViewText(R.id.tvWidgetLocation, location);
        String shortM = FalakMiniCalc.shortenMasehi(masehiStr);
        String shortH = FalakMiniCalc.shortenHijri(hijriStr);
        views.setTextViewText(R.id.tvWidgetDateCombined, shortM + " • " + shortH);

        boolean agendaStillValid = agendaTitle != null && !agendaTitle.isEmpty()
                && (agendaDateIso == null || agendaDateIso.isEmpty() || agendaDateIso.compareTo(todayIso) >= 0);

        if (agendaStillValid) {
            String agLine = (agendaTime != null && !agendaTime.isEmpty())
                    ? ("Agenda " + agendaTime + " • " + agendaTitle)
                    : ("Agenda • " + agendaTitle);
            views.setTextViewText(R.id.tvWidgetAgendaText, agLine);
            views.setTextViewText(R.id.tvWidgetAgendaTag, agendaDayLabel != null ? agendaDayLabel : "");
        } else {
            views.setTextViewText(R.id.tvWidgetAgendaText, "Belum ada agenda terdekat");
            views.setTextViewText(R.id.tvWidgetAgendaTag, "");
        }

        Bundle opts = mgr.getAppWidgetOptions(appWidgetId);
        int maxH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110) : 110;
        int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) : 110;
        int minW = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) : 250;
        int effH = maxH > 0 ? maxH : minH;

        if (effH > 0 && effH < 88) {
            views.setViewVisibility(R.id.vWidgetDivider, View.GONE);
            views.setViewVisibility(R.id.boxWidgetPrayerRow5, View.GONE);
            views.setViewVisibility(R.id.boxWidgetAgenda, View.GONE);
        } else if (effH >= 150) {
            views.setViewVisibility(R.id.vWidgetDivider, View.VISIBLE);
            views.setViewVisibility(R.id.boxWidgetPrayerRow5, View.VISIBLE);
            views.setViewVisibility(R.id.boxWidgetAgenda, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.vWidgetDivider, View.VISIBLE);
            views.setViewVisibility(R.id.boxWidgetPrayerRow5, View.GONE);
            views.setViewVisibility(R.id.boxWidgetAgenda, View.VISIBLE);
        }

        if (minW > 0 && minW < 210) {
            views.setViewVisibility(R.id.tvWidgetDateCombined, View.GONE);
        } else {
            views.setViewVisibility(R.id.tvWidgetDateCombined, View.VISIBLE);
        }

        views.setOnClickPendingIntent(R.id.widgetRoot, makeOpenTabIntent(context, "kalender", 2001));
        views.setOnClickPendingIntent(R.id.boxWidgetClock, makeOpenTabIntent(context, "kalender", 2002));
        views.setOnClickPendingIntent(R.id.boxWidgetPrayer, makeOpenTabIntent(context, "sholat", 2003));
        views.setOnClickPendingIntent(R.id.boxWidgetPrayerRow5, makeOpenTabIntent(context, "sholat", 2006));
        views.setOnClickPendingIntent(R.id.boxWidgetAgenda, makeOpenTabIntent(context, "agenda", 2004));

        Intent refreshIntent = new Intent(context, FalakWidgetProvider.class);
        refreshIntent.setAction(ACTION_REFRESH);
        PendingIntent refreshPi = PendingIntent.getBroadcast(
                context, 2005, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btnWidgetRefresh, refreshPi);

        mgr.updateAppWidget(appWidgetId, views);
    }

    private static PendingIntent makeOpenTabIntent(Context context, String tabId, int reqCode) {
        Intent i = new Intent(context, MainActivity.class);
        i.putExtra(EXTRA_OPEN_TAB, tabId);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(
                context, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
