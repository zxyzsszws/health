-- =============================================================
-- 海屋筹 演示数据：商城商品与 SKU（seed 脚本，**不进 mysql/init**）
-- 依据: 数据库设计v1.5.md §7.2「演示商品、SKU…由 seed/ 脚本注入，避免测试数据进生产镜像」
-- 依赖: mysql/init/00_database.sql、01_user.sql、05_shop.sql 已执行（分类 34 行、店铺 1 行必须已在）
-- 用法: docker exec -i haiwu-mysql mysql -uroot -p'Haiwu@Dev2026' < seed/01_shop_products.sql
-- 说明:
--   1) 每个 .sql 由 mysql 客户端单独起会话，SET NAMES 必须逐文件写，否则中文双重编码。
--   2) 数据镜像 frontend/src/api/shop.ts 的 14 个 mock 商品（products 7 + extraListings 7）。
--   3) 可重复执行：先按 id 段删旧行再插入。若商品已被 ORDER_ITEM 引用（FK RESTRICT），
--      删除会直接失败并整体回滚——这是有意的，演示数据不该冲掉真实订单。
--   4) id 段约定：PRODUCT 1001~1014，SKU = 商品 id × 10 + 序号（10011…）。
--   5) R12：v1.5 无文件服务，main_image_file_id / gallery_json.fileId 一律 0，
--      前端按 skuCode 走本地素材映射，所以**每个商品最低价 SKU 的 sku_code 必须等于
--      frontend 的 product id**（如 sku-chenpu），否则列表页图片会全部落到兜底图。
-- =============================================================

SET NAMES utf8mb4;
USE haiwu_shop;

START TRANSACTION;

-- 先删商品：PRODUCT_SKU 由 fk_sku_product ON DELETE CASCADE 连带清理。
-- 若该商品已被订单引用，这条会报 FK 错并回滚，不做半截删除。
DELETE FROM PRODUCT WHERE id BETWEEN 1001 AND 1014;

-- -------------------------------------------------------------
-- PRODUCT：14 行
--   price  = 该商品最低 SKU 价（DDL 口径：在售价 = 最低 SKU 价，冗余用于列表与排序）
--   stock  = SUM(PRODUCT_SKU.stock)
--   free_shipping 仅反映「单品包邮」标记，不参与运费计算（§1.5）
-- -------------------------------------------------------------
INSERT INTO PRODUCT (id, shop_id, brand_name, category_id, name, subtitle, description,
                     price, list_price, stock, sold_count, rating, review_count, positive_rate,
                     main_image_file_id, image_alt, gallery_json, spec_groups_json,
                     tag_names_json, review_tags_json, matching_json, free_shipping,
                     shipping_origin, ship_hours, attributes, services, highlights,
                     detail_blocks, status, sort_weight) VALUES
(1001, 1, '海屋严选', 101, '新会陈皮普洱礼盒 250g × 2', '十年陈皮配古树熟普，煮饮两宜',
 '陈皮取新会梅江核心产区十年以上自然陈化，熟普选云南勐海春料春堆发酵 45 天。壶煮 5 分钟汤色更深，杯焖 3 分钟香气更扬。',
 268.00, 368.00, 186, 326, 4.80, 126, 98.50,
 0, '深绿色礼盒内两块茶饼与一碟陈皮',
 '[{"fileId":0,"alt":"深绿色礼盒内两块茶饼与一碟陈皮","imageType":"main","width":null,"height":null,"sortOrder":1},
   {"fileId":0,"alt":"玻璃壶将花草茶倒入白瓷杯中","imageType":"scene","width":null,"height":null,"sortOrder":2},
   {"fileId":0,"alt":"中药材与青瓷茶器摆放在石板台面上","imageType":"scene","width":null,"height":null,"sortOrder":3}]',
 '[{"name":"规格","hint":"罐装自饮，礼盒送人","values":[{"name":"250g 罐装","priceDelta":0.00,"stock":120},{"name":"礼盒 250g × 2","priceDelta":88.00,"stock":66}]}]',
 '["包邮","礼盒"]',
 '[{"name":"口感醇","count":64,"sentiment":"positive"},{"name":"汤色透亮","count":41,"sentiment":"positive"}]',
 '[{"constitution":"气虚质","line":"午后易疲，代茶温和提神","score":78},{"constitution":"痰湿质","line":"餐后半腹胀，陈普助运化","score":72}]',
 1, '浙江 杭州', 24,
 '[{"label":"净含量","value":"250 g / 罐"},{"label":"配料","value":"陈皮、云南大叶种熟普"},{"label":"产地","value":"广东新会 · 云南普洱"},{"label":"保质期","value":"18 个月，避光常温存放"},{"label":"冲泡","value":"100℃ 醒茶一道，焖 3 分钟"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"},{"icon":"arrows-clockwise","title":"7 天无理由","line":"拆封可退，运费险已含"}]',
 '[{"title":"先尝后囤","body":"试饮装与礼盒同料同批，口感一致再买大规格。"},{"title":"煮饮两宜","body":"壶煮 5 分钟汤色更深，杯焖 3 分钟香气更扬。"}]',
 '[{"title":"选料","paras":["陈皮取新会梅江等核心产区，10 年以上自然陈化，油室饱满。熟普选云南勐海春料，春堆发酵 45 天。","开袋应先闻陈香而非酸馊，汤色橙红透亮为合格。"]},{"title":"日常用法","paras":["上午 10 点后饮用，一天不超过 800 ml。空腹与睡前两小时不建议。"]}]',
 'on_sale', 100),

