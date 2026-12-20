package com.jobtrack.config;

import com.jobtrack.common.api.Result;
import com.jobtrack.common.util.JsonUtils;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 前后端分离项目统一错误响应：始终直接写出 JSON，避免浏览器错误页转发到 /error 时
 * 被 Thymeleaf 视图解析器尝试解析不存在的 error 模板而抛出二次异常。
 */
@Controller
public class JsonErrorController implements ErrorController {

    @RequestMapping("/error")
    public void error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Object codeAttribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = codeAttribute instanceof Integer value
                ? value
                : response.getStatus();
        if (status < 400) {
            status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        }
        String message = switch (status) {
            case 400 -> "请求无效或参数错误";
            case 401 -> "未登录或登录已过期";
            case 403 -> "没有权限执行该操作";
            case 404 -> "请求的资源不存在";
            case 405 -> "不支持的请求方法";
            default -> status >= 500 ? "服务器开小差了，请稍后再试" : "请求处理失败";
        };
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(JsonUtils.toJson(Result.error(status, message)));
    }
}
