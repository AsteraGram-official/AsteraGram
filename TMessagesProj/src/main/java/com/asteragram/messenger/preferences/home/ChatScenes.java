package com.asteragram.messenger.preferences.home;

import static com.asteragram.messenger.preferences.home.HomeMotion.EASE;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING;
import static com.asteragram.messenger.preferences.home.HomeMotion.SPRING_SOFT;
import static com.asteragram.messenger.preferences.home.HomeMotion.clamp;
import static com.asteragram.messenger.preferences.home.HomeMotion.mix;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

/** The drawings of the page with the settings of chats. */
@SuppressLint("ViewConstructor")
public final class ChatScenes {

    private ChatScenes() {
    }

    /** A short talk: a reply, an edited message, reactions and the dot on the avatar. */
    public static final class Talk extends PageScene {

        private static final int BLUE = 0xFF3D8BFF;
        private final CharSequence name = getString(R.string.AsteraSceneMaria), first = getString(R.string.AsteraChatTalk1), second = getString(R.string.AsteraChatTalk2), third = getString(R.string.AsteraChatTalk3), edited = getString(R.string.EditedMessage);
        private final Smooth pen = new Smooth(0, 460, SPRING_SOFT), dot = new Smooth(0, 460, SPRING), color = new Smooth(0, 400, EASE);
        private final Smooth emoji = new Smooth(0, 620, EASE), plate = new Smooth(0, 400, EASE), reactions = new Smooth(1, 480, EASE);

        public Talk(Context context) {
            super(context, 320, 214);
        }

        public void setState(boolean pen, boolean dot, boolean color, boolean emoji, boolean plate, boolean reactions) {
            this.pen.set(pen ? 1 : 0);
            this.dot.set(dot ? 1 : 0);
            this.color.set(color ? 1 : 0);
            this.emoji.set(emoji ? 1 : 0);
            this.plate.set(plate ? 1 : 0);
            this.reactions.set(reactions ? 1 : 0);
        }

        private void person(Canvas canvas, float y) {
            avatar(canvas, name.subSequence(0, 1), 0, 31, y, 16);
            final float in = Math.max(0, dot.get());
            if (in > 0) {
                canvas.drawCircle(43, y + 11, 6.4f * in, fill(colors.glass ? (colors.dark ? 0xFF1B1B1C : 0xFFF2F2F2) : colors.plain));
                canvas.drawCircle(43, y + 11, 4.6f * in, fill(0xFF2FD66F));
            }
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            // received
            person(canvas, 32);
            words(15, false, colors.ink);
            float size = Math.min(width - 90, text.measureText(first, 0, first.length()) + 24);
            bubble(canvas, 54, 14, 54 + size, 48, 17, LEFT, false, 1f);
            words(15, false, colors.ink);
            line(canvas, first, 66, 31, size - 24);

            // the own one with a reply
            words(15, false, colors.on);
            final float body = text.measureText(second, 0, second.length()) + 24 + 52;
            words(13, false, colors.on);
            final float quote = text.measureText(first, 0, first.length()) + 16 + 62;
            final float right = width - 15, left = Math.max(40, right - Math.max(body, quote)), wide = right - left;
            bubble(canvas, left, 56, right, 131, 18, RIGHT, true, 1f);
            final int accent = androidx.core.graphics.ColorUtils.blendARGB(colors.on, colors.glass ? BLUE : colors.on, color.get());
            rect.set(left + 8, 63, right - 8, 101);
            canvas.save();
            final android.graphics.RectF area = rect;
            canvas.drawRoundRect(area, 8, 8, fill(alpha(accent, .16f * plate.get())));
            canvas.clipRect(left + 8, 63, left + 11, 101);
            canvas.drawRoundRect(area, 8, 8, fill(accent));
            canvas.restore();
            words(13, true, accent);
            line(canvas, name, left + 18, 74, wide - 80);
            words(13, false, colors.on);
            line(canvas, first, left + 18, 90, wide - 66);
            final float stars = emoji.get();
            for (int i = 0; i < 3; i++) {
                final float in = SPRING.getInterpolation(HomeMotion.part(stars, i * .14f, .7f + i * .14f));
                if (in > 0) {
                    canvas.save();
                    canvas.rotate(-60 * (1 - in), right - 50 + i * 15, i == 1 ? 89 : 74);
                    icon(canvas, PageIcon.STAR, right - 50 + i * 15, i == 1 ? 89 : 74, 14 * in, alpha(accent, .5f), 2);
                    canvas.restore();
                }
            }
            words(15, false, colors.on);
            line(canvas, second, left + 12, 114, wide - 74);
            words(11.5f, false, alpha(colors.on, .65f));
            line(canvas, "11:54", right - 60, 118, 40);
            icon(canvas, PageIcon.READ, right - 18, 118, 15, alpha(colors.on, .75f), 2);

            // edited, with reactions
            person(canvas, 184);
            final float p = clamp(pen.get()), seen = reactions.get();
            words(11.5f, false, colors.sub);
            final float word = text.measureText(edited, 0, edited.length()), mark = mix(word, 13, p);
            words(15, false, colors.ink);
            final float message = text.measureText(third, 0, third.length());
            size = Math.min(width - 69, message + 24 + 8 + mark + 5 + 30);
            final float top = 139 + 30 * (1 - seen) / 2f, bottom = 202 - 30 * (1 - seen) / 2f;
            bubble(canvas, 54, top, 54 + size, bottom, 18, LEFT, false, 1f);
            final float y = top + 17, end = 54 + size - 12;
            words(15, false, colors.ink);
            line(canvas, third, 66, y, size - 24 - 8 - mark - 35);
            words(11.5f, false, colors.sub);
            line(canvas, "11:56", end - 29, y + 3, 40);
            if (p < 1) {
                words(11.5f, false, alpha(colors.sub, 1 - p * 1.4f));
                text.setTextScaleX(1 - .4f * p);
                line(canvas, edited, end - 34 - word + 12 * p, y + 3, word + 4);
                text.setTextScaleX(1);
            }
            if (p > 0) {
                canvas.save();
                canvas.rotate(-90 * (1 - pen.get()), end - 41, y + 3);
                icon(canvas, PageIcon.PEN, end - 41, y + 3, 14 * (.3f + .7f * p), alpha(PageIcon.PEN.color, p), 2);
                canvas.restore();
            }
            if (seen > 0) {
                final float turn = cycle(now, 6400, 0);
                for (int i = 0; i < 2; i++) {
                    final float beat = now == 0 ? 0 : HomeMotion.part(turn, i * .5f, i * .5f + .09f);
                    final float scale = seen * bump(beat, .3f), x = 66 + i * 52 + 23;
                    canvas.save();
                    canvas.scale(scale, scale, x, 183);
                    canvas.rotate(-30 * (1 - seen), x, 183);
                    rect.set(x - 23, 171, x + 23, 195);
                    canvas.drawRoundRect(rect, 12, 12, fill(alpha(i == 0 ? 0xFFFF3B5C : 0xFFFFB300, .2f)));
                    icon(canvas, i == 0 ? PageIcon.HEART : PageIcon.STAR, x - 8, 183, 15, i == 0 ? 0xFFFF3B5C : 0xFFF5A300, 2);
                    words(13, true, colors.ink);
                    line(canvas, i == 0 ? "2" : "1", x + 5, 183, 20);
                    canvas.restore();
                }
            }
        }
    }

