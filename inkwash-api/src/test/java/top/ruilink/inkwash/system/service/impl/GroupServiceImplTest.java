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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cache.annotation.CacheEvict;

import top.ruilink.inkwash.base.consts.CacheConsts;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.web.SortValidator;
import top.ruilink.inkwash.system.api.param.GroupParam;
import top.ruilink.inkwash.system.api.view.GroupView;
import top.ruilink.inkwash.system.domain.SysGroup;
import top.ruilink.inkwash.system.mapper.GroupMapper;
import top.ruilink.inkwash.system.mapper.RoleMapper;

/**
 * Locks the permission-cache eviction coupling for every group mutation that
 * moves users between permission scopes ({@code assignRoles}, {@code update},
 * {@code deleteGroup}). {@code deleteGroup} without eviction left removed
 * members with stale authorized roles for up to the cache TTL.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("deleteGroup 必须逐出用户权限缓存")
class GroupServiceImplTest {

    @Mock
    private GroupMapper groupMapper;

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private SortValidator sortValidator;

    @InjectMocks
    private GroupServiceImpl groupService;

    @Captor
    private ArgumentCaptor<SysGroup> captor;

    @Test
    @DisplayName("deleteGroup 与 assignRoles/update 一样携带 @CacheEvict(allEntries=true)")
    void deleteGroup_EvictsUserPermissionsCache() throws NoSuchMethodException {
        CacheEvict evict = findEvict("deleteGroup");

        assertNotNull(evict, "deleteGroup must be annotated with @CacheEvict");
        assertEquals(Set.of(CacheConsts.USER_PERMISSIONS_CACHE), namesOf(evict),
            "deleteGroup must evict the user permissions cache entries");
    }

    @Test
    @DisplayName("删除父组+两个子组时逐组清理 sys_group_role 与 sys_user_group 关联行（P1-1）")
    void deleteGroup_CascadesGroupRoleAndUserGroupRowsPerGroup() {
        SysGroup parent = group(5);
        SysGroup child1 = group(6);
        SysGroup child2 = group(7);
        when(groupMapper.selectById(5)).thenReturn(parent);
        when(groupMapper.selectChildren(5)).thenReturn(List.of(child1, child2));
        when(groupMapper.selectChildren(6)).thenReturn(List.of());
        when(groupMapper.selectChildren(7)).thenReturn(List.of());

        groupService.deleteGroup(5);

        for (int groupId : new int[] { 5, 6, 7 }) {
            verify(roleMapper).removeGroupRoles(groupId);
            verify(groupMapper).removeUserGroups(groupId);
            verify(groupMapper).delete(groupId);
        }
    }

    @Test
    @DisplayName("updateGroup 与 deleteGroup 一样清除用户权限缓存（P1-2）")
    void updateGroup_EvictsUserPermissionsCache() throws NoSuchMethodException {
        Method method = GroupServiceImpl.class.getMethod("updateGroup", Integer.class, GroupParam.class);
        CacheEvict evict = method.getAnnotation(CacheEvict.class);

        assertNotNull(evict, "updateGroup must be annotated with @CacheEvict");
        assertEquals(Set.of(CacheConsts.USER_PERMISSIONS_CACHE), namesOf(evict),
            "updateGroup must evict the user permissions cache entries");
    }

    @Test
    @DisplayName("组树递归装配 children（P2-2）：根 A→B→C 全链嵌套")
    void getGroupTree_NestsChildren() {
        SysGroup a = group(1);
        a.setParentId(0);
        SysGroup b = group(2);
        b.setParentId(1);
        SysGroup c = group(3);
        c.setParentId(2);
        when(groupMapper.selectAll()).thenReturn(List.of(a, b, c));
        when(roleMapper.selectByGroupIds(any())).thenReturn(List.of());

        List<GroupView> tree = groupService.getGroupTree();

        assertEquals(1, tree.size());
        GroupView av = tree.get(0);
        assertEquals(1, av.getId());
        assertEquals(1, av.getChildren().size());

        GroupView bv = av.getChildren().get(0);
        assertEquals(2, bv.getId());
        assertEquals(1, bv.getChildren().size());
        assertEquals(3, bv.getChildren().get(0).getId());
    }

    @Test
    @DisplayName("叶子组不设置 children（与 CategoryView 同风格：非空才 set）")
    void getGroupTree_LeafChildrenNotSet() {
        SysGroup only = group(1);
        only.setParentId(0);
        when(groupMapper.selectAll()).thenReturn(List.of(only));
        when(roleMapper.selectByGroupIds(any())).thenReturn(List.of());

        List<GroupView> tree = groupService.getGroupTree();

        assertEquals(1, tree.size());
        Assertions.assertNull(tree.get(0).getChildren(), "叶子组不应设置空 children");
    }

    @Test
    @DisplayName("换父级重算 level（P2-4）：C 挂到 A 下 level=2；A 挂到子孙 C 下报 error.group.cycle")
    void updateGroup_reParent_recomputes_level_and_rejects_descendant() {
        // 现状树：A(1,level1) → B(2,level2) → C(3,level3)
        SysGroup a = group(1);
        a.setParentId(0);
        a.setLevel(1);
        SysGroup b = group(2);
        b.setParentId(1);
        b.setLevel(2);
        SysGroup c = group(3);
        c.setParentId(2);
        c.setLevel(3);

        // ① 把 C(3) 从 B 下挪到根 A(1) 下 → level 重算为 2
        when(groupMapper.selectById(3)).thenReturn(c);
        when(groupMapper.selectById(1)).thenReturn(a);
        when(groupMapper.selectById(2)).thenReturn(b);
        GroupParam reparent = new GroupParam();
        reparent.setId(3);
        reparent.setName("C");
        reparent.setParentId(1);

        groupService.updateGroup(3, reparent);

        verify(groupMapper).update(captor.capture());
        assertEquals(2, captor.getValue().getLevel(), "换父级后 level 必须按新位置重算");

        // ② 把 A(1) 挂到自己后代 C(3) 下 → 环，必须拒绝且不落库
        GroupParam cycle = new GroupParam();
        cycle.setId(1);
        cycle.setName("A");
        cycle.setParentId(3);

        var cycleEx = assertThrows(BusinessException.class,
            () -> groupService.updateGroup(1, cycle));

        assertEquals("error.group.cycle", cycleEx.getMessageKey());
    }

    @Test
    @DisplayName("createGroup 父组不存在必须显式报错（现在静默回退 level=1）")
    void createGroup_missing_parent_errors() {
        when(groupMapper.selectById(999)).thenReturn(null);
        GroupParam param = new GroupParam();
        param.setName("孤儿组");
        param.setParentId(999);

        var ex = assertThrows(BusinessException.class,
            () -> groupService.createGroup(param));

        assertEquals("error.group.parent_missing", ex.getMessageKey());
        verify(groupMapper, never()).create(any());
    }

    private static SysGroup group(int id) {
        SysGroup group = new SysGroup();
        group.setId(id);
        return group;
    }

    private static CacheEvict findEvict(String methodName) throws NoSuchMethodException {
        Method method = GroupServiceImpl.class.getMethod(methodName, Integer.class);
        return method.getAnnotation(CacheEvict.class);
    }

    private static Set<String> namesOf(CacheEvict evict) {
        return Stream.concat(Stream.of(evict.value()), Stream.of(evict.cacheNames())).collect(Collectors.toSet());
    }
}
