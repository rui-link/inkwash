import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createI18n } from 'vue-i18n';
import { createMemoryHistory, createRouter } from 'vue-router';

const {
  loginApiMock,
  getMeMock,
  getProfileMock,
  getPermissionsMock,
  getCaptchaMock,
  getQrCodeMock,
  checkQrCodeMock,
  createQrEventSourceMock,
  qrLoginMock,
} = vi.hoisted(() => ({
  loginApiMock: vi.fn(),
  getMeMock: vi.fn(),
  getProfileMock: vi.fn(),
  getPermissionsMock: vi.fn(),
  getCaptchaMock: vi.fn(),
  getQrCodeMock: vi.fn(),
  checkQrCodeMock: vi.fn(),
  createQrEventSourceMock: vi.fn(),
  qrLoginMock: vi.fn(),
}));

vi.mock('../../../share/src/api/auth.js', () => ({
  login: loginApiMock,
  logout: vi.fn(),
  getMe: getMeMock,
  getProfile: getProfileMock,
  getPermissions: getPermissionsMock,
  captcha: getCaptchaMock,
  sendSmsCode: vi.fn(),
  getQrCode: getQrCodeMock,
  checkQrCode: checkQrCodeMock,
  createQrEventSource: createQrEventSourceMock,
  qrLogin: qrLoginMock,
  getAccounts: vi.fn(),
  registerByPassword: vi.fn(),
  refreshToken: vi.fn(),
}));

vi.mock('../../../share/src/api/system.js', () => ({
  getSystemMeta: vi.fn().mockResolvedValue({}),
}));

// 只 mock API 模块；保留真实 login 模块，仅包一层 spy 以便断言策略对象
vi.mock('@inkwash/share', async (importOriginal) => {
  const actual = await importOriginal();
  return { ...actual, useQrLogin: vi.fn(actual.useQrLogin) };
});

vi.mock('@/components/SvgIcon/index.vue', () => ({
  default: { name: 'SvgIcon', template: '<span />' },
}));

import { checkQrStatus, createQrEventSource, getQrCode, useQrLogin } from '@inkwash/share';

import Login from '@/views/Login.vue';

beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
  loginApiMock.mockResolvedValue({});
  getMeMock.mockResolvedValue({ userId: 1, identity: 'user' });
  getProfileMock.mockResolvedValue({ roles: [] });
  getPermissionsMock.mockResolvedValue([]);
  getCaptchaMock.mockResolvedValue({ captchaImage: 'data:image/png;base64,xxx', captchaId: 'ck-1' });
  getQrCodeMock.mockResolvedValue({ captchaImage: 'data:image/png;base64,qr', captchaId: 'qr-1' });
  checkQrCodeMock.mockResolvedValue({ status: 'PENDING' });
  createQrEventSourceMock.mockReturnValue({ close: vi.fn() });
  qrLoginMock.mockResolvedValue({});
});

async function mountLogin({ loginImpl } = {}) {
  loginApiMock.mockImplementation(loginImpl ?? (() => Promise.reject(new Error('captcha wrong'))));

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

  const wrapper = mount(Login, { global: { plugins: [ElementPlus, router, i18n, createPinia()] } });
  await flushPromises();
  return wrapper;
}

async function submitPassword(wrapper) {
  await wrapper.find('input[placeholder="账号"]').setValue('user');
  await wrapper.find('input[type="password"]').setValue('pw-123');
  await wrapper.find('.captcha-row input').setValue('abcd');
  const loginBtn = wrapper.findAll('button').find((b) => b.text() === '登录');
  await loginBtn.trigger('click');
  await flushPromises();
}

describe('web 登录失败清空验证码 (site#6)', () => {
  it('登录失败后验证码输入框被清空并重新获取验证码', async () => {
    const wrapper = await mountLogin();
    expect(getCaptchaMock).toHaveBeenCalledTimes(1);

    await submitPassword(wrapper);

    expect(loginApiMock).toHaveBeenCalledTimes(1);
    // 新验证码已经换图, 旧输入必须清空防误按
    expect(getCaptchaMock).toHaveBeenCalledTimes(2);
    expect(wrapper.find('.captcha-row input').element.value).toBe('');
  });

  it('登录成功不清空输入(路由跳转)', async () => {
    const wrapper = await mountLogin({ loginImpl: () => Promise.resolve({}) });
    await submitPassword(wrapper);

    expect(getCaptchaMock).toHaveBeenCalledTimes(1);
    expect(wrapper.find('.captcha-row input').element.value).toBe('abcd');
  });
});

