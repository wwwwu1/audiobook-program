# 复习

## 背诵题目

* docker常用命令
* Map集合常用实现类有哪些
* HashMap底层结构和线程安全解决
* CurrentHashMap底层机制

* Redis支持数据类型有哪些？大于等于6种

string  list  set  hash  zset  bitmap  geo

* Linux常用命令

-- 文件相关

-- 进程相关 

-- 端口号相关   netstat  

-- 授权相关 chmod



# 1、搭建项目前端环境

## 1.1 前后端分离开发

* 首先，有接口文档，在这个文档规定接口功能，接口地址，传递参数和返回结果
* 其次，后端根据接口文档开发接口
* 第三，前端根据文档开发页面部分
* 最后，都开发完成之后，前端调用后端开发好的接口进行最终的测试

![image-20251226091357799](image/image-20251226091357799.png)

## 1.2 搭建前端环境用于测试

* 我们听书项目运行在微信小程序中
* 腾讯为了方便开发人员开发微信小程序，提供微信开发者工具，安装这个工具，使用这个工具模拟微信小程序员运行环境

### 安装微信开发者工具

![image-20251226092219697](image/image-20251226092219697.png)



### 使用微信开发者工具导入前端代码

* 找到前端代码

![image-20251226092407717](image/image-20251226092407717.png)

* 解压到目录中

![image-20251226092451303](image/image-20251226092451303.png)

* 使用微信开发者工具导入

选择小程序，点击 加号

![image-20251226092558437](image/image-20251226092558437.png)



导入前端代码

![image-20251226092644376](image/image-20251226092644376.png)

注册appid（许可证）

有两种方式：

**第一种 点击注册，注册微信小程序正式号**

![image-20251226093136877](image/image-20251226093136877.png)

**第二种 点击测试号，注册用于测试使用的**

https://mp.weixin.qq.com/wxamp/sandbox?doc=1

![image-20251226093352195](image/image-20251226093352195.png)



![image-20251226092816802](image/image-20251226092816802.png)



最终效果：

![image-20251226093803316](image/image-20251226093803316.png)



## 1.3 测试

* 启动网关服务
* 启动专辑微服务模块

![image-20251226094901275](image/image-20251226094901275.png)

![image-20251226095238769](image/image-20251226095238769.png)



## 注意

* 因为我们只是开发后端，前端已经写好了
* 所以我们后端接口路径和数据要和前端保持一致，否则前端请求不到

比如分类接口名称必须是这样的

```
 "categoryName":  "音乐",  
 "categoryId":      1,                      
 "categoryChild":  []
```



## 80端口占用问题

**第一种 找到windows占用80端口进程，结束**

打开cmd窗口，输入命令 netstat -ano找到占用80端口进程号

![image-20251226102103093](image/image-20251226102103093.png)



**第二种 修改代码端口号，前端项目端口号和网关端口号**

* 修改网关服务端口号

![image-20251226102222226](image/image-20251226102222226.png)

* 修改前端代码请求端口号

![image-20251226102340702](image/image-20251226102340702.png)



# 2、专辑管理功能

## 2.1 添加专辑

### 接口：根据一级分类id获取标签属性信息

下面图里面参数2 就是一级分类id

![image-20251226103118584](image/image-20251226103118584.png)

![image-20251226103315031](image/image-20251226103315031.png)



**表结构**

![image-20251226103801916](image/image-20251226103801916.png)

#### BaseCategoryApiController

```java
//根据一级分类id获取标签名称和标签值
@Operation(summary = "根据一级分类Id 查询分类属性数据")
@GetMapping("findAttribute/{category1Id}")
public Result<List<BaseAttribute>> findAttribute(@PathVariable Long category1Id) {

    List<BaseAttribute> list = baseCategoryService.findAttribute(category1Id);

    return Result.ok(list);
}
```

#### service

```java
////根据一级分类id获取标签名称和标签值
@Override
public List<BaseAttribute> findAttribute(Long category1Id) {
    return baseAttributeMapper.findAttribute(category1Id);
}
```

#### mapper

```xml
<?xml version="1.0" encoding="UTF-8" ?>
<!DOCTYPE mapper
        PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
        "http://mybatis.org/dtd/mybatis-3-mapper.dtd">


<mapper namespace="com.atguigu.tingshu.album.mapper.BaseAttributeMapper">
    <!--因为查询结果是一对多关系，使用mybatis封装一对多数据，自定义返回结果 -->
    <!--一的部分-->
    <resultMap id="baseAttributeMap"
                    type="com.atguigu.tingshu.model.album.BaseAttribute"
                    autoMapping="true">
        <id property="id" column="id"></id>
        <!--<result property="category1Id" column="category1_id"></result>-->

        <!--多的部分-->
        <collection property="attributeValueList"
                    ofType="com.atguigu.tingshu.model.album.BaseAttributeValue"
                    autoMapping="true">
            <id property="id" column="attribute_value_id"></id>


        </collection>

    </resultMap>
    <!--根据一级分类id获取标签名称和对应标签值-->
    <select id="findAttribute" resultMap="baseAttributeMap">
        select
            ba.id,
            ba.attribute_name,
            ba.category1_id,
            bav.id attribute_value_id,
            bav.value_name,
            bav.attribute_id
        from
            base_attribute ba
                inner join base_attribute_value bav on ba.id = bav.attribute_id
        where ba.category1_id = #{category1Id}
        order by ba.id
    </select>
</mapper>
```



