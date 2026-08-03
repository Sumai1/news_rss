package com.ainews.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 核心资讯
 */
@Data
@TableName("article")
public class Article {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 订阅源ID */
    private Long sourceId;

    /** 标题 */
    private String title;

    /** 原文链接(唯一) */
    private String originalUrl;

    /** 正文 */
    private String content;

    /** 结构化正文(JSON 块数组), 站内自定义排版展示用 */
    private String contentBlocks;

    /** 发布时间 */
    private LocalDateTime publishTime;

    /** 入库时间 */
    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;
}
