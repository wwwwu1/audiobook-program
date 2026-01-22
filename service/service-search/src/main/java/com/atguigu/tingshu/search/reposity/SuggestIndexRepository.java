package com.atguigu.tingshu.search.reposity;

import com.atguigu.tingshu.model.search.SuggestIndex;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

//进行自动搜索匹配的操作
public interface SuggestIndexRepository
        extends ElasticsearchRepository<SuggestIndex, String> {
}