package com.atguigu.tingshu.order.service.impl;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.account.client.UserAccountFeignClient;
import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.TrackInfoFeignClient;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.rabbit.constant.MqConst;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.order.OrderDerate;
import com.atguigu.tingshu.model.order.OrderDetail;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.model.user.VipServiceConfig;
import com.atguigu.tingshu.order.helper.SignHelper;
import com.atguigu.tingshu.order.mapper.OrderDerateMapper;
import com.atguigu.tingshu.order.mapper.OrderDetailMapper;
import com.atguigu.tingshu.order.mapper.OrderInfoMapper;
import com.atguigu.tingshu.order.service.OrderInfoService;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.user.client.VipServiceConfigFeignClient;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import com.atguigu.tingshu.vo.order.OrderDerateVo;
import com.atguigu.tingshu.vo.order.OrderDetailVo;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBlockingQueue;
import org.redisson.api.RDelayedQueue;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@SuppressWarnings({"all"})
public class OrderInfoServiceImpl extends ServiceImpl<OrderInfoMapper, OrderInfo> implements OrderInfoService {

    @Autowired
    private OrderInfoMapper orderInfoMapper;

    @Autowired
    private UserInfoFeignClient userInfoFeignClient;

    @Autowired
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Autowired
    private VipServiceConfigFeignClient vipServiceConfigFeignClient;

    @Autowired
    private TrackInfoFeignClient trackInfoFeignClient;

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private UserAccountFeignClient userAccountFeignClient;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private OrderDerateMapper orderDerateMapper;

    @Autowired
    private RedissonClient redissonClient;

