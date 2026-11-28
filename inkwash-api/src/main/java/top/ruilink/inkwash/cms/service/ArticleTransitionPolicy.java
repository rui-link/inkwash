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

import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.cms.domain.Article;
import top.ruilink.inkwash.cms.enums.ArticleStatus;

/**
 * Single decision point for article status transitions.
 *
 * <p>
 * The table owns the source and target status, whether an opinion is required,
 * the error key surfaced for a status mismatch, and the event intent. Actor
 * rules (author-only submission, separation of review and publication duties,
 * author-or-admin retraction) are also decided here. The {@link Article} domain
 * methods keep their lower-level state guards unchanged; this policy replaces
 * only the service's former duplicate pre-checks.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class ArticleTransitionPolicy {

    /**
     * Article workflow actions.
     */
    public enum Action {
        SUBMIT, RESUBMIT, APPROVE, REJECT, PUBLISH, RETRACT
    }

    /**
     * One row of the transition behavior table.
     *
     * @param from            required source status
     * @param to              target status
     * @param requiresOpinion whether the action needs a non-blank opinion
     * @param errorCode       key surfaced when the source status does not match
     * @param eventStatus     status carried by the notice event, or {@code null}
     *                        when the action emits no event
     * @param eventHasOperator whether the notice event carries the acting user
     */
    public record Transition(ArticleStatus from, ArticleStatus to, boolean requiresOpinion, String errorCode,
        ArticleStatus eventStatus, boolean eventHasOperator) {
    }

    private static final Map<Action, Transition> TABLE = Map.of(
        Action.SUBMIT, new Transition(ArticleStatus.DRAFT, ArticleStatus.PENDING, false,
            "error.article.submit_requires_draft", ArticleStatus.PENDING, true),
        Action.RESUBMIT, new Transition(ArticleStatus.REJECTED, ArticleStatus.PENDING, false,
            "error.article.resubmit_requires_rejected", ArticleStatus.PENDING, true),
        Action.APPROVE, new Transition(ArticleStatus.PENDING, ArticleStatus.APPROVED, false,
            "error.article.review_requires_pending", ArticleStatus.APPROVED, true),
        Action.REJECT, new Transition(ArticleStatus.PENDING, ArticleStatus.REJECTED, true,
            "error.article.review_requires_pending", ArticleStatus.REJECTED, true),
        Action.PUBLISH, new Transition(ArticleStatus.APPROVED, ArticleStatus.PUBLISHED, false,
            "error.article.publish_requires_approved", ArticleStatus.PUBLISHED, false),
        Action.RETRACT, new Transition(ArticleStatus.PUBLISHED, ArticleStatus.RETRACTED, false,
            "error.article.not_retractable", null, false));

    private ArticleTransitionPolicy() {
    }

    /**
     * @param action workflow action
     * @return the behavior-table row for {@code action}
     */
    public static Transition forAction(Action action) {
        return TABLE.get(action);
    }

    /**
     * Rejects a rejection without a non-blank opinion. Approval ignores any
     * supplied opinion.
     *
     * @param approved whether the review approves the article
     * @param opinion  reviewer opinion
     */
    public static void validateOpinion(boolean approved, String opinion) {
        if (!approved && !StringUtils.hasText(opinion)) {
            throw new BusinessException("error.validation.param");
        }
    }

    /**
     * Enforces the actor rule attached to the transition's target status.
     *
     * @param transition behavior-table row
     * @param article    article being transitioned
     * @param actorId    current user id
     * @param isAdmin    whether the current user is an administrator
     */
    public static void assertActorAllowed(Transition transition, Article article, Long actorId, boolean isAdmin) {
        Long authorId = article.getAuthorId();
        switch (transition.to()) {
            case PENDING -> {
                if (!Objects.equals(authorId, actorId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "error.article.not_owner");
                }
            }
            case APPROVED, REJECTED -> {
                if (Objects.equals(authorId, actorId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "error.article.not_reviewable_self");
                }
            }
            case PUBLISHED -> {
                if (Objects.equals(authorId, actorId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "error.article.not_publishable_self");
                }
            }
            case RETRACTED -> {
                if (!Objects.equals(authorId, actorId) && !isAdmin) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "error.article.not_retractable");
                }
            }
            default -> {
                // No actor rule for other targets.
            }
        }
    }
}
