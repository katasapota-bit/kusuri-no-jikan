package jp.kusuri.nojikan;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String raw = intent.getStringExtra("medication_item");
        if (raw == null) return;
        try {
            JSONObject item = new JSONObject(raw);
            NotificationHelper.show(context, item);
            AlarmScheduler.scheduleNext(context, item);
        } catch (Exception ignored) {
            // Ignore malformed stale alarms.
        }
    }
}

