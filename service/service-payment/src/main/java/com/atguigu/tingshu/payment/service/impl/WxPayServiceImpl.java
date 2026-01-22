package com.atguigu.tingshu.payment.service.impl;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.model.payment.PaymentInfo;
import com.atguigu.tingshu.order.client.OrderInfoFeignClient;
import com.atguigu.tingshu.payment.config.WxPayV3Config;
import com.atguigu.tingshu.payment.service.PaymentInfoService;
import com.atguigu.tingshu.payment.service.WxPayService;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.wechat.pay.java.core.RSAAutoCertificateConfig;
import com.wechat.pay.java.service.payments.jsapi.JsapiServiceExtension;
import com.wechat.pay.java.service.payments.jsapi.model.*;
import com.wechat.pay.java.service.payments.model.Transaction;
import com.wechat.pay.java.service.payments.nativepay.NativePayService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class WxPayServiceImpl implements WxPayService {

	@Autowired
	private PaymentInfoService paymentInfoService;

	@Autowired
	private OrderInfoFeignClient orderInfoFeignClient;

	@Autowired
	private WxPayV3Config wxPayV3Config;

	@Autowired
	private UserInfoFeignClient userInfoFeignClient;

	@Autowired
	private RSAAutoCertificateConfig rsaAutoCertificateConfig;

	@Override
	public Map createJsapi(String paymentType, String orderNo, Long userId) {
		//1 添加支付记录到支付记录表 payment_info，未支付状态
		PaymentInfo paymentInfo =
				paymentInfoService.savePaymentInfo(paymentType,orderNo,userId);

		//2 按照微信要求发起支付请求代码
		//	构建service
		JsapiServiceExtension service =
				new JsapiServiceExtension.Builder().config(rsaAutoCertificateConfig)
						.build();
		//创建request封装支付需要数据
		PrepayRequest request = new PrepayRequest();
		// 注意在这个包下 com.wechat.pay.java.service.payments.jsapi.model.Amount
		//TODO 为了测试，支付0.01
		Amount amount = new Amount();
		amount.setTotal(1);
		request.setAmount(amount); //支付金额

		// 公众号appid  商户号
		request.setAppid(wxPayV3Config.getAppid());
		request.setMchid(wxPayV3Config.getMerchantId());

		//微信支付，手机上显示内容
		request.setDescription(paymentInfo.getContent());

		//回调地址
		request.setNotifyUrl(wxPayV3Config.getNotifyUrl());

		//订单编号
		request.setOutTradeNo(paymentInfo.getOrderNo());

		//	获取用户信息
		Result<UserInfoVo> userInfoVoResult =
				userInfoFeignClient.getUserInfoVo(paymentInfo.getUserId());
		UserInfoVo userInfoVo = userInfoVoResult.getData();
		Assert.notNull(userInfoVo,"用户对象不能为空");

		String openid = userInfoVo.getWxOpenId();
		//微信openid
		Payer payer = new Payer();
		payer.setOpenid(openid);
		request.setPayer(payer);

		// 调用下单方法，得到应答
		// response包含了调起支付所需的所有参数，可直接用于前端调起支付
		PrepayWithRequestPaymentResponse response =
				service.prepayWithRequestPayment(request);

		//3 得到微信支付请求接口返回数据，封装map集合，返回
		Map<String, Object> result = new HashMap();
		result.put("timeStamp", response.getTimeStamp());
		result.put("nonceStr", response.getNonceStr());
		result.put("package", response.getPackageVal());
		result.put("signType", response.getSignType());
		result.put("paySign", response.getPaySign());
		//	返回数据
		return result;
	}
}
