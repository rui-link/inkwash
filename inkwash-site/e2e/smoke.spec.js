import { expect, test } from '@playwright/test';

/**
 * 管理端冒烟：只覆盖不依赖后端 API 的渲染与路由守卫。
 * 后端未启动时登录页仍应可用，因为这里观察的是前端自身的行为。
 */
test.describe('管理端登录冒烟', () => {
  test('登录页渲染账号、密码与验证码表单', async ({ page }) => {
    await page.goto('/#/login');

    await expect(page.locator('.login-card')).toBeVisible();

    // 密码页签是默认页签，三个输入框依次为用户名、密码、验证码
    const passwordPane = page.locator('.login-tabs .el-tab-pane').first();
    await expect(passwordPane.locator('input')).toHaveCount(3);
    await expect(page.locator('.login-btn').first()).toBeVisible();
  });

  test('空表单提交显示三个必填校验且不跳转', async ({ page }) => {
    await page.goto('/#/login');

    await page.locator('.login-btn').first().click();

    await expect(page.locator('.el-form-item__error')).toHaveCount(3);
    await expect(page).toHaveURL(/#\/login/);
  });

  test('未登录访问根路径被路由守卫重定向到登录页', async ({ page }) => {
    await page.goto('/');

    await expect(page).toHaveURL(/#\/login/);
    await expect(page.locator('.login-card')).toBeVisible();
  });
});
