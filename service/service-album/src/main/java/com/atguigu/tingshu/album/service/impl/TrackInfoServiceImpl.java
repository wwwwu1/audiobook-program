package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.mapper.AlbumInfoMapper;
import com.atguigu.tingshu.album.mapper.TrackInfoMapper;
import com.atguigu.tingshu.album.mapper.TrackStatMapper;
import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.album.service.TrackInfoService;
import com.atguigu.tingshu.album.service.VodService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.album.TrackStat;
import com.atguigu.tingshu.model.search.AlbumInfoIndex;
import com.atguigu.tingshu.query.album.TrackInfoQuery;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.album.*;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import javax.sound.midi.Track;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.ObjDoubleConsumer;
import java.util.stream.Collectors;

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
    @Autowired
    private AlbumInfoMapper albumInfoMapper;
    @Qualifier("com.atguigu.tingshu.user.client.UserInfoFeignClient")
    @Autowired
    private UserInfoFeignClient userInfoFeignClient;

    //添加声音
    @Override
    public void saveTrackInfo(TrackInfoVo trackInfoVo, long l) {
        //1 添加声音基本信息  track_info
        TrackInfo trackInfo = new TrackInfo();
        //TrackInfoVo对象里面包含大部分的声音基本信息
        //TrackInfoVo -- TrackInfo
        BeanUtils.copyProperties(trackInfoVo, trackInfo);
        //设置用户的信息
        trackInfo.setUserId(l);
        // 审核状态 status
        trackInfo.setStatus(SystemConstant.TRACK_STATUS_PASS);
        //通过这个sql语句，获取到需要添加的专辑的声音信息
        //		select ti.order_num from track_info ti
        //		where ti.album_id=1
        //		order by ti.order_num desc
        //		limit 1
        // 声音排序 order_num
// 声音排序 order_num
        LambdaQueryWrapper<TrackInfo> wrapper = new LambdaQueryWrapper<TrackInfo>();
        //where ti.album_id=1
        wrapper.eq(TrackInfo::getAlbumId, trackInfoVo.getAlbumId());
        //order by ti.order_num desc
        wrapper.orderByDesc(TrackInfo::getOrderNum);
        // limit 1
        wrapper.last(" limit 1 "); //last方法在其后面的sql语句中拼接语句的操作
        //select order_num from ....，规定只查询那个字段的操作
        wrapper.select(TrackInfo::getOrderNum);
        TrackInfo trackInfoOrderNum = trackInfoMapper.selectOne(wrapper);
        //判断专辑总数是否为空，为空则变为1，不会空则在当前的总数中加1
        Integer orderNum = 1;
        if (trackInfoOrderNum != null) {
            orderNum = trackInfoOrderNum.getOrderNum() + 1;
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
        this.saveTrackStat(trackInfo.getId(), SystemConstant.TRACK_STAT_PLAY);
        this.saveTrackStat(trackInfo.getId(), SystemConstant.TRACK_STAT_COLLECT);
        this.saveTrackStat(trackInfo.getId(), SystemConstant.TRACK_STAT_PRAISE);
        this.saveTrackStat(trackInfo.getId(), SystemConstant.TRACK_STAT_COMMENT);
    }

    //获取声音列表的操作
    @Override
    public IPage<TrackListVo> findUserTrackPage(Page<TrackListVo> trackListVoPage, TrackInfoQuery trackInfoQuery) {
        return trackInfoMapper.findUserTrackPage(trackListVoPage, trackInfoQuery);
    }

    //进行删除声音的操作，不但要删除声音，还要修改专辑的总音数减1
    @Override
    public void removeTrackInfo(Long id) {
        //根据声音id获取声音信息，声音信息包含专辑id
        TrackInfo trackInfo = trackInfoMapper.selectById(id);

        //1 删除声音基本信息
        trackInfoMapper.deleteById(id);
        //根据id删除统计信息
        LambdaQueryWrapper<TrackStat> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TrackStat::getTrackId, id);
        trackStatMapper.delete(wrapper);

        //3 修改专辑下面声音数量 -1 ，先进行查询，在删除，不然就是拿到了null的数据，造成了空指针异常
        Long albumId = trackInfo.getAlbumId();
        AlbumInfo albumInfo = albumInfoMapper.selectById(albumId);
        // 把专辑里面声音数量-1
        // 调用方法修改
        albumInfo.setIncludeTrackCount(albumInfo.getIncludeTrackCount() - 1);
        albumInfoMapper.updateById(albumInfo);

        //4 删除腾讯云声音文件
        //删除声音媒体,注意
        vodService.removeTrack(trackInfo.getMediaFileId());
    }

    //修改声音的操作，修改了声音的基础数据，以及云点播传递的属性的修改
    @Override
    public void updateTrackInfo(Long id, TrackInfoVo trackInfoVo) {
        //1.先进行音频文件的修改
        TrackInfo trackInfo = trackInfoMapper.selectById(id);
        //    获取传递的fileId
        String mediaFileId = trackInfo.getMediaFileId();
        //进行修改文件的相同copy
        BeanUtils.copyProperties(trackInfoVo, trackInfo);
        //数据库里的file文件的id与前端传入的id进行比较，如果相同，则认定没有进行修改，否则人为修复
        if (!mediaFileId.equals(trackInfoVo.getMediaFileId())) {
            // 说明已经修改过了.
            TrackMediaInfoVo trackMediaInfoVo =
                    vodService.getTrackMediaInfo(trackInfoVo.getMediaFileId());
            // 判断对象不为空.
            if (trackMediaInfoVo == null) {
                // 抛出异常
                throw new GuiguException(ResultCodeEnum.VOD_FILE_ID_ERROR);
            }
            //将前端传递到的修改数据，封装传递给trackinfo容器中
            trackInfo.setMediaUrl(trackMediaInfoVo.getMediaUrl());
            trackInfo.setMediaType(trackMediaInfoVo.getType());
            trackInfo.setMediaDuration(trackMediaInfoVo.getDuration());
            trackInfo.setMediaSize(trackMediaInfoVo.getSize());
            //最后一部删除云点播里面传递的数据
            vodService.removeTrack(mediaFileId);
        }
        // 修改数据
        trackInfoMapper.updateById(trackInfo);
    }

    //根据专辑id获取声音的列表
    @Override
    public IPage<AlbumTrackListVo> findAlbumTrackPage(Page<AlbumTrackListVo> pageParam, Long albumId, Long userId) {
        IPage<AlbumTrackListVo> pageModel =
                trackInfoMapper.findAlbumTrackPage(pageParam, albumId);
        //对声音的集合里面的  每个声音，判断收费还是免费
        // isShowPaidMark=true收费   isShowPaidMark=false免费
        //判断专辑里面所有声音，是否需要付费，使用实体类isShowPaidMark属性，
        // isShowPaidMark=true收费  ，isShowPaidMark=false免费
        //根据专辑id获取专辑数据，为了后面使用方便
        AlbumInfo albumInfo = albumInfoService.getAlbumInfoById(albumId);
        Assert.notNull(albumInfo, "专辑数据不能为空");
        //分析过程
        //1 判断用户是否登录
        //如果用户没有登录则为只能观看免费的专辑
        if (userId == null) {

            //判断专辑不是免费的 （vip免费或者付费）
            //付费类型: 0101-免费、0102-vip免费、0103-付费
            String payType = albumInfo.getPayType();
            if (payType.equals("0101")) {
                List<AlbumTrackListVo> trackList = pageModel.getRecords();
                //专辑试听集数
                Integer tracksForFree = albumInfo.getTracksForFree();
                //通过stream流里面的filter方法来获取到收费的专辑
                List<AlbumTrackListVo> trackListVoPay = trackList.stream().filter(albumTrackListVo -> albumTrackListVo.getOrderNum().intValue() > tracksForFree).collect(Collectors.toList());
                if (CollectionUtils.isEmpty(trackListVoPay)) {
                    trackListVoPay.forEach(albumTrackListVo -> albumTrackListVo.setIsShowPaidMark(true));
                }
            }
        } else {
            //1.2 如果用户登录
            //标识，处理付费 true
            boolean isNeedPaid = false;
            //  免费专辑：观看
            //1.2.1 根据专辑类型判断
            //付费类型: 0101-免费、0102-vip免费、0103-付费
            String payType = albumInfo.getPayType();
            if (payType.equals("0102")) {
                //通过远程调用的方法来获取用户的基本信息
                Result<UserInfoVo> userInfoVoResult = userInfoFeignClient.getUserInfoVo(userId);
                UserInfoVo userInfoVo = userInfoVoResult.getData();
                if (userInfoVo == null) {
                    throw new GuiguException(ResultCodeEnum.LOGIN_AUTH);
                }
                // *如果用户普通用户（开通vip但是过期了），vip免费专辑不能观看，只能看试看声音
                // *如果用户开通vip并且没有过期，vip免费专辑可以观看
                // 开通vip 过期判断  user_info表
                //用户是否开通vip
                Integer isVip = userInfoVo.getIsVip();
                if (isVip == 0) {//没有开通
                    isNeedPaid = true; //付费
                }
                //如果用户开通了但是过期了，也修改为收费
                if (isVip == 1 && userInfoVo.getVipExpireTime().before(new Date())) {
                    isNeedPaid = true;
                }
            } else if (payType.equals("0103")) {
                // 专辑付费
                // 都需要付费才可以观看
                isNeedPaid = true;
            }
            //处理付费
            // 如果用户购买专辑，专辑里面所有声音都可以观看  user_paid_album
            // 如果用户只是购买专辑里面某些声音，只是购买的声音可以观看 user_paid_track
            /////// 判断用户是否购买过专辑或者声音，免费的
            if (isNeedPaid) {
                //1 把专辑下面所有声音，去掉试听集数
                List<AlbumTrackListVo> allTrackList = pageModel.getRecords();
                //试听集数
                Integer tracksForFree = albumInfo.getTracksForFree();
                List<AlbumTrackListVo> needPaidTrackList = allTrackList.stream().filter(albumTrackListVo -> albumTrackListVo.getOrderNum().intValue() > tracksForFree).collect(Collectors.toList());
                //2 远程调用：根据专辑id  或者 声音id 查询用户是否购买专辑  或者声音
                //List<AlbumTrackListVo> needPaidTrackList获取所有声音id
                // [1,2,3]   list
                List<Long> trackIdList = needPaidTrackList.stream().map(AlbumTrackListVo::getTrackId).collect(Collectors.toList());
                Result<Map<Long, Integer>> mapResult = userInfoFeignClient.userIsPaidTrack(albumId, trackIdList);
                Map<Long, Integer> map = mapResult.getData();
                // key声音id  value是1  0
                //needPaidTrackList遍历，得到每个声音id
                needPaidTrackList.forEach(trackListVo -> {
                    Long trackId = trackListVo.getTrackId();
                    //根据每个声音id，查询返回map集合 ，根据map返回结果1
                    //Integer isBuy = map.get(trackId);
                    boolean isBuy = map.get(trackId) == 1 ? false : true;
                    //设置false，否则true
                    trackListVo.setIsShowPaidMark(isBuy);
                });
            }
        }
        return pageModel;
    }

    //更新声音播放量
    @Override
    public void updateTrackStat(TrackStatMqVo trackStatMqVo) {
        Long trackId = trackStatMqVo.getTrackId();
        String statType = trackStatMqVo.getStatType();
        Integer count = trackStatMqVo.getCount();
        //查询
        LambdaQueryWrapper<TrackStat> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TrackStat::getTrackId, trackId);
        wrapper.eq(TrackStat::getStatType, statType);
        TrackStat trackStat = trackStatMapper.selectOne(wrapper);
