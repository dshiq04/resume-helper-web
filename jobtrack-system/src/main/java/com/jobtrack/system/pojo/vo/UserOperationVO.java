package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/** 用户操作记录列表项。 */
@Data
@Schema(description = "用户操作记录：user_operation_log 表的列表项，由 AOP 捕获写操作后经消息队列异步落库，"
        + "管理端 /api/admin/operations 分页返回；只记写操作与登录注册，查询不产生记录")
public class UserOperationVO {

    @Schema(description = "操作记录 ID（雪花算法字符串）", example = "1853216789901234006",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "执行操作的用户 ID；账号被删除后记录仍保留，靠下面的冗余字段展示主体",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "操作发生时的登录名快照，服务端冗余写入，避免用户改名或删除后日志失去主体",
            example = "li_wei", accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "操作发生时的显示昵称快照", example = "李伟", accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "操作大类，服务端按请求路径归类：LOGIN 登录 / REGISTER 注册 / LOGOUT 退出登录 "
            + "/ AGREEMENT 签署协议 / SECURITY 修改密码 / PROFILE 个人资料、联系方式与偏好 "
            + "/ TOKEN 授权码 / ACCOUNT 账号设置与注销 / ADMIN 管理员操作 / APPLICATION 投递记录与回收站 "
            + "/ RESUME 简历 / SYSTEM 系统设置、数据库备份与恢复 / OTHER 其他写操作",
            allowableValues = {"LOGIN", "REGISTER", "LOGOUT", "AGREEMENT", "SECURITY", "PROFILE",
                    "TOKEN", "ACCOUNT", "ADMIN", "APPLICATION", "RESUME", "SYSTEM", "OTHER"},
            example = "APPLICATION", accessMode = Schema.AccessMode.READ_ONLY)
    private String operationType;

    @Schema(description = "具体动作，服务端由 HTTP 方法或路径推导：CREATE 创建 / UPDATE 修改 "
            + "/ DELETE 删除 / LOGIN 登录 / LOGOUT 退出 / REGISTER 注册 / SIGN 签署协议 "
            + "/ EXPORT 导出 / BACKUP 备份 / RESTORE 恢复 / OTHER 其他",
            allowableValues = {"CREATE", "UPDATE", "DELETE", "LOGIN", "LOGOUT", "REGISTER", "SIGN",
                    "EXPORT", "BACKUP", "RESTORE", "OTHER"}, example = "CREATE",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String action;

    @Schema(description = "中文描述文案，服务端按路径模板生成，可直接展示在操作日志列表",
            example = "投递记录创建", accessMode = Schema.AccessMode.READ_ONLY)
    private String description;

    @Schema(description = "HTTP 方法；只有 POST、PUT、PATCH、DELETE 这四类写请求会被记录",
            allowableValues = {"POST", "PUT", "PATCH", "DELETE"}, example = "POST",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String method;

    @Schema(description = "请求路径（不含查询串），服务端截断到 255 字符", example = "/api/applications",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String path;

    @Schema(description = "客户端 IP，服务端从 X-Forwarded-For 或 X-Real-IP 取第一个地址，"
            + "都没有时取连接来源地址", example = "203.0.113.24", accessMode = Schema.AccessMode.READ_ONLY)
    private String ip;

    @Schema(description = "请求头 User-Agent 原样保存，截断到 255 字符", example = "Mozilla/5.0 ... Chrome/131.0",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String userAgent;

    @Schema(description = "操作时间，服务器时区的 ISO-8601，列表按它倒序排列",
            example = "2026-12-03T20:11:42", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;
}
