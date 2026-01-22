package com.atguigu.tingshu.account.api;

import com.atguigu.tingshu.account.service.UserAccountService;
import com.atguigu.tingshu.common.login.WwyzLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@Tag(name = "用户账户管理")
@RestController
@RequestMapping("api/account/userAccount")
@SuppressWarnings({"all"})
public class UserAccountApiController {

	@Autowired
	private UserAccountService userAccountService;

	/**
	 * 检查及扣减账户余额
	 * @param accountDeductVo
	 * @return
	 */
	@Operation(summary = "检查及扣减账户余额")
	@PostMapping("/checkAndDeduct")
	public Result checkAndDeduct(@RequestBody AccountLockVo accountDeductVo){
		// 调用服务此方法.
		userAccountService.checkAndDeduct(accountDeductVo);
		// 返回数据
		return Result.ok();
	}

	@WwyzLogin
	@Operation(summary = "查询用户账户可用余额")
	@GetMapping("/getAvailableAmount")
	public Result<BigDecimal> getAvailableAmount() {
		//1.获取当前用户ID-通过ThreadLocal获取
		Long userId = AuthContextHolder.getUserId();
		//2.调用service
		BigDecimal amount = userAccountService.getAvailableAmount(userId);
		return Result.ok(amount);
	}

}

