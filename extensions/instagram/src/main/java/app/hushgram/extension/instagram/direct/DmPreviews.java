package app.hushgram.extension.instagram.direct;

import android.app.Activity;
import app.hushgram.extension.instagram.settings.ShaiSheet;
import app.hushgram.extension.instagram.settings.ScreenColors;
import android.app.Notification;
import android.util.AtomicFile;
import android.widget.Toast;
import app.hushgram.extension.shared.Utils;
import app.hushgram.extension.shared.settings.HushgramPause;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.json.JSONArray;

public final class DmPreviews {
    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private DmPreviews() {}

    private static AtomicFile file(String account) {
        if (account == null || !account.matches("[0-9]{1,30}")) throw new IllegalArgumentException();
        return new AtomicFile(new File(Utils.getContext().getNoBackupFilesDir(), "dm-history-" + account));
    }

    private static JSONArray read(AtomicFile f) throws Exception {
        try {
            return new JSONArray(new String(f.readFully(), StandardCharsets.UTF_8));
        } catch (java.io.FileNotFoundException absent) {
            return null;
        }
    }

    private static void save(AtomicFile f, JSONArray rows) throws Exception {
        FileOutputStream stream = f.startWrite();
        try {
            stream.write(rows.toString().getBytes(StandardCharsets.UTF_8));
            f.finishWrite(stream);
        } catch (Exception e) {
            f.failWrite(stream);
            throw e;
        }
    }

    private static boolean allowed(String account, String thread) {
        return Utils.settingsReady() && !HushgramPause.isPaused() && account.equals(ChatAccounts.active())
                && !MessagesLock.messagesLocked() && !ChatLocks.listed(account, thread)
                && !HiddenChats.savedListed(account, thread);
    }

    static String sender(Notification n, String text) {
        try {
            android.os.Parcelable[] messages = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (messages != null && messages.length>0 && messages[messages.length-1] instanceof android.os.Bundle) {
                android.os.Bundle latest = (android.os.Bundle) messages[messages.length-1];
                android.os.Parcelable person = latest.getParcelable("sender_person");
                CharSequence name = person instanceof android.app.Person ? ((android.app.Person)person).getName() : latest.getCharSequence("sender");
                CharSequence body = latest.getCharSequence("text");
                if (name == null) return null;
                if (body != null && text.contentEquals(body)) return name.toString();
            }
        } catch (RuntimeException ignored) {}
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        return title == null ? "Unknown chat" : "Chat · " + title;
    }

