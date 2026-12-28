package com.jobtrack.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * springdoc-openapi 配置：自动为全部 REST 接口生成 OpenAPI 文档。
 *
 * <p>访问入口：{@code /swagger-ui.html}（页面）与 {@code /v3/api-docs}（元数据）。
 * 生产环境必须在 application-prod.yml 中同时关闭 api-docs 与 swagger-ui，
 * 只关 UI 不关 api-docs 仍会泄露全部接口元数据。</p>
 *
 * <p>接口与模型的中文名称、描述来自各模块的
 * {@code @Tag} / {@code @Operation} / {@code @Parameter} / {@code @Schema} 注解：
 * 控制器在 {@code *.controller} 包，请求与响应模型在 {@code *.pojo.dto / vo / po} 包。
 * 新增接口时请同步补齐这三类注解，否则文档中会出现空白说明。</p>
 */
@Configuration
public class OpenApiConfig {

    /** 与 {@code @SecurityRequirement(name = "bearer-jwt")} 保持一致的方案名。 */
    public static final String BEARER_JWT = "bearer-jwt";

    /** 幂等请求 ID 方案名：Swagger UI 的 Authorize 里填一次，所有请求自动带上该请求头。 */
    public static final String REQUEST_ID_SCHEME = "request-id";

    /** 与控制器 {@code @RequestHeader} 保持一致的头名称。 */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static final String REQUEST_ID_DESCRIPTION = """
            写操作的幂等标识（UUID），对应请求头 X-Request-Id。
            在 Authorize 中填写一次即可，同一值重复提交会返回 409。
            投递台账、招聘会等主接口从该请求头读取；投递集 / 分享链接 / 待办事项等
            接口的 requestId 放在请求体中，仍需在 JSON 里单独填写。
            只读接口无需填写。""";

