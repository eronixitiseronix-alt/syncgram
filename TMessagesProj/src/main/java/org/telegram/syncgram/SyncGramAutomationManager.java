package org.telegram.syncgram;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SyncGramAutomationManager {

    private static final String PREFS_NAME = "syncgram_automation";
    private static volatile boolean loaded = false;

    public static final class MuteRule {
        public final long targetId; // dialogId, or specific sender userId
        public final long expiresAtMs; // Long.MAX_VALUE for forever
        public final boolean deleteForBothSides;
        public int deletedCount;

        public MuteRule(long targetId, long expiresAtMs, boolean deleteForBothSides, int deletedCount) {
            this.targetId = targetId;
            this.expiresAtMs = expiresAtMs;
            this.deleteForBothSides = deleteForBothSides;
            this.deletedCount = deletedCount;
        }

        public boolean isActive() {
            return System.currentTimeMillis() < expiresAtMs;
        }
    }

    public static final class ScriptRule {
        public final String trigger;
        public final String response;
        public final boolean exactMatch;

        public ScriptRule(String trigger, String response, boolean exactMatch) {
            this.trigger = trigger;
            this.response = response;
            this.exactMatch = exactMatch;
        }
    }

    // State maps
    private static final ConcurrentHashMap<Long, MuteRule> mutedPeers = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, String> chatAutoReplies = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Long> lastAutoReplySentMs = new ConcurrentHashMap<>();
    private static final CopyOnWriteListWrapper<ScriptRule> scriptRules = new CopyOnWriteListWrapper<>();
    private static final Set<String> blockedKeywords = Collections.synchronizedSet(new HashSet<>());
    private static final Set<Long> autoSaveMediaDialogs = Collections.synchronizedSet(new HashSet<>());
    private static final Set<Long> autoReadDialogs = Collections.synchronizedSet(new HashSet<>());

    // Pending file downloads -> auto-save tracking (fileName -> isRoundVideo)
    private static final ConcurrentHashMap<String, Boolean> pendingAutoSaveFiles = new ConcurrentHashMap<>();
    private static final Set<Integer> registeredFileObservers = Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> processedIncomingMsgKeys = Collections.synchronizedSet(new HashSet<>());
    private static final ThreadLocal<Boolean> isInternalSend = new ThreadLocal<>();
    private static final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    // Global settings
    public static volatile boolean globalAfkEnabled = false;
    public static volatile String globalAfkMessage = "Я сейчас не в сети (автоответчик SyncGram). Отвечу, как освобожусь!";
    public static volatile int autoReplyCooldownSec = 300; // 5 minutes per chat
    public static volatile boolean autoReplyInGroupsOnMention = false;

    public static volatile boolean autoSaveAllVoicesAndRounds = false;
    public static volatile int totalShadowDeletedCount = 0;

    // Ghost Mode Schedule
    public static volatile boolean ghostScheduleEnabled = false;
    public static volatile int ghostScheduleStartMinutes = 23 * 60; // 23:00
    public static volatile int ghostScheduleEndMinutes = 8 * 60;    // 08:00

    private static final class CopyOnWriteListWrapper<T> {
        private final ArrayList<T> list = new ArrayList<>();
        synchronized void clear() { list.clear(); }
        synchronized void add(T item) { list.add(item); }
        synchronized void removeAt(int idx) { if (idx >= 0 && idx < list.size()) list.remove(idx); }
        synchronized List<T> snapshot() { return new ArrayList<>(list); }
    }

    private SyncGramAutomationManager() {
    }

    private static SharedPreferences getPrefs() {
        if (ApplicationLoader.applicationContext == null) {
            return null;
        }
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (SyncGramAutomationManager.class) {
            if (loaded) {
                return;
            }
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return;
            }
            globalAfkEnabled = prefs.getBoolean("globalAfkEnabled", false);
            globalAfkMessage = prefs.getString("globalAfkMessage", "Я сейчас не в сети (автоответчик SyncGram). Отвечу, как освобожусь!");
            autoReplyCooldownSec = prefs.getInt("autoReplyCooldownSec", 300);
            autoReplyInGroupsOnMention = prefs.getBoolean("autoReplyInGroupsOnMention", false);
            autoSaveAllVoicesAndRounds = prefs.getBoolean("autoSaveAllVoicesAndRounds", false);
            totalShadowDeletedCount = prefs.getInt("totalShadowDeletedCount", 0);

            ghostScheduleEnabled = prefs.getBoolean("ghostScheduleEnabled", false);
            ghostScheduleStartMinutes = prefs.getInt("ghostScheduleStartMinutes", 23 * 60);
            ghostScheduleEndMinutes = prefs.getInt("ghostScheduleEndMinutes", 8 * 60);

            // Load muted peers
            try {
                JSONArray arr = new JSONArray(prefs.getString("mutedPeersJson", "[]"));
                long now = System.currentTimeMillis();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    long id = o.getLong("id");
                    long exp = o.getLong("exp");
                    boolean both = o.optBoolean("both", false);
                    int cnt = o.optInt("cnt", 0);
                    if (exp > now) {
                        mutedPeers.put(id, new MuteRule(id, exp, both, cnt));
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // Load per-chat auto-replies
            try {
                JSONObject obj = new JSONObject(prefs.getString("chatAutoRepliesJson", "{}"));
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    chatAutoReplies.put(Long.parseLong(k), obj.getString(k));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // Load script rules
            try {
                JSONArray arr = new JSONArray(prefs.getString("scriptRulesJson", "[]"));
                scriptRules.clear();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    scriptRules.add(new ScriptRule(
                            o.getString("trigger"),
                            o.getString("response"),
                            o.optBoolean("exact", false)
                    ));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }

            // Load blocked keywords
            blockedKeywords.clear();
            Set<String> kw = prefs.getStringSet("blockedKeywords", null);
            if (kw != null) {
                blockedKeywords.addAll(kw);
            }

            // Load autoSave dialogs
            autoSaveMediaDialogs.clear();
            parseLongSet(prefs.getString("autoSaveDialogs", ""), autoSaveMediaDialogs);

            // Load autoRead dialogs
            autoReadDialogs.clear();
            parseLongSet(prefs.getString("autoReadDialogs", ""), autoReadDialogs);

            loaded = true;
        }
    }

    private static void parseLongSet(String csv, Set<Long> out) {
        if (TextUtils.isEmpty(csv)) return;
        for (String part : csv.split(",")) {
            try {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    out.add(Long.parseLong(trimmed));
                }
            } catch (NumberFormatException ignore) {
            }
        }
    }

    private static String serializeLongSet(Set<Long> set) {
        StringBuilder sb = new StringBuilder();
        synchronized (set) {
            for (Long v : set) {
                if (sb.length() > 0) sb.append(',');
                sb.append(v);
            }
        }
        return sb.toString();
    }

    public static synchronized void save() {
        SharedPreferences prefs = getPrefs();
        if (prefs == null) {
            return;
        }
        try {
            JSONArray muteArr = new JSONArray();
            long now = System.currentTimeMillis();
            for (Map.Entry<Long, MuteRule> entry : mutedPeers.entrySet()) {
                MuteRule r = entry.getValue();
                if (r.expiresAtMs <= now) {
                    mutedPeers.remove(entry.getKey());
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("id", r.targetId);
                o.put("exp", r.expiresAtMs);
                o.put("both", r.deleteForBothSides);
                o.put("cnt", r.deletedCount);
                muteArr.put(o);
            }

            JSONObject repliesObj = new JSONObject();
            for (Map.Entry<Long, String> entry : chatAutoReplies.entrySet()) {
                repliesObj.put(String.valueOf(entry.getKey()), entry.getValue());
            }

            JSONArray scriptsArr = new JSONArray();
            for (ScriptRule r : scriptRules.snapshot()) {
                JSONObject o = new JSONObject();
                o.put("trigger", r.trigger);
                o.put("response", r.response);
                o.put("exact", r.exactMatch);
                scriptsArr.put(o);
            }

            Set<String> kwCopy;
            synchronized (blockedKeywords) {
                kwCopy = new HashSet<>(blockedKeywords);
            }

            prefs.edit()
                    .putBoolean("globalAfkEnabled", globalAfkEnabled)
                    .putString("globalAfkMessage", globalAfkMessage)
                    .putInt("autoReplyCooldownSec", autoReplyCooldownSec)
                    .putBoolean("autoReplyInGroupsOnMention", autoReplyInGroupsOnMention)
                    .putBoolean("autoSaveAllVoicesAndRounds", autoSaveAllVoicesAndRounds)
                    .putInt("totalShadowDeletedCount", totalShadowDeletedCount)
                    .putBoolean("ghostScheduleEnabled", ghostScheduleEnabled)
                    .putInt("ghostScheduleStartMinutes", ghostScheduleStartMinutes)
                    .putInt("ghostScheduleEndMinutes", ghostScheduleEndMinutes)
                    .putString("mutedPeersJson", muteArr.toString())
                    .putString("chatAutoRepliesJson", repliesObj.toString())
                    .putString("scriptRulesJson", scriptsArr.toString())
                    .putStringSet("blockedKeywords", kwCopy)
                    .putString("autoSaveDialogs", serializeLongSet(autoSaveMediaDialogs))
                    .putString("autoReadDialogs", serializeLongSet(autoReadDialogs))
                    .apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ==================== GHOST SCHEDULE ====================

    public static boolean isScheduledGhostActiveNow() {
        ensureLoaded();
        if (!ghostScheduleEnabled) {
            return false;
        }
        Calendar cal = Calendar.getInstance();
        int nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        int start = ghostScheduleStartMinutes;
        int end = ghostScheduleEndMinutes;
        if (start == end) {
            return true;
        }
        if (start < end) {
            return nowMin >= start && nowMin < end;
        } else {
            // Overnight schedule, e.g. 23:00 -> 08:00
            return nowMin >= start || nowMin < end;
        }
    }

    public static String formatMinutesOfDay(int minutes) {
        int h = (minutes / 60) % 24;
        int m = minutes % 60;
        return String.format(Locale.US, "%02d:%02d", h, m);
    }

    public static String getGhostScheduleDisplay() {
        ensureLoaded();
        return formatMinutesOfDay(ghostScheduleStartMinutes) + " – " + formatMinutesOfDay(ghostScheduleEndMinutes);
    }

    // ==================== MUTE & FIREWALL QUERIES ====================

    public static MuteRule getActiveMuteRule(long dialogId, long senderId) {
        ensureLoaded();
        MuteRule rule = mutedPeers.get(dialogId);
        if (rule != null) {
            if (rule.isActive()) {
                return rule;
            } else {
                mutedPeers.remove(dialogId);
            }
        }
        if (senderId != 0 && senderId != dialogId) {
            MuteRule senderRule = mutedPeers.get(senderId);
            if (senderRule != null) {
                if (senderRule.isActive()) {
                    return senderRule;
                } else {
                    mutedPeers.remove(senderId);
                }
            }
        }
        return null;
    }

    public static boolean matchesBlockedKeyword(String text) {
        ensureLoaded();
        if (TextUtils.isEmpty(text) || blockedKeywords.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        synchronized (blockedKeywords) {
            for (String kw : blockedKeywords) {
                if (!kw.isEmpty() && lower.contains(kw.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean shouldSuppressAndDelete(MessageObject msg) {
        if (msg == null || msg.messageOwner == null || msg.isOutOwner() || msg.isOut()) {
            return false;
        }
        long dialogId = msg.getDialogId();
        long senderId = msg.getSenderId();
        if (getActiveMuteRule(dialogId, senderId) != null) {
            return true;
        }
        CharSequence cs = msg.messageText;
        String raw = msg.messageOwner.message;
        return matchesBlockedKeyword(raw) || (cs != null && matchesBlockedKeyword(cs.toString()));
    }

    public static boolean isAutoReadEnabledForDialog(long dialogId) {
        ensureLoaded();
        return autoReadDialogs.contains(dialogId);
    }

    public static boolean isAutoSaveEnabledForDialog(long dialogId) {
        ensureLoaded();
        return autoSaveAllVoicesAndRounds || autoSaveMediaDialogs.contains(dialogId);
    }

    public static List<MuteRule> getActiveMuteRules() {
        ensureLoaded();
        ArrayList<MuteRule> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Map.Entry<Long, MuteRule> e : mutedPeers.entrySet()) {
            if (e.getValue().expiresAtMs > now) {
                out.add(e.getValue());
            } else {
                mutedPeers.remove(e.getKey());
            }
        }
        return out;
    }

    public static List<ScriptRule> getScriptRules() {
        ensureLoaded();
        return scriptRules.snapshot();
    }

    public static Set<String> getBlockedKeywordsSnapshot() {
        ensureLoaded();
        synchronized (blockedKeywords) {
            return new HashSet<>(blockedKeywords);
        }
    }

    public static Map<Long, String> getChatAutoRepliesSnapshot() {
        ensureLoaded();
        return new ConcurrentHashMap<>(chatAutoReplies);
    }

    public static Set<Long> getAutoSaveDialogsSnapshot() {
        ensureLoaded();
        synchronized (autoSaveMediaDialogs) {
            return new HashSet<>(autoSaveMediaDialogs);
        }
    }

    public static Set<Long> getAutoReadDialogsSnapshot() {
        ensureLoaded();
        synchronized (autoReadDialogs) {
            return new HashSet<>(autoReadDialogs);
        }
    }

    public static void setMute(long targetId, long durationMs, boolean deleteForBoth) {
        ensureLoaded();
        long exp = durationMs <= 0 || durationMs == Long.MAX_VALUE
                ? Long.MAX_VALUE
                : (System.currentTimeMillis() + durationMs);
        mutedPeers.put(targetId, new MuteRule(targetId, exp, deleteForBoth, 0));
        save();
    }

    public static void unmute(long targetId) {
        ensureLoaded();
        mutedPeers.remove(targetId);
        save();
    }

    public static void clearAllMutes() {
        ensureLoaded();
        mutedPeers.clear();
        save();
    }

    public static void addScriptRule(String trigger, String response) {
        ensureLoaded();
        if (TextUtils.isEmpty(trigger) || TextUtils.isEmpty(response)) return;
        scriptRules.add(new ScriptRule(trigger.trim(), response.trim(), false));
        save();
    }

    public static void removeScriptRuleAt(int index) {
        ensureLoaded();
        scriptRules.removeAt(index);
        save();
    }

    public static void clearScriptRules() {
        ensureLoaded();
        scriptRules.clear();
        save();
    }

    public static void addBlockedKeyword(String word) {
        ensureLoaded();
        if (TextUtils.isEmpty(word)) return;
        blockedKeywords.add(word.trim());
        save();
    }

    public static void removeBlockedKeyword(String word) {
        ensureLoaded();
        blockedKeywords.remove(word);
        save();
    }

    public static void clearBlockedKeywords() {
        ensureLoaded();
        blockedKeywords.clear();
        save();
    }

    public static void toggleAutoSaveDialog(long dialogId, boolean enable) {
        ensureLoaded();
        if (enable) autoSaveMediaDialogs.add(dialogId);
        else autoSaveMediaDialogs.remove(dialogId);
        save();
    }

    public static void toggleAutoReadDialog(long dialogId, boolean enable) {
        ensureLoaded();
        if (enable) autoReadDialogs.add(dialogId);
        else autoReadDialogs.remove(dialogId);
        save();
    }

    // ==================== NOTIFICATION FILTER ====================

    public static void filterIncomingNotifications(ArrayList<MessageObject> messageObjects) {
        if (messageObjects == null || messageObjects.isEmpty()) {
            return;
        }
        ensureLoaded();
        for (int i = messageObjects.size() - 1; i >= 0; i--) {
            MessageObject msg = messageObjects.get(i);
            if (shouldSuppressAndDelete(msg)) {
                messageObjects.remove(i);
            } else if (msg != null && isAutoReadEnabledForDialog(msg.getDialogId())) {
                messageObjects.remove(i);
            }
        }
    }

    // ==================== INCOMING MESSAGE ENGINE ====================

    public static void onIncomingMessages(final int currentAccount, final long dialogId, final ArrayList<MessageObject> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        ensureLoaded();
        ensureFileObserverRegistered(currentAccount);

        for (int i = 0; i < messages.size(); i++) {
            final MessageObject msg = messages.get(i);
            if (msg == null || msg.messageOwner == null || msg.isOut() || msg.isOutOwner()) {
                continue;
            }
            if (msg.messageOwner.action != null) {
                continue;
            }
            String dedupKey = currentAccount + ":" + dialogId + ":" + msg.getId();
            if (!processedIncomingMsgKeys.add(dedupKey)) {
                continue;
            }
            if (processedIncomingMsgKeys.size() > 4000) {
                processedIncomingMsgKeys.clear();
                processedIncomingMsgKeys.add(dedupKey);
            }

            long senderId = msg.getSenderId();

            // 1. Shadow Mute (/mute) or Keyword Firewall (/filter) -> Instant Delete!
            MuteRule muteRule = getActiveMuteRule(dialogId, senderId);
            boolean keywordBlocked = muteRule == null && shouldSuppressAndDelete(msg);
            if (muteRule != null || keywordBlocked) {
                final boolean deleteBoth = muteRule != null && muteRule.deleteForBothSides;
                if (muteRule != null) {
                    muteRule.deletedCount++;
                }
                totalShadowDeletedCount++;
                save();
                scheduleInstantDelete(currentAccount, dialogId, msg, deleteBoth);
                continue;
            }

            // 2. Auto-Save Round Videos & Voice Notes
            if ((msg.isVoice() || msg.isRoundVideo()) && isAutoSaveEnabledForDialog(dialogId)) {
                triggerAutoSaveVoiceOrRound(currentAccount, msg);
            }

            // 3. Auto-Read Selected Channels / Chats
            if (isAutoReadEnabledForDialog(dialogId)) {
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        MessagesController.getInstance(currentAccount).markDialogAsRead(
                                dialogId,
                                msg.getId(),
                                msg.getId(),
                                msg.messageOwner.date,
                                false,
                                0,
                                0,
                                true,
                                0
                        );
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                });
            }

            // 4. Smart Auto-Responder & Trigger Scripts
            maybeRunAutoResponder(currentAccount, dialogId, msg);
        }
    }

    private static void scheduleInstantDelete(final int currentAccount, final long dialogId, final MessageObject msg, final boolean deleteForBothSides) {
        final MessagesController mc = MessagesController.getInstance(currentAccount);
        MessagesStorage.getInstance(currentAccount).getStorageQueue().postRunnable(() -> AndroidUtilities.runOnUIThread(() -> {
            try {
                ArrayList<Integer> ids = new ArrayList<>(1);
                ids.add(msg.getId());
                ArrayList<Long> randoms = null;
                TLRPC.EncryptedChat encChat = null;
                if (DialogObject.isEncryptedDialog(dialogId)) {
                    encChat = mc.getEncryptedChat(DialogObject.getEncryptedChatId(dialogId));
                    if (msg.messageOwner.random_id != 0) {
                        randoms = new ArrayList<>(1);
                        randoms.add(msg.messageOwner.random_id);
                    }
                }
                boolean isChannelNoAdmin = false;
                boolean canRevoke = deleteForBothSides;
                if (DialogObject.isChatDialog(dialogId)) {
                    TLRPC.Chat chat = mc.getChat(-dialogId);
                    if (ChatObject.isChannel(chat) && !ChatObject.canUserDoAdminAction(chat, ChatObject.ACTION_DELETE_MESSAGES)) {
                        isChannelNoAdmin = true;
                        canRevoke = false;
                    }
                }
                mc.deleteMessages(ids, randoms, encChat, dialogId, 0, canRevoke, 0, isChannelNoAdmin);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }));
    }

    private static void maybeRunAutoResponder(final int currentAccount, final long dialogId, final MessageObject msg) {
        if (dialogId == 777000 || dialogId == 42777 || DialogObject.isEncryptedDialog(dialogId)) {
            return;
        }
        long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
        if (dialogId == selfId) {
            return;
        }
        MessagesController mc = MessagesController.getInstance(currentAccount);

        // Only respond to fresh messages (< 90 seconds old) so offline catch-up never spams old chats
        int nowSec = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
        if (Math.abs(nowSec - msg.messageOwner.date) > 90) {
            return;
        }

        if (dialogId > 0) {
            TLRPC.User u = mc.getUser(dialogId);
            if (u == null || UserObject.isBot(u) || UserObject.isDeleted(u)) {
                return;
            }
        } else {
            TLRPC.Chat chat = mc.getChat(-dialogId);
            if (chat == null || (ChatObject.isChannel(chat) && !chat.megagroup)) {
                return;
            }
            if (!autoReplyInGroupsOnMention && !chatAutoReplies.containsKey(dialogId)) {
                if (!msg.messageOwner.mentioned) {
                    return;
                }
            }
        }

        String incomingText = msg.messageOwner.message != null ? msg.messageOwner.message : "";
        String matchedReply = null;

        // Priority 1: Keyword Trigger Scripts (/script)
        List<ScriptRule> rules = scriptRules.snapshot();
        if (!rules.isEmpty() && !TextUtils.isEmpty(incomingText)) {
            String lower = incomingText.toLowerCase(Locale.ROOT).trim();
            for (ScriptRule r : rules) {
                String trig = r.trigger.toLowerCase(Locale.ROOT);
                if (r.exactMatch ? lower.equals(trig) : lower.contains(trig)) {
                    matchedReply = r.response;
                    break;
                }
            }
        }

        // Priority 2: Per-chat custom auto-reply (/autoreply)
        if (matchedReply == null) {
            matchedReply = chatAutoReplies.get(dialogId);
        }

        // Priority 3: Global AFK auto-responder (/afk)
        if (matchedReply == null && globalAfkEnabled && (dialogId > 0 || (autoReplyInGroupsOnMention && msg.messageOwner.mentioned))) {
            matchedReply = globalAfkMessage;
        }

        if (TextUtils.isEmpty(matchedReply)) {
            return;
        }

        // Anti-loop cooldown per chat
        long nowMs = System.currentTimeMillis();
        Long lastSent = lastAutoReplySentMs.get(dialogId);
        long cooldownMs = Math.max(10_000L, autoReplyCooldownSec * 1000L);
        if (lastSent != null && (nowMs - lastSent) < cooldownMs) {
            return;
        }
        lastAutoReplySentMs.put(dialogId, nowMs);

        // Expand template variables
        String senderName = "";
        long senderId = msg.getSenderId();
        if (senderId > 0) {
            TLRPC.User sender = mc.getUser(senderId);
            if (sender != null && sender.first_name != null) {
                senderName = sender.first_name;
            }
        }
        final String formattedReply = matchedReply
                .replace("{name}", senderName.isEmpty() ? "друг" : senderName)
                .replace("{time}", new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()))
                .replace("{date}", new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date()));

        AndroidUtilities.runOnUIThread(() -> {
            try {
                isInternalSend.set(Boolean.TRUE);
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(formattedReply, dialogId);
                params.notify = true;
                params.replyToMsg = dialogId < 0 ? msg : null;
                SendMessagesHelper.getInstance(currentAccount).sendMessage(params);
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                isInternalSend.set(Boolean.FALSE);
            }
        }, 650);
    }

    // ==================== AUTO-SAVE VOICES & ROUND VIDEOS ====================

    private static void ensureFileObserverRegistered(final int currentAccount) {
        if (!registeredFileObservers.add(currentAccount)) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(currentAccount).addObserver((id, account, args) -> {
                if (id == NotificationCenter.fileLoaded && args != null && args.length >= 2) {
                    String fileName = (String) args[0];
                    File finalFile = (File) args[1];
                    Boolean isRound = pendingAutoSaveFiles.remove(fileName);
                    if (isRound != null && finalFile != null && finalFile.exists()) {
                        saveMediaSilentlyToStorage(finalFile, isRound);
                    }
                }
            }, NotificationCenter.fileLoaded);
        });
    }

    private static void triggerAutoSaveVoiceOrRound(final int currentAccount, final MessageObject msg) {
        try {
            final boolean isRound = msg.isRoundVideo();
            File existing = FileLoader.getInstance(currentAccount).getPathToMessage(msg.messageOwner);
            if (existing != null && existing.exists() && existing.length() > 0) {
                saveMediaSilentlyToStorage(existing, isRound);
                return;
            }
            TLRPC.Document doc = msg.getDocument();
            if (doc != null) {
                String attachName = FileLoader.getAttachFileName(doc);
                if (!TextUtils.isEmpty(attachName)) {
                    pendingAutoSaveFiles.put(attachName, isRound);
                }
                // cacheType = 0 ensures even view-once voices/rounds can be saved cleanly
                AndroidUtilities.runOnUIThread(() ->
                        FileLoader.getInstance(currentAccount).loadFile(doc, msg, FileLoader.PRIORITY_NORMAL, 0)
                );
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void saveMediaSilentlyToStorage(final File sourceFile, final boolean isRoundVideo) {
        ioExecutor.execute(() -> {
            Context ctx = ApplicationLoader.applicationContext;
            if (ctx == null || sourceFile == null || !sourceFile.exists()) {
                return;
            }
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            String ext = isRoundVideo ? ".mp4" : ".ogg";
            String outName = (isRoundVideo ? "SyncGram_Round_" : "SyncGram_Voice_") + stamp + ext;
            String mime = isRoundVideo ? "video/mp4" : "audio/ogg";

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentResolver resolver = ctx.getContentResolver();
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, outName);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                            (isRoundVideo ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_DOWNLOADS) + "/SyncGram");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);

                    Uri collection = isRoundVideo
                            ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                            : MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    Uri itemUri = resolver.insert(collection, values);
                    if (itemUri != null) {
                        try (InputStream in = new FileInputStream(sourceFile);
                             OutputStream out = resolver.openOutputStream(itemUri)) {
                            if (out != null) {
                                byte[] buf = new byte[16384];
                                int len;
                                while ((len = in.read(buf)) > 0) {
                                    out.write(buf, 0, len);
                                }
                            }
                        }
                        values.clear();
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        resolver.update(itemUri, values, null, null);
                    }
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(
                            isRoundVideo ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_DOWNLOADS), "SyncGram");
                    if (!dir.exists()) {
                        dir.mkdirs();
                    }
                    File dest = new File(dir, outName);
                    try (InputStream in = new FileInputStream(sourceFile);
                         OutputStream out = new FileOutputStream(dest)) {
                        byte[] buf = new byte[16384];
                        int len;
                        while ((len = in.read(buf)) > 0) {
                            out.write(buf, 0, len);
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    // ==================== OUTGOING SLASH COMMAND INTERCEPTOR ====================

    /**
     * Intercepts SyncGram slash commands in SendMessagesHelper.sendMessage.
     * Returns true if the message was handled locally as a SyncGram command (and MUST NOT be sent to Telegram),
     * or false if normal sending should proceed (note: sendMessageParams.message may be transformed by /shrug, /mock, etc.).
     */
    public static boolean handleOutgoingCommand(final int currentAccount, final SendMessagesHelper.SendMessageParams params) {
        if (params == null || Boolean.TRUE.equals(isInternalSend.get()) || params.retryMessageObject != null) {
            return false;
        }
        String raw = params.message;
        if (TextUtils.isEmpty(raw)) {
            return false;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("/")) {
            return false;
        }
        // Escape hatch: "//mute" sends "/mute" literally!
        if (trimmed.startsWith("//")) {
            params.message = trimmed.substring(1);
            return false;
        }

        ensureLoaded();

        int spaceIdx = trimmed.indexOf(' ');
        String cmd = (spaceIdx > 0 ? trimmed.substring(0, spaceIdx) : trimmed).toLowerCase(Locale.ROOT);
        // Strip @botname suffix if any — if user explicitly targeted @somebot, let Telegram send it to the bot!
        if (cmd.contains("@")) {
            return false;
        }
        String arg = spaceIdx > 0 ? trimmed.substring(spaceIdx + 1).trim() : "";
        final long dialogId = params.peer;
        final MessageObject replyMsg = params.replyToMsg;

        switch (cmd) {
            case "/sg":
            case "/syncgram":
            case "/shelp":
            case "/commands": {
                showCommandsHelpDialog();
                return true;
            }
            case "/mute":
            case "/muteall": {
                boolean bothSides = "/muteall".equals(cmd);
                long targetId = dialogId;
                if (dialogId < 0 && replyMsg != null && replyMsg.getSenderId() != 0) {
                    targetId = replyMsg.getSenderId();
                }
                long durationMs = parseDurationMs(arg);
                setMute(targetId, durationMs, bothSides);
                String durLabel = durationMs == Long.MAX_VALUE ? "бессрочно" : formatDurationHuman(durationMs);
                showBulletin("Shadow Mute ВКЛ (" + durLabel + ")" + (bothSides ? " • удаление у обоих" : " • мгновенное удаление"));
                return true;
            }
            case "/unmute": {
                long targetId = dialogId;
                if (dialogId < 0 && replyMsg != null && replyMsg.getSenderId() != 0) {
                    unmute(replyMsg.getSenderId());
                }
                unmute(targetId);
                showBulletin("Shadow Mute снят для этого чата");
                return true;
            }
            case "/afk": {
                if ("off".equalsIgnoreCase(arg) || "выкл".equalsIgnoreCase(arg) || "0".equals(arg)) {
                    globalAfkEnabled = false;
                    save();
                    showBulletin("AFK-автоответчик выключен");
                } else {
                    if (!arg.isEmpty()) {
                        globalAfkMessage = arg;
                    }
                    globalAfkEnabled = true;
                    save();
                    showBulletin("AFK-автоответчик ВКЛ: " + globalAfkMessage);
                }
                return true;
            }
            case "/autoreply": {
                if (arg.isEmpty() || "off".equalsIgnoreCase(arg) || "выкл".equalsIgnoreCase(arg)) {
                    chatAutoReplies.remove(dialogId);
                    save();
                    showBulletin("Автоответ для этого чата отключён");
                } else {
                    chatAutoReplies.put(dialogId, arg);
                    save();
                    showBulletin("Автоответ для чата установлен");
                }
                return true;
            }
            case "/script": {
                handleScriptSubcommand(arg);
                return true;
            }
            case "/filter": {
                handleFilterSubcommand(arg);
                return true;
            }
            case "/autosave": {
                boolean enable = !("off".equalsIgnoreCase(arg) || "выкл".equalsIgnoreCase(arg) || "0".equals(arg));
                if (arg.isEmpty()) {
                    enable = !autoSaveMediaDialogs.contains(dialogId);
                }
                toggleAutoSaveDialog(dialogId, enable);
                showBulletin(enable ? "Авто-сохранение ГС и кружочков ВКЛ" : "Авто-сохранение ГС и кружочков ВЫКЛ");
                return true;
            }
            case "/autoread": {
                boolean enable = !("off".equalsIgnoreCase(arg) || "выкл".equalsIgnoreCase(arg) || "0".equals(arg));
                if (arg.isEmpty()) {
                    enable = !autoReadDialogs.contains(dialogId);
                }
                toggleAutoReadDialog(dialogId, enable);
                showBulletin(enable ? "Авто-чтение этого чата/канала ВКЛ" : "Авто-чтение ВЫКЛ");
                return true;
            }
            case "/ghost": {
                if ("on".equalsIgnoreCase(arg) || "вкл".equalsIgnoreCase(arg)) {
                    SyncGramConfig.ghostMode = true;
                } else if ("off".equalsIgnoreCase(arg) || "выкл".equalsIgnoreCase(arg)) {
                    SyncGramConfig.ghostMode = false;
                } else {
                    SyncGramConfig.ghostMode = !SyncGramConfig.ghostMode;
                }
                SyncGramConfig.save();
                showBulletin(SyncGramConfig.ghostMode ? "Ghost Mode ВКЛ" : "Ghost Mode ВЫКЛ");
                return true;
            }
            case "/ghostschedule": {
                handleGhostScheduleCommand(arg);
                return true;
            }
            case "/purge": {
                int count = 10;
                if (!arg.isEmpty()) {
                    try {
                        count = Math.max(1, Math.min(100, Integer.parseInt(arg.trim())));
                    } catch (NumberFormatException ignore) {
                    }
                }
                purgeOwnRecentMessages(currentAccount, dialogId, count);
                return true;
            }
            case "/readall": {
                markAllDialogsRead(currentAccount);
                return true;
            }
            case "/chatinfo":
            case "/sginfo": {
                showChatDiagnosticDialog(currentAccount, dialogId);
                return true;
            }
            case "/calc": {
                if (arg.isEmpty()) {
                    showBulletin("Пример: /calc (1250 * 4) + 300");
                    return true;
                }
                try {
                    double res = evalSimpleMath(arg);
                    String resStr = (res == Math.floor(res) && !Double.isInfinite(res))
                            ? String.valueOf((long) res)
                            : String.format(Locale.US, "%.4f", res);
                    AndroidUtilities.addToClipboard(resStr);
                    showBulletin(arg + " = " + resStr + " (скопировано)");
                } catch (Throwable e) {
                    showBulletin("Ошибка вычисления: " + arg);
                }
                return true;
            }
            case "/shrug": {
                params.message = (arg.isEmpty() ? "" : arg + " ") + "¯\\_(ツ)_/¯";
                return false;
            }
            case "/tableflip": {
                params.message = (arg.isEmpty() ? "" : arg + " ") + "(╯°□°）╯︵ ┻━┻";
                return false;
            }
            case "/mock": {
                if (arg.isEmpty()) return true;
                StringBuilder sb = new StringBuilder(arg.length());
                boolean upper = false;
                for (int i = 0; i < arg.length(); i++) {
                    char c = arg.charAt(i);
                    if (Character.isLetter(c)) {
                        sb.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                        upper = !upper;
                    } else {
                        sb.append(c);
                    }
                }
                params.message = sb.toString();
                return false;
            }
            default:
                return false;
        }
    }

    private static void handleScriptSubcommand(String arg) {
        if (arg.isEmpty() || "list".equalsIgnoreCase(arg)) {
            List<ScriptRule> list = getScriptRules();
            if (list.isEmpty()) {
                showBulletin("Скриптов нет. Добавь: /script привет = Привет, {name}!");
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                ScriptRule r = list.get(i);
                sb.append(i + 1).append(". «").append(r.trigger).append("» → ").append(r.response).append("\n");
            }
            showInfoAlert("Авто-скрипты SyncGram", sb.toString().trim());
            return;
        }
        if ("clear".equalsIgnoreCase(arg)) {
            clearScriptRules();
            showBulletin("Все авто-скрипты очищены");
            return;
        }
        String clean = arg.startsWith("add ") ? arg.substring(4).trim() : arg;
        int eq = clean.indexOf('=');
        if (eq <= 0 || eq >= clean.length() - 1) {
            showBulletin("Формат: /script триггер = ответ (доступно {name}, {time})");
            return;
        }
        String trig = clean.substring(0, eq).trim();
        String resp = clean.substring(eq + 1).trim();
        addScriptRule(trig, resp);
        showBulletin("Скрипт добавлен: «" + trig + "»");
    }

    private static void handleFilterSubcommand(String arg) {
        if (arg.isEmpty() || "list".equalsIgnoreCase(arg)) {
            Set<String> kws = getBlockedKeywordsSnapshot();
            if (kws.isEmpty()) {
                showBulletin("Фильтр слов пуст. Добавь: /filter add слово");
            } else {
                showInfoAlert("Фильтр авто-удаления слов", TextUtils.join("\n• ", kws));
            }
            return;
        }
        if ("clear".equalsIgnoreCase(arg)) {
            clearBlockedKeywords();
            showBulletin("Фильтр слов очищен");
            return;
        }
        if (arg.toLowerCase(Locale.ROOT).startsWith("del ")) {
            String w = arg.substring(4).trim();
            removeBlockedKeyword(w);
            showBulletin("Удалено из фильтра: " + w);
            return;
        }
        String w = arg.toLowerCase(Locale.ROOT).startsWith("add ") ? arg.substring(4).trim() : arg.trim();
        addBlockedKeyword(w);
        showBulletin("Слово добавлено в авто-удаление: «" + w + "»");
    }

    private static void handleGhostScheduleCommand(String arg) {
        if ("off".equalsIgnoreCase(arg) || "выкл".equalsIgnoreCase(arg)) {
            ghostScheduleEnabled = false;
            save();
            showBulletin("Расписание Ghost Mode отключено");
            return;
        }
        // Parse HH:MM-HH:MM
        int dash = arg.indexOf('-');
        if (dash > 0) {
            int s = parseTimeHHMM(arg.substring(0, dash).trim());
            int e = parseTimeHHMM(arg.substring(dash + 1).trim());
            if (s >= 0 && e >= 0) {
                ghostScheduleStartMinutes = s;
                ghostScheduleEndMinutes = e;
                ghostScheduleEnabled = true;
                save();
                showBulletin("Расписание Ghost Mode: " + getGhostScheduleDisplay());
                return;
            }
        }
        showBulletin("Формат: /ghostschedule 23:00-08:00 или /ghostschedule off");
    }

    private static int parseTimeHHMM(String s) {
        try {
            String[] parts = s.split(":");
            if (parts.length == 2) {
                int h = Integer.parseInt(parts[0].trim());
                int m = Integer.parseInt(parts[1].trim());
                if (h >= 0 && h < 24 && m >= 0 && m < 60) {
                    return h * 60 + m;
                }
            }
        } catch (Throwable ignore) {
        }
        return -1;
    }

    public static long parseDurationMs(String input) {
        if (TextUtils.isEmpty(input)) {
            return Long.MAX_VALUE;
        }
        String s = input.trim().toLowerCase(Locale.ROOT);
        if ("forever".equals(s) || "inf".equals(s) || "навсегда".equals(s)) {
            return Long.MAX_VALUE;
        }
        long multiplier = 60_000L; // default minutes
        StringBuilder numPart = new StringBuilder();
        StringBuilder unitPart = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                numPart.append(c);
            } else if (!Character.isWhitespace(c)) {
                unitPart.append(c);
            }
        }
        if (numPart.length() == 0) {
            return Long.MAX_VALUE;
        }
        long val;
        try {
            val = Long.parseLong(numPart.toString());
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
        if (val <= 0) {
            return Long.MAX_VALUE;
        }
        String u = unitPart.toString();
        if (u.startsWith("s") || u.startsWith("с")) {
            multiplier = 1_000L;
        } else if (u.startsWith("m") || u.startsWith("м")) {
            multiplier = 60_000L;
        } else if (u.startsWith("h") || u.startsWith("ч")) {
            multiplier = 3_600_000L;
        } else if (u.startsWith("d") || u.startsWith("д")) {
            multiplier = 86_400_000L;
        }
        return val * multiplier;
    }

    public static String formatDurationHuman(long ms) {
        if (ms <= 0 || ms == Long.MAX_VALUE) {
            return "бессрочно";
        }
        long sec = Math.max(1, ms / 1000L);
        if (sec < 60) return sec + " сек";
        long min = sec / 60;
        if (min < 60) return min + " мин";
        long hr = min / 60;
        if (hr < 24) return hr + " ч " + (min % 60 > 0 ? (min % 60) + " мин" : "");
        long days = hr / 24;
        return days + " дн";
    }

    private static void purgeOwnRecentMessages(final int currentAccount, final long dialogId, final int maxCount) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                MessagesController mc = MessagesController.getInstance(currentAccount);
                ArrayList<MessageObject> loadedMsgs = mc.dialogMessage.get(dialogId);
                ArrayList<Integer> toDelete = new ArrayList<>();
                if (loadedMsgs != null) {
                    for (MessageObject m : loadedMsgs) {
                        if (m != null && m.isOutOwner() && m.getId() > 0) {
                            toDelete.add(m.getId());
                            if (toDelete.size() >= maxCount) break;
                        }
                    }
                }
                // Also inspect current ChatActivity message list if open
                BaseFragment frag = LaunchActivity.getSafeLastFragment();
                if (toDelete.size() < maxCount && frag instanceof org.telegram.ui.ChatActivity) {
                    org.telegram.ui.ChatActivity ca = (org.telegram.ui.ChatActivity) frag;
                    if (ca.getDialogId() == dialogId && ca.messages != null) {
                        for (int i = 0; i < ca.messages.size() && toDelete.size() < maxCount; i++) {
                            MessageObject m = ca.messages.get(i);
                            if (m != null && m.isOutOwner() && m.getId() > 0 && !toDelete.contains(m.getId())) {
                                toDelete.add(m.getId());
                            }
                        }
                    }
                }
                if (toDelete.isEmpty()) {
                    showBulletin("Своих сообщений для очистки не найдено");
                    return;
                }
                mc.deleteMessages(toDelete, null, null, dialogId, 0, true, 0);
                showBulletin("Удалено своих сообщений: " + toDelete.size());
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static void markAllDialogsRead(final int currentAccount) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                MessagesController mc = MessagesController.getInstance(currentAccount);
                ArrayList<TLRPC.Dialog> dialogs = new ArrayList<>(mc.getAllDialogs());
                int count = 0;
                for (TLRPC.Dialog d : dialogs) {
                    if (d != null && d.unread_count > 0) {
                        mc.markDialogAsRead(d.id, d.top_message, d.top_message, d.last_message_date, false, 0, 0, true, 0);
                        count++;
                    }
                }
                showBulletin("Прочитано чатов: " + count);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static void showChatDiagnosticDialog(final int currentAccount, final long dialogId) {
        AndroidUtilities.runOnUIThread(() -> {
            MessagesController mc = MessagesController.getInstance(currentAccount);
            String title = "Диагностика чата (SyncGram)";
            StringBuilder sb = new StringBuilder();
            sb.append("Dialog ID: ").append(dialogId).append("\n");
            if (dialogId > 0) {
                TLRPC.User u = mc.getUser(dialogId);
                if (u != null) {
                    sb.append("Имя: ").append(UserObject.getUserName(u)).append("\n");
                    if (u.username != null) sb.append("Username: @").append(u.username).append("\n");
                    if (u.photo != null) sb.append("DC ID: ").append(u.photo.dc_id).append("\n");
                    sb.append("Premium: ").append(u.premium ? "Да" : "Нет").append(" | Бот: ").append(u.bot ? "Да" : "Нет").append("\n");
                }
            } else {
                TLRPC.Chat c = mc.getChat(-dialogId);
                if (c != null) {
                    sb.append("Название: ").append(c.title).append("\n");
                    sb.append("Chat ID: ").append(c.id).append("\n");
                    if (c.username != null) sb.append("Username: @").append(c.username).append("\n");
                    if (c.photo != null) sb.append("DC ID: ").append(c.photo.dc_id).append("\n");
                }
            }
            MuteRule mr = getActiveMuteRule(dialogId, 0);
            sb.append("\nShadow Mute: ").append(mr != null
                    ? ("Активен (" + formatDurationHuman(mr.expiresAtMs == Long.MAX_VALUE ? Long.MAX_VALUE : (mr.expiresAtMs - System.currentTimeMillis())) + ", удалено: " + mr.deletedCount + ")")
                    : "Выкл").append("\n");
            sb.append("Автоответ чата: ").append(chatAutoReplies.containsKey(dialogId) ? chatAutoReplies.get(dialogId) : "Выкл").append("\n");
            sb.append("Авто-сохранение ГС/кружков: ").append(isAutoSaveEnabledForDialog(dialogId) ? "ВКЛ" : "Выкл").append("\n");
            sb.append("Авто-чтение: ").append(isAutoReadEnabledForDialog(dialogId) ? "ВКЛ" : "Выкл").append("\n");
            sb.append("Ghost Mode сейчас: ").append(SyncGramConfig.isGhostModeActive() ? "ВКЛ" : "Выкл");
            showInfoAlert(title, sb.toString());
        });
    }

    public static void showCommandsHelpDialog() {
        String help =
                "• /mute [10m | 2h | 1d] — Shadow Mute: сообщения собеседника мгновенно удаляются и не доходят до тебя\n" +
                "• /muteall [время] — Shadow Mute с удалением сообщений у обоих\n" +
                "• /unmute — снять Shadow Mute с чата\n" +
                "• /afk <текст> | /afk off — глобальный умный автоответчик\n" +
                "• /autoreply <текст> | off — индивидуальный автоответ для этого чата\n" +
                "• /script триггер = ответ — авто-ответ по ключевому слову ({name}, {time})\n" +
                "• /script list | clear — список / очистка скриптов\n" +
                "• /filter add <слово> | list | clear — мгновенно удалять сообщения со словом\n" +
                "• /autosave [on|off] — авто-сохранение кружочков и ГС из этого чата\n" +
                "• /autoread [on|off] — авто-чтение постов в этом канале/чате\n" +
                "• /ghost [on|off] — переключить Ghost Mode\n" +
                "• /ghostschedule 23:00-08:00 | off — расписание Ghost Mode\n" +
                "• /purge [N] — быстро удалить свои последние N сообщений\n" +
                "• /readall — пометить все чаты прочитанными\n" +
                "• /sginfo — подробная карточка ID/DC и активных скриптов чата\n" +
                "• /calc <выражение> — быстрый калькулятор\n" +
                "• /shrug, /tableflip, /mock <текст> — текстовые макросы\n\n" +
                "Подсказка: чтобы отправить команду как обычный текст, напиши две косые черты (например //mute).";
        showInfoAlert("Слэш-команды SyncGram (/commands)", help);
    }

    private static void showInfoAlert(final String title, final String message) {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            if (fragment == null || fragment.getParentActivity() == null) {
                showBulletin(title);
                return;
            }
            new AlertDialog.Builder(fragment.getParentActivity())
                    .setTitle(title)
                    .setMessage(message)
                    .setPositiveButton("ОК", null)
                    .show();
        });
    }

    private static void showBulletin(final String text) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                BaseFragment fragment = LaunchActivity.getSafeLastFragment();
                BulletinFactory factory = fragment != null ? BulletinFactory.of(fragment) : BulletinFactory.global();
                if (factory != null) {
                    factory.createSimpleBulletin(R.raw.chats_infotip, text).show();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    // Simple recursive-descent math expression parser (+, -, *, /, parentheses)
    private static double evalSimpleMath(final String str) {
        return new Object() {
            int pos = -1, ch;
            void nextChar() { ch = (++pos < str.length()) ? str.charAt(pos) : -1; }
            boolean eat(int charToEat) {
                while (ch == ' ') nextChar();
                if (ch == charToEat) { nextChar(); return true; }
                return false;
            }
            double parse() {
                nextChar();
                double x = parseExpression();
                if (pos < str.length()) throw new RuntimeException("Unexpected: " + (char) ch);
                return x;
            }
            double parseExpression() {
                double x = parseTerm();
                for (;;) {
                    if (eat('+')) x += parseTerm();
                    else if (eat('-')) x -= parseTerm();
                    else return x;
                }
            }
            double parseTerm() {
                double x = parseFactor();
                for (;;) {
                    if (eat('*')) x *= parseFactor();
                    else if (eat('/')) x /= parseFactor();
                    else return x;
                }
            }
            double parseFactor() {
                if (eat('+')) return parseFactor();
                if (eat('-')) return -parseFactor();
                double x;
                int startPos = this.pos;
                if (eat('(')) {
                    x = parseExpression();
                    eat(')');
                } else if ((ch >= '0' && ch <= '9') || ch == '.') {
                    while ((ch >= '0' && ch <= '9') || ch == '.') nextChar();
                    x = Double.parseDouble(str.substring(startPos, this.pos));
                } else {
                    throw new RuntimeException("Unexpected: " + (char) ch);
                }
                return x;
            }
        }.parse();
    }
}
