package com.limelight;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Gravity;
import android.view.VelocityTracker;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardLayoutController;

import java.util.Collections;
import java.util.Locale;

/**
 * Moonbeam's in-stream controls: the floating menu button, the monitor switch and
 * keyboard buttons below it, the menu with its Settings submenu, and the full keyboard.
 *
 * Kept out of Game.java so that Moonlight's own code changes as little as possible.
 * The floating button, menu and keyboard are adapted from Artemis
 * (github.com/ClassicOldSong/moonlight-android), GPLv3.
 */
final class MoonbeamUi {
    // Settings (stored in the app's default SharedPreferences alongside Moonlight's)
    private static final String PREF_MONITOR_COUNT = "moonbeam_monitor_count";
    private static final String PREF_MAIN_MONITOR = "moonbeam_main_monitor";
    private static final String PREF_MONITOR_ORDER = "moonbeam_monitor_order";
    private static final String PREF_MONITOR_BUTTON = "moonbeam_monitor_button";
    private static final String PREF_KEYBOARD_FULL = "moonbeam_keyboard_full";
    private static final String PREF_TRACKPAD_ORIGINAL = "moonbeam_trackpad_original";
    private static final String PREF_MULTI_TOUCH = "moonbeam_multi_touch";
    private static final String PREF_FPS_COUNTER = "moonbeam_fps_counter";
    private static final String PREF_AUTO_ROTATE = "moonbeam_flip_with_phone"; // Its name in 0.1.16
    // Renamed when the default spot moved, so older saved spots reset once
    private static final String PREF_BUTTONS_X = "moonbeam_buttons_pos_x";
    private static final String PREF_BUTTONS_Y = "moonbeam_buttons_pos_y";
    // Size of the buttons when the position was saved (0 = the original 40 dp buttons)
    private static final String PREF_BUTTONS_SIZE = "moonbeam_buttons_size_dp";
    // Set once saved spots have been moved up by BUTTONS_RAISE_DP (0.1.3)
    private static final String PREF_BUTTONS_RAISED = "moonbeam_buttons_raised";
    private static final int BUTTONS_RAISE_DP = 16;
    // Mouse vs touch is Moonlight's own "touchscreen as trackpad" setting, so both stay in step
    static final String PREF_MOUSE_MODE = "checkbox_touchscreen_trackpad";

    static final int DEFAULT_MONITOR_COUNT = 3;
    static final int MAX_MONITOR_COUNT = 12; // Sunshine's shortcuts stop at F12

    // Windows virtual key codes
    private static final short VK_LSHIFT = 0xA0;
    private static final short VK_LCONTROL = 0xA2;
    private static final short VK_LMENU = 0xA4; // Alt
    private static final short VK_ESCAPE = 0x1B;
    private static final short VK_F1 = 0x70;

    private static final int BUTTON_DIAMETER_DP = 50;
    // Button column size before 0.1.2 (three 40 dp buttons) and now, for moving old saved spots
    private static final int OLD_BUTTON_DIAMETER_DP = 40;
    private static final int OLD_COLUMN_HEIGHT_DP = 160;
    private static final int DRAG_THRESHOLD_DP = 10;
    // Holding the menu button this long unlocks the buttons for moving, or locks them again
    private static final int HOLD_TO_UNLOCK_MS = 500;
    private static final float UNLOCKED_ALPHA = 0.5f;
    // A short swipe, or a quick flick, switches monitor; short enough to work near the screen edge
    private static final int SWIPE_THRESHOLD_DP = 24;
    private static final int FLICK_MIN_DISTANCE_DP = 10;
    private static final int FLICK_VELOCITY_DP_PER_S = 300;
    // Holding the monitor button this long brings the mouse cursor to the shown monitor;
    // holding the keyboard button this long shows or hides the on-screen gamepad
    private static final int HOLD_ACTION_MS = 1500;
    private static final long FOCUS_RETRY_MS = 10;
    private static final int FOCUS_MAX_TRIES = 200; // 2 seconds
    private static final int DESCRIPTION_COLOR = 0xFF9E9E9E;
    private static final int DIALOG_CORNER_DP = 12;
    private static final int DIALOG_BACKGROUND = 0xFF1C1C1C; // dark grey

    private final Game game;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View buttons;
    private View monitorButton;
    private android.widget.TextView fpsView;
    private MoonbeamBatteryView batteryView;
    private BroadcastReceiver batteryReceiver;
    // Sunshine's number (F-key) of the monitor being shown. The stream starts on the PC's
    // main display, whose number is set in Monitors > Main display.
    private int currentMonitor;
    private boolean monitorSwitchedThisSession;
    private KeyBoardLayoutController fullKeyboard;
    private AlertDialog currentDialog;
    private Toast currentToast;

    // Floating button drag state
    private float dragStartRawX, dragStartRawY, dragOffsetX, dragOffsetY;
    private boolean dragging;
    private boolean buttonsUnlocked = false; // locked at the start of every stream
    private boolean holdFired;
    private boolean movedWhileLocked;
    private View holdView;
    private final Runnable holdRunnable = this::toggleButtonsLock;

    // Monitor button swipe state
    private float swipeStartRawX, swipeStartRawY;
    private VelocityTracker swipeVelocity;
    private boolean centerCursorFired;
    private final Runnable centerCursorRunnable = this::centerCursor;

    // Keyboard button hold state
    private View keyboardButton;
    private float keyboardHoldStartRawX, keyboardHoldStartRawY;
    private boolean gamepadHoldFired;
    private final Runnable gamepadHoldRunnable = this::toggleGamepad;

