package com.atguigu.tingshu.user.service;

import com.atguigu.tingshu.model.user.UserInfo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Map;

public interface UserInfoService extends IService<UserInfo> {

    UserInfoVo getUserInfoVoByUserId(Long userId);

    Map<Long, Integer> userIsPaidTrack(Long userId, Long albumId, List<Long> trackIdList);

    Boolean isPaidAlbum(Long userId, Long albumId);

    Boolean isPaidTrack(Long userId, Long trackId);

    List<Long> findUserPaidTrackList(Long userId, Long albumId);

    void savePaidRecord(UserPaidRecordVo userPaidRecordVo);
}
