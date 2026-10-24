async page => {
  // Run check-community.mjs first to create an acceptance fixture with one live accepted answer.
  const id = await page.evaluate(async () => {
    const headers = { Authorization: `Bearer ${localStorage.getItem('haiwu.access-token')}` };
    const feed = await (await fetch('/api/v1/community/community-post?type=qa', { headers })).json();
    for (const item of feed.data.records.filter(p => p.title === '社区验收：每日观察记录')) {
      const detail = await (await fetch(`/api/v1/community/community-post/${item.id}`, { headers })).json();
      if (detail.data.answers.length === 1 && detail.data.answers[0].accepted) return item.id;
    }
    throw new Error('Run check-community.mjs before browser-extra');
  });
  await page.goto(`http://127.0.0.1:5173/community/post/${id}`);
  await page.getByRole('button', { name: '取消采纳', exact: true }).click();
  await page.getByRole('button', { name: '采纳', exact: true }).waitFor();
  await page.reload();
  await page.getByRole('button', { name: '采纳', exact: true }).click();
  await page.getByRole('button', { name: '取消采纳', exact: true }).waitFor();
  await page.getByRole('button', { name: '回复', exact: true }).first().click();
  await page.getByLabel('评论内容（最多 300 字）').fill('浏览器楼中楼回复持久化验收。');
  await page.getByRole('button', { name: '发表评论', exact: true }).click();
  await page.getByText('浏览器楼中楼回复持久化验收。', { exact: true }).waitFor();
  await page.reload();
  await page.getByText('浏览器楼中楼回复持久化验收。', { exact: true }).waitFor();
  return { result: 'PASS', checks: 'cancel acceptance / accept again / two-level reply / refresh' };
}
