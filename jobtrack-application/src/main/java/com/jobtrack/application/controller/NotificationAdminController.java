package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.NotificationDTO;
import com.jobtrack.application.pojo.dto.NotificationEnabledDTO;
import com.jobtrack.application.pojo.vo.AdminNotificationVO;
import com.jobtrack.application.pojo.vo.NotificationImageVO;
import com.jobtrack.application.pojo.vo.NotificationReadersVO;
import com.jobtrack.application.pojo.vo.NotificationRecipientVO;
import com.jobtrack.application.pojo.vo.NotificationSenderVO;
import com.jobtrack.application.service.NotificationImageService;
import com.jobtrack.application.service.NotificationService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 管理员 · 通知管理：发布、修改、删除、启用 / 禁用、查看已读 / 未读用户。
 *
 * <p>只有 ADMIN / ADMIN_CONSOLE / ADMIN_NOTIFICATIONS 可以访问。定时发送使用
 * RabbitMQ 死信交换机 + 延迟队列在指定时间自动发布；正文图片加密上传到 S3 兼容存储。</p>
 */
@Tag(name = "管理后台-通知管理", description = """
        站内通知管理（仅管理员）：查看通知列表（名称、启用状态、发送模式、已读 / 未读人数）、
        发布与修改通知（Markdown + 图片加密上传到 S3 兼容存储）、启用 / 禁用、删除、
        查看已读 / 未读用户（用户 ID、头像、名称）以及预览正文。定时发送通过 RabbitMQ
        死信交换机 + 延迟队列到期自动发布。""")
@RestController
@RequestMapping("/api/admin/notifications")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class NotificationAdminController {

    private final NotificationService notificationService;
    private final NotificationImageService imageService;

    @Operation(summary = "分页查询通知列表", operationId = "listAdminNotifications", description = """
            返回通知名称、启用状态、发送模式（立即 / 定时）、定时 / 发布时间、
            已读 / 未读人数与 Markdown 正文，按创建时间倒序分页。""")
    @GetMapping
    public Result<PageResult<AdminNotificationVO>> list(
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "20")
            @RequestParam(defaultValue = "20") int pageSize,
            @Parameter(description = "按通知名称搜索") @RequestParam(required = false) String search) {
        return Result.success(notificationService.page(page, pageSize, search));
    }

    @Operation(summary = "查询可选择的发送方", operationId = "listNotificationSenders", description = """
            返回管理员发布通知时可选择的发送方列表（未注销且已启用的用户），支持按用户名或昵称搜索。""")
    @GetMapping("/senders")
    public Result<List<NotificationSenderVO>> senders(
            @Parameter(description = "按用户名或昵称搜索") @RequestParam(required = false) String search) {
        return Result.success(notificationService.senders(search));
    }

    @Operation(summary = "查询可选择的接收人", operationId = "listNotificationRecipients", description = """
            返回管理员发布通知时可选择的指定接收人列表（当前有效的普通用户），支持按用户名或昵称搜索。""")
    @GetMapping("/recipients")
    public Result<List<NotificationRecipientVO>> recipients(
            @Parameter(description = "按用户名或昵称搜索") @RequestParam(required = false) String search) {
        return Result.success(notificationService.recipients(search));
    }

    @Operation(summary = "查询通知详情", operationId = "getAdminNotification")
    @GetMapping("/{id}")
    public Result<AdminNotificationVO> detail(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id) {
        return Result.success(notificationService.get(id));
    }

    @Operation(summary = "发布通知", operationId = "createNotification", description = """
            创建通知：IMMEDIATE 立即发布；SCHEDULED 定时发送，scheduledAt 必须晚于当前时间，
            消息投递到 RabbitMQ 延迟队列，到期后经死信交换机转入消费队列自动发布。""")
    @PostMapping
    public Result<AdminNotificationVO> create(@Valid @RequestBody NotificationDTO request) {
        return Result.success(notificationService.create(request, SecurityUtils.current()));
    }

    @Operation(summary = "修改通知", operationId = "updateNotification", description = """
            修改通知名称、正文、启用状态与发送模式。改为定时发送会重新投递延迟消息，
            旧延迟消息因 token 不匹配会被忽略；已发布的定时通知保持原发布时间时不会重新定时。""")
    @PutMapping("/{id}")
    public Result<AdminNotificationVO> update(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id,
            @Valid @RequestBody NotificationDTO request) {
        return Result.success(notificationService.update(id, request, SecurityUtils.current()));
    }

    @Operation(summary = "启用或禁用通知", operationId = "setNotificationEnabled", description = """
            禁用后普通用户列表立即不可见；启用定时通知时若已过定时时间会立即发布。""")
    @PutMapping("/{id}/enabled")
    public Result<AdminNotificationVO> setEnabled(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id,
            @Valid @RequestBody NotificationEnabledDTO request) {
        return Result.success(notificationService.setEnabled(id, Boolean.TRUE.equals(request.getEnabled())));
    }

    @Operation(summary = "删除通知", operationId = "deleteNotification", description = """
            删除通知及其全部读取记录，操作不可恢复。""")
    @DeleteMapping("/{id}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id) {
        notificationService.delete(id);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "查看通知已读 / 未读用户", operationId = "getNotificationReaders", description = """
            返回已读与未读用户列表：包含用户 ID、头像与名称，已读用户附带阅读时间；
            已读 / 未读人数按当前未注销、已启用、非管理员账号统计。""")
    @GetMapping("/{id}/readers")
    public Result<NotificationReadersVO> readers(
            @Parameter(description = "通知 ID", required = true) @PathVariable String id) {
        return Result.success(notificationService.readers(id));
    }

    @Operation(summary = "上传通知正文图片", operationId = "uploadNotificationImage", description = """
            以 multipart/form-data 上传图片（PNG / JPG / JPEG / WEBP / GIF，最大 10 MB），
            服务端使用 AES-256-GCM 加密后写入 S3 兼容对象存储，返回可直接写入 Markdown 的地址。""")
    @PostMapping("/images")
    public Result<NotificationImageVO> uploadImage(@RequestParam("file") MultipartFile file) {
        return Result.success(imageService.upload(file, SecurityUtils.current()));
    }
}
