package com.ainews.common.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 结构化正文块。
 * 抽取后的正文被拆成有序的块列表, 前端按 type 自行排版, 不依赖原站样式。
 *
 * type 取值:
 *   heading   - 标题(level 表示层级 1~3)
 *   paragraph - 段落(text)
 *   image     - 图片(src, 可选 text 作为图注)
 *   quote     - 引用(text)
 *   code      - 代码块(text)
 *   list      - 列表项(text)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContentBlock implements Serializable {

    private String type;

    /** 文本内容(纯文本, 已去标签) */
    private String text;

    /** 图片地址(type=image 时有效) */
    private String src;

    /** 标题层级(type=heading 时有效) */
    private Integer level;
}
