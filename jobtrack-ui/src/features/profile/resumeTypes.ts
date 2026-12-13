/**
 * 结构化个人简历的数据模型与表单字段定义。
 *
 * 后端以 JSON 整体保存，前端用同一份结构渲染编辑表单与公开主页。
 */

export type ResumeFieldType = "text" | "textarea" | "date" | "select" | "number";

export interface ResumeFieldOption {
  value: string;
  label: string;
}

export interface ResumeFieldDef {
  key: string;
  label: string;
  type?: ResumeFieldType;
  options?: ResumeFieldOption[];
  /** 占满两列（文本域等）。 */
  span?: 2;
  placeholder?: string;
}

export interface ResumeItem {
  [key: string]: string;
}

export interface ResumeContent {
  basic: ResumeItem;
  intention: ResumeItem;
  education: ResumeItem[];
  work: ResumeItem[];
  project: ResumeItem[];
  campus: ResumeItem[];
  awards: ResumeItem[];
  languages: ResumeItem[];
  skills: ResumeItem[];
  certificates: ResumeItem[];
  family: ResumeItem[];
  papers: ResumeItem[];
  patents: ResumeItem[];
  summary: ResumeItem;
  portfolio: ResumeItem[];
  competitions: ResumeItem[];
}

export const GENDER_OPTIONS: ResumeFieldOption[] = [
  { value: "男", label: "男" },
  { value: "女", label: "女" },
  { value: "其他", label: "其他" },
];

export const BASIC_FIELDS: ResumeFieldDef[] = [
  { key: "name", label: "姓名" },
  { key: "ethnicity", label: "民族", placeholder: "如：汉族" },
  { key: "phone", label: "电话" },
  { key: "email", label: "邮箱" },
  {
    key: "idType",
    label: "证件类型",
    type: "select",
    options: [
      { value: "身份证", label: "身份证" },
      { value: "护照", label: "护照" },
      { value: "港澳通行证", label: "港澳通行证" },
      { value: "台胞证", label: "台胞证" },
      { value: "其他", label: "其他" },
    ],
  },
  { key: "idNumber", label: "证件号码" },
  { key: "birthday", label: "出生日期", type: "date" },
  { key: "gender", label: "性别", type: "select", options: GENDER_OPTIONS },
  { key: "wechat", label: "微信号" },
  { key: "qq", label: "QQ" },
  {
    key: "politics",
    label: "政治面貌",
    type: "select",
    options: [
      { value: "群众", label: "群众" },
      { value: "共青团员", label: "共青团员" },
      { value: "中共党员", label: "中共党员" },
      { value: "中共预备党员", label: "中共预备党员" },
      { value: "民主党派", label: "民主党派" },
    ],
  },
  {
    key: "marital",
    label: "婚姻状况",
    type: "select",
    options: [
      { value: "未婚", label: "未婚" },
      { value: "已婚", label: "已婚" },
      { value: "离异", label: "离异" },
      { value: "其他", label: "其他" },
    ],
  },
  { key: "hukou", label: "户籍", placeholder: "如：辽宁大连" },
  { key: "nativePlace", label: "籍贯", placeholder: "如：辽宁省丹东" },
  { key: "sourcePlace", label: "生源地", placeholder: "如：大连" },
  { key: "height", label: "身高（cm）", type: "number" },
  { key: "weight", label: "体重（kg）", type: "number" },
  {
    key: "health",
    label: "健康状况",
    type: "select",
    options: [
      { value: "健康", label: "健康" },
      { value: "良好", label: "良好" },
      { value: "一般", label: "一般" },
    ],
  },
  { key: "specialty", label: "特长", placeholder: "请输入特长" },
  { key: "workYears", label: "工作年限", placeholder: "如：应届毕业生" },
  { key: "emergencyName", label: "紧急联系人姓名" },
  { key: "emergencyPhone", label: "紧急联系人电话" },
  { key: "country", label: "国家/地区", placeholder: "中国" },
  { key: "currentAddress", label: "现居住地" },
  { key: "mailingAddress", label: "通信地址", span: 2 },
];

