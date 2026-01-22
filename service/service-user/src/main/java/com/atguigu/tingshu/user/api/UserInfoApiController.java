package com.atguigu.tingshu.user.api;

import com.atguigu.tingshu.common.login.WwyzLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.user.service.UserInfoService;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "用户管理接口")
@RestController
@RequestMapping("api/user/userInfo")
@SuppressWarnings({"all"})
public class UserInfoApiController {

	@Autowired
	private UserInfoService userInfoService;

	/**
	 * 根据用户Id获取用户信息
	 * @param userId
	 * @return
	 */
	@Operation(summary = "根据用户id获取用户信息")
	@GetMapping("getUserInfoVo/{userId}")
	public Result<UserInfoVo> getUserInfoVo(@PathVariable Long userId) {
		// 获取用户信息
		UserInfoVo userInfoVo = userInfoService.getUserInfoVoByUserId(userId);
		return Result.ok(userInfoVo);
	}

	//远程调用接口：根据用户id + 专辑id  + 声音id ，用户是否购买专辑或者声音
	@WwyzLogin(required = false)
	@Operation(summary = "判断用户是否购买声音列表")
	@PostMapping("userIsPaidTrack/{albumId}")
	public Result<Map<Long, Integer>>
	userIsPaidTrack(@PathVariable Long albumId,
					@RequestBody List<Long> trackIdList) {
		// 获取用户Id
		Long userId = AuthContextHolder.getUserId();
		// 调用服务层方法
		//key是声音id，value是否购买 1购买 0没有购买
		// 100  1   101  0
		Map<Long, Integer> map =
				userInfoService.userIsPaidTrack(userId, albumId, trackIdList);
		// 返回map 集合数据
		return Result.ok(map);
	}

	@WwyzLogin
	@Operation(summary = "判断用户是否购买过专辑")
	@GetMapping("isPaidAlbum/{albumId}")
	public Result<Boolean> isPaidAlbum(@PathVariable Long albumId) {
		Long userId = AuthContextHolder.getUserId();
		Boolean isPaid = userInfoService.isPaidAlbum(userId,albumId);
		return Result.ok(isPaid);
	}

	@WwyzLogin
	@Operation(summary = "判断用户是否购买过专辑")
	@GetMapping("isPaidTrack/{trackId}")
	public Result<Boolean> isTrackinfo(@PathVariable Long trackId) {
		Long userId = AuthContextHolder.getUserId();
		Boolean isPaid = userInfoService.isPaidTrack(userId,trackId);
		return Result.ok(isPaid);
	}

	@WwyzLogin
	@Operation(summary = "根据专辑id获取用户支付过的声音id列表")
	@GetMapping("findUserPaidTrackList/{albumId}")
	public Result findUserPaidTrackList(@PathVariable Long albumId){
		Long userId = AuthContextHolder.getUserId();
		List<Long> idList = userInfoService.findUserPaidTrackList(userId,albumId);
		return Result.ok(idList);
	}

//	**
//	* 处理用户购买记录
// * @param userPaidRecordVo
// * @return
//		 */
	@Operation(summary = "处理用户购买记录")
	@PostMapping("/savePaidRecord")
	public Result savePaidRecord(@RequestBody UserPaidRecordVo userPaidRecordVo){
		// 调用服务层方法.
		userInfoService.savePaidRecord(userPaidRecordVo);
		// 默认返回
		return Result.ok();
	}

}

