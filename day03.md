# 常见问题

* **一次性向表添加100w条数据，如何提高速度**

* **如何使用sql语句实现行变列**
* **分组sql语句编写规范（分组select后面出现什么）**

* **单表查询哪些情况索引失效**

* **多表查询优化（左外连接和内连接）**



# 1、修改专辑功能

## 1.1 分析

![image-20251227090725734](image/image-20251227090725734.png)



## 1.2 根据id查询专辑数据接口

```java
/**
 * 根据id 获取到专辑信息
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
```



```java
//根据专辑id获取专辑信息
@Override
public AlbumInfo getAlbumInfoById(Long id) {
    //根据专辑id获取专辑基本信息
    AlbumInfo albumInfo = albumInfoMapper.selectById(id);
    
    if(albumInfo != null){
       //获取专辑里面标签（属性）信息
       LambdaQueryWrapper<AlbumAttributeValue> wrapper = new LambdaQueryWrapper<>();
       wrapper.eq(AlbumAttributeValue::getAlbumId , id);
       List<AlbumAttributeValue> list = albumAttributeValueMapper.selectList(wrapper);
       //把查询出来标签信息，设置到专辑对象里面
       albumInfo.setAlbumAttributeValueVoList(list);
    }
    
    return albumInfo;
}
```



## 1.3 修改专辑接口

```java
/**
 * 修改专辑信息
 * @param id
 * @param albumInfoVo
 * @return
 */
@Operation(summary = "修改专辑")
@PutMapping("/updateAlbumInfo/{id}")
public Result updateById(@PathVariable Long id,
                    @RequestBody @Validated AlbumInfoVo albumInfoVo){
    // 调用服务层方法
    albumInfoService.updateAlbumInfo(id,albumInfoVo);
    return Result.ok();
}
```



```java
//修改
@Override
public void updateAlbumInfo(Long id, AlbumInfoVo albumInfoVo) {
    //1 修改专辑基本信息
    AlbumInfo albumInfo = albumInfoMapper.selectById(id);
    BeanUtils.copyProperties(albumInfoVo, albumInfo);
    albumInfoMapper.updateById(albumInfo);

    //2 删除专辑里面标签数据
    LambdaQueryWrapper<AlbumAttributeValue> wrapper = new LambdaQueryWrapper<>();
    wrapper.eq(AlbumAttributeValue::getAlbumId , id);
    albumAttributeValueMapper.delete(wrapper);

    //3 添加专辑里面标签数据
    List<AlbumAttributeValueVo> attributeValueVoList =
          albumInfoVo.getAlbumAttributeValueVoList();

    attributeValueVoList.forEach(albumAttributeValueVo -> {
       AlbumAttributeValue albumAttributeValue = new AlbumAttributeValue();
       BeanUtils.copyProperties(albumAttributeValueVo, albumAttributeValue);
       albumAttributeValue.setAlbumId(id);//专辑id
       albumAttributeValueMapper.insert(albumAttributeValue);
    });
}
```



# 2、声音管理-保存声音

![image-20251227101729304](image/image-20251227101729304.png)

## 2.1、接口1：上传声音

* 声音不使用minio存储了，使用腾讯云云点播服务存储声音文件

* 为什么使用腾讯云云点播服务

-- 使用腾讯云强大辅助功能，比如审核，转码.....



### 开通腾讯云云点播服务

#### 第一步 打开腾讯云官网

https://cloud.tencent.com/  注册用户并且实名认证



#### 第二步 在腾讯云官网搜索 云点播

![image-20251227102739496](image/image-20251227102739496.png)

![image-20251227102840865](image/image-20251227102840865.png)

* 点击开始使用，进入云点播控制台
* 点击应用管理，看到主应用

![image-20251227102935160](image/image-20251227102935160.png)

* 点击主应用进入
* 查看媒资管理-- 音视频管理，可以看到上传音视频

