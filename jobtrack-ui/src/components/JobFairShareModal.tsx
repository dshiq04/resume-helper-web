import { useEffect, useMemo, useState } from "react";
import {
  App as AntdApp,
  Button,
  Checkbox,
  DatePicker,
  Empty,
  Form,
  Input,
  Modal,
  Popconfirm,
  QRCode,
  Space,
  Spin,
  Tabs,
  Tag,
  Typography,
} from "antd";
import { CopyOutlined } from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import { jobFairApiFor, jobFairShareUrl } from "../api/jobFairs";
import type { JobFairShare, JobFairShareInput } from "../api/types";
import { useI18n } from "../i18n";
import { copyText } from "../utils/clientInfo";
import { errorMessage } from "../utils/errors";
import { uuidv4 } from "../utils/uuid";

interface Props {
  open: boolean;
  jobFairId: string;
  /** 管理员代管目标用户时的用户 ID；为空表示本人端。 */
  adminUserId?: string;
  onClose: () => void;
  /** 链接生成、修改或开关状态变化后通知父页面刷新。 */
  onChanged?: () => void;
}

interface FormValues {
  range: [Dayjs, Dayjs];
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

type ShareTab = "link" | "edit";

/**
 * 招聘会公开链接弹窗。
 *
 * <p>「公开链接」模块展示二维码、地址、密码与访问规则，并提供关闭 / 重新开启；
 * 「修改设置」模块单独编辑有效期、公开方式、密码与评论开关。两个模块通过 Tab
 * 切换，避免查看链接时误改设置。</p>
 */
export function JobFairShareModal({
  open,
  jobFairId,
  adminUserId,
  onClose,
  onChanged,
}: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const api = useMemo(() => jobFairApiFor(adminUserId), [adminUserId]);
  const [form] = Form.useForm<FormValues>();
  const [share, setShare] = useState<JobFairShare | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [toggling, setToggling] = useState(false);
  const [activeTab, setActiveTab] = useState<ShareTab>("edit");

  useEffect(() => {
    if (!open || !jobFairId) {
      return;
    }
    setLoading(true);
    setActiveTab("edit");
    setShare(null);
    form.resetFields();
    void api
      .getShare(jobFairId)
      .then((result) => {
        setShare(result ?? null);
        setActiveTab(result ? "link" : "edit");
        if (result) {
          form.setFieldsValue({
            range: [dayjs(result.startAt), dayjs(result.endAt)],
            isPublic: result.isPublic,
            password: result.password,
            allowComment: result.allowComment,
            allowAnonymousComment: result.allowAnonymousComment,
          });
        } else {
          form.setFieldsValue({
            isPublic: true,
            password: "",
            allowComment: true,
            allowAnonymousComment: false,
          });
        }
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [api, form, jobFairId, message, open]);

  const shareUrl = share ? jobFairShareUrl(share.shareUuid) : "";

  const copy = (text: string) => {
    void copyText(text);
    message.success(t("common.copied"));
  };

  const save = async () => {
    setSaving(true);
    try {
      const values = await form.validateFields();
      const input: JobFairShareInput = {
        startAt: values.range[0].format("YYYY-MM-DDTHH:mm:ss"),
        endAt: values.range[1].format("YYYY-MM-DDTHH:mm:ss"),
        isPublic: values.isPublic,
        password: values.isPublic ? undefined : values.password,
        allowComment: values.allowComment,
        allowAnonymousComment: values.allowAnonymousComment,
      };
      const saved = await api.saveShare(jobFairId, input);
      setShare(saved);
      setActiveTab("link");
      message.success(t("jobFair.share.saved"));
      onChanged?.();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  const startEditing = () => {
    if (share) {
      form.setFieldsValue({
        range: [dayjs(share.startAt), dayjs(share.endAt)],
        isPublic: share.isPublic,
        password: share.password,
        allowComment: share.allowComment,
        allowAnonymousComment: share.allowAnonymousComment,
      });
    }
    setActiveTab("edit");
  };

  const toggleEnabled = async (enabled: boolean) => {
    setToggling(true);
    try {
      const saved = await api.setShareEnabled(jobFairId, enabled, uuidv4());
      setShare(saved);
      message.success(enabled ? t("jobFair.share.reopened") : t("jobFair.share.closed"));
      onChanged?.();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setToggling(false);
    }
  };

  const settingsForm = (
    <Form form={form} layout="vertical">
      <Form.Item
        name="range"
        label={t("jobFair.share.validRange")}
        rules={[{
          validator(_, value) {
            if (!value || !value[0] || !value[1]) {
              return Promise.reject(new Error(t("jobFair.share.rangeRequired")));
            }
            if (value[1].isAfter(value[0])) {
              return Promise.resolve();
            }
            return Promise.reject(new Error(t("jobFair.share.endAfterStart")));
          },
        }]}
      >
        <DatePicker.RangePicker
          showTime
          style={{ width: "100%" }}
          placeholder={[t("share.startAt"), t("share.endAt")]}
        />
      </Form.Item>
      <Space direction="vertical" size={4} style={{ width: "100%" }}>
        <Form.Item name="isPublic" valuePropName="checked" style={{ marginBottom: 0 }}>
          <Checkbox>{t("jobFair.share.public")}</Checkbox>
        </Form.Item>
        <Form.Item
          noStyle
          shouldUpdate={(previous, next) => previous.isPublic !== next.isPublic}
        >
          {() => !form.getFieldValue("isPublic") && (
            <Form.Item
              name="password"
              label={t("share.password")}
              extra={t("jobFair.share.passwordHint")}
              rules={[
                { required: true, whitespace: true, message: t("share.passwordRequired") },
                { max: 6, message: t("share.passwordMax") },
              ]}
              style={{ marginBottom: 8 }}
            >
              <Input.Password
                maxLength={6}
                placeholder={t("share.passwordPlaceholder")}
                autoComplete="new-password"
              />
            </Form.Item>
          )}
        </Form.Item>
        <Form.Item name="allowComment" valuePropName="checked" style={{ marginBottom: 0 }}>
          <Checkbox>{t("jobFair.share.allowComment")}</Checkbox>
        </Form.Item>
        <Form.Item
          noStyle
          shouldUpdate={(previous, next) => previous.allowComment !== next.allowComment}
        >
          {() => (
            <Form.Item
              name="allowAnonymousComment"
              valuePropName="checked"
              style={{ marginBottom: 0 }}
            >
              <Checkbox disabled={!form.getFieldValue("allowComment")}>
                {t("jobFair.share.allowAnonymous")}
              </Checkbox>
            </Form.Item>
          )}
        </Form.Item>
      </Space>
    </Form>
  );

  const linkPanel = share ? (
    <div className="share-info">
      <div className="share-info-qr">
        <QRCode value={shareUrl} size={180} />
      </div>
      <Space direction="vertical" size={14} style={{ width: "100%" }}>
        <div className="share-info-field">
          <span className="share-info-label">{t("jobFair.share.status")}</span>
          <Tag
            color={share.enabled ? "green" : "red"}
            className="job-fair-share-status-tag"
          >
            {share.enabled
              ? t("jobFair.share.statusEnabled")
              : t("jobFair.share.statusDisabled")}
          </Tag>
        </div>
        <div className="share-info-field">
          <span className="share-info-label">{t("jobFair.share.link")}</span>
          <Input
            readOnly
            value={shareUrl}
            addonAfter={
              <Button
                type="text"
                size="small"
                icon={<CopyOutlined />}
                aria-label={t("common.copy")}
                onClick={() => copy(shareUrl)}
              />
            }
          />
          <Typography.Link
            href={share.enabled ? shareUrl : undefined}
            target="_blank"
            rel="noopener noreferrer"
            disabled={!share.enabled}
          >
            {t("jobFair.share.open")}
          </Typography.Link>
        </div>
        {!share.isPublic && share.password && (
          <div className="share-info-field">
            <span className="share-info-label">{t("share.password")}</span>
            <Input.Password
              readOnly
              value={share.password}
              addonAfter={
                <Button
                  type="text"
                  size="small"
                  icon={<CopyOutlined />}
                  aria-label={t("common.copy")}
                  onClick={() => copy(share.password ?? "")}
                />
              }
            />
          </div>
        )}
        <div className="share-info-field">
          <span className="share-info-label">{t("jobFair.share.validRange")}</span>
          <Typography.Text>
            {dayjs(share.startAt).format("YYYY-MM-DD HH:mm")} → {dayjs(share.endAt).format("YYYY-MM-DD HH:mm")}
          </Typography.Text>
        </div>
        <Typography.Text type="secondary" className="share-info-hint">
          {share.allowComment
            ? share.allowAnonymousComment
              ? t("jobFair.share.commentBothHint")
              : t("jobFair.share.commentLoginHint")
            : t("jobFair.share.commentClosedHint")}
        </Typography.Text>
        {!share.enabled && (
          <Typography.Text type="danger" className="share-info-hint">
            {t("jobFair.share.disabledHint")}
          </Typography.Text>
        )}
      </Space>
    </div>
  ) : (
    <Empty description={t("jobFair.share.notCreatedHint")}>
      <Button type="primary" onClick={startEditing}>
        {t("jobFair.share.create")}
      </Button>
    </Empty>
  );

  const footer = loading ? (
    <div className="modal-actions">
      <Button onClick={onClose}>{t("common.close")}</Button>
    </div>
  ) : activeTab === "edit" ? (
    <div className="modal-actions">
      <Button onClick={() => (share ? setActiveTab("link") : onClose())}>
        {t("common.cancel")}
      </Button>
      <Button type="primary" loading={saving} onClick={() => void save()}>
        {t("jobFair.share.save")}
      </Button>
    </div>
  ) : (
    <div className="modal-actions">
      <Button onClick={startEditing}>{t("jobFair.share.modify")}</Button>
      {share && (share.enabled ? (
        <Popconfirm
          title={t("jobFair.share.closeConfirm")}
          okText={t("common.confirm")}
          cancelText={t("common.cancel")}
          onConfirm={() => void toggleEnabled(false)}
        >
          <Button danger loading={toggling}>
            {t("jobFair.share.closeLink")}
          </Button>
        </Popconfirm>
      ) : (
        <Button
          type="primary"
          ghost
          loading={toggling}
          onClick={() => void toggleEnabled(true)}
        >
          {t("jobFair.share.reopen")}
        </Button>
      ))}
      <Button type="primary" onClick={onClose}>{t("common.close")}</Button>
    </div>
  );

  return (
    <Modal
      open={open}
      title={t("jobFair.share.title")}
      footer={footer}
      onCancel={onClose}
      width={580}
    >
      {loading ? (
        <div className="page-loading">
          <Spin />
        </div>
      ) : (
        <Tabs
          activeKey={activeTab}
          onChange={(key) => {
            if (key === "edit") {
              startEditing();
            } else {
              setActiveTab("link");
            }
          }}
          items={[
            {
              key: "link",
              label: t("jobFair.share.tabLink"),
              forceRender: true,
              children: linkPanel,
            },
            {
              key: "edit",
              label: t("jobFair.share.tabEdit"),
              forceRender: true,
              children: settingsForm,
            },
          ]}
        />
      )}
    </Modal>
  );
}
