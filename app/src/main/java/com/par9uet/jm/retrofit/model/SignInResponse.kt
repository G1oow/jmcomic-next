package com.par9uet.jm.retrofit.model

data class SignInResponse(
    val msg: String? = null,
    val coin: Int? = null,
    val exp: Int? = null,
) {
    fun formatReceiptMessage(actionLabel: String = "签到成功"): String {
        val rewardParts = listOfNotNull(
            coin?.let { "$it 金币" },
            exp?.let { "$it 经验" },
        )
        return if (rewardParts.isEmpty()) {
            msg?.takeIf { it.isNotBlank() } ?: actionLabel
        } else {
            "$actionLabel：${rewardParts.joinToString(" + ")}"
        }
    }
}