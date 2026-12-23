package com.par9uet.jm.repository

import com.par9uet.jm.data.models.CollectComicOrderFilter
import com.par9uet.jm.data.models.SignInHistoryMonth
import com.par9uet.jm.data.models.SignInHistoryOption
import com.par9uet.jm.data.models.TagBlockState
import com.par9uet.jm.retrofit.model.LoginResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.SignInDataResponse
import com.par9uet.jm.retrofit.model.SignInResponse
import com.par9uet.jm.retrofit.model.UserCollectComicListResponse
import com.par9uet.jm.retrofit.model.UserHistoryComicListResponse
import com.par9uet.jm.retrofit.model.UserHistoryCommentListResponse
import java.time.LocalDate

interface UserRepository {
    suspend fun login(username: String, password: String): NetWorkResult<LoginResponse>
    suspend fun logout(): NetWorkResult<Unit>
    suspend fun getCollectComicList(
        page: Int = 1,
        order: CollectComicOrderFilter = CollectComicOrderFilter.COLLECT_TIME,
        folderId: Int = 0,
        enrichTags: Boolean = false,
    ): NetWorkResult<UserCollectComicListResponse>

    suspend fun getHistoryComicList(page: Int = 1): NetWorkResult<UserHistoryComicListResponse>
    suspend fun deleteHistoryComic(id: Int): NetWorkResult<Unit>
    suspend fun getHistoryCommentList(
        page: Int = 1,
        userId: Int
    ): NetWorkResult<UserHistoryCommentListResponse>

    suspend fun getSignData(
        userId: Int,
    ): NetWorkResult<SignInDataResponse>

    suspend fun signIn(
        userId: Int,
        dailyId: Int,
    ): NetWorkResult<SignInResponse>

    suspend fun makeupCheckIn(
        userId: Int,
        dailyId: Int,
        date: LocalDate,
    ): NetWorkResult<SignInResponse>

    suspend fun getSignInHistoryOptions(userId: Int): NetWorkResult<List<SignInHistoryOption>>

    suspend fun filterSignInHistoryMonths(filter: String): NetWorkResult<List<SignInHistoryMonth>>

    suspend fun getTagBlockState(): NetWorkResult<TagBlockState>

    suspend fun saveBlockedTags(tags: List<String>): NetWorkResult<Unit>
}
