package com.asteragram.messenger.preferences.home;

import androidx.core.graphics.ColorUtils;

import com.asteragram.messenger.utils.ui.AsteraGlassTint;
import com.asteragram.messenger.utils.ui.AsteraScreen;

import org.telegram.ui.ActionBar.Theme;

/** The colors of the settings' main page: black on white glass, white on black glass, or those of any other theme. */
public final class HomeColors {

    public final boolean glass, dark;
    /** the text and the drawings; the second line; a filled shape and what lies on it */
    public final int ink, sub, solid, on;
    /** a barely seen fill, a line, the light on the glass; a card without the glass */
    public final int soft, line, light, plain;

    public HomeColors(Theme.ResourcesProvider resourcesProvider) {
        final int window = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        glass = AsteraScreen.isActive();
        dark = AsteraGlassTint.isDark(window);
        plain = window | 0xFF000000;
        if (glass) {
            ink = solid = dark ? 0xFFFFFFFF : 0xFF0C0C0D;
            on = dark ? 0xFF0C0C0D : 0xFFFFFFFF;
            sub = dark ? 0xFFC3C3C8 : 0xFF434347;
            soft = dark ? 0x1FFFFFFF : 0x1A000000;
            line = dark ? 0x57FFFFFF : 0x47000000;
            light = dark ? 0x38FFFFFF : 0xD9FFFFFF;
        } else {
            ink = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            sub = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
            solid = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider) | 0xFF000000;
            on = Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider);
            soft = ColorUtils.setAlphaComponent(solid, 0x24);
            line = ColorUtils.setAlphaComponent(solid, 0x73);
            light = 0;
        }
    }
}
