package org.telegram.syncgram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

public final class SyncGramConfig {

    private static final String PREFS_NAME = "syncgram_config";

    public static final int BANNER_STYLE_AURORA = 0;
    public static final int BANNER_STYLE_OCEAN = 1;
    public static final int BANNER_STYLE_SUNSET = 2;
    public static final int BANNER_STYLE_MIDNIGHT = 3;

    private static volatile boolean loaded = false;

    // Ghost Mode
    public static volatile boolean ghostMode = false;
    public static volatile boolean ghostDontReadMessages = true;
    public static volatile boolean ghostDontSendTyping = true;
    public static volatile boolean ghostOfflineStatus = true;
    public static volatile boolean ghostAnonymousStories = true;

    // Anti-Delete & Edit History
    public static volatile boolean saveDeletedMessages = true;
    public static volatile boolean saveEditHistory = true;
    public static volatile String deletedMessageMark = "\uD83D\uDDD1";

    // Stories & TTL Media
    public static volatile boolean saveStories = true;
    public static volatile boolean saveSecretMedia = true;

    // Liquid Glass UI
    public static volatile boolean liquidGlassEnabled = true;
    public static volatile int liquidGlassIntensity = 68; // 0..100

    // Banners
    public static volatile boolean hideAdBanners = true;
    public static volatile boolean customBannerEnabled = true;
    public static volatile int customBannerStyle = BANNER_STYLE_AURORA;

    private SyncGramConfig() {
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
        synchronized (SyncGramConfig.class) {
            if (loaded) {
                return;
            }
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return;
            }
            ghostMode = prefs.getBoolean("ghostMode", false);
            ghostDontReadMessages = prefs.getBoolean("ghostDontReadMessages", true);
            ghostDontSendTyping = prefs.getBoolean("ghostDontSendTyping", true);
            ghostOfflineStatus = prefs.getBoolean("ghostOfflineStatus", true);
            ghostAnonymousStories = prefs.getBoolean("ghostAnonymousStories", true);

            saveDeletedMessages = prefs.getBoolean("saveDeletedMessages", true);
            saveEditHistory = prefs.getBoolean("saveEditHistory", true);
            deletedMessageMark = prefs.getString("deletedMessageMark", "\uD83D\uDDD1");

            saveStories = prefs.getBoolean("saveStories", true);
            saveSecretMedia = prefs.getBoolean("saveSecretMedia", true);

            liquidGlassEnabled = prefs.getBoolean("liquidGlassEnabled", true);
            liquidGlassIntensity = prefs.getInt("liquidGlassIntensity", 68);

            hideAdBanners = prefs.getBoolean("hideAdBanners", true);
            customBannerEnabled = prefs.getBoolean("customBannerEnabled", true);
            customBannerStyle = prefs.getInt("customBannerStyle", BANNER_STYLE_AURORA);

            loaded = true;
        }
    }

    public static void save() {
        SharedPreferences prefs = getPrefs();
        if (prefs == null) {
            return;
        }
        prefs.edit()
                .putBoolean("ghostMode", ghostMode)
                .putBoolean("ghostDontReadMessages", ghostDontReadMessages)
                .putBoolean("ghostDontSendTyping", ghostDontSendTyping)
                .putBoolean("ghostOfflineStatus", ghostOfflineStatus)
                .putBoolean("ghostAnonymousStories", ghostAnonymousStories)
                .putBoolean("saveDeletedMessages", saveDeletedMessages)
                .putBoolean("saveEditHistory", saveEditHistory)
                .putString("deletedMessageMark", deletedMessageMark)
                .putBoolean("saveStories", saveStories)
                .putBoolean("saveSecretMedia", saveSecretMedia)
                .putBoolean("liquidGlassEnabled", liquidGlassEnabled)
                .putInt("liquidGlassIntensity", liquidGlassIntensity)
                .putBoolean("hideAdBanners", hideAdBanners)
                .putBoolean("customBannerEnabled", customBannerEnabled)
                .putInt("customBannerStyle", customBannerStyle)
                .apply();
    }

    public static boolean isGhostReadEnabled() {
        ensureLoaded();
        return ghostMode && ghostDontReadMessages;
    }

    public static boolean isGhostTypingEnabled() {
        ensureLoaded();
        return ghostMode && ghostDontSendTyping;
    }

    public static boolean isGhostOfflineEnabled() {
        ensureLoaded();
        return ghostMode && ghostOfflineStatus;
    }

    public static boolean isAnonymousStoriesEnabled() {
        ensureLoaded();
        return ghostAnonymousStories || ghostMode;
    }

    public static boolean isSaveDeletedEnabled() {
        ensureLoaded();
        return saveDeletedMessages;
    }

    public static boolean isSaveEditHistoryEnabled() {
        ensureLoaded();
        return saveEditHistory;
    }

    public static boolean isSaveStoriesEnabled() {
        ensureLoaded();
        return saveStories;
    }

    public static boolean isSaveSecretMediaEnabled() {
        ensureLoaded();
        return saveSecretMedia;
    }

    public static boolean isLiquidGlassEnabled() {
        ensureLoaded();
        return liquidGlassEnabled;
    }

    public static boolean isHideAdBannersEnabled() {
        ensureLoaded();
        return hideAdBanners;
    }

    public static boolean isCustomBannerEnabled() {
        ensureLoaded();
        return customBannerEnabled;
    }

    public static String getBannerStyleName(int style) {
        switch (style) {
            case BANNER_STYLE_OCEAN:
                return "Ocean Glass";
            case BANNER_STYLE_SUNSET:
                return "Sunset Pulse";
            case BANNER_STYLE_MIDNIGHT:
                return "Midnight Carbon";
            case BANNER_STYLE_AURORA:
            default:
                return "Aurora Neon";
        }
    }
}
