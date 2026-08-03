package com.ainews.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订阅源
 */
@Data
@TableName("feed_source")
public class FeedSource {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 订阅源名称 */
    private String sourceName;

    /** RSS 链接 */
    private String rssUrl;

    /** 分类 */
    private String category;

    /** 权重(越大越优先) */
    private Integer weight;

    private LocalDateTime createTime;
}
