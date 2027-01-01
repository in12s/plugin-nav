# 人工测试与审查记录（plugin-nav v1.0.0）

> 本文件记录在真实 Halo 2.28.0 上的功能、权限、安全与性能实测结论，供应用市场审核复核。历史轮次的逐条记录不再保留，需要时见仓库 git 提交历史。
>
> 测试环境：Halo 2.28.0（H2，Windows 本地，deployment 模式），Halo 测试服务 `http://localhost:18090`。
> 当前制品：`build/libs/plugin-nav-1.0.0.jar`（**752665 字节**，sha256 `546daef7dea4c19ed20d80a4e021c7278cdf87dede69779e73f50122262a11bb`，已同步 `deploy/store-assets/plugin-nav-1.0.0.jar`；2026-12-31 第四十九轮安全整改：彻底移除自定义 CSS / JavaScript 通道、6 套模板改为服务端白名单内置皮肤标识，见 §7.7；第五十轮：站内导航链接基址「博客站点地址」、AI 站点设计应用后自动保存并刷新预览、站点页分类编辑栏移到分类条下方，见 §7.8；r51 微调：博客站点地址输入框撑满整行与卡片边缘对齐并移除下方静态说明，见 §7.8 补充）。
> 测试账号：`admin`（超级管理员）、`navtester`（普通用户，仅分配角色模板 `plugin-nav-role-manage`）、`navnobody`（普通用户，仅默认 `guest`，未分配本插件角色）。

## 1. 自动化单元测试

命令：`./gradlew test --offline`（JDK 21，Gradle 9.4）。**16 个测试类 / 163 项，0 失败 0 错误**（`gradle build` 含前端 `:ui:check`）。

| 测试类 | 用例数 | 失败 | 覆盖内容 |
|---|---|---|---|
| `NavPluginTest` | 2 | 0 | 注册/注销 `NavConfig` Scheme；命名空间归属断言（模型组 `cn.in12` 不以 `run.halo` 开头、不以 `.halo.run` 结尾，Console API 组 `console.api.cn.in12`，主类包名 `cn.in12.nav` 非 `run.halo.*`） |
| `NavRenderTest` | 20 | 0 | 前台渲染、占位符、页脚链接、拼音搜索键、徽标、favicon 开关、禁用分组/条目跳过、校验器归一与拒绝；站内内容分组渲染/转义/空分组跳过/默认值与 1~50 校验/标题 24 字截断；常规与站内面板分开输出、无站内内容时隐藏切换控件；**公开页面无任何 `nav-custom-css` / `nav-custom-js` / `customCss` / `customJs` / `__NAV_CUSTOM` 自定义代码通道，仅输出白名单 `data-skin` 标识并使用模板内置静态样式**；皮肤白名单归一（非法值回落 `none`、大小写空白归一、旧设计 `preset` 迁移同名皮肤、显式 `skin` 优先、皮肤不同则「使用中」关联清除）；宽容反序列化丢弃旧客户端提交的 `customCss`/`customJs`（不落库、不进页面）；设计数据 JSON 转义 `\u003c`；**默认 Logo 不写死根路径、由页内脚本按当前访问路径推导同目录 `logo.png`**（`logoAttr` / `faviconHref`、`navDefaultLogo`）、自定义 Logo 原样输出到 `src` 与 favicon |
| `NavPageRouterTest` | 5 | 0 | `/nav` 弱 `ETag` 对同内容稳定、内容变更即变；`If-None-Match` 弱/强比较；`If-None-Match` 命中返回 304（零字节）；内置 Logo 静态路由 `Cache-Control: public, max-age=31536000, immutable`；**站内导航默认按请求 Host 主域名拼接（`nav.liix.cn` → `https://liix.cn/archives/...`，跨站卡片带 `target="_blank" rel="noopener noreferrer"`），配置 `siteBaseUrl` 后改用博客基址** |
| `NavSiteContentTest` | 24 | 0 | 站内内容归一（默认值、路径归一、非法值拒绝、自定义分组、手动条目与覆盖、条目顺序与隐藏清理、标题/条数上限）；聚合顺序与覆盖、跳过禁用/空分组、自定义分组按路径聚合、跳过隐藏手动条目、客户端失败降级空列表；`inspect` 返回全量条目（含隐藏、不限条数）；**15 秒 TTL 缓存命中且保存后失效**、TTL 过期、`onSaved` 触发失效；`pathOf` 路径提取；页面输出分组 key 为 `data-rkey`；**`siteBaseUrl` 归一（http/https 域名、可省略协议补 https、去路径与默认端口、主机小写、拒绝 `ftp://`/`javascript:`/用户名密码/空格/引号/超长/非法端口）**；**默认主域名推导（`nav.liix.cn` → `liix.cn`、`nav.liix.com.cn` → `liix.com.cn`、`blog.example.co.jp` → `example.co.jp`、`127.0.0.1:8090`/`localhost`/`[::1]:8090` 原样、非法 Host 返回空）**；**加载时按基址拼接、绝对地址与覆盖链接保持原样、`overrides`/`itemOrders` 仍以原始相对路径为键、`inspect` 不拼基址**；`joinBase` 边界（空基址/绝对地址/尾斜杠）；**绝对站内链接输出 `target="_blank" rel="noopener noreferrer"`，相对链接不输出** |
| `RoleTemplateTest` | 2 | 0 | 解析 `extensions/role-template.yaml`：只读资源 `html` 必须且仅授予 `list`；`state` 授予 `list`+`update`；`ai` 授予 `list`+`create`；`ai-theme` 必须且仅授予 `create`；`ai-models`、`site-groups` 授予 `list`；**资源集合必须与 Console 接口一一对应（`html/state/ai/ai-theme/ai-models/site-groups`，不残留已删除的 `session`/`export`）**；所有 `apiGroups` 以 `console.api.` 开头且非 Halo 保留命名空间；只读资源不得被授予写动词 |
| `NavDesignTest` | 5 | 0 | 页面设计归一：旧配置无 `designs` 时补空列表并清空 `activeDesignId`；非法/重复设计 id 重新生成、名称与说明修剪、`updatedAt` 超长清空、主题合法值小写与非法值回落；`activeDesignId` 仅在指向存在且主题与 `settings.theme` 一致时保留；超过 20 个、缺名称、名称 >40、说明 >120 抛 `NavValidationException` |
| `NavThemeTest` | 11 | 0 | 默认主题输出；CSS 变量随配色/圆角/卡片/密度/列数/最大宽度/背景/字体枚举变化；非法颜色/枚举/数值回落默认且输出不含 `javascript`、`url(`；`data-*` 仅在非默认时输出；保存补全 `theme`、读取端兼容 `null`；默认预设常量与词表一致；新效果枚举（laser/gridpulse/scan/meteor/vignette、sheen/borderflow/tilt/neon）与 `fxIntensity`/`entrance`/`glass` 归一与属性输出；`themeAttrs` 只输出白名单 `data-skin` 常量（默认 `none` 不输出、注入型值归一为 `none` 且不产生属性）；减弱动态效果默认关闭 |
| `NavAiPromptsTest` | 6 | 0 | 系统提示词只允许输出导航数据并含提示词注入防护；用户提示词包含数量、应用方式提示与现有分类名（`replace` 时不带）；不泄露站内站点清单；结构化输出 schema 描述必需字段与软上限；`maxOutputTokens` 有界 |
| `NavAiMapperTest` | 12 | 0 | AI 输出映射为草稿：合法分组/站点、非法 URL 丢弃、无协议 URL 修复与名称截断、同名分类合并去重、30 分类/60 站点上限截断、空分组丢弃并告警、兼容根数组、保留 AI Foundation 告警并追加长度告警、空输出抛错、映射结果再过 `NavValidator.normalize`、去重键归一化 |
| `NavAiBridgeTest` | 12 | 0 | 反射桥接：可用性与模型就绪状态、结构化输出与 token 用量/告警/结束原因、`output` 缺失时回退解析 `outputText`、异常→中文提示与状态码映射、`finishReason=LENGTH` 截断提示、AI Foundation 类缺失时生成阶段降级为不可用、网关提供者在类缺失时返回 null / 存在时反射构建；**请求指定模型名时透传、为空时使用默认模型**；模型列表在无客户端/服务时返回空 |
| `NavAiServiceTest` | 17 | 0 | 状态机（无网关、AI Foundation 未启用、未配置模型、就绪、`LinkageError` 降级）；提示词过短/过长拒绝；未就绪时生成失败；生成时组装提示词/现有分类名并映射结果；数量越界收敛、模式归一与默认值；网关错误透传与未知异常映射 502；读取现有配置失败时仍可生成；`normalizeMode` 回退 `append`；**模型可选标志与模型列表透传/降级、模型名修剪与超长忽略、`POST /ai` 与 `POST /ai-theme` 透传所选模型名** |
| `NavAiThemePromptsTest` | 7 | 0 | 主题系统提示词（10 条规则 + 风格成套/点名效果/微调规则 + `{"summary":"","changes":{}}`）：只输出样式 JSON、可只输出改动字段、颜色 `#rrggbb` 与对比度建议、不输出 CSS/HTML/JS/`url()`、不改导航数据等、忽略提示词注入；用户提示词含字段说明、当前主题 JSON、需求与历史对话（最多 8 条、角色归一、单条截断 600 码点）；修正提示词列出对比度问题与上一次主题；`themeJson` 只输出白名单皮肤（非法/注入型皮肤清空且不出现 `skin` 字段、无 `customCss`/`customJs`）；结构化输出 schema 仅含白名单键、无 `preset`/`allowVisitorOverride`/`skin`、全部可选、枚举与颜色 pattern 正确 |
| `NavAiThemeMapperTest` | 12 | 0 | AI 返回主题片段白名单合并（18 字段、`{summary, changes}`）：局部合并保留未给字段；`preset`/`allowVisitorOverride`/未知键被忽略并告警；非法颜色/枚举/越界数值/错误类型忽略保持原值；`#ABCDEF` 归一为小写；改动清单按固定字段顺序 diff（中文 label/展示值）；无改动抛 422 `ai-no-change`、非对象输出抛 422 `ai-invalid-output`；兼容 `{"theme":{…}}`；修正轮次相对最初基准生成改动清单；WCAG 对比度问题与警告；`copy(null)` 安全 |
| `NavAiThemeServiceTest` | 11 | 0 | `generateTheme`：提示词 2~2000 码点校验、无网关或 AI Foundation 未启用降级、以当前主题为基准合并并带对话历史、对比度不足自动修正一次、修正失败保留首次并警告、修正后仍低给「略低」警告、`ai-no-change` 与网关错误透传、空请求 400 与 `current=null` 默认主题基准；风格丰富度不足自动修正一次并合并、风格修正失败保留首次并警告、极简类需求不触发风格修正、主题生成温度 0.4 / 修正 0.15 |
| `NavAiEndpointTest` | 14 | 0 | `GET /ai` 返回状态、模型可选标志、异常 500；`GET /ai-models` 返回列表与默认模型、不可用时返回空列表；`POST /ai` 返回草稿、`NavAiException` 透传状态码与 `{error, code}`、取消 499、未知异常 502、非法 JSON 400；`POST /ai-theme` 返回 `{theme, changes, warnings, usage, finishReason, summary}`、422 `ai-no-change` 透传、非法 JSON 400、未知异常 502；端点 group/version 为 `console.api.cn.in12/v1alpha1` |
| `NavConsoleEndpointTest` | 3 | 0 | `GET /site-groups` 返回检视分组、失败映射 500 并带消息；**已删除路由 `/session`、`/export` 不再映射（404）** |
| **合计** | **163** | **0** | |

