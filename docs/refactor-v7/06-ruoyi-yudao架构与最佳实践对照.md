# yudao-ui-admin-vue3 架构与最佳实践对照

> 调研日期：2026-12-15 · 视觉架构师
> 参考项目（**只读**）：`D:/Projects/ruoyi-yudao/yudao-ui-admin-vue3`（`2026.10-snapshot`）
> 目标项目：`D:/Projects/pos-milipay/pay-web`
> 用途：为「补齐前端」提供可落地的规范依据。每项按 **ruoyi 怎么做（源码路径）→ 本项目怎么做 → 差距 → 是否采纳** 四段写。

## 0. 结论先行

| 高价值点 | 判定 | 原因 |
|---|---|---|
| `useCrud` 的 service 抽象（create/update/remove/fetch 四方法 + loading 分态） | **强烈建议采纳** | 本项目 80 页 CRUD 重复最多的一段；`CrudPage` 已有壳但缺数据层 |
| `v-hasPermi` 按钮级权限指令 | **强烈建议采纳** | 本项目只有 `auth.can()` 手写判定，无统一指令，逐页重复 |
| `DictTag` 多值/分隔符/颜色映射 | **部分采纳** | 本项目的 `PayStatusTag` + `is-raw` 已覆盖语义；缺的是多值与自定义色 |
| 字典 store 的 60s sessionStorage 缓存 + `resetDict` | **建议采纳思路，不改实现** | 本项目字典是编译期常量 + localStorage 覆写，后端冻结，语义不同（见 §3） |
| `ContentWrap` 的 title + message tooltip + header slot | **建议采纳** | 本项目页头/卡片两套语言，缺"说明型 tooltip"这一层 |
| `useTable` 的 stale-request 防竞态 + 删除后页码收敛 | **建议采纳算法，不改架构** | 纯前端算法，与组件库无关，可直接移植 |
| Dialog 的全屏切换 + 高度自适应 | **不采纳** | 本项目 `PayDrawer` 已定"居中模态 + 四档宽度"，全屏与 V7 景深冲突 |
| FormCreate 设计器 | **不采纳** | 动态表单设计器与本项目"字段/权限判定必须与现在一致"的硬约束冲突 |
| 上传组件体系 | **不采纳** | 后端冻结，无上传接口；增加无消费方的前端能力 |

---

## 1. 前端架构

### 1.1 技术栈

**ruoyi 怎么做**
- `yudao-ui-admin-vue3/package.json`：Vue `3.5.34`、Vite `8.1.4`、TypeScript `6.0.3`、Element Plus `2.13.7`、vue-router `5.0.6`、Pinia `3.0.4` + `pinia-plugin-persistedstate` `4.7.1`、UnoCSS `66.6.8`、`@iconify/vue` `5.0.1`。
- 构建插件在 `build/vite/` 集中管理（`createVitePlugins`），`vite.config.ts` 只做装配。
- 单包结构：`pnpm-workspace.yaml` 只有 `packages: ['.']`。

**本项目怎么做**
- `pay-web/package.json`：Vue `3.5.47`、Vite `8.4.1`、TypeScript `5.9.3`、**antdv-next** `1.8.3`、vue-router `4.6.5`、Pinia `3.0.4`、`pnpm` monorepo。
- 四端 + 四包：`apps/{op,sp,mch,dm}` + `packages/{ui,access,shared,request}` + `internal/{vite-config,tsconfig}`。
- 共享 vite 配置：`internal/vite-config/src/index.ts` 的 `createAppViteConfig()`；各端 `apps/*/vite.config.ts` 只有 4 行（base/port）。

**差距**：本项目是多端 monorepo，ruoyi 是单端单包 —— **组织形态不同，不能照搬**。但 ruoyi 的 `build/vite/` 插件分目录管理值得参考（本项目 vite 配置集中在 internal，插件扩展点较少）。

**建议采纳**：❌ 架构形态不采纳。✅ 采纳「插件工厂 + 端级 4 行配置」的现模式，保持不变。

### 1.2 路由与鉴权守卫

