package com.atguigu.tingshu.album.service.impl;

import com.alibaba.fastjson.JSONObject;
import com.atguigu.tingshu.album.mapper.*;
import com.atguigu.tingshu.album.service.BaseCategoryService;
import com.atguigu.tingshu.model.album.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.bouncycastle.asn1.x509.V2Form;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@SuppressWarnings({"all"})
public class BaseCategoryServiceImpl extends ServiceImpl<BaseCategory1Mapper, BaseCategory1> implements BaseCategoryService {

    @Autowired
    private BaseCategory1Mapper baseCategory1Mapper;

    @Autowired
    private BaseCategory2Mapper baseCategory2Mapper;

    @Autowired
    private BaseCategory3Mapper baseCategory3Mapper;


    @Autowired
    private BaseCategoryViewMapper baseCategoryViewMapper;

    @Autowired
    private BaseAttributeMapper baseAttributeMapper;


    //进行查询所有分类级别的操作
    @Override
    public List<JSONObject> getBaseCategoryList() {
        //1 创建list集合用于封装最终数据
        List<JSONObject> finalList = new ArrayList<>();
        //2 查询视图把所有分类查询出来,查询到的是所有数据，有重复的，需要进行筛选和匹配前端返回所需要的数据操作
        List<BaseCategoryView> baseCategoryList = baseCategoryViewMapper.selectList(null);
        //3 封装所有一级分类
        //把从视图里面查询所有分类集合，根据一级分类id进行分组操作
        // stream流：使用流来进行筛选分组的操作
        // key：分组字段，一级分类id
        // value：集合，每组所有数据集合
        Map<Long, List<BaseCategoryView>> map = baseCategoryList.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory1Id));
        //集合大部分是用来遍历和return的，通过遍历来获取数据，并一一封装给jsonlist
        map.forEach((k, v) -> {
            //一级分类id
            Long category1Id = k;
            //每个一级分类下面所有数据集合
            List<BaseCategoryView> Category1List = v;
            //进行将数据封装给jsonObject的操作
            JSONObject jsonObject1 = new JSONObject();
            jsonObject1.put("categoryId", category1Id);
            jsonObject1.put("categoryName", Category1List.get(0).getCategory1Name());
            //获取所有二级分类种类的操作
            Map<Long, List<BaseCategoryView>> map1 = Category1List.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory2Id));
            //封装一个容器用来存储1级标题下的二级标题信息
            List<JSONObject> list2 = new ArrayList<>();
            //对map集合进行遍历筛选的操作
            map1.forEach((k2, v2) -> {
                Long category2Id = k2;
                //每个二级分类下面所有数据集合
                List<BaseCategoryView> Category2List = v2;
                JSONObject jsonObject2 = new JSONObject();
                jsonObject2.put("categoryId", category2Id);
                jsonObject2.put("categoryName", Category2List.get(0).getCategory2Name());
                //封装一个容器用来存储2级标题下的3级标题信息

                List<JSONObject> list3 = Category2List.stream().map(
                        baseCategoryView -> {
                            JSONObject category3 = new JSONObject();
                            category3.put("categoryId", baseCategoryView.getCategory3Id());
                            category3.put("categoryName", baseCategoryView.getCategory3Name());
                            return category3;
                        }).collect(Collectors.toList());
                //三级放到每个二级分类中
                jsonObject2.put("categoryChild", list3);

                list2.add(jsonObject2);
            });
            jsonObject1.put("categoryChild", list2);

            finalList.add(jsonObject1);
        });

        return finalList;
    }

    public List<JSONObject> getBaseCategoryList2() {
        //JSONObject是map集合接口的实现类，是用来封装数据de
        List<JSONObject> list = new ArrayList<>();
        //调用view的视图sql进行操作，来获取所有的重复的数据
        List<BaseCategoryView> baseCategoryList = baseCategoryViewMapper.selectList(null);
        //通过stram流来进行将其数据进行分组来获取筛选获取一级标题
        Map<Long, List<BaseCategoryView>> map = baseCategoryList.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory1Id));

