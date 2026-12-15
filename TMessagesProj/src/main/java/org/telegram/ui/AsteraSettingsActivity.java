package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.EditText;
import com.asteragram.messenger.AsteraPreferences;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.PushDiagnostic;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import java.util.ArrayList;
import static org.telegram.messenger.LocaleController.getString;

public final class AsteraSettingsActivity extends BaseFragment {
    private static final int CONFIRM_LINKS = 1;
    private static final int SHOW_BADGES = 2;
    private static final int USE_CHATS_TITLE = 3;
    private static final int CENTER_TITLE = 4;
    private static final int PUSH_DIAGNOSTIC = 5;
    private static final int GARLAND = 6;
    private static final int CHANNEL = 7;
    private static final int EXPORT_FOLDER = 8;
    private UniversalRecyclerView list;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(getString(R.string.AsteraSettingsTitle));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        final FrameLayout root = new FrameLayout(context);
        fragmentView = root;
        list = new UniversalRecyclerView(this, this::fill, this::onClick, null);
        list.setSections();
        list.setSectionsDrawBackground(true);
        list.setVerticalScrollBarEnabled(false);
        root.addView(list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return root;
    }

    private void fill(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.AsteraAppearance)));
        items.add(UItem.asCheck(USE_CHATS_TITLE, getString(R.string.AsteraUseChatsTitle)).setChecked(AsteraPreferences.useChatsTitle()));
        items.add(UItem.asCheck(CENTER_TITLE, getString(R.string.AsteraCenterChatsTitle)).setChecked(AsteraPreferences.centerTitle()));
        items.add(UItem.asCheck(GARLAND, getString(R.string.AsteraGarland)).setChecked(AsteraPreferences.showGarland()));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.AsteraSettingsChats)));
        items.add(UItem.asCheck(CONFIRM_LINKS, getString(R.string.AsteraConfirmLinks)).setChecked(AsteraPreferences.confirmLinks()));
        items.add(UItem.asShadow(getString(R.string.AsteraConfirmLinksInfo)));
        items.add(UItem.asHeader(getString(R.string.AsteraSettingsBadges)));
        items.add(UItem.asCheck(SHOW_BADGES, getString(R.string.AsteraShowBadges)).setChecked(AsteraPreferences.showBadges()));
        items.add(UItem.asShadow(getString(R.string.AsteraShowBadgesInfo)));
        items.add(UItem.asHeader(getString(R.string.Notifications)));
        items.add(UItem.asButton(PUSH_DIAGNOSTIC, getString(R.string.AsteraPushDiagnostic)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.StorageUsage)));
        items.add(UItem.asButton(EXPORT_FOLDER, getString(R.string.AsteraExportFolder) + ": " + AsteraPreferences.exportFolder()));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.AsteraCommunity)));
        items.add(UItem.asButton(CHANNEL, getString(R.string.AsteraChannel)));
        items.add(UItem.asShadow("AsteraGram " + BuildVars.BUILD_VERSION_STRING));
    }

    private void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == CONFIRM_LINKS) AsteraPreferences.toggleConfirmLinks();
        else if (item.id == SHOW_BADGES) AsteraPreferences.toggleBadges();
        else if (item.id == USE_CHATS_TITLE) AsteraPreferences.toggleChatsTitle();
        else if (item.id == CENTER_TITLE) AsteraPreferences.toggleCenterTitle();
        else if (item.id == GARLAND) AsteraPreferences.toggleGarland();
        else if (item.id == EXPORT_FOLDER && getParentActivity() != null) {
            final EditText input = new EditText(getParentActivity());
            input.setSingleLine(true);
            input.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(64) });
            input.setText(AsteraPreferences.exportFolder());
            input.setTextColor(getThemedColor(org.telegram.ui.ActionBar.Theme.key_dialogTextBlack));
            final FrameLayout field = new FrameLayout(getParentActivity());
            field.addView(input, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, android.view.Gravity.FILL_HORIZONTAL, 20, 0, 20, 0));
            showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                    .setTitle(getString(R.string.AsteraExportFolder))
                    .setView(field)
                    .setPositiveButton(getString(R.string.Save), (dialog, which) -> {
                        AsteraPreferences.setExportFolder(input.getText().toString());
                        list.adapter.update(true);
                    })
                    .setNegativeButton(getString(R.string.Cancel), null).create());
            return;
        }
        else if (item.id == CHANNEL && getParentActivity() != null) {
            org.telegram.messenger.browser.Browser.openUrl(getParentActivity(), "https://t.me/astera_gram");
            return;
        }
        else if (item.id == PUSH_DIAGNOSTIC && getParentActivity() != null) {
            showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                    .setTitle(getString(R.string.AsteraPushDiagnostic))
                    .setMessage(getString(R.string.AsteraPushDiagnosticInfo))
                    .setPositiveButton(getString(R.string.AsteraPushDiagnosticStart), (dialog, which) -> PushDiagnostic.start())
                    .setNegativeButton(getString(R.string.AsteraPushDiagnosticCopy),
                            (dialog, which) -> AndroidUtilities.addToClipboard(PushDiagnostic.summary()))
                    .setNeutralButton(getString(R.string.AsteraPushDiagnosticClear), (dialog, which) -> PushDiagnostic.clear())
                    .create());
            return;
        } else return;
        list.adapter.update(true);
    }
}