**ruoyi 怎么做**
- `src/router/index.ts`：`createWebHistory(VITE_BASE_PATH)`，`strict:true`，`scrollBehavior` 主动重置 `.el-scrollbar__wrap.scrollTop`；`router.onError()` 捕获 chunk 哈希变化后 `window.location.assign(to.fullPath)` 自动恢复。
- `resetRouter()` 按白名单 `['Redirect','RedirectRoot','Login','NoFound','Home']` 移除动态路由。
- `src/permission.ts`：`router.beforeEach` 中
  1. `start()/loadStart()` 起 NProgress + 页面 loading；
  2. token 存在且非 `/login` → 若 `!dictStore.getIsSetDict` 则 `dictStore.setDictMap()`（**不 await**，字典异步旁路）；
  3. 若 `!userStore.getIsSetUser` → 用模块级 `userInfoPromise` 合并并发请求（避免重复登录/互相覆盖）；失败则 `removeToken()+deleteUserCache()` 跳登录；
  4. `await permissionStore.generateRoutes()` → `router.addRoute()` 注入菜单路由 → 带 `replace:true` 重入目标；
  5. `afterEach` 写标题 + `done()/loadDone()`。
- 白名单：`/login,/social-login,/auth-redirect,/bind,/register,/oauthLogin/gitee,/pms/kb/document/share`。

**本项目怎么做**
- `packages/access/src/route-guard.ts`：`createAuthGuard({ auth })` 返回纯函数 `(to) => boolean | RouteLocationRaw`，**无副作用**（NProgress / 标题由调用层处理）。
- 判定维度比 ruoyi 多：`permission` / `permissions` / `dataScopes` / `write`（只读模式拒写）/ `viewPermissions`（按 query 降级）/ `layout` / `pageId` / `breadcrumb`。
- 无权限时跳 `not-found`（404 同形，不暴露资源存在性），而不是 ruoyi 的 forbidden 页。
- `packages/access/src/router-factory.ts` 负责静态注册表 → 路由；菜单来自 `/me` 的 `permissions`，`menu.ts` 只做展示映射，`ready:false` 项禁用。

**差距**：ruoyi 的动态路由 `addRoute` 机制更灵活（后端下发 component 路径）；本项目是编译期路由注册表，更符合"接口契约冻结 + 页面 100% 可控"。ruoyi 的 `userInfoPromise` 并发合并与 chunk 失败自愈是本项目缺的两个健壮性细节。

**建议采纳**：✅ **采纳 `userInfoPromise` 并发合并思路**（本项目 `auth.ensureSession()` 已有缓存，需确认并发去重）；✅ **采纳 chunk 失败 `location.assign` 自愈**（8 页签 / 深链场景重建后 chunk 哈希变化会白屏）；❌ 不采纳后端驱动动态路由（违反冻结约束）。

### 1.3 Vite 配置

**ruoyi**：`vite.config.ts` 读 `loadEnv(mode)`，支持 `VITE_BASE_PATH / VITE_PORT / VITE_OUT_DIR / VITE_SOURCEMAP / VITE_CSS_TARGET`；`css.preprocessorOptions.scss.additionalData` 自动注入 `variables.scss`，并对 Windows 重复注入做了 `normalizePath` 防御；`build.minify:'oxc'`。

**本项目**：`internal/vite-config` 统一产配置，端级只传 `base`（`/admin/`、`/sp/`、`/mch/`、`/dm/`）与 `port`；V7 令牌走 CSS 自定义属性，**不需要 SCSS 变量注入**。

**建议采纳**：❌ 不采纳 SCSS 变量注入（V7 令牌已是原生 CSS 变量）。✅ 若后续加构建期主题提取，可参考 `VITE_CSS_TARGET` 的显式开关做法。

---

## 2. 组件封装

### 2.1 ContentWrap（页面内容卡）

**ruoyi 怎么做**
- 源码：`src/components/ContentWrap/src/ContentWrap.vue`（36 行）、导出 `index.ts`。
- 本质是对 `ElCard` 的薄封装：`shadow="never"`，`:class="[prefixCls,'mb-15px']"`。
- 关键 props：
  | prop | 类型 | 默认 | 作用 |
  |---|---|---|---|
  | `title` | string | `''` | 有值时渲染 `#header`，16px / 700 |
  | `message` | string | `''` | title 右侧 `ep:question-filled` Icon + ElTooltip（dark，right，max-width 200px）|
  | `bodyStyle` | object | `{padding:'10px', overflow:'hidden'}` | 直接透传 ElCard |
