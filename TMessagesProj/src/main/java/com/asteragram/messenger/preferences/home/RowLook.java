package com.asteragram.messenger.preferences.home;

import android.graphics.Typeface;
import android.text.TextUtils;

/** What a row of a page has beside its texts, see {@link PageRow}. */
public final class RowLook {

    public static final int SWITCH = 0, LINK = 1, RADIO = 2, PLAIN = 3;

    public final int kind;
    /** the icon on the plate: one of ours, or a picture of the app, or a letter or two */
    public PageIcon icon;
    public int iconRes;
    public CharSequence letters;
    public Typeface face;
    /** the font of the title, where a row shows a font */
    public Typeface titleFace;
    /** a bar under the title, 0..1; -1: none. Busy: it isn't known yet */
    public float bar = -1;
    public boolean busy;
    /** the switch can't be turned yet */
    public boolean locked;
    /** the second line is a warning */
    public boolean badge;

    public RowLook(int kind) {
        this.kind = kind;
    }

    public RowLook icon(PageIcon icon) {
        this.icon = icon;
        return this;
    }

    public RowLook letters(CharSequence letters, Typeface face) {
        this.letters = letters;
        this.face = face;
        return this;
    }

    boolean hasPlate() {
        return icon != null || iconRes != 0 || letters != null;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof RowLook)) {
            return false;
        }
        final RowLook other = (RowLook) object;
        return kind == other.kind && icon == other.icon && iconRes == other.iconRes && locked == other.locked
            && badge == other.badge && bar == other.bar && busy == other.busy && face == other.face && titleFace == other.titleFace && TextUtils.equals(letters, other.letters);
    }

    @Override
    public int hashCode() {
        return kind * 31 + (icon == null ? iconRes : icon.ordinal());
    }
}
