import { useCallback, useEffect, useState } from "react";
import { App as AntdApp, Avatar, Modal, Skeleton, Tag } from "antd";
import { UserOutlined } from "@ant-design/icons";
import { Link, useNavigate } from "react-router-dom";
import { dashboardApi, pendingEventApi } from "../api/dashboard";
import type { DashboardData, PendingEvent } from "../api/types";
import { CalendarBoard } from "./CalendarBoard";
import { PendingEventBoard } from "./PendingEventBoard";
import { PendingEventDetailModal } from "./PendingEventDetailModal";
import { PendingEventFormModal } from "./PendingEventFormModal";
import { useI18n } from "../i18n";
import { useAppSelector } from "../store/hooks";
import { errorMessage } from "../utils/errors";
import { formatDate, notifyDataChanged, openExternalLink } from "../utils/format";

/**
 * 投递台账仪表盘：置于页面最上方。
 *
 * <p>顶部为头像（圆角）与问候语（问候与时间判断全部来自服务器，不使用客户端时间）；
 * 其下为各招聘类型投递数量小卡片、今日投递卡片、待处理事项轮换列表与事项日历。
 * 概览与日历在后端走 Spring Cache，用户名称不进入缓存。</p>
 */
export function DashboardPanel() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const navigate = useNavigate();
  const user = useAppSelector((state) => state.auth.user);
  const unreadNotificationCount = useAppSelector((state) => state.notifications.unreadCount);

  const [data, setData] = useState<DashboardData | null>(null);
  const [loading, setLoading] = useState(true);
  // 日历当前月份，缺省用服务器时间推导（首次加载后更新）。
  const [month, setMonth] = useState<string | undefined>(undefined);

  const [detailOpen, setDetailOpen] = useState(false);
  const [detailEvent, setDetailEvent] = useState<PendingEvent | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [formEditing, setFormEditing] = useState<PendingEvent | null>(null);
  const [formDefaultType, setFormDefaultType] = useState<"pending" | "written" | "interview">("pending");
  const [dayOpen, setDayOpen] = useState(false);
  const [dayLoading, setDayLoading] = useState(false);
  const [dayItems, setDayItems] = useState<PendingEvent[]>([]);
  const [dayDate, setDayDate] = useState("");

  const load = useCallback(
    async (targetMonth?: string) => {
      setLoading(true);
      try {
        const next = await dashboardApi.dashboard(targetMonth);
        setData(next);
      } catch (error) {
        message.error(errorMessage(error));
      } finally {
        setLoading(false);
      }
    },
    [message],
  );

  useEffect(() => {
    void load(month);
  }, [load, month]);

  useEffect(() => {
    // 投递或事项变化后刷新仪表盘。
    const handler = () => void load(month);
    window.addEventListener("jobtrack:data-changed", handler);
    return () => window.removeEventListener("jobtrack:data-changed", handler);
  }, [load, month]);

  const openDetail = (event: PendingEvent) => {
    // 招聘会来自 job_fair 表，点击后直接跳到招聘会详情页，不走待处理事项的修改/删除接口。
    if (event.sourceType === "jobFair") {
      navigate(`/job-fairs/${event.id}`);
      return;
    }
    setDetailEvent(event);
    setDetailOpen(true);
  };

  const openCreate = (type: "pending" | "written" | "interview" = "pending") => {
    setFormEditing(null);
    setFormDefaultType(type);
    setFormOpen(true);
  };

  /**
   * 打开修改窗口：先查询事项是否仍存在（被他人删除时后端报错，不打开窗口），
   * 存在则用服务端返回的最新数据填充表单。
   */
  const openEdit = async (event: PendingEvent) => {
    setDetailOpen(false);
    setDayOpen(false);
    try {
      const latest = await pendingEventApi.get(event.id);
      setFormEditing(latest);
      setFormOpen(true);
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const selectDate = async (date: string) => {
    setDayDate(date);
    setDayOpen(true);
    setDayLoading(true);
    try {
      const detail = await dashboardApi.calendarDay(date);
      setDayItems(detail.items);
    } catch (error) {
      message.error(errorMessage(error));
      setDayItems([]);
    } finally {
      setDayLoading(false);
    }
  };

  /**
   * 详情弹窗内的删除：先校验事项是否仍存在（不存在时后端报错，不执行删除），
   * 存在则删除，成功后关闭弹窗并刷新仪表盘。
   */
  const deleteDetailEvent = async (event: PendingEvent) => {
    try {
      await pendingEventApi.get(event.id);
      await pendingEventApi.remove(event.id);
      message.success(t("board.deleted"));
      notifyDataChanged();
      setDetailOpen(false);
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const goToLink = (event: PendingEvent) => {
    if (event.sourceType === "jobFair") {
      navigate(`/job-fairs/${event.id}`);
      return;
    }
    openExternalLink(event.link);
  };

  /**
   * 删除当日详情中的事项：先校验事项是否仍存在（不存在时后端报错，不执行删除），
   * 存在则删除并刷新当日列表与仪表盘。
   */
  const removeDayItem = async (item: PendingEvent) => {
    try {
      await pendingEventApi.get(item.id);
      await pendingEventApi.remove(item.id);
      message.success(t("board.deleted"));
      notifyDataChanged();
      await selectDate(dayDate);
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const categories = ["spring", "autumn", "internship", "social"] as const;

  return (
    <section className="board">
      <div className="board-hero">
        <Avatar
          className="board-avatar"
          size={48}
          src={user?.avatarUrl || undefined}
          icon={<UserOutlined />}
        />
        <div className="board-greeting">
          <strong>
            {data ? t(`board.greeting.${data.greeting}`) : t("common.loading")}
            {user?.displayName ? `，${user.displayName}` : ""}
          </strong>
          <span className="board-date">
            {data?.serverTime
              ? `${formatDate(data.today)} ${data.serverTime.slice(11, 16)}`
              : ""}
          </span>
        </div>
      </div>

      <div className="board-summary">
        {categories.map((category, index) => (
          <article key={category} className={`metric-card board-metric tone-${["sage", "clay", "gold", "ink"][index]}`}>
            <span className="metric-label">{t(`category.${category}`)}</span>
            <strong className="metric-value">
              {data ? data.summary.categoryCounts[category] ?? 0 : "-"}
            </strong>
            <span className="metric-note">{t("board.categoryNote")}</span>
          </article>
        ))}
      </div>

      {/* 今日已投递与未读通知卡片 */}
      <div className="board-today-row">
        <article className="metric-card board-metric tone-ink">
          <span className="metric-label">{t("board.today")}</span>
          <strong className="metric-value">{data ? data.summary.todayCount : "-"}</strong>
          <span className="metric-note">{t("board.todayNote")}</span>
        </article>
        <article className="metric-card board-metric tone-clay board-notification-card">
          <Link to="/notifications" className="board-notification-link">
            {t("notification.viewLink")}
          </Link>
          <span className="metric-label">{t("notification.unreadSummary")}</span>
          <strong className="metric-value">{unreadNotificationCount}</strong>
          <span className="metric-note">{t("notification.unreadSummaryNote")}</span>
        </article>
      </div>

      <div className="board-grid">
        <PendingEventBoard
          pending={data?.pending ?? []}
          loading={loading}
          onDetail={openDetail}
          onCreate={() => openCreate(detailEvent?.eventType ?? "pending")}
        />
        <CalendarBoard
          calendar={data?.calendar ?? null}
          loading={loading}
          onSelectDate={(date) => void selectDate(date)}
          onMonthChange={(next) => setMonth(next)}
        />
      </div>

      <PendingEventDetailModal
        open={detailOpen}
        event={detailEvent}
        onClose={() => setDetailOpen(false)}
        onDelete={(event) => void deleteDetailEvent(event)}
        onEdit={openEdit}
      />
      <PendingEventFormModal
        open={formOpen}
        editing={formEditing}
        defaultType={formDefaultType}
        onClose={() => setFormOpen(false)}
        onSaved={() => void load(month)}
      />
      <Modal
        open={dayOpen}
        onCancel={() => setDayOpen(false)}
        title={`${dayDate} ${t("board.dayDetail")}`}
        footer={null}
        width={520}
        className="board-day-modal"
      >
        {dayLoading ? (
          <Skeleton active />
        ) : dayItems.length === 0 ? (
          <p className="board-day-empty">{t("board.pendingEmpty")}</p>
        ) : (
          <div className="board-day-list">
            {dayItems.map((item) => (
              <article key={item.id} className="board-day-item">
                <div className="board-day-item-main">
                  <strong>{item.companyName}</strong>
                  <span className="board-time">
                    {formatDate(item.startAt, true)} ~ {formatDate(item.endAt, true)}
                  </span>
                  <Tag className={`board-tag type-${item.eventType}`}>
                    {t(`board.type.${item.eventType}`)}
                  </Tag>
                  {item.sourceType === "jobFair" && (
                    <Tag className="board-tag is-job-fair">{t("nav.jobFairs")}</Tag>
                  )}
                  {item.state && (
                    <Tag className={`board-tag state-${item.state}`}>
                      {t(`board.state.${item.state}`)}
                    </Tag>
                  )}
                </div>
                {item.notes && <p className="board-day-notes">{item.notes}</p>}
                <div className="board-day-actions">
                  <button type="button" className="board-link-btn" onClick={() => goToLink(item)}>
                    {t("board.go")}
                  </button>
                  {item.sourceType !== "jobFair" && (
                    <>
                      <button
                        type="button"
                        className="board-link-btn is-edit"
                        onClick={() => void openEdit(item)}
                      >
                        {t("common.edit")}
                      </button>
                      <button
                        type="button"
                        className="board-link-btn is-delete"
                        onClick={() => void removeDayItem(item)}
                      >
                        {t("common.delete")}
                      </button>
                    </>
                  )}
                </div>
              </article>
            ))}
          </div>
        )}
      </Modal>
    </section>
  );
}
