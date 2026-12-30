# plugin-nav（网址导航 Halo 插件）

[![Release](https://img.shields.io/github/v/release/in12s/plugin-nav)](https://github.com/in12s/plugin-nav/releases)
[![License](https://img.shields.io/github/license/in12s/plugin-nav)](LICENSE)

Halo 2.27+（已适配 2.28）网址导航插件：把常用站点、分类、搜索引擎与页面样式保存在 Halo 自定义模型 `NavConfig` 中，并自动把**本站已发布的文章、独立页面、分类与标签**聚合为导航分组，与「常规导航」分成两种模式由访客切换。

- 前台导航页：`/nav`（公开访问）
- 后台入口：Console 左侧菜单 **工具 → 网址导航**（`/console/nav`，标签页 站点 / 配置 / 页面设计）
- 数据存储：自定义模型 `cn.in12/v1alpha1 NavConfig` 的 `default` 对象（开发者自有命名空间，不使用 `run.halo.*` / `*.halo.run`）
- 预置数据：首次启用时自动创建 8 个分类、95 个站点、4 个搜索引擎，可在后台任意修改
- 可选能力：安装官方插件 **AI Foundation**（`>=1.4.0 & <2.0.0`）后，可在页面设计工作室用提示词生成站点草稿或调整页面样式

## 功能要点

- **站点与分类**：分类胶囊 + 单分类聚焦列表，行内改名称/链接；编辑态支持勾选、按点击顺序「保存排序」、复制、移动、禁用、启用、删除；站点行内可设置图标地址、上传本地图片、首字与底色。
- **站内内容导航**（默认开启）：自动聚合本站已发布且公开的文章、独立页面、分类与标签，显示在「站内导航」模式；可按类开关、改分组标题/二级地址/条数，添加自定义分组与手动条目，逐条隐藏、置顶、改名、改链接。
- **页面设计与设计工作室**（v1.0.0）：后台「页面设计」保存多套设计（16:10 缩略图、编辑/启用/复制/删除），从 6 套预制模板（液态玻璃 / 森林墨绿 / 极光夜色 / 晨光渐变 / 极简黑白 / 星点科技）或空白设计开始；独立工作室按 AI / 布局 / 效果 / 样式 / 配置分区编辑，右侧电脑端 / 平板端 / 手机端实时预览，可弹窗放大预览。
- **外观控件**：12 种背景特效、8 种交互样式、3 档动画速度、3 档效果强度、4 种入场动效，以及启用动效、减弱动态效果两个开关；`reduceMotion` 开启时前台停止动效与背景模糊。
- **访客调色板**：`/nav` 右上角只列出「站点默认」与后台已保存的设计，访客选择只写入本机 `localStorage`，不改动后台配置，深浅模式随所选设计自动切换。
- **AI（可选）**：设计工作室 AI 分区可切换「页面设计」（提示词生成/调整样式）与「站点设计」（提示词生成分类 + 站点草稿，勾选后应用到站点）；AI 仅输出白名单样式字段与结构化草稿，不编写 CSS 与脚本。
- **图标**：站点首字徽标，或自定义图标地址 / 本地上传；「获取站点图标」「获取搜索引擎图标」两个独立开关（默认关闭）可向 `favicon.im` 请求图标，失败时自动回退首字。

## 构建

要求：JDK 21、Node.js 22+、pnpm。

```bash
cd plugin-nav
./gradlew build          # Windows: gradlew.bat build
```

产物：`build/libs/plugin-nav-1.0.0.jar`（含 UI 资源、`extensions/` 预置对象与 pinyin4j 依赖；AI Foundation API 为 `compileOnly`，不打进 JAR）。

```bash
./gradlew test           # Java 单元测试（16 个测试类 / 156 项）
cd ui && node --test tests/*.test.ts   # UI 单元测试（7 个文件 / 68 项）
./gradlew haloServer     # 需要本地 Docker，自动起 Halo 联调
```

## 界面截图

**前台 `/nav`**

- 前台导航页（常规导航，预置 8 分类 95 站点，5 列排满整行）：
  ![前台导航页](docs/screenshots/01-front-nav.png?v=20261226)
- 开启「获取站点图标」后图标铺满徽章（无底色留白）：
  ![前台图标满铺显示](docs/screenshots/21-front-favicon-full.png?v=20261226)
- 「站内导航」模式（自动聚合本站文章、独立页面、分类与标签）：
  ![前台站内内容分组](docs/screenshots/02-front-site-content.png?v=20261225)
- 前台效果（激光扫过 + 霓虹描边 / 极光 + 指针高亮）：
  ![前台激光扫过与霓虹描边](docs/screenshots/25-front-laser-neon.png?v=20261231)
  ![前台效果示例](docs/screenshots/16-front-effect.png?v=20261225)
- 液态玻璃模板（单层整屏虚化）、极光背景与深色模式：
  ![前台液态玻璃](docs/screenshots/61-front-liquid-glass.png?v=20261232)
  ![前台极光](docs/screenshots/62-front-aurora.png?v=20261232)
  ![前台液态玻璃深色](docs/screenshots/63-front-liquid-glass-dark.png?v=20261232)
- 站内导航分组与后台编辑后同步：
  ![前台站内导航分组同步](docs/screenshots/68-front-site-nav-sync.png?v=20261235)
- 访客调色板（已保存设计 / 后台尚未保存设计时的空状态）：
  ![前台调色板](docs/screenshots/12-palette.png?v=20261225)
  ![调色板空状态](docs/screenshots/17-palette-empty.png?v=20261225)

**后台：站点 / 配置 / 页面设计**

- 站点标签页（菜单「工具 → 网址导航」，站点行右侧「更多设置」「删除站点」）：
  ![Console 后台](docs/screenshots/03-console-admin.png?v=20261228)
- 站点编辑与按点击顺序保存排序：
  ![站点编辑保存排序](docs/screenshots/14-site-sort.png?v=20261225)
- 顶级分类编辑（批量操作条在胶囊上方）与排序复选框：
  ![顶级分类编辑布局](docs/screenshots/18-group-edit.png?v=20261225)
  ![顶级分类排序复选框](docs/screenshots/19-group-sort.png?v=20261225)
- 配置标签页（含独立图标开关、Logo、搜索引擎、站内内容导航）：
  ![后台配置页](docs/screenshots/04-admin-config.png?v=20261228)
- 搜索引擎编辑：
  ![搜索引擎编辑](docs/screenshots/13-engine-edit.png?v=20261225)
- 站内内容导航（非编辑态胶囊为开关 / 编辑态 / 条目面板 / 自定义分组）：
  ![站内内容导航](docs/screenshots/64-desktop1440-config-site-nav.png?v=20261235)
  ![站内内容导航编辑态](docs/screenshots/65-desktop1440-config-site-nav-edit.png?v=20261235)
  ![站内内容导航条目面板](docs/screenshots/66-desktop1440-config-site-nav-items.png?v=20261235)
  ![自定义分组与手动条目](docs/screenshots/67-desktop1440-config-site-nav-custom.png?v=20261235)
- 分组与条目批量栏、复制条目弹窗、批量删除：
  ![分组批量栏](docs/screenshots/73-desktop1440-config-site-nav-batchbar.png?v=20261236)
  ![条目批量栏](docs/screenshots/74-desktop1440-config-site-nav-items-batchbar.png?v=20261236)
  ![复制条目弹窗](docs/screenshots/75-desktop1440-config-site-manual-pick.png?v=20261236)
  ![批量删除后](docs/screenshots/76-desktop1440-config-site-nav-batch-ops.png?v=20261236)
- 页面设计标签页（已保存设计 + 6 套模板与空白设计）：
  ![页面设计标签页](docs/screenshots/08-design-list.png?v=20261228)
- 侧栏菜单图标：
  ![侧栏菜单 Logo](docs/screenshots/20-sidebar-logo.png?v=20261225)

**设计工作室**

- 布局分区（圆角 / 卡片样式 / 密度 / 列数 / 最大宽度）：
  ![设计工作室布局分区](docs/screenshots/30-studio-layout-maxwidth.png?v=20261228)
- 配置 / 效果 / 样式分区（5 项菜单）：
  ![配置分区](docs/screenshots/56-desktop1440-config.png?v=20261229)
  ![效果分区](docs/screenshots/57-desktop1440-effect-only.png?v=20261229)
  ![样式分区](docs/screenshots/58-desktop1440-style-only.png?v=20261229)
  ![配置分区去三段大标题](docs/screenshots/78-desktop1440-config-no-group-titles.png?v=20261236)
- 效果分区（背景 12 种 / 交互 8 种）与放大预览：
  ![设计工作室效果分区](docs/screenshots/26-studio-new-effects.png?v=20261228)
  ![放大预览](docs/screenshots/10-design-studio-large.png?v=20261225)
- AI 分区：站点设计、生成结果、样式设计结果与模型选择：
  ![AI 站点设计](docs/screenshots/28-ai-site-design.png?v=20261228)
  ![AI 站点设计结果](docs/screenshots/29-ai-site-result.png?v=20261228)
  ![AI 生成样式结果卡](docs/screenshots/27-ai-tech-result.png?v=20261228)
  ![页面设计 AI 模型下拉](docs/screenshots/71-desktop1440-ai-model-menu.png?v=20261235)
  ![站点设计 AI 模型选择](docs/screenshots/72-desktop1440-ai-site-model.png?v=20261235)
- 欢迎态（页面设计「随心成景」/ 站点设计「点题成集」）：
  ![桌面 1440 页面设计欢迎态](docs/screenshots/52-desktop1440-ai-topic-welcome.png?v=20261229)
  ![手机 390 页面设计欢迎态](docs/screenshots/53-mobile390-ai-topic-welcome.png?v=20261229)
  ![桌面 1440 站点设计欢迎态](docs/screenshots/54-desktop1440-ai-site-welcome.png?v=20261229)
  ![手机 390 站点设计欢迎态](docs/screenshots/55-mobile390-ai-site-welcome.png?v=20261229)
- 开关自动保存与状态标签位置：
  ![减弱动态效果开关](docs/screenshots/22-studio-reduce-motion.png?v=20261226)
  ![自动保存](docs/screenshots/23-studio-autosaved.png?v=20261226)
  ![状态标签在保存按钮左侧](docs/screenshots/24-studio-active-tag-left.png?v=20261226)
- 平板 1024 与手机 390 的工作室（顶部 5 项菜单、配置分区）：
  ![平板 1024 配置分区](docs/screenshots/59-tablet1024-config.png?v=20261230)
  ![手机 390 配置分区](docs/screenshots/60-mobile390-config.png?v=20261230)

**移动端与平板端**

- 站点页分类选择框与配置页：
  ![手机端站点页](docs/screenshots/31-mobile-sites.png?v=20261228)
  ![分类选择框展开](docs/screenshots/36-mobile-category-picker.png?v=20261228)
  ![手机端配置页站内内容导航](docs/screenshots/32-mobile-config-sc.png?v=20261228)
- 工作室窄屏布局（≤1024px 菜单移到顶部横排，预览在面板下方）：
  ![手机端工作室顶部菜单](docs/screenshots/37-mobile-studio-menu-top.png?v=20261228)
  ![手机端 AI 下方预览](docs/screenshots/33-mobile-studio-ai-preview.png?v=20261228)
  ![手机端布局下方预览](docs/screenshots/34-mobile-studio-layout-preview.png?v=20261228)
  ![平板端布局与下方预览](docs/screenshots/35-tablet-studio-layout.png?v=20261228)
  ![平板 1024 顶部菜单](docs/screenshots/38-tablet1024-studio-menu-top.png?v=20261228)
- 站点「更多设置」头部（徽标底色 / 首字颜色与「恢复默认」同行）：
  ![手机 390 更多设置头部](docs/screenshots/39-mobile-adv-head.png?v=20261228)
  ![平板 768 更多设置头部](docs/screenshots/40-tablet-adv-head.png?v=20261228)
  ![桌面 1440 更多设置头部](docs/screenshots/41-desktop-adv-head.png?v=20261228)
  ![桌面 1440 取色组靠右](docs/screenshots/48-desktop1440-adv-quick-right.png?v=20261229)
  ![平板 1024 取色紧跟恢复默认](docs/screenshots/49-tablet1024-adv-head-inline.png?v=20261229)
  ![手机 390 取色紧跟恢复默认](docs/screenshots/50-mobile390-adv-head-inline.png?v=20261229)
  ![手机 360 取色不折行](docs/screenshots/51-mobile360-adv-head-inline.png?v=20261229)
- 工作室「交互」与「配色」一行两个（手机 / 平板 / 桌面）：
  ![手机 390 交互](docs/screenshots/42-mobile-effect-inter-two.png?v=20261228)
  ![手机 390 配色](docs/screenshots/43-mobile-style-colors-two.png?v=20261228)
  ![平板 768 交互](docs/screenshots/44-tablet-effect-inter-two.png?v=20261228)
  ![平板 768 配色](docs/screenshots/45-tablet-style-colors-two.png?v=20261228)
  ![桌面 1440 交互](docs/screenshots/46-desktop-effect-inter-two.png?v=20261228)
  ![桌面 1440 配色](docs/screenshots/47-desktop-style-colors-two.png?v=20261228)
- 手机端站内导航（条目面板 / 编辑态 / 分组批量栏）：
  ![手机端条目面板](docs/screenshots/69-mobile390-config-site-nav-items.png?v=20261235)
  ![手机端编辑态](docs/screenshots/70-mobile390-config-site-nav-edit.png?v=20261235)
  ![手机端分组批量栏](docs/screenshots/77-mobile390-config-site-nav-batchbar.png?v=20261236)

## 安装到 Halo

1. 在 [Releases](https://github.com/in12s/plugin-nav/releases) 下载最新 `plugin-nav-1.0.0.jar`，在 Halo 2.27+（含 2.28）的 Console →「插件」→ 上传安装并启用。
   - 如需使用设计工作室的 AI 分区，再安装并启用官方插件 [AI Foundation](https://github.com/halo-dev/plugin-ai-foundation) `>=1.4.0 & <2.0.0`，配置一个支持结构化输出的语言模型并设为默认语言模型；未安装时其他功能完全不受影响（`plugin.yaml` 声明可选依赖 `ai-foundation?`，并在应用市场标注推荐应用 `app-acslk9nu`）。
2. 启用后访问：
   - 前台：`http://<你的站点>/nav`
   - 后台：Console 左侧菜单「工具 → 网址导航」（或直接打开 `http://<你的站点>/console/nav`）。若侧边栏看不到，请向下滚动（排在「系统」分组下面）。
3. 首次启用由 Halo 创建预置 `NavConfig/default`（带 `halo.run/do-not-overwrite: "true"` 标签，插件重启/升级不会覆盖你在后台改过的配置）。

## 功能特性

| 能力 | 说明 |
|---|---|
| 数据存储 | 自定义模型 `NavConfig`（`cn.in12/v1alpha1`），单个 `default` 对象；可导出静态 HTML |
| 导航模式切换 | 「常规导航 / 站内导航」分段控件（`role="tablist"`，支持方向键），访客选择记在本机 `localStorage['nav-mode']`；站点没有站内内容或关闭站内导航时自动隐藏切换控件 |
| 站内内容导航 | 自动聚合本站已发布且公开的文章、独立页面、分类与标签为导航分组；四个默认分组胶囊即显示开关（默认全开，关闭态虚线边框 + 降透明度）；点「编辑」后可拖拽排序、改分组标题（前台同步）、改二级地址、改每类条数，可添加自定义分组（最多 12 个）与手动条目；「更多设置」内可逐条隐藏、置顶（强制置顶 / 强制不置顶 / 跟随默认）、改名、改链接、恢复默认并刷新条目；编辑态可按点击顺序「保存排序」（分组 `groupOrder`、条目 `siteContent.itemOrders`），批量栏提供全选 / 保存排序 / 复制 / 移动 / 禁用 / 启用 / 删除（自动聚合条目不可删除，只能禁用） |
| 登录与权限 | 复用 Halo 账号与角色模板 `plugin-nav-role-manage`，不引入独立口令与会话；菜单与路由受 `plugin:plugin-nav:manage` 权限控制 |
| 前台渲染 | 由 Halo 实时渲染 `/nav`，保存即生效；响应带 ETag，`If-None-Match` 命中返回 304；可「导出 HTML」下载当前页面 |
| 后台入口 | Console 原生插件页面（`VPageHeader` + outline `VTabs` + `VCard` + `VEntity` + `VModal` 等），颜色圆角跟随 Halo 主题变量 |
| 站点管理 | 分类胶囊 + 单分类聚焦列表，行内改名称/链接；编辑态按点击顺序排序、复制、移动、禁用、启用、删除；按住拖拽可换分类；「更多设置」配置图标地址 / 上传图片 / 首字 / 底色 / 徽标底色与首字颜色 |
| 页面设计 | 「页面设计」标签页保存多套设计（启用 / 复制 / 删除后立即保存，无底部保存栏）；6 套预制模板 + 空白设计；工作室分 AI / 布局 / 效果 / 样式 / 配置，右侧三端实时预览与弹窗放大预览；支持 `Ctrl+S`、离开确认、409 冲突重新加载 |
| 主题与访客调色板 | 外观参数（18 个样式字段）随当前启用设计保存在 `settings.theme`，服务端输出为 CSS 变量及 `<style id="nav-custom-css">`、`<script id="nav-custom-js">`；访客调色板只列出站点默认与已保存设计，选择只存本机 `localStorage['nav-design']` |
| 图标 | 站点首字徽标或自定义地址 / 本地图片；两个独立开关「获取站点图标」「获取搜索引擎图标」（默认关闭）分别控制站点与搜索引擎是否向 `favicon.im` 请求图标；图标加载成功铺满徽章并继承圆角，失败自动回退首字 |

### 与同类导航插件的差异

同类导航插件多是「外部网址收藏夹 + 站点外围能力（时钟、小组件、书签同步等）」。本插件保留基础能力的同时，增加了与 Halo 内容生态联动的**站内内容导航**：

- **内容自动进导航**：直接读取本站已发布且公开的内容生成分组——最新文章（置顶优先、按发布时间倒序，链接取 `Post.status.permalink`，兜底 `/archives/<name>`）、独立页面（`SinglePage.status.permalink`，兜底 `/pages/<name>`）、内容分类（`priority` 升序、跳过「不在列表显示」，兜底 `/categories/<name>`）、内容标签（按文章数降序，兜底 `/tags/<name>`）。
- **与站点同步**：新发文章、改分类、加标签后刷新 `/nav` 即生效；删除或设为私有的内容自动消失，无需二次维护链接清单。
- **两种模式分开呈现**：外部站点与站内内容分在「常规导航 / 站内导航」两个面板，搜索过滤与空状态按当前模式生效，避免站内内容多时把外部站点挤出首屏。
- **复用同一套前台体验**：站内分组与外部站点共用卡片、网格、搜索（名称 / 拼音 / 首字母）、深浅色与配色，不额外引入脚本或第三方请求。
- **细粒度配置**：站内导航可整体或逐类开关，每类可改分组标题（≤20 字）、二级地址与条数（1~50，默认 12/12/12/20），校验失败明确提示并拒绝保存。

### 实现取舍

- **数据模型**：配置保存在 `cn.in12/v1alpha1 NavConfig`（单个 `default` 对象），可在 Console 查看/编辑，不依赖外部存储或主题模板；`cn.in12` 为开发者自有命名空间，不使用 `run.halo.*` 或 `*.halo.run`。
- **前后台一体**：前台 `/nav` 由 Halo 实时渲染；后台是 Console 内原生 Vue 插件页面（`ui/` 模块，由 `@halo-dev/ui-plugin-bundler-kit` 打包），复用 Halo 账号权限、组件库与主题变量。
- **AI 为可选依赖**：`pluginDependencies: "ai-foundation?": ">=1.4.0 & <2.0.0"`；`run.halo.aifoundation:api:1.4.0` 为 `compileOnly`，所有 AI Foundation 类引用集中在 `NavAiBridge` 一个类，其余代码只依赖本插件自己的 `NavAiGateway` 接口——未安装或停用 AI Foundation 时插件照常启动，AI 调用返回明确降级状态。
- **AI 只产草稿**：AI 响应先经服务端白名单清洗与第二道过滤（`NavAiMapper` / `NavAiThemeMapper`：非法 URL 丢弃、去重、截断、告警），页面设计结果只改本地草稿、站点设计结果需管理员勾选「应用到站点」，最终仍走 `PUT /state` 的 `rev` 乐观锁与 `NavValidator` 全量校验。
- **主题只暴露白名单参数**：服务端 `NavRender.themeCSS(settings)` 把配色/圆角/卡片/密度/列数/最大宽度/背景/字体/动效/开关输出为 `:root` 与 `[data-theme="dark"]` 变量，非法值回落默认而不报错；工作室不提供代码编辑，`customCss` / `customJs` 仅作兼容字段保留（来自预制模板或历史设计），正式前台输出时转义闭合标签并限制长度，后台预览不执行自定义 JS；AI 只接受 18 个白名单样式字段，不产生 CSS/HTML/脚本/`url()`。
- **管理员样式与访客选择分层**：站点启用的样式随 `NavConfig` 持久化；访客调色板只能选择后台已保存的设计，选择存 `localStorage['nav-design']`，不上传、不改动后台配置。
- **轻量**：除可选的中文拼音搜索库 pinyin4j 与仅编译期的 AI Foundation API 外无额外服务端依赖，不需要外部数据库、Redis 或第三方统计。

## 接口

### Console API（需要 Halo 登录 + 权限）

Group：`console.api.cn.in12/v1alpha1`，前缀 `/apis/console.api.cn.in12/v1alpha1`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/state` | 读取配置 |
| PUT | `/state` | 保存配置（`rev` 乐观锁，过期返回 409 + `{error, state}`；校验失败返回 400 + `{error}`） |
| GET | `/html` | 按当前已保存数据渲染并下载 `index.html`（`Content-Disposition: attachment`） |
| GET | `/site-groups` | 读取各站内分组当前聚合出的全部条目（含隐藏与手动条目），供后台编辑 |
| GET | `/ai` | AI 可用性（`{available, foundationEnabled, modelReady, canChooseModel, reason}`） |
| GET | `/ai-models` | 可用语言模型列表（`{models:[{name,label,provider,isDefault}], default}`, 不可用时为空列表） |
| POST | `/ai` | 按提示词生成「分类 + 站点」草稿（一次性返回，不落库） |
| POST | `/ai-theme` | 按提示词生成/调整导航主题样式（返回合并后的主题与改动清单，不落库） |

`POST /ai` 请求体：`{prompt, mode?: "append"|"merge"|"replace", groupCount?: 1..12, itemsPerGroup?: 1..60, modelName?}`。成功返回 `{groups:[{name, items:[{name,url}]}], stats:{groups,items,dropped,duplicates}, warnings, dropped, finishReason, usage:{inputTokens,outputTokens}}`。失败返回 `{error, code}`：`400 ai-prompt-invalid` / `ai-prompt-too-long` / `ai-bad-request` / `ai-model-not-configured` / `ai-model-unavailable` / `ai-unsupported`，`503 foundation-unavailable`，`422 ai-output-truncated` / `ai-invalid-output`，`499 ai-cancelled`，`504 ai-timeout`，`502 ai-provider-error` / `ai-failed`。

`POST /ai-theme` 请求体：`{prompt, current?: NavTheme, history?: [{role, content}], modelName?}`（`prompt` 2~2000 码点；`history` 服务端只保留最近 8 条、单条 ≤600 码点）。成功返回 `{theme, changes:[{field,label,from,to}], warnings, usage, finishReason, summary}`：`theme` 为清洗合并后的完整主题（未提及字段保持 `current`，`preset` 置为 `custom`），`changes` 为中文改动清单。失败码同上（另有 `422 ai-no-change`）。AI 输出经白名单字段清洗：颜色必须 `^#[0-9a-fA-F]{6}$` 并转小写，枚举/数值/布尔越界或类型错误忽略并 warning；`customCss/customJs`、`preset`、`allowVisitorOverride` 不接受；提示词中当前主题 JSON 已剔除 `customCss/customJs` 正文。风格丰富度 / 对比度不足时自动修正一次（总调用 ≤2 次）。

**超时、重试与降级**：服务端单次生成超时 `GET /ai` 120 秒、`/ai-theme` 60 秒，重试上限 1 次；模型调用由 AI Foundation 的客户端设置总超时，客户端取消（`499`）会中止上游请求；前端请求超时 180 秒并支持取消。未安装/停用 AI Foundation、未配置默认模型、模型不支持结构化输出等场景均返回明确状态码与中文说明，不影响其它功能。

**权限**：超级管理员默认可访问；其他用户需管理员在「用户 → 角色」中分配角色模板 **管理网址导航**（`plugin-nav-role-manage`，由 `extensions/role-template.yaml` 提供），按最小权限授权：

- `html`：`verbs: ["list"]`
- `state`：`verbs: ["list", "update"]`
- `ai`：`verbs: ["list", "create"]`
- `ai-theme`：`verbs: ["create"]`
- `ai-models`：`verbs: ["list"]`
- `site-groups`：`verbs: ["list"]`
- 不授予 `patch` / `delete` / `*`；`apiGroups` 仅限 `console.api.cn.in12`。

> Halo 的 `RequestInfoFactory` 把「没有资源名的 GET」解析为 `list` 动词，本插件接口路径均无 `{name}` 段，因此读取类接口授予 `list`。

已用非超级管理员账号实测（见 `docs/MANUAL-TEST.md`）：仅分配 `plugin-nav-role-manage` 的用户可看到「工具 → 网址导航」并正常读写配置；无角色用户调用上述接口均 403，侧边栏也没有入口；匿名访问被重定向到登录页。登录、改密、退出统一使用 Halo 账号。

### 页面路由

| 路径 | 说明 |
|---|---|
| `GET /nav`、`GET /nav/` | 前台导航页（公开，`Cache-Control: no-cache` + 弱 `ETag`，带 `If-None-Match` 命中返回 304；含 `X-Content-Type-Options: nosniff`、`Referrer-Policy: no-referrer`）；服务端渲染失败返回 500 文本提示 |
| `GET /nav/logo.png` | 内置 Logo（128px PNG，`Cache-Control: public, max-age=31536000, immutable`） |
| `/console/nav` | 后台管理页面（Halo Console 内部路由，`ui/` 模块注册；需登录且具备 `plugin:plugin-nav:manage`；`?tab=designs` 打开「页面设计」，旧 `?tab=ai` 自动落到「页面设计」） |
| `/console/nav-design/new` | 新建设计的设计工作室（可带 `?template=<模板id>`，`blank` 为空白设计） |
| `/console/nav-design/edit/:id` | 编辑已保存页面设计的设计工作室 |

## 数据模型

`src/main/java/cn/in12/nav/NavConfig.java` 定义扩展：

```text
apiVersion: cn.in12/v1alpha1
kind: NavConfig
metadata.name: default
spec:
  settings:
    title, footer, logo, showClock, iconMode, faviconEnabled, engineFaviconEnabled, engines[]
    siteContent: { enabled, postsEnabled, postsTitle, postsPath, maxPosts, pagesEnabled, pagesTitle, pagesPath, maxPages,
                   categoriesEnabled, categoriesTitle, categoriesPath, maxCategories, tagsEnabled, tagsTitle, tagsPath, maxTags,
                   customGroups[], overrides[], groupOrder[], itemOrders{} }
    theme: { preset, defaultMode, light:{accent,bgTop,bgBottom}, dark:{accent,bgTop,bgBottom},
             radius, card, density, columns, maxWidth, background, font,
             motion, reduceMotion, showSearch, allowVisitorOverride, effectBg, interactive, speed, fxIntensity, entrance,
             customCss, customJs }
    designs: [{ id, name, description, theme:{...同上...}, updatedAt }]
    activeDesignId
  groups: [{ id, name, disabled, items: [{ id, name, url, icon, iconHost, tint, letterColor, initial, disabled }] }]
  updatedAt, rev
```

- `settings.siteContent`：站内内容导航配置，默认 `enabled: true`、四类均开启，标题默认「最新文章」「独立页面」「内容分类」「内容标签」，条数默认 12/12/12/20（1~50）。
- `settings.theme`：主题外观。`preset`（`^[a-z0-9-]{1,32}$`）、`defaultMode`（`system|light|dark`）、`light`/`dark`（各 `accent`/`bgTop`/`bgBottom`，`#rrggbb`）、`radius`（`none|sm|md|lg`）、`card`（`soft|outline|solid|ghost|glass`）、`density`（`compact|normal|cozy`）、`columns`（`0|4|5|6`，`0`=宽屏 5 列自动）、`maxWidth`（`960|1120|1280|1440`）、`background`（`gradient|plain|grid|dots`）、`font`（`system|serif|round|mono`）、`motion` / `showSearch`（默认 `true`；`showSearch` 仅保留兼容，界面已不提供开关）、`reduceMotion`（默认 `false`，为 `true` 时 `<html>` 输出 `data-reduce-motion="on"` 并停用背景模糊与滤镜）、`effectBg`（`none|mesh|bokeh|vignette|flow|blobs|aurora|particles|laser|gridpulse|scan|meteor`）、`interactive`（`none|lift|spotlight|glow|sheen|borderflow|tilt|neon`）、`speed`（`slow|normal|fast`）、`fxIntensity`（`subtle|normal|bold`）、`entrance`（`none|fade|rise|stagger`）、`customCss`（≤20000 字符）、`customJs`（≤10000 字符）；`allowVisitorOverride` 仅为旧配置兼容保留。旧配置 `theme == null` 与默认外观等价。
- `settings.designs` / `settings.activeDesignId`：页面设计列表（最多 20 个；`id` 为 `^[a-z0-9-]{1,32}$`，`name` 1~40 字、`description` ≤120 字）与「使用中」设计 id；`activeDesignId` 只在指向存在的设计且其主题与 `settings.theme` 一致时保留。
- 站内分组**不写入** `groups`，每次渲染 `/nav` 时由 `NavSiteContentService` 实时聚合（聚合结果缓存 15 秒，保存配置即失效）。
- 预置数据：`src/main/resources/extensions/nav-config.yaml`（8 个常用分类、95 个站点、4 个搜索引擎，`faviconEnabled: false`、`engineFaviconEnabled: false`）。
- 校验规则：`NavValidator`（URL 仅允许 http/https；图片仅允许 http(s) 或 png/jpeg/webp/gif 的 data URI；名称 / 数量 / 图片大小 / 自定义代码长度有上限）。
- 备份与迁移：Console →「插件」→ 本插件详情页查看/编辑 `NavConfig` 对象；或使用「导出 HTML」保留静态页。

### 升级与数据兼容（旧组 → v1.0.0）

旧版（历史 1.3.0 及以前）的自定义模型组为 `eunsio.github.io/v1alpha1`，v1.0.0 起改为 `cn.in12/v1alpha1`（Java 包名 `io.github.eunsio.nav` → `cn.in12.nav`，Console API 组 `console.api.eunsio.github.io` → `console.api.cn.in12`）。Halo 的自定义模型按 GVK 存储，**旧对象不会自动迁移**：升级到 v1.0.0 后，旧 `eunsio.github.io/v1alpha1 NavConfig/default` 不再被读取，插件会在首次访问 `/nav` 或后台时新建预置的 `cn.in12/v1alpha1 NavConfig/default`。处理方式：

- 旧站点如需保留原配置，请在升级前于 Console「插件 → 网址导航 → 自定义模型」复制旧 `NavConfig/default` 的 `spec`，升级后在新的 `NavConfig/default` 中保存（或在「配置」页重新录入）；也可在 Console 查看旧对象后手动迁移。
- 确认不再需要后，可在 Console 的旧 `NavConfig` 对象上删除 `default`（避免残留孤儿对象）；旧角色模板绑定同样需要重新分配 `plugin-nav-role-manage` 权限给非管理员账号。
- 站点内容（文章、页面、分类、标签）不受影响；本插件不删除、不修改任何旧对象。

## 目录结构

```text
plugin-nav/
├── LICENSE（GPL-3.0）
├── build.gradle / settings.gradle / gradle.properties / gradlew / gradlew.bat / gradle/wrapper
├── src/main/java/cn/in12/nav/
│   ├── NavPlugin.java            # 插件入口：注册/注销 NavConfig Scheme
│   ├── NavConfig.java            # 自定义模型（spec / settings / siteContent / theme / designs / groups / engines）
│   ├── NavConfigService.java     # ReactiveExtensionClient 读写 + rev 乐观锁 + 保存回调
│   ├── NavSiteContentService.java # 站内内容导航：聚合已发布公开的 Post/SinglePage/Category/Tag（15s 缓存 + 失效）
│   ├── NavValidator.java         # 校验与规范化、默认配置、normalizeTheme / normalizeDesigns
│   ├── NavRender.java            # 前台 / 后台 HTML 渲染、主题 CSS 与属性、徽标、拼音搜索键
│   ├── NavPageRouter.java        # /nav、/nav/logo.png 路由、ETag 与 304、安全响应头
│   ├── NavConsoleEndpoint.java   # Console API（CustomEndpoint，console.api.cn.in12）
│   ├── NavAiEndpoint.java        # AI API（GET/POST /ai、POST /ai-theme、GET /ai-models）
│   ├── NavAiService.java         # 状态检测 + 提示词校验 + 网关调用 + 结果映射编排
│   ├── NavAiBridge.java          # 唯一引用 AI Foundation 类的类（反射隔离，可选依赖）
│   ├── NavAiGateways.java / NavAiGateway.java   # 网关提供者与隔离接口
│   ├── NavAiPrompts.java / NavAiMapper.java     # 站点设计提示词、schema、防注入；输出过滤
│   ├── NavAiThemePrompts.java / NavAiThemeMapper.java # 主题提示词、白名单合并、改动清单、对比度修正
│   ├── NavAiModelOption.java     # 可用模型选项
│   ├── NavAiRequest.java / NavAiStatus.java / NavAiResult.java / NavAiRawResult.java / NavAiException.java
│   ├── NavAiThemeRequest.java / NavAiThemeResult.java
│   ├── NavValidationException.java / NavConflictException.java
├── src/main/resources/
│   ├── plugin.yaml
│   ├── logo.png                  # 插件 Logo（512px）
│   ├── logo-128.png              # 前台页面图标与默认 Logo（128px）
│   ├── extensions/nav-config.yaml     # 预置分类与站点
│   ├── extensions/role-template.yaml  # 角色模板 plugin-nav-role-manage
│   ├── META-INF/THIRD-PARTY-NOTICES.txt # 第三方组件（pinyin4j）许可声明
│   └── web/nav.html                   # 前台导航页模板
├── src/test/java/cn/in12/nav/    # 16 个测试类 / 156 项（NavRender / NavPageRouter / NavSiteContent /
│                                 #   NavConsoleEndpoint / RoleTemplate / NavDesign / NavTheme / NavPlugin / NavAi*）
└── ui/                           # Console 原生插件页面（Vue 3 + @halo-dev/components）
    ├── src/index.ts              # definePlugin：注册 /nav 菜单与导航页面、设计工作室路由
    ├── src/views/NavAdminView.vue     # 管理页骨架：站点 / 配置 / 页面设计 + 保存条 + 离开保护
    ├── src/views/DesignStudioView.vue # 设计工作室：AI / 布局 / 效果 / 样式 / 配置 + 三端预览
    ├── src/views/NavMenuIcon.vue      # 侧边栏菜单图标
    ├── src/components/           # SitesTab / SettingsTab / DesignsTab、SiteAiPanel / ThemeAiPanel、
    │                             #   Theme*Controls（配色 / 布局 / 效果 / 外观 / 配置 / 开关）、
    │                             #   AiModelSelect / DesignThumb / NavPickGroupModal / NavTriCheckbox / NavBadge / NavIcon / EngineIcon
    ├── src/stores/               # ai.ts / themeAi.ts / aiModel.ts
    ├── src/styles/console.css
    ├── src/api/nav.ts            # Console API 封装（state / html / site-groups / ai / ai-theme / ai-models）
    ├── src/utils/                # nav.ts / siteNav.ts / theme.ts / themeAi.ts / designs.ts / aiModel.ts / file.ts（图片压缩）
    ├── src/types/
    └── tests/                    # Node 内置测试（7 个文件 / 68 项：nav-utils / site-nav / theme / theme-ai / designs / ai-model / file）
```

## 隐私说明

- **数据类型与用途**：插件只在 Halo 站点自身的 `NavConfig` 对象中保存导航配置（站点、分类、搜索引擎、站内导航设置、页面设计与主题样式、后台设置），用于展示 `/nav` 导航页与后台管理；不采集访客个人数据，无自建统计、埋点、广告或追踪。
- **保存位置与期限**：数据保存在站点自己的数据库（Halo 自定义模型 `cn.in12/v1alpha1 NavConfig/default`），保存期限为直到管理员删除该对象或卸载并清理数据；插件不向开发者或任何第三方回传配置。
- **是否传第三方**：
  - 默认不发起任何第三方请求。`favicon.im`：仅当管理员开启「获取站点图标」或「获取搜索引擎图标」（默认关闭、两个开关独立）后，由访客浏览器直接请求 `https://favicon.im/<域名>?size=64`，此时访客 IP、User-Agent 与所访问域名会发送给该服务；加载失败图标自动移除 / 回退首字。站点图标推荐在「更多设置」填写 https 地址或上传本地图片（转为 data URI 存于站点）。
  - AI（可选，默认不可用）：仅当管理员安装并启用 AI Foundation 且配置了默认语言模型后，由 Halo 服务端通过 AI Foundation 把提示词（站点设计还包含现有分类名称；样式设计还包含 18 个样式字段的当前主题与最近对话历史，已剔除 `customCss/customJs` 正文）与所选模型名发送给管理员自己在 AI Foundation 中配置的模型供应商；结果只返回给当前管理员，插件不存储提示词与输出，日志只记录数量/时长/结束原因/token 用量/错误类型，不记录提示词与输出原文。
- **遥测 / 统计 / 崩溃上报 / 广告 / 推荐 / AI 分析 / 跨站追踪**：均不存在。访客的调色板选择（`nav-design`）、深浅偏好（`nav-theme`）、导航模式（`nav-mode`）只写入浏览器 `localStorage`，不上传服务器；后台预览与界面资源全部同源，不加载外部字体或 CDN。
- **用户关闭 / 删除 / 导出 / 解绑 / 撤销方式**：访客可在浏览器清除站点数据（`localStorage`）重置本机偏好；管理员可在后台「配置」中清除 Logo / 图标与关闭图标开关，或在 Console 删除 `NavConfig/default`、停用或卸载插件；配置可通过「导出 HTML」导出静态页，或直接在 Console 查看/复制 `NavConfig` 的 `spec`。

## 第三方依赖与许可

| 组件 | 版本 | 许可 | 用途 |
|---|---|---|---|
| `com.belerweb:pinyin4j` | 2.5.1 | BSD 2-Clause | 中文站点名转全拼、分词拼音与首字母搜索键（已随 JAR 打包，仅离线转换，不联网）；许可证信息取自其 Maven POM（`http://opensource.org/licenses/bsd-license.html`，作者 Tangjun He / belerweb，`https://github.com/belerweb/pinyin4j`），上游 JAR 内无独立 LICENSE 文件 |
| Halo API (`run.halo.app:api`) | 2.28.0 | GPL-3.0 | 编译期依赖，由 Halo 运行时提供 |
| AI Foundation API (`run.halo.aifoundation:api`) | 1.4.0 | GPL-3.0 | **可选**依赖，`compileOnly`（不打进 JAR），运行时由官方插件 AI Foundation 提供；未安装时插件照常工作，仅设计工作室 AI 分区不可用 |

本插件以 GPL-3.0 发布，许可证全文见仓库根目录 [`LICENSE`](LICENSE)。JAR 内的第三方组件（pinyin4j）以 BSD 2-Clause 许可随本插件分发，其版权与许可声明以其上游项目为准。插件 JAR 的 `META-INF/THIRD-PARTY-NOTICES.txt` 内附 pinyin4j 的版权与 BSD 2-Clause 许可文本。

## 人工测试与审查记录

审核整改期间对权限分配（超级管理员 / 仅角色模板用户 / 无角色用户 / 匿名）、站内内容聚合、配置校验、生命周期、性能与安全自查的实测记录见 [`docs/MANUAL-TEST.md`](docs/MANUAL-TEST.md)（含自动化测试统计、真实 Halo 2.27.4 与 2.28.0 上的浏览器端到端验证，以及 AI 辅助生成范围与人工审查说明）。

## 卸载与数据清理

- **禁用插件**（Console → 插件 → 停用）：`/nav`、Console 页面与 Console API 停止服务，后台任务全部终止，`NavConfig/default` 保留不动；重新启用后数据仍在。
- **卸载插件**（Console → 插件 → 卸载）：Halo 只移除插件 JAR，**不会自动删除自定义模型 `NavConfig/default`**，重新安装后可继续使用原数据。
- 如彻底不想保留数据：卸载前后均可手动删除 Console → 插件 → 本插件 →「自定义模型 / NavConfig」中的 `default` 对象（API：`DELETE /apis/cn.in12/v1alpha1/navconfigs/default`）；删除后再次启用会按预置 `extensions/nav-config.yaml` 重新创建。
- 旧版本（≤ v1.3.0）遗留的 `eunsio.github.io/v1alpha1 NavConfig/default` 不会被自动读取或删除，处理方式见上文「升级与数据兼容」。

## 支持与反馈

- 问题反馈：<https://github.com/in12s/plugin-nav/issues>
- 源码仓库：<https://github.com/in12s/plugin-nav>
- 反馈时请附上 Halo 版本、插件版本与相关日志（Console → 系统 → 日志）。

## 已知说明

- 目标 Halo：`>=2.27.0`（Java 21）；本地在 Halo 2.27.4 与 2.28.0 + H2 上均实测通过。
- 预置的 8 个分类、95 个站点只是示例数据，首次初始化后可在后台删除或替换。
- 设计工作室 AI 分区、AI 生成样式均为**可选功能**：需安装官方插件 AI Foundation（`>=1.4.0 & <2.0.0`）并配置支持结构化输出的语言模型作为默认语言模型；未安装或未配置时 AI 分区给出明确引导，其余功能完全不受影响。AI 生成的内容（分类、站点、主题样式）未经人工逐项校验，不代表开发者推荐；主题改动只作用于当前草稿、不点保存不生效，可随时撤销，应用到站点前请管理员自行确认。
- 6 套预制模板自带原始 CSS / JavaScript 以呈现各自外观（历史设计已保存的自定义代码照旧输出），仅在正式导航页生效，后台预览只应用 CSS、不执行自定义 JavaScript。
- 更完整的验证范围与环境说明见 `docs/MANUAL-TEST.md`。
