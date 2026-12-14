package org.telegram.syncgram;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

public final class SyncGramConfig {

    private static final String PREFS_NAME = "syncgram_config";

    public static final int BANNER_STYLE_AURORA = 0;
    public static final int BANNER_STYLE_OCEAN = 1;
    public static final int BANNER_STYLE_SUNSET = 2;
    public static final int BANNER_STYLE_CYBER = 3;
    public static final int BANNER_STYLE_PLASMA = 4;
    public static final int BANNER_STYLE_MIDNIGHT = 5;
    public static final int BANNER_STYLE_CUSTOM_IMAGE = 6;

    private static volatile boolean loaded = false;

    // Ghost Mode 2.0
    public static volatile boolean ghostMode = false;
    public static volatile boolean ghostDontReadMessages = true;
    public static volatile boolean ghostDontSendTyping = true;
    public static volatile boolean ghostOfflineStatus = true;
    public static volatile boolean ghostAnonymousStories = true;
    public static volatile boolean ghostQuickToggle = true;

    // Anti-Delete & Edit History
    public static volatile boolean saveDeletedMessages = true;
    public static volatile boolean saveEditHistory = true;
    public static volatile boolean protectClearHistory = true;
    public static volatile String deletedMessageMark = "\uD83D\uDDD1";

    // Privacy & Anti-Restrictions
    public static volatile boolean bypassNoForwards = true;
    public static volatile boolean saveStories = true;
    public static volatile boolean saveSecretMedia = true;
    public static volatile boolean hidePhoneNumber = false;
    public static volatile boolean unlimitedAccounts = true;

    // Chat QoL & UI
    public static volatile boolean showUserIds = true;
    public static volatile boolean showSecondsInTime = false;
    public static volatile boolean disableNextChannelSwipe = false;
    public static volatile boolean hideStories = false;
    public static volatile boolean disableProximitySensor = false;
    public static volatile boolean confirmCalls = true;

    // Liquid Glass 2.0
    public static volatile boolean liquidGlassEnabled = true;
    public static volatile boolean liquidGlassActionBar = true;
    public static volatile boolean liquidGlassInputBar = true;
    public static volatile int liquidGlassIntensity = 60; // 20..95

    // Animated & Custom Banners
    public static volatile boolean hideAdBanners = true;
    public static volatile boolean customBannerEnabled = true;
    public static volatile boolean customBannerAnimated = true;
    public static volatile int customBannerStyle = BANNER_STYLE_AURORA;
    public static volatile String customBannerImagePath = "";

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
            ghostQuickToggle = prefs.getBoolean("ghostQuickToggle", true);

            saveDeletedMessages = prefs.getBoolean("saveDeletedMessages", true);
            saveEditHistory = prefs.getBoolean("saveEditHistory", true);
            protectClearHistory = prefs.getBoolean("protectClearHistory", true);
            deletedMessageMark = prefs.getString("deletedMessageMark", "\uD83D\uDDD1");

            bypassNoForwards = prefs.getBoolean("bypassNoForwards", true);
            saveStories = prefs.getBoolean("saveStories", true);
            saveSecretMedia = prefs.getBoolean("saveSecretMedia", true);
            hidePhoneNumber = prefs.getBoolean("hidePhoneNumber", false);
            unlimitedAccounts = prefs.getBoolean("unlimitedAccounts", true);

            showUserIds = prefs.getBoolean("showUserIds", true);
            showSecondsInTime = prefs.getBoolean("showSecondsInTime", false);
            disableNextChannelSwipe = prefs.getBoolean("disableNextChannelSwipe", false);
            hideStories = prefs.getBoolean("hideStories", false);
            disableProximitySensor = prefs.getBoolean("disableProximitySensor", false);
            confirmCalls = prefs.getBoolean("confirmCalls", true);

            liquidGlassEnabled = prefs.getBoolean("liquidGlassEnabled", true);
            liquidGlassActionBar = prefs.getBoolean("liquidGlassActionBar", true);
            liquidGlassInputBar = prefs.getBoolean("liquidGlassInputBar", true);
            liquidGlassIntensity = prefs.getInt("liquidGlassIntensity", 60);

