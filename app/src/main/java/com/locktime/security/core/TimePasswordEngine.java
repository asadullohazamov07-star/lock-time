package com.locktime.security.core;

import java.util.Calendar;
import java.util.Locale;

public final class TimePasswordEngine {
    public static final int MODE_HHMM_24 = 0;
    public static final int MODE_HHMM_12 = 1;
    public static final int MODE_MMHH_REV = 2;
    public static final int MODE_PIN_PLUS_TIME = 3;
    public static final int MODE_TIME_PLUS_PIN = 4;
    public static final int MODE_HOUR_PIN_MIN = 5;
    public static final int MODE_SHIFT_24 = 6;
    public static final int MODE_DATE_TIME = 7;

    private TimePasswordEngine() {
    }

    public static String computeCurrentPassword(SecurityPrefs prefs, Calendar sourceCal) {
        Calendar cal = (Calendar) sourceCal.clone();
        int offset = prefs.getOffsetMinutes();
        if (offset != 0) {
            cal.add(Calendar.MINUTE, offset);
        }

        int hour24 = cal.get(Calendar.HOUR_OF_DAY);
        int hour12 = cal.get(Calendar.HOUR);
        if (hour12 == 0) hour12 = 12;
        int minute = cal.get(Calendar.MINUTE);
        int day = cal.get(Calendar.DAY_OF_MONTH);

        String hh24 = String.format(Locale.US, "%02d", hour24);
        String hh12 = String.format(Locale.US, "%02d", hour12);
        String mm = String.format(Locale.US, "%02d", minute);
        String dd = String.format(Locale.US, "%02d", day);
        String rawSecret = prefs.getSecretPin();
        String extraPin = rawSecret == null ? null : sanitizeDigits(rawSecret);

        switch (prefs.getFormulaMode()) {
            case MODE_HHMM_12:
                return hh12 + mm;
            case MODE_MMHH_REV:
                return mm + hh24;
            case MODE_PIN_PLUS_TIME:
                if (extraPin == null) return null;
                return (extraPin.isEmpty() ? "77" : extraPin) + hh24 + mm;
            case MODE_TIME_PLUS_PIN:
                if (extraPin == null) return null;
                return hh24 + mm + (extraPin.isEmpty() ? "77" : extraPin);
            case MODE_HOUR_PIN_MIN:
                if (extraPin == null) return null;
                return hh24 + (extraPin.isEmpty() ? "77" : extraPin) + mm;
            case MODE_SHIFT_24:
                return shiftDigits(hh24 + mm, prefs.getPinShift());
            case MODE_DATE_TIME:
                return dd + hh24 + mm;
            case MODE_HHMM_24:
            default:
                return hh24 + mm;
        }
    }

    public static int getExpectedTimePinLength(SecurityPrefs prefs) {
        int mode = prefs.getFormulaMode();
        if (mode == MODE_PIN_PLUS_TIME || mode == MODE_TIME_PLUS_PIN || mode == MODE_HOUR_PIN_MIN) {
            String rawSecret = prefs.getSecretPin();
            String extraPin = rawSecret == null ? "" : sanitizeDigits(rawSecret);
            return 4 + (extraPin.isEmpty() ? 2 : extraPin.length());
        }
        if (mode == MODE_DATE_TIME) {
            return 6;
        }
        return 4;
    }

    public static boolean matchesTimePassword(SecurityPrefs prefs, String candidate, Calendar now) {
        if (candidate == null) return false;
        String current = computeCurrentPassword(prefs, now);
        if (current == null) return false;
        return constantTimeEquals(current, candidate);
    }

    public static int getSecondsUntilNextChange(Calendar now) {
        int sec = now.get(Calendar.SECOND);
        int rem = 60 - sec;
        return rem <= 0 ? 60 : rem;
    }

    public static String shiftDigits(String input, int shift) {
        StringBuilder sb = new StringBuilder(input.length());
        int s = ((shift % 10) + 10) % 10;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= '0' && c <= '9') {
                int d = (c - '0' + s) % 10;
                sb.append((char) ('0' + d));
            }
        }
        return sb.toString();
    }

    public static String sanitizeDigits(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= (a.charAt(i) ^ b.charAt(i));
        }
        return diff == 0;
    }
}