- `#header` 插槽放在标题右侧、占 `flex-grow`，可放工具栏按钮。

**本项目怎么做**
- `packages/ui/src/components/GlassCard.vue`：`title / subtitle / tone / padding / interactive` 五 props，带 `__head/__body/__foot`。
- 全局 `.glass-card` + `.glass-panel` + `.surface-inset`（见 `global.css`）。
- 页头另有 `PageHeader.vue`，只走全局 `.page-header` 样式。

**差距**
1. 本项目把「页面标题」与「卡片标题」拆到两个组件，ruoyi 的 `message` tooltip 这一层**两边都没有**；
2. 本项目卡片有 `tone/interactive` 等 richer 能力，ruoyi 没有 —— 不必回退；
3. ruoyi 的 `bodyStyle` 默认 `padding:10px`，本项目 `md` 档为 16px（V7 标尺），更舒适。

**建议采纳**：✅ **采纳 `message` tooltip 语义**，但落在 `GlassCard` 上新增纯视觉 prop 需走"props 冻结"评审；**更稳妥的替代**：在 `PageHeader` 的 `#meta` 插槽里放一个统一的 `HintTip` 视觉元件，不改任何现有 props。

### 2.2 表格与 useTable

**ruoyi 怎么做**
- `src/components/Table/src/Table.vue` + `src/types.ts`：`TableProps` 含 `showOverflowTooltip`、`columns` schema 驱动；`TableExpose` 暴露 `setProps/setColumn/addColumn/delColumn/selections/elTableRef`。
- `src/hooks/web/useTable.ts`（287 行）配置接口：
  ```
  getListApi / delListApi / exportListApi / response{list,total} / defaultParams / props
  ```
  返回 `register / tableObject / methods / tableMethods`。`tableObject` 含 `pageSize,currentPage,total,tableList,params,loading,exportLoading,currentRow`。
- **三个值得抄的算法**：
  1. `listRequest` 自增代次：只有最新一次 `getList` 可写回 list/total/loading，慢请求不覆盖新结果（第 70-82、168-183 行）；
  2. `onScopeDispose` 作废进行中请求 + `disposed` 标记，卸载后不写状态（第 74-82 行）；
  3. 删除后页码收敛：`lastPage = max(1, ceil((total - uniqueIds.length)/pageSize))`，`targetPage = min(currentPage,lastPage)`，页数变化由 watch 触发刷新并 `await listPromise`（第 148-161 行）。
- `setSearchParams()` 把查询参数合并进 `params` 并重置页码；`delList(ids,multiple,message)` 内置二次确认；`exportList()` 内置导出确认。
- `src/hooks/web/useCrud.ts`（515 行）是更完整的 service 抽象：`service:{create,update,remove}` + `fetchList/refresh/resetSearch/fetchDetail/create/update/remove/reset`，并把 `listLoading/detailLoading/mutationLoading` 分开。

**本项目怎么做**
- `PayDataTable.vue`：纯展示组件，`columns/rows/rowKey/state/loading/total/page/pageSize/selectedKey/searchable/showIndex`；五态由 `PayPageState` 统一渲染；分页交给 `PayTablePager`；**不含任何取数**。
- 取数在各页的 `useList`（`packages/access/src/list-state.ts`）里，页面自己拼 `load/params`。
- 新增 `packages/ui/src/patterns/CrudPage.vue`（前端并发新增）：已有 title/stats 壳与 grid 布局，**但缺 service 层与三态 loading**。

**差距**：本项目"展示组件"与"取数 hook"的切分比 ruoyi 更干净（组件不碰接口），但**页面侧重复了大量「分页 watch、删除后刷新、竞态」代码**；`CrudPage` 只有壳没有数据层，补不上这块。

**建议采纳**：✅ **采纳三条算法（代次防竞态 / scope 作废 / 删除后页码收敛）**，落到 `packages/access/src/list-state.ts` 的 `useList`，**不改 PayDataTable 契约**。✅ **采纳 `useCrud` 的 service 参数化形态**，作为 `CrudPage` 的配套 `useCrudPage` hook；`create/update/remove` 直接复用各页已有 api 函数，不改后端。❌ 不采纳 `setProps/addColumn` 运行时改列（本项目列由页面静态定义，运行时改列会让权限判定不可审计）。