(1002, 1, '宁原', 111, '中宁枸杞 268g 玻璃罐装', '头茬大果，免洗直食',
 '宁夏中宁头茬鲜采，低温烘干，洁净车间直接灌装，开罐即食。',
 79.90, 99.00, 640, 2841, 4.70, 318, 97.60,
 0, '玻璃罐装的干枸杞，深绿罐盖',
 '[{"fileId":0,"alt":"玻璃罐装的干枸杞，深绿罐盖","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"单罐或囤货","values":[{"name":"268g 单罐","priceDelta":0.00,"stock":640}]}]',
 '["回头客多"]',
 '[{"name":"颗粒饱满","count":112,"sentiment":"positive"},{"name":"免洗方便","count":77,"sentiment":"positive"}]',
 '[{"constitution":"气虚质","line":"日常干嚼补气","score":70},{"constitution":"阴虚质","line":"泡水代茶，润而不燥","score":65}]',
 0, '宁夏 中宁', 36,
 '[{"label":"净含量","value":"268 g / 罐"},{"label":"原料产地","value":"宁夏中宁"},{"label":"采收","value":"头茬鲜采，低温烘干"},{"label":"保质期","value":"12 个月"},{"label":"食用方式","value":"干嚼 10 g / 天，或泡水"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"产地仓发货","line":"48 小时内出库"}]',
 '[{"title":"免洗直食","body":"洁净车间直接灌装，开罐即食不需再冲。"},{"title":"按批留样","body":"每批留样 24 个月，出问题可回溯到田块。"}]',
 '[{"title":"怎么看品质","paras":["果形偏长、顶端有白点、捏之不粘手为正常。结块发黑请停止食用。"]},{"title":"建议摄入量","paras":["成人每日 10 至 20 g。感冒发热、腹泻期间暂停。"]}]',
 'on_sale', 95),

