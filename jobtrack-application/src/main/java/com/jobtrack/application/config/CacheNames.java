package com.jobtrack.application.config;

/**
 * 业务缓存名称。
 *
 * <p>投递、统计、简历与回收站的查询结果分别放在独立缓存中，
 * 写操作按需整体清理，下一次查询时重新读库并回填缓存。</p>
 */
public final class CacheNames {

    /** 投递列表（分页、筛选条件由缓存键区分）。 */
    public static final String APPLICATIONS = "applications";

    /** 投递年度选项。 */
    public static final String APPLICATION_YEARS = "applicationYears";

    /** 统计分析概览。 */
    public static final String STATS = "stats";

    /** 按天投递趋势。 */
    public static final String DAILY_STATS = "dailyStats";

    /** 阶段转化与公司漏斗。 */
    public static final String FUNNEL = "funnel";

    /** 简历列表。 */
    public static final String RESUMES = "resumes";

    /** 结构化个人简历（简历库列表、详情与公开主页读取）。 */
    public static final String USER_RESUMES = "userResumes";

    /** 回收站列表。 */
    public static final String TRASH = "trash";

    /** 仪表盘概览：各招聘类型投递数量、今日投递与待处理事项。 */
    public static final String DASHBOARD = "dashboard";

    /** 仪表盘日历（按月）。 */
    public static final String CALENDAR = "calendar";

    /** 仪表盘日历单日详情。 */
    public static final String DASHBOARD_DAY = "dashboardDay";

    /** 待处理事项列表与详情。 */
    public static final String PENDING_EVENTS = "pendingEvents";

    /** 招聘会列表。 */
    public static final String JOB_FAIRS = "jobFairs";

    /** 招聘会详情（基本信息 + 意向企业）。 */
    public static final String JOB_FAIR_DETAIL = "jobFairDetail";

    /** 招聘会意向企业列表。 */
    public static final String JOB_FAIR_COMPANIES = "jobFairCompanies";

    /** 招聘会公开链接设置。 */
    public static final String JOB_FAIR_SHARE = "jobFairShare";

    /** 投递分享与投递集查询（列表、详情、分享弹窗与子项）。 */
    public static final String SHARE_LINKS = "shareLinks";

    /** 所有业务缓存，用于演示数据初始化等需要全量失效的场景。 */
    public static final String[] ALL = {
            APPLICATIONS, APPLICATION_YEARS, STATS, DAILY_STATS, FUNNEL, RESUMES, USER_RESUMES, TRASH,
            DASHBOARD, CALENDAR, DASHBOARD_DAY, PENDING_EVENTS,
            JOB_FAIRS, JOB_FAIR_DETAIL, JOB_FAIR_COMPANIES, JOB_FAIR_SHARE, SHARE_LINKS
    };

    private CacheNames() {
    }
}
