package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProdStartupGuardTest {

    private static final String TLS_URL = "jdbc:mysql://db:3306/inkwash?useSSL=true&sslMode=VERIFY_CA";

    @Test
    @DisplayName("启用 TLS 的 URL 允许启动")
    void acceptsTlsMysqlUrl() {
        assertDoesNotThrow(() -> new ProdStartupGuard(TLS_URL).check());
    }

    @Test
    @DisplayName("useSSL=false 或空 URL 拒绝启动")
    void rejectsPlaintextMysqlUrl() {
        assertThrows(IllegalStateException.class,
            () -> new ProdStartupGuard("jdbc:mysql://db:3306/inkwash?useSSL=false").check());
        assertThrows(IllegalStateException.class, () -> new ProdStartupGuard(null).check());
    }
}
