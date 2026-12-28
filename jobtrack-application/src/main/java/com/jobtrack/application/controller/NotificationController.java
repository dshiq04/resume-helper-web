package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.vo.UserNotificationDetailVO;
import com.jobtrack.application.pojo.vo.UserNotificationVO;
import com.jobtrack.application.service.NotificationImageService;
import com.jobtrack.application.service.NotificationService;
import com.jobtrack.application.service.NotificationSseService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;

/**
 * 普通用户通知中心：查看已发布且启用的通知，打开详情并停留 5 秒后上报已读。
 */
@Tag(name = "通知", description = """
        站内通知（需登录）：普通用户查看管理员发布的启用通知列表（名称、是否已查看、发布时间），
        点击名称查看 Markdown 正文。前端在详情打开并停留满 5 秒后调用已读接口写入读取记录，
        重复上报幂等。通知正文中的图片经 /api/notifications/images/{id} 解密输出。""")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationImageService imageService;
    private final NotificationSseService sseService;

    @Operation(summary = "订阅通知 SSE 流", operationId = "streamNotifications", description = """
            浏览器通过 SSE 长连接接收实时通知：通知发布时经 RabbitMQ 投递到消费者，
            再通过本连接推送 notification 事件。EventSource 无法设置请求头，
            因此支持通过查询参数 token 携带登录令牌认证；连接建立后定时发送 ping 心跳。""")
    @GetMapping(value = "/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return sseService.subscribe(SecurityUtils.currentUserId());
    }

    @Operation(summary = "查询我的通知列表", operationId = "listNotifications", description = """
            分页返回当前已发布且启用的通知列表，按发布时间倒序；每项只包含名称、是否已查看与发布时间。
            search 按标题使用 MySQL ngram 分词检索，status 支持 READ / UNREAD 筛选。""")
    @GetMapping("/notifications")
    public Result<PageResult<UserNotificationVO>> list(
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "按通知标题分词搜索") @RequestParam(required = false) String search,
            @Parameter(description = "阅读状态筛选：READ / UNREAD，空表示全部")
            @RequestParam(required = false) String status) {
        return Result.success(notificationService.pageForUser(
                SecurityUtils.current(), page, pageSize, search, status));
    }

    @Operation(summary = "查询我的未读通知数量", operationId = "getUnreadNotificationCount")
    @GetMapping("/notifications/unread-count")
    public Result<Map<String, Long>> unreadCount() {
        return Result.success(Map.of(
                "count", notificationService.unreadCountForUser(SecurityUtils.current())));
    }

    @Operation(summary = "查看通知详情", operationId = "getNotificationDetail", description = """
            点击通知名称后加载 Markdown 正文；仅已发布、启用且到达发布时间的通知可见。""")
    @GetMapping("/notifications/{id}")
    public Result<UserNotificationDetailVO> detail(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id) {
        return Result.success(notificationService.detailForUser(id, SecurityUtils.current()));
    }

    @Operation(summary = "上报通知已读", operationId = "markNotificationRead", description = """
            用户在通知详情停留满 5 秒后上报，向 notification_read 写入读取记录；
            同一用户对同一通知重复上报幂等，返回最新阅读状态。""")
    @PostMapping("/notifications/{id}/read")
    public Result<UserNotificationDetailVO> markRead(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id) {
        return Result.success(notificationService.markRead(id, SecurityUtils.current()));
    }

    @Operation(summary = "读取通知正文图片", operationId = "getNotificationImage", description = """
            按随机图片 ID 读取通知正文图片：服务端从 S3 兼容存储读取密文并解密后输出图片字节流，
            无需登录以便 Markdown 预览中的 img 标签直接加载。""")
    @ApiResponse(responseCode = "200", description = "图片二进制流")
    @GetMapping("/notifications/images/{imageId}")
    public void image(
            @Parameter(description = "图片随机 ID", required = true) @PathVariable String imageId,
            HttpServletResponse response) throws IOException {
        NotificationImageService.ImageData image = imageService.read(imageId);
        response.setContentType(image.contentType());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=86400, public");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setContentLength(image.data().length);
        response.getOutputStream().write(image.data());
    }
}
