import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

const { loginMock, getCaptchaMock, bootstrapMock } = vi.hoisted(() => ({
  loginMock: vi.fn(),
  getCaptchaMock: vi.fn(),
  bootstrapMock: vi.fn(),
}));

vi.mock('@inkwash/share', () => ({
  useAuthStore: () => ({ login: loginMock, bootstrap: bootstrapMock }),
  useSiteStore: () => ({ fetchSiteInfo: vi.fn() }),
  getCaptcha: getCaptchaMock,
  sendSmsCode: vi.fn(),
  getQrCode: vi.fn(),
  checkQrStatus: vi.fn(),
  createQrEventSource: vi.fn(),
  qrLogin: vi.fn(),
  getErrorMessage: (e, fallback = '') => fallback,
}));

vi.mock('@/components/SvgIcon/index.vue', () => ({
  default: { name: 'SvgIcon', template: '<span />' },
}));

import { checkQrStatus, createQrEventSource, getQrCode } from '@inkwash/share';

import Login from '@/views/Login.vue';

beforeEach(() => {
  vi.clearAllMocks();
  bootstrapMock.mockResolvedValue({});
  getCaptchaMock.mockResolvedValue({ captchaImage: 'data:image/png;base64,xxx', captchaId: 'ck-1' });
});

async function mountLogin({ loginImpl } = {}) {
  loginMock.mockImplementation(loginImpl ?? (() => Promise.reject(new Error('captcha wrong'))));

  const i18n = createI18n({
    legacy: false,
    locale: 'zh-CN',
    fallbackLocale: 'zh-CN',
    messages: {
      'zh-CN': {
        login: {
          tabPassword: '密码登录',
          tabSms: '短信登录',
          qrTab: '扫码登录',
          identity: '账号',
          password: '密码',
          captcha: '验证码',
          reload: '刷新',
          phone: '手机号',
          smsCode: '短信验证码',
          sendCode: '发送验证码',
          signIn: '登录',
          signInSuccess: '登录成功',
          loginFailed: '登录失败',
          orContinue: '或使用以下方式登录',
          oauthGithub: 'GitHub',
          oauthAlipay: '支付宝',
          qrStatus: '等待扫描',
          qrSuccess: '登录成功',
          qrFailed: '二维码失效',
          qrExpired: '二维码已过期',
          qrRefresh: '刷新二维码',
          notImplemented: '暂未支持',
        },
      },
    },
  });

  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: { template: '<div />' } },
      { path: '/', component: { template: '<div />' } },
    ],
  });
  await router.push('/login');
  await router.isReady();

  const wrapper = mount(Login, { global: { plugins: [ElementPlus, router, i18n] } });
  await flushPromises();
  return wrapper;
}

describe('web 登录失败清空验证码 (site#6)', () => {
  it('登录失败后验证码输入框被清空并重新获取验证码', async () => {
    const wrapper = await mountLogin();
    expect(getCaptchaMock).toHaveBeenCalledTimes(1);

    const captchaInput = wrapper.find('.captcha-row input');
    await wrapper.find('input[placeholder="账号"]').setValue('user');
    await wrapper.find('input[type="password"]').setValue('pw-123');
    await captchaInput.setValue('abcd');

    const loginBtn = wrapper.findAll('button').find((b) => b.text() === '登录');
    await loginBtn.trigger('click');
    await flushPromises();

    expect(loginMock).toHaveBeenCalledTimes(1);
    // 新验证码已经换图, 旧输入必须清空防误按
    expect(getCaptchaMock).toHaveBeenCalledTimes(2);
    expect(wrapper.find('.captcha-row input').element.value).toBe('');
  });

  it('登录成功不清空输入(路由跳转)', async () => {
    const wrapper = await mountLogin({ loginImpl: () => Promise.resolve({}) });
    const captchaInput = wrapper.find('.captcha-row input');
    await wrapper.find('input[placeholder="账号"]').setValue('user');
    await wrapper.find('input[type="password"]').setValue('pw-123');
    await captchaInput.setValue('abcd');

    const loginBtn = wrapper.findAll('button').find((b) => b.text() === '登录');
    await loginBtn.trigger('click');
    await flushPromises();

    expect(getCaptchaMock).toHaveBeenCalledTimes(1);
    expect(wrapper.find('.captcha-row input').element.value).toBe('abcd');
  });
});

describe('web OAuth postMessage origin 校验 (site#8)', () => {
  function openWindowSpy(popup) {
    return vi.spyOn(window, 'open').mockReturnValue(popup);
  }

  function dispatchMessage({ origin, source }) {
    window.dispatchEvent(new MessageEvent('message', { data: { status: 'ok' }, origin, source }));
    return flushPromises();
  }

  it('跨 origin 的弹窗消息不触发登录态 bootstrap', async () => {
    const popup = { close: vi.fn() };
    openWindowSpy(popup);
    const wrapper = await mountLogin();

    await wrapper.findAll('.oauth-icon-btn')[0].trigger('click');
    expect(wrapper).toBeTruthy();

    await dispatchMessage({ origin: 'https://evil.example', source: popup });
    expect(bootstrapMock).not.toHaveBeenCalled();
  });

  it('同 origin 的弹窗消息正常完成 OAuth 登录', async () => {
    const popup = { close: vi.fn() };
    openWindowSpy(popup);
    const wrapper = await mountLogin();

    await wrapper.findAll('.oauth-icon-btn')[0].trigger('click');
    await dispatchMessage({ origin: window.location.origin, source: popup });
    expect(bootstrapMock).toHaveBeenCalledTimes(1);
  });

  it('非弹窗来源的 message 不触发 bootstrap', async () => {
    openWindowSpy({ close: vi.fn() });
    const wrapper = await mountLogin();

    await wrapper.findAll('.oauth-icon-btn')[0].trigger('click');
    await dispatchMessage({ origin: window.location.origin, source: { close: vi.fn() } });
    expect(bootstrapMock).not.toHaveBeenCalled();
  });
});

describe('web 扫码登录凭据不进入请求参数', () => {
  it('SSE 与轮询只传 qrCodeId，订阅令牌交给 HttpOnly Cookie', async () => {
    getQrCode.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr', captchaId: 'qr-1' });
    checkQrStatus.mockResolvedValue({ status: 'PENDING' });
    const wrapper = await mountLogin();

    await wrapper.find('.qr-container .submit-btn').trigger('click');
    await flushPromises();

    expect(createQrEventSource).toHaveBeenCalledTimes(1);
    const [qrCodeId, handlers] = createQrEventSource.mock.calls[0];
    expect(qrCodeId).toBe('qr-1');
    expect(handlers).toEqual(
      expect.objectContaining({ onConfirmed: expect.any(Function), onExpired: expect.any(Function) }),
    );
    expect(handlers).not.toHaveProperty('sseToken');

    await wrapper.find('.qr-wrapper button').trigger('click');
    await flushPromises();

    expect(checkQrStatus).toHaveBeenCalledWith({ qrCodeId: 'qr-1' });
  });
});
