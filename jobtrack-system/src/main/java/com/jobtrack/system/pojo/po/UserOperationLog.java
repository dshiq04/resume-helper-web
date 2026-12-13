package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户操作记录。由 Spring AOP 捕获控制器操作后通过 RabbitMQ 异步写入。
 *
 * <p>用户名与昵称冗余保存，避免用户删除后操作记录失去主体信息。</p>
 */
@Data
@TableName("user_operation_log")
@Schema(description = "用户操作记录：AOP 捕获控制器写操作后经 RabbitMQ 异步落库的审计流水，"
        + "对应 user_operation_log 表；只记 POST / PUT / PATCH / DELETE，管理员按用户与时间分页查询")
public class UserOperationLog {

    @Schema(description = "日志 ID（雪花算法字符串）", example = "1853216789901234585")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "操作人所属租户（工作区）ID，取自登录态快照",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "操作人的用户 ID，用户维度日志按它检索；登录与注册从响应体反查得到",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234501")
    private String userId;

    @Schema(description = "冗余保存的登录用户名，最长 64 字符：账号改名或注销后仍能还原操作主体",
            accessMode = Schema.AccessMode.READ_ONLY, example = "li_wei")
    private String username;

    @Schema(description = "冗余保存的显示昵称，最长 64 字符，列表优先展示它",
            accessMode = Schema.AccessMode.READ_ONLY, example = "李伟")
    private String displayName;

    /** LOGIN / LOGOUT / REGISTER / AGREEMENT / PROFILE / SECURITY / APPLICATION / RESUME / TOKEN / ACCOUNT / ADMIN / SYSTEM / OTHER */
    @Schema(description = "操作分类：LOGIN 登录 / LOGOUT 退出 / REGISTER 注册 / AGREEMENT 签署协议 "
            + "/ PROFILE 资料与偏好 / SECURITY 密码安全 / APPLICATION 投递记录 / RESUME 简历 "
            + "/ TOKEN 授权码 / ACCOUNT 账号设置 / ADMIN 管理员操作 / SYSTEM 系统与数据备份 / OTHER 其他",
            allowableValues = {"LOGIN", "LOGOUT", "REGISTER", "AGREEMENT", "PROFILE", "SECURITY",
                    "APPLICATION", "RESUME", "TOKEN", "ACCOUNT", "ADMIN", "SYSTEM", "OTHER"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "APPLICATION")
    private String operationType;

    /** CREATE / UPDATE / DELETE / LOGIN / LOGOUT / REGISTER / SIGN / EXPORT / BACKUP / RESTORE / OTHER */
    @Schema(description = "动作类型：CREATE 新增 / UPDATE 修改 / DELETE 删除 / LOGIN 登录 "
            + "/ LOGOUT 退出 / REGISTER 注册 / SIGN 签署 / EXPORT 导出 / BACKUP 备份 / RESTORE 恢复 "
            + "/ OTHER 其他；多数由 HTTP 方法映射而来",
            allowableValues = {"CREATE", "UPDATE", "DELETE", "LOGIN", "LOGOUT", "REGISTER", "SIGN",
                    "EXPORT", "BACKUP", "RESTORE", "OTHER"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "UPDATE")
    private String action;

    @Schema(description = "操作的中文描述，最长 255 字符，管理端列表直接展示，例如「修改密码」",
            accessMode = Schema.AccessMode.READ_ONLY, example = "投递记录更新")
    private String description;

    @Schema(description = "HTTP 方法，大写；只有写方法才会被记录，因此取值限于这四种",
            allowableValues = {"POST", "PUT", "PATCH", "DELETE"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "PUT")
    private String method;

    @Schema(description = "请求路径，超过 255 字符会被截断，例如 /api/applications/{id}",
            accessMode = Schema.AccessMode.READ_ONLY, example = "/api/applications/1853216789901234567")
    private String path;

    @Schema(description = "客户端 IP，最长 64 字符：优先 X-Forwarded-For 首项，"
            + "其次 X-Real-IP，最后 remoteAddr", accessMode = Schema.AccessMode.READ_ONLY,
            example = "203.0.113.24")
    private String ip;

    @Schema(description = "浏览器 User-Agent，超过 255 字符会被截断",
            accessMode = Schema.AccessMode.READ_ONLY,
            example = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0")
    private String userAgent;

    @Schema(description = "操作发生时间（在切面里取当前时间随消息投递，异步落库可能略有延迟），"
            + "列表按它倒序排列", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-01T08:20:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