(1003, 1, '九艾堂', 121, '艾草生姜足浴包 30 袋', '独立滤袋，40℃ 温水泡 20 分钟',
 '蕲春三年陈艾配生姜片，无纺布独立滤袋，一袋一次不重复使用。',
 118.00, 158.00, 320, 1560, 4.90, 204, 99.00,
 0, '亚麻滤袋与木盘上的干艾草',
 '[{"fileId":0,"alt":"亚麻滤袋与木盘上的干艾草","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"体验装或季卡","values":[{"name":"30 袋","priceDelta":0.00,"stock":260},{"name":"60 袋季卡","priceDelta":96.00,"stock":60}]}]',
 '["季节款"]',
 '[{"name":"睡得沉","count":88,"sentiment":"positive"},{"name":"后背微潮","count":53,"sentiment":"positive"}]',
 '[{"constitution":"阳虚质","line":"手脚凉，睡前泡脚助温","score":85},{"constitution":"痰湿质","line":"体感困重，泡至微汗","score":70}]',
 0, '浙江 杭州', 48,
 '[{"label":"单袋克重","value":"30 g"},{"label":"主料","value":"蕲春艾叶（三年陈）、生姜片"},{"label":"滤袋材质","value":"无纺布，可整袋取出"},{"label":"使用方法","value":"40℃ 温水泡 20 分钟"},{"label":"禁忌","value":"皮肤破损、妊娠期、糖尿病足患者禁用"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，48 小时内出库"},{"icon":"first-aid","title":"使用提醒","line":"水温不超过 45℃，长者需家人陪同"}]',
 '[{"title":"关键在时长","body":"十分钟基本无效，20 分钟到微潮才够。"},{"title":"三年陈艾","body":"新艾刺激性大，陈艾出温更稳。"}]',
 '[{"title":"为什么是 40℃","paras":["低于 38℃ 血管扩张不足，高于 45℃ 有低温烫伤风险。建议配一支水温计。"]},{"title":"节奏","paras":["连泡 5 天停 2 天，一个季度约 60 袋。睡前一小时完成。"]}]',
 'on_sale', 90),

(1004, 1, '云芝记', 4, '破壁灵芝孢子粉 60 袋', '低温破壁，独立小袋分装',
 '段木栽培灵芝孢子，低温物理破壁率 ≥98%，1.5 g 独立小袋避免开罐后氧化结块。',
 468.00, 598.00, 74, 412, 4.80, 96, 98.20,
 0, '深灰罐装孢子粉与两朵灵芝',
 '[{"fileId":0,"alt":"深灰罐装孢子粉与两朵灵芝","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"按疗程囤","values":[{"name":"60 袋","priceDelta":0.00,"stock":54},{"name":"90 袋","priceDelta":168.00,"stock":20}]}]',
 '["高复购"]',
 '[{"name":"精神好些","count":38,"sentiment":"positive"},{"name":"小袋方便","count":29,"sentiment":"positive"}]',
 '[{"constitution":"气虚质","line":"久疲不复，按疗程观察","score":74}]',
 0, '浙江 杭州', 24,
 '[{"label":"净含量","value":"1.5 g × 60 袋"},{"label":"原料","value":"段木栽培灵芝孢子"},{"label":"工艺","value":"低温物理破壁，酶解辅助"},{"label":"破壁率","value":"≥ 98%"},{"label":"保质期","value":"24 个月，避光常温"}]',
 '[{"icon":"seal-check","title":"批批送检","line":"破壁率与含量报告可下载"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"},{"icon":"arrows-clockwise","title":"7 天无理由","line":"拆封可退，运费险已含"}]',
 '[{"title":"独立小袋","body":"1.5 g 一袋，避免开罐后氧化结块。"},{"title":"不加辅料","body":"配料表只有孢子粉一项。"}]',
 '[{"title":"孢子粉与孢子油","paras":["孢子粉是全粉破壁，含纤维与多糖；孢子油是脂溶性提取物，两者不是替代关系。本商品为全粉。"]},{"title":"注意","paras":["手术前后一周停用。正在服用抗凝药物请先咨询主诊医师。"]}]',
 'on_sale', 88),

(1005, 1, '微衡', 141, '微衡 上臂式电子血压计 BP-320', '不规则脉波提示，可存 2 × 99 组记录',
 '压力 ±3 mmHg、脉率 ±5%，双用户独立记录，蓝牙 5.0 直连海屋筹 App 写入健康档案。',
 299.00, 399.00, 143, 1904, 4.60, 245, 96.80,
 0, '白色上臂式血压计与灰色袖带',
 '[{"fileId":0,"alt":"白色上臂式血压计与灰色袖带","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"版本","hint":"家庭用标准版即可","values":[{"name":"标准版","priceDelta":0.00,"stock":101},{"name":"医护版（含云端报表）","priceDelta":300.00,"stock":42}]}]',
 '["可连档案"]',
 '[{"name":"读数稳定","count":86,"sentiment":"positive"},{"name":"长辈易用","count":61,"sentiment":"positive"}]',
 '[{"constitution":"平和质","line":"家庭血压趋势监测","score":60}]',
 0, '浙江 杭州', 24,
 '[{"label":"测量精度","value":"压力 ±3 mmHg，脉率 ±5%"},{"label":"存储","value":"2 × 99 组，双用户独立记录"},{"label":"连接","value":"蓝牙 5.0，直连海屋筹 App"},{"label":"供电","value":"4 节 7 号电池，约 300 次测量"},{"label":"保修","value":"2 年主机保修"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"},{"icon":"shield-check","title":"数据隔离","line":"记录仅本机与你的账号可读"}]',
 '[{"title":"自动进档案","body":"测量完成即写入健康档案趋势图，不必手抄。"},{"title":"不规则脉波提示","body":"连续三次异常会建议就医复查。"}]',
 '[{"title":"怎么测才准","paras":["固定同一只手臂，静坐 5 分钟，袖带下缘距肘窝两指，与心脏同高。","晨起服药前与睡前各一次，记录才有对比意义。"]},{"title":"何时该复诊","paras":["家庭均值持续高于 135/85，或出现明显头晕胸闷，请按医嘱复查。"]}]',
 'on_sale', 85),

