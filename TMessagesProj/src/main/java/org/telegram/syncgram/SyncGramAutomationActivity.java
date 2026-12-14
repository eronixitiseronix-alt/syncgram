package org.telegram.syncgram;

import android.app.TimePickerDialog;
import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class SyncGramAutomationActivity extends UniversalFragment {

    private static final int ID_COMMANDS_CHEATSHEET = 1;

    private static final int ID_AFK_ENABLED = 10;
    private static final int ID_AFK_MESSAGE = 11;
    private static final int ID_AFK_COOLDOWN = 12;
    private static final int ID_AFK_GROUPS = 13;

    private static final int ID_ADD_SCRIPT = 20;
    private static final int ID_CLEAR_SCRIPTS = 21;

    private static final int ID_ADD_FILTER = 30;
    private static final int ID_CLEAR_FILTERS = 31;

    private static final int ID_CLEAR_MUTES = 40;

    private static final int ID_AUTOSAVE_ALL = 50;

    private static final int ID_GHOST_SCHEDULE = 60;
    private static final int ID_GHOST_SCHEDULE_START = 61;
    private static final int ID_GHOST_SCHEDULE_END = 62;

    private static final int BASE_MUTE_ITEM = 1000;
    private static final int BASE_SCRIPT_ITEM = 2000;

    @Override
    protected CharSequence getTitle() {
        return "Автоответчик и Скрипты";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        SyncGramAutomationManager.ensureLoaded();

        // Slash Commands Guide
        items.add(UItem.asHeader("Слэш-команды в чатах"));
        items.add(UItem.asButton(ID_COMMANDS_CHEATSHEET, "Шпаргалка по всем командам (/mute, /afk...)", "Открыть"));
        items.add(UItem.asShadow("Пиши команды прямо в любом чате — собеседник их не увидит. Например: /mute 30m мгновенно удаляет все входящие сообщения от собеседника."));

        // Shadow Mute Active Rules
        List<SyncGramAutomationManager.MuteRule> mutes = SyncGramAutomationManager.getActiveMuteRules();
        items.add(UItem.asHeader("Shadow Mute • Перехвачено всего: " + SyncGramAutomationManager.totalShadowDeletedCount));
        if (mutes.isEmpty()) {
            items.add(UItem.asShadow("Сейчас нет активных /mute чатов. Напиши /mute 10m или /muteall 1h прямо в нужном диалоге, чтобы сообщения собеседника мгновенно удалялись."));
        } else {
            for (int i = 0; i < mutes.size(); i++) {
                SyncGramAutomationManager.MuteRule r = mutes.get(i);
                String name = resolvePeerName(r.targetId);
                String rem = r.expiresAtMs == Long.MAX_VALUE
                        ? "бессрочно"
                        : SyncGramAutomationManager.formatDurationHuman(r.expiresAtMs - System.currentTimeMillis());
                items.add(UItem.asButton(BASE_MUTE_ITEM + i, name + (r.deleteForBothSides ? " (у обоих)" : ""),
                        rem + " • удалено: " + r.deletedCount));
            }
            items.add(UItem.asButton(ID_CLEAR_MUTES, "Снять Shadow Mute со всех чатов", ""));
            items.add(UItem.asShadow("Нажми на чат в списке выше, чтобы размутить его досрочно."));
        }

        // Smart Auto-Responder (AFK)
        items.add(UItem.asHeader("Умный автоответчик (AFK)"));
        items.add(UItem.asCheck(ID_AFK_ENABLED, "Включить автоответчик").setChecked(SyncGramAutomationManager.globalAfkEnabled));
        items.add(UItem.asButton(ID_AFK_MESSAGE, "Текст автоответа", truncate(SyncGramAutomationManager.globalAfkMessage, 24)));
        items.add(UItem.asButton(ID_AFK_COOLDOWN, "Анти-спам пауза на чат", (SyncGramAutomationManager.autoReplyCooldownSec / 60) + " мин"));
        items.add(UItem.asCheck(ID_AFK_GROUPS, "Отвечать в группах при упоминании").setChecked(SyncGramAutomationManager.autoReplyInGroupsOnMention));
        items.add(UItem.asShadow("Поддерживаются переменные {name}, {time}, {date}. В конкретном чате можно задать свой текст командой /autoreply текст."));

        // Keyword Trigger Scripts
        List<SyncGramAutomationManager.ScriptRule> scripts = SyncGramAutomationManager.getScriptRules();
        items.add(UItem.asHeader("Авто-скрипты по ключевым словам (" + scripts.size() + ")"));
        items.add(UItem.asButton(ID_ADD_SCRIPT, "Добавить скрипт «Триггер → Ответ»", "+"));
        for (int i = 0; i < scripts.size(); i++) {
            SyncGramAutomationManager.ScriptRule s = scripts.get(i);
            items.add(UItem.asButton(BASE_SCRIPT_ITEM + i, "«" + s.trigger + "»", truncate(s.response, 22)));
        }
        if (!scripts.isEmpty()) {
            items.add(UItem.asButton(ID_CLEAR_SCRIPTS, "Очистить все скрипты", ""));
        }
        items.add(UItem.asShadow("Если входящее сообщение содержит слово-триггер, SyncGram автоматически ответит заданной фразой. Нажми на скрипт, чтобы удалить его."));

        // Keyword Firewall
        Set<String> filters = SyncGramAutomationManager.getBlockedKeywordsSnapshot();
        items.add(UItem.asHeader("Фильтр авто-удаления слов (" + filters.size() + ")"));
        items.add(UItem.asButton(ID_ADD_FILTER, "Добавить стоп-слово в фильтр", "+"));
        if (!filters.isEmpty()) {
            items.add(UItem.asButton(ID_CLEAR_FILTERS, "Очистить список (" + truncate(android.text.TextUtils.join(", ", filters), 20) + ")", ""));
        }
        items.add(UItem.asShadow("Сообщения с этими словами тихо удаляются без звука и уведомления."));

        // Auto-Save Voices & Round Videos + Auto-Read
        items.add(UItem.asHeader("Авто-сохранение медиа и Авто-чтение"));
        items.add(UItem.asCheck(ID_AUTOSAVE_ALL, "Авто-сохранять ГС и кружочки из ВСЕХ чатов")
                .setChecked(SyncGramAutomationManager.autoSaveAllVoicesAndRounds));
        items.add(UItem.asShadow(
                "Выбранных чатов авто-сохранения (/autosave): " + SyncGramAutomationManager.getAutoSaveDialogsSnapshot().size() +
                "\nВыбранных каналов авто-чтения (/autoread): " + SyncGramAutomationManager.getAutoReadDialogsSnapshot().size() +
                "\nКружочки сохраняются в Movies/SyncGram, голосовые — в Download/SyncGram."
        ));

        // Ghost Mode Schedule
        items.add(UItem.asHeader("Расписание Ghost Mode"));
        items.add(UItem.asCheck(ID_GHOST_SCHEDULE, "Авто-включение Ghost Mode по расписанию")
                .setChecked(SyncGramAutomationManager.ghostScheduleEnabled));
        items.add(UItem.asButton(ID_GHOST_SCHEDULE_START, "Начало режима призрака",
                SyncGramAutomationManager.formatMinutesOfDay(SyncGramAutomationManager.ghostScheduleStartMinutes)));
        items.add(UItem.asButton(ID_GHOST_SCHEDULE_END, "Конец режима призрака",
                SyncGramAutomationManager.formatMinutesOfDay(SyncGramAutomationManager.ghostScheduleEndMinutes)));
        items.add(UItem.asShadow("В указанный промежуток времени Ghost Mode включается автоматически без будильников и расхода батареи."));
    }

    private String resolvePeerName(long id) {
        MessagesController mc = getMessagesController();
        if (id > 0) {
            TLRPC.User u = mc.getUser(id);
            if (u != null) return UserObject.getUserName(u);
        } else if (id < 0) {
            TLRPC.Chat c = mc.getChat(-id);
            if (c != null && c.title != null) return c.title;
        }
        return "ID " + id;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : (s.substring(0, max) + "…");
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        Context ctx = getContext();
        if (ctx == null) return;

        if (item.id >= BASE_MUTE_ITEM && item.id < BASE_SCRIPT_ITEM) {
            int idx = item.id - BASE_MUTE_ITEM;
            List<SyncGramAutomationManager.MuteRule> mutes = SyncGramAutomationManager.getActiveMuteRules();
            if (idx >= 0 && idx < mutes.size()) {
                SyncGramAutomationManager.unmute(mutes.get(idx).targetId);
                BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, "Shadow Mute снят").show();
                refresh();
            }
            return;
        }
        if (item.id >= BASE_SCRIPT_ITEM) {
            int idx = item.id - BASE_SCRIPT_ITEM;
            SyncGramAutomationManager.removeScriptRuleAt(idx);
            BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, "Скрипт удалён").show();
            refresh();
            return;
        }

        switch (item.id) {
            case ID_COMMANDS_CHEATSHEET:
                SyncGramAutomationManager.showCommandsHelpDialog();
                return;
            case ID_CLEAR_MUTES:
                SyncGramAutomationManager.clearAllMutes();
                BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip, "Все чаты размучены").show();
                break;
            case ID_AFK_ENABLED:
                SyncGramAutomationManager.globalAfkEnabled = !SyncGramAutomationManager.globalAfkEnabled;
                SyncGramAutomationManager.save();
                break;
            case ID_AFK_MESSAGE:
                promptSingleInput("Текст AFK-автоответа", "Например: Привет, {name}! Отвечу позже.",
                        SyncGramAutomationManager.globalAfkMessage, text -> {
                            if (!text.trim().isEmpty()) {
                                SyncGramAutomationManager.globalAfkMessage = text.trim();
                                SyncGramAutomationManager.save();
                                refresh();
                            }
                        });
                return;
            case ID_AFK_COOLDOWN: {
                final int[] secs = {60, 180, 300, 900, 1800, 3600};
                final CharSequence[] labels = {"1 минута", "3 минуты", "5 минут (рекомендуется)", "15 минут", "30 минут", "1 час"};
                new AlertDialog.Builder(ctx)
                        .setTitle("Анти-спам пауза автоответчика")
                        .setItems(labels, (d, which) -> {
                            SyncGramAutomationManager.autoReplyCooldownSec = secs[which];
                            SyncGramAutomationManager.save();
                            refresh();
                        })
                        .show();
                return;
            }
            case ID_AFK_GROUPS:
                SyncGramAutomationManager.autoReplyInGroupsOnMention = !SyncGramAutomationManager.autoReplyInGroupsOnMention;
                SyncGramAutomationManager.save();
                break;
            case ID_ADD_SCRIPT:
                promptScriptDialog();
                return;
            case ID_CLEAR_SCRIPTS:
                SyncGramAutomationManager.clearScriptRules();
                break;
            case ID_ADD_FILTER:
                promptSingleInput("Добавить стоп-слово", "Сообщения с этим словом будут удаляться", "", text -> {
                    if (!text.trim().isEmpty()) {
                        SyncGramAutomationManager.addBlockedKeyword(text.trim());
                        refresh();
                    }
                });
                return;
            case ID_CLEAR_FILTERS:
                SyncGramAutomationManager.clearBlockedKeywords();
                break;
            case ID_AUTOSAVE_ALL:
                SyncGramAutomationManager.autoSaveAllVoicesAndRounds = !SyncGramAutomationManager.autoSaveAllVoicesAndRounds;
                SyncGramAutomationManager.save();
                break;
            case ID_GHOST_SCHEDULE:
                SyncGramAutomationManager.ghostScheduleEnabled = !SyncGramAutomationManager.ghostScheduleEnabled;
                SyncGramAutomationManager.save();
                break;
            case ID_GHOST_SCHEDULE_START:
                pickTime(SyncGramAutomationManager.ghostScheduleStartMinutes, mins -> {
                    SyncGramAutomationManager.ghostScheduleStartMinutes = mins;
                    SyncGramAutomationManager.save();
                    refresh();
                });
                return;
            case ID_GHOST_SCHEDULE_END:
                pickTime(SyncGramAutomationManager.ghostScheduleEndMinutes, mins -> {
                    SyncGramAutomationManager.ghostScheduleEndMinutes = mins;
                    SyncGramAutomationManager.save();
                    refresh();
                });
                return;
        }
        refresh();
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private interface TextCallback {
        void onText(String text);
    }

    private interface IntCallback {
        void onValue(int value);
    }

    private void pickTime(int currentMinutes, IntCallback cb) {
        Context ctx = getContext();
        if (ctx == null) return;
        int h = (currentMinutes / 60) % 24;
        int m = currentMinutes % 60;
        new TimePickerDialog(ctx, (view, hourOfDay, minute) -> cb.onValue(hourOfDay * 60 + minute), h, m, true).show();
    }

    private void promptSingleInput(String title, String hint, String initial, TextCallback callback) {
        Context ctx = getContext();
        if (ctx == null) return;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(20);
        box.setPadding(pad, AndroidUtilities.dp(10), pad, AndroidUtilities.dp(4));

        EditText input = new EditText(ctx);
        input.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        input.setHint(hint);
        input.setText(initial);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        if (initial != null) input.setSelection(initial.length());
        box.addView(input);

        new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Сохранить", (d, w) -> callback.onText(input.getText().toString()))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void promptScriptDialog() {
        Context ctx = getContext();
        if (ctx == null) return;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(20);
        box.setPadding(pad, AndroidUtilities.dp(10), pad, AndroidUtilities.dp(4));

        EditText triggerInput = new EditText(ctx);
        triggerInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        triggerInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        triggerInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        triggerInput.setHint("Слово-триггер (например: цена)");
        box.addView(triggerInput);

        EditText responseInput = new EditText(ctx);
        responseInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        responseInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        responseInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3));
        responseInput.setHint("Ответ (например: Привет, {name}!)");
        box.addView(responseInput);

        new AlertDialog.Builder(ctx)
                .setTitle("Новый авто-скрипт")
                .setView(box)
                .setPositiveButton("Добавить", (d, w) -> {
                    String t = triggerInput.getText().toString().trim();
                    String r = responseInput.getText().toString().trim();
                    if (!t.isEmpty() && !r.isEmpty()) {
                        SyncGramAutomationManager.addScriptRule(t, r);
                        refresh();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
