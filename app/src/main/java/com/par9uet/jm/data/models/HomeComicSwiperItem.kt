package com.par9uet.jm.data.models

data class HomeComicSwiperItem(
    val id: String,
    val title: String,
    val list: List<Comic>,
    /** 下一页远端页码；null 表示该分类没有可继续加载的更多内容。 */
    val nextPage: Int? = null,
)
