import { describe, it, expect, vi, beforeEach } from 'vitest';

vi.mock('../../src/http/index.js', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() },
}));

import { reviewArticle, listAllArticles } from '../../src/api/article.js';
import http from '../../src/http/index.js';

describe('article API contracts', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('reviewArticle 审核载荷走 JSON body 而非 query (site#13)', () => {
    reviewArticle(9, { approved: false, opinion: '论据不足' });

    expect(http.post).toHaveBeenCalledWith('/cms/articles/9/review', {
      approved: false,
      opinion: '论据不足',
    });
  });

  it('reviewArticle 通过时 body 不携带 opinion（意见只在驳回分支生效）', () => {
    reviewArticle(9, { approved: true, opinion: '内容质量很好' });

    expect(http.post).toHaveBeenCalledWith('/cms/articles/9/review', {
      approved: true,
    });

    reviewArticle(9, { approved: true });
    expect(http.post).toHaveBeenLastCalledWith('/cms/articles/9/review', {
      approved: true,
    });
  });

  it('listAllArticles 分页参数仍走 query', () => {
    listAllArticles({ page: 2, size: 10 });

    expect(http.get).toHaveBeenCalledWith('/cms/articles/listAll', {
      params: { page: 2, size: 10 },
    });
  });
});
