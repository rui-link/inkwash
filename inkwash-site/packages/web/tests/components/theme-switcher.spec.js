import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

vi.mock('@inkwash/share', () => ({
  THEMES: [
    { id: 'sky-blue', name: '天空蓝', nameEn: 'Sky Blue', primary: '#0ea5e9', secondary: '#38bdf8' },
    { id: 'ink-dark', name: '墨黑', nameEn: 'Ink Dark', primary: '#8b96ad', secondary: '#1d2024' },
  ],
  useAppStore: vi.fn(() => ({})),
}));

import ThemeSwitcher from '@/components/ThemeSwitcher.vue';

beforeEach(() => {
  localStorage.clear();
  document.documentElement.removeAttribute('data-theme');
});

describe('web 主题单源 useTheme (review vue#7)', () => {
  it('setTheme 同步写入 localStorage 与 data-theme, 读取一致', async () => {
    const { setTheme, theme } = await import('@/composables/useTheme.js');

    setTheme('ink-dark');

    expect(localStorage.getItem('inkwash-theme')).toBe('ink-dark');
    expect(document.documentElement.getAttribute('data-theme')).toBe('ink-dark');
    expect(theme.value).toBe('ink-dark');
  });

  it('initTheme 从持久化恢复 data-theme, 无记录用默认 sky-blue', async () => {
    localStorage.setItem('inkwash-theme', 'ink-dark');

    const { applyTheme, initTheme } = await import('@/composables/useTheme.js');
    applyTheme();
    expect(document.documentElement.getAttribute('data-theme')).toBe('ink-dark');

    localStorage.clear();
    initTheme();
    expect(document.documentElement.getAttribute('data-theme')).toBe('sky-blue');
  });

  it('ThemeSwitcher 切换主题后写读取一致(不再依赖 share app store)', async () => {
    const i18n = createI18n({
      legacy: false,
      locale: 'zh-CN',
      fallbackLocale: 'zh-CN',
      messages: { 'zh-CN': { layout: { switchTheme: '切换主题' } } },
    });
    const { setTheme, theme } = await import('@/composables/useTheme.js');
    const wrapper = mount(ThemeSwitcher, {
      global: { plugins: [ElementPlus, createPinia(), i18n] },
    });

    const dropdown = wrapper.findComponent({ name: 'ElDropdown' });
    dropdown.vm.$emit('command', { action: 'theme', theme: { id: 'ink-dark' } });
    await flushPromises();

    expect(document.documentElement.getAttribute('data-theme')).toBe('ink-dark');
    expect(localStorage.getItem('inkwash-theme')).toBe('ink-dark');
    expect(theme.value).toBe('ink-dark');
    expect(setTheme).toBeTypeOf('function');
  });
});