(1006, 1, '泊野', 142, '泊野 智能体脂秤 S2', '14 项身体数据，双频测量',
 '钢化玻璃面板，双频生物电阻抗，14 项身体数据同步进健康档案。',
 199.00, 259.00, 512, 3120, 4.50, 402, 95.60,
 0, '钢化玻璃面板的智能体脂秤',
 '[{"fileId":0,"alt":"钢化玻璃面板的智能体脂秤","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"单机即可","values":[{"name":"默认规格","priceDelta":0.00,"stock":512}]}]',
 '["爆款"]',
 '[{"name":"称得准","count":134,"sentiment":"positive"},{"name":"同步快","count":92,"sentiment":"positive"}]',
 '[{"constitution":"痰湿质","line":"体重与体脂长期观察","score":68}]',
 0, '浙江 杭州', 24,
 '[{"label":"测量项","value":"体重、体脂率、骨骼肌等 14 项"},{"label":"连接","value":"蓝牙 5.0"},{"label":"承重","value":"5 g – 180 kg"},{"label":"保修","value":"1 年主机保修"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"}]',
 '[{"title":"自动进档案","body":"称重即同步，体重曲线自动连起来。"}]',
 '[{"title":"怎么称才准","paras":["固定晨起空腹、排空后测量，赤脚站在电极片上。"]}]',
 'on_sale', 80),

(1007, 1, '知微', 145, '知微 健康手表 S3', '连续心率与血氧，睡眠分期',
 '连续心率与血氧监测，睡眠分期，跌倒提醒与远程查看可选。',
 899.00, 1099.00, 58, 758, 4.70, 88, 97.20,
 0, '石墨色表壳配玉绿表带的健康手表',
 '[{"fileId":0,"alt":"石墨色表壳配玉绿表带的健康手表","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"版本","hint":"长辈用请选长辈版商品","values":[{"name":"标准版","priceDelta":0.00,"stock":40},{"name":"医护版（含云端报表）","priceDelta":300.00,"stock":18}]}]',
 '["新品","12 期免息"]',
 '[{"name":"续航够","count":44,"sentiment":"positive"},{"name":"睡眠看得清","count":37,"sentiment":"positive"}]',
 '[{"constitution":"气郁质","line":"睡眠与心率长期观察","score":64}]',
 0, '浙江 杭州', 24,
 '[{"label":"屏幕","value":"1.43 英寸 AMOLED"},{"label":"续航","value":"典型 7 天"},{"label":"防水","value":"5 ATM"},{"label":"连接","value":"蓝牙 5.2"},{"label":"保修","value":"1 年主机保修"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"},{"icon":"shield-check","title":"数据隔离","line":"记录仅本机与你的账号可读"}]',
 '[{"title":"自动进档案","body":"心率与睡眠自动同步进健康档案。"},{"title":"长辈可远程看","body":"授权后子女可查看记录，看不到其他健康数据。"}]',
 '[{"title":"数据去向","paras":["设备端不联网，仅通过你的 App 同步。云端存储加密，不用于广告画像。"]}]',
 'on_sale', 78),

