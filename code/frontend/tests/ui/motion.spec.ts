import { test, expect, type Page } from '@playwright/test';
const order = {
  id: 1,
  orderNo: 'O123',
  shopId: 1,
  shopName: '南京大学神秘私房菜',
  status: 'PENDING_ACCEPT',
  itemsAmount: 18,
  deliveryFee: 3,
  amountDue: 21,
  refundStatus: 'NONE',
  refundAmount: 0,
  address: { receiverName: '小林', receiverPhone: '123', detail: '仙林校区宿舍' },
  createTime: '2026-11-22T10:00:00Z',
  payTime: '2026-11-22T10:01:00Z',
  finishTime: null,
  items: [],
};
async function session(page: Page, role: string) {
  await page.addInitScript(() => {
    sessionStorage.setItem('token', 'motion-test');
    const events: string[] = [];
    Object.assign(window, { motionEvents: events });
    document.addEventListener('animationstart', (e) =>
      events.push((e as AnimationEvent).animationName),
    );
  });
  await page.route('**/api/v1/me', (r) => r.fulfill({ json: { id: 1, username: 'demo', role } }));
}
async function events(page: Page, name: string) {
  return page.evaluate(
    (name) =>
      (window as unknown as { motionEvents: string[] }).motionEvents.filter((n) => n === name)
        .length,
    name,
  );
}
async function settle(page: Page) {
  await expect
    .poll(() =>
      page.evaluate(() => document.getAnimations().filter((a) => a.playState === 'running').length),
    )
    .toBe(0);
}
async function orders(page: Page) {
  await page.route('**/api/v1/orders**', (r) => {
    const url = new URL(r.request().url());
    if (url.pathname.endsWith('summary'))
      return r.fulfill({
        json: {
          total: 1,
          pendingPayment: 0,
          inProgress: 1,
          completed: 0,
          cancelled: 0,
          pendingDispatch: 0,
        },
      });
    return r.fulfill({
      json: url.pathname.endsWith('/orders')
        ? { items: [order], total: 1, limit: 20, offset: 0 }
        : order,
    });
  });
}

test('status changes animate once; identical polls and progress refreshes stay still', async ({
  page,
}) => {
  await session(page, 'CUSTOMER');
  await orders(page);
  await page.goto('/customer/orders');
  await expect(page.locator('.customer-order-card-head .status')).toHaveText('待接单');
  expect(await events(page, 'status-feedback-in')).toBe(0);
  await page.getByRole('button', { name: '刷新', exact: true }).click();
  await settle(page);
  expect(await events(page, 'status-feedback-in')).toBe(0);
  order.status = 'DELIVERING';
  await page.getByRole('button', { name: '刷新', exact: true }).click();
  await expect(page.locator('.customer-order-card-head .status')).toHaveText('配送中');
  await expect.poll(() => events(page, 'status-feedback-in')).toBe(1);
  await expect.poll(() => events(page, 'status-cell-feedback')).toBe(1);
  await settle(page);
  await page.getByRole('button', { name: '详情', exact: true }).click();
  await expect(page.locator('.progress-runner')).toHaveCount(1);
  await expect.poll(() => events(page, 'delivery-progress')).toBe(1);
  await settle(page);
  await page.getByRole('button', { name: '关闭', exact: true }).click();
  await page.getByRole('button', { name: '刷新', exact: true }).click();
  await settle(page);
  expect(await events(page, 'status-feedback-in')).toBe(1);
  expect(await events(page, 'delivery-progress')).toBe(1);
});

test('only the first card batch enters; task polling never replays the route', async ({ page }) => {
  await session(page, 'COURIER');
  await page.route('**/api/v1/me/delivery-tasks?**', (r) =>
    r.fulfill({
      json: {
        items: [
          {
            id: 1,
            status: 'DELIVERING',
            orderNo: 'O123',
            shopName: '南京大学神秘私房菜',
            shopAddress: '第0食堂',
            receiverName: '小林',
            deliveryAddress: '宿舍',
            amountDue: 21,
          },
        ],
        total: 1,
      },
    }),
  );
  await page.goto('/courier/tasks');
  await expect.poll(() => events(page, 'semantic-list-in')).toBe(1);
  await expect.poll(() => events(page, 'delivery-route')).toBe(1);
  await settle(page);
  await page.getByRole('button', { name: '刷新', exact: true }).click();
  await settle(page);
  expect(await events(page, 'semantic-list-in')).toBe(1);
  expect(await events(page, 'delivery-route')).toBe(1);
  await page.route('**/api/v1/shops?**', (r) =>
    r.fulfill({
      json: {
        items: Array.from({ length: 5 }, (_, id) => ({
          id: id + 1,
          name: '食堂' + id,
          status: 'OPEN',
          address: '仙林',
          coverImageUrl: null,
        })),
        total: 5,
      },
    }),
  );
  await page.route('**/api/v1/me', (r) =>
    r.fulfill({ json: { id: 1, username: 'demo', role: 'CUSTOMER' } }),
  );
  await page.goto('/customer/shops');
  await expect.poll(() => events(page, 'semantic-list-in')).toBe(5);
  await settle(page);
  await page.getByRole('button', { name: '搜索', exact: true }).click();
  await settle(page);
  expect(await events(page, 'semantic-list-in')).toBe(5);
});

