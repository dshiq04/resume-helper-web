package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.common.api.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 本人端分享链接管理（需登录）。
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ShareLinkController {

    private final ShareLinkService shareLinkService;

    @PostMapping("/application/{id}/share-links")
    public Result<ShareLinkVO> create(@PathVariable Long id,
                                       @Valid @RequestBody ShareLinkCreateDTO request) {
        return Result.success(shareLinkService.create(id, request));
    }

    @GetMapping("/application/{id}/share-links")
    public Result<List<ShareLinkVO>> list(@PathVariable Long id) {
        return Result.success(shareLinkService.list(id));
    }

    /** 管理页：当前工作区创建、管理的全部分享链接（含投递摘要与赞/踩/评论计数）。 */
    @GetMapping("/share-links")
    public Result<List<ShareLinkManageVO>> listAll() {
        return Result.success(shareLinkService.listAll());
    }

    /** 修改链接：限时范围、公开方式、评论/匿名评论开关、启用状态。 */
    @PutMapping("/share-links/{uuid}")
    public Result<ShareLinkVO> update(@PathVariable String uuid,
                                       @Valid @RequestBody ShareLinkUpdateDTO request) {
        return Result.success(shareLinkService.update(uuid, request));
    }

    /** 关闭链接（软删除，历史地址立即失效；可用 update 的 enabled 重新开启）。 */
    @DeleteMapping("/share-links/{uuid}")
    public Result<Map<String, Object>> revoke(@PathVariable String uuid) {
        shareLinkService.revoke(uuid);
        return Result.success(Map.of("revoked", 1));
    }

    /** 链接详情：评论树 + 点赞/踩人数与登录用户 ID 名单。 */
    @GetMapping("/share-links/{uuid}")
    public Result<ShareLinkDetailVO> detail(@PathVariable String uuid) {
        return Result.success(shareLinkService.detail(uuid));
    }
}
