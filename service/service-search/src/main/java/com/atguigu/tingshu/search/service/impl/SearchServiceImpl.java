package com.atguigu.tingshu.search.service.impl;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.NestedQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.TermsQueryField;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.CompletionSuggest;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.HitsMetadata;
import co.elastic.clients.elasticsearch.core.search.Suggestion;
import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.CategoryFeignClient;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.PinYinUtils;
import com.atguigu.tingshu.model.album.*;
import com.atguigu.tingshu.model.search.AlbumInfoIndex;
import com.atguigu.tingshu.model.search.AttributeValueIndex;
import com.atguigu.tingshu.model.search.SuggestIndex;
import com.atguigu.tingshu.query.search.AlbumIndexQuery;
import com.atguigu.tingshu.search.reposity.AlbumIndexRepository;
import com.atguigu.tingshu.search.reposity.SuggestIndexRepository;
import com.atguigu.tingshu.search.service.SearchService;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.search.AlbumInfoIndexVo;
import com.atguigu.tingshu.vo.search.AlbumSearchResponseVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.elasticsearch.core.suggest.Completion;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.stream.Collectors;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class SearchServiceImpl implements SearchService {
    @Autowired
    private AlbumIndexRepository albumIndexRepository;

    @Autowired
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Autowired
    private CategoryFeignClient categoryFeignClient;

    @Autowired
    private UserInfoFeignClient userInfoFeignClient;

    @Autowired
    private ElasticsearchClient elasticsearchClient;

    @Autowired
    private SuggestIndexRepository suggestIndexRepository;

    @Autowired
    private RedisTemplate redisTemplate;;

    //进行上架专辑的操作
    @Override
    public void upperAlbum(Long albumId) {
//找到 AlbumInfoIndex需要专辑上架数据，设置到对象里面
        //创建多个远程调用接口
        //1 根据专辑id获取专辑信息
        Result<AlbumInfo> albumInfoResult = albumInfoFeignClient.getAlbumInfoById(albumId);
        AlbumInfo albumInfo = albumInfoResult.getData();
        //非空判断
        Assert.notNull(albumInfo, "专辑数据为空");
        //2 根据三级分类id获取一级和二级
        Result<BaseCategoryView> categoryView = categoryFeignClient.getCategoryView(albumInfo.getCategory3Id());
        BaseCategoryView baseCategoryView = categoryView.getData();
        //判断非空
        Assert.notNull(baseCategoryView, "分类数据为空");
        //3 根据专辑id获取标签名称和标签值
        Result<List<AlbumAttributeValue>> listResult = albumInfoFeignClient.findAlbumAttributeValue(albumId);
        List<AlbumAttributeValue> albumAttributeValueList = listResult.getData();
        //4 根据用户id获取用户信息
        Result<UserInfoVo> userInfoVoResult = userInfoFeignClient.getUserInfoVo(albumInfo.getUserId());
        UserInfoVo userInfoVo = userInfoVoResult.getData();
        //5 根据专辑id获取四个统计数据
        Result result = albumInfoFeignClient.getAlbumStatVo(albumId);
        //6 把上面远程调用获取所有数据封装到albumInfoIndex对象里面
        //专辑基本数据
        AlbumInfoIndex albumInfoIndex = new AlbumInfoIndex();
        BeanUtils.copyProperties(albumInfo, albumInfoIndex);
        //  赋值分类数据
        albumInfoIndex.setCategory1Id(baseCategoryView.getCategory1Id());
        albumInfoIndex.setCategory2Id(baseCategoryView.getCategory2Id());
        albumInfoIndex.setCategory3Id(baseCategoryView.getCategory3Id());
//        赋值主播名称
        albumInfoIndex.setAnnouncerName("乌鸦嘴");
        //专辑属性数据
        if (!CollectionUtils.isEmpty(albumAttributeValueList)) {

            // List<AlbumAttributeValue> --  List<AttributeValueIndex>
            List<AttributeValueIndex> attributeValueIndices =
                    albumAttributeValueList.stream().map(albumAttributeValue -> {
                        AttributeValueIndex attributeValueIndex = new AttributeValueIndex();
                        BeanUtils.copyProperties(albumAttributeValue, attributeValueIndex);
                        return attributeValueIndex;
                    }).collect(Collectors.toList());
            albumInfoIndex.setAttributeValueIndexList(attributeValueIndices);
        }
        //TODO 为了测试方便，使用随机数，四个统计数据
        //更新统计量与得分，默认随机，方便测试
        int num1 = new Random().nextInt(1000);
        int num2 = new Random().nextInt(100);
        int num3 = new Random().nextInt(50);
        int num4 = new Random().nextInt(300);

        albumInfoIndex.setPlayStatNum(num1);
        albumInfoIndex.setSubscribeStatNum(num2);
        albumInfoIndex.setBuyStatNum(num3);
        albumInfoIndex.setCommentStatNum(num4);
        double hotScore = num1 * 0.2 + num2 * 0.3 + num3 * 0.4 + num4 * 0.1;
        //  设置热度排名
        albumInfoIndex.setHotScore(hotScore);
        //调用方法添加
        albumIndexRepository.save(albumInfoIndex);
        //  上架添加提词数据.
        //  创建对象 专辑标题提词
        SuggestIndex suggestIndex = new SuggestIndex();
        suggestIndex.setId(UUID.randomUUID().toString().replaceAll("-", ""));
        suggestIndex.setTitle(albumInfoIndex.getAlbumTitle());
        suggestIndex.setKeyword(new Completion(new String[]{albumInfoIndex.getAlbumTitle()}));
        //进行英语的匹配
        suggestIndex.setKeywordPinyin(new Completion(new String[]{PinYinUtils.toHanyuPinyin(albumInfoIndex.getAlbumTitle())}));
        //进行英语的首字母匹配
        suggestIndex.setKeywordSequence(new Completion(new String[]{PinYinUtils.getFirstLetter(albumInfoIndex.getAlbumTitle())}));
        //在进行补全操作的索引要新建一个
        this.suggestIndexRepository.save(suggestIndex);

    }

    //进行专辑的下架操作
    @Override
    public void lowerAlbum(Long albumId) {
        albumIndexRepository.deleteById(albumId);
    }


    //多线程优化多个远程调用
    //把多个远程调用的串行方式 修改为 并行
    //使用juc工具类CompletableFuture实现
    @Autowired
    private ThreadPoolExecutor threadPoolExecutor;

    public void upperAlbum1(Long albumId) {

        AlbumInfoIndex albumInfoIndex = new AlbumInfoIndex();

        //1 创建线程，根据专辑id获取专辑信息
        CompletableFuture<AlbumInfo> completableFutureAlbumInfo =
                CompletableFuture.supplyAsync(() -> {
                    //远程调用
                    Result<AlbumInfo> albumInfoResult = albumInfoFeignClient.getAlbumInfoById(albumId);
                    AlbumInfo albumInfo = albumInfoResult.getData();
                    Assert.notNull(albumInfo, "专辑数据为空");
                    //封装
                    BeanUtils.copyProperties(albumInfo, albumInfoIndex);
                    //返回值
                    return albumInfo;
                }, threadPoolExecutor);

        //2 根据三级分类id获取分类数据
        //因为三级分类id需要从AlbumInfo获取到
        //第一个操作执行完成之后，才可以执行当前操作
        CompletableFuture<Void> completableFutureCategory =
                completableFutureAlbumInfo.thenAcceptAsync(albumInfo -> {
                    //根据三级分类id获取分类数据
                    Long category3Id = albumInfo.getCategory3Id();
                    Result<BaseCategoryView> categoryViewResult = categoryFeignClient.getCategoryView(category3Id);
                    BaseCategoryView baseCategoryView = categoryViewResult.getData();
                    //判断非空
                    Assert.notNull(baseCategoryView, "分类数据为空");
                    //封装到对象里面
                    albumInfoIndex.setCategory1Id(baseCategoryView.getCategory1Id());
                    albumInfoIndex.setCategory2Id(baseCategoryView.getCategory2Id());
                    albumInfoIndex.setCategory3Id(baseCategoryView.getCategory3Id());
                });

        //3 根据专辑id获取标签名称和标签值数据
        CompletableFuture<Void> completableFutureAttribute =
                CompletableFuture.runAsync(() -> {
                    Result<List<AlbumAttributeValue>>
                            listResult = albumInfoFeignClient.findAlbumAttributeValue(albumId);
                    List<AlbumAttributeValue> albumAttributeValueList = listResult.getData();
                    //专辑属性数据
                    if (!CollectionUtils.isEmpty(albumAttributeValueList)) {
                        // List<AlbumAttributeValue> --  List<AttributeValueIndex>
                        List<AttributeValueIndex> attributeValueIndexList =
                                albumAttributeValueList.stream().map(albumAttributeValue -> {
                                    AttributeValueIndex attributeValueIndex = new AttributeValueIndex();
                                    BeanUtils.copyProperties(albumAttributeValue, attributeValueIndex);
                                    return attributeValueIndex;
                                }).collect(Collectors.toList());
                        //  保存数据
                        albumInfoIndex.setAttributeValueIndexList(attributeValueIndexList);
                    }
                });

        //4 根据用户id获取用户信息
        CompletableFuture<Void> completableFutureUserInfo =
                completableFutureAlbumInfo.thenAcceptAsync(albumInfo -> {
                    Long userId = albumInfo.getUserId();
                    Result<UserInfoVo> userInfoVoResult = userInfoFeignClient.getUserInfoVo(userId);
                    UserInfoVo userInfoVo = userInfoVoResult.getData();
                    albumInfoIndex.setAnnouncerName(userInfoVo.getNickname());
                });
        //  赋值：初始化统计信息
        int playStatNum = new Random().nextInt(100000);
        int subscribeStatNum = new Random().nextInt(100000000);
        int buyStatNum = new Random().nextInt(10000000);
        int commentStatNum = new Random().nextInt(1000000000);
        albumInfoIndex.setPlayStatNum(playStatNum);
        albumInfoIndex.setSubscribeStatNum(subscribeStatNum);
        albumInfoIndex.setBuyStatNum(buyStatNum);
        albumInfoIndex.setCommentStatNum(commentStatNum);

        //5 等待所有操作的都完成之后，执行后续处理
        CompletableFuture.allOf(
                completableFutureAlbumInfo,
                completableFutureCategory,
                completableFutureAttribute,
                completableFutureUserInfo
        ).join();

        //调用方法添加数据到es
        albumIndexRepository.save(albumInfoIndex);
    }

    @Override
    public AlbumSearchResponseVo search(AlbumIndexQuery albumIndexQuery) {
        //创建方法构建dsl语句，返回SearchRequest
        SearchRequest request = this.buildQueryDsl(albumIndexQuery);
        try {
            //调用elasticsearchClient的search得到查询结果 SearchResponse
            SearchResponse<AlbumInfoIndex> response =
                    elasticsearchClient.search(request, AlbumInfoIndex.class);
            //创建方法对查询结果进行处理
            AlbumSearchResponseVo responseVO = this.parseSearchResult(response);

            //查询es可以得到大部分结果，但是分页数据需要手动设置
            //每页显示记录数
            responseVO.setPageSize(albumIndexQuery.getPageSize());
            //当前页
            responseVO.setPageNo(albumIndexQuery.getPageNo());
            //总页数
            /*Long totalPage = 0l;
            Long total = responseVO.getTotal();
            Integer pageSize = albumIndexQuery.getPageSize();
            if(total%pageSize==0) {
                totalPage = total/pageSize;
            } else {
                totalPage = total/pageSize + 1;
            }*/
            //总页数 =（总记录数 + 每页显示记录数 -1 ）/ 每页显示记录数
            long totalPages = (responseVO.getTotal() + albumIndexQuery.getPageSize() - 1) / albumIndexQuery.getPageSize();
            responseVO.setTotalPages(totalPages);
            //返回responseVO对象
            return responseVO;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

    }

    //根据1级标签获取3级标签的基本信息
    @Override
    public List<Map<String, Object>> channel(Long category1Id) {
        //1 根据一级分类id获取一级下面置顶的前7个三级分类数据
        Result<List<BaseCategory3>> baseCategory3ListResult =
                categoryFeignClient.findTopBaseCategory3(category1Id);
        List<BaseCategory3> baseCategory3List = baseCategory3ListResult.getData();

        // baseCategory3List转换map
        //map的key三级id  value三级数据
        Map<Long, BaseCategory3> baseCategory3Map =
                baseCategory3List.stream().collect(
                        Collectors.toMap(BaseCategory3::getId,
                                baseCategory3 -> baseCategory3));

        // baseCategory3List获取所有三级分类id，构建新集合
        List<Long> idList =
                baseCategory3List.stream().map(BaseCategory3::getId)
                        .collect(Collectors.toList());

        //List<Long> --   List<FieldValue>
        List<FieldValue> valueList =
                idList.stream().map(id -> FieldValue.of(id))
                        .collect(Collectors.toList());

        //编写dsl语句查询es得到每个三级下面专辑数据
        SearchRequest.Builder requestBuilder = new SearchRequest.Builder();
        requestBuilder.index("albuminfo")
                .query(
                        q -> q.terms(
                                t -> t.field("category3Id")
                                        .terms(
                                                new TermsQueryField.Builder().value(valueList).build()
                                        )));

        //根据三级id分组 dsl
        requestBuilder
                .aggregations("groupByCategory3IdAgg",
                        a -> a.terms(t -> t.field("category3Id"))
                                .aggregations("topTenHotScoreAgg",
                                        a1 -> a1.topHits(
                                                s -> s.size(6)
                                                        .sort(
                                                                s1 -> s1.field(
                                                                        f -> f.field("hotScore").order(SortOrder.Desc)))
                                        )));

        try {
            SearchResponse<AlbumInfoIndex> response =
                    elasticsearchClient.search(requestBuilder.build(), AlbumInfoIndex.class);

            //  声明集合
            List<Map<String, Object>> result = new ArrayList<>();
            //  从聚合中获取数据
            Aggregate groupByCategory3IdAgg =
                    response.aggregations().get("groupByCategory3IdAgg");

            groupByCategory3IdAgg.lterms().buckets().array().forEach(item -> {
                //  创建集合数据
                List<AlbumInfoIndex> albumInfoIndexList = new ArrayList<>();
                //  获取三级分类Id 对象
                long category3Id = item.key();
                //  获取要置顶的集合数据
                Aggregate topTenHotScoreAgg =
                        item.aggregations().get("topTenHotScoreAgg");
                //  循环遍历获取聚合中的数据
                topTenHotScoreAgg.topHits().hits().hits().forEach(hit -> {
                    //  获取到source 的json 字符串数据
                    String json = hit.source().toString();
                    //  将json 字符串转换为AlbumInfoIndex 对象
                    AlbumInfoIndex albumInfoIndex = JSON.parseObject(json, AlbumInfoIndex.class);
                    //  将对象添加到集合中
                    albumInfoIndexList.add(albumInfoIndex);
                });
                //  声明一个map 集合数据
                Map<String, Object> map = new HashMap<>();
                //  存储根据三级分类Id要找到的三级分类
                //三级分类名称
                map.put("baseCategory3", baseCategory3Map.get(category3Id));
                //  存储所有的专辑集合数据
                map.put("list", albumInfoIndexList);
                //  将map 添加到集合中
                result.add(map);
            });
            return result;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }


    //处理查询结果
    private AlbumSearchResponseVo parseSearchResult(SearchResponse<AlbumInfoIndex> response) {
        AlbumSearchResponseVo searchResponseVo = new AlbumSearchResponseVo();
        //总记录数
        // hits -- total -- value
        //  获取数据
        HitsMetadata<AlbumInfoIndex> hits = response.hits();
        //  总记录数
        searchResponseVo.setTotal(hits.total().value());

        // hits -- hits -- source
        List<Hit<AlbumInfoIndex>> subHist = hits.hits();
        if (!CollectionUtils.isEmpty(subHist)) {
            // List<Hit<AlbumInfoIndex>> -- List<AlbumInfoIndexVo>
            //  循环遍历.
            List<AlbumInfoIndexVo> list =
                    subHist.stream().map(albumInfoIndexHit -> {
                        //  创建对象
                        AlbumInfoIndexVo albumInfoIndexVo = new AlbumInfoIndexVo();
                        AlbumInfoIndex albumInfoIndex = albumInfoIndexHit.source();
                        //  进行赋值
                        BeanUtils.copyProperties(albumInfoIndex, albumInfoIndexVo);

                        //  判断用户是否根据关键词进行检索.
                        if (null != albumInfoIndexHit.highlight().get("albumTitle")) {
                            //  获取高亮数据
                            String albumTitle =
                                    albumInfoIndexHit.highlight().get("albumTitle").get(0);
                            //  赋值高亮数据
                            albumInfoIndexVo.setAlbumTitle(albumTitle);
                        }
                        //  返回数据
                        return albumInfoIndexVo;
                    }).collect(Collectors.toList());
            //  赋值
            searchResponseVo.setList(list);
        }

        //  返回数据
        return searchResponseVo;
    }

    //根据条件构建dsl语句
    private SearchRequest buildQueryDsl(AlbumIndexQuery albumIndexQuery) {
        //获取查询关键词
        String keyword = albumIndexQuery.getKeyword();
        //创建SearchRequest
        SearchRequest.Builder requestBuilder = new SearchRequest.Builder();
        //创建BoolQuery,bool语句部分
        BoolQuery.Builder boolBuilder = new BoolQuery.Builder();
        //bool -- should -- match -- albumTitle
        //bool --  should -- match -- albumIntro
        if (!StringUtils.isEmpty(keyword)) {
            boolBuilder.should(s -> s.match(m -> m.field("albumTitle").query(keyword)));
            boolBuilder.should(s1 -> s1.match(m1 -> m1.field("albumIntro").query(keyword)));

            //高亮显示
            requestBuilder.highlight(
                    h -> h.fields("albumTitle", f -> f.preTags("<span style=color:red>")
                            .postTags("</span>")));
        }

        //bool -- filter -- term -- category3Id
        //  一级分类Id
        Long category1Id = albumIndexQuery.getCategory1Id();
        if (!StringUtils.isEmpty(category1Id)) {
            boolBuilder.filter(
                    f -> f.term(
                            s -> s.field("category1Id").value(category1Id)));
        }
        //  二级分类Id
        Long category2Id = albumIndexQuery.getCategory2Id();
        if (!StringUtils.isEmpty(category2Id)) {
            boolBuilder.filter(
                    f -> f.term(
                            s -> s.field("category2Id").value(category2Id)));
        }
        //三级分类id
        Long category3Id = albumIndexQuery.getCategory3Id();
        if (!StringUtils.isEmpty(category3Id)) {
            boolBuilder.filter(
                    f -> f.term(
                            t -> t.field("category3Id").value(category3Id)));
        }

        //根据属性id 和 属性值id查询
        //获取属性和属性值id集合
        // 属性id:属性值id  10:200
        List<String> attributeList = albumIndexQuery.getAttributeList();
        if (!CollectionUtils.isEmpty(attributeList)) {
            // 遍历
            for (String attribute : attributeList) {
                // 10:200
                String[] split = attribute.split(":");
                if (split != null && split.length == 2) {
                    String attributeId = split[0];
                    String valueId = split[1];

                    //dsl
                    NestedQuery nestedQuery =
                            NestedQuery.of(
                                    f -> f.path("attributeValueIndexList")
                                            .query(
                                                    q -> q.bool(
                                                            b -> b.must(
                                                                            m -> m.term(
                                                                                    t -> t.field("attributeValueIndexList.attributeId")
                                                                                            .value(attributeId)))
                                                                    .must(s -> s.match(
                                                                            a -> a.field("attributeValueIndexList.valueId")
                                                                                    .query(valueId)
                                                                    ))
                                                    )
                                            )
                            );

                    // bool--filter -- nested .....
                    boolBuilder.filter(f -> f.nested(nestedQuery));
                }
            }
        }

        //获取排序规则
        // 2:desc   排序字段:排序规则   播放量[2:desc]
        String order = albumIndexQuery.getOrder();
        //  定义一个排序字段
        String orderField = "";
        //  定义一个排序规则
        String sort = "";
        if (!StringUtils.isEmpty(order)) {
            //  分割数据
            String[] split = order.split(":");
            //  判断这个数组
            if (null != split && split.length == 2) {
                //判断 1 2 3 对应不同的字段
                switch (split[0]) {
                    case "1":
                        orderField = "hotScore";
                        break;
                    case "2":
                        orderField = "playStatNum";
                        break;
                    case "3":
                        orderField = "createTime";
                        break;
                }
                //排序规则  asc  desc
                sort = split[1];
            }

            String finalSort = sort;
            String finalOrderField = orderField;

            //排序dsl语句
            requestBuilder.sort(
                    f -> f.field(
                            o -> o.field(finalOrderField)
                                    .order("asc".equals(finalSort) ? SortOrder.Asc : SortOrder.Desc))
            );
        } else {
            //默认排序方式
            requestBuilder.sort(f -> f.field(o -> o.field("_score").order(SortOrder.Desc)));
        }

        //让某个字段不显示
        requestBuilder.source(
                s -> s.filter(
                        f -> f.excludes("attributeValueIndexList")));

        //分页
        Integer from = (albumIndexQuery.getPageNo() - 1) * albumIndexQuery.getPageSize();
        requestBuilder.from(from); //开始位置 = （当前页-1）* 每页记录数
        requestBuilder.size(albumIndexQuery.getPageSize()); //每页记录数

        //albuminfo -- query
        requestBuilder.index("albuminfo")
                .query(q -> q.bool(boolBuilder.build()));
        //返回
        SearchRequest searchRequest = requestBuilder.build();
        System.out.println("dsl:\t" + searchRequest.toString());
        return searchRequest;
    }

    //进行自动补全的操作
    @Override
    public List<String> completeSuggest(String keyword) {
        SearchRequest.Builder requestBuilder = new SearchRequest.Builder();
        requestBuilder.index("suggestinfo")
                .suggest(
                        s->s.suggesters("suggestionKeyword",
                                        f->f.prefix(keyword)
                                                .completion(
                                                        c->c.field("keyword").skipDuplicates(true)
                                                                .size(10).fuzzy(f1->f1.fuzziness("auto"))))
                                .suggesters("suggestionkeywordPinyin",
                                        f->f.prefix(keyword)
                                                .completion(
                                                        c->c.field("keywordPinyin").skipDuplicates(true)
                                                                .size(10).fuzzy(f1->f1.fuzziness("auto"))
                                                ))
                                .suggesters("suggestionkeywordSequence",f->f.prefix(keyword).completion(
                                        c->c.field("keywordSequence").skipDuplicates(true).size(10)
                                                .fuzzy(z->z.fuzziness("auto"))
                                ))
                );
        try {
            SearchResponse<SuggestIndex> response =
                    elasticsearchClient.search(requestBuilder.build(),
                            SuggestIndex.class);

            // List   Set
            HashSet<String> titleSet = new HashSet<>();
            titleSet.addAll(this.parseSearchResult(response,"suggestionKeyword"));
            titleSet.addAll(this.parseSearchResult(response,"suggestionkeywordPinyin"));
            titleSet.addAll(this.parseSearchResult(response,"suggestionkeywordSequence"));
            //  判断：
            if (titleSet.size()<10){
                //  使用查询数据的方式来填充集合数据，让这个提示信息够10条数据.
                SearchResponse<SuggestIndex> response1 = null;
                try {
                    response1 = elasticsearchClient.search(s -> s.index("suggestinfo")
                                    .query(f -> f.match(m -> m.field("title").query(keyword)))
                            , SuggestIndex.class);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                //  从查询结果集中获取数据
                for (Hit<SuggestIndex> hit : response1.hits().hits()) {
                    //  获取数据结果
                    SuggestIndex suggestIndex = hit.source();
                    //  获取titile
                    titleSet.add(suggestIndex.getTitle());
                    //  判断当前这个结合的长度.
                    if (titleSet.size()==10){
                        break;
                    }
                }
            }

            //  返回数据
            return new ArrayList<>(titleSet);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
    //专辑的排名磅的设置和操作

    @SneakyThrows
   @Override
    public void updateLatelyAlbumRanking() {
        //1 远程调用：查询mysql得到所有一级分类
        Result<List<BaseCategory1>> listResult =
                categoryFeignClient.findAllCategory1();
        List<BaseCategory1> category1List = listResult.getData();

        //2 遍历所有一级分类集合，得到每个一级分类
        for (BaseCategory1 category1 : category1List) {
            //获取一级分类id
            Long category1Id = category1.getId();
            //创建数组，放不同统计指标
            String[] rankingDimensionArray = new String[]{"hotScore", "playStatNum",
                    "subscribeStatNum", "buyStatNum", "commentStatNum"};
            //3 根据每个一级分类查询es得到一级分类里面专辑数据

            //4 把查询每个一级分类下面专辑数据，根据不同统计指标（播放量等）排序
            for (String rankingDimension : rankingDimensionArray) {
                SearchRequest.Builder requestBuilder = new SearchRequest.Builder();

                //dsl语句实现
                requestBuilder.index("albuminfo")
                        .query(
                                q->q.term(
                                        t->t.field("category1Id")
                                                .value(category1Id)))
                        .sort(s->s.field(s1->s1.field(rankingDimension).order(SortOrder.Desc)))
                        .size(10);
                //调用方法查询es得到结果
                SearchResponse<AlbumInfoIndex> response = elasticsearchClient
                        .search(requestBuilder.build(), AlbumInfoIndex.class);

                //  获取到当前执行结果集，将数据存储到缓存：
                List<AlbumInfoIndex> albumInfoIndexList = response.hits().hits().stream().map(Hit::source).collect(Collectors.toList());
                //5 把排序完成的数据最终放到redis的hash类型里面
                //构建hash类型key，是一级分类id   ranking:
                //           field，是排序字段指标
                //           value，每个排序字段对应专辑数据
                String rangKey = RedisConstant.RANKING_KEY_PREFIX+category1Id;
                //redisTemplate.boundHashOps(rangKey).put(rankingDimension,albumInfoIndexList);
                redisTemplate.opsForHash().put(rangKey,
                        rankingDimension,
                        albumInfoIndexList);
            }
        }
    }
    //获取更新完后的数据操作
    @Override
    public List<AlbumInfoIndexVo> findRankingList(Long category1Id, String dimension) {
        String rangKey = RedisConstant.RANKING_KEY_PREFIX+category1Id;
        List<AlbumInfoIndexVo> list = (List<AlbumInfoIndexVo>) redisTemplate.boundHashOps(rangKey).get(dimension);
        return list;
    }

    private List<String> parseSearchResult(SearchResponse<SuggestIndex> response,
                                           String suggestName) {
        //  创建集合
        List<String> suggestList = new ArrayList<>();
        Map<String, List<Suggestion<SuggestIndex>>>
                groupBySuggestionListAggMap = response.suggest();
        groupBySuggestionListAggMap.get(suggestName).forEach(item -> {
            CompletionSuggest<SuggestIndex> completionSuggest = item.completion();
            completionSuggest.options().forEach(it -> {
                SuggestIndex suggestIndex = it.source();
                suggestList.add(suggestIndex.getTitle());
            });
        });
        //  返回集合列表
        return suggestList;
    }
}
