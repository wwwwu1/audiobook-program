package com.atguigu.tingshu.user.strategy.impl;

import com.atguigu.tingshu.album.client.TrackInfoFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.user.UserPaidTrack;
import com.atguigu.tingshu.user.mapper.UserPaidTrackMapper;
import com.atguigu.tingshu.user.strategy.ItemTypeStrategy;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 具体策略（Concrete Strategy）类
 *
 * @author admin
 */
@Slf4j
@Service("1002")
public class TrackStrategy implements ItemTypeStrategy {
    //购买声音的策略模式的信息
    @Autowired
    private UserPaidTrackMapper userPaidTrackMapper;

    @Autowired
    private TrackInfoFeignClient trackInfoFeignClient;

    /**
     * 处理购买项目类型为：声音
     *
     * @param userPaidRecordVo
     */
    @Override
    public void savePaidRecord(UserPaidRecordVo userPaidRecordVo) {
        //2.判断购买项目类型-处理声音
        //2.1 根据订单编号查询声音购买记录
        LambdaQueryWrapper<UserPaidTrack> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserPaidTrack::getOrderNo, userPaidRecordVo.getOrderNo());
        Long count = userPaidTrackMapper.selectCount(wrapper);
        if (count > 0) {
            //表示用户购买过专辑
            return;
        }
        //2.2 查询到声音购买记录为空则新增购买记录（循环批量新增）
        //2.2.1 远程调用专辑服务-根据声音ID查询声音对象-获取声音所属专辑ID
        Result<TrackInfo> trackInfoResult
                = trackInfoFeignClient.getTrackInfo(userPaidRecordVo.getItemIdList().get(0));
        TrackInfo trackInfo = trackInfoResult.getData();
        Long albumId = trackInfo.getAlbumId();
        //2.2.2 遍历购买项目ID集合批量新增声音购买记录
        userPaidRecordVo.getItemIdList().forEach(trackId->{
            UserPaidTrack userPaidTrack = new UserPaidTrack();
            userPaidTrack.setOrderNo(userPaidRecordVo.getOrderNo());
            userPaidTrack.setUserId(userPaidRecordVo.getUserId());
            userPaidTrack.setTrackId(trackId);
            userPaidTrack.setAlbumId(albumId);
            userPaidTrackMapper.insert(userPaidTrack);
        });

    }
}
