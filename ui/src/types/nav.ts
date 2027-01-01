/**
 * 导航配置的数据结构，与后端 NavConfig.Spec 的 JSON 形态保持一致。
 */

export interface NavEngine {
  id: string;
  name: string;
  search: string;
  home: string;
  icon: string;
  enabled: boolean;
}

export interface NavItem {
  id: string;
  name: string;
  url: string;
  icon: string;
  iconHost: string;
  tint: string;
  letterColor: string;
  initial: string;
  disabled: boolean;
}

export interface NavGroup {
  id: string;
  name: string;
  items: NavItem[];
  disabled: boolean;
}

/** 自定义分组下的手动条目（只含名称与链接；hidden 为 true 时前台隐藏）。 */
export interface NavSiteCustomItem {
  id: string;
  name: string;
  url: string;
  hidden?: boolean;
}

/** 站内导航自定义分组：按二级地址（URL 路径前缀）聚合内容，并可叠加手动条目。 */
export interface NavSiteCustomGroup {
  id: string;
  title: string;
  /** 二级地址（URL 路径前缀），形如 `/notes/`。 */
  path: string;
  enabled: boolean;
  /** 最多显示条数（1~50）。 */
  maxItems: number;
  items: NavSiteCustomItem[];
}

/** 对站内自动聚合条目的覆盖设置：键为原始链接 url。pinned 三态：true 置顶、false 显式取消内容自带置顶、缺省跟随内容。 */
export interface NavSiteOverride {
  url: string;
  hidden?: boolean;
  pinned?: boolean;
  title?: string;
  link?: string;
}

export interface NavSiteContent {
  enabled: boolean;
  /** 博客站点地址（站内内容链接的基址，如 https://liix.cn）；留空时默认取导航站主域名（nav.liix.cn → liix.cn）。 */
  siteBaseUrl: string;
  postsEnabled: boolean;
  maxPosts: number;
  postsTitle: string;
  postsPath: string;
  pagesEnabled: boolean;
  maxPages: number;
  pagesTitle: string;
  pagesPath: string;
  categoriesEnabled: boolean;
  maxCategories: number;
  categoriesTitle: string;
  categoriesPath: string;
  tagsEnabled: boolean;
  maxTags: number;
  tagsTitle: string;
  tagsPath: string;
  /** 自定义分组列表。 */
  customGroups: NavSiteCustomGroup[];
  /** 分组展示顺序（默认分组键 posts/pages/categories/tags 与自定义分组 id）。 */
  groupOrder: string[];
  /** 条目覆盖设置。 */
  overrides: NavSiteOverride[];
  /** 各分组自动聚合条目的自定义顺序：键为分组键，值为条目 url 的有序列表；未列出的条目按默认顺序排在后面。 */
  itemOrders?: Record<string, string[]>;
}

/** 主题配色：浅色或深色模式下的主色与背景渐变起止色。 */
export interface NavThemeColors {
  accent: string;
  bgTop: string;
  bgBottom: string;
}

/** 背景特效：none / 静态（mesh 弥散、bokeh 光斑、vignette 暗角聚光）/ 动态（flow 流动渐变、blobs 漂浮光斑、aurora 极光、particles 粒子、laser 激光扫过、gridpulse 网格脉冲、scan 扫描线、meteor 流星）。 */
export type NavEffectBg =
  | "none"
  | "mesh"
  | "bokeh"
  | "vignette"
  | "flow"
  | "blobs"
  | "aurora"
  | "particles"
  | "laser"
  | "gridpulse"
  | "scan"
  | "meteor";
/** 交互样式：none / lift 图标起伏 / spotlight 指针高亮 / glow 悬停发光 / sheen 悬停扫光 / borderflow 流光描边 / tilt 3D 倾斜 / neon 霓虹描边。 */
export type NavInteractive =
  | "none"
  | "lift"
  | "spotlight"
  | "glow"
  | "sheen"
  | "borderflow"
  | "tilt"
  | "neon";
