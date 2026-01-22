package com.atguigu.tingshu;

import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.model.album.AlbumInfo;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

import java.util.List;

@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients
public class ServiceAlbumApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServiceAlbumApplication.class, args);
    }

    //再专辑微服务中加入布隆过滤器来实现操作
  /*  @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private AlbumInfoService albumInfoService;

    @Override
    public void run(String... args) throws Exception {
        //创建布隆过滤器，使用radisson框架来进行操作的数据
        RBloomFilter<Object> bloomFilter =
                redissonClient.getBloomFilter(RedisConstant.ALBUM_BLOOM_FILTER);
        //设置数据规模  预计统计元素数量为100000，期望误差率为0.01
        bloomFilter.tryInit(10000, 0.01);
        //把所有专辑id放到布隆过滤器里面
        List<AlbumInfo> albumInfoList = albumInfoService.list();
        //使用循环操作将数据都专辑的id都放入到布隆过滤器里面
        albumInfoList.forEach(albumInfoVs -> {
            Long albumInfoId = albumInfoVs.getId();
            bloomFilter.add(albumInfoId);
        });
    }*/
}