### 2.3 FormCreate / Search

**ruoyi 怎么做**
- `src/components/FormCreate/index.ts` 导出 `useFormCreateDesigner` 与 `useApiSelect`；规则在 `src/components/FormCreate/src/config/use*Rule.ts`（select / dictSelect / uploadFile / uploadImg / editor / area / iframe）。
- `src/components/Search/src/Search.vue`：`schema` 驱动搜索表单，props `isCol / labelWidth / labelPosition / layout('inline'|'bottom') / buttonPosition / showSearch / showReset / expand`；可展开更多条件。

**本项目怎么做**
- `PayQueryForm.vue`：只有 `loading / submitText / resetText`，字段由 slot 传入；`global.css .form-grid` 提供 `repeat(auto-fill,minmax(200px,1fr))`。
- 页面自己写每个 `<label class="field">`，无 schema、无展开/收起。

**差距**：本项目缺「超过 N 个字段自动折叠」能力。诊断实测日志中心有 **10 个筛选字段分两行**，密度高但没有不可用；真正痛点是页签而非筛选区。

**建议采纳**：⚠️ **低优先级采纳「展开/收起」交互**（仅字段 >6 的页面），用纯 CSS + 本地 ref 实现，**不引入 FormCreate 设计器**（动态 schema 会破坏字段与权限判定的静态可审计性）。

### 2.4 DictTag

**ruoyi 怎么做**
- `src/components/DictTag/src/DictTag.vue`（TSX，92 行）。
- props：`type`（必填）、`value`（String/Number/Boolean/Array，必填）、`separator`（默认 `,`）、`gutter`（默认 `5px`）。
- 值归一：number/boolean → `[String(v)]`；string → `split(separator)`；array → `map(String)`。
- 渲染：`getDictOptions(type)` 取选项，`valueArr.includes(dict.value)` 命中则渲染 `ElTag`；`colorType` 为 `primary/default` 时走默认样式；`cssClass` 是 hex 时作为背景色并强制白字；`disableTransitions=true`。
- 显式修复「值为 0 时不渲染」（第 50-53 行）。

**本项目怎么做**
- `PayStatusTag.vue`：`kind + code` → `resolveStatus()` 得 `{code,label,tone}`；软底胶囊 + 6px 圆点 + 文字三通道；V7.1 新增 `is-raw` 兜底（等宽 + 中性灰 + 虚线圆点，5.71:1 / 5.18:1）。
- `packages/shared/src/dict/` 46 类编译期字典 + `resolveDict()`；`dict-admin.ts` 提供 localStorage 覆写。

**差距**
1. ruoyi 支持**多值**（一个字段多个码），本项目只支持单值；
2. ruoyi 支持自定义 hex 背景色，本项目只有 5 个 tone；
3. 但本项目多了「未知码兜底」和「色+文字+形状三通道」，ruoyi 没有 —— **本项目在可访问性上更强**。

**建议采纳**：⚠️ **只采纳多值归一算法**（`number/boolean/string/array → string[]`），若将来出现多值字段；❌ 不采纳自定义 hex 背景（会绕过 V7 语义色绑定，破坏 A8 三通道）。

### 2.5 上传 / 弹窗

**ruoyi 怎么做**
- 上传：`src/components/UploadFile/src/UploadFile.vue`（`modelValue, fileType=['doc','xls','ppt','txt','pdf'], fileSize=5MB, limit=5, autoUpload, drag, isShowTip, disabled, directory`），`useUpload.ts` 统一 httpRequest；另有 `UploadImg/UploadImgs`。
- 弹窗：`src/components/Dialog/src/Dialog.vue`，props `modelValue,title,fullscreen=true,defaultFullscreen=false,width='40%',scroll=false,maxHeight='400px',loading`；全屏时按 `windowHeight - 55 - 60 - (footer?63:0)` 算高度；另有 `ResizeDialog.vue`。

**本项目怎么做**
- `PayDrawer.vue`（实为居中模态）：`open,title,subtitle,width:'sm'|'md'|'lg'|'xl'` = 560/860/1080/1320；三层景深 + 焦点圈定 + Esc；无上传组件。