describe('web establishSession 调用序列', () => {
  it('密码登录仍是一次 login + bootstrap + 用户信息加载', async () => {
    const wrapper = await mountLogin({ loginImpl: () => Promise.resolve({}) });

    await submitPassword(wrapper);

    expect(loginApiMock).toHaveBeenCalledTimes(1);
    expect(getMeMock).toHaveBeenCalledTimes(1);
    expect(getProfileMock).toHaveBeenCalledTimes(1);
    expect(getPermissionsMock).toHaveBeenCalledTimes(1);
  });

  it('扫码确认仍是 qrLogin + 一次 bootstrap，不加载 profile', async () => {
    const wrapper = await mountLogin();
    await wrapper.find('.qr-container .submit-btn').trigger('click');
    await flushPromises();

    createQrEventSourceMock.mock.calls[0][1].onConfirmed({ status: 'CONFIRMED', ticket: 'ticket-1' });
    await flushPromises();

    expect(qrLoginMock).toHaveBeenCalledWith('ticket-1');
    expect(getMeMock).toHaveBeenCalledTimes(1);
    expect(getProfileMock).not.toHaveBeenCalled();
  });

  it('OAuth 回跳只 bootstrap，不加载 profile', async () => {
    const popup = { close: vi.fn() };
    vi.spyOn(window, 'open').mockReturnValue(popup);
    const wrapper = await mountLogin();

    await wrapper.findAll('.oauth-icon-btn')[0].trigger('click');
    window.dispatchEvent(
      new MessageEvent('message', { data: { status: 'ok' }, origin: window.location.origin, source: popup }),
    );
    await flushPromises();

    expect(getMeMock).toHaveBeenCalledTimes(1);
    expect(getProfileMock).not.toHaveBeenCalled();
  });
});

describe('web 扫码策略', () => {
  it('注入 web 策略：3 次上限、1000/2000/4000 退避、带 origin', async () => {
    await mountLogin();

    expect(useQrLogin).toHaveBeenCalledTimes(1);
    const options = useQrLogin.mock.calls[0][0];
    expect(options.origin).toBe(window.location.origin);
    expect(options.policy).toStrictEqual({
      maxAutoRefresh: 3,
      delaysMs: [1000, 2000, 4000],
      qrVisible: true,
      origin: window.location.origin,
    });
    expect(options.client.getQrCode).toBe(getQrCode);
    expect(options.client.checkQrCode).toBe(checkQrStatus);
  });

  it('移动端隐藏二维码 tab', async () => {
    const descriptor = Object.getOwnPropertyDescriptor(window.navigator, 'userAgent');
    Object.defineProperty(window.navigator, 'userAgent', { configurable: true, value: 'iPhone' });
    try {
      await mountLogin();

      const options = useQrLogin.mock.calls[0][0];
      expect(options.policy.qrVisible).toBe(false);
    } finally {
      if (descriptor) {
        Object.defineProperty(window.navigator, 'userAgent', descriptor);
      } else {
        delete window.navigator.userAgent;
      }
    }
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
    expect(getMeMock).not.toHaveBeenCalled();
  });

  it('同 origin 的弹窗消息正常完成 OAuth 登录', async () => {
    const popup = { close: vi.fn() };
    openWindowSpy(popup);
    const wrapper = await mountLogin();

    await wrapper.findAll('.oauth-icon-btn')[0].trigger('click');
    await dispatchMessage({ origin: window.location.origin, source: popup });
    expect(getMeMock).toHaveBeenCalledTimes(1);
  });

  it('非弹窗来源的 message 不触发 bootstrap', async () => {
    openWindowSpy({ close: vi.fn() });
    const wrapper = await mountLogin();

    await wrapper.findAll('.oauth-icon-btn')[0].trigger('click');
    await dispatchMessage({ origin: window.location.origin, source: { close: vi.fn() } });
    expect(getMeMock).not.toHaveBeenCalled();
  });
});

describe('web 扫码登录凭据不进入请求参数', () => {
  it('SSE 与轮询只传 qrCodeId，订阅令牌交给 HttpOnly Cookie', async () => {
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
