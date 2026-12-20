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
package top.ruilink.inkwash.base.support.mask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Personal data never reaches a log line in full.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class MaskUtilTest {

    @Test
    @DisplayName("手机号保留前三后四")
    void maskPhone_KeepsHeadAndTail() {
        assertEquals("138****8001", MaskUtil.maskPhone("13800138001"));
    }

    @Test
    @DisplayName("过短的手机号整体打码，不能因为短就原样输出")
    void maskPhone_TooShort_MasksEverything() {
        assertEquals("***", MaskUtil.maskPhone("123"));
        assertEquals("****", MaskUtil.maskPhone("1234"));
        assertEquals("*****", MaskUtil.maskPhone("12345"));
    }

    @Test
    @DisplayName("手机号为 null 时返回 null，不产生字符串 \"null\"")
    void maskPhone_Null() {
        assertNull(MaskUtil.maskPhone(null));
    }

    @Test
    @DisplayName("邮箱只保留用户名首字符与域名")
    void maskEmail_KeepsFirstCharAndDomain() {
        assertEquals("a***@example.com", MaskUtil.maskEmail("alice@example.com"));
        assertEquals("a***@b.cn", MaskUtil.maskEmail("a@b.cn"));
    }

    @Test
    @DisplayName("非邮箱形状的值整体打码")
    void maskEmail_NotAnEmail() {
        assertEquals("***", MaskUtil.maskEmail("not-an-email"));
        assertNull(MaskUtil.maskEmail(null));
    }

    @Test
    @DisplayName("identity 按形状选择脱敏规则：邮箱、纯手机号、普通用户名")
    void maskIdentity_PicksRuleByShape() {
        assertEquals("a***@example.com", MaskUtil.maskIdentity("alice@example.com"));
        assertEquals("138****8001", MaskUtil.maskIdentity("13800138001"));
        assertEquals("al***", MaskUtil.maskIdentity("alice"));
        assertNull(MaskUtil.maskIdentity(null));
    }

    @Test
    @DisplayName("IPv4 只保留前两段，短/非法输入整体打码")
    void maskIp_KeepsFirstTwoOctets() {
        assertEquals("192.168.*.*", MaskUtil.maskIp("192.168.1.10"));
        assertEquals("10.0.*.*", MaskUtil.maskIp("10.0.0.1"));
        assertEquals("*", MaskUtil.maskIp("bad"));
        assertNull(MaskUtil.maskIp(null));
    }
}
