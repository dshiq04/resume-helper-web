package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.vo.QuickEntryDefaultsVO;
import com.jobtrack.common.constant.DomainConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 浏览器扩展快速录入的默认值。
 */
@Tag(name = "快速录入（浏览器扩展）", description = """
        为浏览器扩展的快速录入弹窗提供默认值。扩展使用账户中心签发的授权码访问业务接口，
        本接口同样接受该 Bearer 凭证。""")
@RestController
@RequestMapping("/api/system/quick-entry")
public class QuickEntryController {

    @Operation(summary = "获取快速录入默认值", operationId = "getQuickEntryDefaults", description = """
            浏览器扩展在打开弹窗时调用，按服务器时间给出默认投递类型。
            推断规则：8-11 月为秋招 autumn，2-5 月为春招 spring，其余月份默认实习 internship；
            同时返回服务器当前时间，避免扩展使用本地时钟导致年度与跟进时间错位。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/defaults")
    public Result<QuickEntryDefaultsVO> defaults() {
        LocalDateTime now = LocalDateTime.now();
        return Result.success(new QuickEntryDefaultsVO(DomainConstants.defaultCategoryForTime(now), now.toString()));
    }
}
