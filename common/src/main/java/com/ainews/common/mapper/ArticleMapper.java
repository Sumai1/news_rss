package com.ainews.common.mapper;

import com.ainews.common.dto.ArticleDetailVO;
import com.ainews.common.dto.ArticleFeedVO;
import com.ainews.common.entity.Article;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ArticleMapper extends BaseMapper<Article> {

    /**
     * 分页查询资讯流。
     * 按 publish_time 倒序, 联表取来源名。
     */
    IPage<ArticleFeedVO> selectArticleFeed(Page<ArticleFeedVO> page, @Param("category") String category);

    /**
     * 查询单篇文章详情(正文 + 来源)。
     */
    ArticleDetailVO selectArticleDetail(@Param("id") Long id);
}
