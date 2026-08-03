package com.ainews.crawler.service;

import com.ainews.common.dto.ContentBlock;
import com.ainews.common.entity.Article;
import com.ainews.common.entity.FeedSource;
import com.ainews.common.mapper.ArticleMapper;
import com.ainews.common.mapper.FeedSourceMapper;
import com.ainews.crawler.util.ContentExtractor;
import com.ainews.crawler.util.GoogleNewsUrlDecoder;
import com.ainews.crawler.util.RssParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.PreDestroy;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 爬虫定时抓取服务。
 *
 * 流程:
 *  1. 读取所有订阅源
 *  2. 逐个解析 RSS
 *  3. 用布隆过滤器对 original_url 做毫秒级去重
 *  4. 新文章入库(唯一索引兜底)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CrawlerService {

    private final FeedSourceMapper feedSourceMapper;
    private final ArticleMapper articleMapper;
    private final RssParser rssParser;
    private final ContentExtractor contentExtractor;
    private final RBloomFilter<String> urlBloomFilter;
    private final RedissonClient redissonClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** RSS 正文短于此长度则视为摘要型, 去抓原文网页 */
    private static final int FULLTEXT_MIN_LEN = 500;

    /** api-server 首页资讯流缓存 key 前缀(与 RedisCacheConfig 的 cacheName 一致)。 */
    private static final String FEED_CACHE_PATTERN = "articleFeed::*";

    /** 源级并发度: 同时抓取的订阅源数量。默认 6, 可配置。 */
    @Value("${crawler.concurrency:6}")
    private int concurrency;

    /** 抓取线程池, 按源并发; 懒初始化, 单轮抓取内复用。 */
    private ExecutorService crawlPool;

    /** 懒初始化线程池(并发度在 Bean 属性注入后才可用)。 */
    private synchronized ExecutorService pool() {
        if (crawlPool == null) {
            int n = concurrency > 0 ? concurrency : 6;
            ThreadFactory tf = new ThreadFactory() {
                private final AtomicInteger seq = new AtomicInteger(1);
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "crawl-" + seq.getAndIncrement());
                    t.setDaemon(true);
                    return t;
                }
            };
            crawlPool = Executors.newFixedThreadPool(n, tf);
            log.info("抓取线程池初始化: 并发度={}", n);
        }
        return crawlPool;
    }

    @PreDestroy
    public void shutdown() {
        if (crawlPool != null) {
            crawlPool.shutdownNow();
        }
    }

    /**
     * 定时抓取: 每 10 分钟执行一次。
     * fixedDelay: 上一次执行结束后再计时, 避免任务堆积。
     *
     * 源级并发: 各订阅源相互独立(网络 IO 为主), 用线程池并发抓取;
     * 单个源内部仍串行处理其文章, 避免对同一站点产生突发请求。
     * 依赖组件(布隆过滤器/Mapper/ObjectMapper/无状态工具)均线程安全。
     */
    @Scheduled(fixedDelayString = "${crawler.fixed-delay:600000}", initialDelay = 5000)
    public void scheduledCrawl() {
        log.info("===== 定时抓取任务开始 =====");
        List<FeedSource> sources = feedSourceMapper.selectList(null);
        if (sources == null || sources.isEmpty()) {
            log.warn("没有可用的订阅源");
            return;
        }

        long startMs = System.currentTimeMillis();
        ExecutorService pool = pool();
        List<Future<Integer>> futures = new java.util.ArrayList<>(sources.size());
        for (FeedSource source : sources) {
            Callable<Integer> task = () -> {
                try {
                    return crawlOneSource(source);
                } catch (Exception e) {
                    log.error("抓取订阅源失败: {} ({})", source.getSourceName(), source.getRssUrl(), e);
                    return 0;
                }
            };
            futures.add(pool.submit(task));
        }

        int total = 0;
        for (Future<Integer> f : futures) {
            try {
                total += f.get();
            } catch (Exception e) {
                log.error("抓取任务执行异常: {}", e.getMessage());
            }
        }
        long costSec = (System.currentTimeMillis() - startMs) / 1000;
        log.info("===== 定时抓取任务结束, 本轮新增 {} 篇, 耗时 {}s =====", total, costSec);

        // 有新增文章时主动失效 api-server 的资讯流首页缓存, 避免用户等到 5 分钟 TTL 才看到新内容。
        // 详情缓存(articleDetail::*)不受新增影响, 无需清理。
        if (total > 0) {
            evictFeedCache();
        }
    }

    /** 删除资讯流缓存键(articleFeed::*)。失败不影响抓取主流程, 缓存最终会随 TTL 自然过期。 */
    private void evictFeedCache() {
        try {
            long removed = redissonClient.getKeys().deleteByPattern("articleFeed::*");
            log.info("已清除资讯流缓存, 删除 {} 个 key", removed);
        } catch (Exception e) {
            log.warn("清除资讯流缓存失败(将由 TTL 兜底过期): {}", e.getMessage());
        }
    }

    private int crawlOneSource(FeedSource source) {
        List<RssParser.RssItem> items = rssParser.parse(source.getRssUrl());
        int saved = 0;
        for (RssParser.RssItem item : items) {
            if (saveIfAbsent(source, item)) {
                saved++;
            }
        }
        return saved;
    }

    /**
     * 去重 + 入库。
     * 布隆过滤器做毫秒级预判, DB 唯一索引做并发/误判兜底。
     *
     * @return true 表示这是一篇新文章
     */
    public boolean saveIfAbsent(FeedSource source, RssParser.RssItem item) {
        if (item.link().contains("news.google.com")) {
            String decodedUrl = GoogleNewsUrlDecoder.decodeUrl(item.link());
            if (decodedUrl != null && !decodedUrl.equals(item.link())) {
                log.info("Google News URL decoded: {} -> {}", item.link(), decodedUrl);
                item = new RssParser.RssItem(item.title(), decodedUrl, item.content(), item.publishTime());
            }
        }
        String url = item.link();

        // 1) 优先使用布隆过滤器判断是否存在；若 Redis 异常，降级使用数据库去重校验
        boolean exists = false;
        try {
            if (urlBloomFilter.contains(url)) {
                exists = true;
            }
        } catch (Exception e) {
            log.warn("布隆过滤器异常，降级使用数据库去重校验: {}", e.getMessage());
            exists = articleMapper.selectCount(
                    new QueryWrapper<Article>().eq("original_url", url)
            ) > 0;
        }

        if (exists) {
            return false;
        }

        Article article = new Article();
        article.setSourceId(source.getId());
        article.setTitle(truncate(item.title(), 500));
        article.setOriginalUrl(url);
        article.setContent(item.content());
        article.setContentBlocks(buildContentBlocks(item));
        article.setPublishTime(item.publishTime());

        try {
            articleMapper.insert(article);
        } catch (DuplicateKeyException e) {
            try {
                urlBloomFilter.add(url);
            } catch (Exception ex) {
                log.warn("降级写入布隆过滤器异常: {}", ex.getMessage());
            }
            log.debug("文章已存在(唯一索引拦截): {}", url);
            return false;
        }

        try {
            urlBloomFilter.add(url);
        } catch (Exception e) {
            log.warn("写入布隆过滤器异常: {}", e.getMessage());
        }
        log.info("新增文章 [{}] {}", article.getId(), article.getTitle());
        return true;
    }

    /**
     * 生成结构化正文(JSON)。
     * - RSS 已含全文(长度 >= 阈值): 直接结构化 RSS 内容, 不发网络请求;
     * - 摘要型 RSS: 抓原文网页抽取正文; 抓取失败则回退到 RSS 摘要的结构化结果。
     */
    private String buildContentBlocks(RssParser.RssItem item) {
        try {
            String rssHtml = item.content();
            List<ContentBlock> blocks;

            if (rssHtml != null && rssHtml.length() >= FULLTEXT_MIN_LEN) {
                blocks = contentExtractor.structureHtml(rssHtml, item.link());
            } else {
                blocks = contentExtractor.extract(item.link(), item.title());
                if (blocks.isEmpty()) {
                    blocks = contentExtractor.structureHtml(rssHtml, item.link());
                }
            }

            if (blocks == null || blocks.isEmpty()) {
                return null;
            }
            return objectMapper.writeValueAsString(blocks);
        } catch (Exception e) {
            log.warn("构建结构化正文失败: {}, 原因: {}", item.link(), e.getMessage());
            return null;
        }
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() > max ? s.substring(0, max) : s;
    }
}