            hideAdBanners = prefs.getBoolean("hideAdBanners", true);
            customBannerEnabled = prefs.getBoolean("customBannerEnabled", true);
            customBannerAnimated = prefs.getBoolean("customBannerAnimated", true);
            customBannerStyle = prefs.getInt("customBannerStyle", BANNER_STYLE_AURORA);
            customBannerImagePath = prefs.getString("customBannerImagePath", "");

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
                .putBoolean("ghostQuickToggle", ghostQuickToggle)
                .putBoolean("saveDeletedMessages", saveDeletedMessages)
                .putBoolean("saveEditHistory", saveEditHistory)
                .putBoolean("protectClearHistory", protectClearHistory)
                .putString("deletedMessageMark", deletedMessageMark)
                .putBoolean("bypassNoForwards", bypassNoForwards)
                .putBoolean("saveStories", saveStories)
                .putBoolean("saveSecretMedia", saveSecretMedia)
                .putBoolean("hidePhoneNumber", hidePhoneNumber)
                .putBoolean("unlimitedAccounts", unlimitedAccounts)
                .putBoolean("showUserIds", showUserIds)
                .putBoolean("showSecondsInTime", showSecondsInTime)
                .putBoolean("disableNextChannelSwipe", disableNextChannelSwipe)
                .putBoolean("hideStories", hideStories)
                .putBoolean("disableProximitySensor", disableProximitySensor)
                .putBoolean("confirmCalls", confirmCalls)
                .putBoolean("liquidGlassEnabled", liquidGlassEnabled)
                .putBoolean("liquidGlassActionBar", liquidGlassActionBar)
                .putBoolean("liquidGlassInputBar", liquidGlassInputBar)
                .putInt("liquidGlassIntensity", liquidGlassIntensity)
                .putBoolean("hideAdBanners", hideAdBanners)
                .putBoolean("customBannerEnabled", customBannerEnabled)
                .putBoolean("customBannerAnimated", customBannerAnimated)
                .putInt("customBannerStyle", customBannerStyle)
                .putString("customBannerImagePath", customBannerImagePath != null ? customBannerImagePath : "")
                .apply();
    }

    public static boolean isGhostModeActive() {
        ensureLoaded();
        return ghostMode || SyncGramAutomationManager.isScheduledGhostActiveNow();
    }

    public static boolean isGhostReadEnabled() {
        ensureLoaded();
        return isGhostModeActive() && ghostDontReadMessages;
    }

    public static boolean isGhostTypingEnabled() {
        ensureLoaded();
        return isGhostModeActive() && ghostDontSendTyping;
    }

    public static boolean isGhostOfflineEnabled() {
        ensureLoaded();
        return isGhostModeActive() && ghostOfflineStatus;
    }

    public static boolean isAnonymousStoriesEnabled() {
        ensureLoaded();
        return ghostAnonymousStories || isGhostModeActive();
    }

    public static boolean isSaveDeletedEnabled() {
        ensureLoaded();
        return saveDeletedMessages;
    }

    public static boolean isSaveEditHistoryEnabled() {
        ensureLoaded();
        return saveEditHistory;
    }

    public static boolean isProtectClearHistoryEnabled() {
        ensureLoaded();
        return protectClearHistory;
    }

    public static boolean isBypassNoForwardsEnabled() {
        ensureLoaded();
        return bypassNoForwards;
    }

    public static boolean isSaveStoriesEnabled() {
        ensureLoaded();
        return saveStories;
    }

    public static boolean isSaveSecretMediaEnabled() {
        ensureLoaded();
        return saveSecretMedia;
    }

    public static boolean isHidePhoneNumberEnabled() {
        ensureLoaded();
        return hidePhoneNumber;
    }

    public static boolean isUnlimitedAccountsEnabled() {
        ensureLoaded();
        return unlimitedAccounts;
    }

    public static boolean isShowUserIdsEnabled() {
        ensureLoaded();
        return showUserIds;
    }

    public static boolean isShowSecondsEnabled() {
        ensureLoaded();
        return showSecondsInTime;
    }

    public static boolean isDisableNextChannelSwipeEnabled() {
        ensureLoaded();
        return disableNextChannelSwipe;
    }

    public static boolean isHideStoriesEnabled() {
        ensureLoaded();
        return hideStories;
    }

    public static boolean isDisableProximityEnabled() {
        ensureLoaded();
        return disableProximitySensor;
    }

    public static boolean isConfirmCallsEnabled() {
        ensureLoaded();
        return confirmCalls;
    }

    public static boolean isLiquidGlassEnabled() {
        ensureLoaded();
        return liquidGlassEnabled;
    }

    public static boolean isLiquidGlassActionBarEnabled() {
        ensureLoaded();
        return liquidGlassEnabled && liquidGlassActionBar;
    }

    public static boolean isLiquidGlassInputBarEnabled() {
        ensureLoaded();
        return liquidGlassEnabled && liquidGlassInputBar;
    }

    public static boolean isHideAdBannersEnabled() {
        ensureLoaded();
        return hideAdBanners;
    }

    public static boolean isCustomBannerEnabled() {
        ensureLoaded();
        return customBannerEnabled;
    }

    public static boolean isCustomBannerAnimated() {
        ensureLoaded();
        return customBannerEnabled && customBannerAnimated;
    }

    public static String getBannerStyleName(int style) {
        switch (style) {
            case BANNER_STYLE_OCEAN:
                return "Ocean Glass (Волны)";
            case BANNER_STYLE_SUNSET:
                return "Sunset Pulse (Закат)";
            case BANNER_STYLE_CYBER:
                return "Cyber Matrix (Неон)";
            case BANNER_STYLE_PLASMA:
                return "Liquid Plasma (Сферы)";
            case BANNER_STYLE_MIDNIGHT:
                return "Midnight Carbon (Тёмный)";
            case BANNER_STYLE_CUSTOM_IMAGE:
                return "Своё фото из галереи";
            case BANNER_STYLE_AURORA:
            default:
                return "Aurora Neon (Сияние)";
        }
    }
}