    static boolean matches(String sender, String body, String query) {
        return (sender+" "+body).toLowerCase(java.util.Locale.ROOT).contains(query.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private static android.view.View inbox(Activity a, JSONArray rows, String account, String thread) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(1);
        int pad = Math.round(16*a.getResources().getDisplayMetrics().density);
        ScreenColors colors=ScreenColors.current();
        android.widget.EditText search = new android.widget.EditText(a);
        search.setHint("Search names and messages");
        search.setSingleLine(true);
        ShaiSheet.field(search);
        box.addView(search);
        android.widget.TextView status = new android.widget.TextView(a);
        status.setTextColor(colors.summary);
        status.setTextSize(13);
        status.setPadding(0,pad/2,0,pad/2);
        box.addView(status);
        android.widget.ListView list = new android.widget.ListView(a);
        list.setDivider(new android.graphics.drawable.ColorDrawable(colors.outline));
        list.setDividerHeight(1);
        box.addView(list,new android.widget.LinearLayout.LayoutParams(-1,Math.min(22*pad,a.getResources().getDisplayMetrics().heightPixels/2),1f));
        java.util.ArrayList<JSONArray> visible = new java.util.ArrayList<>();
        android.widget.ArrayAdapter<JSONArray> adapter = new android.widget.ArrayAdapter<JSONArray>(a,android.R.layout.simple_list_item_2,visible) {
            public android.view.View getView(int pos, android.view.View recycled, android.view.ViewGroup parent) {
                android.view.View view = recycled == null ? a.getLayoutInflater().inflate(android.R.layout.simple_list_item_2,parent,false) : recycled;
                JSONArray row = getItem(pos);
                android.widget.TextView name = view.findViewById(android.R.id.text1);
                android.widget.TextView body = view.findViewById(android.R.id.text2);
                name.setText(row.optString(3,"Unknown chat"));
                name.setSingleLine(true);
                name.setTextColor(colors.title);
                body.setTextColor(colors.summary);
                body.setTextSize(14);
                name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                name.setTextSize(16);
                body.setText(row.optString(1));
                body.setMaxLines(2);
                body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                view.setPadding(pad/2,pad/2,pad/2,pad/2);
                return view;
            }
        };
        list.setAdapter(adapter);
        Runnable refresh = () -> {
            visible.clear();
            for (int i=rows.length()-1;i>=0;i--) {
                JSONArray row=rows.optJSONArray(i);
                if(row==null || (thread!=null && !thread.equals(row.optString(0))) || !allowed(account,row.optString(0))) continue;
                if(matches(row.optString(3,"Unknown chat"),row.optString(1),search.getText().toString())) visible.add(row);
            }
            status.setText(visible.isEmpty() ? "No matching previews" : visible.size()+" previews · Unsend status unknown");
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){refresh.run();}
        });
        refresh.run();
        list.setOnItemClickListener((parent,v,i,id)->{
            JSONArray row=visible.get(i);
            if(!allowed(account,row.optString(0)))return;
            String time=row.optLong(2)>0 ? java.text.DateFormat.getDateTimeInstance(2,3).format(new java.util.Date(row.optLong(2))) : "Time unavailable";
            ShaiSheet preview=new ShaiSheet(a).heading(row.optString(3,"Unknown chat"))
                    .setMessage(time+"\n\n"+row.optString(1)).setPositiveButton("Done",null);
            preview.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            preview.show();
            a.getApplication().registerActivityLifecycleCallbacks(new PreviewDismiss(a,preview));
        });
        return box;
    }

    public static void record(String tag, Notification n) {
        try {
            if (n == null || n.extras == null || n.visibility == Notification.VISIBILITY_SECRET
                    || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || !MessagesLock.isMessage(n)
                    || MessagesLock.isHidden(n) || ChatLocks.listedIn(n, tag)) return;
            String tagged = ChatLocks.tagAccount(tag), owner = ChatLocks.accountOf(n);
            String id = ChatLocks.tagThread(tag), ids = ChatLocks.idsOf(n);
            String account = tagged == null ? owner : tagged;
            String thread = id == null || id.isEmpty() ? ids : id;
            if (account == null || thread == null || thread.isEmpty() || thread.contains(",")
                    || (owner != null && !owner.equals(account))
                    || (ids != null && !ids.isEmpty() && !java.util.Arrays.asList(ids.split(",")).contains(thread))
                    || !allowed(account, thread)) return;
            long now = System.currentTimeMillis();
            JSONArray batch = new JSONArray();
            android.os.Parcelable[] entries = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (entries != null && entries.length > 0) {
                for (int i = Math.max(0,entries.length-25); i < entries.length; i++) {
                    if (!(entries[i] instanceof android.os.Bundle)) continue;
                    android.os.Bundle item = (android.os.Bundle) entries[i];
                    CharSequence body = item.getCharSequence("text");
                    android.os.Parcelable person = item.getParcelable("sender_person");
                    CharSequence from = person instanceof android.app.Person ? ((android.app.Person)person).getName() : item.getCharSequence("sender");
                    if (from == null || body == null || body.length()==0) continue;
                    long time = item.getLong("time",0);
                    if (time <= 0 || time > now+60000) {
                        if (i != entries.length-1) continue;
                        time = now;
                    }
                    batch.put(new JSONArray().put(thread).put(body.subSequence(0,Math.min(512,body.length())).toString()).put(time).put(from.toString()));
                }
            } else {
                CharSequence body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
                if (body == null || body.length()==0) return;
                String text = body.subSequence(0,Math.min(512,body.length())).toString();
                String from = sender(n,text);
                if (from == null) return;
                batch.put(new JSONArray().put(thread).put(text).put(now).put(from));
            }
            if (batch.length()==0) return;
            io.execute(() -> {
                try {
                    AtomicFile f = file(account);
                    JSONArray rows = read(f);
                    if (rows == null || !allowed(account, thread)) return;
                    long since = rows.length()==0 ? f.getBaseFile().lastModified() : rows.getJSONArray(0).optLong(2);
                    boolean changed = false;
                    next: for (int i=0;i<batch.length();i++) {
                        JSONArray row = batch.getJSONArray(i);
                        if (row.optLong(2)<since) continue;
                        for (int j=rows.length()-1;j>=0;j--) {
                            JSONArray old = rows.getJSONArray(j);
                            if (thread.equals(old.optString(0)) && row.optString(1).equals(old.optString(1))
                                    && row.optString(3).equals(old.optString(3))
                                    && Math.abs(row.optLong(2)-old.optLong(2)) < (row.optLong(2)==now ? 3000 : 1)) continue next;
                        }
                        while (rows.length()>=100) rows.remove(0);
                        rows.put(row);
                        changed = true;
                    }
                    if (changed) save(f,rows);
                } catch (Exception ignored) {}
            });
        } catch (RuntimeException ignored) {}
    }

    public static void show(Activity a) {
        if (MessageStorage.available()) { MessageStorage.show(a); return; }
        showNotifications(a);
    }

    static void showNotifications(Activity a) {
        if (a == null || a.isFinishing()) return;
        MessagesLock.confirmChatsThen(a, () -> update(a, ChatAccounts.active(), 0));
    }

    static void chat(Activity a) {
        if (MessageStorage.available()) { MessageStorage.show(a, ChatLocks.current()); return; }
        String thread = ChatLocks.current(), account = ChatLocks.currentAccount();
        if (thread != null && account != null && allowed(account,thread))
            MessagesLock.confirmChatsThen(a, () -> update(a, account, 0, thread));
        else Toast.makeText(a,"History unavailable for this chat",Toast.LENGTH_SHORT).show();
    }

    private static void update(Activity a, String account, int action) {
        update(a,account,action,null);
    }

    private static void update(Activity a, String account, int action, String thread) {
        io.execute(() -> {
            try {
                AtomicFile f = file(account);
                if (!account.equals(ChatAccounts.active())) return;
                if (action == 1) save(f, new JSONArray());
                if (action == 2) f.delete();
                JSONArray rows = read(f);
                if (action == 2 && rows != null) throw new java.io.IOException();
                a.runOnUiThread(() -> {
                    if (thread != null && (!thread.equals(ChatLocks.current()) || !account.equals(ChatLocks.currentAccount()))) return;
                    if (a.isFinishing() || a.isDestroyed() || !account.equals(ChatAccounts.active())) return;
                    ShaiSheet dialog = new ShaiSheet(a).heading("Message storage")
                            .setNegativeButton("Close", null);
                    if (rows == null && thread != null) {
                        dialog.setMessage("Enable Message storage in Notifications to save future previews.");
                    } else if (rows == null) {
                        dialog.setMessage("Keep up to 100 DM notification previews on this device for this account, even after unsending. Text only. Disable to erase.")
                            .setPositiveButton("Enable", (d,w) -> update(a,account,1));
                    } else {
                        dialog.setView(inbox(a,rows,account,thread));
                        if (thread == null) dialog.setPositiveButton("Disable and erase", (d,w) -> update(a,account,2));
                    }
                    ShaiSheet shown = dialog;
                    shown.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
                    shown.show();
                    a.getApplication().registerActivityLifecycleCallbacks(new PreviewDismiss(a, shown));
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a,"DM history unavailable. Check your active account.",Toast.LENGTH_SHORT).show());
            }
        });
    }
    private static final class PreviewDismiss implements android.app.Application.ActivityLifecycleCallbacks {
        final Activity owner;
        final ShaiSheet dialog;
        PreviewDismiss(Activity a, ShaiSheet d) {
            owner=a;
            dialog=d;
            d.setOnDismissListener(x -> owner.getApplication().unregisterActivityLifecycleCallbacks(this));
        }
        public void onActivityPaused(Activity a) { if (a == owner) dialog.dismiss(); }
        public void onActivityCreated(Activity a, android.os.Bundle b) {}
        public void onActivityStarted(Activity a) {}
        public void onActivityResumed(Activity a) {}
        public void onActivityStopped(Activity a) {}
        public void onActivitySaveInstanceState(Activity a, android.os.Bundle b) {}
        public void onActivityDestroyed(Activity a) {}
    }
}
