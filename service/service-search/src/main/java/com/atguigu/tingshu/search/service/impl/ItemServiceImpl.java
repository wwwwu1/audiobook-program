package com.atguigu.tingshu.search.service.impl;

import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.CategoryFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.BaseCategoryView;
import com.atguigu.tingshu.search.service.ItemService;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class ItemServiceImpl implements ItemService {

    @Autowired
    private AlbumInfoFeignClient albumInfoFeignClient;
    @Autowired
    private CategoryFeignClient categoryFeignClient;
    @Autowired
    private UserInfoFeignClient userInfoFeignClient;

    //专辑详情
    //使用多线程方式进行多次远程调用实现
    //使用并行方式实现多个远程调用
    @Override
    public Map<String, Object> getItem(Long albumId) {

        // 创建map集合对象
        Map<String, Object> result = new HashMap<>();

        //根据专辑id获取专辑信息
        CompletableFuture<AlbumInfo> completableFutureAlbumInfo =
                CompletableFuture.supplyAsync(() -> {
                    Result<AlbumInfo> albumInfoResult = albumInfoFeignClient.getAlbumInfoById(albumId);
                    AlbumInfo albumInfo = albumInfoResult.getData();
                    Assert.notNull(albumInfo, "专辑数据为空");
                    //封装map集合里面
                    result.put("albumInfo", albumInfo);
                    return albumInfo;
                });

        //根据三级分类id获取一级和二级分类数据
        CompletableFuture<Void> completableFutureCategory =
                completableFutureAlbumInfo.thenAcceptAsync(albumInfo -> {
                    //获取三级分类id
                    Long category3Id = albumInfo.getCategory3Id();
                    //远程调用
                    Result<BaseCategoryView> categoryViewResult = categoryFeignClient.getCategoryView(category3Id);
                    BaseCategoryView baseCategoryView = categoryViewResult.getData();
                    //封装map集合里面
                    result.put("baseCategoryView", baseCategoryView);
                });

        //根据用户id获取用户信息
        CompletableFuture<Void> completableFutureUserInfo =
                completableFutureAlbumInfo.thenAcceptAsync(albumInfo -> {
                    //获取用户id
                    Long userId = albumInfo.getUserId();
                    //远程调用
                    Result<UserInfoVo> userInfoVoResult = userInfoFeignClient.getUserInfoVo(userId);
                    UserInfoVo userInfoVo = userInfoVoResult.getData();
                    //封装map集合里面
                    result.put("announcer", userInfoVo);
                });

        //根据专辑id获取四个统计数据
        CompletableFuture<Void> completableFutureStateVo = CompletableFuture.runAsync(() -> {
            Result<AlbumStatVo> statVoResult =
                    albumInfoFeignClient.getAlbumStatVo(albumId);
            AlbumStatVo albumStatVo = statVoResult.getData();
            //封装map集合里面
            result.put("albumStatVo", albumStatVo);
        });

        //等待四个操作完成之后，执行后续
        CompletableFuture.allOf(
                completableFutureAlbumInfo,
                completableFutureCategory,
                completableFutureUserInfo,
                completableFutureStateVo
        ).join();
        //返回
        return result;
    }
}
