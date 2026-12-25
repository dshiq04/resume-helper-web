package com.jobtrack.system.config;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.jobtrack.common.context.TenantContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;

/**
 * 多租户规则：所有业务表自动追加 tenant_id；账号与租户表本身不参与过滤，
 * 否则登录阶段无法在“还不知道租户”的情况下查询用户。
 */
public class JobTenantLineHandler implements TenantLineHandler {

    @Override
    public Expression getTenantId() {
        return new StringValue(TenantContext.require());
    }

    @Override
    public String getTenantIdColumn() {
        return "tenant_id";
    }

    @Override
    public boolean ignoreTable(String tableName) {
        return "sys_user".equalsIgnoreCase(tableName)
                || "sys_tenant".equalsIgnoreCase(tableName)
                // 权限表为全局字典与用户映射，无 tenant_id 列；
                // 注册/登录阶段查询权限时也没有租户上下文。
                || "sys_permission".equalsIgnoreCase(tableName)
                || "sys_user_permission".equalsIgnoreCase(tableName)
                // 授权码校验发生在登录之前，无法依赖 TenantContext。
                || "access_token".equalsIgnoreCase(tableName)
                || "access_token_log".equalsIgnoreCase(tableName)
                // 封禁校验同样发生在登录之前，按 user_id 查询封禁记录。
                || "sys_user_ban".equalsIgnoreCase(tableName)
                // OAuth 单点登录会话在令牌签发/校验阶段没有租户上下文，按 user_id 手工校验归属。
                || "oauth2_sso_session".equalsIgnoreCase(tableName)
                // 维护记录是全局数据，没有 tenant_id 列，管理端与定时任务直接按状态查询。
                || "maintenance_record".equalsIgnoreCase(tableName)
                // 通知由管理员发布给全局普通用户查看，图片接口未登录也可读取，均按全局表处理。
                || "notification".equalsIgnoreCase(tableName)
                || "notification_read".equalsIgnoreCase(tableName)
                || "notification_recipient".equalsIgnoreCase(tableName)
                || "media_files".equalsIgnoreCase(tableName)
                // 分享链接 / 统一评论 / 赞踩明细会被未登录访客访问（公开分享与招聘会接口），
                // 查询时没有租户上下文；归属校验由服务层按 tenant_id 手工完成。
                || "share_link".equalsIgnoreCase(tableName)
                || "comment_record".equalsIgnoreCase(tableName)
                || "share_reaction".equalsIgnoreCase(tableName)
                // 招聘会公开链接会被未登录访客按 share_uuid 访问，
                // 查询时没有租户上下文；归属校验由招聘会分享服务按 tenant_id 手工完成。
                || "job_fair_share".equalsIgnoreCase(tableName)
                || "oauth_client_app".equalsIgnoreCase(tableName);
    }
}