### 接口：添加专辑

#### 表结构分析

* 添加专辑数据向哪些表添加

```
album_info：            专辑基本信息
album_attribute_value： 专辑对应标签名称和标签值
album_stat：            专辑统计数据
```



#### 在AlbumInfoApiController

```java
@Tag(name = "专辑管理")
@RestController
@RequestMapping("api/album/albumInfo")
@SuppressWarnings({"all"})
public class AlbumInfoApiController {
    //api/album/albumInfo/saveAlbumInfo
    @Autowired
    private AlbumInfoService albumInfoService;

    //添加接口
    @Operation(summary = "新增专辑")
    @PostMapping("saveAlbumInfo")
    public Result saveAlbumInfo(@Validated @RequestBody AlbumInfoVo albumInfoVo) {
       //调用service方法添加
       albumInfoService.saveAlbumInfo(albumInfoVo);
       return Result.ok();
    }
}
```

#### service

```java
@Slf4j
@Service
@SuppressWarnings({"all"})
public class AlbumInfoServiceImpl extends ServiceImpl<AlbumInfoMapper, AlbumInfo> implements AlbumInfoService {

    @Autowired
    private AlbumInfoMapper albumInfoMapper;

    @Autowired
    private AlbumAttributeValueMapper albumAttributeValueMapper;

    @Autowired
    private AlbumStatMapper albumStatMapper;

    //添加专辑
    @Override
    @Transactional
    public void saveAlbumInfo(AlbumInfoVo albumInfoVo) {
       //1 添加专辑基本信息 album_info：
       //AlbumInfoVo --  AlbumInfo
       AlbumInfo albumInfo = new AlbumInfo();
       BeanUtils.copyProperties(albumInfoVo, albumInfo);
       //有两个数据需要自己设置
       //当前用户id
       //TODO  因为没有实现登录，用户id临时写固定，后续修改
       albumInfo.setUserId(1L);
       //不是免费专辑，设置前5集免费收听
       //获取专辑付费类型
       //0101-免费、0102-vip免费、0103-付费
       String payType = albumInfo.getPayType();
       // 0101
       if(!SystemConstant.ALBUM_PAY_TYPE_FREE.equals(payType)) {
          albumInfo.setTracksForFree(5);
       }
       //调用mapper方法添加
       albumInfoMapper.insert(albumInfo);

       //2 添加专辑对应标签名称和标签值数据 album_attribute_value：
       List<AlbumAttributeValueVo> valueVoList =
             albumInfoVo.getAlbumAttributeValueVoList();

       valueVoList.forEach(albumAttributeValueVo -> {
          AlbumAttributeValue albumAttributeValue = new AlbumAttributeValue();
          // albumAttributeValueVo  -- albumAttributeValue
          BeanUtils.copyProperties(albumAttributeValueVo, albumAttributeValue);
          //设置专辑id
          albumAttributeValue.setAlbumId(albumInfo.getId());
          albumAttributeValueMapper.insert(albumAttributeValue);
       });

       //3 添加专辑四个统计数据 album_stat
       //统计类型：0401-播放量 0402-订阅量 0403-购买量 0403-评论数
       //初始化统计数据
       //播放量
       this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_PLAY);
       //订阅量
       this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_SUBSCRIBE);
       //购买量
       this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_BROWSE);
       //评论数
       this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_COMMENT);
    }

    /**
     * 初始化统计数据
     * @param albumId
     * @param statType
     */
    private void saveAlbumStat(Long albumId, String statType) {
       AlbumStat albumStat = new AlbumStat();
       albumStat.setAlbumId(albumId);
       albumStat.setStatType(statType);
       albumStat.setStatNum(0);
       albumStatMapper.insert(albumStat);
    }
}
```



### 题目：一次性向表添加100w条数据，如何提高速度

第一，多线程 ，比如创建100个线程

第二，批量添加，每1w条数据添加一次

第三，临时删除表索引，添加之后再创建出来



## 2.2 专辑列表

![image-20251226152454028](image/image-20251226152454028.png)

### 在AlbumInfoApiController

```java
//列表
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
    IPage<AlbumListVo> pageModel = albumInfoService.findUserAlbumPage(pageParam,albumInfoQuery);
    return Result.ok(pageModel);
}
```

### service

```java
//专辑列表
@Override
public IPage<AlbumListVo> findUserAlbumPage(Page<AlbumListVo> pageParam, AlbumInfoQuery albumInfoQuery) {
    
    return albumInfoMapper.findUserAlbumPage(pageParam,albumInfoQuery);
}
```

