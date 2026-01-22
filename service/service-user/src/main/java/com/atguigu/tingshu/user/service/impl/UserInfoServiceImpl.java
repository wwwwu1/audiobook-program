package com.atguigu.tingshu.user.service.impl;

import com.alibaba.cloud.nacos.loadbalancer.NacosLoadBalancer;
import com.atguigu.tingshu.album.client.TrackInfoFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.user.*;
import com.atguigu.tingshu.user.mapper.*;
import com.atguigu.tingshu.user.service.UserInfoService;
import com.atguigu.tingshu.user.strategy.ItemTypeStrategy;
import com.atguigu.tingshu.user.strategy.StrategyFactory;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.joda.time.LocalDate;
import org.joda.time.LocalDateTime;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.Wrapper;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements UserInfoService {

    @Autowired
    private UserInfoMapper userInfoMapper;
    @Autowired
    private UserPaidTrackMapper userPaidTrackMapper;
    @Autowired
    private UserPaidAlbumMapper userPaidAlbumMapper;

    @Autowired
    private TrackInfoFeignClient trackInfoFeignClient;
    @Autowired
    private VipServiceConfigMapper vipServiceConfigMapper;
    @Autowired
    private UserVipServiceMapper userVipServiceMapper;


    @Override
    public UserInfoVo getUserInfoVoByUserId(Long userId) {
        // 获取到用户信息对象
        UserInfo userInfo = this.getById(userId);
        // 创建UserInfoVo 对象
        UserInfoVo userInfoVo = new UserInfoVo();
        // 属性拷贝
        BeanUtils.copyProperties(userInfo, userInfoVo);
        return userInfoVo;
    }

    //根据用户id，专辑id，声音id，来判断用户是否购买专辑，key值为声音id，v值为判断是否购买
    @Override
    public Map<Long, Integer> userIsPaidTrack(Long userId, Long albumId, List<Long> trackIdList) {
        LambdaQueryWrapper<UserPaidAlbum> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserPaidAlbum::getAlbumId, albumId);
        wrapper.eq(UserPaidAlbum::getUserId, userId);
        UserPaidAlbum userPaidAlbum = userPaidAlbumMapper.selectOne(wrapper);
        if (userPaidAlbum != null) {
            Map<Long, Integer> map = new HashMap<>();
            //如果用户购买了专辑，把所有声音的返回值设置为1
            trackIdList.forEach(trackId -> {
                map.put(trackId, 1);
            });
            return map;
        } else {
//3 如果用户没有购买专辑
            //，根据用户id + 声音id，用户是否购买声音user_paid_track
       /*SELECT * FROM
       user_paid_track upt
       WHERE upt.user_id=1 AND upt.track_id IN (111,666,999,555)*/
            LambdaQueryWrapper<UserPaidTrack> wrapper1 = new LambdaQueryWrapper<>();
            wrapper1.eq(UserPaidTrack::getUserId, userId);
            wrapper1.in(UserPaidTrack::getTrackId, trackIdList);
            List<UserPaidTrack> userPaidTrackList = userPaidTrackMapper.selectList(wrapper1);
            //4 用户购买声音，返回值1，没有购买返回值0
            //所有声音 trackIdList          1 2 3 4 5
            //购买声音 userPaidTrackList    1 2 3
            //遍历所有声音id集合
            Map<Long, Integer> map = new HashMap<>();
            trackIdList.forEach(trackId -> {
                //拿着遍历每个声音id，到购买声音集合比较，是否存在，如果存在返回1
                if (userPaidTrackList.contains(trackId)) {
                    map.put(trackId, 1);
                } else {
                    map.put(trackId, 0);
                }
            });
            return map;
        }
    }

    //进行判断用户是否购买过改专辑
    @Override
    public Boolean isPaidAlbum(Long userId, Long albumId) {
        LambdaQueryWrapper<UserPaidAlbum> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserPaidAlbum::getUserId, userId);
        wrapper.eq(UserPaidAlbum::getAlbumId, albumId);

        Long count = userPaidAlbumMapper.selectCount(wrapper);
        return count > 0;
