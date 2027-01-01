package com.asteragram.messenger.preferences.home;

/** Every page of the settings has its own bright pair of colors; the background under all of them is the same. */
public enum PageTint {
    NONE(0xFF0A78FF, 0xFF2ECBFF),
    THEME(0xFFFF8A00, 0xFFFFD02E),
    NAME(0xFFFF2D78, 0xFFFF9A3D),
    LOOK(0xFF0A78FF, 0xFF2ECBFF),
    FONT(0xFFFF6A1A, 0xFFFFC53D),
    ICON(0xFFFF3358, 0xFFFF9F0A),
    CHATS(0xFF12AD48, 0xFF9BE23F),
    CHAT_TOOLS(0xFF0092AB, 0xFF35E0C4),
    GENERAL(0xFFFF4030, 0xFFFFA028),
    GHOST(0xFF00A3D6, 0xFF4DF0C2),
    PROXY(0xFF00998A, 0xFF3BE89A),
    DELETED(0xFF0F7BFF, 0xFF3FE3C8),
    DELETED_LOOK(0xFFFF2A86, 0xFFFFA03A),
    PLUGINS(0xFF1F6BFF, 0xFF1FD6C0),
    CATALOG(0xFFF25C00, 0xFFFFC21A),
    PLUGIN(0xFF0A8DFF, 0xFF62DCFF),
    ENGINE(0xFF0FA353, 0xFFA4E534),
    CHANNEL(0xFF0A8DFF, 0xFF39E0D0),
    NEWS(0xFFFF5A1F, 0xFFFFC53D),
    REPOSITORY(0xFF7A4DFF, 0xFFFF6FB0),
    FORUM(0xFF0AA5E0, 0xFF3BE89A);

    /** the main color and the one it goes into */
    public final int a, b;

    PageTint(int a, int b) {
        this.a = a;
        this.b = b;
    }

    /** The colors one after another where a drawing has many parts. */
    public static final int[] RAINBOW = { 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF00C7BE, 0xFF1E9BFF, 0xFFFF2D78 };
}