UI 单元测试：`cd ui && node --test tests/*.test.ts`（Node 22，7 个文件）**69 项全部通过**（`gradle build` 内的 `:ui:check` 全过）：

| 测试文件 | 项数 | 覆盖内容 |
|---|---|---|
| `tests/nav-utils.test.ts` | 20 | 首字/图标域名推导、URL 与图片校验、搜索引擎校验、站内内容默认值与 1~50 校验、`normalizeSpec` 补齐空 id、`parseFooterLinks` 中文标点截断、`parseSiteCount`/`formatTime`、`validateSpec` 分支、`syncSpecInPlace` 保留对象引用；**`siteBaseUrl` 解析/归一/校验、默认主域名推导 `defaultSiteBaseOf`/`mainDomainOf` 与后端一致（含 `.co.jp` 等二级后缀、端口、localhost、非法值）** |
| `tests/site-nav.test.ts` | 15 | 站内内容编辑模型：`normalizeSitePath` / `sitePathError` 路径校验、`normalizeSiteContent` 补齐分组二级地址/自定义分组/顺序/覆盖、`validateSpec` 镜像校验（路径、重复、自定义分组与条目、覆盖）、默认分组字段读写与展示顺序、自定义分组增删改/排序/胶囊、overrides 增改删与空值清理、手动条目增删与校验、后台条目视图索引与展示名、`applySiteGroupSort` 按点击顺序排序、`itemOrders` 清洗、`setSiteItemOrder` / `siteItemOrder` 读写、`sortSiteAutoItemsByClick`、手动条目批量隐藏/复制/移动、`hidden` 字段归一与校验 |
| `tests/ai-model.test.ts` | 5 | AI 模型选择：`normalizeAiModels` 过滤无效项/去重/推断默认模型、`resolveSelectedAiModel` 选择失效回退默认、`readStoredAiModel`/`writeStoredAiModel` 读写 `localStorage`、`aiModelOptionLabel`/`aiModelDisplayName` 展示文案、共享选择 `aiModelSelection` 写入存储与失效模型清存储 |
| `tests/theme.test.ts` | 8 | 12 套模板唯一性与颜色合法性、`defaultTheme` 不共享引用、`themeOfPreset` 去 name/desc、`normalizeTheme` 回落与补默认、`matchingPresetId`（`preset`/`allowVisitorOverride` 不参与匹配）、对比度与软提示、`themeKey`、`normalizeSpec`/`syncSpecInPlace` 同步主题 |
| `tests/theme-ai.test.ts` | 7 | 提示词常量（2~2000 字、历史 8 轮 / 本地 16 条）、`checkThemePrompt`（修剪、按码点计数、过短/过长/纯空白报错、边界 2000/2001）、`changeSummary` 拼接与空清单、`appendThemeAiHistory` 追加一轮并截断到 16 条、`historyForRequest` 只带最近 8 条且不改原数组、`dropLastThemeAiTurn` 移除末尾一轮与边界安全、`clipThemePrompt` 按码点截断 |
| `tests/designs.test.ts` | 11 | 6 套预制模板唯一性/合法性与风格差异（任意两套至少 4 个外观字段不同）、空白设计与模板副本互不影响、`newDesignId` 格式与唯一性、`normalizeDesigns` 容错/去重/截断/最多 20 个、`normalizeActiveDesignId`、`validateDesignMeta`/`copyDesignName`（含超长保留「副本」后缀）、主题 JSON 往返/局部覆盖/12 类非法输入中文提示、`cloneDesign` 深拷贝、`relativeTime`、`normalizeSpec`/`syncSpecInPlace`/`validateSpec` 对 `designs` 与 `activeDesignId` 的支持 |
| `tests/file.test.ts` | 3 | 图片压缩：`fitImageSize` 按最长边等比缩放且不放大、`dataUriBytes` 估算 base64 解码字节数、`fileSizeKb` 四舍五入且至少 1KB |
| **合计** | **69** | |

## 2. 权限分配场景实测

脚本通过 CDP 驱动 Chrome 真实登录（每个账号先清空浏览器 Cookie 与站点存储再登录，并读取 `GET /apis/api.console.halo.run/v1alpha1/users/-` 校验当前会话身份，避免会话串号）。

### 2.1 准备：在 Console 为普通用户分配角色模板

1. `admin` 登录 → 创建普通用户 `navtester`、`navnobody`（`POST /apis/api.console.halo.run/v1alpha1/users`，均 200）。
2. `POST /apis/api.console.halo.run/v1alpha1/users/navtester/permissions` body `{"roles":["plugin-nav-role-manage"]}` → 200。
3. `GET /users/navtester/permissions` 返回角色模板 `plugin-nav-role-manage`，其规则 `apiGroups` 为 `console.api.cn.in12`。

### 2.2 `navtester`（非超级管理员，仅 `plugin-nav-role-manage`）

登录后 `GET /users/-` 返回 `name=navtester`，`role-names=["plugin-nav-role-manage"]`（确认不是超级管理员）。

| 检查项 | 结果 |
|---|---|
| `GET /apis/console.api.cn.in12/v1alpha1/state` | **200**（预置态 `rev=0`，`groups=8`，站内内容配置字段完整回填） |
| `GET .../site-groups` | **200**（返回检视分组，供站内导航编辑） |
| `GET .../html` | **200**，`text/html;charset=UTF-8`，含站内分组 `inner-group` 与 `#webPanel` / `#sitePanel` 两个模式面板 |
| `GET .../ai`、`GET .../ai-models` | **200**（AI Foundation 未启用时返回禁用状态 / 空列表，不抛错） |
| `PUT .../state`（合法配置） | **200** |
| 后台页 `/console/nav` | 页面标题「网址导航」；站点 / 配置 / 页面设计三个标签页；「工具 → 网址导航」菜单可见；**无**加载失败提示 |
| 后台界面改配置并保存 | 底部保存条点「保存」→ 提示「已保存」→ 刷新 `/nav` 输出与保存一致（测后还原预置态） |
| 越权动词 | `DELETE /state`、`POST /state`、`PATCH /state`、`PUT /html`、`DELETE /html`、`PUT /site-groups`、`DELETE /site-groups`、`DELETE /ai-models`、`POST /ai-models`、`PUT /ai`、`DELETE /ai`、`GET /ai-theme`、`PUT /ai-theme`、`DELETE /ai-theme` 全部 **403**（14 项）；`GET /apis/cn.in12/v1alpha1/navconfigs/default` **403**（扩展原生接口未授予该角色，符合最小权限） |
| `PUT /state` 非法配置（`maxTags=99`） | **400** `{"error":"站内内容分组最多显示条数需在 1~50 之间"}` |
| 已删除接口 | `GET /session`、`GET /export` 均为 **404**（`application/problem+json`，路由不再映射） |

### 2.3 `navnobody`（非超级管理员，未分配本插件角色）

登录后 `GET /users/-` 返回 `name=navnobody`，`role-names=["guest"]`。

| 检查项 | 结果 |
|---|---|
| `GET state / site-groups / ai / ai-models` | **全部 403**（body：`Access Denied`） |
| `PUT state` | **403** |
| `/console/nav` | 由 Halo 前端路由守卫与权限拦截，不渲染导航页面；侧边栏无「网址导航」菜单 |

