package com.par9uet.jm.utils

/** 仅当评论作者是当前用户且用户 ID 有效时允许删除，避免误删他人内容。 */
internal fun canDeleteComment(commentUserId: Int, currentUserId: Int): Boolean =
    currentUserId > 0 && commentUserId == currentUserId
