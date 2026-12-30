package app.hushgram.extension.instagram.direct;

import android.app.*;
import android.content.*;
import android.net.Uri;
import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import app.hushgram.extension.instagram.misc.NotificationGroups;
import app.hushgram.extension.instagram.settings.Settings;
import app.hushgram.extension.shared.SettingsContextRule;
import app.hushgram.extension.shared.settings.BaseSettings;
import app.hushgram.extension.shared.settings.PauseForTests;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30)
public class ChatBubbleLifetimeTest {
    public static class Host extends Activity { @Override public int getTaskId() { return 55; } }
    @Rule public final SettingsContextRule context = new SettingsContextRule();
    private static final String TAG="direct|1234;thread_id:555";
    private NotificationManager manager;
    private Activity bubble;
    private Intent forwarded;
    @Before public void setup() {
        MessagesLock.resetForTests();
        Settings.LOCK_MESSAGES.resetToDefault(); Settings.LOCKED_CHATS.resetToDefault(); Settings.HIDDEN_CHATS.resetToDefault();
        ChatAccounts.signInForTests("1234");
        Settings.CHAT_BUBBLES.save(true); BaseSettings.PAUSED.save(false); PauseForTests.resume();
        manager=RuntimeEnvironment.getApplication().getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("test", "Test", NotificationManager.IMPORTANCE_DEFAULT));
        Intent start=new Intent(Intent.ACTION_VIEW,Uri.parse("ig://direct_v2?id=555&conversation_shortcut=true"))
                .setFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        bubble=Robolectric.buildActivity(Host.class,start).get();
        forwarded=new Intent().setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        ChatBubbles.stay(bubble,forwarded);
    }
    @After public void cleanup() { bubble.finish(); manager.cancelAll(); MessagesLock.resetForTests(); Settings.CHAT_BUBBLES.resetToDefault();
        Settings.LOCK_MESSAGES.resetToDefault(); Settings.LOCKED_CHATS.resetToDefault(); Settings.HIDDEN_CHATS.resetToDefault(); }
    private void post(boolean isBubble) {
        Notification n=new Notification.Builder(RuntimeEnvironment.getApplication(),"test").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setCategory(Notification.CATEGORY_MESSAGE).setShortcutId("chat-555")
                .setBubbleMetadata(new Notification.BubbleMetadata.Builder("chat-555").build()).build();
        if(isBubble)n.flags|=Notification.FLAG_BUBBLE;
        manager.notify(TAG,7,n);
    }
    @Test public void openingAVisibleBubbleDoesNotCancelItsAnchor() {
        post(true); NotificationGroups.cancel(manager,TAG,7); assertEquals(1,manager.getActiveNotifications().length);
    }
    @Test public void ordinaryNotificationsStillCancel() {
        post(false); NotificationGroups.cancel(manager,TAG,7); assertEquals(0,manager.getActiveNotifications().length);
    }
    @Test public void aFinishedBubbleDoesNotBlockCancellation() {
        post(true); bubble.finish(); NotificationGroups.cancel(manager,TAG,7); assertEquals(0,manager.getActiveNotifications().length);
    }
    @Test public void switchingAccountsDoesNotKeepAnotherAccountsBubble() {
        post(true); ChatAccounts.signInForTests("9999"); NotificationGroups.cancel(manager,TAG,7); assertEquals(0,manager.getActiveNotifications().length);
    }
    @Test public void switchingBubblesOffAllowsCancellation() {
        post(true); Settings.CHAT_BUBBLES.save(false); NotificationGroups.cancel(manager,TAG,7); assertEquals(0,manager.getActiveNotifications().length);
    }
    @Test public void aLockedChatDoesNotKeepItsBubble() {
        post(true); ChatLocks.add("555","Test"); NotificationGroups.cancel(manager,TAG,7); assertEquals(0,manager.getActiveNotifications().length);
    }
    @Test public void aSecondActivityKeepsTheBubbleTask() {
        Activity child=Robolectric.buildActivity(Host.class,forwarded).get();
        Intent next=new Intent().setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
        ChatBubbles.stay(child,next); assertEquals(0,next.getFlags()); child.finish();
    }
    @Test public void clearTopIsRemovedEvenWithoutNewTask() {
        Intent next=new Intent().setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        ChatBubbles.stay(bubble,next); assertEquals(Intent.FLAG_ACTIVITY_SINGLE_TOP,next.getFlags());
    }
}