### 2.4 匿名用户

| 检查项 | 结果 |
|---|---|
| `/console/nav` | 重定向到 Console 登录页（未登录不可进入） |
| `GET state / site-groups / ai / ai-models` | **302**（Halo 重定向到登录页；脚本 `redirect: manual` 读为 `opaqueredirect`，跟随跳转得到登录页 HTML） |
| `PUT state` | **403** |
| `/nav` | **200**，标题「网址导航」，常规站点在 `#webPanel`、站内分组在 `#sitePanel` |

### 2.5 角色模板与鉴权结论

`extensions/role-template.yaml` 现为 6 条最小权限规则：

```yaml
rules:
  - apiGroups: ["console.api.cn.in12"]
    resources: ["html"]
    verbs: ["list"]
  - apiGroups: ["console.api.cn.in12"]
    resources: ["state"]
    verbs: ["list", "update"]
  - apiGroups: ["console.api.cn.in12"]
    resources: ["ai"]
    verbs: ["list", "create"]
  - apiGroups: ["console.api.cn.in12"]
    resources: ["ai-theme"]
    verbs: ["create"]
  - apiGroups: ["console.api.cn.in12"]
    resources: ["ai-models"]
    verbs: ["list"]
  - apiGroups: ["console.api.cn.in12"]
    resources: ["site-groups"]
    verbs: ["list"]
```

无资源名的 GET 在 Halo `RequestInfoFactory` 中按 `list` 鉴权，因此只读资源一律授予 `list`；`ai-theme` 仅 `create`。`RoleTemplateTest` 对资源集合与动词做自动化守护；非超级管理员账号的真实浏览器会话已验证，未授权用户与匿名用户被正确拒绝。v1.0.0 已删除旧的 `GET /session` 与 `GET /export` 两个冗余路由，角色模板与测试同步收敛为上述 6 项。

## 3. 核心功能路径实测

v1.0.0 默认预置 **8 个分类 / 95 个站点**（`extensions/nav-config.yaml`，可在此基础上增删改）。

### 3.1 站内内容导航（差异化功能）

测试站点内容：已发布公开文章、独立页面、分类、标签若干。

| 检查项 | 结果 |
|---|---|
| `/nav` 的「站内导航」面板出现 4 个站内分组 | 最新文章 / 独立页面 / 内容分类 / 内容标签（`#sitePanel` 内 `<section class="inner-group">`、卡片 `class="card inner"`）；常规站点在 `#webPanel`，由顶部切换控件控制 |
| 卡片链接 | 站内相对路径，来自 `Post/SinglePage/Category/Tag.status.permalink` 或相对路径兜底 |
| 只聚合「已发布 + 公开」内容 | 私密文章与草稿均不出现（已实测，测试后删除） |
| 新增/删除内容立即生效 | 发布或删除内容后刷新 `/nav` 即可见（15 秒 TTL 内可能短暂沿用旧缓存，最长 15 秒后或保存配置后立即刷新） |
| 后台配置回填 | 开关、四类标题、条数默认值正确回填 |
| 改标题 + 改条数 + 关闭某类并保存 | `/nav` 分组随之变化，未保存前显示「未保存」标记 |
| 关闭站内内容聚合并保存 | 配置行变灰（`.nav-sc-rows.is-off`）；`/nav` 仅剩外部卡片、无站内分组，顶部模式切换控件隐藏（`#modes[hidden]`） |
| 分类增删改、自定义分组、手动条目、条目覆盖（隐藏/置顶/改名/改链接） | 后台编辑作用于 `/nav`，保存后生效 |
| 服务端校验 | 标题 >20 字 400；`maxTags=51` 400（1~50）；`maxPosts=0` 归一为默认 12 |
| 搜索兼容 | 常规模式只过滤 `#webPanel`，站内模式只过滤 `#sitePanel`，无结果时分别提示「没有找到相关站点」/「没有找到相关内容」，清空恢复 |
| 导出兼容 | `GET /html` 下载的静态页含站内分组（`Content-Disposition: attachment; filename="index.html"`） |

### 3.2 配置校验与乐观锁

| 用例 | 结果 |
|---|---|
| 站点链接 `javascript:alert(1)` | 400「站点「百度」的链接不合法（需以 http:// 或 https:// 开头）」 |
| 站点图标 `data:text/html;base64,…` | 400「站点「百度」的图标地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）」 |
| 网站 Logo `javascript:alert(1)` | 400「网站 Logo 地址不合法…」 |
| 页面标题 61 字 / 页脚 501 字 | 400「页面标题过长（最多 60 字）」/「页脚文字过长（最多 500 字）」 |
| 分类名 21 字 / 站点名 41 字 | 400（名称过长） |
| 关闭全部搜索引擎 | 400「至少开启一个搜索引擎」 |
| 空 body / `settings:null` | 400「至少保留一个分类」 |
| 重复分类 id | 自动重新生成 id（200，不冲突） |
| 使用旧 `rev` 保存 | 409 `{"error":"配置已被其他页面更新，请刷新后重试","state":{…}}` |
| 多次非法保存后 | 配置保持原值（`rev` 仅随成功保存递增） |

### 3.3 生命周期（安装 / 启用 / 禁用 / 卸载 / 重装）

| 步骤 | 结果 |
|---|---|
| Console 上传 `plugin-nav-1.0.0.jar` 安装 | 200，插件对象创建，`logo/homepage/repo/issues/license/description` 为新版内容 |
| 启用 | 200；日志 `cn.in12.nav.NavPlugin` 启动，索引前缀 `/registry/cn.in12/navconfigs`；`/nav` 200 |
| 禁用 | `/nav` 返回 404，Console 菜单与 `/console/nav` 入口消失；重新启用后 `/nav` 恢复 200，配置保留 |
| 卸载（删除插件对象） | 插件对象删除，`/nav` 404；客户端重启后插件目录干净，无残留（卸载时若 Windows 本地测试进程仍持有 JAR 句柄，重启客户端后清理） |
| 重新安装 + 启用 | 200；自动按 `extensions/nav-config.yaml` 重建 8 分类 95 站点与默认 `siteContent`；`/nav` 200 |

### 3.4 性能优化实测（P0 / P1）

| 指标 | 优化前 | 优化后 |
|---|---|---|
| 默认 Logo 传输 | 页面内联 141KB 源图的 base64（约 188KB，占页面约 62%） | HTML 不内联 base64；默认 Logo 不写死根路径，由页内脚本按当前访问路径推导同目录 `logo.png`（`/nav` → `/nav/logo.png`、反代 `nav.xxx/` → `/logo.png`，128px PNG 11,498 B，路由 `public, max-age=31536000, immutable`）；自定义 Logo 原样输出到 `src` 与 favicon |
| `/nav` 文档体积（未压缩 → gzip 传输） | 约 303,798 B → 170,328 B | **115,699 B → 26,910 B**（页面内 0 个 base64 内联图片；Logo 修复后 115,984 B → 27,082 B） |
| 命中 `If-None-Match` 重复访问 | 每次完整返回 HTML | 304 零字节，`Cache-Control: no-cache` + 弱 ETag |
| 站内内容聚合（`/nav` 与 `GET /site-groups`） | 每次请求都查询 Halo 扩展存储 | 15 秒 TTL 缓存（`NavSiteContentService.CACHE_TTL_SECONDS = 15`），保存配置后 `onSaved` 立即失效 |
| 图片上传 | 原图直传（可达 300KB） | 前端压缩：页面 Logo ≤256px、站点图标 ≤64px，优先 WebP，失败回退 PNG（`ui/src/utils/file.ts`） |
| 设计工作室冷缓存打开（2Mbps / RTT 120ms 限速，导航页 iframe） | — | iframe 文档传输 **27,210 B**（解码 115,699 B）、TTFB 124 ms、DOMContentLoaded 274 ms、load 452 ms；到预览可交互 **7,088 ms**（整页资源在 2Mbps 下传输） |
| 设计工作室暖缓存再次打开（同上限速） | — | 到预览可交互 **1,731 ms**；本轮总下载 **41,470 B**（86 个请求，静态资源均命中缓存 0 字节，`/nav` 27,197 B、`/state` 3,264 B） |
| 预览刷新一次 | — | 14 ms（iframe 复用已加载文档，仅重渲染） |

## 4. 安全自查

