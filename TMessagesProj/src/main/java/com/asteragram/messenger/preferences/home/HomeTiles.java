package com.asteragram.messenger.preferences.home;

import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.view.HapticFeedbackConstants;
import android.view.View;

import com.asteragram.messenger.preferences.ChatPrivacySettings;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

import java.util.EnumMap;

/** The main page of the mod's settings: which tiles it has, in what order, and what they do. */
@SuppressLint("ViewConstructor")
public final class HomeTiles {

    public enum Page { THEME, STYLE, APPEARANCE, GHOST, CHATS, GENERAL, PROXY, ARCHIVE, DELETED_LOOK, PLUGINS, CHANNEL, REPOSITORY, FORUM }

    /** The order on the switch of the themes. */
    public static final int THEME_BLACK = 0, THEME_WHITE = 1, THEME_TELEGRAM = 2;

    public interface Delegate {
        void onOpen(Page page, HomeTile tile);

        void onThemePicked(int index, View from);

        int getSelectedTheme();
    }

    public final HomeTilesLayout layout;

    private final Context context;
    private final int account;
    private final Delegate delegate;
    private final EnumMap<Page, HomeTile> tiles = new EnumMap<>(Page.class);
    private final HomeSegment themes;
    private final HomeScenes.Ghost ghost;
    private final HomeToggle ghostToggle;

    public HomeTiles(Context context, int account, CharSequence version, boolean plugins, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        this.context = context;
        this.account = account;
        this.delegate = delegate;
        layout = new HomeTilesLayout(context, version, resourcesProvider);

        themes = new HomeSegment(context, new CharSequence[] {
            getString(R.string.AsteraThemePickerNoir), getString(R.string.AsteraThemePickerCloud), getString(R.string.AsteraThemePickerTelegram)
        }, true, 54, resourcesProvider, delegate::onThemePicked);
        ghost = new HomeScenes.Ghost(context);
        ghostToggle = new HomeToggle(context);
        ghostToggle.setContentDescription(getString(R.string.AsteraGhostMode));
        ghostToggle.setOnClickListener(v -> {
            ChatPrivacySettings.INSTANCE.setAll(account, !ChatPrivacySettings.INSTANCE.allEnabled(account));
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showGhost(true);
        });

        add(Page.THEME, PageTint.THEME, HomeTilesLayout.WIDE, HomeTile.CONTROL, 134, R.string.AsteraThemePicker, R.string.AsteraThemePickerSummary, null, themes);
        add(Page.STYLE, PageTint.NAME, HomeTilesLayout.FIRST, HomeTile.ABOVE, 180, R.string.AsteraMyStyle, R.string.AsteraMyStyleSummary, new HomeScenes.Name(context, account), null);
        add(Page.APPEARANCE, PageTint.LOOK, HomeTilesLayout.SECOND, HomeTile.ABOVE, 180, R.string.Appearance, R.string.AsteraCardAppearanceSummary, new HomeScenes.Look(context, getString(R.string.AsteraTileSample)), null);
        add(Page.GHOST, PageTint.GHOST, HomeTilesLayout.WIDE, HomeTile.GHOST, 158, R.string.AsteraGhostMode, R.string.AsteraGhostCardSummary, ghost, ghostToggle);
        add(Page.CHATS, PageTint.CHATS, HomeTilesLayout.FIRST_TALL, HomeTile.ABOVE, 274, R.string.SearchAllChatsShort, R.string.AsteraCardChatsSummary, new HomeScenes.Chat(context, getString(R.string.AsteraTileChatIn), getString(R.string.AsteraTileChatOut)), null);
        add(Page.GENERAL, PageTint.GENERAL, HomeTilesLayout.SECOND, HomeTile.ABOVE, 132, R.string.General, R.string.AsteraCardGeneralSummary, new HomeScenes.General(context), null);
        add(Page.PROXY, PageTint.PROXY, HomeTilesLayout.SECOND, HomeTile.ABOVE, 132, R.string.Proxy, R.string.AsteraProxySummary, new HomeScenes.Proxy(context), null);
        add(Page.ARCHIVE, PageTint.DELETED, HomeTilesLayout.FIRST, HomeTile.ABOVE, 196, R.string.AsteraDeletedArchive, R.string.AsteraDeletedArchiveSummary, new HomeScenes.Deleted(context, getString(R.string.AsteraTileRestored)), null);
        add(Page.DELETED_LOOK, PageTint.DELETED_LOOK, HomeTilesLayout.SECOND, HomeTile.ABOVE, 196, R.string.AsteraDeletedLook, R.string.AsteraDeletedLookSummary, new HomeScenes.DeletedLook(context, getString(R.string.AsteraTileDeleted)), null);
        if (plugins) {
            add(Page.PLUGINS, PageTint.PLUGINS, HomeTilesLayout.WIDE, HomeTile.BESIDE, 120, R.string.Plugins, R.string.AsteraSettingsPluginsSummary, new HomeScenes.Plugins(context), null);
        }
        add(Page.CHANNEL, PageTint.CHANNEL, HomeTilesLayout.WIDE, HomeTile.LINE, 66, R.string.AsteraSettingsOfficialChannel, 0, null, null);
        add(Page.REPOSITORY, PageTint.REPOSITORY, HomeTilesLayout.FIRST, HomeTile.ABOVE, 142, R.string.AsteraRepository, R.string.AsteraRepositorySummary, new HomeScenes.Tree(context), null);
        add(Page.FORUM, PageTint.FORUM, HomeTilesLayout.SECOND, HomeTile.ABOVE, 142, R.string.AsteraForum, R.string.AsteraForumSummary, new HomeScenes.Talk(context), null);
        try {
            final BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 4;
            tiles.get(Page.CHANNEL).setPicture(BitmapFactory.decodeResource(context.getResources(), R.drawable.asteragram_rounded, options));
        } catch (Throwable ignore) {
            // the tile is fine without the picture
        }
        layout.done();
        themes.setSelected(delegate.getSelectedTheme(), false);
        showGhost(false);
    }

    private void add(Page page, PageTint tint, int column, int kind, int minHeight, int name, int about, HomeScene scene, View control) {
        final HomeTile tile = new HomeTile(context, tint, kind, minHeight, getString(name), about == 0 ? null : getString(about), scene, control);
        tile.setOnClickListener(v -> delegate.onOpen(page, tile));
        tiles.put(page, tile);
        layout.add(tile, column);
    }

    public HomeTile get(Page page) {
        return tiles.get(page);
    }

    /** The settings may have changed on another page. */
    public void refresh(boolean animated) {
        themes.setSelected(delegate.getSelectedTheme(), animated);
        showGhost(animated);
        layout.refresh();
    }

    private void showGhost(boolean animated) {
        final ChatPrivacySettings settings = ChatPrivacySettings.INSTANCE;
        final boolean all = settings.allEnabled(account);
        ghost.setState(settings.hideOnline(account), settings.hideAutomaticRead(account), settings.hideStoryViews(account), all, animated);
        ghostToggle.setChecked(all, animated);
    }
}
