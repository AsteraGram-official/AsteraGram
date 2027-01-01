/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.appicons;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AppIconController {

    private static final List<AppIcon> allIcons =
            Collections.unmodifiableList(Arrays.asList(GeneratedAppIcons.create()));
    private static final List<String> selectableIds = Arrays.asList(
            AppIcon.DEFAULT_ID, "astera_violet", "astera_luna", "astera_prism", "astera_dusk",
            "astera_aurora", "astera_orbit", "astera_ember",
            "astera_graphite", "astera_silver", "astera_onyx", "astera_carbon", "astera_steel",
            "astera_noir", "astera_cloud", "astera_astra", "astera_chrome",
            "astera_violet_glass", "astera_aurora_glass", "astera_orbit_glass", "astera_ember_glass");

    private AppIconController() {
    }

    public static List<AppIcon> getAllIcons() {
        return allIcons;
    }

    public static List<AppIcon> getAvailableIcons() {
        List<AppIcon> icons = new ArrayList<>(selectableIds.size());
        for (String id : selectableIds) {
            AppIcon icon = findById(id);
            if (icon != null) {
                icons.add(icon);
            }
        }
        return icons;
    }

    public static AppIcon findById(String id) {
        for (AppIcon icon : getAllIcons()) {
            if (icon.id.equals(id)) {
                return icon;
            }
        }
        return null;
    }

    public static AppIcon getDefaultIcon() {
        AppIcon icon = findById(AppIcon.DEFAULT_ID);
        return icon != null ? icon : getAllIcons().get(0);
    }

    public static boolean isEnabled(AppIcon icon) {
        Context context = ApplicationLoader.applicationContext;
        int state = context.getPackageManager().getComponentEnabledSetting(icon.getComponentName(context));
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon.isDefault();
    }

    public static synchronized AppIcon getSelectedIcon() {
        for (AppIcon icon : getAvailableIcons()) {
            // Prefer the selected custom icon if a legacy update left the default enabled too.
            if (!icon.isDefault() && isEnabled(icon)) {
                return icon;
            }
        }
        return getDefaultIcon();
    }

    public static synchronized void setIcon(AppIcon icon) {
        if (icon == null || !getAvailableIcons().contains(icon)) {
            return;
        }

        Context context = ApplicationLoader.applicationContext;
        PackageManager packageManager = context.getPackageManager();
        int flags = PackageManager.DONT_KILL_APP;
        List<AppIcon> disable = new ArrayList<>();
        for (AppIcon other : getAllIcons()) {
            if (other != icon && isEnabled(other)) {
                disable.add(other);
            }
        }

        boolean enable = !isEnabled(icon);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            List<PackageManager.ComponentEnabledSetting> changes = new ArrayList<>();
            if (enable) {
                changes.add(new PackageManager.ComponentEnabledSetting(icon.getComponentName(context),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags));
            }
            for (AppIcon other : disable) {
                changes.add(new PackageManager.ComponentEnabledSetting(other.getComponentName(context),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags));
            }
            if (!changes.isEmpty()) {
                packageManager.setComponentEnabledSettings(changes);
            }
        } else {
            // Ensure the app has a launcher entry throughout the update.
            if (enable) {
                packageManager.setComponentEnabledSetting(icon.getComponentName(context),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags);
            }
            for (AppIcon other : disable) {
                packageManager.setComponentEnabledSetting(other.getComponentName(context),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags);
            }
        }
    }

    public static void fixLauncherIconIfNeeded() {
        Utilities.globalQueue.postRunnable(AppIconController::normalizeLauncherAliases);
    }

    private static synchronized void normalizeLauncherAliases() {
        setIcon(getSelectedIcon());
    }
}