    //跳转结算页面
    @Override
    public OrderInfoVo trade(Long userId, TradeVo tradeVo) {

//向redis添加一条数据，key是userId，value是唯一值
        String key = "user:trade:" + userId;
        String value = UUID.randomUUID().toString().replace("-", "");

        redisTemplate.opsForValue().set(key, value);
        //远程调用获取用户信息
        Result<UserInfoVo> userInfoVoResult = userInfoFeignClient.getUserInfoVo(userId);
        UserInfoVo userInfoVo = userInfoVoResult.getData();
        Assert.notNull(userInfoVo, "用户不存在");
        //2 初始化对象
        //  订单原始金额
        BigDecimal originalAmount = new BigDecimal("0.00");
        //  优惠总金额
        BigDecimal derateAmount = new BigDecimal("0.00");
        //  订单最终总价
        BigDecimal orderAmount = new BigDecimal("0.00");
        List<OrderDetailVo> orderDetailVoList = new ArrayList<>();
        //  订单减免明细列表
        List<OrderDerateVo> orderDerateVoList = new ArrayList<>();
        //3 判断购买类型
        //付款项目类型: 1001-专辑 1002-声音 1003-vip会员
        String itemType = tradeVo.getItemType();
        //购买专辑
        if ("1001".equals(itemType)) {
            //远程调用：根据用户id和专辑id，判断用户是否购买专辑
            Result<Boolean> booleanResult =
                    userInfoFeignClient.isPaidAlbum(tradeVo.getItemId());
            Boolean isPaid = booleanResult.getData();
            if (isPaid) {
                //如果为true，则标识用户购买过专辑
                throw new GuiguException(ResultCodeEnum.REPEAT_BUY_ERROR);
            }
            //如果没有则进行用户的购买操作
            //根据专辑id获取专辑信息
            Result<AlbumInfo> albumInfoByIdResult = albumInfoFeignClient.getAlbumInfoById(tradeVo.getItemId());
            AlbumInfo albumInfo = albumInfoByIdResult.getData();
            //使用断言进行操作，判断专辑是否存在
            Assert.notNull(albumInfo, "专辑不存在");
            //判断用户是否是vip用户，如果不是vip使用普通折扣，如果是vip使用vip折扣
            //最终：计算专辑三个金额，原始金额，优惠金额，最终金额
            //如果用户不是vip
            if (userInfoVo.getIsVip().intValue() == 0) {
                //不是vip
                //原始金额则为
                originalAmount = albumInfo.getPrice();
                //优惠金额
                //判断专辑是否打折
                if (albumInfo.getDiscount().intValue() != -1) {
                    //打折的操作
                    // （原始金额*(10-折扣)）/ 10
                    // + originalAmount.add()
                    // - originalAmount.subtract()
                    // * originalAmount.multiply()
                    // / originalAmount.divide()
                    //根据打折计算出优惠的总金额，
                    derateAmount = originalAmount.multiply(new BigDecimal("10").subtract(albumInfo.getDiscount()))
                            .divide(new BigDecimal("10"), 2, RoundingMode.HALF_UP);
                }
                //最终金额=原始金额-优惠后的金额
                orderAmount = originalAmount.subtract(derateAmount);
            } else {
                //用户是vip
                originalAmount = albumInfo.getPrice();
                //优惠金额
                if (albumInfo.getVipDiscount().intValue() != -1) {
                    // 100 8折 优惠20
                    // （原始金额*(10-折扣)）/ 10
                    // + originalAmount.add()
                    // - originalAmount.subtract()
                    // * originalAmount.multiply()
                    // / originalAmount.divide()
                    derateAmount = originalAmount.multiply(
                                    new BigDecimal("10")
                                            .subtract(albumInfo.getVipDiscount()))
                            .divide(new BigDecimal("10"), 2,
                                    RoundingMode.HALF_UP);
                }
                //最终金额=原始金额-优惠后的金额
                orderAmount = originalAmount.subtract(derateAmount);
            }
            //List<OrderDetailVo> orderDetailVoList = new ArrayList<>();
            OrderDetailVo orderDetailVo = new OrderDetailVo();
            //专辑id
            orderDetailVo.setItemId(tradeVo.getItemId());
            //专辑名称
            orderDetailVo.setItemName(albumInfo.getAlbumTitle());
            //专辑封面
            orderDetailVo.setItemUrl(albumInfo.getCoverUrl());
            //专辑原始价格
            orderDetailVo.setItemPrice(albumInfo.getPrice());
            //放到集合
            orderDetailVoList.add(orderDetailVo);
            //  订单减免明细列表
            if (originalAmount.subtract(orderAmount).doubleValue() != 0) {
                //用户余额充足
                OrderDerateVo orderDerateVo = new OrderDerateVo();
                orderDerateVo.setDerateType(SystemConstant.ORDER_DERATE_ALBUM_DISCOUNT);
                orderDerateVo.setDerateAmount(originalAmount.subtract(orderAmount));
                orderDerateVoList.add(orderDerateVo);
            }
        } else if ("1003".equals(itemType)) {
            // 获取开通vip的id，表示用户购买vip
            Long itemId = tradeVo.getItemId();
//远程调用：根据vip的id获取开通vip信息
            Result<VipServiceConfig> vipServiceConfigResult = vipServiceConfigFeignClient.getVipServiceConfig(itemId);
            VipServiceConfig vipServiceConfig = vipServiceConfigResult.getData();
            Assert.notNull(vipServiceConfig, "用户不是vip，vip数据为空");
            //原始金额
            originalAmount = vipServiceConfig.getPrice();
            //优惠金额
            derateAmount = vipServiceConfig.getPrice()
                    .subtract(vipServiceConfig.getDiscountPrice());
            //最终
            orderAmount = originalAmount.subtract(derateAmount);
            //订单明细
            OrderDetailVo orderDetailVo = new OrderDetailVo();

            orderDetailVo.setItemId(tradeVo.getItemId());

            orderDetailVo.setItemName("VIP会员：" + vipServiceConfig.getName());

            orderDetailVo.setItemUrl(vipServiceConfig.getImageUrl());
            orderDetailVo.setItemPrice(vipServiceConfig.getDiscountPrice());
            orderDetailVoList.add(orderDetailVo);
//添加订单减免
            if (originalAmount.subtract(orderAmount).doubleValue() != 0) {
                OrderDerateVo orderDerateVo = new OrderDerateVo();
                orderDerateVo.setDerateType(SystemConstant.ORDER_DERATE_VIP_SERVICE_DISCOUNT);
                orderDerateVo.setDerateAmount(originalAmount.subtract(orderAmount));
                orderDerateVoList.add(orderDerateVo);
            }
        } else if ("1002".equals(itemType)) {

            //  判断
            if (tradeVo.getTrackCount().intValue() < 0) {
                //获取到的专辑数为0
                throw new GuiguException(ResultCodeEnum.ARGUMENT_VALID_ERROR);
            }
            //远程调用：根据本集声音id + 购买集数 查询显示声音列表信息
            Result<List<TrackInfo>> listResult = trackInfoFeignClient.findPaidTrackInfoList(tradeVo.getItemId(), tradeVo.getTrackCount());

            List<TrackInfo> trackInfoList = listResult.getData();

            //购买声音不支持折扣
            Result<AlbumInfo> albumInfoById = albumInfoFeignClient.getAlbumInfoById(trackInfoList.get(0).getAlbumId());
            AlbumInfo albumInfo = albumInfoById.getData();

            originalAmount = tradeVo.getTrackCount().intValue() > 0 ? albumInfo.getPrice().multiply(new BigDecimal(tradeVo.getTrackCount())) : albumInfo.getPrice();
            //  计算订单总价
            orderAmount = originalAmount;

            //  循环遍历声音集合对象赋值订单明细
            orderDetailVoList = trackInfoList.stream().map(trackInfo -> {
                OrderDetailVo orderDetailVo = new OrderDetailVo();
                orderDetailVo.setItemId(trackInfo.getId());
                orderDetailVo.setItemUrl(trackInfo.getCoverUrl());
                orderDetailVo.setItemPrice(albumInfo.getPrice());
                orderDetailVo.setItemName(trackInfo.getTrackTitle());
                return orderDetailVo;
            }).collect(Collectors.toList());
            /* //购买声音的操作
            //1.先远程调用trackinfo操作，查看用户是否购买过声音，
            Result<Boolean> trackinfoResult= userInfoFeignClient.isTrackinfo(tradeVo.getItemId());
            Boolean isPaid = trackinfoResult.getData();
            if (isPaid){
                //表示用户已经购买过了
                throw new GuiguException(222,"用户已经购买过了，请不要重复购买");
            }
            //1.2。进行远程调用来获取声音的基本信息
            Result<TrackInfo> trackInResult = trackInfoFeignClient.getTrackInfo(tradeVo.getItemId());
           //拿去到所要购买的基本信息
            TrackInfo trackInfo = trackInResult.getData();
            Assert.notNull(trackInfo,"所要购买的专辑不存在");
            //2，再通过user的isvip来判断用户是否是vip，来进行计算优惠的金额订单信息
            if (userInfoVo.getIsVip() == 0){
                //不是vip的打折力度
            }*/
        }
        //构造结果, 将获取到的数据进行封装并输出给前端
        OrderInfoVo orderInfoVo = new OrderInfoVo();
        //通过value来进行判断是否重复条件
        orderInfoVo.setTradeNo(value);
        orderInfoVo.setOriginalAmount(originalAmount);
        orderInfoVo.setOrderAmount(orderAmount);
        orderInfoVo.setItemType(itemType);
        orderInfoVo.setDerateAmount(derateAmount);
        orderInfoVo.setOrderDetailVoList(orderDetailVoList);
        orderInfoVo.setOrderDerateVoList(orderDerateVoList);
        //把orderInfoVo数据加密
        orderInfoVo.setTimestamp(SignHelper.getTimestamp());
        // orderInfoVo -- map
        //orderInfoVo转换json字符串
        String jsonString = JSON.toJSONString(orderInfoVo);
        // jsonString--map
        Map map = JSON.parseObject(jsonString, Map.class);
        String sign = SignHelper.getSign(map);
        orderInfoVo.setSign(sign);
        return orderInfoVo;
    }

