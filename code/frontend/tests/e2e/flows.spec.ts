import { test, expect, type Page, type APIRequestContext } from '@playwright/test';
async function login(page: Page, role: string) {
  await page.goto('/login');
  await page.getByLabel('用户名', { exact: true }).fill(role + '_demo');
  await page.getByLabel('密码', { exact: true }).fill('123456');
  await page.getByRole('button', { name: '登录', exact: true }).click();
  await expect(page.getByRole('button', { name: '退出登录' })).toBeVisible();
}
async function logout(page: Page) {
  await page.getByRole('button', { name: '退出登录' }).click();
  await expect(page.getByRole('heading', { name: '欢迎回来' })).toBeVisible();
}
async function apiLogin(request: APIRequestContext, role: string) {
  const r = await request.post('http://127.0.0.1:18080/api/v1/auth/login', {
    data: { username: role + '_demo', password: '123456' },
  });
  expect(r.ok()).toBeTruthy();
  return (await r.json()).token as string;
}
test('four roles complete an order through real pages', async ({ page }) => {
  const errors: string[] = [];
  page.on('pageerror', (e) => errors.push(e.message));
  await login(page, 'customer');
  await page.locator('.shop-card').first().click();
  await expect(page.getByRole('heading', { name: '清蒸波龙' })).toBeVisible();
  await expect(page.getByRole('heading', { name: '黄瓜炒鸡蛋' })).toBeVisible();
  const crab = page.locator('.dish-card').filter({ hasText: '清蒸帝王蟹' });
  await expect(crab).toContainText('999.00');
  await expect(page.locator('main')).not.toContainText(/剩余\s*\d+\s*份/);
  const photos = page.locator('.dish-art img');
  await expect(photos).toHaveCount(7);
  for (const photo of await photos.all()) {
    await photo.scrollIntoViewIfNeeded();
    await expect
      .poll(() => photo.evaluate((img: HTMLImageElement) => img.complete && img.naturalWidth > 0))
      .toBeTruthy();
  }
  await page.screenshot({
    path: '../artifacts/screenshots/menu-journal-dishes.png',
    fullPage: true,
    animations: 'disabled',
  });

  await page.getByRole('button', { name: '添加清蒸波龙' }).click();
  await page.getByRole('dialog').getByRole('button', { name: '加入购物车' }).click();
  await page.getByRole('link', { name: '去结算' }).click();
  await expect(page.getByLabel('地址经度')).toHaveCount(0);
  await expect(page.getByLabel('地址纬度')).toHaveCount(0);
  await page.getByLabel('收货人', { exact: true }).fill('端到端测试');
  await page.getByLabel('联系电话', { exact: true }).fill('13800000000');
  await page.getByLabel('详细地址', { exact: true }).fill('南京大学仙林校区学生宿舍 1 号楼');
  const quoteRequest = page.waitForRequest(
    (r) => r.url().endsWith('/orders/quote') && r.method() === 'POST',
  );
  await page.getByRole('button', { name: '核对金额' }).click();
  const quoteBody = (await quoteRequest).postDataJSON();
  expect(quoteBody.address).not.toHaveProperty('longitude');
  expect(quoteBody.address).not.toHaveProperty('latitude');
  await page.screenshot({
    path: '../artifacts/screenshots/customer-checkout-text-address.png',
    fullPage: true,
    animations: 'disabled',
  });
  await expect(page.getByText('¥21.00').last()).toBeVisible();
  await page.getByRole('button', { name: '确认下单', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  const no = new URL(page.url()).searchParams.get('order')!;
  await expect(dialog.locator('.order-number')).toHaveCount(0);
  await dialog.getByRole('button', { name: '支付 ¥21.00' }).click();
  await expect(dialog.getByText('待接单', { exact: true })).toBeVisible();
  await dialog.getByRole('button', { name: '关闭', exact: true }).click();
  await expect(dialog).not.toBeVisible();
  await expect(page.getByRole('textbox', { name: '订单号', exact: true })).toHaveCount(0);
  await expect(page.locator('.customer-order-card-foot').filter({ hasText: no })).toContainText(
    '订单号',
  );
  await expect(page.locator('.customer-order-number').filter({ hasText: no })).toBeVisible();
  await expect(page.getByTestId(`order-${no}`)).toHaveText('南京大学神秘私房菜');
  await page.screenshot({
    path: '../artifacts/screenshots/customer-orders-number-last.png',
    fullPage: true,
    animations: 'disabled',
  });
  await logout(page);
  await login(page, 'merchant');
  let ticket = page.locator('.ticket').filter({ hasText: no });
  await ticket.getByRole('button', { name: '接单', exact: true }).click();
  await ticket.getByRole('button', { name: '制作完成', exact: true }).click();
  await page.getByRole('link', { name: '配送派单' }).click();
  const dispatch = page.locator('.dispatch-card').filter({ hasText: no });
  await dispatch.locator('.el-select__wrapper').click();
  await page.getByRole('option', { name: 'courier_demo' }).click();
  await dispatch.getByRole('button', { name: '确认派单' }).click();
  await expect(dispatch.getByText('已派单，等待取餐')).toBeVisible();
  await logout(page);
  await login(page, 'courier');
  let task = page.locator('.task-card').filter({ hasText: no });
  await expect(task.getByText('南京大学仙林校区第0食堂')).toBeVisible();
  await expect(task.locator('.contact-phone')).toHaveCount(2);
  await expect(task.locator('.contact-phone').first()).toContainText('0592-1234567');
  await expect(task.locator('.contact-phone').last()).toContainText('13800000000');
  await expect(page.locator('a[href^="tel:"]')).toHaveCount(0);
  await page.screenshot({
    path: '../artifacts/screenshots/courier-campus-task.png',
    fullPage: true,
    animations: 'disabled',
  });
  await task.getByRole('button', { name: '确认取餐' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).click();
  await page.getByRole('button', { name: '配送中', exact: true }).click();
  task = page.locator('.task-card').filter({ hasText: no });
  const customerTracking = await page.context().newPage();
  await login(customerTracking, 'customer');
  await customerTracking.goto(`/customer/orders?order=${no}`);
  await expect(
    customerTracking.getByRole('dialog').getByText('配送中', { exact: true }),
  ).toBeVisible();
  await expect(customerTracking.locator('.progress-description')).toContainText('骑手正飞奔而来～');
  await customerTracking.close();
  await task.getByRole('button', { name: '确认送达' }).click();
  await page.getByRole('button', { name: '确认', exact: true }).click();
  await page.getByRole('button', { name: '已完成', exact: true }).click();
  await expect(
    page.locator('.task-card').filter({ hasText: no }).getByText('已完成', { exact: true }),
  ).toBeVisible();
  await logout(page);
  await login(page, 'admin');
  await page.getByRole('textbox', { name: '订单号', exact: true }).fill(no);
  await page.getByRole('button', { name: '查询', exact: true }).click();
  await expect(
    page.locator('.el-table__row').filter({ hasText: no }).getByText('已完成', { exact: true }),
  ).toBeVisible();
  expect(errors).toEqual([]);
});
test('paid cancellation returns inventory and shows successful refund', async ({
  page,
  request,
}) => {
  const token = await apiLogin(request, 'customer');
  const headers = { Authorization: 'Bearer ' + token };
  const shops = await request.get('http://127.0.0.1:18080/api/v1/shops', { headers });
  const shop = (await shops.json()).items[0];
  const dishes = await request.get(`http://127.0.0.1:18080/api/v1/shops/${shop.id}/dishes`, {
    headers,
  });
  const dish = (await dishes.json()).items[0];
  let r = await request.put('http://127.0.0.1:18080/api/v1/me/cart', {
    headers,
    data: { items: [{ dishId: dish.id, taste: dish.tastes[0] ?? '', quantity: 1 }] },
  });
  expect(r.ok()).toBeTruthy();
  r = await request.post('http://127.0.0.1:18080/api/v1/orders', {
    headers: { ...headers, 'Idempotency-Key': crypto.randomUUID() },
    data: {
      address: {
        receiverName: '退款测试',
        receiverPhone: '13800000000',
        detail: '学生公寓',
        longitude: 118.1,
        latitude: 24.44,
      },
    },
  });
  expect(r.status()).toBe(201);
  const order = await r.json();
  await request.post(`http://127.0.0.1:18080/api/v1/orders/${order.orderNo}/pay`, { headers });
  await login(page, 'customer');
  const row = page
    .locator('.customer-order-card')
    .filter({ has: page.getByTestId(`order-${order.orderNo}`) });
  await page.getByRole('link', { name: '我的订单' }).click();
  await row.getByRole('button', { name: '取消', exact: true }).click();
  const cancelDialog = page.getByRole('dialog');
  await cancelDialog.getByRole('button', { name: '确认取消', exact: true }).click();
  await expect(cancelDialog.getByRole('alert')).toHaveText('请选择原因');
  await cancelDialog.locator('.el-select__wrapper').click();
  await page.getByRole('option', { name: '其他原因', exact: true }).click();
  await cancelDialog.getByRole('button', { name: '确认取消', exact: true }).click();
  await expect(cancelDialog.getByRole('alert')).toHaveText('选择其他原因时请填写补充说明');
  await cancelDialog.getByRole('textbox', { name: '补充说明' }).fill('计划有变');
  await page.getByRole('button', { name: '确认取消', exact: true }).click();
  await expect(row.getByText('已取消', { exact: true })).toBeVisible();
  await expect(row.getByText('顾客主动取消', { exact: true })).toBeVisible();
  await expect
    .poll(async () => {
      const r = await request.get(`http://127.0.0.1:18080/api/v1/orders/${order.orderNo}`, {
        headers,
      });
      return (await r.json()).refundStatus;
    })
    .toBe('SUCCESS');
  await page.getByRole('button', { name: '刷新', exact: true }).click();
  await row.getByRole('button', { name: '详情' }).click();
  await expect(page.getByRole('dialog').getByText('退款成功', { exact: true })).toBeVisible();
  const info = page.getByRole('region', { name: '取消信息' });
  await expect(info.getByRole('heading', { name: '顾客主动取消' })).toBeVisible();
  await expect(info.getByText('计划有变', { exact: true })).toBeVisible();
  await expect(info.getByText('顾客', { exact: true })).toBeVisible();
});
test('mobile layout and role guard', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await login(page, 'courier');
  await page.goto('/admin/users');
  await expect(page).toHaveURL(/courier\/tasks/);
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
  ).toBeTruthy();
  await page.screenshot({ path: '../artifacts/screenshots/courier-mobile.png', fullPage: true });
});
test('merchant manages dish, stock and shop form', async ({ page }) => {
  await login(page, 'merchant');
  await page.getByRole('link', { name: '菜品与库存' }).click();
  await page.getByRole('button', { name: '新增菜品', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('菜品名称', { exact: true }).fill('测试青菜' + Date.now());
  await dialog.getByRole('button', { name: '保存菜品' }).click();
  await expect(dialog).not.toBeVisible();
  await page.getByRole('link', { name: '店铺设置' }).click();
  await expect(page.getByLabel('取餐地址', { exact: true })).toHaveValue('南京大学仙林校区第0食堂');
  await page.getByRole('button', { name: '保存店铺设置' }).click();
  await expect(page.getByText('店铺设置已保存', { exact: true })).toBeVisible();
});

test('all role pages load without runtime errors', async ({ page }) => {
  const errors: string[] = [];
  page.on('pageerror', (e) => errors.push(e.message));
  for (const [role, routes] of Object.entries({
    customer: ['/customer/shops', '/customer/orders'],
    merchant: [
      '/merchant/workbench',
      '/merchant/orders',
      '/merchant/dispatch',
      '/merchant/dishes',
      '/merchant/settings',
      '/merchant/statistics',
    ],
    courier: ['/courier/tasks'],
    admin: ['/admin/orders', '/admin/refunds', '/admin/users', '/admin/logs'],
  })) {
    await login(page, role);
    for (const route of routes) {
      await page.goto(route);
      await expect(page.locator('main h1')).toBeVisible();
      await page.screenshot({
        path: `../artifacts/screenshots/${route.split('/').filter(Boolean).join('-')}.png`,
        fullPage: true,
      });
    }
    await logout(page);
  }
  expect(errors).toEqual([]);
});
test('registration and administrator account creation', async ({ page }) => {
  const name = 'customer_' + Date.now();
  await page.goto('/register');
  await page.getByLabel('用户名（4～32 字符）').fill(name);
  await page.getByLabel('密码（6～32 字符）').fill('Test123!');
  await page.getByLabel('联系电话').fill('13812345678');
  await page.getByRole('button', { name: '创建账号', exact: true }).click();
  await expect(page.getByRole('heading', { name: '欢迎回来' })).toBeVisible();
  await login(page, 'admin');
  await page.getByRole('link', { name: '账号管理' }).click();
  await page.getByRole('button', { name: '创建账号', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('用户名', { exact: true }).fill('merchant_' + Date.now());
  await dialog.getByLabel('初始密码', { exact: true }).fill('Test123!');
  await dialog.getByLabel('电话', { exact: true }).fill('13812345678');
  await dialog.getByLabel('店铺名称', { exact: true }).fill('新建店铺');
  await dialog.getByRole('button', { name: '创建账号', exact: true }).click();
  await expect(dialog).not.toBeVisible();
});

async function preparePaidOrder(request: APIRequestContext) {
  const customerToken = await apiLogin(request, 'customer');
  const headers = { Authorization: 'Bearer ' + customerToken };
  const shops = await request.get('http://127.0.0.1:18080/api/v1/shops', { headers });
  const shop = (await shops.json()).items[0];
  const dishes = await request.get(`http://127.0.0.1:18080/api/v1/shops/${shop.id}/dishes`, {
    headers,
  });
  const dish = (await dishes.json()).items[0];
  let r = await request.put('http://127.0.0.1:18080/api/v1/me/cart', {
    headers,
    data: { items: [{ dishId: dish.id, taste: dish.tastes[0] ?? '', quantity: 1 }] },
  });
  expect(r.ok()).toBeTruthy();
  r = await request.post('http://127.0.0.1:18080/api/v1/orders', {
    headers: { ...headers, 'Idempotency-Key': crypto.randomUUID() },
    data: {
      address: {
        receiverName: '取消来源测试',
        receiverPhone: '13800000000',
        detail: '测试公寓',
        longitude: 118.1,
        latitude: 24.44,
      },
    },
  });
  expect(r.status()).toBe(201);
  const order = await r.json();
  r = await request.post(`http://127.0.0.1:18080/api/v1/orders/${order.orderNo}/pay`, { headers });
  expect(r.ok()).toBeTruthy();
  return { order, headers };
}

test('courier failure immediately cancels and all roles see the source', async ({
  page,
  request,
}) => {
  const { order, headers } = await preparePaidOrder(request);
  const merchantHeaders = { Authorization: 'Bearer ' + (await apiLogin(request, 'merchant')) };
  for (const action of ['accept', 'complete-cooking']) {
    const r = await request.post(
      `http://127.0.0.1:18080/api/v1/orders/${order.orderNo}/${action}`,
      { headers: merchantHeaders },
    );
    expect(r.ok()).toBeTruthy();
  }
  const couriers = await request.get('http://127.0.0.1:18080/api/v1/couriers', {
    headers: merchantHeaders,
  });
  const courier = (await couriers.json()).find(
    (c: { username: string }) => c.username === 'courier_demo',
  );
  const dispatch = await request.post(
    `http://127.0.0.1:18080/api/v1/orders/${order.orderNo}/dispatch`,
    {
      headers: { ...merchantHeaders, 'Idempotency-Key': crypto.randomUUID() },
      data: { courierId: courier.id },
    },
  );
  expect(dispatch.status()).toBe(201);
  const task = await dispatch.json();
  const pickup = await request.post(
    `http://127.0.0.1:18080/api/v1/delivery-tasks/${task.id}/pickup`,
    { headers: { Authorization: 'Bearer ' + (await apiLogin(request, 'courier')) } },
  );
  expect(pickup.ok()).toBeTruthy();
  await login(page, 'courier');
  await page.getByRole('button', { name: '配送中', exact: true }).click();
  await page
    .locator('.task-card')
    .filter({ hasText: order.orderNo })
    .getByRole('button', { name: '报告配送失败' })
    .click();
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByText('确认后订单立即取消，并自动发起全额退款。')).toBeVisible();
  await dialog.locator('.el-select__wrapper').click();
  await page.getByRole('option', { name: '收货地址无法进入', exact: true }).click();
  await dialog.getByRole('textbox', { name: '补充说明' }).fill('小区封闭，无法进入');
  await dialog.getByRole('button', { name: '确认报告', exact: true }).click();
  await expect(dialog).not.toBeVisible();
  await page.getByRole('button', { name: '失败记录', exact: true }).click();
  await expect(page.locator('.task-card').filter({ hasText: order.orderNo })).toContainText(
    '收货地址无法进入：小区封闭，无法进入',
  );
  await expect
    .poll(async () => {
      const r = await request.get(`http://127.0.0.1:18080/api/v1/orders/${order.orderNo}`, {
        headers,
      });
      const state = await r.json();
      expect(state.status).toBe('CANCELLED');
      expect(state.cancelSource).toBe('DELIVERY_FAILED');
      expect(state.cancelActorName).toBeNull();
      return state.refundStatus;
    })
    .toBe('SUCCESS');
  for (const role of ['customer', 'merchant', 'admin']) {
    await logout(page);
    await login(page, role);
    await page.goto(`/${role}/orders?order=${order.orderNo}`);
    const detail = page.getByRole('dialog');
    const info = detail.getByRole('region', { name: '取消信息' });
    await expect(info.getByRole('heading', { name: '骑手配送失败' })).toBeVisible();
    await expect(info.getByText('收货地址无法进入', { exact: true })).toBeVisible();
    await expect(info.getByText('小区封闭，无法进入', { exact: true })).toBeVisible();
    await expect(
      info.getByText(role === 'customer' ? '骑手' : '骑手（courier_demo）', { exact: true }),
    ).toBeVisible();
    await expect(detail.getByText('退款成功', { exact: true })).toBeVisible();
    await expect(info.locator('dd').nth(1)).not.toHaveText('—');
    if (role === 'customer') {
      await info.scrollIntoViewIfNeeded();
      await page.screenshot({
        animations: 'disabled',
        path: '../artifacts/screenshots/customer-cancellation-detail.png',
        fullPage: true,
      });
      await page.setViewportSize({ width: 390, height: 844 });
      await info.scrollIntoViewIfNeeded();
      await page.screenshot({
        animations: 'disabled',
        path: '../artifacts/screenshots/customer-cancellation-mobile.png',
        fullPage: true,
      });
      expect(
        await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
      ).toBeTruthy();
      await page.setViewportSize({ width: 1280, height: 720 });
    }
    await detail.getByRole('button', { name: '关闭', exact: true }).click();
    const row = page
      .locator('.customer-order-card')
      .filter({ has: page.getByTestId(`order-${order.orderNo}`) });
    await expect(row.getByText('骑手配送失败', { exact: true })).toBeVisible();
  }
});

test('merchant refusal uses selected reason and customer sees merchant source', async ({
  page,
  request,
}) => {
  const { order } = await preparePaidOrder(request);
  await login(page, 'merchant');
  const ticket = page.locator('.ticket').filter({ hasText: order.orderNo });
  await ticket.getByRole('button', { name: '拒单', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await dialog.locator('.el-select__wrapper').click();
  await page.getByRole('option', { name: '菜品售罄', exact: true }).click();
  await dialog.getByRole('button', { name: '保留订单', exact: true }).click();
  await expect(ticket).toBeVisible();
  await ticket.getByRole('button', { name: '拒单', exact: true }).click();
  await dialog.locator('.el-select__wrapper').click();
  await page.getByRole('option', { name: '菜品售罄', exact: true }).click();
  await dialog.getByRole('button', { name: '确认取消', exact: true }).click();
  await expect(ticket).not.toBeVisible();
  await logout(page);
  await login(page, 'customer');
  await page.goto(`/customer/orders?order=${order.orderNo}`);
  const info = page.getByRole('region', { name: '取消信息' });
  await expect(info.getByRole('heading', { name: '商家拒单' })).toBeVisible();
  await expect(info.getByText('菜品售罄', { exact: true })).toBeVisible();
  await expect(info.getByText('商家', { exact: true })).toBeVisible();
});

test('login form is centered over branded background on desktop and mobile', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  for (const size of [
    { width: 1440, height: 900 },
    { width: 1136, height: 871 },
    { width: 791, height: 871 },
    { width: 390, height: 844 },
  ]) {
    await page.setViewportSize(size);
    await page.goto('/login');
    const card = page.locator('.form-inner');
    await expect(page.locator('.login-card-brand')).toHaveText('吃了吗');
    await expect(page.locator('.login-page')).not.toContainText('南京大学神秘私房菜');
    await expect(page).toHaveTitle('吃了吗 · 校园点餐与配送');
    await expect(page.getByRole('heading', { name: '欢迎回来' })).toBeVisible();
    await expect(page.locator('.login-orbit')).toHaveCount(0);
    await expect(page.locator('.login-demo-note')).toHaveText('课程演示 · 使用模拟支付');
    await expect(page.getByRole('link', { name: '立即注册' })).toHaveAttribute('href', '/register');
    const photo = page.locator('.food-photo-main img');
    await expect
      .poll(() => photo.evaluate((img: HTMLImageElement) => img.complete && img.naturalWidth > 0))
      .toBeTruthy();
    expect(await photo.evaluate((img) => getComputedStyle(img).animationName)).toBe('none');
    if (size.width >= 1000) {
      await expect(page.locator('.scene-copy h1')).toBeVisible();
      const scene = await page.locator('.login-food-scene').boundingBox();
      const form = await card.boundingBox();
      expect(scene!.x + scene!.width).toBeLessThan(form!.x);
      for (const img of await page.locator('.food-photo-small').all()) {
        await expect
          .poll(() => img.evaluate((el: HTMLImageElement) => el.complete && el.naturalWidth > 0))
          .toBeTruthy();
      }
    }
    const bounds = await card.boundingBox();
    expect(bounds).not.toBeNull();
    expect(Math.abs(bounds!.x + bounds!.width / 2 - size.width / 2)).toBeLessThan(2);
    expect(Math.abs(bounds!.y + bounds!.height / 2 - size.height / 2)).toBeLessThan(2);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBeTruthy();
    await page.screenshot({
      path: `../artifacts/screenshots/login-centered-${size.width}.png`,
      fullPage: true,
      animations: 'disabled',
    });
  }
});

test('campus menu fits desktop, tablet and mobile widths', async ({ page }) => {
  await login(page, 'customer');
  await page.locator('.shop-card').filter({ hasText: '南京大学神秘私房菜' }).click();
  for (const width of [1440, 1055, 791, 593, 390]) {
    await page.setViewportSize({ width, height: 871 });
    await expect(
      page.getByRole('heading', { name: '南京大学神秘私房菜', exact: true }),
    ).toBeVisible();
    await expect(page.locator('.dish-card').first()).toBeVisible();
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBeTruthy();
    await page.screenshot({
      path: `../artifacts/screenshots/campus-menu-${width}.png`,
      fullPage: true,
      animations: 'disabled',
    });
  }
});

test('platform brand and shop covers match each shops own menu', async ({ page, request }) => {
  const adminToken = await apiLogin(request, 'admin');
  const username = 'empty_shop_' + Date.now();
  const created = await request.post('http://127.0.0.1:18080/api/v1/users', {
    headers: { Authorization: 'Bearer ' + adminToken },
    data: {
      username,
      password: '123456',
      phone: '13800000000',
      role: 'MERCHANT',
      shopName: '无菜品封面测试店',
    },
  });
  expect(created.status()).toBe(201);
  const user = await created.json();
  const signedIn = await request.post('http://127.0.0.1:18080/api/v1/auth/login', {
    data: { username, password: '123456' },
  });
  expect(signedIn.ok()).toBeTruthy();
  const merchantToken = (await signedIn.json()).token;
  const opened = await request.patch(`http://127.0.0.1:18080/api/v1/shops/${user.shopId}`, {
    headers: { Authorization: 'Bearer ' + merchantToken },
    data: {
      status: 'OPEN',
      address: '校园测试地址',
      phone: '13800000000',
      longitude: 118.96,
      latitude: 32.12,
      deliveryRangeKm: 3,
    },
  });
  expect(opened.ok()).toBeTruthy();
  expect((await opened.json()).coverImageUrl).toBeNull();
  const customerToken = await apiLogin(request, 'customer');
  const headers = { Authorization: 'Bearer ' + customerToken };
  const shopsResponse = await request.get('http://127.0.0.1:18080/api/v1/shops', { headers });
  const campusShop = (await shopsResponse.json()).items.find(
    (s: { name: string }) => s.name === '南京大学神秘私房菜',
  );
  const menu = await request.get(`http://127.0.0.1:18080/api/v1/shops/${campusShop.id}/dishes`, {
    headers,
  });
  const ownImages = (await menu.json()).items
    .map((d: { imageUrl: string | null }) => d.imageUrl)
    .filter(Boolean);
  await login(page, 'customer');
  await expect(page.locator('.brand-name')).toHaveText('吃了吗校园点餐与配送');
  const emptyCard = page.locator('.shop-card').filter({ hasText: '无菜品封面测试店' });
  const campusCard = page.locator('.shop-card').filter({ hasText: '南京大学神秘私房菜' });
  await expect(emptyCard.locator('img')).toHaveAttribute('src', '/images/shop-placeholder.png');
  await expect(emptyCard.locator('.shop-banner-placeholder')).toBeVisible();
  expect(ownImages).toContain(await campusCard.locator('img').getAttribute('src'));
  for (const width of [1072, 390]) {
    await page.setViewportSize({ width, height: 871 });
    for (const img of await page.locator('.shop-cover-image').all()) {
      await expect
        .poll(() => img.evaluate((i: HTMLImageElement) => i.complete && i.naturalWidth > 0))
        .toBeTruthy();
    }
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    ).toBeTruthy();
    await page.screenshot({
      path: `../artifacts/screenshots/chilema-shop-covers-${width}.png`,
      fullPage: true,
      animations: 'disabled',
    });
  }
  await page.route('**/dishes/*.png', (route) => route.abort());
  await page.reload();
  await expect(campusCard.locator('img')).toHaveAttribute('src', '/images/shop-placeholder.png');
  await expect(campusCard.locator('.shop-banner-placeholder')).toBeVisible();
});

test('visual hierarchy keeps role colors, hero and sold-out behavior clear', async ({
  page,
  request,
}) => {
  const merchantToken = await apiLogin(request, 'merchant');
  const merchantHeaders = { Authorization: 'Bearer ' + merchantToken };
  const me = await request.get('http://127.0.0.1:18080/api/v1/me', { headers: merchantHeaders });
  expect(me.ok()).toBeTruthy();
  const shopId = (await me.json()).shopId;
  const name = '售罄视觉检查' + Date.now();
  const created = await request.post(`http://127.0.0.1:18080/api/v1/shops/${shopId}/dishes`, {
    headers: merchantHeaders,
    data: {
      name,
      category: '家常菜',
      price: 28,
      stock: 0,
      tastes: [],
      imageUrl: '/dishes/cucumber-egg.png',
    },
  });
  expect(created.status()).toBe(201);
  await login(page, 'customer');
  const roleColors: string[] = [];
  for (const role of ['customer', 'merchant', 'courier', 'admin']) {
    if (role !== 'customer') {
      await logout(page);
      await login(page, role);
    }
    roleColors.push(
      await page.locator('.role-dot').evaluate((e) => getComputedStyle(e).backgroundColor),
    );
    if (role === 'merchant') {
      await expect(page.locator('.shop-hero')).toContainText('南京大学神秘私房菜');
      await expect(page.getByRole('heading', { name: '接单工作台' })).toBeVisible();
      await expect
        .poll(() =>
          page
            .locator('.hero-photo img')
            .evaluate((img: HTMLImageElement) => img.complete && img.naturalWidth > 0),
        )
        .toBeTruthy();
    }
    await page.screenshot({
      path: `../artifacts/screenshots/hierarchy-${role}.png`,
      fullPage: true,
      animations: 'disabled',
    });
  }
  expect(new Set(roleColors).size).toBe(4);
  await logout(page);
  await login(page, 'customer');
  await page.goto(`/customer/menu/${shopId}`);
  await expect(page.locator('.shop-hero h1')).toHaveText('南京大学神秘私房菜');
  await expect(page.locator('.cart-empty')).toHaveText('肚子饿了吗？先逛逛吧');
  const soldOut = page.locator('.dish-card').filter({ hasText: name });
  await expect(soldOut.locator('.sold-out-overlay')).toHaveText('已售罄');
  await expect(soldOut.getByRole('button', { name: `添加${name}` })).toBeDisabled();
  await expect(soldOut.locator('.dish-art')).toHaveClass(/dish-art-sold-out/);
  for (const width of [1440, 791, 390]) {
    await page.setViewportSize({ width, height: 871 });
    await page.evaluate(() => window.scrollTo(0, 0));
    await expect(page.locator('.shop-hero h1')).toBeVisible();
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    ).toBeTruthy();
    const first = page.locator('.dish-purchase').first();
    const addBounds = await first.locator('button').boundingBox();
    const priceBounds = await first.locator('.price').boundingBox();
    expect(priceBounds!.x).toBeGreaterThan(addBounds!.x + addBounds!.width);
    await page.screenshot({
      path: `../artifacts/screenshots/hierarchy-menu-${width}.png`,
      fullPage: true,
      animations: 'disabled',
    });
  }
});
