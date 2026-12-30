package app.hushgram.extension.instagram.misc;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import java.util.WeakHashMap;

public final class WindowSizing {
    private static final WeakHashMap<Activity, State> states = new WeakHashMap<>();
    private static final class State {
        int orientation;
        boolean adjusting;
        State(int orientation) { this.orientation = orientation; }
    }
    private WindowSizing() {}

    public static synchronized int requested(Activity activity, int orientation) {
        try {
            State state = states.get(activity);
            if (state != null && state.adjusting) return orientation;
            if (!activity.isInMultiWindowMode()) {
                if (state != null) state.orientation = orientation;
                return orientation;
            }
            if (state == null) states.put(activity, new State(orientation));
            else state.orientation = orientation;
            return ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        } catch (RuntimeException ignored) { return orientation; }
    }

    public static void changed(Activity activity, boolean windowed) {
        if (activity.getClass().getName().equals("com.instagram.mainactivity.InstagramMainActivity")) update(activity, windowed);
    }

    static synchronized void update(Activity activity, boolean windowed) {
        State state = states.get(activity);
        try {
            if (windowed) {
                if (state == null) {
                    state = new State(activity.getRequestedOrientation());
                    states.put(activity, state);
                }
                state.adjusting = true;
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            } else if (state != null) {
                state.adjusting = true;
                activity.setRequestedOrientation(state.orientation);
                states.remove(activity);
            }
        } catch (RuntimeException ignored) { states.remove(activity); }
        finally { if (state != null) state.adjusting = false; }
    }
}
