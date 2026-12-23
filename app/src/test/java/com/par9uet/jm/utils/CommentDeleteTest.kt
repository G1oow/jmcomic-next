package com.par9uet.jm.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentDeleteTest {

    @Test
    fun allowsDeletingOwnComment() {
        assertTrue(canDeleteComment(commentUserId = 42, currentUserId = 42))
    }

    @Test
    fun rejectsOtherUsersComment() {
        assertFalse(canDeleteComment(commentUserId = 41, currentUserId = 42))
    }

    @Test
    fun rejectsCommentWhenUserIsNotLoggedIn() {
        assertFalse(canDeleteComment(commentUserId = 0, currentUserId = 0))
        assertFalse(canDeleteComment(commentUserId = 42, currentUserId = 0))
    }

    @Test
    fun rejectsInvalidCommentAuthorId() {
        assertFalse(canDeleteComment(commentUserId = 0, currentUserId = 42))
    }

    @Test
    fun rejectsNegativeIds() {
        assertFalse(canDeleteComment(commentUserId = -1, currentUserId = -1))
        assertFalse(canDeleteComment(commentUserId = 42, currentUserId = -1))
    }
}