export const INTENTION_FIELDS: ResumeFieldDef[] = [
  { key: "expectedDate", label: "预计入职时间", type: "date" },
  { key: "expectedCity", label: "期望工作城市", placeholder: "请选择期望工作城市" },
  { key: "expectedSalary", label: "期望薪资", placeholder: "如：11000" },
];

export interface ResumeListSectionDef {
  key: keyof ResumeContent;
  title: string;
  addLabel: string;
  /** 条目摘要优先取的字段，用于折叠标题。 */
  titleKeys: string[];
  fields: ResumeFieldDef[];
}

export const LIST_SECTIONS: ResumeListSectionDef[] = [
  {
    key: "education",
    title: "教育经历",
    addLabel: "继续添加教育经历",
    titleKeys: ["school", "major"],
    fields: [
      { key: "startDate", label: "开始时间", type: "date" },
      { key: "endDate", label: "结束时间", type: "date" },
      {
        key: "degree",
        label: "学历",
        type: "select",
        options: [
          { value: "高中", label: "高中" },
          { value: "大专", label: "大专" },
          { value: "本科", label: "本科" },
          { value: "硕士", label: "硕士" },
          { value: "博士", label: "博士" },
        ],
      },
      { key: "school", label: "学校" },
      { key: "college", label: "学院（院系）" },
      { key: "major", label: "专业" },
      { key: "eduDegree", label: "学位" },
      {
        key: "studyMode",
        label: "学习形式",
        type: "select",
        options: [
          { value: "全日制", label: "全日制" },
          { value: "非全日制", label: "非全日制" },
          { value: "在职", label: "在职" },
        ],
      },
      { key: "courses", label: "专业课程" },
      { key: "research", label: "研究方向" },
      { key: "thesis", label: "毕业论文", placeholder: "请输入毕业论文" },
      { key: "gpa", label: "成绩（GPA）" },
      {
        key: "rank",
        label: "专业排名",
        type: "select",
        options: [
          { value: "前5%", label: "前5%" },
          { value: "前10%", label: "前10%" },
          { value: "前20%", label: "前20%" },
          { value: "前30%", label: "前30%" },
          { value: "前50%", label: "前50%" },
        ],
      },
      {
        key: "overseas",
        label: "是否为海外教育经历",
        type: "select",
        options: [
          { value: "是", label: "是" },
          { value: "否", label: "否" },
        ],
      },
      { key: "minor", label: "辅修/双学位专业", placeholder: "请输入辅修/双学位专业" },
      { key: "advisor", label: "导师姓名", placeholder: "请输入导师姓名" },
    ],
  },
  {
    key: "work",
    title: "工作经历",
    addLabel: "继续添加工作经历",
    titleKeys: ["company", "position"],
    fields: [
      { key: "startDate", label: "开始时间", type: "date" },
      { key: "endDate", label: "结束时间", type: "date" },
      {
        key: "workType",
        label: "工作类型",
        type: "select",
        options: [
          { value: "实习", label: "实习" },
          { value: "全职", label: "全职" },
          { value: "兼职", label: "兼职" },
          { value: "项目制", label: "项目制" },
        ],
      },
      { key: "company", label: "公司" },
      { key: "department", label: "部门" },
      { key: "salary", label: "工资", placeholder: "请输入薪资（单位：元）" },
      { key: "position", label: "职位" },
      { key: "content", label: "工作内容", type: "textarea", span: 2 },
      { key: "achievements", label: "工作成果", type: "textarea", span: 2 },
      { key: "refName", label: "证明人姓名" },
      { key: "refTitle", label: "证明人职位" },
      { key: "refContact", label: "证明人联系方式" },
      { key: "leaveReason", label: "离职原因", placeholder: "请输入离职原因" },
      { key: "subordinates", label: "下属人数", placeholder: "请输入下属人数" },
    ],
  },
  {
    key: "project",
    title: "项目经历",
    addLabel: "继续添加项目经历",
    titleKeys: ["name", "position"],
    fields: [
      { key: "startDate", label: "开始时间", type: "date" },
      { key: "endDate", label: "结束时间", type: "date" },
      { key: "position", label: "职位" },
      { key: "name", label: "项目名称" },
      { key: "content", label: "项目内容", type: "textarea", span: 2 },
      { key: "duties", label: "本人职责", type: "textarea", span: 2 },
      { key: "achievements", label: "项目成果", type: "textarea", span: 2 },
      { key: "link", label: "项目链接", placeholder: "请输入项目链接" },
    ],
  },
  {
    key: "campus",
    title: "在校经历",
    addLabel: "继续添加在校经历",
    titleKeys: ["position", "type"],
    fields: [
      { key: "startDate", label: "开始时间", type: "date" },
      { key: "endDate", label: "结束时间", type: "date" },
      {
        key: "type",
        label: "经历类型",
        type: "select",
        options: [
          { value: "学生组织", label: "学生组织" },
          { value: "社团", label: "社团" },
          { value: "志愿服务", label: "志愿服务" },
          { value: "科研项目", label: "科研项目" },
          { value: "其他", label: "其他" },
        ],
      },
      { key: "position", label: "职位" },
      { key: "content", label: "工作内容", type: "textarea", span: 2 },
    ],
  },
  {
    key: "awards",
    title: "获奖情况",
    addLabel: "继续添加获奖情况",
    titleKeys: ["name"],
    fields: [
      { key: "date", label: "获奖时间", type: "date" },
      { key: "name", label: "奖励名称" },
      { key: "institution", label: "颁奖机构" },
      {
        key: "level",
        label: "奖励等级",
        type: "select",
        options: [
          { value: "国家级", label: "国家级" },
          { value: "省级", label: "省级" },
          { value: "市级", label: "市级" },
          { value: "校级", label: "校级" },
          { value: "院级", label: "院级" },
        ],
      },
      { key: "description", label: "奖励描述", type: "textarea", span: 2 },
    ],
  },
  {
    key: "languages",
    title: "外语能力",
    addLabel: "继续添加外语能力",
    titleKeys: ["language", "certName"],
    fields: [
      {
        key: "language",
        label: "外语语种",
        type: "select",
        options: [
          { value: "英语", label: "英语" },
          { value: "日语", label: "日语" },
          { value: "韩语", label: "韩语" },
          { value: "法语", label: "法语" },
          { value: "德语", label: "德语" },
          { value: "俄语", label: "俄语" },
          { value: "其他", label: "其他" },
        ],
      },
      { key: "certName", label: "证书名称" },
      { key: "level", label: "水平" },
      { key: "score", label: "成绩" },
      {
        key: "mastery",
        label: "掌握程度",
        type: "select",
        options: [
          { value: "精通", label: "精通" },
          { value: "熟练", label: "熟练" },
          { value: "日常会话", label: "日常会话" },
          { value: "入门", label: "入门" },
        ],
      },
      {
        key: "listening",
        label: "听说能力",
        type: "select",
        options: [
          { value: "精通", label: "精通" },
          { value: "熟练", label: "熟练" },
          { value: "一般", label: "一般" },
        ],
      },
      {
        key: "reading",
        label: "读写能力",
        type: "select",
        options: [
          { value: "精通", label: "精通" },
          { value: "熟练", label: "熟练" },
          { value: "一般", label: "一般" },
        ],
      },
    ],
  },
  {
    key: "skills",
    title: "计算机技能",
    addLabel: "继续添加计算机技能",
    titleKeys: ["skill"],
    fields: [
      {
        key: "skill",
        label: "技能类型",
        type: "select",
        options: [
          { value: "Java", label: "Java" },
          { value: "JavaScript", label: "JavaScript" },
          { value: "TypeScript", label: "TypeScript" },
          { value: "Python", label: "Python" },
          { value: "C/C++", label: "C/C++" },
          { value: "SQL", label: "SQL" },
          { value: "Git", label: "Git" },
          { value: "Docker", label: "Docker" },
          { value: "Linux", label: "Linux" },
          { value: "其他", label: "其他" },
        ],
      },
      {
        key: "mastery",
        label: "掌握程度",
        type: "select",
        options: [
          { value: "精通", label: "精通" },
          { value: "熟练", label: "熟练" },
          { value: "了解", label: "了解" },
        ],
      },
    ],
  },
  {
    key: "certificates",
    title: "资格证书",
    addLabel: "继续添加资格证书",
    titleKeys: ["name"],
    fields: [
      { key: "date", label: "获得时间", type: "date" },
      { key: "name", label: "证书名称" },
      { key: "number", label: "证书编号", placeholder: "请输入证书编号" },
      { key: "description", label: "证书说明", placeholder: "请输入证书说明" },
    ],
  },
  {
    key: "family",
    title: "家庭情况",
    addLabel: "继续添加家庭情况",
    titleKeys: ["name", "relation"],
    fields: [
      { key: "name", label: "姓名" },
      {
        key: "relation",
        label: "关系",
        type: "select",
        options: [
          { value: "父亲", label: "父亲" },
          { value: "母亲", label: "母亲" },
          { value: "配偶", label: "配偶" },
          { value: "子女", label: "子女" },
          { value: "其他", label: "其他" },
        ],
      },
      { key: "phone", label: "电话" },
      { key: "company", label: "公司" },
      { key: "position", label: "职位" },
      {
        key: "politics",
        label: "政治面貌",
        type: "select",
        options: [
          { value: "群众", label: "群众" },
          { value: "共青团员", label: "共青团员" },
          { value: "中共党员", label: "中共党员" },
          { value: "民主党派", label: "民主党派" },
        ],
      },
    ],
  },
  {
    key: "papers",
    title: "论文期刊",
    addLabel: "继续添加论文期刊",
    titleKeys: ["title", "journal"],
    fields: [
      { key: "date", label: "发表时间", type: "date" },
      { key: "journal", label: "刊物名称" },
      {
        key: "journalLevel",
        label: "刊物层级",
        type: "select",
        options: [
          { value: "SCI", label: "SCI" },
          { value: "EI", label: "EI" },
          { value: "中文核心", label: "中文核心" },
          { value: "普通期刊", label: "普通期刊" },
        ],
      },
      { key: "title", label: "论文名称" },
      { key: "description", label: "论文描述", type: "textarea", span: 2 },
      { key: "authors", label: "论文作者" },
      { key: "impactFactor", label: "期刊影响因子" },
      { key: "link", label: "论文链接", placeholder: "请输入论文链接" },
    ],
  },
  {
    key: "patents",
    title: "专利",
    addLabel: "继续添加专利",
    titleKeys: ["name"],
    fields: [
      { key: "date", label: "发表时间", type: "date" },
      { key: "name", label: "专利名称" },
      { key: "number", label: "专利编号", placeholder: "请输入专利编号" },
      {
        key: "type",
        label: "专利类型",
        type: "select",
        options: [
          { value: "发明专利", label: "发明专利" },
          { value: "实用新型", label: "实用新型" },
          { value: "外观设计", label: "外观设计" },
        ],
      },
      { key: "result", label: "专利成果", type: "textarea", span: 2 },
    ],
  },
  {
    key: "portfolio",
    title: "作品集",
    addLabel: "继续添加作品集",
    titleKeys: ["name"],
    fields: [
      { key: "name", label: "作品名称" },
      { key: "link", label: "作品链接", placeholder: "请输入作品链接" },
      { key: "description", label: "描述", type: "textarea", span: 2 },
    ],
  },
  {
    key: "competitions",
    title: "竞赛",
    addLabel: "继续添加竞赛",
    titleKeys: ["name"],
    fields: [
      { key: "name", label: "竞赛名称" },
      { key: "date", label: "参与时间", type: "date" },
      { key: "description", label: "详情内容", type: "textarea", span: 2 },
    ],
  },
];