(1008, 1, '海屋严选', 101, '新会陈皮普洱 试饮装 6 泡', '礼盒同款茶料，先尝后囤',
 '与礼盒同料同批的 6 泡试饮装，口感确认后再买大规格。',
 68.00, 88.00, 420, 1204, 4.60, 158, 98.10,
 0, '深绿色礼盒内两块茶饼与一碟陈皮',
 '[{"fileId":0,"alt":"深绿色礼盒内两块茶饼与一碟陈皮","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"6 泡一次尝完","values":[{"name":"默认规格","priceDelta":0.00,"stock":420}]}]',
 '["小样","包邮"]',
 '[{"name":"小份好试","count":52,"sentiment":"positive"}]',
 '[{"constitution":"气虚质","line":"先试口感再囤货","score":70}]',
 1, '浙江 杭州', 24,
 '[{"label":"净含量","value":"6 泡 / 袋"},{"label":"配料","value":"陈皮、云南大叶种熟普"},{"label":"保质期","value":"18 个月"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"24 小时内出库"}]',
 '[{"title":"先尝后囤","body":"与礼盒同料同批，口感一致再买大规格。"}]',
 '[{"title":"试饮说明","paras":["一泡一袋，100℃ 醒茶一道，焖 3 分钟。"]}]',
 'on_sale', 74),

(1009, 1, '花间集', 102, '平阴玫瑰花冠茶 40g 罐装', '低温烘干，一朵一杯',
 '山东平阴头茬花冠，低温烘干保留花形，一朵一杯。',
 59.00, 79.00, 260, 963, 4.70, 141, 97.40,
 0, '玻璃壶将花草茶倒入白瓷杯中',
 '[{"fileId":0,"alt":"玻璃壶将花草茶倒入白瓷杯中","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"40 g 约 30 朵","values":[{"name":"默认规格","priceDelta":0.00,"stock":260}]}]',
 '["疏解"]',
 '[{"name":"花香足","count":66,"sentiment":"positive"},{"name":"花形完整","count":39,"sentiment":"positive"}]',
 '[{"constitution":"气郁质","line":"情绪郁结，花香疏解","score":76}]',
 0, '浙江 杭州', 36,
 '[{"label":"净含量","value":"40 g / 罐"},{"label":"产地","value":"山东平阴"},{"label":"工艺","value":"低温烘干"},{"label":"保质期","value":"18 个月"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"48 小时内出库"}]',
 '[{"title":"一朵一杯","body":"花冠整朵入杯，80℃ 水焖 3 分钟。"}]',
 '[{"title":"冲泡","paras":["水温 80℃，焖 3 分钟，可续水两次。"]}]',
 'on_sale', 72),

(1010, 1, '安神局', 103, '酸枣仁百合茶 30 袋', '睡前一小时，温水焖 5 分钟',
 '酸枣仁配百合与茯苓，独立滤袋，睡前一小时温水焖 5 分钟。',
 128.00, 168.00, 148, 782, 4.80, 97, 98.30,
 0, '亚麻滤袋与木盘上的干草本',
 '[{"fileId":0,"alt":"亚麻滤袋与木盘上的干草本","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"30 袋一个月量","values":[{"name":"30 袋","priceDelta":0.00,"stock":108},{"name":"60 袋","priceDelta":100.00,"stock":40}]}]',
 '["睡眠浅","回头客多"]',
 '[{"name":"入睡快","count":58,"sentiment":"positive"},{"name":"口味淡","count":21,"sentiment":"neutral"}]',
 '[{"constitution":"阴虚质","line":"入睡难、易醒","score":80},{"constitution":"气郁质","line":"思虑重难入睡","score":66}]',
 0, '浙江 杭州', 36,
 '[{"label":"净含量","value":"30 袋"},{"label":"配料","value":"酸枣仁、百合、茯苓"},{"label":"冲泡","value":"温水焖 5 分钟"},{"label":"保质期","value":"18 个月"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"48 小时内出库"}]',
 '[{"title":"睡前一小时","body":"固定时间饮用，形成入睡仪式。"}]',
 '[{"title":"用法","paras":["睡前一小时，一袋温水焖 5 分钟。"]}]',
 'on_sale', 70),

