async page => {
  await page.goto('http://127.0.0.1:5173/community');
  await page.getByRole('combobox', { name: '话题', exact: true }).selectOption({ index: 2 });
  await page.getByText('暂无帖子，欢迎记录你的观察。', { exact: true }).waitFor();
  await page.goto('http://127.0.0.1:5173/community/post/9223372036854775807');
  await page.getByRole('alert').filter({ hasText: '内容不存在或已删除' }).waitFor();
  await page.goto('http://127.0.0.1:5173/community/compose');
  await page.waitForURL(/\/login\?/);
  return { result: 'PASS', checks: 'anonymous feed / filtered empty state / real missing post / compose login guard' };
}