![image-20251227103109618](image/image-20251227103109618.png)



### 创建腾讯云当前用户id和key

* 点击头像，点击下面 访问管理

![image-20251227103308129](image/image-20251227103308129.png)

* 点击 访问秘钥-- API秘钥管理，弹出提示，直接点击 **继续使用**

![image-20251227103504335](image/image-20251227103504335.png)

* 创建API秘钥
* 点击 仍需创建主账号秘钥

![image-20251227103713671](image/image-20251227103713671.png)

![image-20251227103730118](image/image-20251227103730118.png)

创建之后，复制id和key，后面无法查询到key值

* **复制应用id**

![image-20251227104007784](image/image-20251227104007784.png)



### 查看腾讯云官方文档

https://cloud.tencent.com/document/product/266/10276

```java
VodUploadClient client = new VodUploadClient("your secretId", "your secretKey");
VodUploadRequest request = new VodUploadRequest();
request.setMediaFilePath("/data/videos/Wildlife.wmv");
request.setProcedure("Your Procedure Name");
try {
    VodUploadResponse response = client.upload("ap-guangzhou", request);
    logger.info("Upload FileId = {}", response.getFileId());
} catch (Exception e) {
    // 业务方进行异常处理
    logger.error("Upload Err", e);
}
```



### 在TrackInfoApiController

```java
@Tag(name = "声音管理")
@RestController
@RequestMapping("api/album/trackInfo")
@SuppressWarnings({"all"})
public class TrackInfoApiController {

    @Autowired
    private TrackInfoService trackInfoService;

    @Autowired
    private VodService vodService;

    /**
     * 上传声音
     * @param file
     * @return
     */
    @Operation(summary = "上传声音")
    @PostMapping("uploadTrack")
    public Result<Map<String,Object>> uploadTrack(MultipartFile file) {
       //调用service方法实现上传，返回声音文件在腾讯云存储信息
       Map<String,Object> map = vodService.updateVod(file);
       return Result.ok(map);
    }
}
```

### 修改Nacos中的配置文件

![image-20251227135514897](image/image-20251227135514897.png)

![image-20251227111916916](image/image-20251227111916916.png)

### service

```java
@Service
public class VodServiceImpl implements VodService {

    @Autowired
    private VodConstantProperties vodConstantProperties;

    //上传声音
    @SneakyThrows
    @Override
    public Map<String, Object> updateVod(MultipartFile file) {
        // 创建VodUploadClient，传入腾讯云账号id和key
        VodUploadClient client =
                new VodUploadClient(vodConstantProperties.getSecretId(),
                        vodConstantProperties.getSecretKey());
        //创建上传音频request对象
        VodUploadRequest request = new VodUploadRequest();
        //设置上传文件需要信息
        String tempPath = UploadFileUtil.uploadTempPath(vodConstantProperties.getTempPath(), file);
        request.setMediaFilePath(tempPath);

        //设置任务流，比如转码，截图，使用SimpleAesEncryptPreset
        request.setProcedure(vodConstantProperties.getProcedure());

        VodUploadResponse response =
                client.upload(vodConstantProperties.getRegion(), request);

        //  创建map 对象
        Map<String, Object> map = new HashMap<>();
        //上传文件在腾讯云id唯一标识
        map.put("mediaFileId",response.getFileId());
        //音视频文件生成播放地址
        map.put("mediaUrl",response.getMediaUrl());
        //  返回map 数据
        return map;
    }
}
```



## 2.2、接口2：查询所有专辑

* 查询前100条记录

### 在AlbumInfoApiController

```
/**
 * 获取当前用户专辑列表
 * @return
 */
@Operation(summary = "获取当前用户全部专辑列表")
@GetMapping("findUserAllAlbumList")
public Result findUserAllAlbumList() {
    // 调用服务层方法
    //TODO 用户id写固定 1 后续完善
    List<AlbumInfo> list =
          albumInfoService.findUserAllAlbumList(1L);
    return Result.ok(list);
}
```

