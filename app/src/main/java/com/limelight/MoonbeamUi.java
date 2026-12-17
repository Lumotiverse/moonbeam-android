package com.limelight;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardLayoutController;

/**
 * Moonbeam's in-stream controls: the floating menu button, the monitor switch
 * button below it, the menu and its Settings submenu, and the full keyboard.
 *
 * Kept out of Game.java so that Moonlight's own code changes as little as possible.
 * The floating button, menu and keyboard are adapted from Artemis
 * (github.com/ClassicOldSong/moonlight-android), GPLv3.
 */
final class MoonbeamUi {
    // Settings (stored in the app's default SharedPreferences alongside Moonlight's)
    private static final String PREF_MONITOR_COUNT = "moonbeam_monitor_count";
    private static final String PREF_MAIN_MONITOR = "moonbeam_main_monitor";
    private static final String PREF_KEYBOARD_FULL = "moonbeam_keyboard_full";
    private static final String PREF_TRACKPAD_ORIGINAL = "moonbeam_trackpad_original";
    private static final String PREF_MULTI_TOUCH = "moonbeam_multi_touch";
    private static final String PREF_BUTTONS_X = "moonbeam_buttons_x";
    private static final String PREF_BUTTONS_Y = "moonbeam_buttons_y";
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

    private static final int DRAG_THRESHOLD_DP = 10;
    private static final int SWIPE_THRESHOLD_DP = 45;
    private static final long FOCUS_RETRY_MS = 10;
    private static final int FOCUS_MAX_TRIES = 200; // 2 seconds

    private final Game game;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View buttons;
    private int currentMonitor;
    private boolean monitorSwitchedThisSession;
    private KeyBoardLayoutController fullKeyboard;
    private AlertDialog currentDialog;
    private Toast currentToast;

    // Floating button drag state
    private float dragStartRawX, dragStartRawY, dragOffsetX, dragOffsetY;
    private boolean dragging;

    // Monitor button swipe state
    private float swipeStartRawX, swipeStartRawY;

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

    boolean isFullKeyboard() {
        return prefs.getBoolean(PREF_KEYBOARD_FULL, true);
    }

    boolean isTrackpadOriginal() {
        return prefs.getBoolean(PREF_TRACKPAD_ORIGINAL, false);
    }