/** 动画速度：slow / normal / fast。 */
export type NavSpeed = "slow" | "normal" | "fast";
/** 效果强度：subtle 克制 / normal 标准 / bold 强烈。 */
export type NavFxIntensity = "subtle" | "normal" | "bold";
/** 入场动效：none / fade 淡入 / rise 上浮 / stagger 逐项浮现。 */
export type NavEntrance = "none" | "fade" | "rise" | "stagger";
/** 卡片样式：soft / outline / solid / ghost / glass（毛玻璃）。 */
export type NavCard = "soft" | "outline" | "solid" | "ghost" | "glass";

/** 主题外观：与后端 NavConfig.Theme 一致；为空时按默认主题渲染。 */
export interface NavTheme {
  preset: string;
  defaultMode: "system" | "light" | "dark";
  light: NavThemeColors;
  dark: NavThemeColors;
  radius: "none" | "sm" | "md" | "lg";
  card: NavCard;
  density: "compact" | "normal" | "cozy";
  columns: 0 | 4 | 5 | 6;
  maxWidth: 960 | 1120 | 1280 | 1440;
  background: "gradient" | "plain" | "grid" | "dots";
  font: "system" | "serif" | "round" | "mono";
  motion: boolean;
  /** 减弱动态效果：保留基础颜色/透明度过渡，停用背景特效动画、悬停位移与图标跳动等大幅动态。 */
  reduceMotion: boolean;
  showSearch: boolean;
  effectBg: NavEffectBg;
  interactive: NavInteractive;
  speed: NavSpeed;
  /** 效果强度：缩放背景特效与交互的亮度、饱和度。 */
  fxIntensity: NavFxIntensity;
  /** 入场动效：页面载入时播放一次。 */
  entrance: NavEntrance;
  allowVisitorOverride: boolean;
  /** 内置皮肤标识（服务端白名单）：none 或 6 套预制模板的 id；前台由内置静态 CSS 与固定脚本声明式呈现，不接受外部 code。 */
  skin: NavSkin;
}

/** 内置皮肤：none（无）或 6 套预制模板的内置皮肤标识。 */
export type NavSkin =
  | "none"
  | "liquid-glass"
  | "forest-ink"
  | "aurora-night"
  | "dawn-blush"
  | "minimal-mono"
  | "star-tech";

/** 后台设计工作室的预览深浅模式（只影响预览 iframe，不写库）。 */
export type NavThemePreviewMode = "system" | "light" | "dark";

/** 页面设计：保存的一套导航主题样式，可在「页面设计」中编辑、启用。 */
export interface NavDesign {
  id: string;
  name: string;
  description: string;
  theme: NavTheme;
  updatedAt: string;
}

export interface NavSettings {
  title: string;
  footer: string;
  logo: string;
  showClock: boolean;
  iconMode: string;
  /** 是否允许未设置图标时按域名向 favicon.im 获取站点图标。 */
  faviconEnabled: boolean;
  /** 是否允许未设置图标时按域名向 favicon.im 获取搜索引擎图标（与站点开关相互独立）。 */
  engineFaviconEnabled: boolean;
  engines: NavEngine[];
  siteContent: NavSiteContent;
  theme?: NavTheme;
  /** 页面设计列表（每个设计保存一套主题样式）。 */
  designs: NavDesign[];
  /** 当前启用的页面设计 id；为空表示未关联任何页面设计。 */
  activeDesignId: string;
}

export interface NavSpec {
  settings: NavSettings;
  groups: NavGroup[];
  updatedAt: string;
  rev: number;
}

export type EngineErrors = Partial<Record<"name" | "search" | "home" | "icon", string>>;

/* ---------------- AI 创作 ---------------- */

/** GET /ai 返回的可用性状态。 */
export interface NavAiStatus {
  available: boolean;
  foundationEnabled: boolean;
  modelReady: boolean;
  reason: string;
  /** 是否可自选语言模型（存在已启用的语言模型时为 true）。 */
  canChooseModel?: boolean;
}

/** GET /ai-models 返回的单个可选语言模型。 */
export interface NavAiModelOption {
  name: string;
  label: string;
  provider: string;
  isDefault: boolean;
}

