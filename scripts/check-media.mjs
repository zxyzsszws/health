// Live gateway checks. Optional MEDIA_TEST_TOKEN enables avatar write tests on a test account.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const base = 'http://127.0.0.1:8080';
const products = await (await fetch(base + '/api/v1/shop/product?page=1&pageSize=12')).json();
assert.equal(products.code, 0);
const card = products.data.records.find(p => p.mainImageUrl);
assert.ok(card, 'seeded product media');
let image = await fetch(base + card.mainImageUrl);
assert.equal(image.status, 200);
assert.match(image.headers.get('content-type'), /^image\//);
assert.ok((await image.arrayBuffer()).byteLength > 0);
assert.equal((await fetch(base + '/api/v1/shop/media/9223372036854775807')).status, 404);
const denied = await fetch(base + '/api/v1/user/media/avatar', { method: 'POST' });
assert.equal(denied.status, 401);
// Private bucket must never serve anonymous data, even when object names are known.
assert.equal((await fetch('http://127.0.0.1:9000/haiwu-media/')).status, 403);
console.log('PASS: product gateway image, missing media 404, upload requires login, private bucket.');
if (process.env.MEDIA_TEST_TOKEN) {
  const headers = { Authorization: `Bearer ${process.env.MEDIA_TEST_TOKEN}` };
  const form = new FormData();
  form.append('file', new Blob([readFileSync(new URL('../frontend/src/assets/images/p-goji-jar.jpg', import.meta.url))], { type: 'image/jpeg' }), 'avatar.jpg');
  const result = await (await fetch(base + '/api/v1/user/media/avatar', { method: 'POST', headers, body: form })).json();
  assert.equal(result.code, 0);
  assert.ok(result.data.fileId !== '0');
  image = await fetch(base + result.data.url);
  assert.equal(image.status, 200);
  const me = await (await fetch(base + '/api/v1/user/auth/me', { headers })).json();
  assert.equal(me.data.avatarUrl, result.data.url);
  const replacement = new FormData();
  replacement.append('file', new Blob([readFileSync(new URL('../frontend/src/assets/images/p-health-watch.jpg', import.meta.url))], { type: 'image/jpeg' }), 'replacement.jpg');
  const replaced = await (await fetch(base + '/api/v1/user/media/avatar', { method: 'POST', headers, body: replacement })).json();
  assert.equal(replaced.code, 0);
  assert.equal((await fetch(base + result.data.url)).status, 404, 'unbound avatar is not public');
  const bad = new FormData();
  bad.append('file', new Blob(['<svg/>'], { type: 'image/png' }), 'fake.png');
  assert.equal((await (await fetch(base + '/api/v1/user/media/avatar', { method: 'POST', headers, body: bad })).json()).code, 400);
  const oversized = new FormData();
  oversized.append('file', new Blob([new Uint8Array(5 * 1024 * 1024 + 1)], { type: 'image/png' }), 'large.png');
  assert.equal((await (await fetch(base + '/api/v1/user/media/avatar', { method: 'POST', headers, body: oversized })).json()).code, 400);
  assert.equal((await (await fetch(base + '/api/v1/user/media/avatar', { method: 'POST', headers, body: new FormData() })).json()).code, 400);
  console.log('PASS: avatar upload, binding, anonymous display, fake image rejection.');
}