export const SUMMARY_FIELDS: ResumeFieldDef[] = [
  { key: "selfEvaluation", label: "自我评价", type: "textarea", span: 2 },
  { key: "hobbies", label: "兴趣爱好", type: "textarea", span: 2 },
];

export const SUMMARY_SECTION = {
  key: "summary" as const,
  title: "自我评价与兴趣爱好",
  addLabel: "",
  titleKeys: [],
  fields: SUMMARY_FIELDS,
};

export const ALL_RESUME_SECTIONS = [
  { id: "resume-basic", title: "基本信息" },
  { id: "resume-intention", title: "求职意向" },
  ...LIST_SECTIONS.map((section) => ({
    id: `resume-${String(section.key)}`,
    title: section.title,
  })),
  { id: "resume-summary", title: "自我评价" },
];

const BASIC_DEFAULTS: ResumeItem = Object.fromEntries(
  BASIC_FIELDS.map((field) => [field.key, ""]),
);
BASIC_DEFAULTS.country = "中国";

const INTENTION_DEFAULTS: ResumeItem = Object.fromEntries(
  INTENTION_FIELDS.map((field) => [field.key, ""]),
);

const SUMMARY_DEFAULTS: ResumeItem = Object.fromEntries(
  SUMMARY_FIELDS.map((field) => [field.key, ""]),
);

