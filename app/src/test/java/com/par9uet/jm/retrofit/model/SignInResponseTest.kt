package com.par9uet.jm.retrofit.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SignInResponseTest {

    @Test
    fun formatsReceiptWithCoinAndExp() {
        val response = SignInResponse(msg = "Jcoin:70 EXP:70", coin = 70, exp = 70)

        assertEquals("签到成功：70 金币 + 70 经验", response.formatReceiptMessage())
    }

    @Test
    fun formatsReceiptWithPartialRewards() {
        assertEquals("签到成功：70 金币", SignInResponse(coin = 70).formatReceiptMessage())
        assertEquals("补签成功：70 经验", SignInResponse(exp = 70).formatReceiptMessage("补签成功"))
    }

    @Test
    fun formatsZeroRewardsAsExplicitRewards() {
        assertEquals(
            "签到成功：0 金币 + 0 经验",
            SignInResponse(msg = "ignored", coin = 0, exp = 0).formatReceiptMessage(),
        )
        assertEquals(
            "补签成功：0 金币 + 5 经验",
            SignInResponse(coin = 0, exp = 5).formatReceiptMessage("补签成功"),
        )
    }

    @Test
    fun fallsBackToServerMessageWhenRewardsMissing() {
        assertEquals("签到成功！", SignInResponse(msg = "签到成功！").formatReceiptMessage())
        assertEquals("补签成功！", SignInResponse(msg = "补签成功！").formatReceiptMessage("补签成功"))
    }

    @Test
    fun fallsBackToActionLabelWhenMessageBlank() {
        assertEquals("签到成功", SignInResponse(msg = "  ").formatReceiptMessage())
        assertEquals("签到成功", SignInResponse(msg = null).formatReceiptMessage())
        assertEquals("补签成功", SignInResponse(msg = null).formatReceiptMessage("补签成功"))
    }
}
