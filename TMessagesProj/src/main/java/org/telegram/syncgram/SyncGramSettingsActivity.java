package org.telegram.syncgram;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;

import org.telegram.messenger.LiteMode;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class SyncGramSettingsActivity extends UniversalFragment {

    private static final int REQUEST_PICK_BANNER = 7742;

    // Ghost Mode
    private static final int ID_GHOST_MODE = 1;
    private static final int ID_GHOST_READ = 2;
    private static final int ID_GHOST_TYPING = 3;
    private static final int ID_GHOST_OFFLINE = 4;
    private static final int ID_GHOST_STORIES = 5;
    private static final int ID_GHOST_QUICK = 6;

    // Anti-Delete & Edits
    private static final int ID_SAVE_DELETED = 10;
    private static final int ID_SAVE_EDITS = 11;
    private static final int ID_PROTECT_CLEAR = 12;
    private static final int ID_DELETED_MARK = 13;
    private static final int ID_CLEAR_HISTORY = 14;

    // Privacy & Anti-Restrictions
    private static final int ID_BYPASS_NOFORWARDS = 20;
    private static final int ID_SAVE_STORIES = 21;
    private static final int ID_SAVE_TTL_MEDIA = 22;
    private static final int ID_HIDE_PHONE = 23;
    private static final int ID_UNLIMITED_ACCOUNTS = 24;

    // Liquid Glass 2.0
    private static final int ID_LIQUID_GLASS = 30;
    private static final int ID_LIQUID_GLASS_BAR = 31;
    private static final int ID_LIQUID_GLASS_INPUT = 32;
    private static final int ID_LIQUID_GLASS_INTENSITY = 33;

    // Animated & Custom Banners
    private static final int ID_HIDE_AD_BANNERS = 40;
    private static final int ID_CUSTOM_BANNER = 41;
    private static final int ID_BANNER_ANIMATED = 42;
    private static final int ID_BANNER_STYLE = 43;
    private static final int ID_BANNER_PICK_PHOTO = 44;

    // Chat QoL
    private static final int ID_SHOW_IDS = 50;
    private static final int ID_SHOW_SECONDS = 51;
    private static final int ID_DISABLE_NEXT_CHANNEL = 52;
    private static final int ID_HIDE_STORIES = 53;

    private static final int ID_AUTOMATION_SCREEN = 70;
    private static final int ID_COMMANDS_HELP = 71;

    private SyncGramBannerView bannerView;

    @Override
    public View createView(Context context) {
        SyncGramConfig.ensureLoaded();
        bannerView = new SyncGramBannerView(context);
        return super.createView(context);
    }

    @Override
    protected CharSequence getTitle() {
        return "SyncGram v3.0";
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_BANNER && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null && getContext() != null) {
                String savedPath = SyncGramBannerView.copyBannerImageFromUri(getContext(), uri);
                if (savedPath != null) {
                    SyncGramConfig.customBannerImagePath = savedPath;
                    SyncGramConfig.customBannerStyle = SyncGramConfig.BANNER_STYLE_CUSTOM_IMAGE;
                    SyncGramConfig.customBannerEnabled = true;
                    SyncGramConfig.save();
                    if (bannerView != null) {
                        bannerView.invalidate();
                    }
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, "Свой баннер установлен!").show();
                }
            }
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        SyncGramConfig.ensureLoaded();

        if (bannerView != null) {
            bannerView.invalidate();
            items.add(UItem.asCustom(bannerView));
        }

        // Smart Automation, Auto-Responder & Slash Commands
        SyncGramAutomationManager.ensureLoaded();
        items.add(UItem.asHeader("Автоответчик, /mute и Авто-скрипты"));
        items.add(UItem.asButton(ID_AUTOMATION_SCREEN, "Управление автоответчиком и скриптами",
                SyncGramAutomationManager.globalAfkEnabled ? "AFK ВКЛ" : "Настроить"));
        items.add(UItem.asButton(ID_COMMANDS_HELP, "Слэш-команды в чатах (/mute, /afk, /purge...)", "Список"));
        items.add(UItem.asShadow("Управляй чатами командами: /mute 10m (мгновенно удаляет сообщения собеседника), /autoreply, /script, /filter, /autosave ГС и кружочков, /autoread каналов, расписание Ghost Mode."));

        // Animated Banners
        items.add(UItem.asHeader("Анимированные баннеры и реклама"));
        items.add(UItem.asCheck(ID_CUSTOM_BANNER, "Кастомный баннер в профиле").setChecked(SyncGramConfig.customBannerEnabled));
        items.add(UItem.asCheck(ID_BANNER_ANIMATED, "Анимация фона (60 FPS)").setChecked(SyncGramConfig.customBannerAnimated));
        items.add(UItem.asButton(ID_BANNER_STYLE, "Стиль баннера", SyncGramConfig.getBannerStyleName(SyncGramConfig.customBannerStyle)));
        items.add(UItem.asButton(ID_BANNER_PICK_PHOTO, "Выбрать своё фото из галереи",
                SyncGramConfig.customBannerImagePath != null && !SyncGramConfig.customBannerImagePath.isEmpty() ? "Выбрано" : "Открыть"));
        items.add(UItem.asCheck(ID_HIDE_AD_BANNERS, "Убрать рекламные баннеры Telegram").setChecked(SyncGramConfig.hideAdBanners));
        items.add(UItem.asShadow("Живые анимированные фоны или своя картинка в профиле с автоматическим затемнением, чтобы текст всегда хорошо читался."));

        // Liquid Glass 2.0
        items.add(UItem.asHeader("Liquid Glass 2.0"));
        items.add(UItem.asCheck(ID_LIQUID_GLASS, "Включить Liquid Glass").setChecked(SyncGramConfig.liquidGlassEnabled));
        items.add(UItem.asCheck(ID_LIQUID_GLASS_BAR, "Стекло на шапке (ActionBar)").setChecked(SyncGramConfig.liquidGlassActionBar));
        items.add(UItem.asCheck(ID_LIQUID_GLASS_INPUT, "Стекло на поле ввода чата").setChecked(SyncGramConfig.liquidGlassInputBar));
        items.add(UItem.asButton(ID_LIQUID_GLASS_INTENSITY, "Интенсивность стекла", SyncGramConfig.liquidGlassIntensity + "%"));
        items.add(UItem.asShadow("Адаптивное матовое стекло без зазоров с сохранением чёткости текста на светлой и тёмной темах."));

        // Ghost Mode 2.0
        items.add(UItem.asHeader("Ghost Mode 2.0 (Режим призрака)"));
        items.add(UItem.asCheck(ID_GHOST_MODE, "Включить Ghost Mode").setChecked(SyncGramConfig.ghostMode));
        items.add(UItem.asCheck(ID_GHOST_READ, "Не отправлять галочки прочтения").setChecked(SyncGramConfig.ghostDontReadMessages));
        items.add(UItem.asCheck(ID_GHOST_TYPING, "Не отправлять «печатает» / «записывает»").setChecked(SyncGramConfig.ghostDontSendTyping));
        items.add(UItem.asCheck(ID_GHOST_OFFLINE, "Всегда оставаться оффлайн").setChecked(SyncGramConfig.ghostOfflineStatus));
        items.add(UItem.asCheck(ID_GHOST_STORIES, "Анонимный просмотр историй").setChecked(SyncGramConfig.ghostAnonymousStories));
        items.add(UItem.asCheck(ID_GHOST_QUICK, "Быстрая кнопка Ghost в шапке чатов").setChecked(SyncGramConfig.ghostQuickToggle));
        items.add(UItem.asShadow("Анонимный просмотр историй работает даже при выключенном Ghost Mode."));

        // Anti-Delete & Edit History
        items.add(UItem.asHeader("Анти-удаление и История правок"));
        items.add(UItem.asCheck(ID_SAVE_DELETED, "Сохранять удалённые сообщения").setChecked(SyncGramConfig.saveDeletedMessages));
        items.add(UItem.asCheck(ID_SAVE_EDITS, "Сохранять историю редактирований").setChecked(SyncGramConfig.saveEditHistory));
        items.add(UItem.asCheck(ID_PROTECT_CLEAR, "Защита от очистки чата собеседником").setChecked(SyncGramConfig.protectClearHistory));
        items.add(UItem.asButton(ID_DELETED_MARK, "Метка удалённого сообщения", SyncGramConfig.deletedMessageMark));
        items.add(UItem.asButton(ID_CLEAR_HISTORY, "Очистить локальную базу удалённых", ""));
        items.add(UItem.asShadow("Нажми на отредактированное сообщение -> «История правок», чтобы посмотреть все предыдущие версии текста."));

        // Privacy & Anti-Restrictions
        items.add(UItem.asHeader("Приватность, Снятие ограничений и Аккаунты"));
        items.add(UItem.asCheck(ID_UNLIMITED_ACCOUNTS, "Безлимит аккаунтов (до 32 акк.)").setChecked(SyncGramConfig.unlimitedAccounts));
        items.add(UItem.asCheck(ID_BYPASS_NOFORWARDS, "Снять запрет копирования и пересылки").setChecked(SyncGramConfig.bypassNoForwards));
        items.add(UItem.asCheck(ID_SAVE_STORIES, "Сохранение чужих историй и скриншоты").setChecked(SyncGramConfig.saveStories));
        items.add(UItem.asCheck(ID_SAVE_TTL_MEDIA, "Сохранение сгорающих фото и видео (TTL)").setChecked(SyncGramConfig.saveSecretMedia));
        items.add(UItem.asCheck(ID_HIDE_PHONE, "Скрыть номер телефона в настройках").setChecked(SyncGramConfig.hidePhoneNumber));
        items.add(UItem.asShadow("Позволяет добавлять до 32 аккаунтов без Premium, копировать/сохранять контент из защищённых каналов и сгорающих медиа."));

        // Chat QoL
        items.add(UItem.asHeader("Удобство в чатах и профилях"));
        items.add(UItem.asCheck(ID_SHOW_IDS, "Показывать ID и DC в профиле").setChecked(SyncGramConfig.showUserIds));
        items.add(UItem.asCheck(ID_SHOW_SECONDS, "Показывать секунды во времени (ЧЧ:ММ:СС)").setChecked(SyncGramConfig.showSecondsInTime));
        items.add(UItem.asCheck(ID_DISABLE_NEXT_CHANNEL, "Отключить переход на следующий канал").setChecked(SyncGramConfig.disableNextChannelSwipe));
        items.add(UItem.asCheck(ID_HIDE_STORIES, "Скрыть панель историй в списке чатов").setChecked(SyncGramConfig.hideStories));
        items.add(UItem.asShadow("SyncGram v3.0 • Чистые исходники Telegram Android (без чужих форков)."));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_AUTOMATION_SCREEN:
                presentFragment(new SyncGramAutomationActivity());
                return;
            case ID_COMMANDS_HELP:
                SyncGramAutomationManager.showCommandsHelpDialog();
                return;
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
            case ID_GHOST_QUICK:
                SyncGramConfig.ghostQuickToggle = !SyncGramConfig.ghostQuickToggle;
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
            case ID_PROTECT_CLEAR:
                SyncGramConfig.protectClearHistory = !SyncGramConfig.protectClearHistory;
                SyncGramConfig.save();
                break;
            case ID_DELETED_MARK: {
                final String[] marks = {"\uD83D\uDDD1", "удалено", "[del]", "\u274C", "\u26A0"};
                new AlertDialog.Builder(getContext())
                        .setTitle("Метка удалённого сообщения")
                        .setItems(marks, (d, which) -> {
                            SyncGramConfig.deletedMessageMark = marks[which];
                            SyncGramConfig.save();
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                        })
                        .show();
                return;
            }
            case ID_CLEAR_HISTORY:
                new AlertDialog.Builder(getContext())
                        .setTitle("Очистить базу SyncGram?")
                        .setMessage("Все сохранённые метки удалённых сообщений и история редактирований будут удалены.")
                        .setPositiveButton("Очистить", (d, w) -> {
                            SyncGramMessageStore.clearAll();
                            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, "База SyncGram очищена").show();
                        })
                        .setNegativeButton("Отмена", null)
                        .show();
                return;
            case ID_BYPASS_NOFORWARDS:
                SyncGramConfig.bypassNoForwards = !SyncGramConfig.bypassNoForwards;
                SyncGramConfig.save();
                break;
            case ID_SAVE_STORIES:
                SyncGramConfig.saveStories = !SyncGramConfig.saveStories;
                SyncGramConfig.save();
                break;
            case ID_SAVE_TTL_MEDIA:
                SyncGramConfig.saveSecretMedia = !SyncGramConfig.saveSecretMedia;
                SyncGramConfig.save();
                break;
            case ID_HIDE_PHONE:
                SyncGramConfig.hidePhoneNumber = !SyncGramConfig.hidePhoneNumber;
                SyncGramConfig.save();
                break;
            case ID_UNLIMITED_ACCOUNTS:
                SyncGramConfig.unlimitedAccounts = !SyncGramConfig.unlimitedAccounts;
                SyncGramConfig.save();
                break;
            case ID_LIQUID_GLASS:
                SyncGramConfig.liquidGlassEnabled = !SyncGramConfig.liquidGlassEnabled;
                SyncGramConfig.save();
                LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, SyncGramConfig.liquidGlassEnabled);
                LiteMode.toggleFlag(LiteMode.FLAG_CHAT_BLUR, SyncGramConfig.liquidGlassEnabled);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                break;
            case ID_LIQUID_GLASS_BAR:
                SyncGramConfig.liquidGlassActionBar = !SyncGramConfig.liquidGlassActionBar;
                SyncGramConfig.save();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                break;
            case ID_LIQUID_GLASS_INPUT:
                SyncGramConfig.liquidGlassInputBar = !SyncGramConfig.liquidGlassInputBar;
                SyncGramConfig.save();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetNewTheme, false);
                break;
            case ID_LIQUID_GLASS_INTENSITY: {
                final int[] values = {30, 45, 60, 75, 90};
                final CharSequence[] labels = {"30% (Деликатный)", "45% (Лёгкий)", "60% (Оптимальный)", "75% (Насыщенный)", "90% (Максимум)"};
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
            }
            case ID_HIDE_AD_BANNERS:
                SyncGramConfig.hideAdBanners = !SyncGramConfig.hideAdBanners;
                SyncGramConfig.save();
                break;
            case ID_CUSTOM_BANNER:
                SyncGramConfig.customBannerEnabled = !SyncGramConfig.customBannerEnabled;
                SyncGramConfig.save();
                break;
            case ID_BANNER_ANIMATED:
                SyncGramConfig.customBannerAnimated = !SyncGramConfig.customBannerAnimated;
                SyncGramConfig.save();
                if (bannerView != null) {
                    bannerView.invalidate();
                }
                break;
            case ID_BANNER_STYLE: {
                final CharSequence[] styles = {
                        "Aurora Neon (Сияние)",
                        "Ocean Glass (Волны)",
                        "Sunset Pulse (Закат)",
                        "Cyber Matrix (Неон)",
                        "Liquid Plasma (Сферы)",
                        "Midnight Carbon (Тёмный)",
                        "Своё фото из галереи"
                };
                new AlertDialog.Builder(getContext())
                        .setTitle("Стиль анимированного баннера")
                        .setItems(styles, (dialog, which) -> {
                            if (which == SyncGramConfig.BANNER_STYLE_CUSTOM_IMAGE &&
                                    (SyncGramConfig.customBannerImagePath == null || SyncGramConfig.customBannerImagePath.isEmpty())) {
                                openBannerGalleryPicker();
                                return;
                            }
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
            case ID_BANNER_PICK_PHOTO:
                openBannerGalleryPicker();
                return;
            case ID_SHOW_IDS:
                SyncGramConfig.showUserIds = !SyncGramConfig.showUserIds;
                SyncGramConfig.save();
                break;
            case ID_SHOW_SECONDS:
                SyncGramConfig.showSecondsInTime = !SyncGramConfig.showSecondsInTime;
                SyncGramConfig.save();
                break;
            case ID_DISABLE_NEXT_CHANNEL:
                SyncGramConfig.disableNextChannelSwipe = !SyncGramConfig.disableNextChannelSwipe;
                SyncGramConfig.save();
                break;
            case ID_HIDE_STORIES:
                SyncGramConfig.hideStories = !SyncGramConfig.hideStories;
                SyncGramConfig.save();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.storiesUpdated);
                break;
        }
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void openBannerGalleryPicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(intent, "Выберите фото для баннера"), REQUEST_PICK_BANNER);
        } catch (Throwable e) {
            BulletinFactory.of(this).createErrorBulletin("Не удалось открыть галерею").show();
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