    /**
     * 同一个 Bearer 位置承载两种凭证：网页登录签发的 JWT 会话令牌，
     * 以及账户「授权码」页面签发、供浏览器扩展与第三方工具使用的访问令牌。
     */
    private static final String BEARER_DESCRIPTION = """
            两种凭证共用 Authorization: Bearer 头：
            1) 登录接口返回的 JWT 会话令牌，拥有全部数据范围；
            2) 账户中心签发、以 rt_ 开头的授权码令牌，权限受签发时勾选的读写范围与数据范围限制，
               且不能访问 /api/admin/** 与 /api/account/tokens/**。
            公开接口（登录注册、分享页、头像、健康检查、公共配置、授权码校验）无需填写。""";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("履途 ResumeTrail API")
                        .description("""
                                多用户简历投递管理服务：投递台账、状态时间线、简历库、统计与分享。

                                **调用约定**
                                - 统一响应结构 `Result`：`{"code": 200, "message": "success", "data": ...}`，
                                  `code` 使用 HTTP 状态码语义，失败时 `data` 不返回。
                                - 分页统一使用 `PageResult`：`items / total / page / pageSize`，页码从 1 开始。
                                - 业务枚举（投递类型、投递状态、事项类型、公开方式等）在数据库与 API 中
                                  统一使用英文小写值，多语言翻译由前端负责。
                                - 时间参数接受 `yyyy-MM-dd`、`yyyy-MM-dd HH:mm:ss` 与带时区偏移的 ISO-8601，
                                  由服务端统一换算到服务器时区；响应时间以服务器时区的 ISO-8601 字符串返回。
                                - 敏感表单（登录、注册、改密、忘记密码、注销、管理员重置密码）不提交明文，
                                  先取 `/api/auth/public-key` 公钥，用 RSA 分块加密后提交 `EncryptedFormDTO`。
                                - 文件类接口（Excel 模板与导入导出、简历文件、头像）直接返回二进制流，
                                  不包裹 `Result`，文件名通过 `Content-Disposition` 传递；上传接口仅接受
                                  `multipart/form-data`，其他内容类型返回 `400`，不支持的媒体类型返回 `415`。
                                 - 未登录访问不存在的路径时，安全过滤链会先返回 `401` 而非 `404`；
                                  登录后访问不存在的路径才返回 `404`，与安全过滤链设计一致。
                                 - 投递台账、招聘会等写操作需要幂等标识：在右上角 Authorize 的 `request-id`
                                   中填入一个 UUID，所有请求会自动携带 `X-Request-Id` 请求头；
                                   投递集 / 分享链接 / 待办事项等写操作的 `requestId` 仍在请求体中填写。

                                **鉴权模型**
                                - `/api/admin/**` 按功能拆分管理员角色（用户、在线、操作记录、权限授权）。
                                - 投递、简历、统计、资料接口受授权码数据范围（applications / resumes /
                                  statistics / profile）约束。
                                - 授权码管理接口只接受网页登录态，扩展授权码无法自行扩权。""")
                        .version("v1.3.1")
                        .license(new License().name("MIT")))
                .components(new Components()
                        // 登录后的 JWT：Swagger UI 右上角 Authorize 填入 Bearer Token。
                        .addSecuritySchemes(BEARER_JWT, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .name(BEARER_JWT)
                                .description(BEARER_DESCRIPTION))
                        // 幂等请求 ID：Authorize 中填一次，后续请求自动携带 X-Request-Id。
                        .addSecuritySchemes(REQUEST_ID_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name(REQUEST_ID_HEADER)
                                .description(REQUEST_ID_DESCRIPTION)));
        // 是否需要在文档中标注鉴权，由控制器上的 @SecurityRequirement 决定：
        // 需要登录的控制器标注 bearer-jwt，公开接口不标注，避免误判。
    }

    /**
     * 把 request-id 追加到每个接口的 security 中（与已有的 bearer-jwt 并列为 AND），
     * 使 Swagger UI 在 Authorize 填入后对所有请求都自动发送 X-Request-Id。
     *
     * <p>仅在securitySchemes里声明方案不会让 UI 真正发送该头，必须同时有 security 引用；
     * 接口级 security 会覆盖全局配置，因此这里逐个接口补齐，公开接口用独立 requirement。</p>
     */
    @Bean
    public OpenApiCustomizer requestIdSecurityCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().values().forEach(pathItem -> pathItem.readOperations().forEach(operation -> {
                List<SecurityRequirement> requirements = operation.getSecurity();
                if (requirements == null || requirements.isEmpty()) {
                    operation.setSecurity(List.of(new SecurityRequirement().addList(REQUEST_ID_SCHEME)));
                } else {
                    requirements.forEach(requirement -> requirement.addList(REQUEST_ID_SCHEME));
                }
            }));
        };
    }

    /**
     * 文档分组：把「认证与账户」「求职业务」「管理后台」拆成三个可切换的分组，
     * 便于前端联调时只看自己关心的那一部分接口。
     * group 用于 /v3/api-docs/{group} 路径，保持 ASCII；displayName 用于 UI 展示。
     */
    @Bean
    public GroupedOpenApi authAndAccountApi() {
        return GroupedOpenApi.builder()
                .group("auth")
                .displayName("1-认证与账户")
                .pathsToMatch("/api/auth/**", "/api/account/**", "/api/tokens/**",
                        "/api/config", "/api/avatar/**", "/api/system/**", "/api/health")
                .build();
    }

    @Bean
    public GroupedOpenApi businessApi() {
        return GroupedOpenApi.builder()
                .group("business")
                .displayName("2-求职业务")
                .pathsToMatch("/api/applications/**", "/api/application/**",
                        "/api/application-collections/**", "/api/resumes/**", "/api/resume/**",
                        "/api/stats/**", "/api/trash/**", "/api/share/**", "/api/share-links/**")
                .build();
    }

    @Bean
    public GroupedOpenApi adminApi() {
        return GroupedOpenApi.builder()
                .group("admin")
                .displayName("3-管理后台")
                .pathsToMatch("/api/admin/**")
                .build();
    }
}