//        UserPaidAlbum userPaidAlbum = userPaidAlbumMapper.selectOne(wrapper);
//        if (userPaidAlbum!=null){
//            return true;
//        }else {
//            return false;
//        }
    }

    //判断用户是否购买声音的操作
    @Override
    public Boolean isPaidTrack(Long userId, Long trackId) {
        LambdaQueryWrapper<UserPaidTrack> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserPaidTrack::getUserId, userId);
        wrapper.eq(UserPaidTrack::getTrackId, trackId);
        Long count = userPaidTrackMapper.selectCount(wrapper);
        return count > 0;
    }

    //根据用户id和专辑id来获取用户已经支付过的专辑id声音
    @Override
    public List<Long> findUserPaidTrackList(Long userId, Long albumId) {
         /*select up.track_id from
    user_paid_track up
    where up.user_id=1 and up.album_id=100*/
        LambdaQueryWrapper<UserPaidTrack> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserPaidTrack::getUserId, userId);
        wrapper.eq(UserPaidTrack::getAlbumId, albumId);
        List<UserPaidTrack> userPaidTrackList = userPaidTrackMapper.selectList(wrapper);
        // 获取到已购买的声音集合Id 列表
        List<Long> userPaidTrackIdList =
                userPaidTrackList.stream().map(UserPaidTrack::getTrackId).collect(Collectors.toList());

        return userPaidTrackIdList;
    }

    //处理用户购买信息的操作，//添加购买记录
    @Override
    public void savePaidRecord(UserPaidRecordVo userPaidRecordVo) {
        //获取购买类型
        //根据不同类型判断，不同类型做不同处理
        //1001-专辑 1002-声音 1003-vip会员
        String itemType = userPaidRecordVo.getItemType();

        if ("1001".equals(itemType)) {
            //如果是购买专辑
            //根据用户id + 专辑id查询表，数据是否存在
            LambdaQueryWrapper<UserPaidAlbum> wrapper = new LambdaQueryWrapper();
            wrapper.eq(UserPaidAlbum::getUserId, userPaidRecordVo.getUserId());
            wrapper.eq(UserPaidAlbum::getAlbumId, userPaidRecordVo.getItemIdList().get(0));

            UserPaidAlbum userPaidAlbum = userPaidAlbumMapper.selectOne(wrapper);

            if (userPaidAlbum != null) {
                //证明用户已经购买，不需要生成消费记录
                return;
            }
            //向user_paid_album表添加记录, 将数据进行初始化
            userPaidAlbum = new UserPaidAlbum();
            userPaidAlbum.setUserId(userPaidRecordVo.getUserId());
            userPaidAlbum.setAlbumId(userPaidRecordVo.getItemIdList().get(0));
            //  专辑Id 声音Id vip_service_config.id ==> order_detial.item_id;
            userPaidAlbum.setOrderNo(userPaidAlbum.getOrderNo());
            //将赋完值的数据加入到数据库种
            userPaidAlbumMapper.insert(userPaidAlbum);
        } else if ("1002".equals(itemType)) {
            //购买单个声音
            //  专辑Id 声音Id vip_service_config.id ==> order_detial.item_id;
            List<Long> itemIdList = userPaidRecordVo.getItemIdList();
            //远程调用专辑微服务，通过声音id来获取声音
            Result<TrackInfo> trackInfoResult = trackInfoFeignClient.getTrackInfo(itemIdList.get(0));
            TrackInfo trackInfo = trackInfoResult.getData();
            //进行遍历获取到的声音id，查看是否有购买过的数据
            itemIdList.forEach(itemIds -> {
                UserPaidTrack userPaidTrack = new UserPaidTrack();
                //声音id
                userPaidTrack.setUserId(itemIds);
                //订单编号
                userPaidTrack.setOrderNo(userPaidRecordVo.getOrderNo());
                //用户id
                userPaidTrack.setUserId(userPaidRecordVo.getUserId());
                //设置专辑的id
                userPaidTrack.setAlbumId(trackInfo.getAlbumId());
                userPaidTrackMapper.insert(userPaidTrack);
            });
        } else if ("1003".equals(itemType)) {
            //如果是购买vip
            Long userId = userPaidRecordVo.getUserId();
            //根据用户id获取用户的基本信息
            UserInfo userInfo = userInfoMapper.selectById(userId);
            //获取当前时间
            Date currentTime = new Date();

            //判断用户是否是vip
            // 用户不是vip  / 用户是vip但是过期了，修改用户vip状态值
            // 用户是vip没有过期，在之前过期时间基础之上续期处理
            Integer isVip = userInfo.getIsVip();
            //过期时间 2026-10-10   当前时间 2026-01-01
            Date vipExpireTime = userInfo.getVipExpireTime();
            if (isVip.intValue() == 1 && vipExpireTime.after(currentTime)) {
                currentTime = vipExpireTime;
            }
            //过期时间计算
            //根据vip的id查询开通月数
            Long id = userPaidRecordVo.getItemIdList().get(0);
            VipServiceConfig vipServiceConfig = vipServiceConfigMapper.selectById(id);
            Integer serviceMonth = vipServiceConfig.getServiceMonth();

            //假如开通一月，则为current——1
            Date expireDate = new LocalDateTime(currentTime).plusMonths(serviceMonth).toDate();

            //修改user_info用户vip状态
            userInfo.setIsVip(1);
            userInfo.setVipExpireTime(expireDate);
            userInfoMapper.updateById(userInfo);

            //添加用户购买vip的记录
            //创建对象
            UserVipService userVipService = new UserVipService();
            userVipService.setOrderNo(userPaidRecordVo.getOrderNo());
            userVipService.setUserId(userPaidRecordVo.getUserId());
            userVipService.setExpireTime(expireDate);
            userVipService.setStartTime(new Date());
            //进行对数据的保存
            userVipServiceMapper.insert(userVipService);
        }
    }
    @Autowired
    private StrategyFactory strategyFactory;
    /*@Override
    public void savePaidRecord(UserPaidRecordVo userPaidRecordVo) {
        //获取购买类型  1001  1002 1003
        String itemType = userPaidRecordVo.getItemType();
        ItemTypeStrategy itemTypeStrategy = strategyFactory.getItemTypeStrategy(itemType);

        itemTypeStrategy.savePaidRecord(userPaidRecordVo);
    }*/
}
