package com.atguigu.tingshu.search.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

//进行自定义线程池的7大参数的设置配置
@Configuration
public class ThreadPoolConfig {

    @Bean
    public ThreadPoolExecutor threadPoolExecutor() {
        ThreadPoolExecutor threadPoolExecutor =
                new ThreadPoolExecutor(
                        8,
                        16,
                        3,
                        TimeUnit.SECONDS,
                        new ArrayBlockingQueue<>(10)
                );
        return threadPoolExecutor;
    }
}
