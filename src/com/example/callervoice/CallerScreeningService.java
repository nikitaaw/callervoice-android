package com.example.callervoice;

import android.net.Uri;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallScreeningService;

/**
 * Modern caller identification entry point: when the user grants the
 * CALL_SCREENING role, Android passes the incoming call details including
 * the caller's number before the phone starts ringing.
 */
public class CallerScreeningService extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details details) {
        String number = null;
        int direction = -1;
        try {
            if (details != null) {
                Uri handle = details.getHandle();
                if (handle != null) {
                    String ssp = handle.getSchemeSpecificPart();
                    if (ssp != null && !ssp.trim().isEmpty()) {
                        number = ssp.trim();
                    }
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    direction = details.getCallDirection();
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            // Allow incoming calls normally; CallerVoice only announces them.
            respondToCall(details, new CallResponse.Builder().build());
        } catch (Throwable ignored) {
        }

        try {
            if (direction == Call.Details.DIRECTION_OUTGOING) {
                CallEventHandler.handleOutgoing(getApplicationContext(), number);
            } else {
                CallEventHandler.handleIncoming(getApplicationContext(), number);
            }
        } catch (Throwable ignored) {
        }
    }
}
