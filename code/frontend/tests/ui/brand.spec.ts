import { test, expect, type Page } from '@playwright/test';
async function session(page: Page, role: string) {
  await page.addInitScript(() => sessionStorage.setItem('token', 'brand-test'));
  await page.route('**/api/v1/me', (r) =>
    r.fulfill({ json: { id: 1, username: 'demo', role, shopId: 1 } }),
  );
}
async function desktop(page: Page, name: string) {
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
  ).toBeTruthy();
  await page.screenshot({
    path: '../artifacts/screenshots/brand-' + name + '.png',
    fullPage: true,
    animations: 'disabled',
  });
}
test('turnover shortcuts, real single point, metric switch and empty range', async ({ page }) => {
  await session(page, 'MERCHANT');
  let populated = false;
  await page.route('**/api/v1/shops/1/stats/turnover?**', (r) => {
    const q = new URL(r.request().url()).searchParams;
    return r.fulfill({
      json: {
        startTime: q.get('startTime'),
        endTime: q.get('endTime'),
        granularity: 'DAY',
        totalAmount: populated ? 42 : 0,
        orderCount: populated ? 2 : 0,
        refundAmount: 0,
        refundCount: 0,
        breakdown: populated ? [{ period: q.get('endTime'), amount: 42, orderCount: 2 }] : [],
      },
    });
  });
  await page.goto('/merchant/statistics');
  await expect(page.getByText('这段时间还没有完成订单')).toBeVisible();
  populated = true;
  const req = page.waitForRequest((r) => r.url().includes('/stats/turnover?'));
  await page.getByRole('button', { name: '近7天', exact: true }).click();
  const q = new URL((await req).url()).searchParams;
  expect((Date.parse(q.get('endTime')!) - Date.parse(q.get('startTime')!)) / 86400000).toBe(6);
  await expect(page.locator('.chart-bar')).toHaveCount(1);
  await expect(page.locator('.chart-bar')).toHaveAttribute('aria-label', /42.00.*2 单/);
  await page.getByText('订单量', { exact: true }).click();
  await expect(page.locator('.chart-bar')).toHaveText('2');
  await desktop(page, 'statistics');
  await page.setViewportSize({ width: 1109, height: 871 });
  await desktop(page, 'statistics-1109');
});
test('settings preview follows input without writing and dishes recover from broken images', async ({
  page,
}) => {
  await session(page, 'MERCHANT');
  let writes = 0;
  await page.route('**/api/v1/shops/1', (r) => {
    if (r.request().method() !== 'GET') writes++;
    return r.fulfill({
      json: {
        id: 1,
        name: '原来的店铺',
        address: '仙林校区',
        phone: '123',
        status: 'OPEN',
        coverImageUrl: null,
      },
    });
  });
  await page.goto('/merchant/settings');
  await page.getByLabel('店铺名称', { exact: true }).fill('修改预览里的店名');
  await expect(page.locator('.preview-body h2')).toHaveText('修改预览里的店名');
  expect(writes).toBe(0);
  await desktop(page, 'settings');
  await page.setViewportSize({ width: 1109, height: 871 });
  await desktop(page, 'settings-1109');
  await page.route('**/api/v1/shops/1/dishes?**', (r) =>
    r.fulfill({
      json: {
        items: [
          {
            id: 1,
            name: '清蒸帝王蟹',
            category: '海鲜',
            price: 999,
            stock: 5,
            tastes: [],
            onSale: true,
            imageUrl: '/bad-dish.png',
          },
        ],
        total: 1,
      },
    }),
  );
  await page.route('**/bad-dish.png', (r) => r.fulfill({ status: 404, body: '' }));
  await page.goto('/merchant/dishes');
  await expect(page.locator('.dish-name-cell .plate')).toBeVisible();
  await page.getByRole('button', { name: '编辑', exact: true }).click();
  await expect(page.locator('.dish-edit-preview .plate')).toBeVisible();
  await desktop(page, 'dish-editor');
});
test('empty checkout offers a real return path', async ({ page }) => {
  await session(page, 'CUSTOMER');
  await page.route('**/api/v1/me/cart', (r) => r.fulfill({ json: [] }));
  await page.goto('/customer/checkout');
  await expect(page.getByRole('link', { name: '去选好吃的' })).toHaveAttribute(
    'href',
    '/customer/shops',
  );
  await expect(page.getByRole('button', { name: '确认下单', exact: true })).toHaveCount(0);
  await desktop(page, 'checkout-empty');
});
test('admin uses full summary and long audit content can be expanded', async ({ page }) => {
  await session(page, 'ADMIN');
  await page.route('**/api/v1/orders**', (r) => {
    if (new URL(r.request().url()).pathname.endsWith('/summary'))
      return r.fulfill({
        json: {
          total: 150,
          pendingPayment: 10,
          inProgress: 20,
          completed: 100,
          cancelled: 20,
          pendingDispatch: 3,
        },
      });
    return r.fulfill({ json: { items: [], total: 0 } });
  });
  await page.route('**/api/v1/stats/overview', (r) =>
    r.fulfill({
      json: { orderCount: 150, completedOrderCount: 100, turnoverAmount: 1000, refundAmount: 20 },
    }),
  );
  await page.goto('/admin/orders');
  await expect(page.locator('.order-distribution')).toContainText('全部 150 单');
  await expect(page.locator('.distribution-legend')).toContainText('已完成100');
  await page.route('**/api/v1/logs?**', (r) =>
    r.fulfill({
      json: {
        items: [
          {
            id: 1,
            operatorName: '商家',
            role: 'MERCHANT',
            operationType: 'UPDATE_DISH',
            targetId: 'D1',
            content: '完整日志内容'.repeat(30),
            createTime: '2026-11-22T02:00:00Z',
          },
        ],
        total: 1,
      },
    }),
  );
  await page.goto('/admin/logs');
  await page.locator('.log-content summary').click();
  await expect(page.locator('.log-content p')).toContainText('完整日志内容'.repeat(30));
  await desktop(page, 'logs-expanded');
});