(1011, 1, '宁原', 111, '中宁枸杞 268g × 3 罐 家庭装', '一罐厨房，一罐办公室',
 '同款中宁头茬大果三罐装，开封后冷藏并在 60 天内食用完毕。',
 219.00, 297.00, 96, 640, 4.70, 87, 97.80,
 0, '玻璃罐装的干枸杞，深绿罐盖',
 '[{"fileId":0,"alt":"玻璃罐装的干枸杞，深绿罐盖","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"3 罐装更划算","values":[{"name":"默认规格","priceDelta":0.00,"stock":96}]}]',
 '["囤货装","包邮"]',
 '[{"name":"囤货划算","count":47,"sentiment":"positive"}]',
 '[{"constitution":"气虚质","line":"全家日常干嚼","score":70}]',
 1, '宁夏 中宁', 36,
 '[{"label":"净含量","value":"268 g × 3 罐"},{"label":"原料产地","value":"宁夏中宁"},{"label":"保质期","value":"12 个月"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"产地仓发货","line":"48 小时内出库"}]',
 '[{"title":"家庭装","body":"一罐厨房，一罐办公室，一罐备用。"}]',
 '[{"title":"存放提醒","paras":["开封后冷藏并在 60 天内食用完毕，避免吸潮结块。"]}]',
 'on_sale', 68),

(1012, 1, '关药行', 112, '长白山黄芪片 200g', '斜切薄片，豆香明显',
 '长白山产地斜切薄片，豆香明显，可煎煮可焖泡。',
 88.00, 118.00, 310, 1421, 4.60, 176, 96.90,
 0, '中药材与青瓷茶器摆放在石板台面上',
 '[{"fileId":0,"alt":"中药材与青瓷茶器摆放在石板台面上","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"200 g 约一个月量","values":[{"name":"200 g","priceDelta":0.00,"stock":250},{"name":"500 g","priceDelta":110.00,"stock":60}]}]',
 '["补气"]',
 '[{"name":"豆香明显","count":71,"sentiment":"positive"}]',
 '[{"constitution":"气虚质","line":"易出汗、说话短","score":82},{"constitution":"阳虚质","line":"畏寒乏力","score":64}]',
 0, '浙江 杭州', 36,
 '[{"label":"净含量","value":"200 g"},{"label":"产地","value":"吉林长白山"},{"label":"切制","value":"斜切薄片"},{"label":"保质期","value":"24 个月"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"48 小时内出库"}]',
 '[{"title":"豆香明显","body":"新货豆香清晰，久存香气会散。"}]',
 '[{"title":"用法","paras":["每次 10 g，煎煮 20 分钟或焖泡 30 分钟。"]}]',
 'on_sale', 66),

(1013, 1, '知微', 143, '知微 指夹式脉搏血氧仪 AX-1', '血氧与脉率同屏，3 秒读数',
 '血氧 ±2%、心率 ±3 次/分，3 秒读数，OLED 双行显示。',
 99.00, 139.00, 540, 2260, 4.50, 264, 96.20,
 0, '白色上臂式血压计与灰色袖带',
 '[{"fileId":0,"alt":"白色上臂式血压计与灰色袖带","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"规格","hint":"单机即可","values":[{"name":"默认规格","priceDelta":0.00,"stock":540}]}]',
 '["可连档案"]',
 '[{"name":"读数快","count":98,"sentiment":"positive"}]',
 '[{"constitution":"平和质","line":"日常血氧抽查","score":58}]',
 0, '浙江 杭州', 24,
 '[{"label":"测量精度","value":"血氧 ±2%，心率 ±3 次/分"},{"label":"显示","value":"OLED 双行"},{"label":"供电","value":"2 节 7 号电池"},{"label":"保修","value":"1 年主机保修"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"}]',
 '[{"title":"3 秒读数","body":"夹上即测，血氧与脉率同屏。"}]',
 '[{"title":"测量提醒","paras":["手指保持不动，指甲油与灰指甲会影响读数。"]}]',
 'on_sale', 64),

