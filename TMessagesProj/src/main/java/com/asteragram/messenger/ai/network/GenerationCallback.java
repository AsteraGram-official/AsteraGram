/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.ai.network;

public interface GenerationCallback {
    default void onThinking() {
    }

    void onChunk(String string);

    void onResponse(String finalResponse);

    void onError(int errorCode, String errorMessage);
}