    //用户进行提交订单的操作，生成订单接口
    @Override
    public String submitOrder(OrderInfoVo orderInfoVo, Long userId) {

        //第一步 数据安全校验
        //1 对orderInfoVo进行加密
        //2 把加密之后字符串和传递过来加密字符串进行比较
        //orderInfoVo加密 和 sign比较
        // orderInfoVo -- map
        Map map = JSON.parseObject(JSON.toJSONString(orderInfoVo), Map.class);
        SignHelper.checkSign(map);

        //第二步 重复提交判断
        //获取前端传递唯一值
        String tradeNo = orderInfoVo.getTradeNo();

        //查询redis得到唯一值，比较两个是否相同，如果相同，删除数据
        //保证原子性：lua脚本实现
        String scriptText = "if(redis.call('get', KEYS[1]) == ARGV[1]) then return redis.call('del', KEYS[1]) else return 0 end";

        DefaultRedisScript<Boolean> defaultRedisScript = new DefaultRedisScript();
        defaultRedisScript.setScriptText(scriptText);
        defaultRedisScript.setResultType(Boolean.class);

        String key = "user:trade:" + userId;
        Boolean flag = (Boolean) redisTemplate
                .execute(defaultRedisScript,
                        Arrays.asList(key),
                        tradeNo);
        //判断
        if (!flag) {//重复提交
            throw new GuiguException(ResultCodeEnum.ORDER_SUBMIT_REPEAT);
        }

        //  使用交易号座位订单号，或者重新生成订单号
        String orderNo = UUID.randomUUID().toString().replace("-", "");

        //第三步 判断支付类型：余额支付 微信支付
        String payWay = orderInfoVo.getPayWay();
        //支付方式：1101-微信 1102-支付宝 1103-账户余额
        //SystemConstant.ORDER_PAY_ACCOUNT
        if ("1101".equals(payWay)) { //微信支付
            //生成订单（未支付）
            ////订单状态 0901-未支付 0902-已支付 0903-已取消
            OrderInfo orderInfo =
                    this.createOrder(orderInfoVo, userId, orderNo, "0901");
            //发送延迟消息：订单30分钟不支付订单自动取消
            this.sendDelayMessage(orderInfo.getId());

        } else if ("1103".equals(payWay)) { //余额支付
            //远程调用接口：在service-account模块创建接口
            // 检查余额是否充足，如果充足扣减余额，如果不足提示用户
            AccountLockVo accountLockVo = new AccountLockVo();
            accountLockVo.setOrderNo(orderNo);
            //用户id
            accountLockVo.setUserId(userId);
            //支付金额
            accountLockVo.setAmount(orderInfoVo.getOrderAmount());
            accountLockVo.setContent(orderInfoVo.getOrderDetailVoList()
                    .get(0).getItemName());
            //发起远程调用
            Result result = userAccountFeignClient.checkAndDeduct(accountLockVo);
            Integer code = result.getCode();
            if (code != 200) { //余额不足
                throw new GuiguException(ResultCodeEnum.ACCOUNT_LESS);
            }

            //如果余额充足，生成订单（向订单表添加数据）
            ////订单状态 0902-已支付
            OrderInfo orderInfo =
                    this.createOrder(orderInfoVo, userId, orderNo, "0902");

            //远程调用接口： 订单生成完成，添加购买记录
            // vip、专辑和声音
            //  创建用户购买记录对象
            UserPaidRecordVo userPaidRecordVo = new UserPaidRecordVo();
            //订单编号
            userPaidRecordVo.setOrderNo(orderNo);
            //用户id
            userPaidRecordVo.setUserId(orderInfo.getUserId());
            //购买类型：vip 专辑 声音
            userPaidRecordVo.setItemType(orderInfo.getItemType());
            //  购买项目的Id 专辑Id，声音Id, 服务配置Id:
            List<Long> itemIdList = orderInfoVo.getOrderDetailVoList()
                    .stream().map(OrderDetailVo::getItemId)
                    .collect(Collectors.toList());
            userPaidRecordVo.setItemIdList(itemIdList);

            //发起远程调用：在service-user模块编写接口
            Result paidRecordResult = userInfoFeignClient.savePaidRecord(userPaidRecordVo);
            if (paidRecordResult.getCode() != 200) { //购买记录失败
                throw new GuiguException(666, "购买记录添加失败");
            }
        }
        return orderNo;
    }

