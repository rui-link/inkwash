package top.ruilink.inkwash.cms.domain;

import lombok.Getter;
import lombok.Setter;

/**
 * A user's like on a comment.
 *
 * <p>
 * Mirrors {@link Interaction} but is scoped to comments: {@code cms_interaction}
 * is keyed {@code UNIQUE (article_id, actor_id)} and cannot also key comment
 * likes without a nullable, mutually exclusive {@code article_id} or a sentinel
 * value, so comment likes use their own table.
 *
 * <p>
 * Column {@code actor_id} keeps the name used by {@code cms_interaction} so the
 * two tables read alike; the Java property is {@code actorId} and bridged by
 * {@code @Result}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Getter
@Setter
public class CommentInteraction {

    private Long id;

    private Long commentId;

    private Long actorId;

    private Boolean agree = false;
}