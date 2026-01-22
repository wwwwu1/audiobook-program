package com.atguigu.tingshu.user.strategy;

import com.atguigu.tingshu.vo.user.UserPaidRecordVo;

//抽象策略（Strategy）类
public interface ItemTypeStrategy {

    //添加购买记录的方法
    public void savePaidRecord(UserPaidRecordVo userPaidRecordVo);
}