- [x] 不使用 `run.halo.*` Java 包名与 `*.halo.run` 自定义资源组：包名 `cn.in12.nav`，模型组 `cn.in12`，Console API 组 `console.api.cn.in12`（`NavPluginTest` 守护）。
- [x] Console 接口鉴权完全交给 Halo RBAC，端点自身不做登录态判断、不绕过权限；未登录 GET 由 Halo 302 到登录页，PUT 返回 403。
- [x] 角色模板最小权限：无 `*`、无 `patch/delete`，只读仅 `list`，`ai-theme` 仅 `create`，`apiGroups` 限定 `console.api.cn.in12`（`RoleTemplateTest` 守护资源集合与动词）。
- [x] 后台为 Console 原生路由，菜单与路由受 `plugin:plugin-nav:manage` 约束；接口层对未授权用户返回 403，不依赖前端隐藏。
- [x] 输出转义：`NavRender` 对标题、名称、URL、搜索键均 `esc`/`escAttr`；单测覆盖 `<script>` 注入转义。
- [x] URL/图片校验：仅允许 `http(s)://` 与 `png/jpeg/webp/gif` 的 `data:image/`；拒绝 `javascript:`、SVG、`data:text/html`；图片上限 300KB。
- [x] 站内内容链接全部来自 Halo 自身 `status.permalink` 或站内相对路径兜底，不拼接用户输入 URL。
- [x] 站内聚合只读已发布且公开的内容，不泄露私密文章、草稿、回收站内容（已实测）。
- [x] 响应安全头：`/nav` 带 `X-Content-Type-Options: nosniff`、`Referrer-Policy: no-referrer`、`Cache-Control: no-cache`；`/html` 下载带 `Cache-Control: no-store`。
- [x] 无自建统计/埋点；第三方请求 favicon.im 默认关闭（两开关独立）并在 README 与后台提示披露；AI 调用经 AI Foundation，不把模型输出原文写入日志或存储。
- [x] 已删除无用的 `GET /session`（此前返回登录态 HTML）与 `GET /export` 路由及其角色资源，接口面收敛为 `state / html / site-groups / ai / ai-models / ai-theme`（`NavConsoleEndpointTest.removedRoutesAreNotMapped` 断言 404）。
- [x] jar 内 `META-INF/THIRD-PARTY-NOTICES.txt` 声明 pinyin4j（BSD 2-Clause）与 compileOnly 宿主依赖许可。
- [x] 卸载/重装后无残留 JAR。
- [x] **无可执行内容写入通道（第四十九轮整改）**：`NavConfig.Theme` 已彻底移除 `customCss` / `customJs` 字段；`PUT /state` 的请求体只保留颜色（`#rrggbb`）、枚举、数值与内置皮肤标识 `skin`（白名单 `none|liquid-glass|forest-ink|aurora-night|dawn-blush|minimal-mono|star-tech`），旧客户端多提交的自定义代码字段在反序列化时丢弃、不落库、不进入页面；`/nav` 不再输出任何由配置拼接的 `<style>` / `<script>` 块（模板中无 `nav-custom-css` / `nav-custom-js` / `__NAV_CUSTOM_STYLE__` / `__NAV_CUSTOM_SCRIPT__`），6 套模板专属效果全部改由 `nav.html` 内置静态 CSS（`html[data-skin="..."]`）与固定脚本按 `data-skin` 声明式呈现。即便历史数据库对象中仍存有旧 `customCss`/`customJs` 脏字段，`/nav` 也不输出（已实测，见 §7.7）。因此 `plugin-nav-role-manage` 委派角色无法通过任何接口写入脚本或样式，公开页面也不存在持久化 XSS 落点。

## 5. AI 辅助生成范围与人工审查

| 范围 | 说明 |
|---|---|
| AI 参与内容 | 初始代码骨架、预置站点清单、部分测试用例与文档初稿由 AI 辅助生成。 |
| 人工审查动作 | 逐条对照审核指南自查；对本报告第 2~4 节所有场景在真实 Halo 2.28.0 上实际操作并记录；对 AI 生成的校验、渲染、权限规则逐项核对 Halo 源码后修正；删除未使用的代码、旧路由与旧命名空间残留；所有对外文案、注释中不再出现第三方产品名称。 |
| 已做修正 | ① 包名/命名空间统一为 `cn.in12.nav` / `cn.in12`；② 角色模板动词 `get` → `list`，v1.0.0 再收敛为 6 条资源；③ 新增站内内容导航作为实质差异化功能；④ 修正预置数据与 README 描述不一致处；⑤ AI 生成站点/主题只输出白名单字段 JSON，服务端二次白名单清洗，不接受任意 CSS/HTML/脚本/`url()`，对比度不足自动修正一次且失败降级保留首轮，模型输出不落库、不写日志原文；⑥ 删除 `/session`、`/export` 冗余接口；⑦ 插件 `description` 精简。 |
| 责任声明 | 开发者对插件全部代码、预置数据、文案与截图承担完整责任；预置站点清单为公开常用站点，图标统一使用名称首字母徽标，不内嵌第三方受版权保护的图标资源。 |

## 6. 复现步骤（供审核复核）

1. 在 Halo 2.28.0（`>=2.28.0`）安装并启用 `plugin-nav-1.0.0.jar`，访问 `/nav`，点击搜索栏下方的「站内导航」即可看到站内内容分组（默认显示「常规导航」的外部站点，预置 8 分类 95 站点）。
2. 在 Console「用户 → 角色」中分配角色模板「管理网址导航（`plugin-nav-role-manage`）」给一个非超级管理员账号。
3. 用该账号登录 `/console/` → 左侧「工具 → 网址导航」，页面应正常显示分类胶囊与站点列表；切到「配置」标签页应看到「站内内容导航」面板并能保存；切到「页面设计」可使用预制模板与设计工作室。
4. 用未分配角色的普通用户登录 Console，侧边栏无「网址导航」入口，直接请求 `/apis/console.api.cn.in12/v1alpha1/state` 应返回 403。
5. 未登录访问 `/console/nav` 会被重定向到 Console 登录页，访问 `/nav` 正常；`GET /apis/console.api.cn.in12/v1alpha1/session` 与 `/export` 应返回 404。

## 7. v1.0.0 收尾：性能优化 P0/P1、包名/组改名、上架审核整改、Halo 2.28 适配（2026-12-30，第三十七至三十九轮）

| 类别 | 内容 | 验证 |
|---|---|---|
| P0 性能 | 默认 Logo 不内联 base64、改走 `/nav/logo.png` 静态长缓存路由（128px PNG），且默认路径由页内脚本按访问路径推导（兼容子路径与反代）；`/nav` 弱 ETag + 304 + 安全响应头；避免大 base64 内联与重复渲染 | `NavPageRouterTest` 4 项；curl 实测响应头（`ETag`、`Cache-Control: no-cache`、`X-Content-Type-Options: nosniff`、`Referrer-Policy: no-referrer`）；实测 `/nav` 115,699 B（gzip 26,910 B，页面 0 个内联 base64 图片）；`If-None-Match` 命中 304 零字节；`/nav/logo.png` 11,498 B（`public, max-age=31536000, immutable`）；限速 2Mbps/120ms 下工作室冷开 7,088 ms、暖开 1,731 ms |
| P1 性能 | `NavSiteContentService` 15 秒 TTL 缓存 + 保存配置后 `onSaved` 立即失效；前端图片压缩（Logo ≤256、图标 ≤64，WebP 优先、PNG 回退） | `NavSiteContentTest` 新增 3 项缓存/失效用例；`ui/tests/file.test.ts` 3 项 |
| 包名/组改名 | Java 包名、模型组、Console API 组统一改为 `cn.in12.nav` / `cn.in12` / `console.api.cn.in12`；GitHub 账号与仓库链接改为 `in12s`；`plugin.yaml`、`role-template.yaml`、测试、脚本、README 全部同步 | `NavPluginTest`、`RoleTemplateTest`、`NavAiEndpointTest` 断言新组；全仓 grep 测试代码无旧包名残留 |
| 上架审核整改 | 删除 `GET /session`、`GET /export` 及对应角色资源（角色模板 6 条）；`plugin.yaml` description 精简；注释中的第三方产品名去除（7 处，仅注释/测试注释，无行为变化）；README 重写（删发布验收记录、精简、补隐私六要素/超时重试/许可来源）；jar 内加 `META-INF/THIRD-PARTY-NOTICES.txt` | `RoleTemplateTest` 资源集合断言、`NavConsoleEndpointTest.removedRoutesAreNotMapped`；新脚本 `verify-routes.mjs` 实测 `/session`、`/export` 404、`state/html/site-groups/ai/ai-models` 200；`verify-perms.mjs` 14/14（`navtester` 越权动词 403、扩展接口 403、非法配置 400、旧 rev 409；`navnobody` 403；匿名 `opaqueredirect`） |
| Halo 2.28 适配 | 构建基线升级到 Halo 2.28：`run.halo.tools.platform:plugin:2.28.0`、`halo { version = '2.28' }`、`@halo-dev/*` 前端依赖 2.28.0；`plugin.yaml` 的 `requires` 为 `>=2.28.0`（2.28 实测）；`META-INF/THIRD-PARTY-NOTICES.txt` 同步为 Halo API 2.28.0；修复 Halo 2.28 的 VButton xs 尺寸变宽（token 驱动）导致 360px 窄屏「更多设置」头部「恢复默认」与取色组换行的问题（`console.css` ≤400px：`.nav-adv-head` gap `6px 3px`、`.nav-adv-head .btn-xs` 左右内边距 6px、`.nav-adv-quick` gap 6px、`.nav-adv-quickfield` gap 2px） | 2.28.0 上跑通：Java 16 类 / 156 项、UI 7 文件 / 68 项；`v34-e2e` 105/105、`v30` 50/50、`v28` 50/50、`v26` 45/45、`verify-routes` 9/9、`verify-perms` 14/14；360px「更多设置」头部 `headH=28` 单行（`oneRow=true`）；`/nav` 200 / gzip 26,910 B / ETag `W/"046c1eff806f571409216954f9a17a55"` / `If-None-Match` 304 零字节、`/nav/logo.png` 200 / 11,498 B / `public, max-age=31536000, immutable` |
| 实测 | 在 Halo 2.28.0 上实测：Java 16 类 / 156 项 0 失败；UI 7 文件 / 68 项 0 失败；`v34-e2e.mjs` 105/105 PASS（含 4 只读接口权限矩阵 `navtester` 200 / `navnobody` 403、匿名 `opaqueredirect`、AI 生成与取消、模型选择、响应式 1440/1024/768/390、收尾重置预置态）；`v30` 50/50、`v28` 50/50、`v26` 45/45 回归通过；`verify-routes.mjs` 9/9 PASS；`verify-perms.mjs` 14/14 PASS | 2.28.0 日志：`r38/v34-e2e-228-final.log`、`r38/v30-e2e-228-final.log`、`r38/v28-e2e-228-final.log`、`r38/v26-e2e-228-final.log`、`r38/verify-perms-228-final2.out`；`verify-routes.mjs` 两版本均 `SUMMARY OK` |
| 制品（该轮，已被 §7.2 / §7.3 的后续重建取代） | `plugin-nav-1.0.0.jar` 748074 字节 / sha256 `15ce097509434fcdbf002f4cd14c1e6d60ccd408d33aebc4a09e75824bb67ec6`（`build/libs`、`deploy/store-assets`、Halo 2.28 测试目录一致） | `sha256sum` 一致 |

