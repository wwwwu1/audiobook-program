package com.atguigu.tingshu.album.api;

import com.atguigu.tingshu.album.service.TrackInfoService;
import com.atguigu.tingshu.album.service.VodService;
import com.atguigu.tingshu.common.login.WwyzLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.query.album.TrackInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumTrackListVo;
import com.atguigu.tingshu.vo.album.TrackInfoVo;
import com.atguigu.tingshu.vo.album.TrackListVo;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Tag(name = "声音管理")
@RestController
@RequestMapping("api/album/trackInfo")
@SuppressWarnings({"all"})
public class TrackInfoApiController {

	@Autowired
	private TrackInfoService trackInfoService;
	@Autowired
	private VodService vodService;
	@Operation(summary = "上传声音")
	@PostMapping("uploadTrack")
	public Result<Map<String,Object>> uploadTrack(MultipartFile file) {
		//调用service方法实现上传，返回声音文件在腾讯云存储信息
		Map<String,Object> map = vodService.updateVod(file);
		return Result.ok(map);
	}

	@Operation(summary = "新增声音")
	@PostMapping("saveTrackInfo")
	public Result saveTrackInfo(@RequestBody @Validated TrackInfoVo trackInfoVo) {
		// 调用服务层方法
		trackInfoService.saveTrackInfo(trackInfoVo, 1L);
		return Result.ok();
	}
	/**
	 * 查看声音专辑列表
	 * @param page
	 * @param limit
	 * @param trackInfoQuery
	 * @return
	 */
	@Operation(summary = "获取当前用户声音分页列表")
	@PostMapping("findUserTrackPage/{page}/{limit}")
	public Result<IPage<TrackListVo>> findUserTrackPage(@PathVariable Long page,
														@PathVariable Long limit,
														@RequestBody TrackInfoQuery trackInfoQuery){
		// 设置当前用户Id
		trackInfoQuery.setUserId(1L);
		// 创建对象
		Page<TrackListVo> trackListVoPage = new Page<>(page,limit);
		IPage<TrackListVo> trackListVoIPage =
				trackInfoService.findUserTrackPage(trackListVoPage,trackInfoQuery);
		// 返回数据
		return Result.ok(trackListVoIPage);
	}

	/**
	 * 删除声音
	 * @param id
	 * @return
	 */
	@Operation(summary = "删除声音信息")
	@DeleteMapping("removeTrackInfo/{id}")
	public Result removeTrackInfo(@PathVariable Long id) {
		// 调用服务层方法
		trackInfoService.removeTrackInfo(id);
		return Result.ok();
	}

	/**
	 * 根据Id 获取数据，及编辑数据时的回显操作
	 * @param id
	 * @return
	 */
	@Operation(summary = "获取声音信息")
	@GetMapping("getTrackInfo/{id}")
	public Result<TrackInfo> getTrackInfo(@PathVariable Long id) {
		// 调用服务层方法
		TrackInfo trackInfo = trackInfoService.getById(id);
		return Result.ok(trackInfo);
	}

	/**
	 * 保存修改声音数据
	 * @param id
	 * @param trackInfoVo
	 * @return
	 */
	@Operation(summary = "修改声音")
	@PutMapping("updateTrackInfo/{id}")
	public Result updateById(@PathVariable Long id,
							 @RequestBody @Validated TrackInfoVo trackInfoVo) {
		// 调用服务层方法
		trackInfoService.updateTrackInfo(id, trackInfoVo);
		return Result.ok();
	}
	/**
	 * 根据专辑Id获取声音列表
	 * @param albumId
	 * @param page
	 * @param limit
	 * @return
	 */
	@WwyzLogin(required = false)
	@Operation(summary = "获取专辑声音分页列表")
	@GetMapping("findAlbumTrackPage/{albumId}/{page}/{limit}")
	public Result<IPage<AlbumTrackListVo>> findAlbumTrackPage(
			@PathVariable Long albumId,
			@PathVariable Long page,
			@PathVariable Long limit) {

		// 获取用户Id
		Long userId = AuthContextHolder.getUserId();
		Page<AlbumTrackListVo> pageParam = new Page<>(page,limit);
		IPage<AlbumTrackListVo> pageModel =
				trackInfoService.findAlbumTrackPage(pageParam,albumId,userId);
		return Result.ok(pageModel);
	}


	/**
	 * 获取用户声音分集购买支付列表
	 * @param trackId
	 * @return
	 */
	@WwyzLogin
	@Operation(summary = "获取用户声音分集购买支付列表")
	@GetMapping("/findUserTrackPaidList/{trackId}")
	public Result<List<Map<String, Object>>>
	findUserTrackPaidList(@PathVariable Long trackId) {
		List<Map<String, Object>> list =
				trackInfoService.findUserTrackPaidList(trackId);
		return Result.ok(list);
	}

	/**
	 * 批量获取下单付费声音列表
	 * @param trackId
	 * @param trackCount
	 * @return
	 */
	@Operation(summary = "批量获取下单付费声音列表")
	@GetMapping("findPaidTrackInfoList/{trackId}/{trackCount}")
	public Result<List<TrackInfo>>
	findPaidTrackInfoList(@PathVariable Long trackId,
						  @PathVariable Integer trackCount) {
		List<TrackInfo> trackInfoList =
				trackInfoService.findPaidTrackInfoList(trackId,trackCount);
		return Result.ok(trackInfoList);
	}
}

