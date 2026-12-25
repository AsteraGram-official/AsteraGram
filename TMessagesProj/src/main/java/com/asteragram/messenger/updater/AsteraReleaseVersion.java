package com.asteragram.messenger.updater;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AsteraReleaseVersion {
    private static final Pattern TAG = Pattern.compile("^v?([0-9]{1,5})\\.([0-9]{1,5})\\.([0-9]{1,5})(?:-build([1-9][0-9]{0,8}))?$");

    final int major, minor, patch, build;

    private AsteraReleaseVersion(int major, int minor, int patch, int build) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.build = build;
    }

    static AsteraReleaseVersion parse(String tag) {
        if (tag == null || tag.length() > 40) return null;
        Matcher matcher = TAG.matcher(tag);
        if (!matcher.matches()) return null;
        return new AsteraReleaseVersion(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)), matcher.group(4) == null ? 0 : Integer.parseInt(matcher.group(4)));
    }

    boolean newerThan(String installedVersion, int installedBuild) {
        AsteraReleaseVersion installed = parse(installedVersion);
        if (installed == null) return false;
        int order = Integer.compare(major, installed.major);
        if (order == 0) order = Integer.compare(minor, installed.minor);
        if (order == 0) order = Integer.compare(patch, installed.patch);
        if (order != 0) return order > 0;
        return build > 0 && installedBuild > 0 && build > installedBuild;
    }

    String displayVersion() {
        String version = major + "." + minor + "." + patch;
        return build > 0 ? version + " (#" + build + ")" : version;
    }
}