### 7.2 前台默认 Logo 在子路径 / 反向代理下不显示的修复（2026-12-31，第四十一轮）

- **现象**：站点部署在子路径（如 `https://liix.cn/nav`）并通过反向代理暴露为独立域名（如 `https://nav.liix.cn/` → 上游 `liix.cn/nav`）时，前台导航页 Logo 不显示。实测 `nav.liix.cn/` 页面 HTML 中 `<img id="brandLogo" src="/nav/logo.png">`、`<link rel="icon" href="/nav/logo.png">` 会被浏览器解析为 `https://nav.liix.cn/nav/logo.png` → 404（`naturalWidth=0`）；而 `liix.cn/nav` 下该路径恰好等于 `liix.cn/nav/logo.png` → 200 正常。根本原因是页面把默认 Logo 写死为根绝对路径 `/nav/logo.png`，未考虑子路径/反代部署。
- **修复**：默认 Logo 不写死根路径。`NavRender` 未自定义 Logo 时 `__NAV_LOGO_ATTR__` 输出空（不写 `src`）、favicon 输出占位 `data:,`；`nav.html` 在 `<head>` 定义 `navDefaultLogo()`：`location.pathname` 去掉尾部斜杠（若末段像 `index.html` 再取所在目录）后拼 `/logo.png`，`<img>` 紧随其后同步 `src`，`makeDefaultLogo()`（后台实时预览品牌同步）也改用它；后台配置页 `DEFAULT_LOGO_URL` 改按 Console 上下文路径推导（`CONTEXT_PATH + '/nav/logo.png'`）。自定义 Logo（https / data URI）仍原样输出到 `src` 与 favicon。
- **验证**：`NavRenderTest` / `NavPageRouterTest` 断言更新（默认不写死 `/nav/logo.png`、自定义 Logo 输出到 `src` 与 favicon）；`r39/probe-logo-fix.mjs` 9/9 PASS（`/nav` 与 `/nav/` 的 `natural=128x128`、本地子路径反代 `http://127.0.0.1:18091/` 下解析为 `/logo.png` 且 `natural=128x128`、后台配置页 Logo 预览、设计工作室 iframe 预览 Logo 加载、自定义 https/data URI Logo 原样输出、恢复默认后正常）；Halo 2.28.0 上 `v34-e2e` 105/105、`verify-routes` 9/9、`verify-perms` 14/14；Java 156/156、UI 68/68。修复后 `/nav` 115,984 B（gzip 27,082 B）、ETag `W/"cfe008d6601c7eced5c6ef352602b18b"`，`/nav/logo.png` 200 / 11,498 B / `public, max-age=31536000, immutable`。
- **制品（该轮，已被 §7.6 重建取代）**：`plugin-nav-1.0.0.jar` 748321 字节 / sha256 `735f2961a957e776b06e75ea0c93d1815fb1be024d0274863bb72b87faa56e1f`（`build/libs`、`deploy/store-assets`、Halo 2.28 测试目录一致）。
- **说明**：线上（`liix.cn/nav` 与 `nav.liix.cn/`）需重新上传本版 JAR 并在 Halo Console 重启/启用插件后生效；上传后应实测两入口 Logo 的 `naturalWidth=128`。

### 7.3 页面设计与站点设计的模型选择位置统一 + 应用市场审核复核（2026-12-31，第四十四轮）

- **改动**：`ui/src/components/ThemeAiPanel.vue` 的「页面设计」AI 模型选择从 composer 内底部的 `nav-ai-composerbar--model`（独占行、隐藏「生成模型」文字、发送按钮换行）改为与「站点设计」相同的独立选项栏行：composer 上方 `.nav-ai-opts` 内包 `<div class="nav-ai-opts-model"><AiModelSelect/></div>`；`SiteAiPanel.vue` 保持 `.nav-site-ai-opts`（分类数量 / 每分类站点一行 + `.nav-site-ai-model` 模型行）；`console.css` 合并 `.nav-site-ai-opts, .nav-ai-opts`（`display:flex; flex-wrap:wrap; align-items:center; gap:8px`）与 `.nav-site-ai-model, .nav-ai-opts-model`（`display:flex; flex:1 1 100%; justify-content:flex-end; min-width:0`），删除旧 `--model` 修饰规则与移动端 `order` 规则，模型行内 `.nav-ai-modelpick` `margin-left:auto` 贴齐选项栏右缘。
- **验证**：`r44/probe-layout.mjs` **12/12 PASS**（1440 / 1024 / 768 / 390 四视口 × 页面设计 / 站点设计：模型行位于 composer 上方、与选项栏右缘对齐、前缀「生成模型」可见、模型名完整不截断、无横向溢出；1440 下两分区模型位 `top=751,left=337,right=645,w=308` 完全一致；模型下拉可展开且浮层在视口内；无未捕获异常与控制台错误）。UI 68/68、Java 156/156、`gradle build --offline` exit 0。
- **制品（该轮，已被 §7.6 重建取代）**：`plugin-nav-1.0.0.jar` 748321 字节 / sha256 `735f2961a957e776b06e75ea0c93d1815fb1be024d0274863bb72b87faa56e1f`（`build/libs`、`deploy/store-assets`、Halo 2.28 测试目录一致；仅 UI 的 CSS/JS 变化，Java 字节码不变）。
- **截图同步**：重拍 `71-desktop1440-ai-model-menu.png`、`72-desktop1440-ai-site-model.png`、`52`/`53`/`54`/`55` 欢迎态共 6 张（真实 Halo 2.28.0 界面，1440×1000 / 390×844），`docs/screenshots` 与 `deploy/store-assets` 同步；README 对应缓存参数更新为 `?v=20261237`。
- **审核复核**：对照 Halo 应用市场审核指南（`review-guidelines-v2026.09.07`）逐条核对，结论见本轮汇报。

### 7.4 截图精简与核心截图重拍 + 审核建议落实（2026-12-31，第四十五轮）

- **目标**：GitHub 仓库截图从 78 张精简为 21 张核心截图（**随后在第四十六轮再精简为 10 张并重排序号，见 §7.5**）；全部保留/新增截图均为最新版 **748321 字节 JAR**（当时制品；第四十七轮重建为 747879 字节，界面不变，见 §7.6）在真实 Halo 2.28.0 上重拍（预置 8 分类 95 站点，`faviconEnabled=false`、`engineFaviconEnabled=false` → 只显示首字徽标，**截图不含任何第三方网站图标**）；README 只展示必要截图；上一轮审核复核的建议逐条落实。
- **删除 54 张**（`docs/screenshots` 与 `deploy/store-assets` 同步）：`05/09/15` 已取消旧界面，`21-front-favicon-full.png`（含第三方站点图标），旧版 AI 面板 `28`、重复/细节图 `10/13/14/16/17/18/19/20/22/23/24/26`、响应式细节图 `30–51`、`55/58/59/62/63/65/67–70/73–78`。
- **保留并重拍 18 张**（今天 2026-12-31 拍摄，1440×900 / 1440×1000 / 390×844）：`01-front-nav`、`02-front-site-content`、`03-console-admin`、`04-admin-config`、`08-design-list`（含 1 个已保存设计「液态玻璃」）、`12-palette`、`25-front-laser-neon`、`27-ai-tech-result`、`29-ai-site-result`、`31-mobile-sites`、`52-desktop1440-ai-topic-welcome`、`54-desktop1440-ai-site-welcome`、`56-desktop1440-config`、`57-desktop1440-effect-only`、`60-mobile390-config`、`61-front-liquid-glass`、`64-desktop1440-config-site-nav`、`66-desktop1440-config-site-nav-items`（编辑态「最新文章」条目面板）。另保留第四十四轮重拍的 `53-mobile390-ai-topic-welcome`、`71-desktop1440-ai-model-menu`、`72-desktop1440-ai-site-model` 共 3 张（同为当前版本界面）。
- **真实 AI 结果**：`29-ai-site-result.png` 为「站点设计」真实调用 DeepSeek（经 AI Foundation）生成「2 个分类 · 16 个站点 丢弃 0 · 去重 0」；`27-ai-tech-result.png` 为「页面设计」真实生成「已生成 17 项样式改动 已应用到草稿」（深蓝黑 + 亮青、网格纹理、激光扫过、霓虹描边）；截图前轮询等待 Halo 通知消失，页面无 toast 残留。
- **验证**：拍摄脚本 `r45/shots.mjs`、`shots2.mjs`、`shots3.mjs` 全部 `EXCEPTIONS []`；逐张目视确认仅首字徽标、无第三方图标、无旧版界面；README 截图节 21 条引用与 `docs/screenshots` 21 个文件一一对应（无缺失、无未引用；第四十六轮后为 10 张）；`docs/screenshots` 与 `deploy/store-assets` 21 张文件 sha256 两两一致；README 仍为 CRLF、MANUAL-TEST 为 LF。
- **审核建议落实**：① 4.2.1 独立开发 / 非 Fork 声明（README「实现取舍」新增一条：非 GitHub Fork、无上游应用与派生基线、`eunsio`/`neon`/`Neon`/`in12s` 为同一开发者账号更名；上架资料同步）；② pinyin4j 2.5.1 说明（Maven Central 最新发布版、纯本地离线转换不联网、OSV 无已知漏洞）；③ 预制模板 CSS / JS 说明加强（仅 DOM 操作、无网络/存储/`eval`/动态加载，仅正式导航页生效、后台预览不执行 JS、AI 不读取不改写）；④ 旧截图 27/28/29 已按当前界面重拍或删除；⑤ 其余建议（应用市场资料自查、声明准备）已更新到 `deploy/store-assets/SUBMIT.md`。

