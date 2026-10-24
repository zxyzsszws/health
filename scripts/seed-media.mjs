// Import existing demo artwork with S3 SigV4. Node 20+, no dependencies.
import { readFileSync } from 'node:fs';
import { createHash, createHmac, randomUUID } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
const root = fileURLToPath(new URL('../', import.meta.url));
const env = Object.fromEntries(readFileSync(root + '.env', 'utf8').split(/\r?\n/)
  .filter(l => /^[A-Z_][A-Z_0-9]*=/.test(l)).map(l => [l.slice(0, l.indexOf('=')), l.slice(l.indexOf('=') + 1)]));
function sql(query) {
  return execFileSync('docker', ['exec', '-i', 'haiwu-mysql', 'sh', '-c',
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 -N -B'],
  { input: query, encoding: 'utf8' }).trim();
}
const hash = data => createHash('sha256').update(data).digest('hex');
const hmac = (key, data) => createHmac('sha256', key).update(data).digest();
async function upload(key, data) {
  const endpoint = new URL(env.S3_ENDPOINT || 'http://127.0.0.1:9000');
  const stamp = new Date().toISOString().replace(/[:-]|\.\d{3}/g, '');
  const date = stamp.slice(0, 8), scope = `${date}/us-east-1/s3/aws4_request`;
  const path = '/haiwu-media/' + key, payload = hash(data);
  const names = 'host;x-amz-content-sha256;x-amz-date';
  const headers = `host:${endpoint.host}\nx-amz-content-sha256:${payload}\nx-amz-date:${stamp}\n`;
  const canonical = `PUT\n${path}\n\n${headers}\n${names}\n${payload}`;
  let signing = Buffer.from('AWS4' + env.S3_SECRET_KEY);
  for (const part of [date, 'us-east-1', 's3', 'aws4_request']) signing = hmac(signing, part);
  const signature = hmac(signing, `AWS4-HMAC-SHA256\n${stamp}\n${scope}\n${hash(canonical)}`).toString('hex');
  const response = await fetch(new URL(path, endpoint), { method: 'PUT', body: data, headers: {
    Authorization: `AWS4-HMAC-SHA256 Credential=${env.S3_ACCESS_KEY}/${scope}, SignedHeaders=${names}, Signature=${signature}`,
    'x-amz-date': stamp, 'x-amz-content-sha256': payload, 'Content-Type': 'image/jpeg',
  }});
  if (!response.ok) throw new Error(`S3 upload failed: ${response.status} ${await response.text()}`);
}
const altMap = {
  '深绿色礼盒内两块茶饼与一碟陈皮': 'p-chenpu-tea-giftbox.jpg',
  '玻璃罐装的干枸杞，深绿罐盖': 'p-goji-jar.jpg',
  '亚麻滤袋与木盘上的干艾草': 'p-mugwort-foot-bath.jpg',
  '亚麻滤袋与木盘上的干草本': 'p-mugwort-foot-bath.jpg',
  '深灰罐装孢子粉与两朵灵芝': 'p-reishi-spore-powder.jpg',
  '白色上臂式血压计与灰色袖带': 'p-blood-pressure-monitor.jpg',
  '钢化玻璃面板的智能体脂秤': 'p-body-fat-scale.jpg',
  '石墨色表壳配玉绿表带的健康手表': 'p-health-watch.jpg',
  '玻璃壶将花草茶倒入白瓷杯中': 'banner-herbal-tea.jpg',
  '中药材与青瓷茶器摆放在石板台面上': 'banner-tcm-wellness.jpg',
  '血压计、体脂秤与健康手表摆放在浅灰台面上': 'banner-smart-devices.jpg',
};
const ids = {};
for (const filename of new Set(Object.values(altMap))) {
  // A stable original filename is kept in metadata solely for repeatable seed imports.
  const marker = `seed:${filename}`;
  const existing = sql(`SELECT id FROM haiwu_shop.MEDIA_FILE WHERE source_name='${marker}';`);
  if (existing) { ids[filename] = existing; continue; }
  const data = readFileSync(root + 'frontend/src/assets/images/' + filename);
  const key = `media/shop/${new Date().toISOString().slice(0, 7).replace('-', '')}/${randomUUID()}.jpg`;
  await upload(key, data);
  ids[filename] = sql(`INSERT INTO haiwu_shop.MEDIA_FILE (bucket,object_key,content_type,size_bytes,purpose,source_name) VALUES ('haiwu-media','${key}','image/jpeg',${data.length},'product','${marker}'); SELECT LAST_INSERT_ID();`);
}
const rows = sql('SELECT id,image_alt,main_image_file_id,gallery_json FROM haiwu_shop.PRODUCT;');
for (const row of rows.split('\n').filter(Boolean)) {
  const [id, alt, mainId, raw] = row.split('\t');
  const updates = [];
  if (mainId === '0' && altMap[alt]) updates.push(`main_image_file_id=${ids[altMap[alt]]}`);
  const gallery = raw === 'NULL' ? [] : JSON.parse(raw);
  let changed = false;
  for (const image of gallery) {
    if (String(image.fileId || 0) === '0' && altMap[image.alt]) {
      image.fileId = ids[altMap[image.alt]]; changed = true;
    }
  }
  if (changed) updates.push(`gallery_json=CONVERT(0x${Buffer.from(JSON.stringify(gallery)).toString('hex')} USING utf8mb4)`);
  if (updates.length) sql(`UPDATE haiwu_shop.PRODUCT SET ${updates.join(',')} WHERE id=${BigInt(id)};`);
}
console.log(`Imported ${Object.keys(ids).length} objects; nonzero references preserved.`);
