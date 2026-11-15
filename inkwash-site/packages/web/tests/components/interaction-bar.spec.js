import { flushPromises, mount } from '@vue/test-utils';
import { ElMessage } from 'element-plus';
import { createPinia } from 'pinia';
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

const { shareArticleMock, getArticleInteractionsMock, authStoreMock } = vi.hoisted(() => ({
  shareArticleMock: vi.fn(),
  getArticleInteractionsMock: vi.fn(),
  authStoreMock: vi.fn(),
}));

vi.mock('@inkwash/share', () => ({
  agreeArticle: vi.fn(),
  unagreeArticle: vi.fn(),
  dislikeArticle: vi.fn(),
  undislikeArticle: vi.fn(),
  favoriteArticle: vi.fn(),
  unfavoriteArticle: vi.fn(),
  shareArticle: shareArticleMock,
  getArticleInteractions: getArticleInteractionsMock,
  getErrorMessage: (e, fallback = '') => fallback,
  useAuthStore: authStoreMock,
}));

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() }),
}));

vi.mock('@/components/AppIcon.vue', () => ({
  default: { name: 'AppIcon', template: '<span />' },
}));

import InteractionBar from '@/components/InteractionBar.vue';

beforeEach(() => {
  vi.clearAllMocks();
  authStoreMock.mockReturnValue({ isLoggedIn: true });
  getArticleInteractionsMock.mockResolvedValue({ agreed: false, aversed: false, favorited: false });
  Object.defineProperty(navigator, 'clipboard', {
    value: { writeText: vi.fn().mockResolvedValue(undefined) },
    configurable: true,
  });
  vi.spyOn(ElMessage, 'success').mockImplementation(() => undefined);
  vi.spyOn(ElMessage, 'warning').mockImplementation(() => undefined);
  vi.spyOn(ElMessage, 'error').mockImplementation(() => undefined);
});

afterEach(() => {
  vi.restoreAllMocks();
});

async function mountBar(shareCount = 3) {
  const i18n = createI18n({
    legacy: false,
    locale: 'zh-CN',
    fallbackLocale: 'zh-CN',
    messages: {
      'zh-CN': {
        interactionBar: {
          share: '分享',
          linkCopied: '链接已复制',
          copyFailed: '复制失败',
          operationFailed: '操作失败',
        },
        myInteractions: { favorited: '收藏' },
      },
    },
  });
  const wrapper = mount(InteractionBar, {
    props: { articleId: 9, tally: { agreeCount: 1, averseCount: 0, favoriteCount: 2, shareCount } },
    global: { plugins: [i18n, createPinia()] },
  });
  await flushPromises();
  return wrapper;
}

const shareBtn = (wrapper) => wrapper.find('button[aria-label="分享"]');
const shareCountText = (wrapper) => shareBtn(wrapper).find('span:last-child').text();

describe('web 分享计数不因剪贴板失败回滚 (site#9)', () => {
  it('分享成功 + 剪贴板失败: 计数保留并提示复制失败', async () => {
    shareArticleMock.mockResolvedValue({});
    navigator.clipboard.writeText.mockRejectedValue(new Error('clipboard blocked'));
    const wrapper = await mountBar(3);

    await shareBtn(wrapper).trigger('click');
    await flushPromises();

    expect(shareArticleMock).toHaveBeenCalledWith(9);
    expect(shareCountText(wrapper)).toBe('4');
    expect(ElMessage.warning).toHaveBeenCalledWith('复制失败');
    expect(ElMessage.error).not.toHaveBeenCalled();
  });

  it('分享成功 + 复制成功: 计数 +1 且提示链接已复制', async () => {
    shareArticleMock.mockResolvedValue({});
    const wrapper = await mountBar(3);

    await shareBtn(wrapper).trigger('click');
    await flushPromises();

    expect(shareCountText(wrapper)).toBe('4');
    expect(ElMessage.success).toHaveBeenCalledWith('链接已复制');
  });

  it('分享 API 失败: 计数回滚', async () => {
    shareArticleMock.mockRejectedValue(new Error('boom'));
    const wrapper = await mountBar(3);

    await shareBtn(wrapper).trigger('click');
    await flushPromises();

    expect(shareCountText(wrapper)).toBe('3');
    expect(ElMessage.error).toHaveBeenCalled();
  });
});
