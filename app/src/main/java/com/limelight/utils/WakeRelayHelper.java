package com.limelight.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Moonbeam: stores an optional wake relay address for each PC.
 *
 * A wake relay is a device on the PC's home network (for example a Raspberry Pi on Tailscale)
 * that listens for Wake-on-LAN packets and re-broadcasts them on that network. It lets the
 * phone wake the PC from outside the home network, where a normal broadcast can't reach.
 *
 * Kept in its own preferences file, keyed by the PC's UUID, so Moonlight's computer
 * database is left as it is.
 */
public class WakeRelayHelper {
    private static final String PREF_FILENAME = "wake_relays";

    public static String getRelay(Context context, String uuid) {
        if (uuid == null) {
            return null;
        }
        String relay = prefs(context).getString(uuid, null);
        if (relay == null || relay.trim().isEmpty()) {
            return null;
        }
        return relay.trim();
    }

    // A null or blank relay removes the setting.
    public static void setRelay(Context context, String uuid, String relay) {
        if (uuid == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs(context).edit();
        if (relay == null || relay.trim().isEmpty()) {
            editor.remove(uuid);
        }
        else {
            editor.putString(uuid, relay.trim());
        }
        editor.apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF_FILENAME, Context.MODE_PRIVATE);
    }
}
