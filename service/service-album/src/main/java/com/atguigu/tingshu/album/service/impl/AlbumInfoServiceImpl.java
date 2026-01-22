package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.mapper.AlbumAttributeValueMapper;
import com.atguigu.tingshu.album.mapper.AlbumInfoMapper;
import com.atguigu.tingshu.album.mapper.AlbumStatMapper;
import com.atguigu.tingshu.album.mapper.TrackInfoMapper;
import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.common.cache.WwyzCache;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.rabbit.constant.MqConst;
import com.atguigu.tingshu.common.rabbit.service.RabbitService;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.AlbumStat;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.user.UserInfo;
import com.atguigu.tingshu.query.album.AlbumInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumAttributeValueVo;
import com.atguigu.tingshu.vo.album.AlbumInfoVo;
import com.atguigu.tingshu.vo.album.AlbumListVo;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.info.ProjectInfoProperties;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.PublicKey;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class AlbumInfoServiceImpl extends ServiceImpl<AlbumInfoMapper, AlbumInfo> implements AlbumInfoService {
    //对这三张表进行增删改查的操作
    /*AlbumInfoMapper
    AlbumAttributeValueMapper
    AlbumStatMapper*/
    @Autowired
    private AlbumInfoMapper albumInfoMapper;
    @Autowired
    private AlbumAttributeValueMapper albumAttributeValueMapper;
    @Autowired
    private AlbumStatMapper albumStatMapper;

    @Autowired
    private TrackInfoMapper trackInfoMapper;
    @Autowired
    private RabbitService rabbitService;

    @Autowired
    private RedissonClient redissonClient;
    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 进行专辑的插入数据库的操作
     *
     * @param albumInfoVo
     */
    @Override
    public void saveAlbumInfo(AlbumInfoVo albumInfoVo) {

        //创建一个java实体类对象进行对传入数据的封装操作
        AlbumInfo albumInfo = new AlbumInfo();
        //将vo里的相同字段传入给albumInfo的字段当中的操作
        BeanUtils.copyProperties(albumInfoVo, albumInfo);
        //userid和免费听取歌曲数目的2个字段没有，需要我们自己进行设置
        albumInfo.setUserId(1L);
        //不是免费专辑，设置前5集免费收听
        //获取专辑付费类型
        //0101-免费、0102-vip免费、0103-付费
        String payType = albumInfoVo.getPayType();
        //进行校验判断
        if (!"0101".equals(payType)) {
            //如果不免费则设置为试听5首免费
            albumInfo.setTracksForFree(5);
        }
        //调用mapper方法添加
        albumInfoMapper.insert(albumInfo);
        //2 添加专辑对应标签名称和标签值数据 album_attribute_value表
        List<AlbumAttributeValueVo> ValueVoList = albumInfoVo.getAlbumAttributeValueVoList();
        ValueVoList.forEach(albumAttributeValueVo -> {
            //将获取到的数据封装给albumAttributeValue对象进行传递给dao层进行数据库的添加
            AlbumAttributeValue albumAttributeValue = new AlbumAttributeValue();
            BeanUtils.copyProperties(albumAttributeValueVo, albumAttributeValue);
            // albumAttributeValueVo  转化为 albumAttributeValue
            albumAttributeValue.setAlbumId(albumInfo.getId());
            //将获取到的数据添加到数据库中
            albumAttributeValueMapper.insert(albumAttributeValue);
        });
        //3 添加专辑四个统计数据 album_stat
        //统计类型：0401-播放量 0402-订阅量 0403-购买量 0404-评论数
        //初始化统计数据
        //播放量

        //插入播放量
        //播放量
        this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_PLAY);
        //订阅量
        this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_SUBSCRIBE);
        //购买量
        this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_BROWSE);
        //评论数
        this.saveAlbumStat(albumInfo.getId(), SystemConstant.ALBUM_STAT_COMMENT);
        //作为发送端给发送mq消息，添加专辑数据到es里面,消息是专辑id
        //TODO 专辑是公开的，发送mq消息上架
        rabbitService.sendMessage(MqConst.EXCHANGE_ALBUM,MqConst.ROUTING_ALBUM_UPPER,albumInfo.getId());
    }

    //代码冗余度过高可以提取出来
    private void saveAlbumStat(Long albumId, String statType) {
        AlbumStat albumStat = new AlbumStat();
        albumStat.setStatNum(0);
        albumStat.setAlbumId(albumId);
        albumStat.setStatType(statType);
        albumStatMapper.insert(albumStat);
    }

    /**
     * 进行专辑列表的显示操作
     *
     * @param pageParam
     * @param albumInfoQuery
     * @return
     */
    @Override
    public IPage<AlbumListVo> findUserAlbumPage(Page<AlbumListVo> pageParam, AlbumInfoQuery albumInfoQuery) {
        return albumInfoMapper.findUserAlbumPage(pageParam, albumInfoQuery);
    }

    /**
     * 进行专辑的删除
     *
     * @param id
     */
    @Override
    public void removeAlbumInfoById(Long id) {
        //1 根据专辑id删除专辑基本信息
        //判断专辑下面是否包含声音，如果包含，不能删除专辑
        // 根据专辑id查询声音表track_info
        LambdaQueryWrapper<TrackInfo> wrapperTrackfo = new LambdaQueryWrapper<>();
        wrapperTrackfo.eq(TrackInfo::getAlbumId, id);
       /* 第一种方法：判断拿取到的集合是否为空
       List<TrackInfo> trackInfoList = trackInfoMapper.selectList(wrapperTrackfo);
        if (trackInfoList.isEmpty()) {
            throw new GuiguException(400, "该专辑下存在未删除声音！");
        }*/
        Long count = trackInfoMapper.selectCount(wrapperTrackfo);
        //做校验，如果专辑下面有音频则无法删除，抛出异常
        if (count > 0) {
            throw new GuiguException(400, "该专辑下存在未删除声音！");
        }

        albumInfoMapper.deleteById(id);
        //2 根据专辑id删除标签数据
        //delete from album_attribute_value where album_id=?
        LambdaQueryWrapper<AlbumAttributeValue> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AlbumAttributeValue::getAlbumId, id);
        albumAttributeValueMapper.delete(wrapper);

        //3 根据专辑id删除标签统计
        LambdaQueryWrapper<AlbumStat> wrapper1 = new LambdaQueryWrapper<>();
        wrapper1.eq(AlbumStat::getAlbumId, id);
        albumStatMapper.delete(wrapper1);
        //专辑发送端，进行消息数据的发送给search的服务端进行操作
        rabbitService.sendMessage(MqConst.EXCHANGE_ALBUM,MqConst.ROUTING_ALBUM_LOWER, id);

    }

    @Override
    public void updateAlbumInfo(Long id, AlbumInfoVo albumInfoVo) {
        //1 修改专辑基本信息
        AlbumInfo albumInfo = albumInfoMapper.selectById(id);
        //通过传递过来的参数进行修改，复制相同信息的操作
        BeanUtils.copyProperties(albumInfoVo, albumInfo);
        albumInfoMapper.updateById(albumInfo);

        //2修改专辑标签属性，由于无法存储专辑标签内容，所以要先删除专辑标签在进行添加的操作
        //2.1，进行标签属性的删除
        LambdaQueryWrapper<AlbumAttributeValue> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AlbumAttributeValue::getAlbumId, id);
        albumAttributeValueMapper.delete(wrapper);
        //2.2，对标签属性的插入数据的操作
        List<AlbumAttributeValueVo> list = albumInfoVo.getAlbumAttributeValueVoList();
        list.forEach(albumAttributeValueVo -> {
            AlbumAttributeValue albumAttributeValue = new AlbumAttributeValue();
            BeanUtils.copyProperties(albumAttributeValueVo, albumAttributeValue);
            albumAttributeValue.setAlbumId(id);//注意；专辑id，不要忘了
            albumAttributeValueMapper.insert(albumAttributeValue);
        });
    }

    //表单信息的回显操作
