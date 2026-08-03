package com.ainews.crawler.config;

import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 布隆过滤器配置。
 * 用于对 article.original_url 做毫秒级去重。
 *
 * 自愈机制: 若 Redis 被 FLUSHALL 或布隆过滤器配置被外部修改,
 * 启动时会自动删除残留 key 并重新初始化, 避免 "Bloom filter config has been changed" 错误。
 */
@Slf4j
@Configuration
public class BloomFilterConfig {

    public static final String URL_BLOOM_FILTER = "article:url:bloom";

    private static final long EXPECTED_INSERTIONS = 1_000_000L;
    private static final double FALSE_PROBABILITY = 0.001;

    /**
     * 初始化布隆过滤器。
     * 预期元素 100 万, 误判率 0.1%。
     * tryInit 幂等: 已存在且参数一致则不会重复初始化。
     * 若已存在但参数不一致, 则删除后重建(数据丢失可接受, 因为 DB 唯一索引兜底)。
     */
    @Bean
    public RBloomFilter<String> urlBloomFilter(RedissonClient redissonClient) {
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter(URL_BLOOM_FILTER);
        boolean initialized = bloomFilter.tryInit(EXPECTED_INSERTIONS, FALSE_PROBABILITY);
        if (initialized) {
            log.info("布隆过滤器初始化成功: expectedInsertions={}, falseProbability={}",
                    EXPECTED_INSERTIONS, FALSE_PROBABILITY);
        } else {
            // tryInit 返回 false 说明已存在; 尝试验证配置是否一致
            try {
                bloomFilter.contains("__health_check__");
                log.info("布隆过滤器已存在且配置一致, 复用现有实例");
            } catch (Exception e) {
                log.warn("布隆过滤器配置不一致, 将删除并重建: {}", e.getMessage());
                bloomFilter.delete();
                bloomFilter = redissonClient.getBloomFilter(URL_BLOOM_FILTER);
                bloomFilter.tryInit(EXPECTED_INSERTIONS, FALSE_PROBABILITY);
                log.info("布隆过滤器重建完成");
            }
        }
        return bloomFilter;
    }
}
