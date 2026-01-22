package com.atguigu.tingshu.account.service.impl;

import com.atguigu.tingshu.account.mapper.UserAccountDetailMapper;
import com.atguigu.tingshu.account.mapper.UserAccountMapper;
import com.atguigu.tingshu.account.service.UserAccountService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.model.account.UserAccount;
import com.atguigu.tingshu.model.account.UserAccountDetail;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.math.BigDecimal;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class UserAccountServiceImpl extends ServiceImpl<UserAccountMapper, UserAccount> implements UserAccountService {

    @Autowired
    private UserAccountMapper userAccountMapper;
    @Autowired
    private UserAccountDetailMapper userAccountDetailMapper;

    @Override
    public void initUserAccount(Long userId) {
        UserAccount userAccount = new UserAccount();
        userAccount.setUserId(userId);
        userAccountMapper.insert(userAccount);
    }

    //检查及扣减账户余额
    @Override
    public void checkAndDeduct(AccountLockVo accountDeductVo) {
        //1 检查余额是否充足，如果充足扣减
    /*UPDATE user_account
    SET total_amount = total_amount - 10,
          available_amount = available_amount - 10
    WHERE
          user_id = 1997194366975852550
    AND available_amount >= 10
    AND is_deleted = 0*/
        //根据userId查询账户信息
        LambdaQueryWrapper<UserAccount> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserAccount::getUserId, accountDeductVo.getUserId());

        UserAccount userAccount = userAccountMapper.selectOne(wrapper);
        //设置修改值
        userAccount.setTotalAmount(userAccount.getTotalAmount().subtract(accountDeductVo.getAmount()));

        userAccount.setAvailableAmount(userAccount.getAvailableAmount().subtract(accountDeductVo.getAmount()));

        //封装修改条件
        LambdaQueryWrapper<UserAccount> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(UserAccount::getUserId, accountDeductVo.getUserId());
        queryWrapper.ge(UserAccount::getTotalAmount, accountDeductVo.getAmount());


        //调用方法，返回影响行数

        int count = userAccountMapper.update(userAccount, queryWrapper);
        if (count == 0) {//如果余额不足，提示用户
            throw new GuiguException(400, "账户余额不足！");
        }
        //3 添加余额操作记录
        this.addUserAccountDetail(
                accountDeductVo.getUserId(),
                accountDeductVo.getContent(),
                SystemConstant.ACCOUNT_TRADE_TYPE_MINUS,
                accountDeductVo.getAmount(),
                accountDeductVo.getOrderNo()
        );
    }

    @Override
    public BigDecimal getAvailableAmount(Long userId) {
        LambdaQueryWrapper<UserAccount> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserAccount::getUserId,userId);
        wrapper.select(UserAccount::getAvailableAmount);
        UserAccount userAccount = userAccountMapper.selectOne(wrapper);
        Assert.notNull(userAccount, "用户账户不存在，请联系管理员！");
      return userAccount.getAvailableAmount();
    }

    /**
     * 记录用户账户信息
     *
     * @param userId
     * @param title
     * @param tradeType
     * @param amount
     * @param orderNo
     */
    private void addUserAccountDetail(Long userId,
                                      String title,
                                      String tradeType,
                                      BigDecimal amount,
                                      String orderNo) {
        UserAccountDetail userAccountDetail = new UserAccountDetail();
        userAccountDetail.setUserId(userId);
        userAccountDetail.setTitle(title);
        userAccountDetail.setTradeType(tradeType);
        userAccountDetail.setAmount(amount);
        userAccountDetail.setOrderNo(orderNo);
        userAccountDetailMapper.insert(userAccountDetail);
    }
}
