import { Button, Modal } from "antd";
import dayjs from "dayjs";
import type { MaintenancePublicStatus } from "../api/types";
import { useI18n } from "../i18n";

interface Props {
  open: boolean;
  info: MaintenancePublicStatus | null;
  onClose: () => void;
}

function formatTime(value?: string | null) {
  return value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—";
}

/** 维护中的插图：左侧戴安全帽的维护人员、齿轮与扳手。 */
function MaintenanceIllustration() {
  return (
    <svg className="maintenance-illustration" viewBox="0 0 360 360" role="img" aria-hidden="true">
      <defs>
        <linearGradient id="maintBg" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#e9f5f0" />
          <stop offset="100%" stopColor="#c9e3da" />
        </linearGradient>
        <linearGradient id="maintShirt" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#f7b64d" />
          <stop offset="100%" stopColor="#e8912c" />
        </linearGradient>
        <linearGradient id="maintMetal" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#9db3b9" />
          <stop offset="100%" stopColor="#617d86" />
        </linearGradient>
      </defs>

      <circle cx="180" cy="180" r="158" fill="url(#maintBg)" />
      <circle
        cx="180"
        cy="180"
        r="132"
        fill="none"
        stroke="#ffffff"
        strokeOpacity="0.6"
        strokeWidth="2"
        strokeDasharray="6 10"
      />
      <ellipse cx="180" cy="306" rx="92" ry="16" fill="#0f2d2a" opacity="0.12" />

      <g transform="translate(270 94)">
        <g className="maintenance-art-gear">
          {Array.from({ length: 8 }).map((_, index) => (
            <rect
              key={index}
              x="-7"
              y="-48"
              width="14"
              height="20"
              rx="4"
              fill="url(#maintMetal)"
              transform={`rotate(${index * 45})`}
            />
          ))}
          <circle r="34" fill="url(#maintMetal)" />
          <circle r="20" fill="#e9f5f0" />
          <circle r="11" fill="#c9e3da" />
        </g>
      </g>

      <g transform="translate(86 132)">
        <g className="maintenance-art-gear is-reverse">
          {Array.from({ length: 6 }).map((_, index) => (
            <rect
              key={index}
              x="-5"
              y="-34"
              width="10"
              height="14"
              rx="3"
              fill="#f3b55a"
              transform={`rotate(${index * 60})`}
            />
          ))}
          <circle r="24" fill="#f3b55a" />
          <circle r="12" fill="#fff3dc" />
        </g>
      </g>

      <g>
        <rect x="146" y="266" width="22" height="46" rx="11" fill="#274e48" />
        <rect x="192" y="266" width="22" height="46" rx="11" fill="#274e48" />
        <rect x="138" y="302" width="38" height="14" rx="7" fill="#173833" />
        <rect x="184" y="302" width="38" height="14" rx="7" fill="#173833" />

        <rect x="138" y="188" width="84" height="92" rx="28" fill="url(#maintShirt)" />
        <rect x="160" y="200" width="40" height="52" rx="12" fill="#ffffff" opacity="0.26" />

        <path
          d="M142 208 Q112 224 112 252"
          stroke="#f6c99a"
          strokeWidth="16"
          strokeLinecap="round"
          fill="none"
        />
        <circle cx="112" cy="256" r="10" fill="#f6c99a" />

        <path
          d="M218 208 Q250 214 260 188"
          stroke="#f6c99a"
          strokeWidth="16"
          strokeLinecap="round"
          fill="none"
        />
        <g transform="translate(258 184) rotate(28)">
          <rect x="-5" y="-8" width="10" height="66" rx="5" fill="url(#maintMetal)" />
          <path d="M-14 -12 h28 v14 h-8 v-6 h-12 v6 h-8 z" fill="url(#maintMetal)" />
        </g>

        <circle cx="180" cy="152" r="43" fill="#f6c99a" />
        <circle cx="180" cy="152" r="43" fill="none" stroke="#e8b980" strokeWidth="2" />
        <circle cx="137" cy="154" r="7" fill="#f6c99a" />
        <circle cx="223" cy="154" r="7" fill="#f6c99a" />
        <circle cx="165" cy="150" r="3.4" fill="#3b2b24" />
        <circle cx="195" cy="150" r="3.4" fill="#3b2b24" />
        <path
          d="M170 166 Q180 174 190 166"
          stroke="#3b2b24"
          strokeWidth="3"
          fill="none"
          strokeLinecap="round"
        />

        <path d="M135 148 Q180 92 225 148 L220 156 Q180 124 140 156 Z" fill="#f7f0df" />
        <rect x="130" y="145" width="100" height="12" rx="6" fill="#f7f0df" />
        <rect x="158" y="108" width="44" height="8" rx="4" fill="#f3b55a" />
        <circle cx="180" cy="118" r="6" fill="#f3b55a" />

        <path d="M150 214 L172 214 L164 240 L142 240 Z" fill="#f7f0df" opacity="0.45" />
        <path d="M210 214 L188 214 L196 240 L218 240 Z" fill="#f7f0df" opacity="0.45" />
      </g>

      <g transform="translate(222 250)">
        <circle r="24" fill="#e85d4a" />
        <rect x="-3" y="-12" width="6" height="14" rx="3" fill="#fff" />
        <circle cy="9" r="3.4" fill="#fff" />
      </g>
    </svg>
  );
}

/** 登录页维护弹窗：左侧插图，右侧维护时间与原因。 */
export function MaintenanceNoticeModal({ open, info, onClose }: Props) {
  const { t } = useI18n();

  return (
    <Modal
      open={open}
      onCancel={onClose}
      footer={
        <Button type="primary" onClick={onClose}>
          {t("maintenanceNotice.ok")}
        </Button>
      }
      width={760}
      centered
      className="maintenance-notice-modal"
      title={t("maintenanceNotice.title")}
    >
      <div className="maintenance-notice">
        <div className="maintenance-notice-art">
          <MaintenanceIllustration />
        </div>
        <div className="maintenance-notice-body">
          <p className="maintenance-notice-lead">{t("maintenanceNotice.lead")}</p>
          <div className="maintenance-notice-range">
            <div>
              <span>{t("maintenanceNotice.start")}</span>
              <strong>{formatTime(info?.startAt)}</strong>
            </div>
            <span className="maintenance-notice-arrow">→</span>
            <div>
              <span>{t("maintenanceNotice.end")}</span>
              <strong>{formatTime(info?.endAt)}</strong>
            </div>
          </div>
          <div className="maintenance-notice-reason">
            <span>{t("maintenanceNotice.reason")}</span>
            <p>{info?.reason || t("maintenanceNotice.noReason")}</p>
          </div>
        </div>
      </div>
    </Modal>
  );
}
