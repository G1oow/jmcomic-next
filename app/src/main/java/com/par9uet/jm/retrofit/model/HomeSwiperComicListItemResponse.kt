package com.par9uet.jm.retrofit.model

import com.google.gson.annotations.SerializedName
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.HomeComicSwiperItem

class HomeSwiperComicListItemResponse(
    val id: String,
    val title: String,
    val slug: String,
    val type: String,
    val filter_val: String,
    val content: List<ListItem>,
    /** 内置 API 分类可继续加载的下一页页码；响应 JSON 不携带此字段。 */
    @Transient
    val nextPage: Int? = null,
) {
    data class ListItem(
        val id: String,
        val author: String,
        val description: String?,
        val name: String,
        val image: String,
        val category: Category,
        val category_sub: Category,
        val liked: Boolean,
        val is_favorite: Boolean,
        val update_at: Int,
        val tags: List<String>? = null,
        @SerializedName(
            value = "hidden_tags",
            alternate = ["hiddenTags", "tags_hidden", "tagsHide", "tags_hide", "hidden_tag"]
        )
        val hidden_tags: List<String>? = null,
    ) {
        data class Category(
            val id: String?,
            val title: String?
        )
    }

    fun toHomeComicSwiperItem(): HomeComicSwiperItem {
        return HomeComicSwiperItem(
            id = id,
            title = title,
            list = content.map { it.toComic() },
            nextPage = nextPage,
        )
    }
}

fun HomeSwiperComicListItemResponse.ListItem.toComic(): Comic {
    return Comic(
        id = id.toInt(),
        name = name,
        authorList = listOf(author),
        description = description ?: "",
        readCount = 0,
        likeCount = 0,
        commentCount = 0,
        tagList = listOfNotNull(tags, hidden_tags)
            .flatten()
            .filter { tag -> tag.isNotBlank() }
            .distinct(),
        roleList = listOf(),
        workList = listOf(),
        isLike = false,
        isCollect = false,
        relateComicList = listOf(),
        comicChapterList = listOf(),
        coverUrl = image,
        price = 0,
        isBuy = false,
    )
}
