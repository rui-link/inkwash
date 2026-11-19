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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.system.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import top.ruilink.inkwash.base.config.MybatisConfig;

/**
 * Locks the per-user read receipts semantics of {@code sys_notice_action}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@MybatisTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:inkwash_noticeaction_it;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=MySQL",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import(MybatisConfig.class)
@Sql(scripts = "notice-action-schema.sql")
class NoticeActionMapperSpec {

    @Autowired
    private NoticeMapper noticeMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** seeds two broadcast notices and one personal notice for user 1 */
    private void seed() {
        jdbcTemplate.update("INSERT INTO sys_notice (title, type, status, content) VALUES ('公告1', 1, '0', '内容')");
        jdbcTemplate.update("INSERT INTO sys_notice (title, type, status, content) VALUES ('公告2', 1, '0', '内容')");
        jdbcTemplate.update(
            "INSERT INTO sys_notice (title, type, status, content, recipient_id) VALUES ('私信1', 1, '0', '内容', 1)");
    }

    private int actionRows(String userId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_notice_action WHERE user_id = " + userId,
            Integer.class);
        return count == null ? 0 : count;
    }

    @Test
    @DisplayName("广播行被某人已读只影响该用户：unreadCount 隔离且重复已读幂等")
    void broadcast_read_once_marks_only_that_user() {
        seed();
        assertEquals(3, noticeMapper.unreadCount(1L), "user1 初始未读：2 广播 + 1 私信");
        assertEquals(2, noticeMapper.unreadCount(2L), "user2 初始未读：2 广播");

        // user1 只读公告1（id=1）
        noticeMapper.markRead(List.of(1L), 1L);
        assertEquals(2, noticeMapper.unreadCount(1L), "user1 读掉公告1后未读应 -1");
        assertEquals(2, noticeMapper.unreadCount(2L), "user2 的未读不受 user1 影响");

        assertEquals(List.of(1L), noticeMapper.selectReadNoticeIds(1L, List.of(1L, 2L)));
        assertTrue(noticeMapper.selectReadNoticeIds(2L, List.of(1L, 2L)).isEmpty(), "user2 无已读记录");

        // 重复已读幂等：读表仍只有一行
        noticeMapper.markRead(List.of(1L), 1L);
        assertEquals(1, actionRows("1"), "重复 markRead 不得塞入第二行");
        assertEquals(2, noticeMapper.unreadCount(1L));

        // 全部已读
        noticeMapper.markAllRead(1L);
        assertEquals(0, noticeMapper.unreadCount(1L));
        assertEquals(3, actionRows("1"), "2 广播 + 1 私信 全部入读表");
        assertEquals(2, noticeMapper.unreadCount(2L), "markAllRead 只作用于当前用户");
    }

    @Test
    @DisplayName("旧管道里已读的个人行（read_time 有值）不计入 unreadCount")
    void legacy_personal_read_time_stays_read() {
        jdbcTemplate.update(
            "INSERT INTO sys_notice (title, type, status, content, recipient_id, read_time) VALUES ('旧已读', 1, '0', '内容', 1, NOW())");
        jdbcTemplate.update(
            "INSERT INTO sys_notice (title, type, status, content, recipient_id) VALUES ('未读私信', 1, '0', '内容', 1)");

        assertEquals(1, noticeMapper.unreadCount(1L), "read_time 已有值的个人行必须算已读");
    }

    @Test
    @DisplayName("级联 SQL：按公告 id 清读表行，防孤儿（P1-1 同理）")
    void admin_delete_clears_action_rows() {
        seed();
        noticeMapper.markAllRead(1L);

        noticeMapper.deleteActionsByNoticeIds(List.of(1L, 2L));

        assertEquals(1, actionRows("1"), "只剩私信1（id=3）的读表行");
    }

    @Test
    @DisplayName("级联 SQL：按用户清该用户的读表行（P1-1 同理）")
    void clear_own_clears_user_action_rows() {
        seed();
        noticeMapper.markAllRead(1L);
        noticeMapper.markAllRead(2L);

        noticeMapper.deleteActionsByUser(1L);

        assertEquals(0, actionRows("1"));
        assertEquals(2, actionRows("2"), "user2 的读表行不受影响（两条广播）");
    }

    @Test
    @DisplayName("scoped delete keeps other users' broadcast action rows")
    void deleteActionsByNoticeIdsForUser_scopedToUser() {
        seed();
        noticeMapper.markAllRead(1L);
        noticeMapper.markAllRead(2L);

        noticeMapper.deleteActionsByNoticeIdsForUser(List.of(1L, 2L), 1L);

        assertEquals(1, actionRows("1"));
        assertEquals(2, actionRows("2"));
        assertTrue(noticeMapper.selectReadNoticeIds(2L, List.of(1L, 2L)).containsAll(List.of(1L, 2L)));
    }
}
