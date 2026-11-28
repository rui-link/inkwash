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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.cms.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.provider.CurrentUserLookup;
import top.ruilink.inkwash.base.provider.CurrentUserProvider;
import top.ruilink.inkwash.base.service.CacheService;
import top.ruilink.inkwash.base.support.file.service.FileUploadService;
import top.ruilink.inkwash.base.web.SortValidator;
import top.ruilink.inkwash.cms.domain.Article;
import top.ruilink.inkwash.cms.enums.ArticleStatus;
import top.ruilink.inkwash.cms.mapper.ArticleMapper;
import top.ruilink.inkwash.cms.mapper.CategoryMapper;
import top.ruilink.inkwash.cms.mapper.CommentInteractionMapper;
import top.ruilink.inkwash.cms.mapper.CommentMapper;
import top.ruilink.inkwash.cms.mapper.InteractionMapper;
import top.ruilink.inkwash.cms.mapper.TermMapper;
import top.ruilink.inkwash.cms.service.impl.ArticleServiceImpl;

/**
 * Locks the article transition behavior table: source/target status, opinion
 * requirement, error keys, event intent and actor rules.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class ArticleTransitionPolicyTest {

    @AfterEach
    void tearDown() {
        CurrentUserProvider.install(null);
    }

    private static Article article(ArticleStatus status, Long authorId) {
        Article article = new Article();
        article.setId(1L);
        article.setTitle("title");
        article.setContent("content");
        article.setAuthorId(authorId);
        article.setStatus(status);
        return article;
    }

    private static void assertTransition(ArticleTransitionPolicy.Action action, ArticleStatus from, ArticleStatus to,
        boolean requiresOpinion, String errorCode, ArticleStatus eventStatus, boolean eventHasOperator) {
        ArticleTransitionPolicy.Transition transition = ArticleTransitionPolicy.forAction(action);

        assertEquals(from, transition.from(), action + " source status");
        assertEquals(to, transition.to(), action + " target status");
        assertEquals(requiresOpinion, transition.requiresOpinion(), action + " opinion requirement");
        assertEquals(errorCode, transition.errorCode(), action + " error key");
        assertEquals(eventStatus, transition.eventStatus(), action + " event status");
        assertEquals(eventHasOperator, transition.eventHasOperator(), action + " event operator");
    }

    @Nested
    @DisplayName("行为表")
    class BehaviorTable {

        @Test
        @DisplayName("六种流转的源/目标状态、意见要求、错误码与事件意图")
        void locksAllSixTransitions() {
            assertTransition(ArticleTransitionPolicy.Action.SUBMIT, ArticleStatus.DRAFT, ArticleStatus.PENDING, false,
                "error.article.submit_requires_draft", ArticleStatus.PENDING, true);
            assertTransition(ArticleTransitionPolicy.Action.RESUBMIT, ArticleStatus.REJECTED, ArticleStatus.PENDING,
                false, "error.article.resubmit_requires_rejected", ArticleStatus.PENDING, true);
            assertTransition(ArticleTransitionPolicy.Action.APPROVE, ArticleStatus.PENDING, ArticleStatus.APPROVED,
                false, "error.article.review_requires_pending", ArticleStatus.APPROVED, true);
            assertTransition(ArticleTransitionPolicy.Action.REJECT, ArticleStatus.PENDING, ArticleStatus.REJECTED,
                true, "error.article.review_requires_pending", ArticleStatus.REJECTED, true);
            assertTransition(ArticleTransitionPolicy.Action.PUBLISH, ArticleStatus.APPROVED, ArticleStatus.PUBLISHED,
                false, "error.article.publish_requires_approved", ArticleStatus.PUBLISHED, false);
            assertTransition(ArticleTransitionPolicy.Action.RETRACT, ArticleStatus.PUBLISHED, ArticleStatus.RETRACTED,
                false, "error.article.not_retractable", null, false);
        }
    }

    @Nested
    @DisplayName("意见校验")
    class OpinionValidation {

        @Test
        @DisplayName("通过时忽略缺失意见")
        void approveIgnoresMissingOpinion() {
            assertDoesNotThrow(() -> ArticleTransitionPolicy.validateOpinion(true, null));
            assertDoesNotThrow(() -> ArticleTransitionPolicy.validateOpinion(true, "ignored"));
        }

        @Test
        @DisplayName("驳回时缺失或空白意见抛参数校验异常")
        void rejectRequiresNonBlankOpinion() {
            BusinessException missing = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.validateOpinion(false, null));
            assertEquals("error.validation.param", missing.getMessageKey());

            BusinessException blank = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.validateOpinion(false, " "));
            assertEquals("error.validation.param", blank.getMessageKey());

            assertDoesNotThrow(() -> ArticleTransitionPolicy.validateOpinion(false, "论据不足"));
        }
    }

    @Nested
    @DisplayName("操作者校验")
    class ActorRules {

        @Test
        @DisplayName("提交与重提只允许作者")
        void submitAndResubmitRequireAuthor() {
            Article draft = article(ArticleStatus.DRAFT, 1L);
            assertDoesNotThrow(() -> ArticleTransitionPolicy.assertActorAllowed(
                ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.SUBMIT), draft, 1L, false));

            BusinessException submit = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.assertActorAllowed(
                    ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.SUBMIT), draft, 2L, false));
            assertEquals(HttpStatus.FORBIDDEN, submit.getHttpStatus());
            assertEquals("error.article.not_owner", submit.getMessageKey());

            Article rejected = article(ArticleStatus.REJECTED, 1L);
            BusinessException resubmit = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.assertActorAllowed(
                    ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.RESUBMIT), rejected, 2L, false));
            assertEquals("error.article.not_owner", resubmit.getMessageKey());
        }

        @Test
        @DisplayName("审核禁止自审，但允许他人审核")
        void reviewForbidsSelfReview() {
            Article pending = article(ArticleStatus.PENDING, 1L);

            BusinessException approve = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.assertActorAllowed(
                    ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.APPROVE), pending, 1L, false));
            assertEquals(HttpStatus.FORBIDDEN, approve.getHttpStatus());
            assertEquals("error.article.not_reviewable_self", approve.getMessageKey());

            BusinessException reject = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.assertActorAllowed(
                    ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.REJECT), pending, 1L, false));
            assertEquals("error.article.not_reviewable_self", reject.getMessageKey());

            assertDoesNotThrow(() -> ArticleTransitionPolicy.assertActorAllowed(
                ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.APPROVE), pending, 2L, false));
        }

        @Test
        @DisplayName("发布禁止自发布，但允许他人发布")
        void publishForbidsSelfPublish() {
            Article approved = article(ArticleStatus.APPROVED, 1L);

            BusinessException self = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.assertActorAllowed(
                    ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.PUBLISH), approved, 1L, false));
            assertEquals(HttpStatus.FORBIDDEN, self.getHttpStatus());
            assertEquals("error.article.not_publishable_self", self.getMessageKey());

            assertDoesNotThrow(() -> ArticleTransitionPolicy.assertActorAllowed(
                ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.PUBLISH), approved, 2L, false));
        }

        @Test
        @DisplayName("撤回允许作者或管理员，其他操作者 403")
        void retractAllowsAuthorOrAdmin() {
            Article published = article(ArticleStatus.PUBLISHED, 1L);

            assertDoesNotThrow(() -> ArticleTransitionPolicy.assertActorAllowed(
                ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.RETRACT), published, 1L, false));
            assertDoesNotThrow(() -> ArticleTransitionPolicy.assertActorAllowed(
                ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.RETRACT), published, 2L, true));

            BusinessException denied = assertThrows(BusinessException.class,
                () -> ArticleTransitionPolicy.assertActorAllowed(
                    ArticleTransitionPolicy.forAction(ArticleTransitionPolicy.Action.RETRACT), published, 2L, false));
            assertEquals(HttpStatus.FORBIDDEN, denied.getHttpStatus());
            assertEquals("error.article.not_retractable", denied.getMessageKey());
        }
    }

    @Nested
    @DisplayName("并发冲突")
    class StatusConflict {

        @Test
        @DisplayName("条件更新落空仍由 applyTransition 报 error.article.status_conflict")
        void concurrentStatusChangeSurfacesStatusConflict() {
            CurrentUserProvider.install(new CurrentUserLookup(() -> 1L, () -> 1L, () -> "author", () -> true,
                () -> false, () -> false, _ -> false, () -> "作者甲"));

            ArticleMapper articleMapper = mock(ArticleMapper.class);
            when(articleMapper.selectById(1L)).thenReturn(article(ArticleStatus.DRAFT, 1L));
            when(articleMapper.updateStatus(any(Article.class), anyInt())).thenReturn(0);

            ArticleServiceImpl service = new ArticleServiceImpl(articleMapper, mock(SensitiveService.class),
                mock(CategoryMapper.class), mock(TermMapper.class), mock(SortValidator.class),
                mock(FileUploadService.class), mock(ApplicationEventPublisher.class), mock(ArticleViewResolver.class),
                mock(CommentMapper.class), mock(CommentInteractionMapper.class), mock(InteractionMapper.class),
                mock(CacheService.class));

            BusinessException conflict = assertThrows(BusinessException.class, () -> service.commitArticle(1L));

            assertEquals("error.article.status_conflict", conflict.getMessageKey());
        }
    }
}
