import { mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';

// share 组件按相对路径直接测源码（web 项目有 vue 插件；组件在本 app 的 Profile.vue 使用）
import AvatarUploader from '../../../share/src/components/AvatarUploader.vue';

vi.mock('cropperjs', () => ({
  default: class {
    destroy() {}
    getCroppedCanvas() {
      return { toBlob: () => {} };
    }
  },
}));

beforeEach(() => {
  vi.clearAllMocks();
});

function mountUploader(modelValue = '') {
  const i18n = createI18n({
    legacy: false,
    locale: 'zh-CN',
    fallbackLocale: 'zh-CN',
    messages: {
      'zh-CN': {
        avatarUpload: {
          changeAvatar: '更换头像',
          crop: '裁剪头像',
          cancel: '取消',
          confirm: '确认',
          typeNotAllowed: '不支持的类型',
          sizeExceeded: '超过大小限制',
        },
      },
    },
  });
  return mount(AvatarUploader, {
    props: { modelValue, name: '测试者' },
    global: {
      plugins: [ElementPlus, i18n],
      stubs: {
        UserAvatar: {
          name: 'UserAvatar',
          props: ['src', 'name'],
          template: '<span class="avatar-stub" :data-src="src" />',
        },
      },
    },
  });
}

describe('share AvatarUploader v-model 往返 (review vue#10)', () => {
  it('无裁剪预览时回退到 modelValue 作为预览源', () => {
    const wrapper = mountUploader('https://cdn.example/a.png');

    expect(wrapper.find('.avatar-stub').attributes('data-src')).toBe('https://cdn.example/a.png');
  });

  it('父侧 modelValue 变化实时反映到预览', async () => {
    const wrapper = mountUploader('https://cdn.example/a.png');

    await wrapper.setProps({ modelValue: 'https://cdn.example/b.png' });

    expect(wrapper.find('.avatar-stub').attributes('data-src')).toBe('https://cdn.example/b.png');
  });

  it('modelValue 是可选字符串, 默认空', () => {
    const wrapper = mountUploader();

    expect(wrapper.find('.avatar-stub').exists()).toBe(true);
    expect(wrapper.props('modelValue')).toBe('');
  });
});
