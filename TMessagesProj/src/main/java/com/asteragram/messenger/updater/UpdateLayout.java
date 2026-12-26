/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.updater;

import android.app.Activity;
import android.view.ViewGroup;

import org.telegram.ui.IUpdateLayout;

public class UpdateLayout extends IUpdateLayout {
    public UpdateLayout(Activity activity, ViewGroup container) {
        super(activity, container);
    }

    @Override
    public void createUpdateUI(int currentAccount) {}

    @Override
    public void updateAppUpdateViews(int account, boolean animated) {}
}
