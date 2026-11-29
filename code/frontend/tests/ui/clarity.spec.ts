import { test, expect, type Page } from '@playwright/test';
const runtimeErrors = new WeakMap<Page, string[]>();
test.beforeEach(({ page }) => {
  runtimeErrors.set(page, []);
  page.on('pageerror', (e) => runtimeErrors.get(page)!.push(e.message));
});
test.afterEach(({ page }) => {
  expect(runtimeErrors.get(page)).toEqual([]);
});
const states = [
  'PENDING_PAYMENT',
  'PENDING_ACCEPT',
  'COOKING',
  'PENDING_DELIVERY',
  'DELIVERING',
  'COMPLETED',
  'CANCELLED',
];
function order(id: number, status: string) {
  return {
    id,
    orderNo: `O${id.toString(16).padStart(32, '0').toUpperCase()}`,
    shopId: 1,
    shopName: '南京大学神秘私房菜',
    status,
    itemsAmount: 18,
    deliveryFee: 3,
    amountDue: 21,
    address: {
      receiverName: '小林',
      receiverPhone: '13800000000',
      detail: '南京大学仙林校区学生宿舍',
      longitude: 118.1,
      latitude: 32.1,
    },
    createTime: '2026-11-22T10:00:00Z',
    payTime: status === 'PENDING_PAYMENT' ? null : '2026-11-22T10:01:00Z',
    finishTime: status === 'COMPLETED' ? '2026-11-22T10:30:00Z' : null,
    cancelTime: status === 'CANCELLED' ? '2026-11-22T10:10:00Z' : null,
    refundStatus: status === 'CANCELLED' ? 'SUCCESS' : 'NONE',
    refundAmount: status === 'CANCELLED' ? 21 : 0,
    refundTime: null,
    cancelSource: 'DELIVERY_FAILED',
    cancelActorRole: 'COURIER',
    cancelReason: '无法联系收货人',
    items: [{ dishName: '黄瓜炒鸡蛋', taste: '', quantity: 1, subtotal: 18, unitPrice: 18 }],
    deliveryTaskId: null,
  };
}
const records = Array.from({ length: 28 }, (_, i) =>
  order(
    i + 1,
    i < 21
      ? states[1 + (i % 4)]!
      : i < 23
        ? 'COMPLETED'
        : i === 23
          ? 'PENDING_PAYMENT'
          : 'CANCELLED',
  ),
);
const counts = {
  total: 28,
  pendingPayment: 1,
  inProgress: 21,
  completed: 2,
  cancelled: 4,
  pendingDispatch: 5,
};
async function mockSession(page: Page, role: string) {
  await page.addInitScript(() => sessionStorage.setItem('token', 'ui-preview'));
  await page.route('**/api/v1/me', (route) =>
    route.fulfill({
      json: {
        id: 1,
        username: `${role.toLowerCase()}_demo`,
        role,
        shopId: role === 'MERCHANT' ? 1 : null,
      },
    }),
  );
}
async function mockOrders(page: Page) {
  await page.route('**/api/v1/orders**', async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname.endsWith('/summary')) return route.fulfill({ json: counts });
    const no = url.pathname.split('/').at(-1);
    if (no !== 'orders') return route.fulfill({ json: records.find((o) => o.orderNo === no) });
    let items = records.filter(
      (o) => !url.searchParams.get('status') || o.status === url.searchParams.get('status'),
    );
    if (url.searchParams.has('statusGroup'))
      items = items.filter((o) =>
        ['PENDING_ACCEPT', 'COOKING', 'PENDING_DELIVERY', 'DELIVERING'].includes(o.status),
      );
    const offset = Number(url.searchParams.get('offset') ?? 0);
    return route.fulfill({
      json: { items: items.slice(offset, offset + 20), total: items.length, limit: 20, offset },
    });
  });
}
async function noOverflow(page: Page) {
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
  ).toBeTruthy();
}
async function screenshot(page: Page, name: string) {
  await noOverflow(page);
  await page.screenshot({
    path: `../artifacts/screenshots/clarity-${name}.png`,
    fullPage: !name.includes('progress'),
    animations: 'disabled',
  });
}

