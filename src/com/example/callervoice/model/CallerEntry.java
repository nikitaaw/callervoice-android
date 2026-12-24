package com.example.callervoice.model;

/** One recent incoming caller shown in the app. */
public class CallerEntry {
    public final String key;
    public final String number;
    public final String contactName;
    public final String overridePhrase;
    public final long timestamp;

    public CallerEntry(String key, String number, String contactName,
                       String overridePhrase, long timestamp) {
        this.key = key;
        this.number = number == null ? "" : number.trim();
        this.contactName = contactName == null ? "" : contactName.trim();
        this.overridePhrase = overridePhrase == null ? "" : overridePhrase.trim();
        this.timestamp = timestamp;
    }

    public boolean isContact() {
        return !contactName.isEmpty();
    }

    public boolean hasOverride() {
        return !overridePhrase.isEmpty();
    }

    public String displayNumber() {
        return number.isEmpty() || "номер скрыт".equals(number) ? "номер скрыт" : number;
    }

    public String displayName() {
        return isContact() ? contactName : "Неизвестный абонент";
    }

    /** Default phrase when there is no custom pronunciation. */
    public String defaultPhrase() {
        if (isContact()) return contactName;
        if (number.isEmpty() || "номер скрыт".equals(number)) {
            return "Неизвестный абонент, номер скрыт";
        }
        return "Неизвестный абонент, номер " + spellNumber(number);
    }

    /** Phrase actually spoken: custom pronunciation, contact name, or unknown + number. */
    public String spokenPhrase() {
        if (hasOverride()) return overridePhrase;
        return defaultPhrase();
    }

    /** Turns a number into space-separated digits so Russian TTS reads each digit. */
    public static String spellNumber(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                if (out.length() > 0) out.append(' ');
                out.append(c);
            } else if (c == '+' && out.length() == 0) {
                out.append("плюс");
            }
        }
        return out.toString().trim();
    }
}