//    @Override
//    public AlbumInfo getAlbumInfoById(Long id) {
//        //1 查询redis缓存，看缓存是否有专辑数据
//        // "album:info:"
//        String key = RedisConstant.ALBUM_INFO_PREFIX+id;
//        //根据key再redis中查询数据是否存在
//        AlbumInfo albumInfo = (AlbumInfo)redisTemplate.opsForValue().get(key);
//
//        //如果没查到，证明redis里面没有数据，通过再mysql当中进行查找
//        if (albumInfo == null) {
//            try {
//            //查询mysql时候，防止缓存击穿问题，添加分布式锁
//            //获取锁对象
//            String lockKey = "lock:"+RedisConstant.ALBUM_INFO_PREFIX+id;
//            RLock rlock = redissonClient.getLock(lockKey);
//            //进行枷锁的操作
//                boolean tryLock = rlock.tryLock(3, 5, TimeUnit.SECONDS);
//                //如果加锁成功，则进行mysql的数据查询
//                if (tryLock){
//                    try {
//                    //查询mysql
//                    AlbumInfo albumInfoData = this.getAlbumInfoData(id);
//                    //将mysql查询到的数据添加到redis当中
//                    redisTemplate.opsForValue().set(key,albumInfoData,10,TimeUnit.MINUTES);
//                    //返回查询数据
//                    return albumInfoData;
//                    }finally {
//                        //最后执行解锁的操作
//                        rlock.unlock();
//                    }
//
//                }else {
//                    //进行自选的操作,进行递归，自己调用自己的操作，直到加锁成功
//                    return getAlbumInfoById(id);
//
//                }
//            } catch (InterruptedException e) {
//                throw new RuntimeException(e);
//            }
//        }else {
//            //如果查到数据，则直接返回再redis里面查询到的数据
//            return albumInfo;
//        }
//    }

    //第2中方法，使用自定义的注解加aop来实现操作
    @WwyzCache
    @Override
    public AlbumInfo getAlbumInfoById(Long id){
        //根据专辑id获取专辑基本信息
        AlbumInfo albumInfo = albumInfoMapper.selectById(id);

        if(albumInfo != null){
            //获取专辑里面标签（属性）信息
            LambdaQueryWrapper<AlbumAttributeValue> wrapper =
                    new LambdaQueryWrapper<>();
            wrapper.eq(AlbumAttributeValue::getAlbumId , id);
            List<AlbumAttributeValue> list = albumAttributeValueMapper.selectList(wrapper);
            //把查询出来标签信息，设置到专辑对象里面
            albumInfo.setAlbumAttributeValueVoList(list);
        }
        return albumInfo;
    }
    //抽取方法,将进行mysql的数据查询抽取出来，好观察代码的书写操作
    private AlbumInfo getAlbumInfoData(Long id) {
        //根据专辑id获取专辑基本信息
        AlbumInfo albumInfo = albumInfoMapper.selectById(id);

        if(albumInfo != null){
            //获取专辑里面标签（属性）信息
            LambdaQueryWrapper<AlbumAttributeValue> wrapper =
                    new LambdaQueryWrapper<>();
            wrapper.eq(AlbumAttributeValue::getAlbumId , id);
            List<AlbumAttributeValue> list = albumAttributeValueMapper.selectList(wrapper);
            //把查询出来标签信息，设置到专辑对象里面
            albumInfo.setAlbumAttributeValueVoList(list);
        }

        return albumInfo;
    }

    @Override
    public List<AlbumInfo> findUserAllAlbumList(long userId) {
        // 默认查看第一页
        Page<AlbumInfo> albumInfoPage = new Page<>(1, 100);

        // 设置查询条件
        LambdaQueryWrapper<AlbumInfo> wrapper = new LambdaQueryWrapper<>();
        //userId
        wrapper.eq(AlbumInfo::getUserId, userId);
        //专辑id排序
        wrapper.orderByDesc(AlbumInfo::getId);
        //select ai.id, ai.album_title  from  album_info ai
        wrapper.select(AlbumInfo::getId, AlbumInfo::getAlbumTitle);

        // 返回查询记录
        IPage<AlbumInfo> pageModel = albumInfoMapper.selectPage(albumInfoPage, wrapper);
        List<AlbumInfo> list = pageModel.getRecords();
        return list;
    }

    @Override
    public List<AlbumAttributeValue> findAlbumAttributeValueByAlbumId(Long albumId) {
        LambdaQueryWrapper<AlbumAttributeValue> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AlbumAttributeValue::getAlbumId, albumId);
        List<AlbumAttributeValue> albumAttributeValues = albumAttributeValueMapper.selectList(wrapper);

        return albumAttributeValues;
    }

    @Override
    public AlbumStatVo getAlbumCountData(Long albumId) {
        AlbumStatVo albumStatVo =  albumStatMapper.getAlbumCountMapper(albumId);
        return albumStatVo;
    }

}
