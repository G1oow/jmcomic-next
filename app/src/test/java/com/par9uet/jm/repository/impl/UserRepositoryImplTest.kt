package com.par9uet.jm.repository.impl

import io.github.jukomu.jmcomic.api.model.JmDailyCheckInResult
import org.junit.Assert.assertEquals
import org.junit.Test

class UserRepositoryImplTest {

    @Test
    fun mapsCheckInResultMessage() {
        val response = JmDailyCheckInResult("签到成功，获得 10 金币", 10, 20).toSignInResponse()

        assertEquals("签到成功，获得 10 金币", response.msg)
    }

    @Test
    fun fallsBackWhenCheckInMessageIsBlank() {
        assertEquals("签到成功", JmDailyCheckInResult("  ", null, null).toSignInResponse().msg)
        assertEquals("签到成功", JmDailyCheckInResult(null, null, null).toSignInResponse().msg)
    }
}
