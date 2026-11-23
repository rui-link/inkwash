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
package top.ruilink.inkwash.system.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.PageImpl;
import top.ruilink.inkwash.base.util.PageUtil;
import top.ruilink.inkwash.base.web.SortValidator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.domain.PageResult;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.system.api.param.NoticeParam;
import top.ruilink.inkwash.system.api.query.NoticeQuery;
import top.ruilink.inkwash.system.api.view.NoticeView;
import top.ruilink.inkwash.system.domain.SysNotice;
import top.ruilink.inkwash.system.enums.NoticeStatus;
import top.ruilink.inkwash.system.mapper.NoticeMapper;
import top.ruilink.inkwash.system.service.NoticeService;
import top.ruilink.inkwash.system.service.converter.NoticeConverter;
import top.ruilink.inkwash.base.provider.CurrentUserProvider;

/**
 * Announcement and per-user message service implementation.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
public class NoticeServiceImpl implements NoticeService {

    private final NoticeMapper noticeMapper;
    private final SortValidator sortValidator;

    public NoticeServiceImpl(NoticeMapper noticeMapper, SortValidator sortValidator) {
        this.noticeMapper = noticeMapper;
        this.sortValidator = sortValidator;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(NoticeParam param) {
        SysNotice notice = NoticeConverter.toEntity(param);
        if (notice.getStatus() == null) {
            notice.setStatus("0");
        }
        return noticeMapper.create(notice);
    }

    @Override
    public SysNotice getById(Long id) {
        return noticeMapper.selectById(id);
    }

    @Override
    public PageResult<NoticeView> pageSearch(NoticeQuery query) {
        var sortSql = sortValidator.resolve(query.getSortField(), query.getSortOrder());
        var offset = PageUtil.offset(query.getPage(), query.getSize());
        var total = noticeMapper.countNotices(query);
        var list = noticeMapper.selectNoticeList(query, offset, query.getSize(), sortSql);
        var views = list.stream().map(NoticeConverter::toView).toList();
        var pageable = PageUtil.of(query.getPage(), query.getSize());
        var page = new PageImpl<>(views, pageable, total);
        return PageResult.of(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(NoticeParam param) {
        SysNotice notice = noticeMapper.selectById(param.getId());
        if (notice == null) {
            throw new BusinessException("error.notice.not_found");
        }
        NoticeConverter.updateEntity(notice, param);
        noticeMapper.update(notice);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteById(Long id) {
        // 清掉公告的已读回执，防孤儿行（P2-5，同 P1-1 手法）
        noticeMapper.deleteActionsByNoticeIds(List.of(id));
        noticeMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        noticeMapper.deleteActionsByNoticeIds(ids);
        noticeMapper.deleteByIds(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NoticeView> getActiveNotices() {
        // Not authenticated: broadcasts only
        Long userId = CurrentUserProvider.getCurrentUserIdOrNull();
        return assembleForUser(userId, noticeMapper.selectForUser(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<NoticeView> listForUser(Long userId) {
        return assembleForUser(userId, noticeMapper.selectForUser(userId));
    }

    /**
     * Assembles the user-facing views with a uniform read status.
     */
    private List<NoticeView> assembleForUser(Long userId, List<SysNotice> notices) {
        if (notices.isEmpty()) {
            return List.of();
        }
        List<Long> noticeIds = notices.stream().map(SysNotice::getId).toList();
        Set<Long> readIds = userId == null ? Set.of()
            : new HashSet<>(noticeMapper.selectReadNoticeIds(userId, noticeIds));
        return notices.stream().map(notice -> viewWithReadStatus(notice, readIds)).toList();
    }

    private static NoticeView viewWithReadStatus(SysNotice notice, Set<Long> readIds) {
        NoticeView view = NoticeConverter.toView(notice);
        boolean read = (notice.getRecipientId() != null && notice.getReadTime() != null)
            || readIds.contains(notice.getId());
        view.setReadStatus(read ? NoticeStatus.READ.getCode() : NoticeStatus.UNREAD.getCode());
        return view;
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return noticeMapper.unreadCount(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRead(List<Long> ids, Long userId) {
        if (ids != null && !ids.isEmpty()) {
            noticeMapper.markRead(ids, userId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        noticeMapper.markAllRead(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwn(List<Long> ids, Long userId) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        if (userId == null) {
            noticeMapper.deleteActionsByNoticeIds(ids);
            noticeMapper.deleteByIds(ids);
            return;
        }
        noticeMapper.deleteActionsByNoticeIdsForUser(ids, userId);
        noticeMapper.deleteOwn(ids, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clearOwn(Long userId) {
        noticeMapper.deleteActionsByUser(userId);
        noticeMapper.clearOwn(userId);
    }
}
