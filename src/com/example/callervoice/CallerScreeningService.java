package com.example.callervoice;

import android.net.Uri;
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
        try {
            if (details != null) {
                Uri handle = details.getHandle();
                if (handle != null) {
                    String ssp = handle.getSchemeSpecificPart();
                    if (ssp != null && !ssp.trim().isEmpty()) {
                        number = ssp.trim();
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            // Allow the call normally; CallerVoice only announces who is calling.
            respondToCall(details, new CallResponse.Builder().build());
        } catch (Throwable ignored) {
        }

        try {
            CallEventHandler.handleIncoming(getApplicationContext(), number);
        } catch (Throwable ignored) {
        }
    }
}