```
@Override
public List<AlbumInfo> findUserAllAlbumList(Long userId) {
    // 默认查看第一页
    Page<AlbumInfo> albumInfoPage = new Page<>(1,100);

    // 设置查询条件
    LambdaQueryWrapper<AlbumInfo> wrapper = new LambdaQueryWrapper<>();
    //userId
    wrapper.eq(AlbumInfo::getUserId,userId);
    //专辑id排序
    wrapper.orderByDesc(AlbumInfo::getId);
    //select ai.id, ai.album_title  from  album_info ai
    wrapper.select(AlbumInfo::getId,AlbumInfo::getAlbumTitle);

    // 返回查询记录
    IPage<AlbumInfo> pageModel = albumInfoMapper.selectPage(albumInfoPage, wrapper);
    List<AlbumInfo> list = pageModel.getRecords();
    return list;
}
```



## 2.3、接口3：保存声音

### 在TrackInfoApiController

```java
/**
 * 保存声音
 * @param trackInfoVo
 * @return
 */
@Operation(summary = "新增声音")
@PostMapping("saveTrackInfo")
public Result saveTrackInfo(@RequestBody @Validated TrackInfoVo trackInfoVo) {
    // 调用服务层方法
    trackInfoService.saveTrackInfo(trackInfoVo, 1L);
    return Result.ok();
}
```

### Service

![image-20251227143535760](image/image-20251227143535760.png)

```java
package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.mapper.TrackInfoMapper;
import com.atguigu.tingshu.album.mapper.TrackStatMapper;
import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.album.service.TrackInfoService;
import com.atguigu.tingshu.album.service.VodService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.album.TrackStat;
import com.atguigu.tingshu.query.album.TrackInfoQuery;
import com.atguigu.tingshu.vo.album.TrackInfoVo;
import com.atguigu.tingshu.vo.album.TrackListVo;
import com.atguigu.tingshu.vo.album.TrackMediaInfoVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class TrackInfoServiceImpl extends ServiceImpl<TrackInfoMapper, TrackInfo> implements TrackInfoService {

	@Autowired
	private TrackInfoMapper trackInfoMapper;

	@Autowired
	private VodService vodService;

	@Autowired
	private AlbumInfoService albumInfoService;

	@Autowired
	private TrackStatMapper trackStatMapper;
	//添加声音
	@Override
	public void saveTrackInfo(TrackInfoVo trackInfoVo, long userId) {
		//1 添加声音基本信息  track_info
		TrackInfo trackInfo = new TrackInfo();
		//TrackInfoVo对象里面包含大部分的声音基本信息
		//TrackInfoVo -- TrackInfo
		BeanUtils.copyProperties(trackInfoVo, trackInfo);

		//还有一部分需要自己获取并且设置
		// 用户id user_id
		trackInfo.setUserId(userId);
		// 审核状态 status
		trackInfo.setStatus(SystemConstant.TRACK_STATUS_PASS);
		//		select ti.order_num from track_info ti
		//		where ti.album_id=1
		//		order by ti.order_num desc
		//		limit 1
		// 声音排序 order_num
		LambdaQueryWrapper<TrackInfo> wrapper = new LambdaQueryWrapper<TrackInfo>();
		//where ti.album_id=1
		wrapper.eq(TrackInfo::getAlbumId, trackInfoVo.getAlbumId());
		//order by ti.order_num desc
		wrapper.orderByDesc(TrackInfo::getOrderNum);
		// limit 1
		wrapper.last(" limit 1 ");
		//select order_num from ....
		wrapper.select(TrackInfo::getOrderNum);
		TrackInfo trackInfoOrderNum = trackInfoMapper.selectOne(wrapper);
		//判断
		Integer orderNum = 1;
		if (trackInfoOrderNum != null) {
			orderNum = trackInfoOrderNum.getOrderNum()+1;
		}
		//获取最大值+1
		trackInfo.setOrderNum(orderNum);

		//上面这几个值在腾讯云云点播服务存储的，查询腾讯云获取到
		//https://console.cloud.tencent.com/api/explorer?Product=vod&Version=2018-07-17&Action=DescribeMediaInfos
		//根据mediaFileId获取上面几个音频数据
		String mediaFileId = trackInfoVo.getMediaFileId();
		TrackMediaInfoVo trackMediaInfo =
				vodService.getTrackMediaInfo(mediaFileId);
		//media_duration 播放时长
		trackInfo.setMediaDuration(trackMediaInfo.getDuration());
		// media_size声音大小
		trackInfo.setMediaSize(trackMediaInfo.getSize());
		//media_type媒体类型
		trackInfo.setMediaType(trackMediaInfo.getType());
        //mediaUrl播放地址
		trackInfo.setMediaUrl(trackMediaInfo.getMediaUrl());
		//调用方法添加
		trackInfoMapper.insert(trackInfo);

		//2 更新专辑里面声音数量 +1
		AlbumInfo albumInfo = albumInfoService.getById(trackInfo.getAlbumId());
		int includeTrackCount = albumInfo.getIncludeTrackCount() + 1;
		albumInfo.setIncludeTrackCount(includeTrackCount);
		albumInfoService.updateById(albumInfo);

		//3 为每个声音添加四个统计数据  track_stat
		//0701-播放量 0702-收藏量 0703-点赞量 0704-评论数
		this.saveTrackStat(trackInfo.getId(),SystemConstant.TRACK_STAT_PLAY);
		this.saveTrackStat(trackInfo.getId(),SystemConstant.TRACK_STAT_COLLECT);
		this.saveTrackStat(trackInfo.getId(),SystemConstant.TRACK_STAT_PRAISE);
		this.saveTrackStat(trackInfo.getId(),SystemConstant.TRACK_STAT_COMMENT);
	}

	/**
	 * 初始化统计数量
	 * @param trackId
	 * @param trackType
	 */
	private void saveTrackStat(Long trackId, String trackType) {
		TrackStat trackStat = new TrackStat();
		trackStat.setTrackId(trackId);
		trackStat.setStatType(trackType);
		trackStat.setStatNum(0);
		this.trackStatMapper.insert(trackStat);
	}
}
```

