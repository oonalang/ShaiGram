package app.hushgram.extension.instagram.misc;

import android.app.Activity;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, manifest=Config.NONE)
public class WindowSizingTest {
    public static class Host extends Activity {
        boolean windowed;
        int orientation=14;
        @Override public boolean isInMultiWindowMode() { return windowed; }
        @Override public int getRequestedOrientation() { return orientation; }
        @Override public void setRequestedOrientation(int value) { orientation=WindowSizing.requested(this,value); }
        void enter() { windowed=true; WindowSizing.update(this,true); }
        void leave() { windowed=false; WindowSizing.update(this,false); }
    }
    @Test public void fullScreenKeepsNativeOrientation() {
        Host host=new Host(); host.setRequestedOrientation(1); assertEquals(1,host.orientation);
    }
    @Test public void enteringReleasesTheLockAndLeavingRestoresIt() {
        Host host=new Host(); host.enter(); assertEquals(-1,host.orientation); host.leave(); assertEquals(14,host.orientation);
    }
    @Test public void requestsDuringFloatingAreAppliedAfterLeaving() {
        Host host=new Host(); host.enter(); host.setRequestedOrientation(1); assertEquals(-1,host.orientation);
        host.leave(); assertEquals(1,host.orientation);
    }
    @Test public void duplicateCallbacksKeepTheOriginalRequest() {
        Host host=new Host(); host.enter(); WindowSizing.update(host,true); host.leave(); assertEquals(14,host.orientation);
    }
    @Test public void activitiesKeepSeparateRequests() {
        Host a=new Host(),b=new Host(); b.orientation=0; a.enter(); b.enter(); a.leave(); b.leave();
        assertEquals(14,a.orientation); assertEquals(0,b.orientation);
    }
    @Test public void aRequestBeforeTheCallbackIsRemembered() {
        Host host=new Host(); host.windowed=true; host.setRequestedOrientation(1); WindowSizing.update(host,true);
        host.leave(); assertEquals(1,host.orientation);
    }
    @Test public void aRequestDuringExitIsNotOverwritten() {
        Host host=new Host(); host.enter(); host.windowed=false; host.setRequestedOrientation(0);
        WindowSizing.update(host,false); assertEquals(0,host.orientation);
    }
}
