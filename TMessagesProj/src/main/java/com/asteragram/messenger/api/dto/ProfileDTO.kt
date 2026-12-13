/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.api.dto

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.asteragram.messenger.api.model.ProfileStatus
import com.asteragram.messenger.api.model.ProfileType

@Entity
data class ProfileDTO(
    @PrimaryKey
    val id: Long,
    val type: ProfileType,
    val status: ProfileStatus,
    val badge: BadgeDTO?,
    val nowPlaying: NowPlayingInfoDTO?,
    val deleted: Boolean?,
    val canChangeBadge: Boolean?,
    val number: Int? = null
)