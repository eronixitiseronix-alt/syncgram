package org.telegram.syncgram;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class SyncGramSettingsActivity extends UniversalFragment {

    private static final int ID_GHOST_MODE = 1;
    private static final int ID_GHOST_READ = 2;
    private static final int ID_GHOST_TYPING = 3;
    private static final int ID_GHOST_OFFLINE = 4;
    private static final int ID_GHOST_STORIES = 5;

    private static final int ID_SAVE_DELETED = 10;
    private static final int ID_SAVE_EDITS = 11;
    private static final int ID_CLEAR_HISTORY = 12;

    private static final int ID_SAVE_STORIES = 20;
    private static final int ID_SAVE_TTL_MEDIA = 21;

    private static final int ID_LIQUID_GLASS = 30;
    private static final int ID_LIQUID_GLASS_INTENSITY = 31;

    private static final int ID_HIDE_AD_BANNERS = 40;
    private static final int ID_CUSTOM_BANNER = 41;
    private static final int ID_BANNER_STYLE = 42;

    private SyncGramBannerView bannerView;

    @Override
    public View createView(Context context) {
        SyncGramConfig.ensureLoaded();
        bannerView = new SyncGramBannerView(context);
        return super.createView(context);
    }

    @Override
    protected CharSequence getTitle() {
        return "SyncGram";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        SyncGramConfig.ensureLoaded();

        if (bannerView != null) {
            bannerView.invalidate();
            items.add(UItem.asCustom(bannerView));
        }

        // Ghost Mode
        items.add(UItem.asHeader("Ghost Mode (Режим призрака)"));
        items.add(UItem.asCheck(ID_GHOST_MODE, "Включить Ghost Mode").setChecked(SyncGramConfig.ghostMode));
        items.add(UItem.asCheck(ID_GHOST_READ, "Не отправлять галочки прочтения").setChecked(SyncGramConfig.ghostDontReadMessages));
        items.add(UItem.asCheck(ID_GHOST_TYPING, "Не отправлять статус «печатает»").setChecked(SyncGramConfig.ghostDontSendTyping));
        items.add(UItem.asCheck(ID_GHOST_OFFLINE, "Всегда оставаться оффлайн").setChecked(SyncGramConfig.ghostOfflineStatus));
        items.add(UItem.asCheck(ID_GHOST_STORIES, "Анонимный просмотр историй").setChecked(SyncGramConfig.ghostAnonymousStories));
        items.add(UItem.asShadow("Когда Ghost Mode активен, собеседники не видят твой онлайн, ввод текста и прочтение. Анонимный просмотр историй работает даже при выключенном Ghost Mode."));

        // Anti-Delete & Edits
        items.add(UItem.asHeader("Удалённые сообщения и правки"));
        items.add(UItem.asCheck(ID_SAVE_DELETED, "Сохранять удалённые сообщения").setChecked(SyncGramConfig.saveDeletedMessages));
        items.add(UItem.asCheck(ID_SAVE_EDITS, "Сохранять историю редактирований").setChecked(SyncGramConfig.saveEditHistory));
        items.add(UItem.asButton(ID_CLEAR_HISTORY, "Очистить локальную базу удалённых", ""));
        items.add(UItem.asShadow("Удалённые собеседником сообщения остаются в чате с пометкой 🗑."));

        // Stories & Self-Destructing Media
        items.add(UItem.asHeader("Истории и сгорающие медиа"));
        items.add(UItem.asCheck(ID_SAVE_STORIES, "Сохранение чужих историй (и скриншоты)").setChecked(SyncGramConfig.saveStories));
        items.add(UItem.asCheck(ID_SAVE_TTL_MEDIA, "Сохранение сгорающих фото и видео").setChecked(SyncGramConfig.saveSecretMedia));
        items.add(UItem.asShadow("Разблокирует кнопку сохранения в галерею для любых сторис и исчезающих фото/видео (TTL), а также снимает запрет на скриншоты."));

        // Liquid Glass
        items.add(UItem.asHeader("Liquid Glass"));
        items.add(UItem.asCheck(ID_LIQUID_GLASS, "Эффект Liquid Glass").setChecked(SyncGramConfig.liquidGlassEnabled));
        items.add(UItem.asButton(ID_LIQUID_GLASS_INTENSITY, "Интенсивность стекла", SyncGramConfig.liquidGlassIntensity + "%"));
        items.add(UItem.asShadow("Полупрозрачное стекло с бликами и мягким блюром для шапки, панелей и поля ввода."));

        // Banners
        items.add(UItem.asHeader("Баннеры"));
        items.add(UItem.asCheck(ID_HIDE_AD_BANNERS, "Убрать рекламные баннеры Telegram").setChecked(SyncGramConfig.hideAdBanners));
        items.add(UItem.asCheck(ID_CUSTOM_BANNER, "Кастомный баннер в профиле").setChecked(SyncGramConfig.customBannerEnabled));
        items.add(UItem.asButton(ID_BANNER_STYLE, "Стиль баннера", SyncGramConfig.getBannerStyleName(SyncGramConfig.customBannerStyle)));
        items.add(UItem.asShadow("SyncGram Mod • Собрано на чистых исходниках Telegram Android."));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_GHOST_MODE:
                SyncGramConfig.ghostMode = !SyncGramConfig.ghostMode;
                SyncGramConfig.save();
                break;
            case ID_GHOST_READ:
                SyncGramConfig.ghostDontReadMessages = !SyncGramConfig.ghostDontReadMessages;
                SyncGramConfig.save();
                break;
            case ID_GHOST_TYPING:
                SyncGramConfig.ghostDontSendTyping = !SyncGramConfig.ghostDontSendTyping;
                SyncGramConfig.save();
                break;
            case ID_GHOST_OFFLINE:
                SyncGramConfig.ghostOfflineStatus = !SyncGramConfig.ghostOfflineStatus;
                SyncGramConfig.save();
                break;
            case ID_GHOST_STORIES:
                SyncGramConfig.ghostAnonymousStories = !SyncGramConfig.ghostAnonymousStories;
                SyncGramConfig.save();
                break;
            case ID_SAVE_DELETED:
                SyncGramConfig.saveDeletedMessages = !SyncGramConfig.saveDeletedMessages;
                SyncGramConfig.save();
                break;
            case ID_SAVE_EDITS:
                SyncGramConfig.saveEditHistory = !SyncGramConfig.saveEditHistory;
                SyncGramConfig.save();
                break;
            case ID_CLEAR_HISTORY:
                new AlertDialog.Builder(getContext())
                        .setTitle("Очистить базу SyncGram?")
                        .setMessage("Все сохранённые метки удалённых сообщений и история редактирований будут очищены.")
                        .setPositiveButton("Очистить", (d, w) -> {
                            SyncGramMessageStore.clearAll();
                            BulletinFactory.of(this).createSimpleBulletin(org.telegram.messenger.R.raw.ic_delete, "База SyncGram очищена").show();
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
                return;
            case ID_SAVE_STORIES:
                SyncGramConfig.saveStories = !SyncGramConfig.saveStories;
                SyncGramConfig.save();
                break;
            case ID_SAVE_TTL_MEDIA:
                SyncGramConfig.saveSecretMedia = !SyncGramConfig.saveSecretMedia;
                SyncGramConfig.save();
                break;
            case ID_LIQUID_GLASS:
                SyncGramConfig.liquidGlassEnabled = !SyncGramConfig.liquidGlassEnabled;
                SyncGramConfig.save();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                break;
            case ID_LIQUID_GLASS_INTENSITY:
                final int[] values = {35, 55, 68, 85, 95};
                final CharSequence[] labels = {"35% (Лёгкий)", "55% (Мягкий)", "68% (Стандарт)", "85% (Насыщенный)", "95% (Максимум)"};
                new AlertDialog.Builder(getContext())
                        .setTitle("Интенсивность Liquid Glass")
                        .setItems(labels, (dialog, which) -> {
                            SyncGramConfig.liquidGlassIntensity = values[which];
                            SyncGramConfig.save();
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                        })
                        .show();
                return;
            case ID_HIDE_AD_BANNERS:
                SyncGramConfig.hideAdBanners = !SyncGramConfig.hideAdBanners;
                SyncGramConfig.save();
                break;
            case ID_CUSTOM_BANNER:
                SyncGramConfig.customBannerEnabled = !SyncGramConfig.customBannerEnabled;
                SyncGramConfig.save();
                break;
            case ID_BANNER_STYLE:
                final CharSequence[] styles = {"Aurora Neon", "Ocean Glass", "Sunset Pulse", "Midnight Carbon"};
                new AlertDialog.Builder(getContext())
                        .setTitle("Стиль баннера")
                        .setItems(styles, (dialog, which) -> {
                            SyncGramConfig.customBannerStyle = which;
                            SyncGramConfig.save();
                            if (bannerView != null) {
                                bannerView.invalidate();
                            }
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                        })
                        .show();
                return;
        }
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