test('customer categories use server counts, reset pagination and show truthful progress', async ({
  page,
}) => {
  await mockSession(page, 'CUSTOMER');
  await mockOrders(page);
  await page.goto('/customer/orders');
  const tabs = page.getByRole('group', { name: '订单分类' });
  await expect(tabs.getByRole('button', { name: '全部 28', exact: true })).toBeVisible();
  await expect(page.locator('.customer-order-card')).toHaveCount(20);
  await expect(
    page.locator('.customer-order-card').first().locator('.customer-order-card-foot'),
  ).toContainText('订单号');
  await tabs.getByRole('button', { name: '进行中 21', exact: true }).click();
  await page.locator('.el-pagination .number').filter({ hasText: /^2$/ }).click();
  await expect(page.locator('.customer-order-card')).toHaveCount(1);
  await tabs.getByRole('button', { name: '已取消 4', exact: true }).click();
  await expect(page.locator('.customer-order-card')).toHaveCount(4);
  await expect(tabs.getByRole('button', { name: '全部 28', exact: true })).toBeVisible();
  await page.getByRole('button', { name: '详情', exact: true }).first().click();
  await expect(page.getByRole('region', { name: '取消信息' })).toBeVisible();
  await expect(page.getByRole('region', { name: '订单进度' })).toHaveCount(0);
  await page.getByRole('button', { name: '关闭', exact: true }).click();
  await screenshot(page, 'customer-orders');
  const reached = [1, 2, 3, 3, 4, 5];
  for (const [i, state] of states.slice(0, 6).entries()) {
    const o = records.find((o) => o.status === state)!;
    await page.goto(`/customer/orders?order=${o.orderNo}`);
    const progress = page.getByRole('region', { name: '订单进度' });
    await expect(progress.locator('li')).toHaveCount(5);
    await expect(progress.locator('li.reached')).toHaveCount(reached[i]!);
    await expect(progress.locator('li').nth(2).locator('time')).toHaveCount(0);
    await expect(progress.locator('li').nth(3).locator('time')).toHaveCount(0);
    const dialog = page.getByRole('dialog', { name: '订单详情' });
    const bounds = await dialog.boundingBox();
    expect(bounds!.y + bounds!.height).toBeLessThanOrEqual(900);
    if (state === 'DELIVERING') await screenshot(page, 'customer-progress');
  }
  await page.setViewportSize({ width: 1109, height: 871 });
  await page.goto('/customer/orders');
  await expect(tabs).toBeVisible();
  await screenshot(page, 'customer-orders-1109');
});

