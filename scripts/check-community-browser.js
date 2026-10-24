// Run with playwright-cli -s=p4 run-code --filename=scripts/check-community-browser.js
// Load a dedicated test account's browser storage first; no credentials in this script.
async page => {
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  const title = '浏览器验收：观察记录' + Date.now().toString().slice(-6);
  const content = '# 每日观察\n\n今天记录了测量时间和活动情况，这是功能验收，不作任何诊断或疗效承诺。\n\n| 日期 | 记录 |\n| --- | --- |\n| 第一天 | 正常记录 |\n\n<img src=x onerror=alert(1)>';
  await page.goto('http://127.0.0.1:5173/community/compose');
  await page.getByRole('combobox', { name: '类型', exact: true }).selectOption('qa');
  await page.getByLabel('标题（6–40 字）').fill(title);
  await page.getByLabel('正文', { exact: false }).fill(content + '根治');
  await page.getByRole('combobox', { name: '话题', exact: true }).selectOption({ index: 1 });
  await page.getByLabel('我确认内容为个人观察，不构成诊断或用药建议。').check();
  await page.getByRole('button', { name: '确认发布', exact: true }).click();
  await page.getByText('命中词：根治', { exact: true }).waitFor();
  await page.getByLabel('正文', { exact: false }).fill(content);
  await page.getByRole('button', { name: '确认发布', exact: true }).click();
  await page.waitForURL(/\/community\/post\/\d+$/);
  const postUrl = page.url();
  await page.getByRole('heading', { name: title, exact: true }).waitFor();
  await page.locator('.markdown table').waitFor();
  if (await page.locator('.markdown img').count()) throw new Error('Raw HTML must not execute');
  await page.getByRole('button', { name: /^收藏 / }).click();
  await page.getByRole('button', { name: /^取消收藏 / }).waitFor();
  await page.getByLabel('评论内容（最多 300 字）').fill('浏览器评论验收：记录会在刷新之后保留。');
  await page.getByRole('button', { name: '发表评论', exact: true }).click();
  await page.getByText('浏览器评论验收：记录会在刷新之后保留。', { exact: true }).waitFor();
  await page.reload();
  await page.getByText('浏览器评论验收：记录会在刷新之后保留。', { exact: true }).waitFor();
  await page.getByRole('button', { name: /^取消收藏 / }).waitFor();
  await page.goto('http://127.0.0.1:5173/user/favorites');
  await page.getByRole('button', { name: '帖子', exact: true }).click();
  await page.getByRole('heading', { name: title, exact: true }).waitFor();
  await page.reload();
  await page.getByRole('button', { name: '帖子', exact: true }).click();
  await page.getByRole('heading', { name: title, exact: true }).waitFor();
  await page.goto('http://127.0.0.1:5173/community');
  await page.getByRole('link', { name: title, exact: true }).waitFor();
  if (errors.length) throw new Error(errors.join('\n'));
  return { result: 'PASS', postUrl, checks: 'sensitive-word feedback / publish / safe Markdown table / comment refresh / favorite refresh / feed', pageErrors: errors.length };
}
