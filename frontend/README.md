# 移动互动课堂前端

Vue 3 + Vite + Vue Router（hash 模式）+ Element Plus + axios。

## 命令

```bash
npm install
npm run dev
npm run build
npm run preview
```

开发地址为 `http://127.0.0.1:5173/#/login`，`/api` 由 Vite 代理到 `http://127.0.0.1:8081`。`npm run build` 输出到 `dist/`，资源使用相对路径（`base: './'`），可放到任意静态目录。

项目使用 Node 20 验证。Element Plus 固定为 2.13.2，构建使用 terser 压缩，避免 Node 20 下 esbuild 临时文件清理失败。

## 路由

- `src/pages/**/*.vue` 由 `import.meta.glob` 自动注册，文件相对路径就是路由：`src/pages/teacher/home.vue` → `/teacher/home`，`src/pages/screen/index.vue` → `/screen/index`。
- `/login` 指向 `src/views/Login.vue`；`/` 有 token 时去 `/teacher/home`，否则去 `/login`。
- 没有匹配页面时显示 `src/views/Missing.vue`，仍保留侧栏。
- 新增普通页面后无需改路由文件。普通页面请自带 `<div class="container">…</div>` 根节点，不要自己渲染 `.navbar`、用户名或退出按钮。
- `src/pages/screen/**` 自动使用无侧栏的全屏布局，页面自己负责旧大屏的全屏样式和背景。

## 页面与样式

- 旧 `common.css` 已复制到 `src/assets/common.css`（去掉了注释），全局生效。继续使用 `.container`、`.page-title`、`.page-desc`、`.card`、`.grid`、`.form-row`、`.input`、`.btn`、`.btn-primary`、`.btn-block`、`.notice`、`.muted`、`.tag`、`.table`、`.center-page`、`.login-card` 等旧类即可保持旧外观。
- Element Plus 已全局注册并引入中文语言包，主色、字体和圆角在 `src/assets/element.css` 中映射为旧蓝白风。图标包 `@element-plus/icons-vue` 已安装，可按需 import。
- 代码中不写注释。

## 侧栏、登录与存储

- `src/layout/AppLayout.vue` 挂载时用 token 请求 `GET /api/menu/tree`，按返回顺序显示菜单。菜单路径映射：去 `.html`；`/teacher/` → `/teacher/home`；`/screen/` → `/screen/index`；`/report/` → `/report/index`。当前路由与映射后的菜单路径相同即高亮。
- 大屏菜单会沿用旧逻辑，把 `localStorage.classroomId` 作为 `classroomId` 查询参数带上。
- 底部显示 `realName`（没有则 role/未登录）和退出。退出会请求 `/api/auth/logout`、清理 `token`、`role`、`realName`、`userId` 以及所有 `classroom*` 键，然后进入 `/login`。
- 登录调用 `POST /api/auth/login`，成功且角色为 `teacher` 时保存 `token`、`role`、`realName`、`userId`；学生账号会提示使用微信小程序，不保留登录态。

## 接口调用

```js
import { get, post, put, del, download } from '@/api/http'

const res = await get('/api/classroom/list', { page: 1, size: 20 })
const detail = await post('/api/example', { id: res.data.id })
await put('/api/example', { id: 1, name: '新名称' })
await del('/api/example', { id: 1 })
await download('/api/report/export?classroomId=1', '课堂报表.csv')
```

- `get(url, params)` 的第二个参数是查询参数对象，也可以直接把参数拼在 url 上。`post/put` 的第二个参数是 JSON 请求体，`del` 的第二个参数是请求体。
- 响应返回 `{ code, msg, data }`；`code !== 200` 时已用 `ElMessage` 提示并 reject `Error(msg)`，页面按需 `try/catch` 即可，不要重复提示。
- 401 会清理本地登录态并回到 `/login`。请求头自动携带 `token`。
- `download(path, filename?)` 使用 fetch 携带 token 下载二进制文件，自动识别 `Content-Disposition` 中的文件名；未传文件名且响应头也没有时使用路径最后一段。
- 其他旧 `common.js` 能力：`@/utils/auth` 提供 `getToken`、`getLoginUser`、`saveLoginUser`、`clearAuth`、`goToLogin`、`logout`；`@/utils/format` 提供 `escapeHtml`、`formatDateTime`、`formatDate`。