async function menu(page: Page) {
  const dish = {
    id: 1,
    shopId: 1,
    name: '黄瓜炒鸡蛋',
    category: '家常菜',
    price: 18,
    tastes: [],
    soldOut: false,
    imageUrl: '/dishes/crab-platter.png',
  };
  await page.route('**/api/v1/shops/1', (r) =>
    r.fulfill({
      json: {
        id: 1,
        name: '南京大学神秘私房菜',
        status: 'OPEN',
        address: '仙林',
        coverImageUrl: '/dishes/crab-platter.png',
      },
    }),
  );
  await page.route('**/api/v1/shops/1/dishes?**', (r) =>
    r.fulfill({ json: { items: [dish], total: 1 } }),
  );
  let quantity = 0,
    fail = false;
  await page.route('**/api/v1/me/cart', async (r) => {
    if (r.request().method() === 'PUT') {
      if (fail)
        return r.fulfill({ status: 422, json: { code: 'INSUFFICIENT_STOCK', detail: '库存不足' } });
      quantity = r.request().postDataJSON().items[0]?.quantity ?? 0;
    }
    return r.fulfill({
      json: quantity
        ? [
            {
              dishId: 1,
              shopId: 1,
              dishName: dish.name,
              taste: '',
              quantity,
              subtotal: quantity * 18,
            },
          ]
        : [],
    });
  });
  await page.goto('/customer/menu/1');
  await expect(page.getByRole('button', { name: '添加黄瓜炒鸡蛋', exact: true })).toBeEnabled();
  await settle(page);
  return () => {
    fail = true;
  };
}

test('cart feedback follows successful increases, not load, decrease or failed writes', async ({
  page,
}) => {
  await session(page, 'CUSTOMER');
  const fail = await menu(page);
  expect(await events(page, 'quantity-feedback')).toBe(0);
  await page.getByRole('button', { name: '添加黄瓜炒鸡蛋', exact: true }).click();
  await expect(page.locator('.cart-count')).toHaveText('1');
  await expect.poll(() => events(page, 'quantity-feedback')).toBe(1);
  await expect.poll(() => events(page, 'success-feedback')).toBe(1);
  await settle(page);
  await page.getByRole('button', { name: '增加黄瓜炒鸡蛋', exact: true }).click();
  await expect(page.locator('.cart-count')).toHaveText('2');
  await expect.poll(() => events(page, 'quantity-feedback')).toBe(3);
  await settle(page);
  await page.getByRole('button', { name: '减少黄瓜炒鸡蛋', exact: true }).click();
  await settle(page);
  expect(await events(page, 'quantity-feedback')).toBe(3);
  fail();
  await page.getByRole('button', { name: '增加黄瓜炒鸡蛋', exact: true }).click();
  await expect(page.getByText('库存不足', { exact: true })).toBeVisible();
  expect(await events(page, 'quantity-feedback')).toBe(3);
  await page.reload();
  await settle(page);
  expect(await events(page, 'quantity-feedback')).toBe(0);
});

test('reduced motion disables new and existing animations including login and loading', async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await session(page, 'CUSTOMER');
  await menu(page);
  await page.getByRole('button', { name: '添加黄瓜炒鸡蛋', exact: true }).click();
  await expect(page.locator('.cart-count')).toHaveText('1');
  expect(await events(page, 'quantity-feedback')).toBe(0);
  expect(await events(page, 'success-feedback')).toBe(0);
  await orders(page);
  order.status = 'DELIVERING';
  let release!: () => void;
  const pending = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route('**/api/v1/orders?**', async (r) => {
    await pending;
    await r.fallback();
  });
  await page.goto('/customer/orders?order=O123');
  await expect(page.locator('.el-loading-spinner .circular')).toBeVisible();
  await expect(page.locator('.el-loading-spinner .circular')).toHaveCSS('animation-name', 'none');
  release();
  await expect(page.locator('.customer-order-card-head .status')).toHaveText('配送中');
  await expect(page.locator('.progress-runner')).toBeHidden();
  expect(await events(page, 'delivery-progress')).toBe(0);
  await page.getByRole('button', { name: '关闭', exact: true }).click();
  await page.getByRole('button', { name: '退出登录', exact: true }).click();
  await expect(page.locator('.food-photo-main img')).toHaveCSS('animation-name', 'none');
  expect(await page.evaluate(() => document.getAnimations().length)).toBe(0);
});
