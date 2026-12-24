package com.example.callervoice;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.telephony.TelephonyManager;

import com.example.callervoice.speech.SpeechEngine;

/**
 * Foreground service keeping the process alive and listening for incoming
 * calls when CallScreeningService is not used (older Android / fallback).
 */
public class CallerMonitorService extends Service {

    public static final String ACTION_START = "com.example.callervoice.action.START";
    public static final String ACTION_STOP = "com.example.callervoice.action.STOP";

    private static final String CHANNEL_ID = "caller_voice";
    private static final int NOTIFICATION_ID = 2001;

    private SharedPreferences prefs;
    private NotificationManager notificationManager;
    private boolean receiverRegistered;

    private final BroadcastReceiver phoneReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
            if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
                @SuppressWarnings("deprecation")
                String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
                CallEventHandler.handleIncoming(CallerMonitorService.this, number);
            }
        }
    };

    public static void start(Context context) {
        Intent intent = new Intent(context, CallerMonitorService.class);
        intent.setAction(ACTION_START);
        context.startForegroundService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        SpeechEngine.get(this);
        createNotificationChannel();
        startInForeground(buildNotification());
        registerPhoneReceiver();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            prefs.edit().putBoolean(Prefs.ENABLED, false).apply();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!prefs.getBoolean(Prefs.ENABLED, true)) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(phoneReceiver);
            } catch (Throwable ignored) {
            }
            receiverRegistered = false;
        }
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void registerPhoneReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        registerReceiver(phoneReceiver, filter);
        receiverRegistered = true;
    }

    private void createNotificationChannel() {
        if (notificationManager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Имена звонящих",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("CallerVoice озвучивает имена входящих звонков");
        notificationManager.createNotificationChannel(channel);
    }

    private void startInForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, CallerMonitorService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle("CallerVoice")
                .setContentText("Озвучиваю имена входящих звонков")
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Выключить", stopPi)
                .build();
    }
}