https://console.cloud.tencent.com/api/explorer?Product=vod&Version=2018-07-17&Action=DescribeMediaInfos

```java
@Override
public TrackMediaInfoVo getTrackMediaInfo(String mediaFileId) {
    try{
        Credential cred = new Credential(vodConstantProperties.getSecretId(),
                                  vodConstantProperties.getSecretKey());
        // 实例化一个http选项，可选的，没有特殊需求可以跳过
        HttpProfile httpProfile = new HttpProfile();
        httpProfile.setEndpoint("vod.tencentcloudapi.com");
        // 实例化一个client选项，可选的，没有特殊需求可以跳过
        ClientProfile clientProfile = new ClientProfile();
        clientProfile.setHttpProfile(httpProfile);
        // 实例化要请求产品的client对象,clientProfile是可选的
        VodClient client = new VodClient(cred, "", clientProfile);
        // 实例化一个请求对象,每个接口都会对应一个request对象
        DescribeMediaInfosRequest req = new DescribeMediaInfosRequest();
        String[] fileIds1 = {mediaFileId};
        req.setFileIds(fileIds1);

        // 返回的resp是一个DescribeMediaInfosResponse的实例，与请求对象对应
        DescribeMediaInfosResponse resp = client.DescribeMediaInfos(req);

        // 输出json格式的字符串回包
        System.out.println(AbstractModel.toJsonString(resp));

        if (resp.getMediaInfoSet().length>0){
            //  获取到
            MediaInfo mediaInfo = resp.getMediaInfoSet()[0];
            //  创建流媒体信息对象
            TrackMediaInfoVo trackMediaInfoVo = new TrackMediaInfoVo();
            trackMediaInfoVo.setDuration(mediaInfo.getMetaData().getDuration());
            trackMediaInfoVo.setSize(mediaInfo.getMetaData().getSize());
            trackMediaInfoVo.setMediaUrl(mediaInfo.getBasicInfo().getMediaUrl());
            trackMediaInfoVo.setType(mediaInfo.getBasicInfo().getType());
            //  返回数据
            return trackMediaInfoVo;
        }
    } catch (TencentCloudSDKException e) {
        System.out.println(e.toString());
    }
    return null;
}
```