(1014, 1, '知微', 145, '知微 健康手表 S3 长辈版', '大字体、跌倒提醒、远程查看',
 '同 S3 硬件，改大字体界面并默认开启跌倒提醒与远程查看授权。',
 749.00, 949.00, 42, 268, 4.60, 54, 97.50,
 0, '石墨色表壳配玉绿表带的健康手表',
 '[{"fileId":0,"alt":"石墨色表壳配玉绿表带的健康手表","imageType":"main","width":null,"height":null,"sortOrder":1}]',
 '[{"name":"版本","hint":"长辈专用","values":[{"name":"长辈版（大字体）","priceDelta":0.00,"stock":42}]}]',
 '["长辈模式"]',
 '[{"name":"字体够大","count":41,"sentiment":"positive"},{"name":"跌倒提醒","count":33,"sentiment":"positive"}]',
 '[{"constitution":"平和质","line":"长者日常监测","score":62}]',
 0, '浙江 杭州', 24,
 '[{"label":"屏幕","value":"1.43 英寸 AMOLED，大字体界面"},{"label":"续航","value":"典型 7 天"},{"label":"防水","value":"5 ATM"},{"label":"连接","value":"蓝牙 5.2"},{"label":"保修","value":"1 年主机保修"}]',
 '[{"icon":"seal-check","title":"批次检验","line":"出厂报告随单可查"},{"icon":"truck","title":"自营仓发货","line":"满 199 元包邮，24 小时内出库"},{"icon":"first-aid","title":"跌倒提醒","line":"默认开启，可设紧急联系人"}]',
 '[{"title":"大字体","body":"界面字号加大，长辈不戴眼镜也能看清。"},{"title":"长辈可远程看","body":"授权后子女可查看记录，看不到其他健康数据。"}]',
 '[{"title":"授权说明","paras":["远程查看需长辈在手表中确认授权，可随时关闭。"]}]',
 'on_sale', 62);

-- -------------------------------------------------------------
-- PRODUCT_SKU：21 行
--   uk_sku_code 全局唯一；最低价 SKU 的 sku_code 必须等于前端 product id（R12 素材映射键）。
--   spec_path_json 按**组名升序**排列，spec_combo_key 与之一致（组名:值 用 | 连接）。
--   单规格商品也必须有一条 spec_text='默认规格' 的 SKU（DDL 业务约束）。
-- -------------------------------------------------------------
INSERT INTO PRODUCT_SKU (id, product_id, sku_code, sku_name, spec_text, spec_path_json,
                         spec_combo_key, price, market_price, stock, sales, weight_gram, status) VALUES
(10011, 1001, 'sku-chenpu', '陈皮普洱 250g 罐装', '250g 罐装', '["规格:250g 罐装"]',
 '规格:250g 罐装', 268.00, 368.00, 120, 210, 250, 'on_sale'),
(10012, 1001, 'sku-chenpu-gift', '陈皮普洱 礼盒 250g × 2', '礼盒 250g × 2', '["规格:礼盒 250g × 2"]',
 '规格:礼盒 250g × 2', 356.00, 468.00, 66, 116, 500, 'on_sale'),

(10021, 1002, 'sku-goji', '中宁枸杞 268g 单罐', '268g 单罐', '["规格:268g 单罐"]',
 '规格:268g 单罐', 79.90, 99.00, 640, 2841, 268, 'on_sale'),

(10031, 1003, 'sku-footbath', '艾草生姜足浴包 30 袋', '30 袋', '["规格:30 袋"]',
 '规格:30 袋', 118.00, 158.00, 260, 1380, 900, 'on_sale'),
(10032, 1003, 'sku-footbath-60', '艾草生姜足浴包 60 袋季卡', '60 袋季卡', '["规格:60 袋季卡"]',
 '规格:60 袋季卡', 214.00, 288.00, 60, 180, 1800, 'on_sale'),

(10041, 1004, 'sku-reishi', '灵芝孢子粉 60 袋', '60 袋', '["规格:60 袋"]',
 '规格:60 袋', 468.00, 598.00, 54, 320, 180, 'on_sale'),
(10042, 1004, 'sku-reishi-90', '灵芝孢子粉 90 袋', '90 袋', '["规格:90 袋"]',
 '规格:90 袋', 636.00, 798.00, 20, 92, 270, 'on_sale'),

(10051, 1005, 'sku-bp', '血压计 BP-320 标准版', '标准版', '["版本:标准版"]',
 '版本:标准版', 299.00, 399.00, 101, 1680, 420, 'on_sale'),
