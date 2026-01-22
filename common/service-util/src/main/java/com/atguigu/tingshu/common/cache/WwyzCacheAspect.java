package com.atguigu.tingshu.common.cache;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

/**
 * @author admin
 * 使用自定义注解——aop来实现将数据存入到redis中进行缓存处理
 */
@Component
@Aspect
public class WwyzCacheAspect {
    //通过注入redis的实现类来进行插入到redis的库中的方法
    @Autowired
    private RedisTemplate redisTemplate;
    //通过redisson框架来进行加入分布式锁的操作
    @Autowired
    private RedissonClient redissonClient;

    //使用环绕通知
    // 方法上面有GuiGuCache，执行环绕通知方法逻辑
    @Around("@annotation(com.atguigu.tingshu.common.cache.WwyzCache)")
    //joinpoint类为被增强的方法，即被标注注解的方法
    public Object cacheAspect(ProceedingJoinPoint joinPoint) {
        //1 构建redis数据key
        // 获取@GuiGuCache的prefix值    @GuiGuCache(prefix="album:")
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        //固定写法，获取到被增强的方法
        Method method = signature.getMethod();
        //根据这个方法来获取到他的注解，并将注解的前缀拿去到添加到redis数据库中
        WwyzCache wwyzCache = method.getAnnotation(WwyzCache.class);
        String prefix = wwyzCache.prefix();
        //获取到被增强方法的参数
        Object[] args = joinPoint.getArgs();
        //获取到key值将其注入到redis中，并将数组转化为集合
        String dataKey = prefix + Arrays.toString(args).toString();
        Object obj = redisTemplate.opsForValue().get(dataKey);
        //如果查询不到，则从mysql里查询
        if (obj == null) {
            try {
                //先进性使用分布式锁来解决缓存击穿问题
                RLock rlock = redissonClient.getLock("lock" + dataKey);
                //进行手动加锁的操作
                boolean tryLock = rlock.tryLock(3, 5, TimeUnit.MINUTES);
                if (tryLock) {
                    try {
                        //如果加锁成功，则实现查询mysql业务，记得捕获的异常为thorowable异常
                        Object proceed = joinPoint.proceed(args);
                        //将从mysql查询到的数据添加到redis中
                        redisTemplate.opsForValue().set(dataKey, proceed);
                        //返回从mysql中查询到的数据
                        return proceed;
                    } finally {
                        rlock.unlock();
                    }
                } else {
                    //如果枷锁失败，则进行递归操作，知道加锁成功
                    return cacheAspect(joinPoint);
                }
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        } else {
            //直接返回从redis中添加的数据
            return obj;
        }

    }
}
