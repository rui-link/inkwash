package top.ruilink.inkwash.cms.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import top.ruilink.inkwash.cms.api.view.DashboardView;
import top.ruilink.inkwash.cms.mapper.ArticleMapper;
import top.ruilink.inkwash.cms.mapper.CommentMapper;
import top.ruilink.inkwash.cms.mapper.InteractionMapper;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock
    private ArticleMapper articleMapper;
    @Mock
    private CommentMapper commentMapper;
    @Mock
    private InteractionMapper interactionMapper;
    @InjectMocks
    private DashboardServiceImpl dashboardService;

    @Test
    @DisplayName("commentsReceived 统计他人对自己文章的评论，而非自己评论过的文章数")
    void getUserDashboard_distinguishesSentAndReceivedComments() {
        when(articleMapper.countByAuthorId(7L)).thenReturn(2L);
        when(commentMapper.countByCommenter(7L)).thenReturn(3L);
        when(interactionMapper.countFavoritesByUser(7L)).thenReturn(1L);
        when(interactionMapper.countAgreesByUser(7L)).thenReturn(4L);
        when(interactionMapper.countAgreesReceived(7L)).thenReturn(5L);
        when(interactionMapper.countFavoritesReceived(7L)).thenReturn(6L);
        when(commentMapper.countReceivedByAuthor(7L)).thenReturn(9L);

        DashboardView.UserDashboard dashboard = dashboardService.getUserDashboard(7L);

        assertEquals(3L, dashboard.getMyComments());
        assertEquals(9L, dashboard.getCommentsReceived());
        verify(commentMapper).countReceivedByAuthor(7L);
        verifyNoMoreInteractions(commentMapper);
    }
}
