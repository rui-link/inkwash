package top.ruilink.inkwash.system.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import top.ruilink.inkwash.base.config.MybatisConfig;
import top.ruilink.inkwash.system.domain.SysRole;

/**
 * 验证权限查询链路上的角色/用户组状态过滤：禁用的角色或禁用的用户组不得再向用户授予任何权限/权限串/角色码。
 *
 * @author Dyllon
 * @since 0.5.1
 */
@MybatisTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:inkwash_permchain_it;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=MySQL",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import(MybatisConfig.class)
@Sql(scripts = "permission-chain-schema.sql")
class PermissionChainStatusSpec {

    @Autowired
    private PermissionMapper permissionMapper;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private MenuMapper menuMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * seed one permission, one role, one group and the full grant chain for user 1
     */
    private long seedChain(int roleStatus, int groupStatus) {
        jdbcTemplate.update(
            "INSERT INTO sys_permission (name, type, module, resource, action, status) VALUES ('查看文章', 3, 'cms', 'article', 'query', 1)");
        jdbcTemplate.update("INSERT INTO sys_role (name, code, status) VALUES ('r', 'ROLE_R', ?)", roleStatus);
        jdbcTemplate.update("INSERT INTO sys_group (name, parent_id, level, status) VALUES ('g', 0, 0, ?)",
            groupStatus);
        jdbcTemplate.update("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (1, 1)");
        jdbcTemplate.update("INSERT INTO sys_group_role (group_id, role_id) VALUES (1, 1)");
        jdbcTemplate.update("INSERT INTO sys_user_group (user_id, group_id) VALUES (1, 1)");
        return 1L;
    }

    @Test
    void disabledRole_user_gets_no_permission_or_authority() {
        seedChain(0, 1);

        List<SysRole> roles = roleMapper.selectByUserId(1L);
        List<String> codes = roleMapper.selectCodesByUserId(1L);
        List<String> authorities = menuMapper.selectUserAuthorities(1L);
        var perms = permissionMapper.selectByUserId(1L);

        assertTrue(codes.isEmpty(), () -> "codes: " + codes);
        assertTrue(authorities.isEmpty(), () -> "authorities: " + authorities);
        assertTrue(perms.isEmpty(), () -> "perms: " + perms.size());
        assertTrue(roles.isEmpty(), () -> "roles: " + roles.size());
    }

    @Test
    void disabledGroup_user_gets_no_permission_or_authority() {
        seedChain(1, 0);

        assertTrue(roleMapper.selectByUserId(1L).isEmpty());
        assertTrue(roleMapper.selectCodesByUserId(1L).isEmpty());
        assertTrue(menuMapper.selectUserAuthorities(1L).isEmpty());
        assertTrue(permissionMapper.selectByUserId(1L).isEmpty());
    }

    @Test
    void enabledChain_still_grants_everything() {
        seedChain(1, 1);

        List<String> codes = roleMapper.selectCodesByUserId(1L);
        List<String> authorities = menuMapper.selectUserAuthorities(1L);
        var perms = permissionMapper.selectByUserId(1L);
        List<SysRole> roles = roleMapper.selectByUserId(1L);

        assertEquals(1, codes.size());
        assertEquals(1, authorities.size());
        assertEquals("cms:article:query", authorities.get(0));
        assertEquals(1, perms.size());
        assertEquals(1, roles.size());
        assertEquals(1, permissionsSeedCount());
    }

    private int permissionsSeedCount() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_permission", Integer.class);
        return count == null ? 0 : count;
    }
}
