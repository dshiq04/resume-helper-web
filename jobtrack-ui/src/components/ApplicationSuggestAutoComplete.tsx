import { useEffect, useRef, useState, type ReactNode } from "react";
import { AutoComplete } from "antd";
import { adminApi } from "../api/admin";
import { applicationApi } from "../api/applications";
import type { ApplicationSuggest } from "../api/types";
import { useI18n } from "../i18n";

/** 选中联想项时回传给表单：编号随表单提交，链接用于预填。 */
export interface SelectedApplication {
  id: string;
  companyName: string;
  link: string;
}

interface SuggestOption {
  /** 下拉选项唯一键：用投递编号保证不重复。 */
  key: string;
  /** 选项值：直接是企业名称，键盘上下移动时输入框显示的仍是公司名。 */
  value: string;
  label: ReactNode;
  disabled?: boolean;
  raw: ApplicationSuggest | null;
}

/** 每页条数：与后端 pageSize 上限保持一致。 */
const PAGE_SIZE = 20;

/** 把关键词命中部分高亮：按不区分大小写的字面量拆分。 */
function highlightName(name: string, keyword: string): ReactNode {
  const query = keyword.trim().toLowerCase();
  if (!query) {
    return name;
  }
  const lower = name.toLowerCase();
  const parts: ReactNode[] = [];
  let from = 0;
  let hit = lower.indexOf(query, from);
  while (hit >= 0) {
    if (hit > from) {
      parts.push(name.slice(from, hit));
    }
    parts.push(
      <span key={`${hit}-${query.length}`} className="suggest-hit">
        {name.slice(hit, hit + query.length)}
      </span>,
    );
    from = hit + query.length;
    hit = lower.indexOf(query, from);
  }
  if (from < name.length) {
    parts.push(name.slice(from));
  }
  return parts;
}

/**
 * 事项表单的公司搜索框：输入即搜索当前用户的投递记录（防抖 + 过期响应丢弃），
 * 下拉展示企业名称、投递类型与年度（后端按年度降序分页返回，关键词高亮）。
 * 下拉滚动到底部自动加载下一页并追加到列表。
 * 选中项把投递编号回传给表单随提交传递；直接输入未匹配内容时同样兼容，
 * 此时编号为空，后端不做投递状态同步。
 * 空关键词（如打开编辑弹窗回显公司名、选中联想项回显）不发起联想请求，
 * 避免无谓地拉取全量第一页。
 */
export function ApplicationSuggestAutoComplete({
  value,
  onChange,
  onApplicationSelect,
  selectedCompanyName,
  placeholder,
  adminUserId,
}: {
  value?: string;
  onChange?: (value: string) => void;
  onApplicationSelect?: (selected: SelectedApplication | null) => void;
  /** 当前已关联投递的公司名：值与它一致视为选中回显，不发起联想请求。 */
  selectedCompanyName?: string | null;
  placeholder?: string;
  /** 管理员代指定用户操作时，联想使用目标用户的投递记录。 */
  adminUserId?: string;
}) {
  const { t } = useI18n();
  const [options, setOptions] = useState<SuggestOption[]>([]);
  const [loadingMore, setLoadingMore] = useState(false);
  // 请求序号：只采纳最后一次输入触发的响应，避免快速输入时旧结果覆盖新结果。
  const seqRef = useRef(0);
  const keywordRef = useRef("");
  const pageRef = useRef(1);
  const totalRef = useRef(0);
  const loadingRef = useRef(false);
  const loadingMoreRef = useRef(false);

  const toOption = (item: ApplicationSuggest, keyword: string): SuggestOption => ({
    key: String(item.id),
    value: item.companyName,
    raw: item,
    label: (
      <span className="application-suggest-option">
        <span className="application-suggest-name">
          {highlightName(item.companyName, keyword)}
        </span>
        <span className="application-suggest-meta">
          {t(`category.${item.category}`)} · {item.year ?? "-"}
        </span>
      </span>
    ),
  });

  /** 请求一页；page=1 时整体替换（新搜索），否则追加到现有列表末尾。 */
  const fetchPage = (keyword: string, page: number) => {
    const seq = ++seqRef.current;
    loadingRef.current = true;
    const request = adminUserId
      ? adminApi.suggestApplications(adminUserId, keyword || undefined, page, PAGE_SIZE)
      : applicationApi.suggest(keyword || undefined, page, PAGE_SIZE);
    request
      .then((result) => {
        if (seq !== seqRef.current) {
          return; // 过期响应：已有更新的输入在等待结果，直接丢弃。
        }
        totalRef.current = result.total;
        pageRef.current = page;
        setOptions((prev) => {
          const items = result.items.map((item) => toOption(item, keyword));
          return page === 1 ? items : [...prev, ...items];
        });
      })
      .catch(() => {
        if (seq === seqRef.current && page === 1) {
          totalRef.current = 0;
          setOptions([]);
        }
      })
      .finally(() => {
        if (seq === seqRef.current) {
          loadingRef.current = false;
          loadingMoreRef.current = false;
          setLoadingMore(false);
        }
      });
  };

  useEffect(() => {
    const keyword = value?.trim() ?? "";
    // 空关键词不拉全量；值与已选投递的公司名一致（选中回显或编辑弹窗恢复）不重复请求。
    if (!keyword || keyword === (selectedCompanyName ?? "").trim()) {
      return;
    }
    const timer = window.setTimeout(() => {
      keywordRef.current = keyword;
      fetchPage(keyword, 1);
    }, 220);
    return () => window.clearTimeout(timer);
    // fetchPage 依赖 t / adminUserId，随输入变化重建；这里只希望值变化时防抖搜索。
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedCompanyName, value]);

  /** 下拉滚动到底部：还有更多时自动取下一页并追加。 */
  const handlePopupScroll = (event: React.UIEvent<HTMLDivElement>) => {
    const element = event.currentTarget;
    if (element.scrollTop + element.clientHeight < element.scrollHeight - 4) {
      return;
    }
    if (loadingRef.current || loadingMoreRef.current) {
      return;
    }
    if (options.length >= totalRef.current) {
      return;
    }
    loadingMoreRef.current = true;
    setLoadingMore(true);
    fetchPage(keywordRef.current, pageRef.current + 1);
  };

  // 选中联想项时 option 携带原始记录，回传编号并显示企业名称；
  // 手工输入时 option 为空，视为自由输入并清掉已选编号。
  const handleChange = (text: string, option?: unknown) => {
    const selected = option as SuggestOption | undefined;
    if (selected?.raw) {
      onChange?.(selected.raw.companyName);
      onApplicationSelect?.({
        id: selected.raw.id,
        companyName: selected.raw.companyName,
        link: selected.raw.link ?? "",
      });
    } else {
      onChange?.(text);
      onApplicationSelect?.(null);
    }
  };

  // 加载下一页时在列表末尾追加一行禁用的“加载中”占位。
  const list: SuggestOption[] = loadingMore
    ? [
        ...options,
        {
          key: "__loading__",
          value: "__loading__",
          disabled: true,
          raw: null,
          label: <span className="application-suggest-loading">{t("board.suggestLoading")}</span>,
        },
      ]
    : options;

  return (
    <AutoComplete
      value={value}
      options={list}
      onChange={handleChange}
      onPopupScroll={handlePopupScroll}
      placeholder={placeholder}
      filterOption={false}
    />
  );
}