    @Override
    public void orderCancel(long orderId) {
        OrderInfo orderInfo = orderInfoMapper.selectById(orderId);
        if (orderInfo.getOrderStatus().equals("0901")) {//未支付进行取消操作
            //"0903"取消订单
            orderInfo.setOrderStatus("0903");
            orderInfoMapper.updateById(orderInfo);

        }
    }
    //根据订单id获取订单信息

    @Override
    public OrderInfo getOrderInfoByOrderNo(String orderNo) {
        OrderInfo orderInfo = this.getOne(new LambdaQueryWrapper<OrderInfo>()
                .eq(OrderInfo::getOrderNo, orderNo));
        //  查看订单明细
        List<OrderDetail> orderDetailList =
                orderDetailMapper.selectList(
                        new LambdaQueryWrapper<OrderDetail>()
                                .eq(OrderDetail::getOrderId,
                                        orderInfo.getId()));

        // 赋值订单明细
        orderInfo.setOrderDetailList(orderDetailList);
        // 返回数据
        return orderInfo;
    }

    //进行用户订单的查看的操作
    @Override
    public IPage<OrderInfo> findUserPage(Page<OrderInfo> pageParam, Long userId) {
//  调用mapper 层方法
        IPage<OrderInfo> infoIPage = orderInfoMapper.selectUserPage(pageParam,userId);
        infoIPage.getRecords().forEach(item->{
            //  设置状态名
            item.setOrderStatusName(getOrderStatusName(item.getOrderStatus()));
        });
        return infoIPage;
    }