### 7.5 截图再精简为 10 张并重排序号（2026-12-31，第四十六轮）

- **目标**：21 张仍偏多，按「只保留核心功能截图」减到 **10 张以内**，并把文件序号统一重排为 `01`–`10`（去除旧编号空洞与冗长后缀名）；**不重拍**，仅对上一轮已在 Halo 2.28.0 + 最新 JAR 上拍好的图片做保留、删减与重命名，图片内容与字节不变。
- **10 张最终清单**（`docs/screenshots` 与 `deploy/store-assets` 同步，sha256 两两一致）：

| 新序号文件名 | 原文件 | 功能 | 尺寸 |
|---|---|---|---|
| `01-front-nav.png` | `01-front-nav.png` | 前台常规导航（预置 8 分类 95 站点） | 1440×900 |
| `02-front-site-content.png` | `02-front-site-content.png` | 前台站内导航（自动聚合本站内容） | 1440×900 |
| `03-front-laser-neon.png` | `25-front-laser-neon.png` | 前台效果：激光扫过 + 霓虹描边（深色） | 1440×900 |
| `04-console-admin.png` | `03-console-admin.png` | 后台站点与分类管理 | 1440×900 |
| `05-site-nav-editor.png` | `66-desktop1440-config-site-nav-items.png` | 后台站内内容导航编辑态与条目面板 | 1440×1000 |
| `06-design-list.png` | `08-design-list.png` | 页面设计标签页（已保存设计 + 6 模板） | 1440×900 |
| `07-studio-effect.png` | `57-desktop1440-effect-only.png` | 设计工作室效果分区与三端预览 | 1440×1000 |
| `08-ai-site-result.png` | `29-ai-site-result.png` | AI 站点设计结果（2 分类 · 16 站点） | 1440×1000 |
| `09-ai-theme-result.png` | `27-ai-tech-result.png` | AI 页面设计结果（17 项样式改动） | 1440×1000 |
| `10-mobile-sites.png` | `31-mobile-sites.png` | 移动端 390px 后台站点页 | 390×844 |

- **删除 11 张**：`04-admin-config.png`、`12-palette.png`、`52-desktop1440-ai-topic-welcome.png`、`53-mobile390-ai-topic-welcome.png`、`54-desktop1440-ai-site-welcome.png`、`56-desktop1440-config.png`、`60-mobile390-config.png`、`61-front-liquid-glass.png`、`64-desktop1440-config-site-nav.png`、`71-desktop1440-ai-model-menu.png`、`72-desktop1440-ai-site-model.png`（后台配置页、调色板、AI 欢迎态、模型选择位置、液态玻璃模板、手机配置页等细节图）。
- **文档同步**：README 截图节重写为 10 张表格（全部直接展示、缓存参数 `?v=20261246`），`docs/` 与「文档与贡献」改为 10 张；`deploy/store-assets/SUBMIT.md` 截图节清单改为新文件名（建议上传 `06`、`07`、`03`、`08`）；本文件 §7.4 的记录保留为历史过程。
- **验证**：`docs/screenshots` 与 `deploy/store-assets` 各 10 个 PNG、文件名与 sha256 完全一致；README 截图节 10 条引用与 10 个文件一一对应、无缺失无未引用；仓库内无旧文件名（`25-front-laser-neon.png`、`66-`、`29-`、`27-`、`31-`、`56-`、`57-` 等）残留引用（MANUAL-TEST 中的历史记录除外）。

### 7.6 plugin.yaml 简介精简与 JAR 重建（2026-12-31，第四十七轮）

- **目标**：上架资料的「简介（一句话）」与 `plugin.yaml` 的 `description` 原为 292 字长文案（含站点/分类/搜索引擎、站内聚合、预置 8 分类 95 站点、后台入口、页面设计工作室、AI 生成说明等），按应用市场简介应简短的要求精简到 **30 字以内**。
- **新简介（30 字）**：`Halo 网址导航：站内外双导航，多套页面设计与 AI 生成`（仅改 `plugin-nav/src/main/resources/plugin.yaml` 第 22 行 `description` 字段，LF 保持；其余字段如 `requires: ">=2.28.0"`、可选依赖 `ai-foundation?`、`recommended-apps` 未动；长文案内容仍完整保留在 README 与应用详情）。
- **重建**：`./gradlew` wrapper 无法离线（尝试下载 `gradle-9.4.0-bin.zip` 超时），改用本机 Gradle 9.4 发行版 + JDK 21 离线构建：`gradle --offline --console=plain build -x test` → `BUILD SUCCESSFUL`（`:ui:check` 68 pass / 0 fail，`:ui:build` 执行；Java 测试被 `-x test` 跳过——本轮无 Java/前端代码变化，仅资源文件）。
- **制品**：`plugin-nav-1.0.0.jar` **747879 字节** / sha256 `4015de30951c4348dd9be11233af5143ee469a6e6885f4ccb8e29997d9b2f24c`（`build/libs`、`deploy/store-assets` 一致；`unzip -p` 确认 JAR 内 `plugin.yaml` 为新描述）。
- **差异核对**：新 JAR 与旧 JAR（748321 字节 / `735f2961a957e776b06e75ea0c93d1815fb1be024d0274863bb72b87faa56e1f`）各 194 个条目，无增删；唯一差异为 `plugin.yaml`（未压缩 1389 → 729 字节）。Java 字节码、前端资源、`THIRD-PARTY-NOTICES.txt` 完全一致。
- **断言核对**：`src/test` 中无对 `description` 的断言，插件测试不受影响；`src/main/resources/plugin.yaml` 为唯一含旧描述的源文件（`build/resources` 为构建产物）。
- **同步**：`deploy/store-assets/SUBMIT.md` 的「简介（一句话）」「制品」表大小与 sha256、截图说明、提交流程第 2 步与自查清单已更新；GitHub Release `v1.0.0` 资产已替换为新 JAR、正文制品信息与更新说明已同步；tag `v1.0.0` 重打指向新提交。

### 7.7 安全整改：移除自定义 CSS/JavaScript 通道、模板改为白名单内置皮肤（2026-12-31，第四十九轮）

- **驳回原因（AI Agent 初审直接驳回）**：插件角色模板 `extensions/role-template.yaml` 给普通可委派角色 `plugin-nav-role-manage` 授予了 `PUT /apis/console.api.cn.in12/v1alpha1/state`；`NavConfig.Theme` 含 `customCss`/`customJs` 字段，`NavValidator` 仅按长度截断、不做内容净化；`NavRender.customScriptHtml` / `customStyleHtml` 把这两段内容原样输出到公开 `/nav`。实测委派角色写入 `customJs` 后，匿名访问 `/nav` 即执行脚本；已登录的超级管理员访问 `/nav` 时，注入脚本能以管理员会话读取 Console 用户列表并调用用户授权接口（HTTP 200）——存储型 XSS + 垂直越权。
- **整改决策（彻底移除该能力，不保留超管自定义代码）**：不采用「限定超级管理员专属权限」的保留方案，避免留下可执行内容通道；改为服务端常量枚举 + 模板内置静态样式，配置里不再出现任何 CSS / JavaScript 源码。
- **后端改动**：
  - `NavConfig.Theme`：删除 `customCss`、`customJs` 字段与 getter/setter；新增 `skin`（内置皮肤标识）。
  - `NavValidator`：删除 `MAX_CUSTOM_CSS`/`MAX_CUSTOM_JS`/`limitCode`；新增 `THEME_SKINS`（`none` + 6 个模板 id）与旧 `preset` → 同名 `skin` 的迁移；非法 `skin` 回落 `none`；`sameTheme` 改为比较 `skin`。
  - `NavRender`：删除 `customStyleHtml` / `customScriptHtml` / `compactCode` 与 `__NAV_CUSTOM_STYLE__` / `__NAV_CUSTOM_SCRIPT__` 占位符；`themeAttrs` 仅在 `skin != none` 时输出白名单常量 `data-skin="..."`。
  - `NavAiThemePrompts.themeJson`：只输出白名单内 `skin`，非法值清空；`NavAiThemeMapper.KNOWN_FIELDS` 不含 `skin`（AI 不可改皮肤，亦不接受任何自定义代码字段）。
