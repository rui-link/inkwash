package top.ruilink.inkwash.cms.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
 * CommentMapper integration test against real H2: pins countVisibleRoots to
 * real SQL.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@MybatisTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:inkwash_comment_it;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=MySQL",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=" })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import(MybatisConfig.class)
@Sql(scripts = "cms-comment-schema.sql")
class CommentMapperSpec {

    @Autowired
    private CommentMapper commentMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private void insert(long id, long articleId, Long parentId, int status) {
        jdbc.update("INSERT INTO cms_comment (id, article_id, commenter_id, parent_id, content, agree_count, status)"
            + " VALUES (?, ?, 9, ?, ?, 0, ?)", id, articleId, parentId, "c" + id, status);
    }

    @Test
    void countVisibleRoots_countsVisibleRootCommentsOnly() {
        insert(1L, 1L, null, CommentMapper.STATUS_VISIBLE);
        insert(2L, 1L, 1L, CommentMapper.STATUS_VISIBLE);
        insert(3L, 1L, null, 0);

        assertEquals(1L, commentMapper.countVisibleRoots(1L));
        assertEquals(0L, commentMapper.countVisibleRoots(2L));
    }
}
