package com.jobtrack.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一响应结构：{@code {"code": 200, "message": "success", "data": ...}}。
 *
 * <p>code 使用 HTTP 状态码语义：成功固定为 200，失败为对应的错误码；
 * message 成功时为 success，失败时为可直接展示的错误信息；
 * errorCode 为可选的稳定业务错误码（如 captcha_expired），供前端做分支处理；
 * 失败时不返回 data。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "统一响应结构：所有 REST 接口（含文件流以外的接口）都包裹在这一层里，"
        + "code 使用 HTTP 状态码语义，业务数据放在 data 中")
public class Result<T> {

    public static final int SUCCESS_CODE = 200;
    public static final String SUCCESS_MESSAGE = "success";

    @Schema(description = "业务状态码：成功固定为 200，失败为对应错误码（400 参数错误、401 未登录、"
            + "403 无权限、404 不存在、409 冲突、410 已失效、423 已锁定、429 请求过频、500 服务异常）",
            example = "200")
    private int code;

    @Schema(description = "提示信息：成功固定为 success，失败时为可直接展示给用户的本地化错误文案",
            example = "success")
    private String message;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "稳定的业务错误码，例如 captcha_expired、mfa_ticket_expired；成功时不返回",
            example = "captcha_expired")
    private String errorCode;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "业务数据，失败时不返回；具体结构见各接口的返回模型")
    private T data;

    public static <T> Result<T> success(T data) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, null, data);
    }

    public static <T> Result<T> success() {
        return success(null);
    }

    public static <T> Result<T> error(int code, String message) {
        return new Result<>(code, message, null, null);
    }

    public static <T> Result<T> error(int code, String errorCode, String message) {
        return new Result<>(code, message, errorCode, null);
    }
}