test('fast category changes keep the newest selection', async ({ page }) => {
  await mockSession(page, 'CUSTOMER');
  await mockOrders(page);
  let release!: () => void;
  const slowResponse = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route('**/api/v1/orders?**', async (route) => {
    const url = new URL(route.request().url());
    if (url.searchParams.get('status') !== 'PENDING_PAYMENT') return route.fallback();
    await slowResponse;
    await route.fulfill({
      json: {
        items: records.filter((o) => o.status === 'PENDING_PAYMENT'),
        total: 1,
        limit: 20,
        offset: 0,
      },
    });
  });
  await page.goto('/customer/orders');
  const tabs = page.getByRole('group', { name: '订单分类' });
  const slowRequest = page.waitForRequest((r) => r.url().includes('status=PENDING_PAYMENT'));
  await tabs.getByRole('button', { name: '待付款 1', exact: true }).click();
  await slowRequest;
  await tabs.getByRole('button', { name: '已取消 4', exact: true }).click();
  await expect(page.locator('.customer-order-card')).toHaveCount(4);
  const delivered = page.waitForResponse((r) => r.url().includes('status=PENDING_PAYMENT'));
  release();
  await (await delivered).finished();
  await expect(page.locator('.customer-order-card')).toHaveCount(4);
  await expect(tabs.getByRole('button', { name: '已取消 4', exact: true })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
});

test('courier route and merchant dispatch have distinct information and actions', async ({
  page,
}) => {
  await mockSession(page, 'COURIER');
  await page.route('**/api/v1/me/delivery-tasks?**', (route) => {
    const status = new URL(route.request().url()).searchParams.get('status')!;
    return route.fulfill({
      json: {
        items: [
          {
            id: 1,
            status,
            orderNo: records[0]!.orderNo,
            shopName: '南京大学神秘私房菜',
            shopAddress: '南京大学仙林校区第0食堂',
            shopPhone: '1234567',
            receiverName: '小林',
            receiverPhone: '13800000000',
            deliveryAddress: '仙林校区学生宿舍 1 栋',
            amountDue: 21,
          },
        ],
        total: 1,
      },
    });
  });
  await page.goto('/courier/tasks');
  await expect(page.locator('.task-assigned .route-connector')).toBeVisible();
  await expect(page.getByRole('button', { name: '确认取餐' })).toBeVisible();
  await screenshot(page, 'courier-pickup');
  await page.getByRole('button', { name: '配送中', exact: true }).click();
  await expect(page.locator('.task-delivering')).toBeVisible();
  await expect(page.getByRole('button', { name: '报告配送失败' })).toBeVisible();
  await expect(page.locator('a[href^="tel:"]')).toHaveCount(0);
  await expect(page.locator('.task-price')).toHaveCSS('color', 'rgb(35, 112, 95)');
  await screenshot(page, 'courier-delivery');
  await mockSession(page, 'MERCHANT');
  await mockOrders(page);
  await page.route('**/api/v1/orders/summary', (route) =>
    route.fulfill({ json: { ...counts, pendingDispatch: 27 } }),
  );
  await page.route('**/api/v1/orders?**', (route) =>
    route.fulfill({
      json: {
        items: [
          { ...order(100, 'PENDING_DELIVERY'), deliveryTaskId: 1 },
          order(101, 'PENDING_DELIVERY'),
        ],
        total: 42,
        limit: 20,
        offset: 0,
      },
    }),
  );
  await page.route('**/api/v1/couriers', (route) =>
    route.fulfill({ json: [{ id: 2, username: 'courier_demo' }] }),
  );
  await page.goto('/merchant/dispatch');
  await expect(page.locator('.dispatch-summary')).toContainText('27');
  await expect(page.getByText('已派单，等待取餐', { exact: true })).toBeVisible();
  await expect(
    page.locator('.dispatch-controls').last().getByRole('button', { name: '确认派单' }),
  ).toBeVisible();
  await expect(page.locator('.el-pagination')).toContainText('42');
  const nextPage = page.waitForRequest(
    (r) => r.url().includes('/orders?') && new URL(r.url()).searchParams.get('offset') === '20',
  );
  await page.locator('.el-pagination .number').filter({ hasText: /^2$/ }).click();
  await nextPage;
  await expect(page.locator('.dispatch-summary')).toContainText('27');
  await screenshot(page, 'merchant-dispatch');
  await page.setViewportSize({ width: 1109, height: 871 });
  await screenshot(page, 'merchant-dispatch-1109');
});

test('shop badges, hover, role heading and admin metric accents stay legible', async ({ page }) => {
  await mockSession(page, 'CUSTOMER');
  await page.route('**/api/v1/shops?**', (route) =>
    route.fulfill({
      json: {
        items: [
          {
            id: 1,
            name: '南京大学神秘私房菜',
            status: 'OPEN',
            address: '南京大学仙林校区第0食堂',
            coverImageUrl: '/dishes/crab-platter.png',
          },
          { id: 2, name: '午后小食堂', status: 'CLOSED', address: '仙林校区', coverImageUrl: null },
        ],
        total: 2,
      },
    }),
  );
  await page.goto('/customer/shops');
  await expect(page.locator('.shop-open-badge.is-open')).toHaveText('厨房开火中');
  await expect(page.locator('.shop-open-badge.is-closed')).toHaveText('休息中');
  await page.locator('.shop-card').first().hover();
  await expect
    .poll(() =>
      page
        .locator('.shop-card')
        .first()
        .evaluate((el) => getComputedStyle(el).transform),
    )
    .not.toBe('none');
  await screenshot(page, 'shops');
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await expect(page.locator('.shop-card').first()).toHaveCSS('transform', 'none');
  await mockSession(page, 'ADMIN');
  await mockOrders(page);
  await page.route('**/api/v1/stats/overview', (route) =>
    route.fulfill({
      json: { orderCount: 28, completedOrderCount: 2, turnoverAmount: 2088, refundAmount: 84 },
    }),
  );
  await page.goto('/admin/orders');
  await expect(page.locator('.overview-metrics > div')).toHaveCount(4);
  await expect(page.locator('.overview-metrics .metric-label svg')).toHaveCount(4);
  await expect(page.locator('.price-refund').first()).toHaveCSS('color', 'rgb(168, 70, 70)');
  await expect(page.locator('.el-table__body .status-dot').first()).toBeVisible();
  await expect(page.locator('.el-table__header th').last()).toContainText('操作');
  await screenshot(page, 'admin-orders');
  await page.setViewportSize({ width: 1109, height: 871 });
  await screenshot(page, 'admin-orders-1109');
});
