// Live integration checks against real gateway + local downstream permission boundary.
// Requires COMMUNITY_TEST_TOKEN for a dedicated test account; never prints tokens/codes.
// Writes prefixed acceptance posts/comments; preserves them for audit, no table cleanup.
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
const gateway = 'http://127.0.0.1:8080';
const base = '/api/v1/community';
const token = process.env.COMMUNITY_TEST_TOKEN;
assert.ok(token, 'Set COMMUNITY_TEST_TOKEN to a dedicated account access token');
async function call(method, path, body, options = {}) {
  const response = await fetch((options.local ? 'http://127.0.0.1:8085' : gateway) + base + path, {
    method, headers: { ...(options.anonymous ? {} : { Authorization: `Bearer ${token}` }),
      ...(options.local ? { 'X-User-Id': options.user || '5', 'X-User-Roles': options.roles ?? 'USER' } : {}),
      ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const result = await response.json();
  return { ...result, httpStatus: response.status };
}
const ok = result => { assert.equal(result.code, 0, JSON.stringify(result)); return result.data; };
const topics = ok(await call('GET', '/community-topic', undefined, { anonymous: true }));
assert.ok(topics.length > 0); assert.equal(typeof topics[0].id, 'string');
const meResponse = await fetch(gateway + '/api/v1/user/auth/me', { headers: { Authorization: `Bearer ${token}` } });
const me = await meResponse.json(); assert.equal(me.code, 0);
const ownId = me.data.id;
const otherId = ownId === '1' ? '2' : '1';
const postBody = { type: 'qa', title: '社区验收：每日观察记录', content: '这是一条自动化验收记录，描述测量时间和持续天数，仅作为功能验证，不作任何诊断。', topicId: topics[0].id, disclosed: true, tagNames: ['功能验收'], relatedProducts: [] };
assert.equal((await call('GET', '/community-post/mine', undefined, { anonymous: true })).httpStatus, 401);
assert.equal((await call('POST', '/community-post', postBody, { anonymous: true })).httpStatus, 401);
assert.equal((await call('POST', '/community-post', postBody, { local: true, user: ownId, roles: '' })).code, 403);
const rejected = await call('POST', '/community-post', { ...postBody, content: postBody.content + '根治' });
assert.equal(rejected.code, 4221); assert.ok(rejected.data.hitWords.includes('根治'));
for (const [change, code] of [[{ title: '短' }, 4003], [{ content: '短' }, 4004], [{ disclosed: false }, 4006], [{ topicId: '9223372036854775807' }, 4002], [{ tagNames: ['123456789'] }, 4005]]) {
  assert.equal((await call('POST', '/community-post', { ...postBody, ...change })).code, code);
}
const qa = ok(await call('POST', '/community-post', postBody));
const share = ok(await call('POST', '/community-post', { ...postBody, type: 'share', title: '社区验收：分享记录测试' }));
const id = qa.id;
const detail = () => call('GET', `/community-post/${id}`).then(ok);
assert.equal((await detail()).auditStatus, undefined);
assert.ok(ok(await call('GET', '/community-post/mine')).records.some(p => p.id === id));
assert.equal((await call('POST', `/community-post/${id}/comments`, { content: '测试专家权限', role: 'expert' })).code, 4105);
assert.equal((await call('POST', `/community-post/${share.id}/comments`, { content: '测试类型门禁', role: 'expert' }, { local: true, user: otherId, roles: 'EXPERT' })).code, 4106);
const expertOptions = { local: true, user: otherId, roles: 'EXPERT' };
const a1 = ok(await call('POST', `/community-post/${id}/comments`, { content: '第一位专家的验收回答，仅供功能测试。', role: 'expert', expertTitle: '测试职称' }, expertOptions));
const a2 = ok(await call('POST', `/community-post/${id}/comments`, { content: '第二位专家的验收回答，仅供功能测试。', role: 'expert' }, expertOptions));
const accepts = await Promise.all([call('PUT', `/post-comment/${a1.id}/accepted`, { accepted: true }), call('PUT', `/post-comment/${a2.id}/accepted`, { accepted: true })]);
assert.deepEqual(accepts.map(a => a.code).sort((a,b) => a-b), [0,4104]);
const acceptedId = accepts[0].code === 0 ? a1.id : a2.id;
const remainingId = acceptedId === a1.id ? a2.id : a1.id;
ok(await call('PUT', `/post-comment/${acceptedId}/accepted`, { accepted: false }));
ok(await call('PUT', `/post-comment/${remainingId}/accepted`, { accepted: true }));
assert.equal((await detail()).answers[0].id, remainingId);
const concurrentComments = await Promise.all(Array.from({ length: 6 }, (_, i) => call('POST', `/community-post/${id}/comments`, { content: `并发楼层验收 ${i}` }).then(ok)));
assert.equal(new Set(concurrentComments.map(c => c.floorNo)).size, 6);
const root = ok(await call('POST', `/community-post/${id}/comments`, { content: '顶层评论验收' }));
assert.equal(root.role, 'author');
const child = ok(await call('POST', `/community-post/${id}/comments`, { content: '第二层回复验收', parentId: root.id }));
assert.equal((await call('POST', `/community-post/${id}/comments`, { content: '不允许第三层', parentId: child.id })).code, 4103);
assert.equal((await call('POST', `/community-post/${id}/comments`, { content: '根治' })).code, 4221);
assert.equal((await call('POST', `/community-post/${id}/comments`, { content: '长'.repeat(301) })).code, 4102);
const likes = await Promise.all(Array.from({ length: 8 }, () => call('POST', '/user-like', { targetType: 'post', targetId: id })));
likes.forEach(ok); assert.equal((await detail()).likeCount, 1);
assert.equal((await detail()).liked, true);
assert.equal((await call('POST', '/user-like', { targetType: 'answer', targetId: a1.id })).code, 400);
ok(await call('POST', '/user-like', { targetType: 'comment', targetId: a1.id }));
const favorites = await Promise.all(Array.from({ length: 8 }, () => call('POST', '/user-favorite', { targetType: 'post', targetId: id })));
favorites.forEach(ok); assert.equal((await detail()).favoriteCount, 1);
assert.equal((await detail()).favorited, true);
const publicCard = ok(await call('GET', `/community-post/${id}`, undefined, { anonymous: true }));
assert.equal(publicCard.liked, false); assert.equal(publicCard.favorited, false); assert.equal(typeof publicCard.isTop, 'boolean');
const spoof = await (await fetch(gateway + base + `/community-post/${id}`, { headers: { 'X-User-Id': ownId, 'X-User-Roles': 'ADMIN' } })).json();
assert.equal(spoof.data.liked, false); assert.equal(spoof.data.favorited, false);
assert.equal((await call('DELETE', `/community-post/${id}`, undefined, { local: true, user: otherId })).code, 4008);
assert.equal((await call('PUT', `/post-comment/${remainingId}/accepted`, { accepted: false }, { local: true, user: otherId })).code, 4008);
ok(await call('DELETE', `/post-comment/${root.id}`));
assert.ok(!ok(await call('GET', `/community-post/${id}/comments`)).records.some(c => c.id === root.id));
ok(await call('DELETE', `/post-comment/${remainingId}`));
ok(await call('PUT', `/post-comment/${acceptedId}/accepted`, { accepted: true }));
ok(await call('DELETE', `/user-like?targetType=post&targetId=${id}`));
ok(await call('DELETE', `/user-like?targetType=post&targetId=${id}`));
assert.equal((await detail()).likeCount, 0);
const products = await (await fetch(gateway + '/api/v1/shop/product?page=1')).json(); assert.equal(products.code, 0);
const productId = products.data.records[0].id;
ok(await call('POST', '/user-favorite', { targetType: 'product', targetId: productId }));
const productFavs = ok(await call('GET', '/user-favorite?targetType=product'));
assert.ok(productFavs.records.some(f => f.targetId === productId && f.priceSnapshot != null && !f.offShelf));
const shopId = products.data.records[0].shopId;
ok(await call('POST', '/user-favorite', { targetType: 'shop', targetId: shopId }));
assert.ok(ok(await call('GET', '/user-favorite?targetType=shop')).records.some(f => f.targetId === shopId && !f.offShelf));
ok(await call('DELETE', `/community-post/${share.id}`));
assert.equal((await call('GET', `/community-post/${share.id}`, undefined, { anonymous: true })).code, 4001);
assert.ok(ok(await call('GET', '/community-post/mine?status=deleted')).records.some(p => p.id === share.id));
// Exercise real MySQL CHECK constraints, not just request-side allowlists. Failed statements
// close an uncommitted connection; no cleanup or historical rows are touched.
for (const table of ['USER_LIKE', 'USER_FAVORITE']) {
  let rejectedByDatabase = false;
  try {
    execFileSync('docker', ['exec', '-i', 'haiwu-mysql', 'sh', '-c', 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot'], {
      input: `START TRANSACTION; INSERT INTO haiwu_community.${table}(user_id,target_type,target_id) VALUES(${BigInt(ownId)},'answer',${BigInt(id)}); ROLLBACK;`,
      encoding: 'utf8', stdio: ['pipe', 'pipe', 'pipe'],
    });
  } catch (error) { rejectedByDatabase = /3819|Check constraint/i.test(error.stderr); }
  assert.ok(rejectedByDatabase, `${table} CHECK must reject answer`);
}
const counters = execFileSync('docker', ['exec', '-i', 'haiwu-mysql', 'sh', '-c', 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B'], {
  input: `SELECT p.like_count=(SELECT COUNT(*) FROM haiwu_community.USER_LIKE l WHERE l.target_type='post' AND l.target_id=p.id), p.favorite_count=(SELECT COUNT(*) FROM haiwu_community.USER_FAVORITE f WHERE f.target_type='post' AND f.target_id=p.id), p.comment_count=(SELECT COUNT(*) FROM haiwu_community.POST_COMMENT c WHERE c.post_id=p.id AND c.status='published' AND c.deleted_at IS NULL), p.answer_count=(SELECT COUNT(*) FROM haiwu_community.POST_COMMENT c WHERE c.post_id=p.id AND c.role='expert' AND c.status='published' AND c.deleted_at IS NULL) FROM haiwu_community.COMMUNITY_POST p WHERE p.id=${BigInt(id)};`,
  encoding: 'utf8',
}).trim();
assert.equal(counters, '1\t1\t1\t1', 'redundant counters match real rows');
console.log(JSON.stringify({ result: 'PASS', qaPostId: id, authorId: ownId, checks: 'publish/audit/visibility/ownership/expert-gates/nesting/acceptance-concurrency/like-favorite-idempotency/three-favorite-types/soft-delete' }));
