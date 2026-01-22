package com.atguigu.tingshu.common.login;

import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.user.UserInfo;
import jakarta.servlet.http.HttpServletRequest;
import lombok.SneakyThrows;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * @author admin
 */
@Aspect
@Component
public class WwyzLoginAspect {
    @Autowired
    private RedisTemplate redisTemplate;

    //实现进行使用token的判断操作
    //对带@WwyzguLogin的方法，在这样的方法执行之前进行登录校验
    //1 用什么类型的通知
    //2 切入点：对什么样子的方法
    //切入点表达式
    //使用环绕通知的操作
    @SneakyThrows
    @Around("execution(* com.atguigu.tingshu.*.api.*.*(..)) && @annotation(wwyzLoginLogin)" )
    public Object login(ProceedingJoinPoint joinPoint ,
                        WwyzLogin wwyzLoginLogin) {
        //ProceedingJoinPoint获取被增强的方法信息，包含执行被增强的方法
        //因为切面类的方法，不是controller，这个方法参数中没有HttpServletRequest
        //想办法获取到HttpServletRequest对象
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();

        ServletRequestAttributes sra = (ServletRequestAttributes) requestAttributes;

        HttpServletRequest request = sra.getRequest();

        //第一步 从请求头获取token值，判断token为空不是登录，如果token不为空执行第二步
        String token = request.getHeader("token"); //根据request获得请求体里面的数据

        //对required true 和 false判断
        if (wwyzLoginLogin.required()){
            if(StringUtils.isEmpty(token)) { //token为空，没有登录
            throw new GuiguException(ResultCodeEnum.LOGIN_AUTH);
        }
            //第二步 拿着token查询redis，因为redis的key就是token。如果可以查询到数据登录
            UserInfo userInfo = (UserInfo) redisTemplate.opsForValue().get(token);
            //判断是否为空,，没有登录
            if(userInfo == null) {
                throw new GuiguException(ResultCodeEnum.LOGIN_AUTH);
            }
        }
        if(!StringUtils.isEmpty(token)){
            //  获取缓存中用户数据
            UserInfo userInfo = (UserInfo)redisTemplate.opsForValue().get(token);
            if (null != userInfo) {
                //向ThreadLocal 存储用户Id
                AuthContextHolder.setUserId(userInfo.getId());
            }
        }
        //userInfo不为空，登录，执行被增器的方法
        Object object = joinPoint.proceed();
        return object;
    }
}