# 3、声音管理-查询声音列表

```JAVA
/**
 * 查看声音专辑列表
 * @param page
 * @param limit
 * @param trackInfoQuery
 * @return
 */
@Operation(summary = "获取当前用户声音分页列表")
@PostMapping("findUserTrackPage/{page}/{limit}")
public Result<IPage<TrackListVo>> findUserTrackPage(@PathVariable Long page,
                                        @PathVariable Long limit,
                                        @RequestBody TrackInfoQuery trackInfoQuery){
    // 设置当前用户Id
    trackInfoQuery.setUserId(1L);
    // 创建对象
    Page<TrackListVo> trackListVoPage = new Page<>(page,limit);
    IPage<TrackListVo> trackListVoIPage = 
          trackInfoService.findUserTrackPage(trackListVoPage,trackInfoQuery);
    // 返回数据
    return Result.ok(trackListVoIPage);
}
```



```xml
<mapper namespace="com.atguigu.tingshu.album.mapper.TrackInfoMapper">
    <select id="selectUserTrackPage"
            resultType="com.atguigu.tingshu.vo.album.TrackListVo">
        select album.id as albumId,
        album.album_title,
        track.id as trackId,
        track.track_title,
        track.media_duration,
        if(track.cover_url is null or track.cover_url = '', album.cover_url, track.cover_url) as coverUrl,
        track.status,
        track.create_time                                    as createTime,
        MAX(IF(stat.stat_type = '0701', stat.stat_num, 0))   as playStatNum,
        MAX(IF(stat.stat_type = '0702', stat.stat_num, 0))   as collectStatNum,
        MAX(IF(stat.stat_type = '0703', stat.stat_num, 0))   as praiseStatNum,
        MAX(IF(stat.stat_type = '0704', stat.stat_num, 0))   as commentStatNum
        from track_info track
        left join track_stat stat on stat.track_id = track.id
        left join album_info album on album.id = track.album_id
        <where>
            <if test="vo.userId!=null">
                track.user_id=#{vo.userId}
            </if>
            <if test="vo.status!=null and vo.status!=''">
                and track.status = #{vo.status}
            </if>
            <if test="vo.trackTitle!=null and vo.trackTitle !=''">
                and track.track_title like concat('%',#{vo.trackTitle},'%')
            </if>
            and track.is_deleted = 0
        </where>
        group by track.id
        order by track.id desc
    </select>
</mapper>
```



# 4、声音管理-删除声音

```java
/**
 * 删除声音
 * @param id
 * @return
 */
@Operation(summary = "删除声音信息")
@DeleteMapping("removeTrackInfo/{id}")
public Result removeTrackInfo(@PathVariable Long id) {
    // 调用服务层方法
    trackInfoService.removeTrackInfo(id);
    return Result.ok();
}
```