**差距**：本项目弹窗档位用 px 更可控（V7 景深依赖固定最大宽度）；ruoyi 用百分比 + 全屏，长表单体验更好但会破坏 V7 的"浮层不占满"原则。

**建议采纳**：❌ 不采纳全屏/百分比宽度。✅ **采纳 `maxHeight` + 独立滚动正文**（本项目已有 `max-height:88dvh` + `overflow-y:auto`，等价）。❌ 不引入上传组件（后端冻结，无接口消费）。

---

## 3. 状态管理

### 3.1 dict store：缓存与异步加载

**ruoyi 怎么做**
- `src/store/modules/dict.ts`：`state:{dictMap:Map,isSetDict:boolean}`；`getDictByType(type)` 在 `!isSetDict` 时**触发即忘** `setDictMap()`。
- `setDictMap()` 先读 `sessionStorage[CACHE_KEY.DICT_CACHE]`；未命中才 `getSimpleDictDataList()`，按 `dictType` 分桶成 `{value,label,colorType,cssClass}`，写 store + 缓存，**exp=60 秒**。
- `resetDict()` 删缓存并重新拉全量，供字典管理页保存后调用。
- `src/utils/dict.ts` 提供 `getDictOptions/getIntDictOptions/getStrDictOptions/getBoolDictOptions/getDictObj/getDictLabel` 与 `DICT_TYPE` 枚举；`getDictLabel` 内部用 `ref` 返回值（历史设计，不优雅）。
- 路由守卫 `permission.ts:45-47` 在首次进入时旁路加载字典（不阻塞导航）。

**本项目怎么做**
- `packages/shared/src/dict/`：46 类字典是**编译期常量**（`channel.ts / finance.ts / operations.ts / organization.ts / channel-scene.ts`），`DICTS` 用 `as const satisfies DictRegistry`，`DictKind = keyof typeof DICTS` 保证写错键编译期报错。
- `resolveDict(kind, code)`：空值→`—`；未知码→原样 `raw:true`；永不返回 undefined。`resolveStatus()` 同理。
- `apps/op/src/stores/dict-admin.ts`：可编辑覆盖层，`localStorage['pay-console:dict-overrides:v1']` > 内置常量；按**类型整体覆盖**（不逐条 merge）；自定义类型用 `custom:` 前缀隔离命名空间；`syncToShared()` 调 `setDictOverrides()` 让全站即时生效；`exportCsv()` 做引号/逗号转义。
- 页面顶部明确提示「本地演示数据，正式环境由后端字典服务提供」（诚实声明）。

**差距（本质是模型不同，不是能力高低）**

| 维度 | ruoyi | 本项目 |
|---|---|---|
| 字典来源 | 后端接口（可运营） | 编译期常量 + 本地覆写（后端冻结） |
| 缓存 | sessionStorage 60s TTL | localStorage 永久（直到重置）|
| 类型安全 | 字符串 `dictType`，运行期才知对错 | `DictKind` 编译期校验 |
| 即时生效 | `resetDict()` | `syncToShared()` |
| 跨端一致 | 单端 | 四端共用同一份常量 |

**建议采纳**：✅ **采纳 60s TTL 的"过期重拉"思路**——但本项目无字典接口，改为**覆写版本戳**：`dict-admin.ts` 写入时带 `updatedAt`，其他标签页 `storage` 事件监听到变化即 `initDictOverrides()`，避免多标签页字典不一致。✅ **采纳 `resetDict()` 的显式刷新语义**（本项目已有 `resetOverrides()`，等价）。❌ 不采纳 sessionStorage（会丢掉运营在本机做的覆写）。

### 3.2 permission store：菜单与按钮权限

**ruoyi 怎么做**
- `src/store/modules/user.ts`：`permissions:Set<string>`，`setUserInfoAction()` 从 `/me` 写入，`all_permission='*:*:*'` 为超管通配；同时把 `userInfo.menus` 写入 `CACHE_KEY.ROLE_ROUTERS`。
- `src/store/modules/permission.ts`：`generateRoutes()` 从 `ROLE_ROUTERS` 取菜单 → `generateRoute()`（后端 `component`/`path` 可带 `?`/`#` 参数，用 `splitRoutePath` 解析）→ 追加 404 → `routers = remainingRouter.concat(routerMap)`；`getAddRouters` 用 `flatMultiLevelRoutes(cloneDeep())` 压平多级路由。
- 按钮权限：`src/directives/permission/hasPermi.ts` 的 `v-hasPermi="['system:dict:create']"`，无权限时 `el.parentNode.removeChild(el)`（**直接摘除 DOM**）；配套 `hasRole`；`src/directives/index.ts` 的 `setupAuth(app)` 注册。

