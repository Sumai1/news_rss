package com.ainews.common.mapper;

import com.ainews.common.entity.FeedSource;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface FeedSourceMapper extends BaseMapper<FeedSource> {

    @Select("SELECT DISTINCT category FROM feed_source WHERE category IS NOT NULL AND category != ''")
    List<String> selectDistinctCategories();
}
