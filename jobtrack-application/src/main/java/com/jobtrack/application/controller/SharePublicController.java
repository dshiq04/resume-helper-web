package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.ShareAccessVerifyDTO;
import com.jobtrack.application.pojo.dto.ShareCommentDTO;
import com.jobtrack.application.pojo.dto.ShareReactionDTO;
import com.jobtrack.application.pojo.vo.SharedApplicationViewVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.service.SharePublicService;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.service.AvatarService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 分享页公开接口（SecurityConfig 中 permitAll）：
 * 通过 share_uuid 查看投递、浏览评论、发表评论与点赞/踩。
 */
@RestController
@RequestMapping("/api/share")
@RequiredArgsConstructor
public class SharePublicController {

    private final SharePublicService sharePublicService;

    /** 未公开链接首次进入：校验一次性图形验证码与访问密码。 */
    @PostMapping("/{uuid}/verify")
    public Result<Map<String, Object>> verifyAccess(@PathVariable String uuid,
                                                    @Valid @RequestBody ShareAccessVerifyDTO request) {
        sharePublicService.verifyAccess(uuid, request);
        return Result.success(Map.of("verified", true));
    }

    @GetMapping("/{uuid}")
    public Result<SharedApplicationViewVO> view(@PathVariable String uuid,
                                                @RequestParam(required = false) String visitorId,
                                                @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.view(uuid, visitorId, password));
    }

    @GetMapping("/{uuid}/comments")
    public Result<List<SharedCommentVO>> comments(@PathVariable String uuid,
                                                  @RequestParam(required = false) String visitorId,
                                                  @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.comments(uuid, visitorId, password));
    }

    @PostMapping("/{uuid}/comments")
    public Result<SharedCommentVO> addComment(@PathVariable String uuid,
                                              @Valid @RequestBody ShareCommentDTO request,
                                              @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.addComment(uuid, request, password));
    }

    @PostMapping("/{uuid}/reactions")
    public Result<Map<String, Object>> react(@PathVariable String uuid,
                                             @Valid @RequestBody ShareReactionDTO request,
                                             @RequestParam(required = false) String password) {
        return Result.success(sharePublicService.react(uuid, request, password));
    }

    /**
     * 评论者头像：按评论序号读取，避免在评论数据中暴露评论者用户 ID。
     * 与公开分享接口同域 permitAll，便于 &lt;img&gt; 直接展示。
     */
    @GetMapping("/comments/{commentId}/avatar")
    public void commentAvatar(@PathVariable String commentId, HttpServletResponse response)
            throws IOException {
        AvatarService.AvatarData data = sharePublicService.commentAvatar(commentId);
        response.setContentType(data.contentType());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=600, public");
        response.setContentLength(data.data().length);
        response.getOutputStream().write(data.data());
    }
}
