package jp.kusuri.nojikan;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Calendar;

final class AlarmScheduler {
    private static final String PREFS = "kusuri_alarm_data";
    private static final String ITEMS = "items";
    private static final String ACTION_ALARM = "jp.kusuri.nojikan.MEDICATION_ALARM";
    private static final String EXTRA_ITEM = "medication_item";

    private AlarmScheduler() {}

    static void sync(Context context, String rawPayload) {
        try {
            JSONObject payload = new JSONObject(rawPayload);
            JSONArray medicines = payload.optJSONArray("medicines");
            JSONObject taken = payload.optJSONObject("taken");
            JSONArray next = new JSONArray();
            String today = LocalDate.now().toString();
            JSONArray takenToday = taken == null ? new JSONArray() : taken.optJSONArray(today);
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            cancelAll(context, new JSONArray(prefs.getString(ITEMS, "[]")));

            if (medicines != null) {
                for (int i = 0; i < medicines.length(); i++) {
                    JSONObject medicine = medicines.optJSONObject(i);
                    if (medicine == null) continue;
                    JSONArray times = medicine.optJSONArray("times");
                    if (times == null) continue;
                    String medicineId = medicine.optString("id", "");
                    for (int j = 0; j < times.length(); j++) {
                        JSONObject time = times.optJSONObject(j);
                        String hhmm = time == null ? times.optString(j, "") : time.optString("time", "");
                        if (hhmm.length() != 5) continue;
                        JSONObject item = new JSONObject();
                        item.put("key", medicineId + "|" + hhmm);
                        item.put("title", medicine.optString("name", "お薬"));
                        item.put("dose", medicine.optString("dose", ""));
                        item.put("time", hhmm);
                        item.put("meal", time == null ? guessMeal(hhmm) : time.optString("meal", guessMeal(hhmm)));
                        item.put("relation", time == null ? "after" : time.optString("relation", "after"));
                        boolean alreadyTaken = contains(takenToday, item.optString("key"));
                        schedule(context, item, nextTrigger(hhmm, alreadyTaken));
                        next.put(item);
                    }
                }
            }
            prefs.edit().putString(ITEMS, next.toString()).commit();
        } catch (Exception ignored) {
            // Invalid browser data is ignored; the WebView remains usable.
        }
    }

    static void rescheduleStored(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray items;
        try { items = new JSONArray(prefs.getString(ITEMS, "[]")); }
        catch (Exception ignored) { return; }
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null) schedule(context, item, nextTrigger(item.optString("time", "08:00"), false));
        }
    }

    static void scheduleNext(Context context, JSONObject item) {
        schedule(context, item, nextTrigger(item.optString("time", "08:00"), false));
    }

    private static void schedule(Context context, JSONObject item, long triggerAt) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(ACTION_ALARM);
        intent.putExtra(EXTRA_ITEM, item.toString());
        int requestCode = item.optString("key").hashCode() & 0x7fffffff;
        PendingIntent pending = PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        }
    }

    private static void cancelAll(Context context, JSONArray items) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            int requestCode = item.optString("key").hashCode() & 0x7fffffff;
            Intent intent = new Intent(context, AlarmReceiver.class).setAction(ACTION_ALARM);
            PendingIntent pending = PendingIntent.getBroadcast(context, requestCode, intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pending != null) manager.cancel(pending);
        }
    }

    private static long nextTrigger(String hhmm, boolean skipToday) {
        LocalTime time;
        try { time = LocalTime.parse(hhmm); }
        catch (Exception ignored) { time = LocalTime.of(8, 0); }
        Calendar target = Calendar.getInstance();
        target.set(Calendar.HOUR_OF_DAY, time.getHour());
        target.set(Calendar.MINUTE, time.getMinute());
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);
        if (skipToday || target.getTimeInMillis() <= System.currentTimeMillis()) target.add(Calendar.DATE, 1);
        return target.getTimeInMillis();
    }

    private static boolean contains(JSONArray array, String value) {
        for (int i = 0; i < array.length(); i++) if (value.equals(array.optString(i))) return true;
        return false;
    }

    private static String guessMeal(String hhmm) {
        try {
            int hour = Integer.parseInt(hhmm.substring(0, 2));
            return hour < 10 ? "朝" : hour < 15 ? "昼" : "晩";
        } catch (Exception ignored) { return "朝"; }
    }
}

