package com.atguigu.tingshu.album.api;

import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.login.WwyzLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.BaseCategory1;
import com.atguigu.tingshu.query.album.AlbumInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumInfoVo;
import com.atguigu.tingshu.vo.album.AlbumListVo;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "专辑管理")
@RestController
@RequestMapping("api/album/albumInfo")
@SuppressWarnings({"all"})
public class AlbumInfoApiController {

    @Autowired
    private AlbumInfoService albumInfoService;
    @Autowired
    private RedissonClient redissonClient;


    //添加接口
    @Operation(summary = "新增专辑")
    @PostMapping("saveAlbumInfo")
    public Result saveAlbumInfo(@Validated @RequestBody AlbumInfoVo albumInfoVo) {
        //调用service方法进行添加数据的操作
        albumInfoService.saveAlbumInfo(albumInfoVo);
        return Result.ok();
    }

    @WwyzLogin
    @Operation(summary = "获取当前用户专辑分页列表")
    @PostMapping("findUserAlbumPage/{page}/{limit}")
    public Result findUserAlbumPage(@PathVariable Long page,
                                    @PathVariable Long limit,
                                    @RequestBody AlbumInfoQuery albumInfoQuery
    ) {
        //mp固定写法
        //1 创建page对象，传入当前页和每页记录数
        Page<AlbumListVo> pageParam = new Page<>(page, limit);
        //2 调用service，调用mapper，编写sql语句，返回IPage对象
        IPage<AlbumListVo> pageModel = albumInfoService.findUserAlbumPage(pageParam, albumInfoQuery);
        return Result.ok(pageModel);
    }

    /**
     * 根据专辑id删除专辑数据
     *
     * @param id
     * @return
     */
    @Operation(summary = "删除专辑信息")
    @DeleteMapping("removeAlbumInfo/{id}")
    public Result removeAlbumInfoById(@PathVariable Long id) {
        albumInfoService.removeAlbumInfoById(id);
        return Result.ok();
    }
    //先进行表单信息的回显，在进行表单信息的修改

    /**
     * 根据id 获取到专辑信息
     *
     * @param id
     * @return
     */
    @Operation(summary = "获取专辑信息")
    @GetMapping("getAlbumInfo/{id}")
    public Result<AlbumInfo> getAlbumInfoById(@PathVariable Long id) {
        // 调用服务层方法
        AlbumInfo albumInfo = albumInfoService.getAlbumInfoById(id);
        return Result.ok(albumInfo);
    }

    @Operation(summary = "修改专辑")
    @PutMapping("/updateAlbumInfo/{id}")
    public Result updateById(@PathVariable Long id,
                             @RequestBody @Validated AlbumInfoVo albumInfoVo) {
        // 调用服务层方法
        albumInfoService.updateAlbumInfo(id, albumInfoVo);
        return Result.ok();
    }


    /**
     * 根据id 获取到专辑信息
     *
     * @param id
     * @return
     * 用来解决缓存穿透问题
     */
    @Operation(summary = "布隆过滤器：获取专辑信息")
    @GetMapping("getAlbumInfoBloomFilter/{id}")
    public Result<AlbumInfo> getAlbumInfoBloomFilter(@PathVariable Long id) {
        //布隆过滤器判断
        RBloomFilter<Object> bloomFilter =
                redissonClient.getBloomFilter(RedisConstant.ALBUM_BLOOM_FILTER);
        //判断
        if (!bloomFilter.contains(id)) {
            //如果查询的数再布隆过滤器里面没有，则抛出异常
            throw new GuiguException(222, "你所查找的专辑不存在");
        }
        AlbumInfo albumInfoById = albumInfoService.getAlbumInfoById(id);
        return Result.ok(albumInfoById);
    }


    @Operation(summary = "获取当前用户全部专辑列表")
    @GetMapping("findUserAllAlbumList")
    public Result findUserAllAlbumList() {
        //	调用服务层方法
        //TODO 用户id写固定 1 后续完善
        List<AlbumInfo> list =
                albumInfoService.findUserAllAlbumList(1L);
        return Result.ok(list);
    }

    /**
     * 根据专辑Id 获取到专辑属性列表
     *
     * @param albumId
     * @return
     */
    @Operation(summary = "获取专辑属性值列表")
    @GetMapping("findAlbumAttributeValue/{albumId}")
    public Result<List<AlbumAttributeValue>>
    findAlbumAttributeValue(@PathVariable Long albumId) {
        // 获取到专辑属性集合
        List<AlbumAttributeValue> albumAttributeValueList =
                albumInfoService.findAlbumAttributeValueByAlbumId(albumId);
        return Result.ok(albumAttributeValueList);
    }

    //根据专辑id获取四个统计数据
    //根据专辑id获取四个统计数据
    //根据专辑id获取四个统计数据
    @GetMapping("getAlbumStatVo/{albumId}")
    public Result<AlbumStatVo> getAlbumCountData(@PathVariable Long albumId) {
        //Map<String,Object> map = albumInfoService.getAlbumCountData(albumId);
        AlbumStatVo albumStatVo = albumInfoService.getAlbumCountData(albumId);
        return Result.ok(albumStatVo);
    }

}

