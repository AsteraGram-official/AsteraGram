package com.asteragram.messenger.holiday;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public final class AsteraHolidayPostcardEditor {
    private static final String CACHE_FOLDER = "astera_holiday_cards";
    private static final String FILE_PREFIX = "astera-postcard-";
    private static final int RECIPIENT_LIMIT = 48;
    private static final int GREETING_LIMIT = 180;

    public interface OnPostcardReady {
        boolean openPreview(File file);
    }

    private AsteraHolidayPostcardEditor() {
    }

    public static void show(Context context, Theme.ResourcesProvider resourcesProvider, String defaultRecipient, OnPostcardReady onReady) {
        if (!AsteraHolidaySeason.isActive()) {
            return;
        }

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(0), dp(20), dp(10));
        content.setFocusableInTouchMode(true);
        content.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        int[] selectedTheme = {0};
        String headline = LocaleController.getString(R.string.AsteraPostcardHeadline);
        String defaultGreeting = LocaleController.getString(R.string.AsteraPostcardDefaultGreeting);

        EditText recipient = createField(context, resourcesProvider, R.string.AsteraPostcardRecipient, RECIPIENT_LIMIT, false);
        recipient.setText(limit(defaultRecipient, RECIPIENT_LIMIT));
        recipient.setSelection(recipient.length());

        EditText greeting = createField(context, resourcesProvider, R.string.AsteraPostcardGreeting, GREETING_LIMIT, true);
        greeting.setText(defaultGreeting);
        greeting.setSelection(greeting.length());

        PreviewView preview = new PreviewView(context, headline);
        content.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));

        TextView sectionLabel = new TextView(context);
        sectionLabel.setText(LocaleController.getString(R.string.AsteraPostcardChooseDesign));
        sectionLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sectionLabel.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, resourcesProvider));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(12);
        labelParams.bottomMargin = dp(6);
        content.addView(sectionLabel, labelParams);

        LinearLayout themes = new LinearLayout(context);
        themes.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] themeButtons = new TextView[AsteraHolidayPostcardPainter.THEME_COUNT];
        for (int i = 0; i < themeButtons.length; i++) {
            final int index = i;
            TextView button = new TextView(context);
            button.setText(LocaleController.getString(AsteraHolidayPostcardPainter.THEME_LABELS[i]));
            button.setGravity(Gravity.CENTER);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            button.setSingleLine(true);
            button.setContentDescription(button.getText());
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setPadding(dp(2), 0, dp(2), 0);
            button.setFocusable(true);
            themeButtons[i] = button;
            LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
            buttonParams.setMarginStart(i == 0 ? 0 : dp(6));
            themes.addView(button, buttonParams);
            button.setOnClickListener(view -> {
                selectedTheme[0] = index;
                updateThemeButtons(themeButtons, index, resourcesProvider);
                preview.update(index, normalize(recipient.getText()), normalize(greeting.getText()));
            });
        }
        updateThemeButtons(themeButtons, selectedTheme[0], resourcesProvider);
        content.addView(themes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addField(content, recipient, 12);
        addField(content, greeting, 8);

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                preview.update(selectedTheme[0], normalize(recipient.getText()), normalize(greeting.getText()));
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        };
        recipient.addTextChangedListener(watcher);
        greeting.addTextChangedListener(watcher);
        preview.update(0, normalize(recipient.getText()), normalize(greeting.getText()));

        AlertDialog dialog = new AlertDialog.Builder(context, resourcesProvider)
                .setTitle(LocaleController.getString(R.string.AsteraPostcardTitle))
                .setView(content)
                .setPositiveButton(LocaleController.getString(R.string.AsteraPostcardContinue), null)
                .setNegativeButton(LocaleController.getString(R.string.Cancel), (d, which) -> d.dismiss())
                .create();
        dialog.setDismissDialogByButtons(false);
        content.requestFocus();
        dialog.show();
        View positive = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        positive.setOnClickListener(view -> {
            if (!AsteraHolidaySeason.isActive() || dialog.isDismissed()) {
                dialog.dismiss();
                return;
            }
            String name = normalize(recipient.getText());
            String wishes = normalize(greeting.getText());
            int theme = selectedTheme[0];
            positive.setEnabled(false);
            recipient.setEnabled(false);
            greeting.setEnabled(false);
            for (TextView themeButton : themeButtons) {
                themeButton.setEnabled(false);
            }
            AndroidUtilities.hideKeyboard(recipient);
            AndroidUtilities.hideKeyboard(greeting);
            Utilities.globalQueue.postRunnable(() -> {
                File file = render(context.getApplicationContext(), theme, headline, name, wishes);
                AndroidUtilities.runOnUIThread(() -> {
                    if (dialog.isDismissed() || !dialog.isShowing() || !AsteraHolidaySeason.isActive()) {
                        if (file != null) file.delete();
                        return;
                    }
                    if (file == null) {
                        positive.setEnabled(true);
                        recipient.setEnabled(true);
                        greeting.setEnabled(true);
                        for (TextView themeButton : themeButtons) {
                            themeButton.setEnabled(true);
                        }
                        showError(context);
                        return;
                    }
                    dialog.dismiss();
                    AndroidUtilities.runOnUIThread(() -> {
                        try {
                            if (AsteraHolidaySeason.isActive() && onReady.openPreview(file)) {
                                return;
                            }
                        } catch (RuntimeException error) {
                            FileLog.e(error);
                        }
                        file.delete();
                        showError(context);
                    }, 230);
                });
            });
        });
    }

    private static EditText createField(Context context, Theme.ResourcesProvider resourcesProvider, int hint, int limit, boolean multiline) {
        EditText field = new EditText(context);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourcesProvider));
        field.setHint(LocaleController.getString(hint));
        field.setContentDescription(LocaleController.getString(hint));
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (multiline ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        field.setSingleLine(!multiline);
        field.setMaxLines(multiline ? 3 : 1);
        field.setMinHeight(dp(multiline ? 64 : 48));
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setPadding(0, dp(8), 0, dp(8));
        field.setBackground(Theme.createEditTextDrawable(context,
                Theme.getColor(Theme.key_dialogInputField, resourcesProvider),
                Theme.getColor(Theme.key_dialogInputFieldActivated, resourcesProvider)));
        return field;
    }

    private static void addField(LinearLayout content, EditText field, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(margin);
        content.addView(field, params);
    }

    private static void updateThemeButtons(TextView[] buttons, int selected, Theme.ResourcesProvider resourcesProvider) {
        int accent = Theme.getColor(Theme.key_dialogButton, resourcesProvider);
        int normal = Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider);
        int surface = Theme.getColor(Theme.key_dialogInputField, resourcesProvider);
        for (int i = 0; i < buttons.length; i++) {
            boolean active = selected == i;
            TextView button = buttons[i];
            button.setSelected(active);
            button.setTextColor(active ? accent : normal);
            int color = active ? (accent & 0xffffff) | 0x26000000 : (surface & 0xffffff) | 0x18000000;
            button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(10), color, (accent & 0xffffff) | 0x33000000));
        }
    }

    private static String limit(String value, int maximum) {
        if (value == null) return "";
        if (value.length() <= maximum) return value;
        int end = maximum;
        if (Character.isHighSurrogate(value.charAt(end - 1))) end--;
        return value.substring(0, end);
    }

    private static String normalize(CharSequence value) {
        return value == null ? "" : value.toString().replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
    }

    private static File render(Context applicationContext, int theme, String headline, String name, String greeting) {
        Bitmap bitmap = null;
        File output = null;
        try {
            File folder = new File(applicationContext.getCacheDir(), CACHE_FOLDER);
            if (!folder.isDirectory() && !folder.mkdirs()) {
                throw new IOException("Unable to create postcard cache");
            }
            output = File.createTempFile(FILE_PREFIX, ".jpg", folder);
            bitmap = Bitmap.createBitmap(AsteraHolidayPostcardPainter.WIDTH, AsteraHolidayPostcardPainter.HEIGHT, Bitmap.Config.ARGB_8888);
            AsteraHolidayPostcardPainter.draw(new Canvas(bitmap), theme, headline, name, greeting);
            try (FileOutputStream stream = new FileOutputStream(output)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                    throw new IOException("Unable to encode postcard");
                }
            }
            if (output.length() == 0) throw new IOException("Empty postcard");
            return output;
        } catch (Exception | OutOfMemoryError error) {
            if (output != null) output.delete();
            FileLog.e(error);
            return null;
        } finally {
            if (bitmap != null) bitmap.recycle();
        }
    }

    public static int getImageWidth() {
        return AsteraHolidayPostcardPainter.WIDTH;
    }

    public static int getImageHeight() {
        return AsteraHolidayPostcardPainter.HEIGHT;
    }

    private static void showError(Context context) {
        Toast.makeText(context, LocaleController.getString(R.string.AsteraPostcardError), Toast.LENGTH_SHORT).show();
    }

    private static int dp(float value) {
        return AndroidUtilities.dp(value);
    }

    private static final class PreviewView extends View {
        private final String headline;
        private final Path clip = new Path();
        private final RectF bounds = new RectF();
        private int theme;
        private String name = "";
        private String greeting = "";

        PreviewView(Context context, String headline) {
            super(context);
            this.headline = headline;
            setContentDescription(LocaleController.getString(R.string.AsteraPostcardPreview));
        }

        void update(int theme, String name, String greeting) {
            this.theme = theme;
            this.name = name;
            this.greeting = greeting;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float scale = Math.min(getWidth() / (float) AsteraHolidayPostcardPainter.WIDTH, getHeight() / (float) AsteraHolidayPostcardPainter.HEIGHT);
            float width = AsteraHolidayPostcardPainter.WIDTH * scale;
            float height = AsteraHolidayPostcardPainter.HEIGHT * scale;
            bounds.set((getWidth() - width) / 2, (getHeight() - height) / 2, (getWidth() + width) / 2, (getHeight() + height) / 2);
            clip.reset();
            clip.addRoundRect(bounds, dp(10), dp(10), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(scale, scale);
            AsteraHolidayPostcardPainter.draw(canvas, theme, headline, name, greeting);
            canvas.restore();
        }
    }
}
