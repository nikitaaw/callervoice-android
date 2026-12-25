package com.example.callervoice;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.example.callervoice.model.CallerEntry;
import com.example.callervoice.speech.SpeechEngine;
import com.example.callervoice.store.CallerStore;
import com.example.callervoice.ui.Ui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** CallerVoice main screen: permissions, call-screening role and last 10 callers. */
public class MainActivity extends Activity {

    private static final int REQ_PERMISSIONS = 201;
    private static final int REQ_ROLE = 202;

    private Ui.Palette p;
    private SharedPreferences prefs;

    private Switch enabledSwitch;
    private TextView monitorStateView;
    private TextView lastSpokenView;
    private TextView permissionStatusView;
    private TextView roleStatusView;
    private TextView speechStatusView;
    private LinearLayout callersBox;

    private BroadcastReceiver refreshReceiver;
    private boolean receiverRegistered;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        super.onCreate(savedInstanceState);

        p = Ui.Palette.of(this);
        prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE);
        if (!prefs.contains(Prefs.ENABLED)) {
            prefs.edit().putBoolean(Prefs.ENABLED, true).apply();
        }

        getWindow().setBackgroundDrawable(new ColorDrawable(p.bg));
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        if (!p.dark) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        SpeechEngine.get(this);
        buildUi();

        if (prefs.getBoolean(Prefs.ENABLED, true)) {
            try {
                CallerMonitorService.start(this);
            } catch (Throwable ignored) {
            }
        }
        requestMissingPermissions(false);
        refreshAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                refreshCallers();
                refreshLastSpoken();
            }
        };
        IntentFilter filter = new IntentFilter(CallerStore.ACTION_CALLERS_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(refreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(refreshReceiver, filter);
        }
        receiverRegistered = true;
        refreshAll();
    }

    @Override
    protected void onPause() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(refreshReceiver);
            } catch (Throwable ignored) {
            }
            receiverRegistered = false;
        }
        super.onPause();
    }

    // ------------------------------------------------------------------- UI

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(p.bg);
        scroll.setFillViewport(true);

        LinearLayout content = Ui.col(this);
        Ui.pad(content, this, 16, 18, 16, 28);

        content.addView(Ui.bold(this, "CallerVoice", 22, p.fg));

        TextView subtitle = Ui.text(this,
                "Озвучивает имена и номера входящих звонков", 12, p.muted);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(this, 2);
        subLp.bottomMargin = Ui.dp(this, 16);
        content.addView(subtitle, subLp);

        addCard(content, buildStatusCard());
        addCard(content, buildAccessCard());
        addCard(content, buildCallersCard());

        speechStatusView = Ui.text(this, "", 11, p.muted);
        speechStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 4);
        content.addView(speechStatusView, slp);

        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private LinearLayout card() {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(p.surface, p.border, this, 16));
        Ui.pad(card, this, 14, 14, 14, 14);
        return card;
    }

    private void addCard(LinearLayout content, View card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 12);
        content.addView(card, lp);
    }

    private View buildStatusCard() {
        LinearLayout card = card();
        TextView label = Ui.text(this, "СОСТОЯНИЕ", 10, p.muted);
        label.setLetterSpacing(0.08f);
        card.addView(label);

        LinearLayout row = Ui.row(this);
        LinearLayout labels = Ui.col(this);
        TextView title = Ui.bold(this, "Озвучивать входящие", 14, p.fg);
        TextView sub = Ui.text(this,
                "Служба работает в фоне и слушает звонки", 11, p.muted);
        sub.setPadding(0, Ui.dp(this, 3), 0, 0);
        labels.addView(title);
        labels.addView(sub);

        enabledSwitch = new Switch(this);
        enabledSwitch.setChecked(prefs.getBoolean(Prefs.ENABLED, true));
        enabledSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(Prefs.ENABLED, isChecked).apply();
                if (isChecked) {
                    try {
                        CallerMonitorService.start(MainActivity.this);
                    } catch (Throwable ignored) {
                    }
                } else {
                    stopService(new Intent(MainActivity.this, CallerMonitorService.class));
                }
                updateMonitorState();
            }
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        llp.rightMargin = Ui.dp(this, 10);
        row.addView(labels, llp);
        row.addView(enabledSwitch);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 10);
        card.addView(row, rlp);

        View outDivider = new View(this);
        outDivider.setBackgroundColor(p.border);
        LinearLayout.LayoutParams odlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        odlp.topMargin = Ui.dp(this, 12);
        card.addView(outDivider, odlp);

        LinearLayout outRow = Ui.row(this);
        LinearLayout outLabels = Ui.col(this);
        TextView outTitle = Ui.bold(this, "Озвучивать исходящие вызовы", 13, p.fg);
        TextView outSub = Ui.text(this,
                "Произносить номер набираемого абонента. По умолчанию выключено.",
                11, p.muted);
        outSub.setPadding(0, Ui.dp(this, 2), 0, 0);
        outLabels.addView(outTitle);
        outLabels.addView(outSub);

        Switch outgoingSwitch = new Switch(this);
        outgoingSwitch.setChecked(prefs.getBoolean(Prefs.SPEAK_OUTGOING, false));
        outgoingSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(Prefs.SPEAK_OUTGOING, isChecked).apply();
            }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        olp.rightMargin = Ui.dp(this, 10);
        outRow.addView(outLabels, olp);
        outRow.addView(outgoingSwitch);
        LinearLayout.LayoutParams orlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orlp.topMargin = Ui.dp(this, 12);
        card.addView(outRow, orlp);

        monitorStateView = Ui.text(this, "", 11, p.green);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(this, 10);
        card.addView(monitorStateView, mlp);

        lastSpokenView = Ui.text(this, "Пока не было звонков", 11, p.muted);
        LinearLayout.LayoutParams lslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lslp.topMargin = Ui.dp(this, 6);
        card.addView(lastSpokenView, lslp);

        TextView test = Ui.bold(this, "▶  Проверить голос", 12, p.accent);
        test.setGravity(Gravity.CENTER);
        test.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 10));
        test.setBackground(Ui.ripple(p.accentSoft, this, 10, p.accentSoft));
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String sample = "Неизвестный абонент, номер 9 1 6 1 2 3 4 5 6 7";
                SpeechEngine.get(MainActivity.this).speak(sample);
                toast("Проверка голоса…");
                if (speechStatusView != null) {
                    speechStatusView.setText("Синтезатор речи: "
                            + SpeechEngine.get(MainActivity.this).getStatus());
                }
            }
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 10);
        card.addView(test, tlp);

        return card;
    }

    private View buildAccessCard() {
        LinearLayout card = card();
        TextView label = Ui.text(this, "ДОСТУП И ФИЛЬТР ЗВОНКОВ", 10, p.muted);
        label.setLetterSpacing(0.08f);
        card.addView(label);

        permissionStatusView = Ui.text(this, "", 12, p.fg);
        permissionStatusView.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(permissionStatusView);

        TextView permButton = actionButton("Выдать разрешения");
        permButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestMissingPermissions(true);
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 8);
        card.addView(permButton, plp);

        roleStatusView = Ui.text(this, "", 12, p.fg);
        roleStatusView.setPadding(0, Ui.dp(this, 12), 0, 0);
        card.addView(roleStatusView);

        TextView roleButton = actionButton("Включить фильтр звонков");
        roleButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestScreeningRole();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 8);
        card.addView(roleButton, rlp);

        TextView note = Ui.text(this,
                "На Android 10+ без роли «фильтр звонков» система может не передавать номер входящего. "
                        + "На старых версиях используется приёмник состояния телефона.",
                10, p.muted);
        note.setPadding(0, Ui.dp(this, 8), 0, 0);
        card.addView(note);

        return card;
    }

    private TextView actionButton(String text) {
        TextView b = Ui.bold(this, text, 12, p.accent);
        b.setGravity(Gravity.CENTER);
        b.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 10));
        b.setBackground(Ui.ripple(p.accentSoft, this, 10, p.accentSoft));
        return b;
    }

    private View buildCallersCard() {
        LinearLayout card = card();
        TextView label = Ui.text(this, "ПОСЛЕДНИЕ 10 ЗВОНЯЩИХ", 10, p.muted);
        label.setLetterSpacing(0.08f);
        card.addView(label);

        TextView hint = Ui.text(this,
                "Сохраняются только позвонившие из контактов. Нажмите «Изменить», чтобы задать "
                        + "своё произношение, или «▶», чтобы проверить звучание.",
                10, p.muted);
        hint.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        card.addView(hint);

        callersBox = Ui.col(this);
        card.addView(callersBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return card;
    }

    // -------------------------------------------------------------- refresh

    private void refreshAll() {
        updateMonitorState();
        refreshLastSpoken();
        refreshPermissions();
        refreshRole();
        refreshCallers();
        if (speechStatusView != null) {
            speechStatusView.setText("Синтезатор речи: " + SpeechEngine.get(this).getStatus());
        }
    }

    private void updateMonitorState() {
        if (monitorStateView == null) return;
        boolean enabled = prefs.getBoolean(Prefs.ENABLED, true);
        if (enabled) {
            monitorStateView.setText("● Служба работает в фоне и слушает входящие");
            monitorStateView.setTextColor(p.green);
        } else {
            monitorStateView.setText("○ Озвучивание выключено");
            monitorStateView.setTextColor(p.muted);
        }
    }

    private void refreshLastSpoken() {
        if (lastSpokenView == null) return;
        String phrase = prefs.getString(Prefs.LAST_SPOKEN, null);
        long time = prefs.getLong(Prefs.LAST_TIME, 0L);
        if (phrase == null || phrase.isEmpty()) {
            lastSpokenView.setText("Пока не было звонков");
            return;
        }
        String when = "";
        if (time > 0) {
            SimpleDateFormat df = new SimpleDateFormat("d MMM, HH:mm", new Locale("ru", "RU"));
            when = " · " + df.format(new Date(time));
        }
        lastSpokenView.setText("Последняя фраза: «" + phrase + "»" + when);
    }

    private void refreshCallers() {
        if (callersBox == null) return;
        callersBox.removeAllViews();
        List<CallerEntry> list = CallerStore.getRecent(this);
        if (list.isEmpty()) {
            TextView empty = Ui.text(this,
                    "Пока нет звонков от контактов. Здесь сохраняются последние 10 позвонивших "
                            + "только из ваших контактов.",
                    12, p.muted);
            empty.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 4));
            callersBox.addView(empty);
            return;
        }

        SimpleDateFormat df = new SimpleDateFormat("d MMM, HH:mm", new Locale("ru", "RU"));
        for (int i = 0; i < list.size(); i++) {
            final CallerEntry e = list.get(i);
            LinearLayout row = Ui.col(this);
            row.setBackground(Ui.round(p.bg, p.border, this, 11));
            Ui.pad(row, this, 11, 10, 11, 10);

            LinearLayout top = Ui.row(this);
            TextView name = Ui.bold(this, e.displayName(), 14, p.fg);
            top.addView(name, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView time = Ui.text(this, df.format(new Date(e.timestamp)), 10, p.muted);
            top.addView(time);
            row.addView(top);

            TextView number = Ui.text(this, e.displayNumber(), 12,
                    e.isContact() ? p.muted : p.yellow);
            number.setPadding(0, Ui.dp(this, 2), 0, 0);
            row.addView(number);

            String phraseText = "Произношение: «" + e.spokenPhrase() + "»"
                    + (e.hasOverride() ? "  ·  изменено" : "");
            TextView phrase = Ui.text(this, phraseText, 12,
                    e.hasOverride() ? p.accent : p.fg);
            phrase.setPadding(0, Ui.dp(this, 6), 0, 0);
            row.addView(phrase);

            LinearLayout actions = Ui.row(this);
            actions.setGravity(Gravity.END);

            TextView play = Ui.text(this, "▶ Озвучить", 12, p.accent);
            play.setPadding(Ui.dp(this, 10), Ui.dp(this, 7),
                    Ui.dp(this, 10), Ui.dp(this, 7));
            play.setBackground(Ui.ripple(p.accentSoft, this, 9, p.accentSoft));
            play.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String phraseToSay = e.spokenPhrase();
                    SpeechEngine.get(MainActivity.this).speak(phraseToSay);
                    toast("Озвучиваю: " + phraseToSay);
                }
            });
            actions.addView(play);

            TextView edit = Ui.text(this, "Изменить", 12, p.fg);
            edit.setPadding(Ui.dp(this, 10), Ui.dp(this, 7),
                    Ui.dp(this, 10), Ui.dp(this, 7));
            edit.setBackground(Ui.ripple(p.surface, p.border, this, 9, p.accentSoft));
            edit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEditDialog(e);
                }
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            elp.leftMargin = Ui.dp(this, 8);
            actions.addView(edit, elp);

            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = Ui.dp(this, 6);
            row.addView(actions, alp);

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = Ui.dp(this, 8);
            callersBox.addView(row, rowLp);
        }
    }

    private void showEditDialog(final CallerEntry entry) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(entry.defaultPhrase());
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        input.setTextColor(p.fg);
        input.setHintTextColor(p.muted);
        input.setBackground(Ui.round(p.bg, p.border, this, 10));
        input.setPadding(Ui.dp(this, 12), Ui.dp(this, 10),
                Ui.dp(this, 12), Ui.dp(this, 10));
        if (entry.hasOverride()) {
            input.setText(entry.overridePhrase);
            input.setSelection(input.getText().length());
        }

        LinearLayout box = Ui.col(this);
        Ui.pad(box, this, 18, 6, 18, 0);

        TextView who = Ui.text(this,
                entry.displayName() + " · " + entry.displayNumber()
                        + "\nПо умолчанию: «" + entry.defaultPhrase() + "»",
                12, p.muted);
        who.setPadding(0, 0, 0, Ui.dp(this, 10));
        box.addView(who);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Произношение")
                .setView(box)
                .setPositiveButton("Сохранить", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String phrase = input.getText().toString().trim();
                        if (phrase.isEmpty()) {
                            CallerStore.setOverride(MainActivity.this, entry.key, "");
                            toast("Произношение сброшено");
                        } else {
                            CallerStore.setOverride(MainActivity.this, entry.key, phrase);
                            SpeechEngine.get(MainActivity.this).speak(phrase);
                            toast("Сохранено: " + phrase);
                        }
                        refreshCallers();
                    }
                })
                .setNeutralButton("Сбросить", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        CallerStore.setOverride(MainActivity.this, entry.key, "");
                        refreshCallers();
                        toast("Произношение сброшено");
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ------------------------------------------------------- permissions

    private List<String> missingPermissions() {
        List<String> missing = new ArrayList<String>();
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_PHONE_STATE);
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_CONTACTS);
        }
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_CALL_LOG);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            missing.add("android.permission.POST_NOTIFICATIONS");
        }
        return missing;
    }

    private void requestMissingPermissions(boolean showToastIfAll) {
        List<String> missing = missingPermissions();
        if (missing.isEmpty()) {
            if (showToastIfAll) toast("Все разрешения уже выданы");
            return;
        }
        try {
            requestPermissions(missing.toArray(new String[0]), REQ_PERMISSIONS);
        } catch (Throwable ignored) {
        }
    }

    private void refreshPermissions() {
        if (permissionStatusView == null) return;
        List<String> missing = missingPermissions();
        if (missing.isEmpty()) {
            permissionStatusView.setText(
                    "Все разрешения выданы: телефон, контакты, журнал вызовов и уведомления.");
            permissionStatusView.setTextColor(p.green);
            return;
        }
        List<String> names = new ArrayList<String>();
        for (String perm : missing) {
            if (Manifest.permission.READ_PHONE_STATE.equals(perm)) names.add("состояние телефона");
            else if (Manifest.permission.READ_CONTACTS.equals(perm)) names.add("контакты");
            else if (Manifest.permission.READ_CALL_LOG.equals(perm)) names.add("журнал вызовов");
            else names.add("уведомления");
        }
        StringBuilder sb = new StringBuilder("Не хватает разрешений: ");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(names.get(i));
        }
        permissionStatusView.setText(sb.toString());
        permissionStatusView.setTextColor(p.yellow);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshPermissions();
        if (requestCode == REQ_PERMISSIONS) {
            if (missingPermissions().isEmpty()) {
                toast("Разрешения выданы");
            } else {
                toast("Не все разрешения выданы");
            }
        }
    }

    // ---------------------------------------------------------- call role

    private boolean hasScreeningRole() {
        if (Build.VERSION.SDK_INT < 29) return false;
        try {
            RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
            return rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void refreshRole() {
        if (roleStatusView == null) return;
        if (Build.VERSION.SDK_INT < 29) {
            roleStatusView.setText(
                    "Фильтр звонков: на Android ниже 10 используется системный приёмник звонков.");
            roleStatusView.setTextColor(p.muted);
            return;
        }
        if (hasScreeningRole()) {
            roleStatusView.setText(
                    "Фильтр звонков: включён — имя и номер определяются при входящем звонке.");
            roleStatusView.setTextColor(p.green);
        } else {
            roleStatusView.setText(
                    "Фильтр звонков: не включён. Нажмите кнопку ниже и разрешите CallerVoice "
                            + "фильтрацию звонков, иначе Android 10+ может скрывать номер.");
            roleStatusView.setTextColor(p.yellow);
        }
    }

    private void requestScreeningRole() {
        if (Build.VERSION.SDK_INT < 29) {
            toast("На Android ниже 10 фильтр звонков не требуется");
            return;
        }
        try {
            RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
            if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                toast("Роль фильтра звонков недоступна на устройстве");
                return;
            }
            if (rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
                toast("Фильтр звонков уже включён");
                refreshRole();
                return;
            }
            Intent intent = rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING);
            startActivityForResult(intent, REQ_ROLE);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(
                        "android.settings.MANAGE_DEFAULT_APPS_SETTINGS"));
            } catch (Throwable ignored) {
                toast("Не удалось открыть настройки фильтра звонков");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ROLE) {
            refreshRole();
            if (hasScreeningRole()) {
                toast("Фильтр звонков включён");
            } else {
                toast("Фильтр звонков не включён");
            }
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
