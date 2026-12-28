package app.hushgram.extension.instagram.stories;

import java.util.LinkedHashMap;
import java.util.Map;
import app.hushgram.extension.instagram.settings.Settings;
import app.hushgram.extension.shared.Utils;

final class HighlightViews {
    private static final LinkedHashMap<String, Boolean> seen = new LinkedHashMap<>();
    private HighlightViews() {}

    static synchronized void remember(Object reel, Object session, Object item) {
        try {
            if (!Utils.settingsReady() || !Settings.PRIVATE_HIGHLIGHTS.get() || reel == null || item == null || session == null) return;
            Object response = StoryHighlightReader.response(reel);
            if (response == null || StoryHighlightReader.cover(response) == null) return;
            String account = StorySeen.sessionAccount(session);
            String id = StoryMarks.storyOf(StorySeenButton.storyId(item));
            if (account == null || account.isEmpty() || id == null) return;
            String key = account + "/" + id;
            seen.remove(key);
            seen.put(key, true);
            if (seen.size() > 512) seen.remove(seen.keySet().iterator().next());
        } catch (Throwable ignored) {
            // Optional reader may be missing on another Instagram version.
        }
    }

    static synchronized Object filter(Object store, Object batch) {
        if (batch == null || seen.isEmpty()) return batch;
        try {
            if (!Utils.settingsReady() || !Settings.PRIVATE_HIGHLIGHTS.get()) return batch;
            String account = StorySeen.PATCHED.account(store);
            if (account == null || account.isEmpty()) return null;
            Map<Object,Object> rows = StorySeen.PATCHED.stories(batch);
            if (rows == null) return null;
            Map<Object,Object> keep = new LinkedHashMap<>();
            boolean removed = false;
            for (Map.Entry<Object,Object> row : rows.entrySet()) {
                String id = StoryMarks.storyOfKey(row.getKey());
                if (id != null && seen.containsKey(account + "/" + id)) removed = true;
                else keep.put(row.getKey(), row.getValue());
            }
            if (!removed) return batch;
            if (keep.isEmpty()) return null;
            Object fresh = StorySeen.PATCHED.empty();
            if (fresh == null || fresh == batch) return null;
            Map<Object,Object> target = StorySeen.PATCHED.stories(fresh);
            if (target == null || !target.isEmpty()) return null;
            target.putAll(keep);
            return fresh;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