- **前台模板 `nav.html`**：删除 `</style>__NAV_CUSTOM_STYLE__` 与 `</script>__NAV_CUSTOM_SCRIPT__` 注入位，删除 `applyCustomCode` / `restoreCustomCode` / `SERVER_STYLE` 等动态注入函数；6 套模板专属效果改由静态 CSS 段（`html[data-skin="liquid-glass"]` 等）与固定脚本 `applySkin()`（只接受 6 个白名单 id）呈现：液态玻璃面板、森林墨绿衬线标题/纸感/错峰淡入、极光描边与徽标微光、晨光暖粉与时段氛围属性 `data-daypart`、极简黑白反色悬停与键盘焦点 `using-keyboard`、星点科技终端光标与计数补零；动效均受 `data-motion="off"` / `data-reduce-motion="on"` 停用。
- **前端 UI**：`types/nav.ts` 用 `skin: NavSkin` 取代 `customCss`/`customJs`；`utils/theme.ts` 新增 `THEME_SKINS` 与 `normalizeSkin`（白名单校验、旧 `preset` 迁移）；`utils/designs.ts` 6 套模板不再携带 CSS/JS 源码块，改为 `theme.skin = 模板 id`；`tests/designs.test.ts` 改为断言模板不含 `customCss`/`customJs`、皮肤白名单归一与旧 `preset` 迁移。全部旧字段字样在 `ui/src`、`ui/build/dist`、`src/main/resources`、`src/main/java` 清零。
- **构建与单测**：离线 Gradle 9.4（JDK 21）`build -x test`、`test` 均 `BUILD SUCCESSFUL`；Java **16 类 / 157 项全过**（新增 `rendersWhitelistedSkinAndDesignDataWithoutAnyScriptChannel`、`skinIsWhitelistedMigratedFromLegacyPresetAndCompared`、`legacyCustomCodeFieldsAreDroppedOnSave`、`themeAttrsOnlyEmitsWhitelistedSkinIdentifier`，改写 `themeJsonAndPromptsOnlyExposeWhitelistedSkin`）；UI **7 文件 / 68 项全过**；新 JAR 内 `grep customCss|customJs|customScriptHtml|customStyleHtml|nav-custom-css|nav-custom-js|__NAV_CUSTOM` 无任何命中。
- **制品**：`plugin-nav-1.0.0.jar` **746543 字节** / sha256 `b5c51f825584b1fb905a0d4c67d8893b08635879eefca56b2b8b21153fd87d25`（199 个条目，含新版 `web/nav.html` 86885 字节与新前端 chunk）。
- **真实 Halo 2.28.0 实测**（`halo-2.28.0.jar`，`--server.port=18090`，工作目录 `C:/Users/insom/AppData/Local/Temp/halo-work-228`，新 JAR 替换 `plugins/plugin-nav-1.0.0.jar`；脚本 `navscripts/r49/verify-security.mjs`、`verify-legacy.mjs`、`verify-ui.mjs`、`verify-ui2.mjs`）：
  - **委派角色注入失败（18 项）**：`navtester`（仅 `plugin-nav-role-manage`）`PUT /state` 提交 `settings.theme.customJs = "window.__nav_pwn_token__=1;fetch('/apis/api.console.halo.run/v1alpha1/users?page=1&size=5')…"` 与 `customCss = "body{display:none}/*nav-pwn-css-token*/"` 并带合法 `skin:"star-tech"` → HTTP 200 但响应与再次 `GET /state` 中均无 `customJs`/`customCss`/注入串；公开 `GET /nav` 无注入串、无 `nav-custom-js`/`nav-custom-css`，`<html>` 为 `<html lang="zh-CN" data-theme="light" data-skin="star-tech">`；非法 `skin:"star-tech\"><script>…"` → 归一 `none`，`/nav` `<html>` 无 `data-skin` 且无注入；设计 `theme` 中塞 `customCss`/`customJs` + 仅带 `preset:"liquid-glass"` → 字段被丢弃且迁移为 `skin:"liquid-glass"`；`navtester` 直连原生扩展 `GET /apis/cn.in12/v1alpha1/navconfigs/default` 与 `POST /apis/cn.in12/v1alpha1/navconfigs` 均 **403**；`admin` 登录后打开 `/nav`（含上述注入操作后）页面变量 `__nav_pwn_token__` / `__nav_pwn_users__` / `__nav_pwn_skin__` 均为 `undefined`，无自定义脚本/样式节点、无 JS 弹窗、无未捕获异常；`navnobody` GET/PUT `/state` 均 **403**；匿名 `GET /nav` 200；测试结束后恢复原配置（rev 递增写回，皮肤回到 `none`）。脚本结果 `SUMMARY ALL OK total=28`（`verify-security.log`）。
  - **历史脏数据兼容（16 项）**：用 admin 直接 `PUT /apis/cn.in12/v1alpha1/navconfigs/default` 写入带 `customCss`/`customJs` + `skin:"aurora-night"` 的历史对象后，匿名 `/nav` 仍无注入串、无旧通道、无 `customCss`/`customJs` 字样，`<html>` 为 `<html lang="zh-CN" data-theme="light" data-skin="aurora-night">`；admin 浏览器访问 `/nav` 注入脚本不执行（`__nav_legacy_pwn__` 为 `undefined`、无弹窗/异常），皮肤 `aurora-night` 正常生效；经 `/state` 再保存一次后原始对象中的 `customCss`/`customJs` 被清理。结果 `SUMMARY ALL OK total=16`（`verify-legacy.log`）。
  - **后台 UI 回归（9 + 5 项）**：新版前端构建下管理页（站点/配置/页面设计）与设计工作室（空白、`star-tech` 模板）加载正常；配置页与页面设计页无「自定义 CSS/JS」入口与 `customCss`/`customJs` 字样；`star-tech` 模板预览 iframe（`/nav`）`documentElement.dataset.skin === "star-tech"`、无自定义代码字段与旧通道；`GET /state`、`/html`、`/site-groups`、`/ai`、`/ai-models` 均 200；全程无未捕获异常与 console error（`verify-ui.log`；截图 `ui-01-admin.png`、`ui-04-config.png`、`ui-05-designs.png`、`ui-03-studio-star.png`）。
- **文档同步**：README「主题只暴露白名单参数」「设定 `settings.theme` 字段说明（`skin` 取代 `customCss`/`customJs`）」「AI 输出清洗」「预制模板说明」「最小权限角色模板」新增「可授权写入面不含可执行内容」条目；`deploy/store-assets/SUBMIT.md` 补充安全整改说明与自查项；`docs/assets/tests.svg` 徽章改为 `Java 157 · UI 68`。

### 7.8 站内导航链接基址（博客站点地址）、AI 站点设计应用后自动保存、站点页分类编辑栏下移（2026-12-31，第五十轮）

- **需求 1：站内导航地址拼接**：导航站与博客站域名通常分开（如导航 `nav.liix.cn`、博客 `liix.cn`），原先只在导航页地址后拼接站内条目路径，跳转 404。现后台「配置 → 站内内容导航」新增「博客站点地址」输入框，留空时默认取当前导航站主域名（`nav.liix.cn` → `liix.cn`），再拼接文章 / 页面 / 分类 / 标签的路径。
  - **后端**：`NavConfig.SiteContent` 新增 `siteBaseUrl`（默认 `""`）；`NavValidator.siteBaseUrl()` 手动解析 scheme / authority / host / port，仅接受 `http://`/`https://`（省略协议补 `https://`），取 authority 去路径 / 查询 / 片段，拒绝用户名密码（`@`）、空白 / 控制字符 / `"'<>\\`` `、非 `http(s)` 协议（含无协议形态的 `javascript:alert(1)`、非法端口）、超长（>300），主机转小写并校验字符集，默认端口 80/443 去掉、非默认端口保留（端口严格 1~65535）；`NavValidator.defaultSiteBase(scheme, hostHeader)` + `mainDomain(host)` 推导默认主域名（`com.cn`/`net.cn`/`org.cn`/`gov.cn`/`edu.cn`/`ac.cn`、`com.hk`、`co.jp`/`ne.jp`、`co.uk`、`com.au`、`co.kr`、`com.sg`、`com.br`/`com.mx`/`com.tr`/`com.ru`/`co.in`/`co.nz`/`co.za`/`co.id` 等二级后缀保留后三段，`localhost`/IPv4/IPv6 原样）。`NavSiteContentService.load(cfg, fallbackBase)` 以配置 `siteBaseUrl` 优先、否则 `fallbackBase` 作为基址，`joinBase` 拼接：已是 `http(s)://` 的绝对地址（含覆盖链接）保持原样、空基址原样、去尾斜杠后拼接 `pathOf(url)`；`overrides`/`itemOrders` 仍以原始相对路径为键、`inspect()` 不拼基址；`NavPageRouter.defaultBase(request)` 取 `X-Forwarded-Proto` / `X-Forwarded-Host` / `Host`（多值取首个、scheme 仅 `http/https` 否则 `https`）；`NavConsoleEndpoint.downloadHtml` 复用同一基址；`NavRender.siteGroupsHtml` 对 `http://`/`https://` 绝对站内链接输出 `target="_blank" rel="noopener noreferrer"`。
  - **前端**：`types/nav.ts` 新增 `NavSiteContent.siteBaseUrl`；`utils/nav.ts` 新增与后端镜像的 `parseSiteBaseUrl`/`normalizeSiteBaseUrl`/`siteBaseUrlError`/`defaultSiteBaseOf`/`mainDomainOf`/`defaultSiteBaseFromLocation`/`resolveSiteLink`，`validateSpec` 在 `sc.enabled` 之前先校验已填地址；`SettingsTab.vue` 新增 `#nav-sc-baseurl-input` 输入框（`:maxlength="300"`，占位符为当前导航站主域名或 `https://liix.cn`，非法时 `.is-invalid` + 错误文案，已填值且与默认不同时显示「恢复默认」按钮（标签行右侧）；输入框 `display:block;width:100%;max-width:none` 撑满整行、右缘与卡片内容区对齐，下方不再保留静态说明文案，仅在非法时显示错误提示）；条目面板自动条目链接输入框 `placeholder/title` 实时显示拼接后的跳转地址（`https://blog.liix.cn/archives/...（原始路径 /archives/...）`）。