    MoonbeamUi(Game game) {
        this.game = game;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(game);
        this.currentMonitor = getMainMonitor();
    }

    // ---------------------------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------------------------

    int getMonitorCount() {
        int count = prefs.getInt(PREF_MONITOR_COUNT, DEFAULT_MONITOR_COUNT);
        return Math.max(1, Math.min(MAX_MONITOR_COUNT, count));
    }

    int getMainMonitor() {
        int main = prefs.getInt(PREF_MAIN_MONITOR, 1);
        return Math.max(1, Math.min(getMonitorCount(), main));
    }

    /**
     * The order swipes go through, as Sunshine monitor numbers (e.g. 1, 3, 2). Sunshine
     * numbers follow Windows' display numbers, which needn't match where the screens sit.
     * Falls back to 1..count if the saved order doesn't fit the monitor count.
     */
    int[] getMonitorOrder() {
        int count = getMonitorCount();
        String saved = prefs.getString(PREF_MONITOR_ORDER, "");
        String[] parts = saved.isEmpty() ? new String[0] : saved.split(",");
        int[] order = new int[count];
        boolean valid = parts.length == count;
        boolean[] seen = new boolean[count + 1];
        for (int i = 0; valid && i < count; i++) {
            try {
                int n = Integer.parseInt(parts[i].trim());
                if (n < 1 || n > count || seen[n]) {
                    valid = false;
                }
                else {
                    seen[n] = true;
                    order[i] = n;
                }
            } catch (NumberFormatException e) {
                valid = false;
            }
        }
        if (!valid) {
            for (int i = 0; i < count; i++) {
                order[i] = i + 1;
            }
        }
        return order;
    }