**本项目怎么做**
- `packages/access/src/permission.ts`：`createPermissionChecker(permissions)` → `can/canAny/canAll`，用 `Set` + 通配。
- `packages/access/src/auth-store.ts`：`can()` 通过 `session().auth.can(...)` 暴露给页面；`/me` 提供 permissions + menus。
- 页面用法：`const canWrite = auth.can('gov.dict.write') && !readonly`（`DictsView.vue:51`），随后在模板里 `v-if="canWrite"` 逐按钮判定。
- `packages/access/src/menu.ts`：菜单按权限裁剪，`ready:false` 禁用；**明确注释"前端只做展示映射，不据此判断权限"**。
- 本项目**没有** `v-hasPermi` 指令。

**差距**：本项目权限判定逻辑更严谨（区分只读模式、数据域、viewPermissions），但**样板代码多**：每个页面都要 `const canX = auth.can(...)` 再逐按钮 `v-if`。ruoyi 的指令把判定收敛到一行。

**建议采纳**：✅ **采纳按钮级指令**，但**不能照抄 `removeChild`**（破坏 Vue vnode 一致性，条件反复变化会出问题）。正确做法：新增 `v-perm` 指令，内部 `el.hidden = !checker.can(value)` 或插入注释节点占位，并**同时保留 `v-if` 作为服务端权限的硬闸门**；指令只用于视觉降级。属 `packages/access` 职责，需与前端工程师协同。

---

## 4. 页面交互：字典管理逐项拆解

### 4.1 ruoyi 样板

**源码**
- 类型页：`src/views/system/dict/index.vue`（261 行）+ `DictTypeForm.vue`（124 行）
- 数据页：`src/views/system/dict/data/index.vue`（245 行）+ `DictDataForm.vue`（183 行）

**逐项拆解**

| 环节 | ruoyi 实现 |
|---|---|
| 搜索区 | `<ContentWrap>` 内 `<el-form :inline="true" class="-mb-15px" label-width="68px">`；字段 `!w-240px`；**回车即查**（`@keyup.enter="handleQuery"`）；4 个字段（名称/类型/状态/创建时间 daterange） |
| 工具栏 | 与搜索字段同处一个 `<el-form-item>`：搜索、重置、新增、导出、批量删除，全部带 `v-hasPermi`；图标 `ep:search/refresh/plus/download/delete` + `mr-5px` |
| 表格列 | `selection(55px)` + 编号 + 名称 + 类型(300px) + 状态(`DictTag`) + 备注 + 创建时间(180px, `dateFormatter`) + 操作 |
| 操作列 | `link type=primary` 修改 / `<router-link :to="'/dict/type/data/'+type">` 数据（**独立 URL**）/ `link type=danger` 删除 |
| 分页 | `<Pagination v-model:limit v-model:page :total @pagination>`；`page-sizes=[10,20,30,50,100]`；`layout="total,sizes,prev,pager,next,jumper"`；`v-show="total>0"` |
| 新增编辑弹窗 | 独立 `DictTypeForm.vue`，父页只持有 `formRef` 并 `open(type,id)`；`defineExpose({open})` + `emit('success')`；表单内 `formLoading` 同时控制骨架与提交禁用；修改时 `type` 字段 disabled |
| 批量操作 | `@selection-change` → `checkedIds`；批量删除按钮 `:disabled="checkedIds.length===0"` |
| 删除二次确认 | `useMessage().delConfirm()` → `ElMessageBox.confirm(warning)`；`try/catch{}` 吞掉取消；成功后 `message.success(t('common.delSuccess'))` + `await getList()` |
| 导出 | `message.exportConfirm()` 二次确认 + `exportLoading` + `download.excel(data,'字典类型.xls')` |
| 跳转 | 类型 → 数据页是**真路由** `/dict/type/data/:dictType`，数据页 `route.params.dictType` 作初始查询条件 |

### 4.2 本项目怎么做（DictsView.vue，997 行）

