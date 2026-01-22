package com.atguigu.tingshu.common.cache;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @author admin
 * 通过自定义的注解来实现让数据添加到redis缓存中，并加入分布式锁的机制来解决缓存击穿问题，使用Radisson来实现
 */
//自定义注解当中，加入原始数据注解来实现操作
@Target(ElementType.METHOD) // 作用在哪？ 方法上或者类上
@Retention(RetentionPolicy.RUNTIME) //再什么期间生效，加入到再运行时生效的操作
public @interface WwyzCache {
    /**
     * 缓存key的前缀
     * @return
     */
    String prefix() default "Wwyzcache";
}
