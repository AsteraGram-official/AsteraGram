/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.adblock.interop;

import com.asteragram.messenger.adblock.data.BlockResult;
import com.asteragram.messenger.adblock.data.FilterListMetadata;
import com.asteragram.messenger.adblock.data.UrlCosmeticResources;

import org.telegram.messenger.FileLog;

public class NativeAdBlock {
    private static volatile Boolean loaded;

    public static synchronized boolean loadLibraries() {
        if (loaded == null) {
            try {
                System.loadLibrary("etgadblock");
                // Loading a prebuilt library can succeed even if its JNI symbols use
                // the old app namespace. Verify the binding before enabling AdBlock.
                final long probe = createFilterSet(new String[0]);
                if (probe == 0) {
                    throw new IllegalStateException("AdBlock JNI probe did not create a filter set");
                }
                destroyFilterSet(probe);
                loaded = true;
            } catch (Throwable e) {
                FileLog.e(e);
                loaded = false;
            }
        }
        return loaded;
    }

    public static boolean isLoadFailed() {
        return Boolean.FALSE.equals(loaded);
    }

    public static native long createFilterSet(String[] filters);

    public static native FilterListMetadata addFilters(long filterSetPtr, String filePath);

    public static native void destroyFilterSet(long filterSetPtr);

    public static native void useResources(long enginePtr, String[] names, String[][] aliases, String[] extensions, String[] contents);

    public static native long createEngine(long filterSetPtr);

    public static native void destroyEngine(long enginePtr);

    public static native UrlCosmeticResources getCosmeticResources(long enginePtr, String url);

    public static native String[] getHiddenSelectors(long enginePtr, String[] classes, String[] ids, String[] exceptions);

    public static native BlockResult shouldBlock(long enginePtr, String url, String sourceUrl, String resourceType);
}
