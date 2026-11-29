package com.par9uet.jm.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class AppToastToneTest {

    @Test
    fun classifiesSuccessWarningErrorAndInfoMessages() {
        assertEquals(ToastTone.Success, classifyToastTone("收藏成功"))
        assertEquals(ToastTone.Success, classifyToastTone("已复制漫画编码：123456"))
        assertEquals(ToastTone.Success, classifyToastTone("已切换内置 API 优先线路：www.cdnaspa.vip"))
        assertEquals(ToastTone.Error, classifyToastTone("网络错误: 404"))
        assertEquals(ToastTone.Error, classifyToastTone("备份失败：无写入权限"))
        assertEquals(ToastTone.Warning, classifyToastTone("已是最后一页"))
        assertEquals(ToastTone.Warning, classifyToastTone("未选择备份文件"))
        assertEquals(ToastTone.Info, classifyToastTone("正在刷新线路列表"))
    }

    @Test
    fun prioritizesErrorOverSuccessForMixedOutcomeMessages() {
        assertEquals(ToastTone.Error, classifyToastTone("已收藏但移动到收藏夹失败：网络超时"))
    }
}
