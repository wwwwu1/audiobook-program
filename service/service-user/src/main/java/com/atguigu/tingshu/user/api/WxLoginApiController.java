package com.atguigu.tingshu.user.api;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.bean.WxMaJscode2SessionResult;
import com.atguigu.tingshu.common.login.WwyzLogin;
import com.atguigu.tingshu.common.login.WwyzLoginAspect;
import com.atguigu.tingshu.common.rabbit.constant.MqConst;
import com.atguigu.tingshu.common.rabbit.service.RabbitService;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.user.UserInfo;
import com.atguigu.tingshu.user.mapper.UserInfoMapper;
import com.atguigu.tingshu.user.service.UserInfoService;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Tag(name = "微信授权登录接口")
@RestController
@RequestMapping("/api/user/wxLogin")
@Slf4j
public class WxLoginApiController {

    @Autowired
    private UserInfoService userInfoService;
    @Autowired
    private WxMaService wxMaService;

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private RabbitService rabbitService;
    @Autowired
    private UserInfoMapper userInfoMapper;
    @Autowired
    private WwyzLoginAspect wwyzLoginAspect;

    //code前端传递过来了
    @SneakyThrows
    @Operation(summary = "小程序授权登录")
    @GetMapping("/wxLogin/{code}")
    public Result wxLogin(@PathVariable String code) {
        // 小程序id + 小程序秘钥放到nacos配置文件中，读取内容
        //1 获取code值 + 小程序id + 小程序秘钥
        //2 拿着这三个值请求微信服务器接口，返回openid
        WxMaJscode2SessionResult sessionInfo =
                wxMaService.getUserService().getSessionInfo(code);
        String openid = sessionInfo.getOpenid();

        //3 根据openid判断是否第一次登录，如果第一次，做两件事情：
        //根据openid查询 user_info表，如果查询到数据不是第一次登录，否则是第一次登录
        //select * from user_info ui where ui.wx_open_id='odo3j4q2KskkbbW-krfE-cAxUnzU'
        LambdaQueryWrapper<UserInfo> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserInfo::getWxOpenId,openid);
        UserInfo userInfo = userInfoService.getOne(wrapper);
        //第一次登录
        if (userInfo == null) {
            //第一件：添加用户信息
            userInfo = new UserInfo();
            //openid
            userInfo.setWxOpenId(openid);
            //  赋值用户昵称
            userInfo.setNickname("听友"+System.currentTimeMillis());
            //  赋值用户头像图片
            userInfo.setAvatarUrl("https://oss.aliyuncs.com/aliyun_id_photo_bucket/default_handsome.jpg");
            userInfoService.save(userInfo);

            //TODO 第二件：初始化账户余额
            //RabbitMQ异步实现
            //发送端：发送消息到消息队列里面，消息只需要userId
            rabbitService.sendMessage(MqConst.EXCHANGE_USER,
                    MqConst.ROUTING_USER_REGISTER,
                    userInfo.getId());
        }

        //4 生成token，向redis放用户数据：key是token，value是用户对象数据
        //设置redis数据过期时间，比如30分钟有效
        // 8urr3-8iure-iure-erere
        String token = UUID.randomUUID().toString().replaceAll("-","");
        redisTemplate.opsForValue().set(token,
                userInfo,
                30, TimeUnit.DAYS);

        //5 返回token
        HashMap<String, Object> map = new HashMap<>();
        map.put("token",token);
        //  返回数据
        return Result.ok(map);
    }


    @WwyzLogin
    @Operation(summary = "获取登录信息")
    @GetMapping("getUserInfo")
    public Result getUserInfo(){
        //  获取到用户Id
        Long userId = AuthContextHolder.getUserId();
        //  调用服务层方法
        UserInfoVo userInfoVo = userInfoService.getUserInfoVoByUserId(userId);
        //  返回数据
        return Result.ok(userInfoVo);
    }
}
