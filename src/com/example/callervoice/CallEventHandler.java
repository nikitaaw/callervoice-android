package com.example.callervoice;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.callervoice.model.CallerEntry;
import com.example.callervoice.speech.SpeechEngine;
import com.example.callervoice.store.CallerStore;

/**
 * Shared handler for incoming call events coming from CallScreeningService
 * and from the PHONE_STATE fallback receiver. Deduplicates the same call.
 */
public final class CallEventHandler {

    private static String lastKey = null;
    private static long lastTime = 0L;
    private static String lastOutgoingKey = null;
    private static long lastOutgoingTime = 0L;

    private CallEventHandler() {
    }

    public static synchronized void handleIncoming(Context context, String rawNumber) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(Prefs.ENABLED, true)) return;

        long now = System.currentTimeMillis();
        String key = CallerStore.normalizeKey(rawNumber);

        // CallScreeningService and PHONE_STATE often fire for the same call,
        // and one of them may not have the number (e.g. "unknown").
        if (lastTime > 0 && now - lastTime < 15_000L && key.equals(lastKey)) {
            return;
        }
        if (lastTime > 0 && now - lastTime < 5_000L
                && ("unknown".equals(key) || "unknown".equals(lastKey))) {
            return;
        }
        lastKey = key;
        lastTime = now;

        String display = CallerStore.displayNumber(rawNumber);
        String contactName = ContactResolver.lookupName(app, display);
        String phrase;
        if (contactName == null || contactName.trim().isEmpty()) {
            // Not in contacts: announce "Неизвестный абонент, номер ...",
            // but do not add unknown numbers to the recent 10 list.
            CallerEntry unknown = new CallerEntry(key, display, "", "", now);
            phrase = unknown.spokenPhrase();
        } else {
            CallerEntry entry = CallerStore.recordIncoming(app, rawNumber, contactName, now);
            phrase = entry.spokenPhrase();
        }

        SpeechEngine.get(app).speak(phrase);
        prefs.edit()
                .putString(Prefs.LAST_SPOKEN, phrase)
                .putLong(Prefs.LAST_TIME, now)
                .apply();
    }

    /**
     * Announces the number of an outgoing call only when the user explicitly
     * enabled "Озвучивать исходящие вызовы" (off by default). Outgoing calls
     * are never added to the recent incoming callers list.
     */
    public static synchronized void handleOutgoing(Context context, String rawNumber) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(Prefs.ENABLED, true)) return;
        if (!prefs.getBoolean(Prefs.SPEAK_OUTGOING, false)) return;

        long now = System.currentTimeMillis();
        String key = CallerStore.normalizeKey(rawNumber);
        if (lastOutgoingTime > 0 && now - lastOutgoingTime < 10_000L
                && key.equals(lastOutgoingKey)) {
            return;
        }
        lastOutgoingKey = key;
        lastOutgoingTime = now;

        String display = CallerStore.displayNumber(rawNumber);
        String digits = CallerEntry.spellNumber(display);
        String phrase = (digits == null || digits.isEmpty())
                ? "Исходящий вызов"
                : "Исходящий вызов, номер " + digits;

        SpeechEngine.get(app).speak(phrase);
        prefs.edit()
                .putString(Prefs.LAST_SPOKEN, phrase)
                .putLong(Prefs.LAST_TIME, now)
                .apply();
    }
}
