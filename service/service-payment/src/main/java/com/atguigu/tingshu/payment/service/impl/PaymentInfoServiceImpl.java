package com.atguigu.tingshu.payment.service.impl;

import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.model.payment.PaymentInfo;
import com.atguigu.tingshu.order.client.OrderInfoFeignClient;
import com.atguigu.tingshu.payment.mapper.PaymentInfoMapper;
import com.atguigu.tingshu.payment.service.PaymentInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.annotation.AccessType;
import org.springframework.stereotype.Service;

@Service
@SuppressWarnings({"all"})
public class PaymentInfoServiceImpl extends ServiceImpl<PaymentInfoMapper, PaymentInfo> implements PaymentInfoService {

   @Autowired
   private OrderInfoFeignClient orderInfoFeignClient;
    @Override
    public PaymentInfo savePaymentInfo(String paymentType, String orderNo, Long userId) {
        PaymentInfo paymentInfo = new PaymentInfo();
        paymentInfo.setUserId(userId); //用户id
        paymentInfo.setPaymentType(paymentType); //支付类型：订单  充值
        paymentInfo.setOrderNo(orderNo); //订单编号

        //远程调用：根据orderNo查询订单数据
        Result<OrderInfo> orderInfoResult = orderInfoFeignClient.getOrderInfo(orderNo);
        OrderInfo orderInfo = orderInfoResult.getData();
        paymentInfo.setContent(orderInfo.getOrderTitle());//订单名称
        paymentInfo.setAmount(orderInfo.getOrderAmount()); //支付金额
        //1401-未支付 1402-已支付
        paymentInfo.setPaymentStatus(SystemConstant.PAYMENT_STATUS_UNPAID);

        //this.save(paymentInfo)
        baseMapper.insert(paymentInfo);

        return paymentInfo;
    }
}
