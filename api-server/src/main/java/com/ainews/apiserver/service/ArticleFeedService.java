package com.ainews.apiserver.service;

import com.ainews.common.dto.ArticleDetailVO;
import com.ainews.common.dto.ArticleFeedVO;
import com.ainews.common.dto.ContentBlock;
import com.ainews.common.mapper.ArticleMapper;
import com.ainews.common.mapper.FeedSourceMapper;
import com.ainews.common.util.HtmlStructurer;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 资讯流服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleFeedService {

    private final ArticleMapper articleMapper;
    private final FeedSourceMapper feedSourceMapper;
    private final HtmlStructurer htmlStructurer;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 分页查询资讯流。
     *
     * 缓存策略: 仅第一页(page=1)进缓存, 缓存 5 分钟(TTL 在 RedisCacheConfig 配置)。
     * 通过 condition 限定只缓存首页, unless 防止缓存空结果性能黑洞。
     */
    @Cacheable(
            cacheNames = "articleFeed",
            key = "'feed:page:' + #page + ':size:' + #size + ':cat:' + (#category != null ? #category : '')",
            condition = "#page == 1",
            unless = "#result == null")
    public IPage<ArticleFeedVO> getFeed(long page, long size, String category) {
        log.info("查询资讯流(未命中缓存): page={}, size={}, category={}", page, size, category);
        Page<ArticleFeedVO> pageReq = new Page<>(page, size);
        return articleMapper.selectArticleFeed(pageReq, category);
    }

    /**
     * 获取所有可用分类。
     */
    public List<String> getCategories() {
        return feedSourceMapper.selectDistinctCategories();
    }

    /**
     * 文章详情。
     * 缓存 5 分钟; 不存在返回 null(unless 不缓存空值)。
     */
    @Cacheable(cacheNames = "articleDetail", key = "'detail:' + #id", unless = "#result == null")
    public ArticleDetailVO getDetail(Long id) {
        log.info("查询文章详情(未命中缓存): id={}", id);
        ArticleDetailVO detail = articleMapper.selectArticleDetail(id);
        if (detail != null) {
            fillContentBlocksIfAbsent(detail);
        }
        return detail;
    }

    /**
     * 历史文章兜底: 入库时 content_blocks 为空(如早期全文型源未结构化)的文章,
     * 用 content 现场结构化, 让详情页走统一的结构化排版而非原始 HTML 兜底。
     * 结构化结果随 VO 进缓存, 不会每次请求重复计算; 失败则保持为空, 前端回退到 content。
     */
    private void fillContentBlocksIfAbsent(ArticleDetailVO detail) {
        if (detail.getContentBlocks() != null && !detail.getContentBlocks().isBlank()) {
            return;
        }
        String content = detail.getContent();
        if (content == null || content.isBlank()) {
            return;
        }
        try {
            List<ContentBlock> blocks = htmlStructurer.structureHtml(content, detail.getOriginalUrl());
            if (blocks != null && !blocks.isEmpty()) {
                detail.setContentBlocks(objectMapper.writeValueAsString(blocks));
            }
        } catch (Exception e) {
            log.warn("详情现场结构化失败 id={}, 原因: {}", detail.getId(), e.getMessage());
        }
    }
}