- **单页两级结构**：左侧 300px 类型列表（可搜索/新增/编辑/删自定义类型），右侧数据表 —— 对应 ruoyi 的**两个页面**，靠 `activeKind` 联动。
- 搜索：`typeKeyword`（左）/ `dataKeyword + dataStatus`（右），**无回车查询**（本地 computed 即时过滤，无接口所以合理）。
- 工具栏：新增数据 / 导出 CSV / 全部启用 / 全部停用 —— **没有"重置"按钮**（本地过滤可直接清空），**没有批量勾选删除**（改用"全部启用/停用"）。
- 表格：`PayDataTable` + 7 列（排序/标签/键值/颜色/状态/备注/操作），`page-size=50`，**无分页切换**（数据量小，本地过滤）。
- 操作列：编辑 / 启用停用 / 上移 / 下移 / 删除（5 个 `link-button`），危险操作 `is-danger` 类。
- 弹窗：`PayDrawer` 两个（类型表单、数据表单），**父页内联表单而非独立组件**，没有 `defineExpose/emit success` 范式。
- 删除二次确认：`window.confirm()` 三处，文案写得很好（明确"删除后历史数据会退回原始码""只想停用请点停用"）。
- **额外能力**（ruoyi 没有）：实时预览区、改码解锁确认、恢复内置、CSV 转义导出、排序上移下移、顶部"本地演示数据"诚实声明。
- 权限：`canRead/canWrite` 两个布尔 + `v-if`，无指令。

### 4.3 差距与建议

| 环节 | 差距 | 建议采纳 |
|---|---|---|
| 两级结构 vs 两页 | 本项目单页左右分栏，ruoyi 两页 + 独立 URL | ⚠️ 本项目更紧凑但**深链不可达**（无法分享某个字典类型）。建议给 `?type=xxx` query 支持，不改结构 |
| 分页 | 本项目固定 50 条无切换 | ✅ 复用 `PayDataTable` 现有分页，数据超过 50 自动启用（组件已支持 `total/page/pageSize`）|
| 批量勾选 | 本项目只有"全部启停" | ❌ 不采纳逐条勾选（46 类字典每类条目数少，全量启停更合适）|
| 删除确认 | 本项目 `window.confirm` 文案强，但**样式与 V7 不符**（浏览器原生） | ✅ **采纳 `ConfirmDialog.vue`**（已存在，四级形态、危险级 `danger-solid`），把三处 `window.confirm` 换成 L1/L2 确认 |
| 弹窗形态 | 父页内联表单 vs 独立子组件 | ⚠️ 本项目内联更简单但 DictsView 已 **997 行**，建议抽 `DictTypeForm.vue`/`DictDataForm.vue` 独立文件（**本轮前端工程范畴**）|
| 回车查询 | ruoyi 有 | ❌ 本项目本地即时过滤，不需要 |
| 空态 | 本项目有 `dicts-data__empty` 文案 | ✅ 统一走 `PayPageState surface="plain"`（V7 五态）|
| 加载态 | 本项目本地常量无加载 | ❌ 不需要 |

---

## 5. 布局与视觉细节

### 5.1 ContentWrap 的视觉参数

**ruoyi**：`ContentWrap.vue` 第 14 行 `bodyStyle` 默认 `{padding:'10px', overflow:'hidden'}`；第 19 行 `shadow="never"` + `mb-15px`；标题 `text-16px font-700`；`message` tooltip `effect=dark placement=right`，内容 `max-w-200px`。所有视觉值来自 UnoCSS 原子类，**没有独立设计令牌**。

**本项目**：V7 `global.css` 定义 `.glass-card`（`padding` 由 `is-pad-sm/md/lg` 档位控制：12 / 16 / 20px）、`--radius-lg:14px`、`--shadow-1`、标题 15px/600、`.page-header` 20px/650。全部走 CSS 变量，四端可覆写强调色。

**差距**：ruoyi 的原子类方案改一个间距要改所有页面；本项目令牌集中。**本项目架构更优**。唯一可借鉴的是 `message` tooltip 的"说明型提示"层。

**建议采纳**：✅ 采纳「标题旁可挂说明 tooltip」的交互语义，落到 `PageHeader #meta`，不新增组件 props。

### 5.2 弹窗宽度档位