//设置播放量
        trackStat.setStatNum(trackStat.getStatNum() + count);
//修改
        trackStatMapper.updateById(trackStat);
    }

    //获取用户声音分集购买支付列表
    @Override
    public List<Map<String, Object>> findUserTrackPaidList(Long trackId) {
        //1 根据trackId获取声音数据
        TrackInfo trackInfo = trackInfoMapper.selectById(trackId);
        //2 根据专辑id获取专辑对象
        AlbumInfo albumInfo = albumInfoMapper.selectById(trackInfo.getAlbumId());

        //3 远程调用：根据用户id + 专辑id获取用户购买过专辑里面声音id列表
        Result<List<Long>> userPaidTrackList = userInfoFeignClient.findUserPaidTrackList(trackInfo.getAlbumId());
        List<Long> trackIdPaidList = userPaidTrackList.getData();

        //4 把要显示声音列表，去掉购买过声音
        //查询本集后面集数声音
        //比如点击第2集，查询第2集后面声音
        LambdaQueryWrapper<TrackInfo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TrackInfo::getAlbumId, trackInfo.getAlbumId());
        //获取到的集数要大于数据库里的集数来获取到需要支付的集数
        wrapper.gt(TrackInfo::getOrderNum, trackInfo.getOrderNum());
        List<TrackInfo> trackInfoList = trackInfoMapper.selectList(wrapper);
        //获取本集后面所有声音id
        List<Long> allTrackIdList =
                trackInfoList.stream().map(TrackInfo::getId)
                        .collect(Collectors.toList());
        //最终显示声音id（去掉购买过声音id）
        List<Long> trackIdNoReaptList = new ArrayList<>();
        //如果用户没有购买过声音
        if (CollectionUtils.isEmpty(trackIdPaidList)) {
            //所有声音就是显示声音
            trackIdNoReaptList = allTrackIdList;
        } else {
            //购买过
            // trackIdPaidList:购买声音id  4 5
            // allTrackIdList:所有声音id   1 2 3 4 5  => 1 2 3
            //把所有声音id遍历，拿着遍历每一个id到购买过集合比较
            trackIdNoReaptList = allTrackIdList.stream().filter(trakcId -> !trackIdPaidList.contains(trackId)).collect(Collectors.toList());
            //5 封装显示结果，比如本集，后10集，后...集
            //约定，用户购买10集购买，每个用户一次最多可以购买50集
            // 构造声音分集购买数据列表
        }
        List<Map<String, Object>> list = new ArrayList<>();
        //本集
        if (trackIdNoReaptList.size() >= 0) {
            Map<String, Object> map = new HashMap<>();
            map.put("name", "本集");
            map.put("price", albumInfo.getPrice());
            map.put("trackCount", 0);
            list.add(map);
        }
        //本集后面集数 如果大于0  小于10
        if (trackIdNoReaptList.size() > 0 && trackIdNoReaptList.size() <= 10) {
            Map<String, Object> map = new HashMap<>();
            map.put("name", "后" + trackIdNoReaptList.size() + "集");
            //价格 = 单价*数量
            BigDecimal price = albumInfo.getPrice();
            int count = trackIdNoReaptList.size();
            BigDecimal totalPrice = price.multiply(new BigDecimal(count));
            map.put("price", totalPrice);
            map.put("trackCount", count);
            list.add(map);
        }
        //本集后面集数 如果大于10
        if (trackIdNoReaptList.size() > 10) {
            Map<String, Object> map = new HashMap<>();
            BigDecimal price = albumInfo.getPrice()
                    .multiply(new BigDecimal(10));
            map.put("name", "后10集");
            map.put("price", price);
            map.put("trackCount", 10);
            list.add(map);
        }
        // 后20集
        if (trackIdNoReaptList.size() > 10 && trackIdNoReaptList.size() <= 20) {
            Map<String, Object> map = new HashMap<>();
            int count = trackIdNoReaptList.size();
            BigDecimal price = albumInfo.getPrice().multiply(new BigDecimal(count));
            map.put("name", "后" + count + "集");
            map.put("price", price);
            map.put("trackCount", count);
            list.add(map);
        }
        if (trackIdNoReaptList.size() > 20) {
            Map<String, Object> map = new HashMap<>();
            BigDecimal price = albumInfo.getPrice().multiply(new BigDecimal(20));
            map.put("name", "后20集");
            map.put("price", price);
            map.put("trackCount", 20);
            list.add(map);
        }

        //后30集
        if (trackIdNoReaptList.size() > 20 && trackIdNoReaptList.size() <= 30) {
            Map<String, Object> map = new HashMap<>();
            int count = trackIdNoReaptList.size();
            BigDecimal price = albumInfo.getPrice().multiply(new BigDecimal(count));
            map.put("name", "后" + count + "集");
            map.put("price", price);
            map.put("trackCount", count);
            list.add(map);
        }
        if (trackIdNoReaptList.size() > 30) {
            Map<String, Object> map = new HashMap<>();
            BigDecimal price = albumInfo.getPrice().multiply(new BigDecimal(30));
            map.put("name", "后30集");
            map.put("price", price);
            map.put("trackCount", 30);
            list.add(map);
        }

        //后50集
        if (trackIdNoReaptList.size() > 30 && trackIdNoReaptList.size() <= 50) {
            Map<String, Object> map = new HashMap<>();
            int count = trackIdNoReaptList.size();
            BigDecimal price = albumInfo.getPrice().multiply(new BigDecimal(count));
            map.put("name", "后" + count + "集");
            map.put("price", price);
            map.put("trackCount", count);
            list.add(map);
        }
        // 最多购买50集;
        if (trackIdNoReaptList.size() > 50) {
            Map<String, Object> map = new HashMap<>();
            BigDecimal price = albumInfo.getPrice().multiply(new BigDecimal(50));
            map.put("name", "后50集");
            map.put("price", price);
            map.put("trackCount", 50);
            list.add(map);
        }

        return list;
    }

    //根据声音id，以及购买声音的集数来获取到声音的下拉列表
    @Override
    public List<TrackInfo> findPaidTrackInfoList(Long trackId, Integer trackCount) {
        //1 根据声音id获取声音对象
        //本集声音对象
        TrackInfo trackInfo = trackInfoMapper.selectById(trackId);
        //2 远程调用：根据专辑id + 用户id查询用户购买过专辑里面声音id列表
        Long albumId = trackInfo.getAlbumId();
        Result<List<Long>> userPaidTrackListResult = userInfoFeignClient.findUserPaidTrackList(albumId);
        List<Long> userPaidTrackIdList = userPaidTrackListResult.getData();
        //3 根据专辑id + 大于本集声音id + 去除购买声音id+获取集数
        List<TrackInfo> trackInfoList = new ArrayList<>();

        if (trackCount > 0) {
            //购买后多少集
            LambdaQueryWrapper<TrackInfo> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(TrackInfo::getAlbumId, albumId);
            wrapper.gt(TrackInfo::getOrderNum, trackInfo.getOrderNum());
            wrapper.orderByAsc(TrackInfo::getOrderNum);

            //去除购买声音
            //购买声音id集合 paidTrackIdList  4 5
            if (!CollectionUtils.isEmpty(userPaidTrackIdList)) {
                wrapper.notIn(TrackInfo::getId, userPaidTrackIdList);
            }
            //获取集数
            wrapper.last(" limit "+trackCount);
            //调用方法
            trackInfoList = trackInfoMapper.selectList(wrapper);
        }else {
            //如果无购买，则进行全局的购买
            trackInfoList.add(trackInfo);
        }
        return trackInfoList;
    }

    /**
     * 初始化统计数量
     *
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
