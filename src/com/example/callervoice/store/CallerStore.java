package com.example.callervoice.store;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import com.example.callervoice.Prefs;
import com.example.callervoice.model.CallerEntry;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Persists the last 10 callers and per-number pronunciation overrides. */
public final class CallerStore {

    public static final int MAX_RECENT = 10;
    public static final String ACTION_CALLERS_CHANGED =
            "com.example.callervoice.action.CALLERS_CHANGED";

    private CallerStore() {
    }

    public static String normalizeKey(String rawNumber) {
        if (rawNumber == null) return "unknown";
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < rawNumber.length(); i++) {
            char c = rawNumber.charAt(i);
            if (Character.isDigit(c)) digits.append(c);
        }
        String d = digits.toString();
        if (d.length() >= 10) {
            return d.substring(d.length() - 10);
        }
        return d.isEmpty() ? "unknown" : d;
    }

    public static String displayNumber(String rawNumber) {
        if (rawNumber == null) return "номер скрыт";
        String s = rawNumber.trim();
        if (s.isEmpty() || "unknown".equalsIgnoreCase(s) || "-1".equals(s)) {
            return "номер скрыт";
        }
        return s;
    }

    public static synchronized CallerEntry recordIncoming(Context context, String rawNumber,
                                                          String contactName, long timestamp) {
        SharedPreferences prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        String key = normalizeKey(rawNumber);
        String number = displayNumber(rawNumber);
        String name = contactName == null ? "" : contactName.trim();

        List<RawEntry> entries = readRaw(prefs);
        List<RawEntry> updated = new ArrayList<RawEntry>();
        updated.add(new RawEntry(key, number, name, timestamp));
        for (RawEntry e : entries) {
            if (!e.key.equals(key) && updated.size() < MAX_RECENT) {
                updated.add(e);
            }
        }
        writeRaw(prefs, updated);

        String override = getOverrideByKey(context, key);
        CallerEntry result = new CallerEntry(key, number, name, override, timestamp);
        notifyChanged(context);
        return result;
    }

    public static synchronized List<CallerEntry> getRecent(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        List<RawEntry> raw = readRaw(prefs);
        JSONObject overrides = readOverrides(prefs);
        List<CallerEntry> out = new ArrayList<CallerEntry>();
        for (RawEntry e : raw) {
            String override = overrides.optString(e.key, "");
            out.add(new CallerEntry(e.key, e.number, e.contactName, override, e.timestamp));
        }
        return out;
    }

    public static synchronized String getOverrideByKey(Context context, String key) {
        SharedPreferences prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        JSONObject overrides = readOverrides(prefs);
        return overrides.optString(key, "");
    }

    public static String getOverride(Context context, String rawNumber) {
        return getOverrideByKey(context, normalizeKey(rawNumber));
    }

    public static synchronized void setOverride(Context context, String key, String phrase) {
        SharedPreferences prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        JSONObject overrides = readOverrides(prefs);
        String trimmed = phrase == null ? "" : phrase.trim();
        try {
            if (trimmed.isEmpty()) {
                overrides.remove(key);
            } else {
                overrides.put(key, trimmed);
            }
        } catch (Throwable ignored) {
        }
        prefs.edit().putString(Prefs.OVERRIDES, overrides.toString()).apply();
        notifyChanged(context);
    }

    public static synchronized void clearRecent(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(Prefs.RECENT, "[]").apply();
        notifyChanged(context);
    }

    private static void notifyChanged(Context context) {
        try {
            Intent intent = new Intent(ACTION_CALLERS_CHANGED);
            intent.setPackage(context.getPackageName());
            context.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject readOverrides(SharedPreferences prefs) {
        String raw = prefs.getString(Prefs.OVERRIDES, "{}");
        try {
            return new JSONObject(raw == null ? "{}" : raw);
        } catch (Throwable ignored) {
            return new JSONObject();
        }
    }

    private static List<RawEntry> readRaw(SharedPreferences prefs) {
        List<RawEntry> out = new ArrayList<RawEntry>();
        String raw = prefs.getString(Prefs.RECENT, "[]");
        try {
            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < arr.length() && out.size() < MAX_RECENT; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String key = o.optString("key", "unknown");
                String number = o.optString("number", "номер скрыт");
                String name = o.optString("name", "");
                long time = o.optLong("time", 0L);
                out.add(new RawEntry(key, number, name, time));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void writeRaw(SharedPreferences prefs, List<RawEntry> entries) {
        JSONArray arr = new JSONArray();
        for (RawEntry e : entries) {
            try {
                JSONObject o = new JSONObject();
                o.put("key", e.key);
                o.put("number", e.number);
                o.put("name", e.contactName);
                o.put("time", e.timestamp);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        prefs.edit().putString(Prefs.RECENT, arr.toString()).apply();
    }

    private static final class RawEntry {
        final String key;
        final String number;
        final String contactName;
        final long timestamp;

        RawEntry(String key, String number, String contactName, long timestamp) {
            this.key = key;
            this.number = number;
            this.contactName = contactName;
            this.timestamp = timestamp;
        }
    }
}
