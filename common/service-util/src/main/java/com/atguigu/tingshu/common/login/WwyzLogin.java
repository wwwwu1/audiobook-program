package com.atguigu.tingshu.common.login;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD})   //注解使用在什么地方
@Retention(RetentionPolicy.RUNTIME) //在什么时候起作用
public @interface WwyzLogin {
    //true: 必须登录，不登录不能操作
    //false: 登录或者不登录都可以，登录可以操作，不登录可以操作
    /**
     * 是否必须要登录
     * @return
     */
    boolean required() default true;
}
