/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.ai.network.backend;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.asteragram.messenger.ai.data.Message;
import com.asteragram.messenger.ai.data.Role;
import com.asteragram.messenger.ai.data.Service;

import java.util.List;

public record BackendRequest(
        @NonNull Service service,
        @Nullable Role role,
        @NonNull List<Message> history,
        @NonNull Message currentMessage,
        boolean stream,
        float temperature,
        int maxOutputTokens
) {
}