### mapper

```java
@Mapper
public interface AlbumInfoMapper extends BaseMapper<AlbumInfo> {

    IPage<AlbumListVo> findUserAlbumPage(Page<AlbumListVo> pageParam, 
                                         @Param("vo") AlbumInfoQuery albumInfoQuery);
}
```



### 行变列实现

* **分组 + 判断 + 聚合函数**

![image-20251226155542904](image/image-20251226155542904.png)

上面图数据

第一步 根据专辑id进行分组，上面分为两组

第二步 if根据0401 0402 0403 0404 进行判断，if判断对每组里面所有数据都判断

第三步 获取最大值 ，使用max实现

```sql
select 
	ai.id,ai.album_title,
	
	max(if(ast.stat_type='0401',ast.stat_num,0)) as a1,
	max(if(ast.stat_type='0402',ast.stat_num,0)) as a2,
	max(if(ast.stat_type='0403',ast.stat_num,0)) AS a3,
	max(if(ast.stat_type='0404',ast.stat_num,0)) AS a4
from 
album_info ai inner join album_stat ast on ai.id=ast.album_id

group by ai.id
```

**细节：**

分组语句时候，select后面出现：**分组字段、聚合函数、重复数据**

```xml
<select id="findUserAlbumPage" resultType="com.atguigu.tingshu.vo.album.AlbumListVo">
    select
    album.id as albumId,
    album.album_title,
    album.cover_url,
    album.include_track_count,
    album.is_finished,
    max(if(stat.stat_type = '0401', stat_num, 0)) playStatNum,
    max(if(stat.stat_type = '0402', stat_num, 0)) subscribeStatNum,
    max(if(stat.stat_type = '0403', stat_num, 0)) buyStatNum,
    max(if(stat.stat_type = '0404', stat_num, 0)) commentStatNum
    from album_info album
    inner join album_stat stat
    on stat.album_id = album.id

    <where>
        <if test="vo.userId!=null">
            album.user_id = #{vo.userId}
        </if>
        <if test="vo.status!=null and vo.status!=''">
            and album.status = #{vo.status}
        </if>
        <if test="vo.albumTitle!=null and vo.albumTitle !=''">

            and album.album_title like concat('%',#{vo.albumTitle},'%')
        </if>
        and album.is_deleted = 0
    </where>

    group by album.id
    order by album.id desc
</select>
```



## 2.3 专辑删除

* 根据专辑id删除，向哪些表添加了数据，删除这些表数据

![image-20251226162527081](image/image-20251226162527081.png)

* 删除三张表数据

```java
/**
 * 根据专辑id删除专辑数据
 * @param id
 * @return
 */
@Operation(summary = "删除专辑信息")
@DeleteMapping("removeAlbumInfo/{id}")
public Result removeAlbumInfoById(@PathVariable Long id) {
    albumInfoService.removeAlbumInfoById(id);
    return Result.ok();
}
```



```java
//删除专辑
@Override
public void removeAlbumInfoById(Long id) {
    //1 根据专辑id删除专辑基本信息
    //判断专辑下面是否包含声音，如果包含，不能删除专辑
    // 根据专辑id查询声音表track_info
    LambdaQueryWrapper<TrackInfo> wrapperTrackInfo = new LambdaQueryWrapper<>();
    wrapperTrackInfo.eq(TrackInfo::getAlbumId, id);
    //List<TrackInfo> trackInfoList = trackInfoMapper.selectList(wrapperTrackInfo);
    Long count = trackInfoMapper.selectCount(wrapperTrackInfo);
    if(count > 0){//专辑下面有声音，不能删除
       throw new GuiguException(400, "该专辑下存在未删除声音！");
    }
    albumInfoMapper.deleteById(id);

    //2 根据专辑id删除标签数据
    //delete from album_attribute_value where album_id=?
    LambdaQueryWrapper<AlbumAttributeValue> wrapper = new LambdaQueryWrapper<>();
    wrapper.eq(AlbumAttributeValue::getAlbumId , id);
    albumAttributeValueMapper.delete(wrapper);

    //3 根据专辑id删除统计数据
    LambdaQueryWrapper<AlbumStat> wrapperAlbumStat = new LambdaQueryWrapper<>();
    wrapperAlbumStat.eq(AlbumStat::getAlbumId , id);
    albumStatMapper.delete(wrapperAlbumStat);
}
```



# 任务

## 1 代码任务

* 专辑添加
* 专辑列表
* 专辑删除



## 2 常见题目

* **一次性向表添加100w条数据，如何提高速度**

* **如何使用sql语句实现行变列**
* **分组sql语句编写规范（分组select后面出现什么）**

* **单表查询哪些情况索引失效**

* **多表查询优化（左外连接和内连接）**

-- 内连接mysql自动优化，把小表作为驱动表，创建索引一般两张表都创建

-- 左外连接，左边表驱动表使用小表，右边是被驱动，在被驱动创建索引

