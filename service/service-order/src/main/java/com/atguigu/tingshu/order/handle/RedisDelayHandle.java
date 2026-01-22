package com.atguigu.tingshu.order.handle;

import com.atguigu.tingshu.common.rabbit.constant.MqConst;
import com.atguigu.tingshu.order.service.OrderInfoService;
import jakarta.annotation.PostConstruct;
import org.redisson.api.RBlockingQueue;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * @author admin
 */
@Component
public class RedisDelayHandle {
    @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private OrderInfoService orderInfoService;

    @PostConstruct
public void listener(){
        new Thread(() -> {
        //进行一直监听，知道他过期
        while (true){
            try {


                RBlockingQueue<String> blockingQueue = redissonClient.getBlockingQueue(MqConst.EXCHANGE_CANCEL_ORDER);
                String id = blockingQueue.take();
            //非空判断
                if(!StringUtils.isEmpty(id)) {
                    //如果30分钟，订单未支付则取消订单
                    orderInfoService.orderCancel(Long.parseLong(id));
                }
            }catch (Exception e){
                throw new RuntimeException(e);
            }
        }
        }, "thread name").start();
    }
}