/** GET /ai-models 响应：可选模型列表与默认模型名。 */
export interface NavAiModelsResult {
  models: NavAiModelOption[];
  defaultModel: string;
}

/** GET /site-groups 返回的站内条目（后台编辑覆盖/手动条目用）。 */
export interface NavSiteAdminItem {
  name: string;
  /** 原始链接（覆盖设置的键）。 */
  url: string;
  hidden: boolean;
  /** 应用覆盖后的实际置顶状态。 */
  pinned: boolean;
  /** 内容自带置顶（用于区分「取消置顶」需写 pinned:false 显式覆盖）。 */
  contentPinned?: boolean;
  /** 覆盖后的名称，未覆盖为 null。 */
  title: string | null;
  /** 覆盖后的链接，未覆盖为 null。 */
  link: string | null;
}

/** GET /site-groups 返回的分组（含被隐藏条目，不截断条数）。 */
export interface NavSiteAdminGroup {
  key: string;
  /** posts / pages / categories / tags / custom。 */
  kind: string;
  title: string;
  path: string;
  enabled: boolean;
  max: number;
  /** 自动聚合出的条目。 */
  auto: NavSiteAdminItem[];
  /** 自定义分组的手动条目。 */
  manual: NavSiteAdminItem[];
}

export interface NavSiteGroupsResult {
  groups: NavSiteAdminGroup[];
}

/** AI 草稿的应用方式：追加 / 合并同名 / 替换全部。 */
export type NavAiMode = "append" | "merge" | "replace";

/** POST /ai 请求体。 */
export interface NavAiRequest {
  prompt: string;
  mode: NavAiMode;
  groupCount: number;
  itemsPerGroup: number;
  /** 指定的语言模型名（AiModel.metadata.name）；为空时用默认语言模型。 */
  modelName?: string;
}

/** 后端清洗后返回的站点（只含名称与链接）。 */
export interface NavAiItem {
  id?: string;
  name: string;
  url: string;
  disabled?: boolean;
}

/** 后端清洗后返回的分类。 */
export interface NavAiGroup {
  id?: string;
  name: string;
  items?: NavAiItem[];
  disabled?: boolean;
}

/** 被丢弃的站点及原因。 */
export interface NavAiDropped {
  name: string;
  url: string;
  reason: string;
}

/** POST /ai 响应。 */
export interface NavAiResult {
  groups: NavAiGroup[];
  stats: {
    groups: number;
    items: number;
    dropped: number;
    duplicates: number;
  };
  dropped: NavAiDropped[];
  warnings: string[];
  usage: { inputTokens: number; outputTokens: number };
  finishReason: string;
}

/** 后台内存里的草稿站点（带勾选状态）。 */
export interface NavAiDraftItem {
  id: string;
  name: string;
  url: string;
  selected: boolean;
}

/** 后台内存里的草稿分类。 */
export interface NavAiDraftGroup {
  id: string;
  name: string;
  items: NavAiDraftItem[];
}

/* ---------------- AI 生成主题 ---------------- */

/** 一轮 AI 主题对话：用户描述（user）或助手已应用的主题 JSON 摘要（assistant）。 */
export interface NavAiThemeTurn {
  role: "user" | "assistant";
  content: string;
}

/** POST /ai-theme 请求体：新的样式需求、当前主题（合并基准）与最近对话历史。 */
export interface NavAiThemeRequest {
  prompt: string;
  current: NavTheme;
  history: NavAiThemeTurn[];
  /** 指定的语言模型名（AiModel.metadata.name）；为空时用默认语言模型。 */
  modelName?: string;
}

/** 单项样式改动：字段路径、中文名、改动前后的展示文案。 */
export interface NavAiThemeChange {
  field: string;
  label: string;
  from: string;
  to: string;
}

/** POST /ai-theme 响应：合并清洗后的完整主题、改动清单、警告与用量。 */
export interface NavAiThemeResult {
  theme: NavTheme;
  changes: NavAiThemeChange[];
  warnings: string[];
  usage: { inputTokens: number; outputTokens: number };
  finishReason: string;
  /** AI 用用户语言给出的一句话说明（可为空串）。 */
  summary: string;
}