export function emptyItem(fields: ResumeFieldDef[]): ResumeItem {
  return Object.fromEntries(fields.map((field) => [field.key, ""]));
}

export function defaultResumeContent(): ResumeContent {
  return {
    basic: { ...BASIC_DEFAULTS },
    intention: { ...INTENTION_DEFAULTS },
    education: [],
    work: [],
    project: [],
    campus: [],
    awards: [],
    languages: [],
    skills: [],
    certificates: [],
    family: [],
    papers: [],
    patents: [],
    summary: { ...SUMMARY_DEFAULTS },
    portfolio: [],
    competitions: [],
  };
}

/** 把接口返回的 JSON 补齐为完整结构，防止旧数据缺字段导致表单报错。 */
export function normalizeResumeContent(value: unknown): ResumeContent {
  const fallback = defaultResumeContent();
  if (!value || typeof value !== "object") {
    return fallback;
  }
  const source = value as Record<string, unknown>;
  const basic = { ...fallback.basic, ...(asRecord(source.basic) ?? {}) };
  const intention = { ...fallback.intention, ...(asRecord(source.intention) ?? {}) };
  const summary = { ...fallback.summary, ...(asRecord(source.summary) ?? {}) };
  const result: ResumeContent = {
    basic,
    intention,
    summary,
    education: asList(source.education),
    work: asList(source.work),
    project: asList(source.project),
    campus: asList(source.campus),
    awards: asList(source.awards),
    languages: asList(source.languages),
    skills: asList(source.skills),
    certificates: asList(source.certificates),
    family: asList(source.family),
    papers: asList(source.papers),
    patents: asList(source.patents),
    portfolio: asList(source.portfolio),
    competitions: asList(source.competitions),
  };
  return result;
}

function asRecord(value: unknown): ResumeItem | null {
  if (!value || typeof value !== "object" || Array.isArray(value)) {
    return null;
  }
  const result: ResumeItem = {};
  Object.entries(value as Record<string, unknown>).forEach(([key, item]) => {
    result[key] = item == null ? "" : String(item);
  });
  return result;
}

function asList(value: unknown): ResumeItem[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.map((item) => asRecord(item) ?? {});
}

export function hasResumeContent(content: ResumeContent): boolean {
  const { basic, intention, summary, ...lists } = content;
  return hasValues(basic)
    || hasValues(intention)
    || hasValues(summary)
    || Object.values(lists).some((items) => items.some((item) => hasValues(item)));
}

function hasValues(record: ResumeItem): boolean {
  return Object.values(record).some((value) => value != null && String(value).trim() !== "");
}
