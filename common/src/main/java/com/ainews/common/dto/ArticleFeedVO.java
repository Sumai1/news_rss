package com.ainews.common.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 资讯流返回给前端的视图对象。
 */
@Data
public class ArticleFeedVO {

    private Long id;

    private String title;

    private String originalUrl;

    private String sourceName;

    private LocalDateTime publishTime;

    /** 正文摘要(前200字) */
    private String summary;
}