    /** Three hearts: where one is crossed out, there are no reactions. */
    public static final class Hearts extends ViewGroup implements PageLive {

        public interface Listener {
            /** @return whether the reactions are hidden there now */
            boolean toggle(int index);
        }

        private final Heart[] hearts = new Heart[3];

        public Hearts(Context context, HomeColors colors, CharSequence[] names, boolean[] hidden, Listener listener) {
            super(context);
            for (int i = 0; i < 3; i++) {
                final int index = i;
                final Heart heart = hearts[i] = new Heart(context, names[i], hidden[i]);
                heart.setColors(colors);
                heart.setOnClickListener(v -> {
                    heart.set(listener.toggle(index));
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                });
                addView(heart);
            }
        }

        public void setHidden(int index, boolean value) {
            hearts[index].set(value);
        }

        @Override
        public void setRunning(boolean running) {
            for (Heart heart : hearts) {
                heart.setRunning(running);
            }
        }

        @Override
        public void setColors(HomeColors colors) {
            for (Heart heart : hearts) {
                heart.setColors(colors);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec), one = (width - 2 * dp(13) - 2 * dp(8)) / 3;
            for (Heart heart : hearts) {
                heart.measure(MeasureSpec.makeMeasureSpec(one, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(106), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, dp(106 + 26));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < 3; i++) {
                final View heart = hearts[LocaleController.isRTL ? 2 - i : i];
                final int x = dp(13) + i * (heart.getMeasuredWidth() + dp(8));
                heart.layout(x, dp(13), x + heart.getMeasuredWidth(), dp(13) + heart.getMeasuredHeight());
            }
        }
    }

    private static final class Heart extends PageScene {

        private final CharSequence name;
        private final Smooth crossed = new Smooth(0, 520, SPRING);

        Heart(Context context, CharSequence name, boolean hidden) {
            super(context, 84, 106, false);
            this.name = name;
            crossed.set(hidden ? 1 : 0);
            setClickable(true);
            setFocusable(true);
            setContentDescription(name);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        void set(boolean hidden) {
            crossed.set(hidden ? 1 : 0);
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void render(Canvas canvas, float width, float time, long now) {
            final float in = crossed.get(), flat = clamp(in), x = width / 2f;
            canvas.save();
            if (isPressed()) {
                canvas.scale(.95f, .95f, x, 53);
            }
            final int color = androidx.core.graphics.ColorUtils.blendARGB(0xFFFF3B5C, 0xFF8D8D92, flat);
            rect.set(.6f, .6f, width - .6f, 105.4f);
            canvas.drawRoundRect(rect, 20, 20, fill(alpha(color, .15f)));
            canvas.drawRoundRect(rect, 20, 20, line(alpha(color, .5f), 1.2f));
            final float size = 42 * (1 - .14f * in) * bump(crossed.progress(), .2f);
            plate(canvas, PageIcon.HEART, color, x, 42, size, size / 2f, 1f);
            if (flat > 0) {
                canvas.save();
                canvas.rotate(-45, x, 42);
                canvas.drawLine(x - 24 * in, 42, x + 24 * in, 42, line(colors.glass ? (colors.dark ? 0xFF1B1B1C : 0xFFF2F2F2) : colors.plain, 6.4f));
                canvas.drawLine(x - 23 * in, 42, x + 23 * in, 42, line(colors.ink, 3));
                canvas.restore();
            }
            words(14, true, colors.ink);
            final float wide = text.measureText(name, 0, name.length());
            if (wide > width - 8) {
                text.setTextSize(Math.max(10, 14 * (width - 8) / wide));
            }
            center(canvas, name, x, 84, width - 6);
            canvas.restore();
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Switch");
            info.setCheckable(true);
            info.setChecked(crossed.target() == 0);
        }
    }
}