(10052, 1005, 'sku-bp-pro', '血压计 BP-320 医护版', '医护版（含云端报表）', '["版本:医护版（含云端报表）"]',
 '版本:医护版（含云端报表）', 599.00, 699.00, 42, 224, 460, 'on_sale'),

(10061, 1006, 'sku-scale', '体脂秤 S2', '默认规格', '["规格:默认规格"]',
 '规格:默认规格', 199.00, 259.00, 512, 3120, 1200, 'on_sale'),

(10071, 1007, 'sku-watch', '健康手表 S3 标准版', '标准版', '["版本:标准版"]',
 '版本:标准版', 899.00, 1099.00, 40, 660, 45, 'on_sale'),
(10072, 1007, 'sku-watch-pro', '健康手表 S3 医护版', '医护版（含云端报表）', '["版本:医护版（含云端报表）"]',
 '版本:医护版（含云端报表）', 1199.00, 1399.00, 18, 98, 45, 'on_sale'),

(10081, 1008, 'sku-chenpu-sample', '陈皮普洱 试饮装 6 泡', '默认规格', '["规格:默认规格"]',
 '规格:默认规格', 68.00, 88.00, 420, 1204, 45, 'on_sale'),

(10091, 1009, 'sku-meigui', '玫瑰花冠茶 40g 罐装', '默认规格', '["规格:默认规格"]',
 '规格:默认规格', 59.00, 79.00, 260, 963, 40, 'on_sale'),

(10101, 1010, 'sku-suanzaoren', '酸枣仁百合茶 30 袋', '30 袋', '["规格:30 袋"]',
 '规格:30 袋', 128.00, 168.00, 108, 700, 300, 'on_sale'),
(10102, 1010, 'sku-suanzaoren-60', '酸枣仁百合茶 60 袋', '60 袋', '["规格:60 袋"]',
 '规格:60 袋', 228.00, 288.00, 40, 82, 600, 'on_sale'),

(10111, 1011, 'sku-goji-family', '中宁枸杞 268g × 3 罐 家庭装', '默认规格', '["规格:默认规格"]',
 '规格:默认规格', 219.00, 297.00, 96, 640, 804, 'on_sale'),

(10121, 1012, 'sku-huangqi', '长白山黄芪片 200g', '200 g', '["规格:200 g"]',
 '规格:200 g', 88.00, 118.00, 250, 1300, 200, 'on_sale'),
(10122, 1012, 'sku-huangqi-500', '长白山黄芪片 500g', '500 g', '["规格:500 g"]',
 '规格:500 g', 198.00, 258.00, 60, 121, 500, 'on_sale'),

(10131, 1013, 'sku-oximeter', '指夹式脉搏血氧仪 AX-1', '默认规格', '["规格:默认规格"]',
 '规格:默认规格', 99.00, 139.00, 540, 2260, 60, 'on_sale'),

(10141, 1014, 'sku-watch-elder', '健康手表 S3 长辈版', '长辈版（大字体）', '["版本:长辈版（大字体）"]',
 '版本:长辈版（大字体）', 749.00, 949.00, 42, 268, 45, 'on_sale');

COMMIT;

-- =============================================================
-- 自检（执行后可手动跑一遍，两条都必须为空集）:
--   SELECT id, price FROM PRODUCT p
--    WHERE price <> (SELECT MIN(price) FROM PRODUCT_SKU s WHERE s.product_id = p.id AND s.status='on_sale');
--   SELECT id, stock FROM PRODUCT p
--    WHERE stock <> (SELECT COALESCE(SUM(stock),0) FROM PRODUCT_SKU s WHERE s.product_id = p.id);
-- 前端素材映射靠「最低价 SKU 的 sku_code 等于前端 product id」（R12），所以调价时必须确认
-- 最低价那行仍是 sku_code ∈ {sku-chenpu, sku-goji, sku-footbath, sku-reishi, sku-bp, sku-scale,
-- sku-watch, sku-chenpu-sample, sku-meigui, sku-suanzaoren, sku-goji-family, sku-huangqi,
-- sku-oximeter, sku-watch-elder} 的那条；改错了列表页图片会整片落到兜底图。
-- =============================================================