    boolean isMultiTouch() {
        return prefs.getBoolean(PREF_MULTI_TOUCH, false);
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
        View monitorButton = game.findViewById(R.id.monitorSwitchButton);
        if (buttons == null || menuButton == null || monitorButton == null) {
            return;
        }

        menuButton.setOnTouchListener(this::onMenuButtonTouch);
        monitorButton.setOnTouchListener(this::onMonitorButtonTouch);

        // Place the buttons where they were last left, and keep them on screen when the
        // stream area changes size (rotation, multi-window).
        View parent = (View) buttons.getParent();
        parent.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) {
                restoreButtonPosition();
            }
        });
        buttons.post(this::restoreButtonPosition);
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
        if (fx < 0 || fy < 0) {
            // First run: top left, a little down from the edge
            buttons.setX(0);
            buttons.setY(Math.min(dp(24), maxButtonsY()));
            return;
        }
        buttons.setX(Math.min(1f, fx) * maxButtonsX());
        buttons.setY(Math.min(1f, fy) * maxButtonsY());
    }

    private void saveButtonPosition() {
        float maxX = maxButtonsX();
        float maxY = maxButtonsY();
        prefs.edit()
                .putFloat(PREF_BUTTONS_X, maxX > 0 ? buttons.getX() / maxX : 0f)
                .putFloat(PREF_BUTTONS_Y, maxY > 0 ? buttons.getY() / maxY : 0f)
                .apply();
    }

    private boolean onMenuButtonTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragStartRawX = event.getRawX();
                dragStartRawY = event.getRawY();
                dragOffsetX = buttons.getX() - event.getRawX();
                dragOffsetY = buttons.getY() - event.getRawY();
                dragging = false;
                view.setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!dragging && (Math.abs(event.getRawX() - dragStartRawX) > dp(DRAG_THRESHOLD_DP) ||
                        Math.abs(event.getRawY() - dragStartRawY) > dp(DRAG_THRESHOLD_DP))) {
                    dragging = true;
                    view.setPressed(false);
                }
                if (dragging) {
                    // The monitor button is in the same column, so it moves too
                    float x = Math.max(0, Math.min(maxButtonsX(), event.getRawX() + dragOffsetX));
                    float y = Math.max(0, Math.min(maxButtonsY(), event.getRawY() + dragOffsetY));
                    buttons.setX(x);
                    buttons.setY(y);
                }
                return true;

            case MotionEvent.ACTION_UP:
                view.setPressed(false);
                if (dragging) {
                    saveButtonPosition();
                }
                else {
                    showMenu();
                }
                dragging = false;
                return true;

            case MotionEvent.ACTION_CANCEL:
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

    private boolean onMonitorButtonTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                swipeStartRawX = event.getRawX();
                swipeStartRawY = event.getRawY();
                view.setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                return true;

            case MotionEvent.ACTION_UP: {
                view.setPressed(false);
                // A tap does nothing: only a sideways swipe past the threshold switches
                float dx = event.getRawX() - swipeStartRawX;
                float dy = event.getRawY() - swipeStartRawY;
                if (Math.abs(dx) >= dp(SWIPE_THRESHOLD_DP) && Math.abs(dx) > Math.abs(dy)) {
                    switchMonitor(dx > 0 ? 1 : -1);
                }
                return true;
            }

            case MotionEvent.ACTION_CANCEL:
                view.setPressed(false);
                return true;

            default:
                return false;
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
        int count = getMonitorCount();
        if (currentMonitor < 1 || currentMonitor > count) {
            currentMonitor = getMainMonitor();
        }
        // Wraps round: 1 -> 2 -> 3 -> 1 and 3 -> 2 -> 1 -> 3
        currentMonitor = ((currentMonitor - 1 + direction) % count + count) % count + 1;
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
    // Menu
    // ---------------------------------------------------------------------------------------

    private interface Action {
        void run();
    }

    private void showList(String title, String[] labels, Action[] actions) {
        dismissDialog();
        game.setMoonbeamNavigationShown(true);

        AlertDialog dialog = new AlertDialog.Builder(game)
                .setTitle(title)
                .setItems(labels, (d, which) -> {
                    // Mark this dialog as finished before running, so an action that
                    // opens another dialog keeps the navigation bar up
                    currentDialog = null;
                    actions[which].run();
                })
                .create();

        // Back in the menu closes it and asks to disconnect, like back during the stream
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                    currentDialog = null;
                    d.dismiss();
                    confirmDisconnect();
                }
                return true;
            }
            return false;
        });
        dialog.setOnDismissListener(this::onDialogDismissed);

        currentDialog = dialog;
        dialog.show();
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

    boolean isMenuOpen() {
        return currentDialog != null && currentDialog.isShowing();
    }

    void showMenu() {
        String mode = game.getString(game.isMoonbeamMouseMode() ?
                R.string.moonbeam_mode_mouse : R.string.moonbeam_mode_touch);

        showList(game.getString(R.string.moonbeam_menu_title),
                new String[]{
                        game.getString(R.string.moonbeam_menu_keyboard),
                        game.getString(R.string.moonbeam_menu_mouse_touch, mode),
                        game.getString(R.string.moonbeam_menu_settings),
                        game.getString(R.string.moonbeam_menu_minimize),
                        game.getString(R.string.moonbeam_menu_disconnect),
                },
                new Action[]{
                        () -> runWithGameFocus(this::toggleChosenKeyboard),
                        this::toggleMouseTouch,
                        this::showSettings,
                        game::finish, // Moonlight's usual back behaviour: stream stops, game keeps running
                        this::confirmDisconnect,
                });
    }

    private void showSettings() {
        String keyboard = game.getString(isFullKeyboard() ?
                R.string.moonbeam_keyboard_full : R.string.moonbeam_keyboard_soft);
        String trackpad = game.getString(isTrackpadOriginal() ?
                R.string.moonbeam_trackpad_original : R.string.moonbeam_trackpad_natural);
        String touch = game.getString(isMultiTouch() ?
                R.string.moonbeam_touch_multi : R.string.moonbeam_touch_absolute);

        showList(game.getString(R.string.moonbeam_settings_title),
                new String[]{
                        game.getString(R.string.moonbeam_settings_task_manager),
                        game.getString(R.string.moonbeam_settings_keyboard_type, keyboard),
                        game.getString(R.string.moonbeam_settings_trackpad, trackpad),
                        game.getString(R.string.moonbeam_settings_touchscreen, touch),
                        game.getString(R.string.moonbeam_settings_monitor_count, getMonitorCount()),
                        game.getString(R.string.moonbeam_settings_main_monitor, getMainMonitor()),
                },
                new Action[]{
                        () -> runWithGameFocus(() ->
                                game.sendKeyCombo(new short[]{VK_LCONTROL, VK_LSHIFT, VK_ESCAPE})),
                        () -> {
                            // Hide whichever keyboard is showing before switching type
                            if (fullKeyboard != null && fullKeyboard.isKeyboardVisible()) {
                                fullKeyboard.hide();
                            }
                            putBoolean(PREF_KEYBOARD_FULL, !isFullKeyboard());
                            showSettings();
                        },
                        () -> {
                            putBoolean(PREF_TRACKPAD_ORIGINAL, !isTrackpadOriginal());
                            game.applyMoonbeamTouchMode();
                            showSettings();
                        },
                        () -> {
                            putBoolean(PREF_MULTI_TOUCH, !isMultiTouch());
                            game.applyMoonbeamTouchMode();
                            showSettings();
                        },
                        this::pickMonitorCount,
                        this::pickMainMonitor,
                });
    }

    private void pickNumber(String title, int max, int current, NumberPicked picked) {
        String[] labels = new String[max];
        Action[] actions = new Action[max];
        for (int i = 0; i < max; i++) {
            final int value = i + 1;
            labels[i] = (value == current ? "✓ " : "    ") + value;
            actions[i] = () -> {
                picked.onPicked(value);
                showSettings();
            };
        }
        showList(title, labels, actions);
    }

    private interface NumberPicked {
        void onPicked(int value);
    }

    private void pickMonitorCount() {
        pickNumber(game.getString(R.string.moonbeam_pick_monitor_count), MAX_MONITOR_COUNT, getMonitorCount(),
                value -> {
                    prefs.edit().putInt(PREF_MONITOR_COUNT, value).apply();
                    if (currentMonitor > value) {
                        currentMonitor = getMainMonitor();
                    }
                });
    }

    private void pickMainMonitor() {
        pickNumber(game.getString(R.string.moonbeam_pick_main_monitor), getMonitorCount(), getMainMonitor(),
                value -> {
                    prefs.edit().putInt(PREF_MAIN_MONITOR, value).apply();
                    // The stream starts on the main display, so if nothing has been switched
                    // yet we are still on it
                    if (!monitorSwitchedThisSession) {
                        currentMonitor = value;
                    }
                });
    }

    private void toggleMouseTouch() {
        boolean mouse = !game.isMoonbeamMouseMode();
        putBoolean(PREF_MOUSE_MODE, mouse);
        game.setMoonbeamMouseMode(mouse);
        showToast(game.getString(R.string.moonbeam_mode_toast,
                game.getString(mouse ? R.string.moonbeam_mode_mouse : R.string.moonbeam_mode_touch)));
    }

    // ---------------------------------------------------------------------------------------
    // Disconnect
    // ---------------------------------------------------------------------------------------

    void confirmDisconnect() {
        dismissDialog();
        new AlertDialog.Builder(game)
                .setTitle(R.string.moonbeam_disconnect_title)
                .setMessage(R.string.moonbeam_disconnect_message)
                .setPositiveButton(R.string.moonbeam_disconnect_yes, (d, w) -> game.disconnectAndQuit())
                .setNegativeButton(R.string.moonbeam_cancel, null)
                .show();
    }

    // ---------------------------------------------------------------------------------------
    // Keyboards
    // ---------------------------------------------------------------------------------------

    /** Shows or hides the keyboard picked in Settings (menu item and three-finger tap). */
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
        if (inPip) {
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

    /** Runs once the stream window has focus again (needed for the soft keyboard and key combos). */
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