- **需求 2：AI 站点设计应用后自动保存并刷新预览**：`DesignStudioView.persist(enable, okText?)` 从 `save` 拆出并返回 `boolean`；`onSiteAiApply` / `undoAiApply` 改写站点草稿后调用 `autoSave("已应用到站点并保存")` / `autoSave("已撤销应用到站点的改动并保存")`，`autoSave` 以 `autoSaveQueued`/`autoSaveText` 排队；`persist` 成功且 `groups` 变化时 `refreshPreview()`（`iframe.contentWindow.location.reload()`）随后触发；`SiteAiPanel` 新增 `saving` prop，「应用到站点」按钮 `:loading="!!props.saving"` 且文案切换为「保存中…」，禁用条件加入 `saving`，撤销按钮同样受 `saving` 禁用，底部提示与成功 Toast 改为自动保存语义（「AI 只生成草稿；点『应用到站点』后自动保存并刷新预览」）。
- **需求 3：站点顶级分类编辑栏下移**：`SitesTab.vue` 将分类批量操作条（全选分类 / 已选 / 保存排序 / 禁用 / 启用 / 删除）从 `.nav-catbar` 之前移到 `.nav-catbar` 之后（新增修饰类 `nav-batchbar--under`，`border-radius: var(--nav-card-radius)`），`.nav-catbar-actions` 内「新建分类」「编辑/完成」按钮位置与结构完全不变。
- **构建与单测**：离线 Gradle 9.4（JDK 21）`test`、`build -x test` 均 `BUILD SUCCESSFUL`；Java **16 类 / 163 项全过**（`NavSiteContentTest` 新增 `normalizeSiteBaseUrlAcceptsDomainsAndRejectsInvalidValues`、`defaultSiteBaseKeepsMainDomainOfNavigationHost`、`loadJoinsSiteBaseUrlAndKeepsOverridesKeysOnOriginalUrls`、`loadKeepsAbsolutePermalinksAndInspectKeepsOriginalUrls`、`renderPageAddsSafeLinkAttrsForAbsoluteSiteLinksOnly`；`NavPageRouterTest` 新增 `publicPageJoinsSiteContentLinksWithMainDomainOfHostByDefault`）；UI **7 文件 / 69 项全过**（`nav-utils.test.ts` 新增「博客站点地址解析与默认主域名推导与后端一致」，`site-nav.test.ts` 补 `siteBaseUrl` 校验与关闭态仍校验；`normalizeSiteContent` 缺省断言补 `siteBaseUrl`）；`vite build` 成功（`DesignStudioView.BAs2Qjye.js`、`NavAdminView.5ofR0XU5.js`）。
- **制品**：`plugin-nav-1.0.0.jar` **752665 字节** / sha256 `546daef7dea4c19ed20d80a4e021c7278cdf87dede69779e73f50122262a11bb`（已同步 `deploy/store-assets/plugin-nav-1.0.0.jar`、本地 Halo 测试目录 `halo-work-228/plugins/plugin-nav-1.0.0.jar`）。
- **真实 Halo 2.28.0 实测**（`halo-2.28.0.jar`，`--server.port=18090`，`--halo.work-dir=C:/Users/insom/AppData/Local/Temp/halo-work-228`；脚本 `navscripts/r50/verify-r50.mjs`、`verify-r50-ai.mjs`、`verify-r50-export.mjs`、`verify-r50-rbac.mjs`）：
  - **需求 1 后端（`verify-r50.mjs` 32/32 PASS）**：`curl -H "Host: nav.liix.cn" -H "X-Forwarded-Proto: https" /nav` 站内 8 条链接均为 `https://liix.cn/archives/...` 等并带 `target="_blank" rel="noopener noreferrer"`；`PUT /state` 设 `siteBaseUrl=https://blog.liix.cn` 后站内链接全部改为 `https://blog.liix.cn/...`；非法值 `ftp://liix.cn`、`javascript:alert(1)`、`https://liix.cn/a b`、`user:pw@liix.cn`、`https://liix.cn:99999` 均返回 **400** 且不落库（仍为 `https://blog.liix.cn`）；`"  Liix.CN/archives/2026/  "` 归一为 `https://liix.cn`；清空后回退默认主域名 `https://liix.cn/...`；`GET /html` 导出 200。**配置页 UI**：输入框出现、初始值为空、占位符为 `http://127.0.0.1:18090`（当前访问主域名，IP+端口原样保留）、`maxlength=300`、提示文案含「主域名」；输入 `ftp://liix.cn` 立即报错并标红 `.is-invalid`；输入 `https://blog.liix.cn` 无报错且出现「恢复默认」按钮；点「恢复默认」输入框清空。**编辑面板**（`verify-r50-export.mjs`）：导出 HTML 8 条站内链接均为 `https://blog.liix.cn/...` 且带 `target="_blank" rel="noopener noreferrer"`；设 `https://liix.cn` 后条目面板自动条目占位符为 `https://liix.cn/archives/welcome-nav-guide（原始路径 /archives/welcome-nav-guide）` 等。
  - **需求 2 真实 AI 调用（`verify-r50-ai.mjs` 14/14 PASS）**：AI Foundation 可用（默认模型 `DeepSeek Chat (nav e2e)`），点灵感库 chip + 生成草稿（2 分类 · 16 站点）；点「应用到站点」后：无需点顶部「保存」，`GET /state` 的 `rev` 由 25→26 自动递增、`groups` 8→10；Toast 依次出现「已应用到站点（新增 2 个分类，写入 16 个站点），正在自动保存并刷新预览」→「已应用到站点并保存」；顶部保存栏无「未保存」；右侧预览 iframe 内部内容长度 125,213→131,808 且出现新增分类名（`AI 对话与编程`）；「撤销上次应用到站点」点击后 `rev` 26→27 自动保存、Toast「已撤销应用到站点的改动并保存」、`groups` 回到 8；测试后恢复原状态；全程无未捕获异常与 console error。
  - **需求 3 站点页布局（`verify-r50.mjs`）**：站点页含 `.nav-catbar` 与「新建分类」「编辑」按钮；点击「编辑」后出现 `.nav-batchbar--under`，`catbarBottom=204`、`underTop=216`（位于分类条下方 12px），批量条含「保存排序 / 禁用 / 启用 / 删除」；「新建分类」`x=1241..1331,y=127..155`、「编辑/完成」`x=1337..1401,y=127..155`，仍在 `.nav-catbar` 内原位（截图 `r50-05-sites-groupedit.png`）。
  - **权限回归（`verify-r50-rbac.mjs` 12/12 PASS）**：匿名 `GET /state` 为 `opaqueredirect`（302 跳登录）；`navtester`（仅 `plugin-nav-role-manage`）可设置 `siteBaseUrl=https://blog.liix.cn` 并在 `/nav` 生效，同时提交的 `customJs`/`customCss` 仍被丢弃，提交 `javascript:alert(1)` 返回 **400**；`navnobody` GET/PUT `/state` 均 **403**；测试后恢复原 state、`/nav` 不含 `blog.liix.cn` 基址。
- **文档同步**：README 徽章与正文 `Java 163 / UI 69`、数据模型与配置速查新增 `siteBaseUrl`、「站内内容导航」新增「链接基址（博客站点地址）」条目（默认主域名规则、二级后缀清单、拼接与 `target="_blank" rel="noopener noreferrer"`）、设计工作室与 AI 说明补自动保存、「已知说明」AI 条目同步；`docs/assets/tests.svg` 改为 `Java 163 · UI 69`；`deploy/store-assets/SUBMIT.md` 同步制品大小/哈希、版本说明与自查项。

- **r51 补充（2026-12-31 第五十轮微调）**：配置页「站内内容导航」中「博客站点地址」输入框改为撑满整行（`width:100%;max-width:none`，右侧与卡片内容区对齐，实测 1440 下 `inputRight=1398`、`cardInner=1398`、`rightGap=0`；768 下 `rightGap=0` 无横向溢出），「恢复默认」按钮移到标签行右侧不挤压输入框；删除输入框下方的静态说明文案（留空默认主域名提示），仅保留非法地址错误提示；`r50/verify-r51-layout.mjs` 18/18 PASS；JAR 重建为 `752665` 字节 / sha256 `546daef7dea4c19ed20d80a4e021c7278cdf87dede69779e73f50122262a11bb`；Java 16 类 / 163 项、UI 69 项通过。