    /**
     * 根据订单状态获取到订单名称
     * @param orderStatus
     * @return
     */
    private String getOrderStatusName(String orderStatus) {
        //  声明订单状态名称
        String orderStatusName = "";
        //  判断
        if (SystemConstant.ORDER_STATUS_UNPAID.equals(orderStatus)){
            orderStatusName = "未支付";
        } else if (SystemConstant.ORDER_STATUS_PAID.equals(orderStatus)) {
            orderStatusName = "已支付";
        } else {
            orderStatusName = "已取消";
        }
        //  返回
        return orderStatusName;
    }

    //生成订单，向订单三张表添加数据
    private OrderInfo createOrder(OrderInfoVo orderInfoVo,
                                  Long userId,
                                  String orderNo,
                                  String orderStatus) {
        //1 向order_info表添加订单基本信息
        OrderInfo orderInfo = new OrderInfo();
        // orderInfoVo -- orderInfo
        BeanUtils.copyProperties(orderInfoVo, orderInfo);
        //设置其他值
        //订单编号
        orderInfo.setOrderNo(orderNo);
        //订单名称
        String orderTitle = orderInfoVo.getOrderDetailVoList().get(0).getItemName();
        orderInfo.setOrderTitle(orderTitle);
        //用户id
        orderInfo.setUserId(userId);
        //订单状态
        ////订单状态 0901-未支付  0902-已支付  0903-已取消
        orderInfo.setOrderStatus(orderStatus);
        //调用方法添加
        orderInfoMapper.insert(orderInfo);

        //2 向order_detail表添加订单明细
        List<OrderDetailVo> orderDetailVoList =
                orderInfoVo.getOrderDetailVoList();
        if (!CollectionUtils.isEmpty(orderDetailVoList)) {
            //遍历明细集合
            orderDetailVoList.forEach(orderDetailVo -> {
                OrderDetail orderDetail = new OrderDetail();
                BeanUtils.copyProperties(orderDetailVo, orderDetail);
                //订单id
                orderDetail.setOrderId(orderInfo.getId());
                orderDetailMapper.insert(orderDetail);
            });
        }

        //3 向order_derate表添加优惠明细
        // 订单减免
        if (!CollectionUtils.isEmpty(orderInfoVo.getOrderDerateVoList())) {
            orderInfoVo.getOrderDerateVoList().forEach(orderDerateVo -> {
                OrderDerate orderDerate = new OrderDerate();
                BeanUtils.copyProperties(orderDerateVo, orderDerate);
                orderDerate.setOrderId(orderInfo.getId());
                orderDerateMapper.insert(orderDerate);
            });
        }
        return orderInfo;
    }

    //延迟消息发送
    private void sendDelayMessage(Long orderId) {
        //使用redisson创建普通队列
        RBlockingQueue<Object> blockingQueue =
                redissonClient.getBlockingQueue(MqConst.EXCHANGE_CANCEL_ORDER);

        //把普通队列转换延迟队列
        RDelayedQueue<Object> delayedQueue =
                redissonClient.getDelayedQueue(blockingQueue);

        //向延迟队列发送消息，并且设置延迟时间
        delayedQueue.offer(orderId.toString(), 30, TimeUnit.MINUTES);
        //delayedQueue.offer(orderId.toString(),10,TimeUnit.SECONDS);
    }

}