```java
//删除声音
@Override
@Transactional(rollbackFor = Exception.class)
public void removeTrackInfo(Long id) {

    //根据声音id获取声音信息，声音信息包含专辑id
    TrackInfo trackInfo = trackInfoMapper.selectById(id);

    //1 删除声音基本信息
    trackInfoMapper.deleteById(id);

    //2 删除声音统计数据
    LambdaQueryWrapper<TrackStat> wrapper = new LambdaQueryWrapper<TrackStat>();
    wrapper.eq(TrackStat::getTrackId, id);
    trackStatMapper.delete(wrapper);

    //3 修改专辑下面声音数量 -1
    Long albumId = trackInfo.getAlbumId();
    // 根据专辑id获取专辑信息
    AlbumInfo albumInfo = albumInfoService.getById(albumId);

    // 把专辑里面声音数量-1
    // 调用方法修改
    albumInfo.setIncludeTrackCount(albumInfo.getIncludeTrackCount()-1);
    albumInfoService.updateById(albumInfo);

    //4 删除腾讯云声音文件
    //删除声音媒体
    vodService.removeTrack(trackInfo.getMediaFileId());
}
```

删除声音文件方法

```java
@SneakyThrows
@Override
public void removeTrack(String mediaFileId) {
    Credential cred = new Credential(vodConstantProperties.getSecretId(), vodConstantProperties.getSecretKey());
    // 实例化要请求产品的client对象,clientProfile是可选的
    VodClient client = new VodClient(cred, "");
    // 实例化一个请求对象,每个接口都会对应一个request对象
    DeleteMediaRequest req = new DeleteMediaRequest();
    req.setFileId(mediaFileId);
    // 返回的resp是一个DeleteMediaResponse的实例，与请求对象对应
    DeleteMediaResponse response = client.DeleteMedia(req);
}
```



# 5、声音管理-修改声音

## 根据声音id查询接口

```java
/**
 * 根据Id 获取数据
 * @param id
 * @return
 */
@Operation(summary = "获取声音信息")
@GetMapping("getTrackInfo/{id}")
public Result<TrackInfo> getTrackInfo(@PathVariable Long id) {
    // 调用服务层方法
    TrackInfo trackInfo = trackInfoService.getById(id);
    return Result.ok(trackInfo);
}
```

## 根据声音id修改接口

```java
/**
 * 保存修改声音数据
 * @param id
 * @param trackInfoVo
 * @return
 */
@Operation(summary = "修改声音")
@PutMapping("updateTrackInfo/{id}")
public Result updateById(@PathVariable Long id,
                    @RequestBody @Validated TrackInfoVo trackInfoVo) {
    // 调用服务层方法
    trackInfoService.updateTrackInfo(id, trackInfoVo);
    return Result.ok();
}
```



```java
@Override
public void updateTrackInfo(Long id, TrackInfoVo trackInfoVo) {
    // 获取到声音对象
    TrackInfo trackInfo = this.getById(id);
    //    获取传递的fileId
    String mediaFileId = trackInfo.getMediaFileId();

    // 进行属性拷贝
    BeanUtils.copyProperties(trackInfoVo, trackInfo);

    // 获取声音信息 页面传递的fileId 与 数据库的 fileId 不相等就修改
    if (!trackInfoVo.getMediaFileId().equals(mediaFileId)) {
       // 说明已经修改过了.
       TrackMediaInfoVo trackMediaInfoVo =
             vodService.getTrackMediaInfo(trackInfoVo.getMediaFileId());
       // 判断对象不为空.
       if (null==trackMediaInfoVo){
          // 抛出异常
          throw new GuiguException(ResultCodeEnum.VOD_FILE_ID_ERROR);
       }
       trackInfo.setMediaUrl(trackMediaInfoVo.getMediaUrl());
       trackInfo.setMediaType(trackMediaInfoVo.getType());
       trackInfo.setMediaDuration(trackMediaInfoVo.getDuration());
       trackInfo.setMediaSize(trackMediaInfoVo.getSize());
       // 删除云点播声音
       vodService.removeTrack(mediaFileId);
    }
    // 修改数据
    this.updateById(trackInfo);
}
```



# 任务

1、完成专辑模块：添加、列表、删除和修改

2、完成声音模块：添加、列表、删除和修改