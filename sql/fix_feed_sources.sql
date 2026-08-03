-- =============================================================
-- RSS 源修复脚本 (增量)
-- 背景: rssforever.com 已退化为 HTML 落地页(非 RSS), feedx 澎湃源停更。
-- 方案: 失效源改走项目自建 rsshub 容器(crawler 可经容器网络访问 rsshub:12006);
--       上游封禁 rsshub 或当前 rsshub 版本不支持的源直接删除。
-- 执行: docker exec -i ai-news-mysql mysql -uroot -proot123456 ai_news_db < sql/fix_feed_sources.sql
-- =============================================================

-- 1) 删除无法恢复的源
--    16/17 澎湃人物·镜相: 上游 m.thepaper.cn 对 rsshub 返回 403
--    18/19 冰点周刊·剥洋葱: 微信公众号 msghistory 路由当前 rsshub 版本不支持
DELETE FROM feed_source WHERE id IN (16, 17, 18, 19);

-- 2) 替换可恢复的源 -> 自建 rsshub
-- 20 网易看客(微信图文栏目已失效) -> 知乎日报
--    注: 当前 rsshub 版本 /163 路由族整体损坏(TypeError), 改用稳定的知乎日报
UPDATE feed_source
SET source_name = '知乎日报',
    rss_url     = 'http://rsshub:12006/zhihu/daily',
    category    = '知识'
WHERE id = 20;

-- 21 南方周末
UPDATE feed_source
SET rss_url = 'http://rsshub:12006/infzm/2'
WHERE id = 21;

-- 24 澎湃新闻(feedx 停更) -> rsshub 首页头条
UPDATE feed_source
SET rss_url = 'http://rsshub:12006/thepaper/featured'
WHERE id = 24;

-- 25 财联社
UPDATE feed_source
SET rss_url = 'http://rsshub:12006/cls/telegraph'
WHERE id = 25;

-- 26 华尔街见闻
UPDATE feed_source
SET rss_url = 'http://rsshub:12006/wallstreetcn/news'
WHERE id = 26;

-- 27 新浪新闻 -> 滚动新闻
UPDATE feed_source
SET rss_url = 'http://rsshub:12006/sina/rollnews'
WHERE id = 27;
