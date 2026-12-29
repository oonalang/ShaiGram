package app.hushgram.extension.instagram.direct;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;
import app.hushgram.extension.instagram.download.StoredDmMedia;
import app.hushgram.extension.instagram.settings.ScreenColors;
import app.hushgram.extension.instagram.settings.ShaiSheet;
import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class MessageStorageScreen {
    private MessageStorageScreen() {}

    static void show(Activity a, String thread) {
        String account = ChatAccounts.active();
        if (account == null || a.isFinishing()) { MessageStorage.notice("Open your Instagram account first."); return; }
        MessageStorage.queue(() -> {
            try (MessageArchive archive = MessageStorage.open(account)) {
                List<MessageArchive.Row> rows = archive.list();
                a.runOnUiThread(() -> {
                    if (!valid(a, account)) return;
                    render(a, account, thread, rows);
                });
            } catch (Exception e) { MessageStorage.notice("Message storage could not be opened."); }
        });
    }

    private static boolean valid(Activity a, String account) {
        return !a.isFinishing() && !a.isDestroyed() && account.equals(ChatAccounts.active()) && !MessagesLock.messagesLocked();
    }

    private static String person(MessageArchive.Row row) {
        return !row.name.isEmpty() ? row.name : !row.sender.isEmpty() ? "User " + row.sender : "Sender unavailable";
    }

    private static String time(long when) {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(when));
    }

    private static void render(Activity a, String account, String thread, List<MessageArchive.Row> rows) {
        ScreenColors colors = ScreenColors.current();
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = ShaiSheet.dp(box, 12);
        TextView hint = ShaiSheet.label(a, MessageStorage.enabled(account)
                ? "Storage on · New deliveries are kept here" : "Storage off · Enable before messages arrive", 14, colors.summary);
        hint.setPadding(0, 0, 0, pad);
        box.addView(hint);
        LinearLayout tabs = new LinearLayout(a);
        tabs.setPadding(4, 4, 4, 4);
        tabs.setBackground(ShaiSheet.round(tabs, colors.iconSurface, 13));
        box.addView(tabs);
        TextView deleted = tab(a, "Deleted", pad), all = tab(a, "All messages", pad);
        tabs.addView(deleted, new LinearLayout.LayoutParams(0, pad * 4, 1));
        tabs.addView(all, new LinearLayout.LayoutParams(0, pad * 4, 1));
        EditText search = new EditText(a);
        search.setHint("Search sender or message");
        search.setSingleLine(true);
        ShaiSheet.field(search);
        box.addView(search);
        TextView count = ShaiSheet.label(a, "", 13, colors.summary);
        count.setPadding(0, pad / 2, 0, pad / 2);
        box.addView(count);
        ListView list = new ListView(a);
        list.setDividerHeight(1);
        list.setDivider(new android.graphics.drawable.ColorDrawable(colors.outline));
        box.addView(list, new LinearLayout.LayoutParams(-1, Math.min(pad * 27, a.getResources().getDisplayMetrics().heightPixels / 2), 1));
        ArrayList<MessageArchive.Row> visible = new ArrayList<>();
        ArrayAdapter<MessageArchive.Row> adapter = new ArrayAdapter<MessageArchive.Row>(a, android.R.layout.simple_list_item_1, visible) {
            public View getView(int i, View recycled, ViewGroup parent) {
                MessageArchive.Row row = getItem(i);
                LinearLayout item = new LinearLayout(a);
                item.setOrientation(1);
                item.setPadding(pad / 2, pad, pad / 2, pad);
                TextView name = ShaiSheet.label(a, person(row) + (row.removed > 0 ? "  ·  Removed" : ""), 16, colors.title);
                name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                item.addView(name);
                TextView body = ShaiSheet.label(a, row.body.isEmpty()
                        ? row.kind.isEmpty() ? "Original message unavailable" : row.kind.replace('_', ' ').toLowerCase(Locale.ROOT)
                        : row.body, 14, colors.summary);
                body.setMaxLines(2);
                body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.addView(body);
                item.addView(ShaiSheet.label(a, time(row.removed > 0 ? row.removed : row.captured), 12, colors.summary));
                return item;
            }
        };
        list.setAdapter(adapter);
        boolean[] removedOnly = {true};
        Runnable refresh = () -> {
            visible.clear();
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            for (MessageArchive.Row row : rows) {
                if ((thread != null && !thread.equals(row.thread)) || !MessageStorage.visible(account, row.thread)
                        || (removedOnly[0] && row.removed == 0)) continue;
                if ((person(row) + " " + row.sender + " " + row.body + " " + row.thread).toLowerCase(Locale.ROOT).contains(query)) visible.add(row);
            }
            if (removedOnly[0]) visible.sort((x, y) -> Long.compare(y.removed, x.removed));
            deleted.setBackground(ShaiSheet.round(deleted, removedOnly[0] ? colors.rows : 0, 11));
            all.setBackground(ShaiSheet.round(all, removedOnly[0] ? 0 : colors.rows, 11));
            count.setText(visible.isEmpty() ? "No matching messages" : visible.size() + " messages");
            adapter.notifyDataSetChanged();
        };
        deleted.setOnClickListener(v -> { removedOnly[0] = true; refresh.run(); });
        all.setOnClickListener(v -> { removedOnly[0] = false; refresh.run(); });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { refresh.run(); }
        });
        refresh.run();
        ShaiSheet sheet = new ShaiSheet(a).heading("Message storage").setView(box).setNegativeButton("Close", null)
                .setPositiveButton(MessageStorage.enabled(account) ? "Refresh" : "Enable", (d, w) -> {
                    if (MessageStorage.enabled(account)) show(a, thread); else options(a, account, thread);
                })
                .setNeutralButton("Options", (d, w) -> options(a, account, thread));
        list.setOnItemClickListener((p, v, i, id) -> preview(a, account, visible.get(i), () -> { sheet.dismiss(); show(a, thread); }));
        track(a, sheet, () -> {});
        sheet.show();
    }

    private static TextView tab(Activity a, String text, int pad) {
        TextView view = ShaiSheet.label(a, text, 15, ScreenColors.current().title);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(pad * 4);
        return view;
    }

    private static void options(Activity a, String account, String thread) {
        if (!valid(a, account)) return;
        boolean enabled = MessageStorage.enabled(account);
        String failure = MessageStorage.preferences().getLong("failed:" + account, 0) > 0
                ? "\nSome deliveries or attachments could not be stored." : "";
        ShaiSheet options = new ShaiSheet(a).heading(enabled ? "Storage enabled" : "Enable message storage?")
                .setMessage("Keep delivered message text and ordinary photos, videos, GIFs, stickers and voice messages without opening the chat. "
                        + "Media downloads use mobile data or Wi-Fi. Stored messages stay here after Instagram removes them. "
                        + "Missing originals cannot be recovered. Limited to 1,000 messages, 512 MB total and 64 MB per attachment." + failure)
                .setNegativeButton("Close", (d, w) -> show(a, thread))
                .setNeutralButton("Notification previews", (d, w) -> DmPreviews.showNotifications(a));
        options.setPositiveButton(enabled ? "Disable and erase" : "Enable", (d, w) -> MessageStorage.queue(() -> {
            if (!account.equals(ChatAccounts.active())) return;
            MessageStorage.preferences().edit().putBoolean("enabled:" + account, !enabled)
                    .putLong("epoch:" + account, MessageStorage.epoch(account) + 1).remove("failed:" + account).commit();
            if (enabled) {
                try { MessageArchive.erase(a.getApplicationContext(), account); }
                catch (Exception e) { MessageStorage.notice("Storage stopped. Some files could not be erased."); }
            }
            a.runOnUiThread(() -> show(a, thread));
        }));
        track(a, options, () -> {});
        options.show();
    }

    private static void preview(Activity a, String account, MessageArchive.Row row, Runnable refresh) {
        if (!valid(a, account) || !MessageStorage.visible(account, row.thread)) return;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(1);
        TextView body = ShaiSheet.label(a, (row.removed > 0 ? "Removed · " + time(row.removed) : "Stored · " + time(row.captured))
                + "\nChat " + row.thread + (row.sent > 0 ? "\nSent " + time(row.sent) : "") + "\n\n"
                + (row.body.isEmpty() ? row.kind.isEmpty() ? "This message was removed before its original content was stored." : "" : row.body),
                15, ScreenColors.current().title);
        body.setTextIsSelectable(true);
        box.addView(body);
        ShaiSheet preview = new ShaiSheet(a).heading(person(row)).setView(box).setNegativeButton("Close", null);
        Runnable[] release = {() -> {}};
        File file = new File(new File(a.getNoBackupFilesDir(), "dm-files-" + account), row.token + ".media");
        if (row.media.equals("saved") && file.isFile()) {
            media(a, account, preview, box, file, row.mime, release);
            preview.setPositiveButton("Save to device", (d, w) -> {
                if (!MessageStorage.visible(account, row.thread)) return;
                if (!StoredDmMedia.export(a, file, row.mime)) MessageStorage.notice("Could not start the save.");
            });
        } else if (!row.media.equals("none")) box.addView(ShaiSheet.label(a,
                row.media.equals("pending") ? "Media is being saved. Refresh shortly." : "Media was not captured or is no longer available.", 14, ScreenColors.current().summary));
        preview.setNeutralButton("Remove stored message", (d, w) -> MessageStorage.queue(() -> {
            if (!MessageStorage.visible(account, row.thread)) return;
            try (MessageArchive archive = MessageStorage.open(account)) {
                if (!archive.remove(row.token)) MessageStorage.notice("Could not remove the stored message.");
                a.runOnUiThread(refresh);
            } catch (Exception e) { MessageStorage.notice("Could not remove the stored message."); }
        }));
        track(a, preview, () -> release[0].run());
        preview.show();
    }

    private static void media(Activity a, String account, ShaiSheet sheet, LinearLayout box, File file, String mime, Runnable[] release) {
        int height = Math.min(ShaiSheet.dp(box, 280), a.getResources().getDisplayMetrics().heightPixels / 3);
        if (mime.startsWith("image/")) {
            ImageView image = new ImageView(a);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            box.addView(image, new LinearLayout.LayoutParams(-1, height));
            release[0] = () -> {
                if (image.getDrawable() instanceof Animatable) ((Animatable)image.getDrawable()).stop();
                image.setImageDrawable(null);
            };
            MessageStorage.queue(() -> {
                try {
                    Drawable drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file), (decoder, info, source) -> {
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        float scale = Math.min(1f, 1200f / Math.max(w, h));
                        decoder.setTargetSize(Math.max(1, (int)(w * scale)), Math.max(1, (int)(h * scale)));
                    });
                    a.runOnUiThread(() -> {
                        if (!sheet.isShowing() || !valid(a, account)) return;
                        image.setImageDrawable(drawable);
                        if (drawable instanceof Animatable) ((Animatable)drawable).start();
                    });
                } catch (Exception e) { MessageStorage.notice("Preview unavailable."); }
            });
        } else if (mime.startsWith("video/")) {
            VideoView video = new VideoView(a);
            box.addView(video, new LinearLayout.LayoutParams(-1, height));
            MediaController controls = new MediaController(a);
            controls.setAnchorView(video);
            video.setMediaController(controls);
            video.setVideoPath(file.getPath());
            TextView play = tab(a, "Play video", ShaiSheet.dp(box, 12));
            box.addView(play);
            play.setOnClickListener(v -> { if (video.isPlaying()) video.pause(); else video.start(); });
            release[0] = video::stopPlayback;
        } else if (mime.startsWith("audio/")) {
            MediaPlayer player = new MediaPlayer();
            TextView play = tab(a, "Loading voice message…", ShaiSheet.dp(box, 12));
            play.setEnabled(false);
            box.addView(play);
            release[0] = player::release;
            try {
                player.setDataSource(file.getPath());
                player.setOnPreparedListener(p -> { play.setText("Play voice message"); play.setEnabled(true); });
                player.setOnCompletionListener(p -> play.setText("Play voice message"));
                player.setOnErrorListener((p, what, extra) -> { play.setText("Voice preview unavailable"); play.setEnabled(false); return true; });
                player.prepareAsync();
                play.setOnClickListener(v -> {
                    if (player.isPlaying()) { player.pause(); play.setText("Play voice message"); }
                    else { player.start(); play.setText("Pause"); }
                });
            } catch (Exception e) { play.setText("Voice preview unavailable"); }
        }
    }

    private static void track(Activity owner, ShaiSheet dialog, Runnable release) {
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Application.ActivityLifecycleCallbacks callback = new Application.ActivityLifecycleCallbacks() {
            public void onActivityPaused(Activity a) { if (a == owner) dialog.dismiss(); }
            public void onActivityDestroyed(Activity a) { if (a == owner) dialog.dismiss(); }
            public void onActivityCreated(Activity a, Bundle b) {}
            public void onActivityStarted(Activity a) {}
            public void onActivityResumed(Activity a) {}
            public void onActivityStopped(Activity a) {}
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}
        };
        owner.getApplication().registerActivityLifecycleCallbacks(callback);
        dialog.setOnDismissListener(d -> { release.run(); owner.getApplication().unregisterActivityLifecycleCallbacks(callback); });
    }
}
