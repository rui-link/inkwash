package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.domain.credential.Credential;

/**
 * MyBatis 全局装配契约：包扫描（type aliases / type handlers）与驼峰映射
 * 一律在 {@link MybatisConfig} 中以代码注册，不依赖 YAML 配置项。
 */
@SpringBootTest
@DisplayName("MyBatis 代码化装配")
class MybatisConfigTest {

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    @Test
    @DisplayName("下划线转驼峰已开启")
    void mapUnderscoreToCamelCase_shouldBeEnabled() {
        assertEquals(true, sqlSessionFactory.getConfiguration().isMapUnderscoreToCamelCase());
    }

    @Test
    @DisplayName("domain 别名与自定义 TypeHandler 已注册")
    void aliasesAndTypeHandlers_shouldBeRegistered() {
        var configuration = sqlSessionFactory.getConfiguration();

        assertEquals(SysUser.class, configuration.getTypeAliasRegistry().resolveAlias("SysUser"));
        assertNotNull(configuration.getTypeHandlerRegistry().getTypeHandler(Credential.class),
            "Credential 的 JSON TypeHandler 应已注册");
    }
}
