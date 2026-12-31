/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.cms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.ArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import top.ruilink.inkwash.base.domain.PageResult;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.provider.CurrentUserProviderTestSupport;
import top.ruilink.inkwash.cms.api.param.CommentParam;
import top.ruilink.inkwash.cms.api.view.CommentView;
import top.ruilink.inkwash.cms.domain.Article;
import top.ruilink.inkwash.cms.domain.ArticleTally;
import top.ruilink.inkwash.cms.domain.Comment;
import top.ruilink.inkwash.cms.enums.ArticleStatus;
import top.ruilink.inkwash.cms.mapper.ArticleMapper;
import top.ruilink.inkwash.cms.mapper.CommentInteractionMapper;
import top.ruilink.inkwash.cms.mapper.CommentMapper;
import top.ruilink.inkwash.cms.service.impl.CommentServiceImpl;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.mapper.UserMapper;

/**
 * Public comment submission unit tests; sensitive word blocking is one of the
 * review findings.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("评论提交测试")
class CommentServiceTest {

    @Mock
    private ArticleMapper articleMapper;

    @Mock
    private CommentMapper commentMapper;

    @Mock
    private CommentInteractionMapper commentInteractionMapper;

    @Mock
    private UserMapper userMapper;

    @Mock
    private SensitiveService sensitiveService;

    @InjectMocks
    private CommentServiceImpl commentService;

    @BeforeEach
    void setUp() {
        CurrentUserProviderTestSupport.installFromSecurityUtil();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        CurrentUserProviderTestSupport.reset();
    }

    private static Article publishedArticle() {
        Article article = new Article();
        article.setId(3L);
        article.setTitle("Test Published Article");
        article.setContent("Published Content");
        article.setAuthorId(1L);
        article.setStatus(ArticleStatus.PUBLISHED);
        article.setTally(new ArticleTally());
        return article;
    }

    private static CommentParam paramOf(String content) {
        CommentParam param = new CommentParam();
        param.setContent(content);
        return param;
    }

    @Test
    @DisplayName("评论命中敏感词必须被拒绝且不落库")
    void addComment_HitsSensitiveWord_Throws_NoInsert() {
        when(articleMapper.selectById(3L)).thenReturn(publishedArticle());
        lenient().doThrow(new BusinessException("error.sensitive.content_blocked")).when(sensitiveService)
            .assertNoSensitiveWords(null, "包含 以德报怨 的内容");

        var ex = assertThrows(BusinessException.class, () -> commentService.addComment(3L, paramOf("包含 以德报怨 的内容")));

        assertEquals("error.sensitive.content_blocked", ex.getMessageKey());
        verify(commentMapper, never()).insert(any());
        verify(articleMapper, never()).incrementCommentCount(3L);
    }

    @Test
    @DisplayName("正常评论通过敏感校验并落库")
    void addComment_CleanContent_Inserted() {
        when(articleMapper.selectById(3L)).thenReturn(publishedArticle());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

        CommentView view = commentService.addComment(3L, paramOf("勤劳的蜜蜂"));

        assertEquals("勤劳的蜜蜂", view.getContent());
        verify(sensitiveService).assertNoSensitiveWords(null, "勤劳的蜜蜂");
        verify(commentMapper).insert(any());
        verify(articleMapper).incrementCommentCount(3L);
    }

    @Nested
    @DisplayName("公开评论顶层分页（P1-3b）")
    class GetPublicCommentsTests {

        private void givenPublishedArticle(long articleId) {
            Article article = new Article();
            article.setId(articleId);
            article.setTitle("已发布文章");
            article.setStatus(ArticleStatus.PUBLISHED);
            article.setTally(new ArticleTally());
            when(articleMapper.selectById(articleId)).thenReturn(article);
        }

        private static Comment comment(long id, long articleId, Long commenterId, Long parentId) {
            Comment c = new Comment();
            c.setId(id);
            c.setArticleId(articleId);
            c.setCommenterId(commenterId);
            c.setParentId(parentId);
            c.setContent("c" + id);
            return c;
        }

        private static SysUser user(long id, String nickname) {
            SysUser u = new SysUser();
            u.setId(id);
            u.setNickname(nickname);
            return u;
        }

        @Test
        @DisplayName("size=999 钳到 50：page=2 时 mapper 收 offset=(2-1)*50、limit=50，PageResult 由根组装")
        void publicComments_pagedWithClampedSize() {
            givenPublishedArticle(3L);
            when(commentMapper.countVisibleRoots(3L)).thenReturn(61L);
            when(commentMapper.selectVisibleRootPage(3L, 50, 50)).thenReturn(List.of(comment(100L, 3L, 1000L, null)));
            when(commentMapper.selectVisibleByRootIds(3L, List.of(100L)))
                .thenReturn(List.of(comment(200L, 3L, 2000L, 100L)));
            when(userMapper.selectByIds(any())).thenReturn(List.of(user(1000L, "甲"), user(2000L, "乙")));

            PageResult<CommentView> result = commentService.getPublicComments(3L, 2, 999);

            verify(commentMapper).selectVisibleRootPage(3L, 50, 50);
            verify(commentMapper).selectVisibleByRootIds(3L, List.of(100L));
            assertEquals(2, result.getPageNum());
            assertEquals(50, result.getPageSize());
            assertEquals(61L, result.getTotal());
            assertEquals(1, result.getList().size());
            assertEquals("甲", result.getList().get(0).getNickname());
            assertEquals(1, result.getList().get(0).getChildren().size());
            assertEquals("乙", result.getList().get(0).getChildren().get(0).getNickname());
        }

        @Test
        @DisplayName("page=0 钳到 1：offset=0；无根评论时不查子回复")
        void publicComments_pageClamped_noRootsSkipsReplies() {
            givenPublishedArticle(3L);
            when(commentMapper.countVisibleRoots(3L)).thenReturn(3L);
            when(commentMapper.selectVisibleRootPage(3L, 0, 20)).thenReturn(new ArrayList<>());

            PageResult<CommentView> result = commentService.getPublicComments(3L, 0, 20);

            verify(commentMapper).selectVisibleRootPage(3L, 0, 20);
            verify(commentMapper, never()).selectVisibleByRootIds(any(), any());
            assertEquals(0, result.getList().size());
            assertEquals(3L, result.getTotal());
            assertEquals(1, result.getPageNum());
        }

        @Test
        @DisplayName("未发布文章拒绝公开读取评论（403 not_viewable）")
        void publicComments_notViewable_throws() {
            Article article = new Article();
            article.setId(3L);
            article.setTitle("草稿文章");
            article.setStatus(ArticleStatus.DRAFT);
            article.setTally(new ArticleTally());
            when(articleMapper.selectById(3L)).thenReturn(article);

            var ex = assertThrows(BusinessException.class, () -> commentService.getPublicComments(3L, 1, 20));

            assertEquals("error.comment.not_viewable", ex.getMessageKey());
            verify(commentMapper, never()).selectVisibleRootPage(any(), anyInt(), anyInt());
        }

        @Test
        @DisplayName("深层回复链在根分页下仍完整装配（逐层下探）")
        void publicComments_deepChain_fullyAssembled() {
            givenPublishedArticle(3L);
            when(commentMapper.countVisibleRoots(3L)).thenReturn(1L);
            when(commentMapper.selectVisibleRootPage(3L, 0, 20)).thenReturn(List.of(comment(1L, 3L, 100L, null)));
            when(commentMapper.selectVisibleByRootIds(3L, List.of(1L))).thenReturn(List.of(comment(2L, 3L, 100L, 1L)));
            when(commentMapper.selectVisibleByRootIds(3L, List.of(2L))).thenReturn(List.of(comment(3L, 3L, 100L, 2L)));
            when(commentMapper.selectVisibleByRootIds(3L, List.of(3L))).thenReturn(List.of());
            when(userMapper.selectByIds(any())).thenReturn(List.of(user(100L, "甲")));

            PageResult<CommentView> result = commentService.getPublicComments(3L, 1, 20);

            CommentView root = result.getList().get(0);
            assertEquals("c2", root.getChildren().get(0).getContent());
            assertEquals("c3", root.getChildren().get(0).getChildren().get(0).getContent());
            verify(userMapper, times(1)).selectByIds(any());
            verify(commentMapper, times(3)).selectVisibleByRootIds(eq(3L), anyList());
        }
    }

    @Nested
    @DisplayName("删除评论级联子孙（P2-1）")
    class DeleteCommentCascadeTests {

        private static Comment comment(long id, long articleId, Long commenterId, Long parentId) {
            Comment c = new Comment();
            c.setId(id);
            c.setArticleId(articleId);
            c.setCommenterId(commenterId);
            c.setParentId(parentId);
            c.setContent("c" + id);
            return c;
        }

        @Test
        @DisplayName("删除根评论级联全部子孙（含隐藏回复）并按实扣减文章评论数")
        void deleteComment_cascadesDescendantsAndAdjustsCount() {
            Comment root = comment(1L, 99L, 42L, null);
            Comment reply10 = comment(10L, 99L, 42L, 1L);
            Comment reply11 = comment(11L, 99L, 42L, 1L);
            // 深层 + 隐藏状态：回收站类回复也要一并移除
            Comment hiddenDeep = comment(12L, 99L, 42L, 10L);
            hiddenDeep.setContent("hidden");
            when(commentMapper.selectById(1L)).thenReturn(root);
            when(commentMapper.selectAllByArticleIdAllStatuses(99L))
                .thenReturn(new ArrayList<>(List.of(root, reply10, reply11, hiddenDeep)));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

            commentService.deleteComment(1L);

            verify(commentMapper).deleteByIds(List.of(1L, 10L, 11L, 12L));
            verify(articleMapper).adjustCommentCount(99L, -4);
            // 被删评论（含子孙）的互动行必须先清，避免孤儿行
            verify(commentInteractionMapper).deleteByComment(1L);
            verify(commentInteractionMapper).deleteByComment(10L);
            verify(commentInteractionMapper).deleteByComment(11L);
            verify(commentInteractionMapper).deleteByComment(12L);
        }

        @Test
        @DisplayName("删除叶子评论只扣 1")
        void deleteComment_leafAdjustsCountByOne() {
            Comment leaf = comment(7L, 99L, 42L, null);
            when(commentMapper.selectById(7L)).thenReturn(leaf);
            when(commentMapper.selectAllByArticleIdAllStatuses(99L)).thenReturn(new ArrayList<>(List.of(leaf)));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

            commentService.deleteComment(7L);

            verify(commentMapper).deleteByIds(List.of(7L));
            verify(articleMapper).adjustCommentCount(99L, -1);
        }
    }

    @Nested
    @DisplayName("回复父评论校验与深度上限（P3-1）")
    class ReplyValidationTests {

        private static Comment comment(long id, long articleId, Long parentId) {
            Comment c = new Comment();
            c.setId(id);
            c.setArticleId(articleId);
            c.setCommenterId(100L);
            c.setParentId(parentId);
            c.setContent("c" + id);
            return c;
        }

        private CommentParam replyTo(Long parentId) {
            CommentParam param = new CommentParam();
            param.setContent("回复");
            param.setParentId(parentId);
            return param;
        }

        @Test
        @DisplayName("父评论属于另一篇文章时拒绝且不落库")
        void addComment_parentFromAnotherArticle_throws() {
            when(articleMapper.selectById(3L)).thenReturn(publishedArticle());
            when(commentMapper.selectVisibleById(77L)).thenReturn(comment(77L, 4L, null));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

            var ex = assertThrows(BusinessException.class, () -> commentService.addComment(3L, replyTo(77L)));

            assertEquals("error.comment.parent_invalid", ex.getMessageKey());
            verify(commentMapper, never()).insert(any());
            verify(articleMapper, never()).incrementCommentCount(3L);
        }

        @Test
        @DisplayName("父评论不存在或不可见时拒绝")
        void addComment_parentMissing_throws() {
            when(articleMapper.selectById(3L)).thenReturn(publishedArticle());
            when(commentMapper.selectVisibleById(88L)).thenReturn(null);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

            var ex = assertThrows(BusinessException.class, () -> commentService.addComment(3L, replyTo(88L)));

            assertEquals("error.comment.parent_invalid", ex.getMessageKey());
        }

        @Test
        @DisplayName("回复链超过 5 层时拒绝")
        void addComment_depthExceeded_throws() {
            when(articleMapper.selectById(3L)).thenReturn(publishedArticle());
            when(commentMapper.selectVisibleById(5L)).thenReturn(comment(5L, 3L, 4L));
            when(commentMapper.selectVisibleById(4L)).thenReturn(comment(4L, 3L, 3L));
            when(commentMapper.selectVisibleById(3L)).thenReturn(comment(3L, 3L, 2L));
            when(commentMapper.selectVisibleById(2L)).thenReturn(comment(2L, 3L, 1L));
            when(commentMapper.selectVisibleById(1L)).thenReturn(comment(1L, 3L, null));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

            var ex = assertThrows(BusinessException.class, () -> commentService.addComment(3L, replyTo(5L)));

            assertEquals("error.comment.depth_exceeded", ex.getMessageKey());
            verify(commentMapper, never()).insert(any());
        }

        @Test
        @DisplayName("合法父评论可正常回复")
        void addComment_validParent_inserts() {
            when(articleMapper.selectById(3L)).thenReturn(publishedArticle());
            when(commentMapper.selectVisibleById(10L)).thenReturn(comment(10L, 3L, null));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));

            CommentView view = commentService.addComment(3L, replyTo(10L));

            assertEquals("回复", view.getContent());
            verify(commentMapper).insert(any());
            verify(articleMapper).incrementCommentCount(3L);
        }
    }

    @Nested
    @DisplayName("评论点赞并发兜底（P3-4）")
    class AgreeRaceTests {

        private void givenVisibleComment() {
            when(commentMapper.selectById(5L)).thenReturn(new Comment());
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("42", "n/a"));
        }

        @Test
        @DisplayName("并发插入撞唯一键后由条件更新认领，翻转时计数一次")
        void agreeComment_duplicateInsert_recoversViaConditionalUpdate() {
            givenVisibleComment();
            when(commentInteractionMapper.selectByCommentAndUser(5L, 42L)).thenReturn(null);
            when(commentInteractionMapper.insert(any()))
                .thenThrow(new DuplicateKeyException("uk_comment_actor"));
            when(commentInteractionMapper.agreeIfNotAgreed(5L, 42L)).thenReturn(1);

            commentService.agreeComment(5L);

            verify(commentInteractionMapper).agreeIfNotAgreed(5L, 42L);
            verify(commentMapper).incrementAgreeCount(5L);
        }

        @Test
        @DisplayName("并发插入撞唯一键但已点赞：条件更新返回 0，不重复计数")
        void agreeComment_duplicateInsertAlreadyAgreed_doesNotDoubleCount() {
            givenVisibleComment();
            when(commentInteractionMapper.selectByCommentAndUser(5L, 42L)).thenReturn(null);
            when(commentInteractionMapper.insert(any()))
                .thenThrow(new DuplicateKeyException("uk_comment_actor"));
            when(commentInteractionMapper.agreeIfNotAgreed(5L, 42L)).thenReturn(0);

            commentService.agreeComment(5L);

            verify(commentInteractionMapper).agreeIfNotAgreed(5L, 42L);
            verify(commentMapper, never()).incrementAgreeCount(5L);
        }
    }
}
