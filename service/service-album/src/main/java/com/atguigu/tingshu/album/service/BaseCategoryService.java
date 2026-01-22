package com.atguigu.tingshu.album.service;

import com.alibaba.fastjson.JSONObject;
import com.atguigu.tingshu.model.album.BaseAttribute;
import com.atguigu.tingshu.model.album.BaseCategory1;
import com.atguigu.tingshu.model.album.BaseCategory3;
import com.atguigu.tingshu.model.album.BaseCategoryView;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Map;

public interface BaseCategoryService extends IService<BaseCategory1> {

    List<JSONObject> getBaseCategoryList();

    List<JSONObject> getBaseCategoryList2();

    List<BaseAttribute> findAttributeByCategory1Id(Long category1Id);

    BaseCategoryView getCategoryView(Long category3Id);

    List<BaseCategory3> findTopBaseCategory3(Long category1Id);

    JSONObject getAllCategoryList(Long category1Id);

    List<BaseCategory1> findAllCategory1();
}
