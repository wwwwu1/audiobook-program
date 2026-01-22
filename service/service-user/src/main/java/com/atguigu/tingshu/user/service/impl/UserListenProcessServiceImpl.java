package com.atguigu.tingshu.user.service.impl;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.rabbit.constant.MqConst;
import com.atguigu.tingshu.common.rabbit.service.RabbitService;
import com.atguigu.tingshu.common.util.MongoUtil;
import com.atguigu.tingshu.model.user.UserListenProcess;
import com.atguigu.tingshu.user.service.UserListenProcessService;
import com.atguigu.tingshu.vo.album.TrackStatMqVo;
import com.atguigu.tingshu.vo.user.UserListenProcessVo;
import io.lettuce.core.dynamic.domain.Timeout;
import org.bson.types.ObjectId;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@SuppressWarnings({"all"})
public class UserListenProcessServiceImpl implements UserListenProcessService {

    @Autowired
    private MongoTemplate mongoTemplate;
	@Autowired
	private RedisTemplate redisTemplate;
	@Autowired
	private RabbitService rabbitService;

    //保存更新声音播放进度
    @Override
    public void updateListenProcess(Long userId, UserListenProcessVo userListenProcessVo) {
//约定：让每个用户有自己一个表，存储自己声音播放进度
        //1 根据userid + trackId查询mongodb，是否有声音播放进度
		Long trackId = userListenProcessVo.getTrackId();
		Criteria criteria = Criteria.where("userId").is(userId).and("trackId").is(trackId);
		Query query = new Query(criteria);
		//调用方法查询
		UserListenProcess listenProcess =
				mongoTemplate.findOne(query, UserListenProcess.class,
						MongoUtil.getCollectionName(MongoUtil
										.MongoCollectionEnum.USER_LISTEN_PROCESS,
								userId));
		//2 如果查询数据不为空，有声音播放进度，进行进度更新
		if (listenProcess != null){
			//最新播放进度
			listenProcess.setBreakSecond(userListenProcessVo.getBreakSecond());
			mongoTemplate.save(listenProcess,
					MongoUtil.getCollectionName(
							MongoUtil.MongoCollectionEnum.USER_LISTEN_PROCESS,
							userId));
		}else {
			listenProcess = new UserListenProcess();
			//3 如果没有数据，之前没有声音播放进度，进行添加
			//设置需要数据
			// 进行属性拷贝
			BeanUtils.copyProperties(userListenProcessVo,listenProcess);
			// 设置Id
			listenProcess.setId(ObjectId.get().toString());
			// 设置用户Id
			listenProcess.setUserId(userId);
			// 设置是否显示
			listenProcess.setIsShow(1);
			// 创建时间
			listenProcess.setCreateTime(new Date());
			// 更新时间
			listenProcess.setUpdateTime(new Date());
			//调用添加
			mongoTemplate.save(listenProcess,
					MongoUtil.getCollectionName(
							MongoUtil.MongoCollectionEnum.USER_LISTEN_PROCESS,
							userId));
		}
		// 更新声音播放量 +1
		// Redis的bitmap实现：同一个用户对于同一个声音，24小时只计算一次播放量
		// Redis支持多种数据类型：string、list、set、zset、hash、bitmap、geo...
		// key是用户id，offset是声音id
		String key = "user:track:"+userId;
		//第一步 根据bitmap类型key 和 offset查询redis,将key设置为usertrack+UserId, v值设置为音乐的Id
		Boolean isExist = redisTemplate.opsForValue().getBit(key, trackId);
		if (!isExist){
			//第二步 如果查询不到数据，证明第一次，
			// 向bitmap添加数据，设置数据过期时间24小时，同时更新播放量
			redisTemplate.opsForValue().setBit(key,trackId,true);
			//设置过期时间为24小时
			redisTemplate.expire(key, 24, TimeUnit.HOURS);

			//发送mq消息，更新播放量
			TrackStatMqVo trackStatMqVo = new TrackStatMqVo();

			trackStatMqVo.setBusinessNo(UUID.randomUUID().toString().replaceAll("-",""));
			trackStatMqVo.setAlbumId(userListenProcessVo.getAlbumId());
			trackStatMqVo.setTrackId(userListenProcessVo.getTrackId());
			trackStatMqVo.setStatType(SystemConstant.TRACK_STAT_PLAY);
			trackStatMqVo.setCount(1);
			//使用rabbit来进行发送短信的操作
			rabbitService.sendMessage(MqConst.EXCHANGE_TRACK,MqConst.ROUTING_TRACK_STAT_UPDATE, JSON.toJSONString(trackStatMqVo));
		}
	}

	@Override
	public BigDecimal getTrackBreakSecond(Long userId, Long trackId) {
		Query query = Query.query(Criteria.where("userId").is(userId)
				.and("trackId").is(trackId));
		UserListenProcess userListenProcess =
				mongoTemplate.findOne(query, UserListenProcess.class,
						MongoUtil.getCollectionName(MongoUtil.MongoCollectionEnum.
								USER_LISTEN_PROCESS, userId));
		// 判断
		if (null != userListenProcess){
			// 获取到播放的跳出时间
			return userListenProcess.getBreakSecond();
		}
		return new BigDecimal("0");
	}
}

