package com.ainews.common.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文章详情视图对象。
 */
@Data
public class ArticleDetailVO {

    private Long id;

    private String title;

    /** 正文(HTML) */
    private String content;

    /** 结构化正文块(JSON 字符串, 前端解析后自行排版) */
    private String contentBlocks;

    private String originalUrl;

    private String sourceName;

    private LocalDateTime publishTime;
}
