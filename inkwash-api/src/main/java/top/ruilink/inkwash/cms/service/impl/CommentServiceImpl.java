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
package top.ruilink.inkwash.cms.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageImpl;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.domain.PageResult;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.util.PageUtil;
import top.ruilink.inkwash.cms.api.param.CommentParam;
import top.ruilink.inkwash.cms.api.query.CommentQuery;
import top.ruilink.inkwash.cms.api.view.CommentView;
import top.ruilink.inkwash.cms.domain.Article;
import top.ruilink.inkwash.cms.domain.Comment;
import top.ruilink.inkwash.cms.domain.CommentInteraction;
import top.ruilink.inkwash.cms.mapper.ArticleMapper;
import top.ruilink.inkwash.cms.mapper.CommentInteractionMapper;
import top.ruilink.inkwash.cms.mapper.CommentMapper;
import top.ruilink.inkwash.cms.service.CommentService;
import top.ruilink.inkwash.cms.service.SensitiveService;
import top.ruilink.inkwash.cms.service.converter.ArticleConverter;
import top.ruilink.inkwash.security.util.SecurityUtil;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.mapper.UserMapper;

/**
 * Comment management service implementation.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
public class CommentServiceImpl implements CommentService {
    private static final int MAX_COMMENT_DEPTH = 5;

    private final ArticleMapper articleMapper;
    private final CommentMapper commentMapper;
    private final CommentInteractionMapper commentInteractionMapper;
    private final UserMapper userMapper;
    private final SensitiveService sensitiveService;

    public CommentServiceImpl(ArticleMapper articleMapper, CommentMapper commentMapper,
        CommentInteractionMapper commentInteractionMapper, UserMapper userMapper, SensitiveService sensitiveService) {
        this.articleMapper = articleMapper;
        this.commentMapper = commentMapper;
        this.commentInteractionMapper = commentInteractionMapper;
        this.userMapper = userMapper;
        this.sensitiveService = sensitiveService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommentView addComment(Long articleId, CommentParam param) {

        Article article = articleMapper.selectById(articleId);
        if (article == null) {
            throw new BusinessException("error.article.not_found");
        }
        if (!article.canReply()) {
            throw new BusinessException("error.article.comment_not_allowed");
        }

        // Comments are public user content
        sensitiveService.assertNoSensitiveWords(null, param.getContent());

        Long currentUserId = SecurityUtil.getCurrentUserId();

        validateParent(articleId, param.getParentId());

        Comment comment = ArticleConverter.toCommentEntity(param, articleId, currentUserId);
        commentMapper.insert(comment);

        articleMapper.incrementCommentCount(articleId);

        log.info("添加评论, articleId={}, commentId={}, commenterId={}", articleId, comment.getId(), currentUserId);

        CommentView view = ArticleConverter.toCommentView(comment);
        fillCommenter(view);
        return view;
    }

    /**
     * A reply may only point at a visible comment of the same article.
     */
    private void validateParent(Long articleId, Long parentId) {
        if (parentId == null) {
            return;
        }
        Long cursor = parentId;
        int depth = 1;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (!visited.add(cursor)) {
                throw new BusinessException("error.comment.parent_invalid");
            }
            Comment parent = commentMapper.selectVisibleById(cursor);
            if (parent == null || !Objects.equals(articleId, parent.getArticleId())) {
                throw new BusinessException("error.comment.parent_invalid");
            }
            depth++;
            if (depth > MAX_COMMENT_DEPTH) {
                throw new BusinessException("error.comment.depth_exceeded");
            }
            cursor = parent.getParentId();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<CommentView> getPublicComments(Long articleId, int page, int size) {
        Article article = articleMapper.selectById(articleId);
        if (article == null) {
            throw new BusinessException("error.article.not_found");
        }
        if (!article.canView()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "error.comment.not_viewable");
        }

        page = PageUtil.clampPage(page, PageUtil.MAX_PAGE);
        size = PageUtil.clampSize(size, 50);

        long totalRoots = commentMapper.countVisibleRoots(articleId);
        List<CommentView> rootViews = buildRootPage(articleId, page, size, totalRoots);
        fillCommenters(rootViews);
        PageResult<CommentView> result = new PageResult<>();
        result.setList(rootViews);
        result.setTotal(totalRoots);
        result.setPageNum(page);
        result.setPageSize(size);
        result.setTotalPages(size == 0 ? 0 : (int) ((totalRoots + size - 1) / size));
        result.setHasNext((long) page * size < totalRoots);
        result.setHasPrevious(page > 1);
        return result;
    }

    /**
     * Loads the page's root comments and assembles their reply subtrees.
     */
    private List<CommentView> buildRootPage(Long articleId, int page, int size, long totalRoots) {
        if (totalRoots <= 0) {
            return List.of();
        }
        int offset = (int) PageUtil.offset(page, size);
        List<Comment> roots = commentMapper.selectVisibleRootPage(articleId, offset, size);
        if (roots.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Comment>> byParentId = new HashMap<>();
        Set<Long> visited = new HashSet<>();
        Set<Long> frontier = new HashSet<>();
        for (Comment root : roots) {
            frontier.add(root.getId());
        }
        while (!frontier.isEmpty()) {
            Set<Long> expanded = new HashSet<>(frontier);
            visited.addAll(frontier);
            frontier.clear();
            List<Comment> children = commentMapper.selectVisibleByRootIds(articleId, List.copyOf(expanded));
            for (Comment child : children) {
                if (child.getParentId() == null) {
                    continue;
                }
                byParentId.computeIfAbsent(child.getParentId(), _ -> new ArrayList<>()).add(child);
                // replies of replies go into the next-level frontier
                if (visited.add(child.getId())) {
                    frontier.add(child.getId());
                }
            }
        }
        return roots.stream().map(root -> ArticleConverter.toCommentView(root, buildSubtree(root.getId(), byParentId)))
            .collect(Collectors.toList());
    }

    private List<CommentView> buildSubtree(Long parentId, Map<Long, List<Comment>> byParentId) {
        return buildSubtree(parentId, byParentId, 2);
    }

    private List<CommentView> buildSubtree(Long parentId, Map<Long, List<Comment>> byParentId, int depth) {
        if (depth > MAX_COMMENT_DEPTH) {
            return List.of();
        }
        return byParentId.getOrDefault(parentId, List.of()).stream()
            .map(c -> ArticleConverter.toCommentView(c, buildSubtree(c.getId(), byParentId, depth + 1)))
            .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<CommentView> listComments(CommentQuery query) {
        int page = query.getPage() == null ? 1 : query.getPage();
        int size = query.getSize() == null ? 10 : query.getSize();
        int offset = (int) PageUtil.offset(page, size);
        long total = commentMapper.count(query);
        List<Comment> comments = commentMapper.selectPage(query, offset, size);
        List<CommentView> views = comments.stream().map(ArticleConverter::toCommentView).toList();
        fillCommenters(views);
        fillArticleTitles(views);
        var pageable = PageUtil.of(page, size);
        var springPage = new PageImpl<>(views, pageable, total);
        return PageResult.of(springPage);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteComment(Long commentId) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null) {
            throw new BusinessException("error.comment.not_found");
        }
        // 只有评论作者本人或管理员可以删除，避免普通用户删除他人评论
        Long currentUserId = SecurityUtil.getCurrentUserId();
        boolean isAuthor = Objects.equals(comment.getCommenterId(), currentUserId);
        if (!isAuthor && !SecurityUtil.isAdmin()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "error.comment.not_deletable");
        }

        // 级联删除全部子孙（含隐藏/回收站回复），否则删根后子孙成孤儿
        List<Comment> all = commentMapper.selectAllByArticleIdAllStatuses(comment.getArticleId());
        List<Long> deleteIds = collectSubtreeIds(commentId, all);
        for (Long id : deleteIds) {
            commentInteractionMapper.deleteByComment(id);
        }
        commentMapper.deleteByIds(deleteIds);
        articleMapper.adjustCommentCount(comment.getArticleId(), -deleteIds.size());
        log.info("删除评论, commentId={}, cascaded={}, operatorId={}", commentId, deleteIds.size(), currentUserId);
    }

    /**
     * Collects the id of {@code target} together with every descendant id
     * (irrespective of status), expanding the parent-grouped map level by level.
     */
    private List<Long> collectSubtreeIds(Long target, List<Comment> allByArticle) {
        Map<Long, List<Comment>> byParentId = allByArticle.stream().filter(c -> c.getParentId() != null)
            .collect(Collectors.groupingBy(Comment::getParentId));
        List<Long> ids = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        ids.add(target);
        visited.add(target);
        List<Long> frontier = new ArrayList<>(List.of(target));
        while (!frontier.isEmpty()) {
            List<Long> next = new ArrayList<>();
            for (Long parentId : frontier) {
                for (Comment child : byParentId.getOrDefault(parentId, List.of())) {
                    if (visited.add(child.getId())) {
                        ids.add(child.getId());
                        next.add(child.getId());
                    }
                }
            }
            frontier = next;
        }
        return ids;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void agreeComment(Long commentId) {
        requireComment(commentId);
        Long actorId = SecurityUtil.getCurrentUserId();
        CommentInteraction interaction = commentInteractionMapper.selectByCommentAndUser(commentId, actorId);

        if (interaction == null) {
            interaction = new CommentInteraction();
            interaction.setCommentId(commentId);
            interaction.setActorId(actorId);
            interaction.setAgree(true);
            try {
                commentInteractionMapper.insert(interaction);
            } catch (DuplicateKeyException raced) {
                CommentInteraction existing = commentInteractionMapper.selectByCommentAndUser(commentId, actorId);
                if (existing == null) {
                    throw raced;
                }
                if (!Boolean.TRUE.equals(existing.getAgree())) {
                    existing.setAgree(true);
                    commentInteractionMapper.update(existing);
                    commentMapper.incrementAgreeCount(commentId);
                }
                return;
            }
            commentMapper.incrementAgreeCount(commentId);
        } else if (!Boolean.TRUE.equals(interaction.getAgree())) {
            interaction.setAgree(true);
            commentInteractionMapper.update(interaction);
            commentMapper.incrementAgreeCount(commentId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unagreeComment(Long commentId) {
        requireComment(commentId);
        Long actorId = SecurityUtil.getCurrentUserId();
        CommentInteraction interaction = commentInteractionMapper.selectByCommentAndUser(commentId, actorId);

        if (interaction != null && Boolean.TRUE.equals(interaction.getAgree())) {
            interaction.setAgree(false);
            commentInteractionMapper.update(interaction);
            commentMapper.decrementAgreeCount(commentId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isCommentAgreed(Long commentId) {
        if (!SecurityUtil.isAuthenticated()) {
            return false;
        }
        CommentInteraction interaction = commentInteractionMapper.selectByCommentAndUser(commentId,
            SecurityUtil.getCurrentUserId());
        return interaction != null && Boolean.TRUE.equals(interaction.getAgree());
    }

    private Comment requireComment(Long commentId) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null) {
            throw new BusinessException("error.comment.not_found");
        }
        return comment;
    }

    private void fillCommenter(CommentView view) {
        if (view == null || view.getCommenterId() == null) {
            return;
        }
        SysUser user = userMapper.selectById(view.getCommenterId());
        if (user != null) {
            view.setNickname(
                user.getNickname() != null && !user.getNickname().isBlank() ? user.getNickname() : user.getRealname());
        }
    }

    /**
     * Resolves every distinct commenter in one query.
     */
    private void fillCommenters(List<CommentView> views) {
        if (views == null) {
            return;
        }
        Set<Long> commenterIds = new HashSet<>();
        collectCommenterIds(views, commenterIds);
        if (commenterIds.isEmpty()) {
            return;
        }
        Map<Long, SysUser> users = userMapper.selectByIds(new ArrayList<>(commenterIds)).stream()
            .collect(Collectors.toMap(SysUser::getId, u -> u, (a, _) -> a));
        applyCommenters(views, users);
    }

    private void collectCommenterIds(List<CommentView> views, Set<Long> commenterIds) {
        for (CommentView view : views) {
            if (view.getCommenterId() != null) {
                commenterIds.add(view.getCommenterId());
            }
            if (view.getChildren() != null) {
                collectCommenterIds(view.getChildren(), commenterIds);
            }
        }
    }

    private void applyCommenters(List<CommentView> views, Map<Long, SysUser> users) {
        for (CommentView view : views) {
            if (view.getCommenterId() != null) {
                SysUser user = users.get(view.getCommenterId());
                if (user != null) {
                    view.setNickname(user.getNickname() != null && !user.getNickname().isBlank() ? user.getNickname()
                        : user.getRealname());
                }
            }
            if (view.getChildren() != null) {
                applyCommenters(view.getChildren(), users);
            }
        }
    }

    private void fillArticleTitles(List<CommentView> views) {
        List<Long> articleIds = views.stream().map(CommentView::getArticleId).filter(Objects::nonNull).distinct()
            .toList();
        if (articleIds.isEmpty()) {
            return;
        }
        Map<Long, String> titles = articleMapper.selectByIds(articleIds).stream()
            .collect(Collectors.toMap(Article::getId, Article::getTitle, (a, _) -> a));
        for (CommentView view : views) {
            view.setArticleTitle(titles.get(view.getArticleId()));
        }
    }
}
