package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.InputMethod;
import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.RequiresApi;

/**
 * phone_remote: what a phone asks for, done on the TV by the key helper (HomeKeyService). Android lets a helper press the
 * arrows and write in the field that has the keyboard since version 13; before that there is no phone remote.
 */
final class PhoneRemote {
    static final String ACTION = "com.gathin.tvhome.action.PHONE_REMOTE";

    private PhoneRemote() {
    }

    static boolean works(Context context) {
        return HomeKeyService.running != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && Config.current(context).extras.phoneRemote;
    }

    /** Lets the helper write, once, as it starts or as this is switched on. */
    static void prepare(HomeKeyService helper, Config config) {
        if (helper == null || !config.extras.phoneRemote || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        AccessibilityServiceInfo info = helper.getServiceInfo();
        if (info == null) return;
        info.flags |= AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR;
        // setServiceInfo() writes every flag again: the one for the remote's own keys has to go with it.
        if (config.keyFilter) info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        helper.setServiceInfo(info);
    }

    /** What Android calls a button of the phone's, or 0 for one that is not an action of its own. */
    static int action(String button) {
        switch (button) {
            case "up": return AccessibilityService.GLOBAL_ACTION_DPAD_UP;
            case "down": return AccessibilityService.GLOBAL_ACTION_DPAD_DOWN;
            case "left": return AccessibilityService.GLOBAL_ACTION_DPAD_LEFT;
            case "right": return AccessibilityService.GLOBAL_ACTION_DPAD_RIGHT;
            case "ok": return AccessibilityService.GLOBAL_ACTION_DPAD_CENTER;
            case "back": return AccessibilityService.GLOBAL_ACTION_BACK;
            case "home": return AccessibilityService.GLOBAL_ACTION_HOME;
            case "off": return AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN;
            default: return 0;
        }
    }

    static boolean press(Context context, String button) {
        HomeKeyService helper = HomeKeyService.running;
        if (!works(context) || helper == null || button == null) return false;
        int action = action(button);
        if (action != 0) {
            helper.forgetLink();   // as a button of the remote would
            return helper.performGlobalAction(action);
        }
        if (button.equals("enter")) return enter(helper);
        AudioManager audio = context.getSystemService(AudioManager.class);
        switch (button) {
            case "louder": audio.adjustVolume(AudioManager.ADJUST_RAISE, VolumeBar.flags()); return true;
            case "softer": audio.adjustVolume(AudioManager.ADJUST_LOWER, VolumeBar.flags()); return true;
            case "mute": audio.adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, VolumeBar.flags()); return true;
            case "play":
                for (int way : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    audio.dispatchMediaKeyEvent(new KeyEvent(way, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                }
                return true;
            default: return false;
        }
    }

    /** Writes where the TV's keyboard would: {@code erase} letters less before the cursor, and {@code text} there. */
    static boolean write(Context context, int erase, String text) {
        HomeKeyService helper = HomeKeyService.running;
        if (!works(context) || helper == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false;
        InputMethod.AccessibilityInputConnection field = field(helper);
        if (field == null) return false;
        if (erase > 0) {
            // The TV's keyboard may still hold the last word as its own, and what it holds is not erased: writing nothing ends that.
            field.commitText("", 1, null);
            field.deleteSurroundingText(erase, 0);
        }
        if (text != null && !text.isEmpty()) field.commitText(text, 1, null);
        return true;
    }

    /** Search, Next or whatever the field's own key does; a plain Enter for one that does not say. */
    private static boolean enter(HomeKeyService helper) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false;
        InputMethod.AccessibilityInputConnection field = field(helper);
        if (field == null) return false;
        EditorInfo about = helper.getInputMethod().getCurrentInputEditorInfo();
        int action = about == null ? EditorInfo.IME_ACTION_NONE : about.imeOptions & EditorInfo.IME_MASK_ACTION;
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            field.performEditorAction(action);
        } else {
            field.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            field.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
        return true;
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private static InputMethod.AccessibilityInputConnection field(HomeKeyService helper) {
        InputMethod input = helper.getInputMethod();
        return input == null || !input.getCurrentInputStarted() ? null : input.getCurrentInputConnection();
    }
}