    private static String orderText(int[] order, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            if (i > 0) {
                sb.append(" → ");
            }
            sb.append(order[i]);
        }
        return sb.toString();
    }

    boolean isMonitorButtonShown() {
        return prefs.getBoolean(PREF_MONITOR_BUTTON, true);
    }

    boolean isFullKeyboard() {
        return prefs.getBoolean(PREF_KEYBOARD_FULL, true);
    }

    boolean isTrackpadOriginal() {
        return prefs.getBoolean(PREF_TRACKPAD_ORIGINAL, false);
    }

    boolean isMultiTouch() {
        return prefs.getBoolean(PREF_MULTI_TOUCH, false);
    }

    boolean isFpsCounterEnabled() {
        return prefs.getBoolean(PREF_FPS_COUNTER, false);
    }

    /**
     * Whether the stream turns 180 degrees with the phone, even when Android's auto-rotate is off.
     * When this is off, phones stay on the default side (top of the phone to the right).
     * Static because Game sets its orientation before it creates this class.
     */
    static boolean isAutoRotateStream(android.content.Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_AUTO_ROTATE, true);
    }

    private void putBoolean(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    // ---------------------------------------------------------------------------------------
    // Floating buttons
    // ---------------------------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    void initButtons() {
        buttons = game.findViewById(R.id.moonbeamButtons);
        View menuButton = game.findViewById(R.id.floatingMenuButton);
        monitorButton = game.findViewById(R.id.monitorSwitchButton);
        keyboardButton = game.findViewById(R.id.keyboardToggleButton);
        if (buttons == null || menuButton == null || monitorButton == null || keyboardButton == null) {
            return;
        }

        menuButton.setOnTouchListener(this::onMenuButtonTouch);
        monitorButton.setOnTouchListener(this::onMonitorButtonTouch);
        // Hidden in Settings > Monitors: GONE, so the keyboard button moves up into its place
        monitorButton.setVisibility(isMonitorButtonShown() ? View.VISIBLE : View.GONE);
        keyboardButton.setOnClickListener(v -> toggleChosenKeyboard());
        keyboardButton.setOnTouchListener(this::onKeyboardButtonTouch);

        // FPS counter: bottom of the screen, lined up with the buttons' left edge.
        // Shown once the first reading arrives.
        fpsView = game.findViewById(R.id.moonbeamFps);

        // Phone battery, top right
        batteryView = game.findViewById(R.id.moonbeamBattery);
        if (batteryView != null) {
            batteryReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    updateBattery(intent);
                }
            };
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent sticky;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sticky = game.registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            }
            else {
                sticky = game.registerReceiver(batteryReceiver, filter);
            }
            updateBattery(sticky);
        }

        // Place the buttons where they were last left, and keep them on screen when the
        // stream area changes size (rotation, multi-window).
        View parent = (View) buttons.getParent();
        parent.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                restoreButtonPosition();
            }
        });
        buttons.post(this::restoreButtonPosition);

        // Stop Android's edge-swipe back gesture from taking swipes that start on the buttons
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            buttons.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    v.setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, r - l, b - t))));
        }
    }

    private void updateBattery(Intent intent) {
        if (intent == null || batteryView == null) {
            return;
        }
        batteryView.setCharging(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0) {
            batteryView.setLevel(Math.round(level * 100f / scale));
        }
    }

    /** Called from Game.onDestroy(). */
    void release() {
        handler.removeCallbacks(centerCursorRunnable);
        handler.removeCallbacks(gamepadHoldRunnable);
        if (batteryReceiver != null) {
            try {
                game.unregisterReceiver(batteryReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            batteryReceiver = null;
        }
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                game.getResources().getDisplayMetrics());
    }

    private float maxButtonsX() {
        View parent = (View) buttons.getParent();
        return Math.max(0, parent.getWidth() - buttons.getWidth());
    }

    private float maxButtonsY() {
        View parent = (View) buttons.getParent();
        return Math.max(0, parent.getHeight() - buttons.getHeight());
    }

    private void restoreButtonPosition() {
        if (buttons == null) {
            return;
        }
        // Stored as fractions of the free space so the spot survives rotation
        float fx = prefs.getFloat(PREF_BUTTONS_X, -1f);
        float fy = prefs.getFloat(PREF_BUTTONS_Y, -1f);
        View parent = (View) buttons.getParent();
        if (fx >= 0 && fy >= 0 && prefs.getInt(PREF_BUTTONS_SIZE, 0) != BUTTON_DIAMETER_DP &&
                parent.getWidth() > 0 && buttons.getWidth() > 0) {
            // Saved with the old 40 dp buttons: keep the column's right edge and top where they
            // were, so the bigger buttons grow left and down
            float oldX = fx * Math.max(0, parent.getWidth() - dp(OLD_BUTTON_DIAMETER_DP));
            float oldY = fy * Math.max(0, parent.getHeight() - dp(OLD_COLUMN_HEIGHT_DP));
            float newX = Math.max(0, Math.min(maxButtonsX(), oldX - dp(BUTTON_DIAMETER_DP - OLD_BUTTON_DIAMETER_DP)));
            float newY = Math.max(0, Math.min(maxButtonsY(), oldY));
            buttons.setX(newX);
            buttons.setY(newY);
            saveButtonPosition();
            return;
        }
        if (fx < 0 || fy < 0) {
            // First run: top left, with the column's right edge 80 dp in, close to the top
            buttons.setX(Math.min(dp(80 - BUTTON_DIAMETER_DP), maxButtonsX()));
            buttons.setY(Math.min(dp(8), maxButtonsY()));
        }
        else {
            buttons.setX(Math.min(1f, fx) * maxButtonsX());
            buttons.setY(Math.min(1f, fy) * maxButtonsY());
            if (!prefs.getBoolean(PREF_BUTTONS_RAISED, false) && maxButtonsY() > 0) {
                // Spots saved before 0.1.3 move up once, like the new default
                buttons.setY(Math.max(0, buttons.getY() - dp(BUTTONS_RAISE_DP)));
                saveButtonPosition();
            }
        }
    }

    /** Shows or hides the monitor button, keeping the menu button where it is. */
    private void setMonitorButtonShown(boolean shown) {
        putBoolean(PREF_MONITOR_BUTTON, shown);
        if (buttons == null || monitorButton == null) {
            return;
        }
        int visibility = shown ? View.VISIBLE : View.GONE;
        if (monitorButton.getVisibility() == visibility) {
            return;
        }
        // The spot is saved as a fraction of the free space, which depends on the column's
        // height, so save it again once the column has its new height
        buttons.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (b - t == ob - ot) {
                    return;
                }
                v.removeOnLayoutChangeListener(this);
                // The taller column may no longer fit where the shorter one was
                v.setY(Math.min(v.getY(), maxButtonsY()));
                saveButtonPosition();
            }
        });
        monitorButton.setVisibility(visibility);
    }

    /** Called about once a second with the rendered frame rate while the counter is on. */
    void showFps(float renderedFps) {
        if (fpsView == null || !isFpsCounterEnabled() || buttons.getVisibility() != View.VISIBLE) {
            return;
        }
        fpsView.setText(game.getString(R.string.moonbeam_fps, Math.round(renderedFps)));
        fpsView.setVisibility(View.VISIBLE);
    }

    private void saveButtonPosition() {
        float maxX = maxButtonsX();
        float maxY = maxButtonsY();
        prefs.edit()
                .putFloat(PREF_BUTTONS_X, maxX > 0 ? buttons.getX() / maxX : 0f)
                .putFloat(PREF_BUTTONS_Y, maxY > 0 ? buttons.getY() / maxY : 0f)
                .putInt(PREF_BUTTONS_SIZE, BUTTON_DIAMETER_DP)
                .putBoolean(PREF_BUTTONS_RAISED, true)
                .apply();
    }

    /**
     * Tap: options menu. Hold: unlock the buttons so a drag moves them (they turn
     * half-transparent); hold again to lock them. They start locked every stream.
     */
    private boolean onMenuButtonTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragStartRawX = event.getRawX();
                dragStartRawY = event.getRawY();
                dragOffsetX = buttons.getX() - event.getRawX();
                dragOffsetY = buttons.getY() - event.getRawY();
                dragging = false;
                holdFired = false;
                movedWhileLocked = false;
                holdView = view;
                handler.postDelayed(holdRunnable, HOLD_TO_UNLOCK_MS);
                view.setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE: {
                boolean moved = Math.abs(event.getRawX() - dragStartRawX) > dp(DRAG_THRESHOLD_DP) ||
                        Math.abs(event.getRawY() - dragStartRawY) > dp(DRAG_THRESHOLD_DP);
                if (moved && !holdFired) {
                    // Moving the finger isn't a hold
                    handler.removeCallbacks(holdRunnable);
                    view.setPressed(false);
                    if (buttonsUnlocked) {
                        dragging = true;
                    }
                    else {
                        movedWhileLocked = true;
                    }
                }
                if (dragging) {
                    // The other buttons are in the same column, so they move too
                    float x = Math.max(0, Math.min(maxButtonsX(), event.getRawX() + dragOffsetX));
                    float y = Math.max(0, Math.min(maxButtonsY(), event.getRawY() + dragOffsetY));
                    buttons.setX(x);
                    buttons.setY(y);
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(holdRunnable);
                view.setPressed(false);
                if (dragging) {
                    saveButtonPosition();
                }
                else if (!holdFired && !movedWhileLocked) {
                    showMenu();
                }
                dragging = false;
                return true;

            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(holdRunnable);
                view.setPressed(false);
                if (dragging) {
                    saveButtonPosition();
                }
                dragging = false;
                return true;

            default:
                return false;
        }
    }

    private void toggleButtonsLock() {
        holdFired = true;
        buttonsUnlocked = !buttonsUnlocked;
        buttons.setAlpha(buttonsUnlocked ? UNLOCKED_ALPHA : 1f);
        if (holdView != null) {
            holdView.setPressed(false);
            holdView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        }
        showToast(game.getString(buttonsUnlocked ?
                R.string.moonbeam_buttons_unlocked : R.string.moonbeam_buttons_locked));
    }

    /**
     * Swipe or flick sideways: next or previous monitor. Hold still for 1.5 seconds: bring the
     * mouse cursor to the middle of the monitor being shown.
     */
    private boolean onMonitorButtonTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                swipeStartRawX = event.getRawX();
                swipeStartRawY = event.getRawY();
                if (swipeVelocity != null) {
                    swipeVelocity.recycle();
                }
                swipeVelocity = VelocityTracker.obtain();
                trackSwipe(event);
                centerCursorFired = false;
                handler.removeCallbacks(centerCursorRunnable);
                handler.postDelayed(centerCursorRunnable, HOLD_ACTION_MS);
                view.setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                trackSwipe(event);
                if (Math.abs(event.getRawX() - swipeStartRawX) > dp(DRAG_THRESHOLD_DP) ||
                        Math.abs(event.getRawY() - swipeStartRawY) > dp(DRAG_THRESHOLD_DP)) {
                    // Moving the finger isn't a hold
                    handler.removeCallbacks(centerCursorRunnable);
                }
                return true;

            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(centerCursorRunnable);
                view.setPressed(false);
                trackSwipe(event);
                // A tap does nothing: only a sideways swipe past the threshold, or a quick
                // sideways flick, switches
                float dx = event.getRawX() - swipeStartRawX;
                float dy = event.getRawY() - swipeStartRawY;
                float vx = 0;
                if (swipeVelocity != null) {
                    swipeVelocity.computeCurrentVelocity(1000);
                    vx = swipeVelocity.getXVelocity();
                    swipeVelocity.recycle();
                    swipeVelocity = null;
                }
                boolean sideways = Math.abs(dx) > Math.abs(dy);
                boolean swiped = Math.abs(dx) >= dp(SWIPE_THRESHOLD_DP);
                boolean flicked = Math.abs(dx) >= dp(FLICK_MIN_DISTANCE_DP) &&
                        Math.abs(vx) >= dp(FLICK_VELOCITY_DP_PER_S) && Math.signum(vx) == Math.signum(dx);
                if (!centerCursorFired && sideways && (swiped || flicked)) {
                    switchMonitor(dx > 0 ? 1 : -1);
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(centerCursorRunnable);
                view.setPressed(false);
                if (swipeVelocity != null) {
                    swipeVelocity.recycle();
                    swipeVelocity = null;
                }
                return true;

            default:
                return false;
        }
    }

    private void centerCursor() {
        centerCursorFired = true;
        if (!game.centerMoonbeamCursor()) {
            return;
        }
        monitorButton.setPressed(false);
        monitorButton.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        showToast(game.getString(R.string.moonbeam_cursor_centered));
    }

    /** Tap: show or hide the keyboard. Hold still for 1.5 seconds: show or hide the gamepad. */
    private boolean onKeyboardButtonTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                keyboardHoldStartRawX = event.getRawX();
                keyboardHoldStartRawY = event.getRawY();
                gamepadHoldFired = false;
                handler.removeCallbacks(gamepadHoldRunnable);
                handler.postDelayed(gamepadHoldRunnable, HOLD_ACTION_MS);
                view.setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (Math.abs(event.getRawX() - keyboardHoldStartRawX) > dp(DRAG_THRESHOLD_DP) ||
                        Math.abs(event.getRawY() - keyboardHoldStartRawY) > dp(DRAG_THRESHOLD_DP)) {
                    // Moving the finger isn't a hold
                    handler.removeCallbacks(gamepadHoldRunnable);
                }
                return true;

            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(gamepadHoldRunnable);
                view.setPressed(false);
                boolean inside = event.getX() >= 0 && event.getX() < view.getWidth() &&
                        event.getY() >= 0 && event.getY() < view.getHeight();
                if (!gamepadHoldFired && inside) {
                    view.performClick();
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(gamepadHoldRunnable);
                view.setPressed(false);
                return true;

            default:
                return false;
        }
    }

    private void toggleGamepad() {
        gamepadHoldFired = true;
        keyboardButton.setPressed(false);
        keyboardButton.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        if (game.toggleMoonbeamGamepad() && fullKeyboard != null && fullKeyboard.isKeyboardVisible()) {
            // They share the bottom half of the screen
            fullKeyboard.hide();
        }
    }

    private void trackSwipe(MotionEvent event) {
        if (swipeVelocity != null) {
            // Track in screen coordinates: the event's own are relative to the button
            MotionEvent copy = MotionEvent.obtain(event);
            copy.setLocation(event.getRawX(), event.getRawY());
            swipeVelocity.addMovement(copy);
            copy.recycle();
        }
    }

    // ---------------------------------------------------------------------------------------
    // Monitor switching
    // ---------------------------------------------------------------------------------------

    /**
     * Sunshine has no next/previous monitor command, only Ctrl+Alt+Shift+F1..F12 to jump
     * straight to a monitor, so we keep our own count and send the matching F-key.
     */
    private void switchMonitor(int direction) {
        int[] order = getMonitorOrder();
        int count = order.length;
        int position = -1;
        for (int i = 0; i < count; i++) {
            if (order[i] == currentMonitor) {
                position = i;
            }
        }
        if (position < 0) {
            currentMonitor = getMainMonitor();
            for (int i = 0; i < count; i++) {
                if (order[i] == currentMonitor) {
                    position = i;
                }
            }
        }
        // Next or previous in the swipe order, wrapping round at either end
        position = ((position + direction) % count + count) % count;
        currentMonitor = order[position];
        monitorSwitchedThisSession = true;

        game.sendKeyCombo(new short[]{VK_LCONTROL, VK_LMENU, VK_LSHIFT, (short) (VK_F1 + currentMonitor - 1)});
        showToast(game.getString(R.string.moonbeam_monitor_toast, currentMonitor));
    }

    private void showToast(String text) {
        if (currentToast != null) {
            currentToast.cancel();
        }
        currentToast = Toast.makeText(game, text, Toast.LENGTH_SHORT);
        currentToast.show();
    }

    // ---------------------------------------------------------------------------------------
    // Menus
    // ---------------------------------------------------------------------------------------

    private interface Action {
        void run();
    }

    private interface Choice {
        void onChosen(int index);
    }

    /**
     * Shows a Moonbeam dialog. Android's back button closes it and runs onBack: in a
     * submenu that goes up a level; in the options menu nothing more happens.
     */
    private void showDialog(AlertDialog.Builder builder, Action onBack) {
        dismissDialog();
        game.setMoonbeamNavigationShown(true);

        AlertDialog dialog = builder.create();
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                    currentDialog = null;
                    d.dismiss();
                    onBack.run();
                }
                return true;
            }
            return false;
        });
        dialog.setOnDismissListener(this::onDialogDismissed);

        currentDialog = dialog;
        dialog.show();
        roundCorners(dialog);
    }

    /** Dark grey background with slightly rounded corners, keeping the dialog's margins. */
    private void roundCorners(AlertDialog dialog) {
        if (dialog.getWindow() == null) {
            return;
        }
        GradientDrawable background = new GradientDrawable();
        background.setColor(DIALOG_BACKGROUND);
        background.setCornerRadius(dp(DIALOG_CORNER_DP));
        dialog.getWindow().setBackgroundDrawable(new InsetDrawable(background, dp(16)));
    }

    private static String header(String text) {
        return text.toUpperCase(Locale.getDefault());
    }

    /** A plain list of actions. */
    private void showList(String title, String[] labels, Action[] actions, Action onBack) {
        showDialog(new AlertDialog.Builder(game)
                .setTitle(header(title))
                .setItems(labels, (d, which) -> {
                    // Mark this dialog as finished before running, so an action that
                    // opens another dialog keeps the navigation bar up
                    currentDialog = null;
                    actions[which].run();
                }), onBack);
    }

    /** A list of options with the current one selected. Picking one applies it and goes back. */
    private void showChoice(String title, CharSequence[] options, int selected, Choice choice, Action back) {
        showDialog(new AlertDialog.Builder(game)
                .setTitle(header(title))
                .setSingleChoiceItems(options, selected, (d, which) -> {
                    currentDialog = null;
                    d.dismiss();
                    choice.onChosen(which);
                    back.run();
                }), back);
    }

    /** An option name with a short, smaller grey description on the line below. */
    private CharSequence option(int nameRes, int descriptionRes) {
        SpannableStringBuilder text = new SpannableStringBuilder(game.getString(nameRes));
        text.append('\n');
        int start = text.length();
        text.append(game.getString(descriptionRes));
        text.setSpan(new RelativeSizeSpan(0.8f), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(DESCRIPTION_COLOR), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    private void onDialogDismissed(DialogInterface dialog) {
        if (currentDialog == dialog) {
            currentDialog = null;
        }
        // Hide the navigation bar again once no Moonbeam dialog is open
        handler.post(() -> {
            if (currentDialog == null) {
                game.setMoonbeamNavigationShown(false);
            }
        });
    }

    private void dismissDialog() {
        if (currentDialog != null) {
            AlertDialog d = currentDialog;
            currentDialog = null;
            d.dismiss();
        }
    }

    /** One menu row: optional icon, label, optional outlined value, and what tapping it does. */
    private static final class Row {
        final int icon;
        final String label;
        final String value;
        final Action action;

        Row(int icon, String label, String value, Action action) {
            this.icon = icon;
            this.label = label;
            this.value = value;
            this.action = action;
        }
    }

    /**
     * A list of rows. Icons are part of the row (tapping anywhere on the row selects it). A
     * value is drawn with a small outline to show it can be tapped to change.
     */
    private void showRows(String title, View customTitle, Row[] rows, Action onBack) {
        BaseAdapter adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return rows.length;
            }

            @Override
            public Object getItem(int position) {
                return rows[position];
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                return buildRow(parent, rows[position]);
            }
        };

        AlertDialog.Builder builder = new AlertDialog.Builder(game)
                .setAdapter(adapter, (d, which) -> {
                    // Mark this dialog as finished before running, so an action that
                    // opens another dialog keeps the navigation bar up
                    currentDialog = null;
                    rows[which].action.run();
                });
        if (customTitle != null) {
            builder.setCustomTitle(customTitle);
        }
        else {
            builder.setTitle(header(title));
        }
        showDialog(builder, onBack);
    }

    private View buildRow(ViewGroup parent, Row row) {
        android.content.Context context = parent.getContext();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setMinimumHeight(dp(48));
        layout.setPadding(dp(24), 0, dp(24), 0);

        TextView label = new TextView(context);
        label.setText(row.label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        int textColor = label.getCurrentTextColor();

        if (row.icon != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(row.icon);
            icon.setColorFilter(textColor);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(22), dp(22));
            iconParams.rightMargin = dp(16);
            layout.addView(icon, iconParams);
        }
        layout.addView(label);

        if (row.value != null) {
            TextView value = new TextView(context);
            value.setText(row.value);
            value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            value.setPadding(dp(10), dp(4), dp(10), dp(4));
            GradientDrawable outline = new GradientDrawable();
            outline.setCornerRadius(dp(6));
            outline.setStroke(dp(1), value.getCurrentTextColor());
            value.setBackground(outline);
            LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            valueParams.leftMargin = dp(8);
            layout.addView(value, valueParams);
        }
        return layout;
    }

    void showMenu() {
        showRows(null, buildOptionsTitle(), new Row[]{
                new Row(R.drawable.ic_moonbeam_settings,
                        game.getString(R.string.moonbeam_menu_settings), null, this::showSettings),
                new Row(R.drawable.ic_moonbeam_task_manager,
                        game.getString(R.string.moonbeam_settings_task_manager), null,
                        () -> runWithGameFocus(() ->
                                game.sendKeyCombo(new short[]{VK_LCONTROL, VK_LSHIFT, VK_ESCAPE}))),
                new Row(R.drawable.ic_moonbeam_minimize,
                        game.getString(R.string.moonbeam_menu_minimize), null,
                        game::finish), // Moonlight's usual back behaviour: stream stops, game keeps running
                new Row(R.drawable.ic_moonbeam_close,
                        game.getString(R.string.moonbeam_menu_disconnect), null, this::confirmDisconnect),
        }, () -> {
            // Back just closes the options menu; Disconnect and Minimize are menu items
        });
    }

    /**
     * "OPTIONS" heading with outlined Mouse and Touch buttons below it. The active mode is
     * shown normally and the other greyed out; tapping the greyed one switches to it.
     */
    private View buildOptionsTitle() {
        LinearLayout column = new LinearLayout(game);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24), dp(20), dp(24), dp(4));

        TextView title = new TextView(game);
        title.setText(R.string.moonbeam_menu_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        column.addView(title);

        LinearLayout row = new LinearLayout(game);
        row.setOrientation(LinearLayout.HORIZONTAL);
        // Each button takes a quarter of the width (half their earlier size)
        row.setWeightSum(4);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(16);
        column.addView(row, rowParams);

        TextView mouse = buildModeButton(R.string.moonbeam_mode_mouse);
        TextView touch = buildModeButton(R.string.moonbeam_mode_touch);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        left.rightMargin = dp(6);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        right.leftMargin = dp(6);
        row.addView(mouse, left);
        row.addView(touch, right);

        Runnable refresh = () -> {
            boolean mouseMode = game.isMoonbeamMouseMode();
            mouse.setAlpha(mouseMode ? 1f : 0.35f);
            touch.setAlpha(mouseMode ? 0.35f : 1f);
        };
        mouse.setOnClickListener(v -> {
            if (!game.isMoonbeamMouseMode()) {
                setMouseMode(true);
                refresh.run();
            }
        });
        touch.setOnClickListener(v -> {
            if (game.isMoonbeamMouseMode()) {
                setMouseMode(false);
                refresh.run();
            }
        });
        refresh.run();
        return column;
    }

    private TextView buildModeButton(int textRes) {
        TextView button = new TextView(game);
        button.setText(textRes);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        button.setPadding(dp(8), dp(10), dp(8), dp(10));
        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(dp(8));
        outline.setStroke(dp(1), button.getCurrentTextColor());
        button.setBackground(outline);
        button.setClickable(true);
        return button;
    }

    private void showSettings() {
        String keyboard = game.getString(isFullKeyboard() ?
                R.string.moonbeam_keyboard_full : R.string.moonbeam_keyboard_soft);
        String trackpad = game.getString(isTrackpadOriginal() ?
                R.string.moonbeam_trackpad_original : R.string.moonbeam_trackpad_natural);
        String touch = game.getString(isMultiTouch() ?
                R.string.moonbeam_touch_multi : R.string.moonbeam_touch_absolute);

        showRows(game.getString(R.string.moonbeam_settings_title), null, new Row[]{
                new Row(0, game.getString(R.string.moonbeam_label_monitors),
                        game.getString(R.string.moonbeam_value_setup), this::showMonitors),
                new Row(0, game.getString(R.string.moonbeam_label_keyboard), keyboard, this::pickKeyboardType),
                new Row(0, game.getString(R.string.moonbeam_label_trackpad), trackpad, this::pickTrackpad),
                new Row(0, game.getString(R.string.moonbeam_label_touch), touch, this::pickTouchscreenMode),
                new Row(0, game.getString(R.string.moonbeam_label_fps),
                        game.getString(isFpsCounterEnabled() ? R.string.moonbeam_value_on : R.string.moonbeam_value_off),
                        () -> {
                            boolean enabled = !isFpsCounterEnabled();
                            putBoolean(PREF_FPS_COUNTER, enabled);
                            game.setMoonbeamFpsCounter(enabled);
                            if (!enabled && fpsView != null) {
                                fpsView.setVisibility(View.GONE);
                            }
                            showSettings();
                        }),
                new Row(0, game.getString(R.string.moonbeam_label_auto_rotate),
                        game.getString(isAutoRotateStream(game) ? R.string.moonbeam_value_on : R.string.moonbeam_value_off),
                        () -> {
                            putBoolean(PREF_AUTO_ROTATE, !isAutoRotateStream(game));
                            game.setPreferredOrientationForCurrentDisplay();
                            showSettings();
                        }),
        }, this::showMenu);
    }

    private void pickKeyboardType() {
        showChoice(game.getString(R.string.moonbeam_choose_keyboard_type),
                new CharSequence[]{
                        option(R.string.moonbeam_keyboard_full, R.string.moonbeam_keyboard_full_desc),
                        option(R.string.moonbeam_keyboard_soft, R.string.moonbeam_keyboard_soft_desc),
                },
                isFullKeyboard() ? 0 : 1,
                which -> {
                    boolean full = which == 0;
                    if (full != isFullKeyboard() && fullKeyboard != null && fullKeyboard.isKeyboardVisible()) {
                        // Hide the full keyboard before switching away from it
                        fullKeyboard.hide();
                    }
                    putBoolean(PREF_KEYBOARD_FULL, full);
                },
                this::showSettings);
    }

    private void pickTrackpad() {
        showChoice(game.getString(R.string.moonbeam_choose_trackpad),
                new CharSequence[]{
                        option(R.string.moonbeam_trackpad_natural, R.string.moonbeam_trackpad_natural_desc),
                        option(R.string.moonbeam_trackpad_original, R.string.moonbeam_trackpad_original_desc),
                },
                isTrackpadOriginal() ? 1 : 0,
                which -> {
                    putBoolean(PREF_TRACKPAD_ORIGINAL, which == 1);
                    game.applyMoonbeamTouchMode();
                },
                this::showSettings);
    }

    private void pickTouchscreenMode() {
        showChoice(game.getString(R.string.moonbeam_choose_touchscreen),
                new CharSequence[]{
                        option(R.string.moonbeam_touch_absolute, R.string.moonbeam_touch_absolute_desc),
                        option(R.string.moonbeam_touch_multi, R.string.moonbeam_touch_multi_desc),
                },
                isMultiTouch() ? 1 : 0,
                which -> {
                    putBoolean(PREF_MULTI_TOUCH, which == 1);
                    game.applyMoonbeamTouchMode();
                },
                this::showSettings);
    }

    private void showMonitors() {
        showRows(game.getString(R.string.moonbeam_monitors_title), null, new Row[]{
                new Row(0, game.getString(R.string.moonbeam_monitors_count),
                        String.valueOf(getMonitorCount()), this::pickMonitorCount),
                new Row(0, game.getString(R.string.moonbeam_monitors_main),
                        String.valueOf(getMainMonitor()), this::pickMainMonitor),
                new Row(0, game.getString(R.string.moonbeam_monitors_order),
                        orderText(getMonitorOrder(), getMonitorCount()),
                        () -> pickMonitorOrder(new int[getMonitorCount()], 0)),
                new Row(0, game.getString(R.string.moonbeam_monitors_button),
                        game.getString(isMonitorButtonShown() ?
                                R.string.moonbeam_value_shown : R.string.moonbeam_value_hidden),
                        () -> {
                            setMonitorButtonShown(!isMonitorButtonShown());
                            showMonitors();
                        }),
        }, this::showSettings);
    }

    private CharSequence[] numberOptions(int max) {
        CharSequence[] options = new CharSequence[max];
        for (int i = 0; i < max; i++) {
            options[i] = String.valueOf(i + 1);
        }
        return options;
    }

    private void pickMonitorCount() {
        showChoice(game.getString(R.string.moonbeam_pick_monitor_count), numberOptions(MAX_MONITOR_COUNT),
                getMonitorCount() - 1,
                which -> {
                    int count = which + 1;
                    if (count != getMonitorCount()) {
                        // A new count needs a new swipe order
                        prefs.edit().putInt(PREF_MONITOR_COUNT, count).remove(PREF_MONITOR_ORDER).apply();
                    }
                    if (currentMonitor > count) {
                        currentMonitor = getMainMonitor();
                    }
                },
                this::showMonitors);
    }

    private void pickMainMonitor() {
        showChoice(game.getString(R.string.moonbeam_pick_main_monitor), numberOptions(getMonitorCount()),
                getMainMonitor() - 1,
                which -> {
                    prefs.edit().putInt(PREF_MAIN_MONITOR, which + 1).apply();
                    // The stream starts on the main display, so if nothing has been
                    // switched yet we are still on it
                    if (!monitorSwitchedThisSession) {
                        currentMonitor = which + 1;
                    }
                },
                this::showMonitors);
    }

    /**
     * Swipe order: pick the monitors one at a time in the order a right swipe should go
     * through them. The last one is filled in automatically. Back cancels without saving.
     */
    private void pickMonitorOrder(int[] chosen, int picked) {
        int count = chosen.length;
        if (picked == count - 1) {
            // Only one left: add it and save
            for (int n = 1; n <= count; n++) {
                boolean used = false;
                for (int i = 0; i < picked; i++) {
                    used |= chosen[i] == n;
                }
                if (!used) {
                    chosen[picked] = n;
                }
            }
            StringBuilder saved = new StringBuilder();
            for (int i = 0; i < count; i++) {
                if (i > 0) {
                    saved.append(',');
                }
                saved.append(chosen[i]);
            }
            prefs.edit().putString(PREF_MONITOR_ORDER, saved.toString()).apply();
            showMonitors();
            return;
        }

        int remaining = count - picked;
        CharSequence[] labels = new CharSequence[remaining];
        int[] numbers = new int[remaining];
        int k = 0;
        for (int n = 1; n <= count; n++) {
            boolean used = false;
            for (int i = 0; i < picked; i++) {
                used |= chosen[i] == n;
            }
            if (!used) {
                numbers[k] = n;
                labels[k] = game.getString(R.string.moonbeam_monitor_toast, n);
                k++;
            }
        }

        String title = picked == 0 ?
                game.getString(R.string.moonbeam_order_first) :
                game.getString(R.string.moonbeam_order_next, orderText(chosen, picked));
        showChoice(title, labels, -1,
                which -> chosen[picked] = numbers[which],
                () -> {
                    if (chosen[picked] != 0) {
                        pickMonitorOrder(chosen, picked + 1);
                    }
                    else {
                        // Back pressed: cancel
                        showMonitors();
                    }
                });
    }

    private void setMouseMode(boolean mouse) {
        putBoolean(PREF_MOUSE_MODE, mouse);
        game.setMoonbeamMouseMode(mouse);
    }

    // ---------------------------------------------------------------------------------------
    // Disconnect
    // ---------------------------------------------------------------------------------------

    void confirmDisconnect() {
        dismissDialog();
        // Hide the navigation bar first and keep it hidden while the warning is up, so the
        // warning doesn't shift sideways when the bar hides itself
        game.hideMoonbeamNavigationNow();
        AlertDialog dialog = new AlertDialog.Builder(game)
                .setTitle(header(game.getString(R.string.moonbeam_disconnect_title)))
                .setMessage(R.string.moonbeam_disconnect_message)
                .setPositiveButton(R.string.moonbeam_disconnect_yes, (d, w) -> game.disconnectAndQuit())
                .setNegativeButton(R.string.moonbeam_cancel, null)
                .create();
        showWithoutNavigationBar(dialog);
        roundCorners(dialog);
    }

    /**
     * Shows a dialog without bringing back the system bars. The window starts unfocusable
     * (focus is what makes Android show them), takes the stream's full-screen flags, then
     * becomes focusable so its buttons work.
     */
    @SuppressWarnings("deprecation")
    private void showWithoutNavigationBar(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            dialog.show();
            return;
        }
        window.setFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Lay out over the camera cutout like the stream does, so the dialog is centred
            // on the same middle as the video instead of the space beside the cutout
            WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.layoutInDisplayCutoutMode = game.getWindow().getAttributes().layoutInDisplayCutoutMode;
            window.setAttributes(attrs);
        }
        dialog.show();
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    }

    // ---------------------------------------------------------------------------------------
    // Keyboards
    // ---------------------------------------------------------------------------------------

    /** Shows or hides the keyboard picked in Settings (keyboard button and three-finger tap). */
    void toggleChosenKeyboard() {
        if (!isFullKeyboard()) {
            game.toggleKeyboard();
            return;
        }

        if (fullKeyboard == null) {
            ViewGroup parent = (ViewGroup) buttons.getParent();
            fullKeyboard = new KeyBoardLayoutController((FrameLayout) parent, game, game::sendOnScreenKeyboardKey);
            fullKeyboard.refreshLayout();
            fullKeyboard.show();
            buttons.bringToFront();
            return;
        }
        fullKeyboard.toggleVisibility();
    }

    /** Hide the buttons and keyboard in picture-in-picture, where they can't be used. */
    void setInPictureInPicture(boolean inPip) {
        if (buttons != null) {
            buttons.setVisibility(inPip ? View.GONE : View.VISIBLE);
        }
        if (batteryView != null) {
            batteryView.setVisibility(inPip ? View.GONE : View.VISIBLE);
        }
        if (fpsView != null && inPip) {
            // Comes back with the next reading after PiP
            fpsView.setVisibility(View.GONE);
        }
        if (inPip) {
            handler.removeCallbacks(centerCursorRunnable);
            handler.removeCallbacks(gamepadHoldRunnable);
            dismissDialog();
            if (fullKeyboard != null && fullKeyboard.isKeyboardVisible()) {
                fullKeyboard.hide();
            }
        }
    }

    void onConfigurationChanged() {
        if (fullKeyboard != null) {
            // Resize to the new screen; the view keeps its shown/hidden state
            fullKeyboard.refreshLayout();
            buttons.bringToFront();
        }
    }

    /** Runs once the stream window has focus again (needed for key combos after a menu closes). */
    private void runWithGameFocus(Runnable runnable) {
        runWithGameFocus(runnable, FOCUS_MAX_TRIES);
    }

    private void runWithGameFocus(Runnable runnable, int triesLeft) {
        if (game.isFinishing()) {
            return;
        }
        if (!game.hasWindowFocus() && triesLeft > 0) {
            handler.postDelayed(() -> runWithGameFocus(runnable, triesLeft - 1), FOCUS_RETRY_MS);
            return;
        }
        runnable.run();
    }
}