**ruoyi**：`width='40%'`（字符串百分比）+ `fullscreen=true` 可切全屏；高度按窗口算（`windowHeight - 55 - 60 - footer 63`）。

**本项目**：`PayDrawer` 四档 px：sm 560 / md 860 / lg 1080 / xl 1320，`max-height:88dvh`，独立滚动正文，三层景深（scrim 42% + blur3 → shadow-4 + border-invert → L2 底栏）。

**判定**：本项目在景深与焦点管理上明显更强（ruoyi 无 focus trap 描述）。**不采纳** ruoyi 方案。

### 5.3 空态与加载态

**ruoyi**：`v-loading="loading"` 挂在 `el-table` 上（Element Plus 内置遮罩）；空数据由 ElTable 自带 `empty-text`；`DictTag` 空值直接 `return null`。没有统一五态。

**本项目**：`PayPageState` 五态（loading/empty/error/forbidden/readonly）+ `PayEmptyArt` 线稿 + `PayDataTable` 自动据 `state/loading/rows` 切换；V7.1 骨架微光只动 transform。

**判定**：本项目明显更强，**反向输出**：ruoyi 的空态没有成因区分，本项目 `emptyScene` 可区分 `filtered/noData/notOpened/noPermission`。

### 5.4 v-hasPermi 按钮权限指令

**ruoyi**：`src/directives/permission/hasPermi.ts`，用法 `v-hasPermi="['system:dict:create']"`；无权限 `el.parentNode.removeChild(el)`；空数组抛错；`hasPermission()` 支持 `*:*:*` 通配；`setupAuth(app)` 在 main.ts 注册。

**本项目**：无指令；页面 `auth.can()` + `v-if`。

**建议采纳**：✅ 采纳指令形态，但：
1. **不要 `removeChild`**（破坏 Vue vnode，条件变化会残留）；
2. 指令只做**视觉降级**，服务端/路由守卫仍是硬闸门（本项目 `createAuthGuard` 已做）；
3. 落点应为 `packages/access`，新增 `v-perm`，与既有 `auth.can()` 共用 `createPermissionChecker`；
4. 危险操作（删除/停用）即使有权限也要走 `ConfirmDialog`，指令不能替代二次确认。

---

## 6. 给本轮「补齐前端」的落地清单（按优先级）

| P | 事项 | 落点 | 预估 |
|---|---|---|---|
| P0 | 三处 `window.confirm` → `ConfirmDialog`（L1/L2） | `apps/op/src/views/govern/DictsView.vue` | 低 |
| P0 | `useList` 加代次防竞态 + scope 作废 + 删除后页码收敛 | `packages/access/src/list-state.ts` | 中 |
| P1 | `v-perm` 指令（视觉降级，不 removeChild） | `packages/access` + 注册 | 中 |
| P1 | 字典覆写版本戳 + `storage` 事件跨标签页同步 | `apps/op/src/stores/dict-admin.ts` | 低 |
| P1 | `CrudPage` 配套 `useCrudPage` service hook（fetch/create/update/remove + 三态 loading） | `packages/ui/src/patterns` | 中 |
| P2 | DictsView 支持 `?type=` 深链 | `DictsView.vue` | 低 |
| P2 | DictsView 抽两个 Form 子组件（现 997 行） | `apps/op/src/views/govern/dict/` | 中 |
| P2 | 空态统一走 `PayPageState surface="plain"` | `DictsView.vue` | 低 |
| P3 | 页头 `#meta` 加说明 tooltip 语义 | `PageHeader` / 全局类 | 低 |

## 7. 明确不采纳

- FormCreate 设计器（动态 schema 破坏字段与权限静态可审计性，且与"业务行为完全一致"硬约束冲突）；
- 上传组件体系（后端冻结，无接口消费）；
- Dialog 全屏/百分比宽度与 `ResizeDialog`（与 V7 景深和固定版心冲突）；
- 后端动态路由 `addRoute`（与编译期页面注册表 + 100% 可控相悖）；
- SCSS 变量注入（V7 令牌已是原生 CSS 变量）；
- 自定义 hex 状态标签背景（绕过语义色绑定，破坏三通道约束）；
- `getDictLabel` 用 `ref` 返回值的旧写法（照搬会引入无意义响应式）。