//封装一个容器用来存储1级标题下的二级标题信息
        List<JSONObject> list2 = new ArrayList<>();
        //对获取到的数据进行map集合进行遍历取值
        map.forEach((k, v) -> {
            JSONObject jsonObject = new JSONObject();
            JSONObject jsonObject1 = jsonObject;
            jsonObject1.put("categoryID", k);
            jsonObject1.put("categoryName", v.get(0).getCategory1Name());

            Map<Long, List<BaseCategoryView>> map1 = v.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory2Id));

            map1.forEach((k2, v2) -> {
                JSONObject jsonObject2 = new JSONObject();
                jsonObject2.put("categoryID", k2);
                jsonObject2.put("categoryName", v2.get(0).getCategory2Name());
                list2.add(jsonObject2);
            });
            jsonObject1.put("categoryChild", list2);

            list.add(jsonObject1);

        });
        //将风转后的数据传递给list集合
        return list;
    }

    @Override
    public List<BaseAttribute> findAttributeByCategory1Id(Long category1Id) {
        return baseAttributeMapper.findAttributeByCategory1Id(category1Id);
    }

    @Override
    public BaseCategoryView getCategoryView(Long category3Id) {
        BaseCategoryView baseCategoryView = baseCategoryViewMapper.selectById(category3Id);
        return baseCategoryView;
    }

    //根据一级分类id 获取下面的前7个置顶三级分类数据
    @Override
    public List<BaseCategory3> findTopBaseCategory3(Long category1Id) {
          /*#根据一级分类id 获取下面的前7个置顶三级分类数据
    # 根据一级分类id查询二级分类
    select bc.id as category2Id  from base_category2 bc
                        where bc.category1_id= 1;
    */
        LambdaQueryWrapper<BaseCategory2> queryWrapper2 = new LambdaQueryWrapper<>();
        queryWrapper2.eq(BaseCategory2::getCategory1Id, category1Id);
        List<BaseCategory2> baseCategory2List = baseCategory2Mapper.selectList(queryWrapper2);
        List<Long> category2IdList = baseCategory2List.stream().map(BaseCategory2::getId).collect(Collectors.toList());

        //获取所有二级分类id集合  List<Long>  [101,102,103]
        /*
    # 根据二级分类id查询三级分类数据
    # 前7个置顶
    select * from base_category3 bca
    where bca.category2_id in (101,102,103)
    and bca.is_top=1
    limit 7
    */
        LambdaQueryWrapper<BaseCategory3> queryWrapper3 = new LambdaQueryWrapper<>();

        queryWrapper3.in(BaseCategory3::getCategory2Id,category2IdList);
        queryWrapper3.eq(BaseCategory3::getIsTop,1);
        //拼接最后一个的sql语句，只查询前7个置顶的top数据
        queryWrapper3.last(" limit 7 ");
        List<BaseCategory3> baseCategory3List = baseCategory3Mapper.selectList(queryWrapper3);
        return baseCategory3List;
    }

    //根据1级标签获取2级和3级的标签的所有姓名和id
    @Override
    public JSONObject getAllCategoryList(Long category1Id) {
        //1 根据一级分类id获取一级分类数据
        BaseCategory1 baseCategory1 = baseCategory1Mapper.selectById(category1Id);
        //2 把一级分类数据进行封装，封装到JSONObject里面
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("categoryId", category1Id);
        jsonObject.put("categoryName", baseCategory1.getName());
        //jsonObject1.put("categoryChild")
        //3 根据一级分类id查询下面所有二级和三级数据（查询视图）
        //SELECT * FROM base_category_view bc WHERE bc.category1_id=1
        LambdaQueryWrapper<BaseCategoryView> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(BaseCategoryView::getCategory1Id, category1Id);
        List<BaseCategoryView> baseCategoryViewList = baseCategoryViewMapper.selectList(wrapper);
        //4 封装二级分类
        // 把查询出来所有二级和三级分类数据，根据二级分类id进行分组
        //map的key是Category2Id，value是每组数据集合
        Map<Long, List<BaseCategoryView>> category2map = baseCategoryViewList.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory2Id));
        //遍历封装map
        List<JSONObject> list2 = new ArrayList<>();
        category2map.forEach(
                (k,v)->{
                    Long category2Id = k;
                    List<BaseCategoryView> category2List = v;
                    //封装二级分类
                    JSONObject jsonObject2 = new JSONObject();
                    jsonObject2.put("categoryId", category2Id);
                    jsonObject2.put("categoryName",category2List.get(0).getCategory2Name());
                    //5 封装三级分类
                    //category2List就是每个二级里面三级数据
                    // List<BaseCategoryView> -- List<JSONObject>
                    List<JSONObject> list3 = category2List.stream().map(
                            baseCategoryView -> {
                                JSONObject category3 = new JSONObject();
                                category3.put("categoryId", baseCategoryView.getCategory3Id());
                                category3.put("categoryName", baseCategoryView.getCategory3Name());
                                return category3;
                            }).collect(Collectors.toList());
                    //把三级分类集合放到每个二级分类里面
                    jsonObject2.put("categoryChild", list3);
                    //把多个二级分类放到集合
                    list2.add(jsonObject2);
                });
        //把二级集合放到一级分类里面
        jsonObject.put("categoryChild", list2);
        return jsonObject;
    }
//查询所有1级分类的数据信息
    @Override
    public List<BaseCategory1> findAllCategory1() {
        List<BaseCategory1> baseCategory1s = baseCategory1Mapper.selectList(null);

        return baseCategory1s;
    }
}
