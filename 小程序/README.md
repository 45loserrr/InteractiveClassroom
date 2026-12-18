# 移动互动课堂 · 学生端微信小程序

> 新目录：`D:\移动互动课堂\小程序`（原生微信小程序）
> 网页端只保留教师/管理员；学生端页面已从网页移到本小程序。

## 一、和网页端的关系

| 端 | 目录 | 谁用 | 入口 |
| --- | --- | --- | --- |
| PC 网页端 | `..\代码`（Spring Boot + 原生 HTML/JS） | 教师 / 管理员 | `http://localhost:8081/index.html`（`teacher / 123456`） |
| 学生端小程序 | 本目录 `小程序\` | 学生 | 微信开发者工具导入本目录（`stu01 / 123456`） |
| 后端 | `..\代码`，端口 8081 | 两端共用 | `/api/**` 同一套接口、同一批账号 |

- 学生网页入口已关闭：网页端登录学生账号会提示“学生端已迁移到微信小程序”，不会跳转；
- 数据库 `menu` 表已删除所有 `role='student'` 的网页菜单；教师端“答题批次”仍保留（其页面文件是 `student/batch.html`，属于教师端）；
- 原学生网页 `join/answer/practice/mood/grades.html` 备份在 `..\其他\旧网页学生端(已迁移小程序)\`；
- 网页端仍然保留 `files.html / message.html / profile.html`，供教师使用。

## 二、界面统一

小程序与 PC 网页采用同一套视觉规范：

- 主色：`#1A73E8`（网页侧栏/按钮同款蓝）
- 页面背景：`#F2F2F2`；卡片：`#FFFFFF` + `1px solid #DDDDDD`、6px 圆角
- 文字：#333 / #666 / #888；成功 #2E7D32；错误 #D93025
- 导航栏：#1A73E8 蓝底白字；tabBar 选中 #1A73E8、未选中 #888
- tabBar 图标已重新着色为蓝色/灰色；页面去掉暖橙/米白配色，统一成网页的蓝白风格

## 三、打开方式

1. 确保后端 `..\代码` 正在运行：`http://localhost:8081`（MySQL 3307、库 `classroom` 已初始化）；
2. 打开微信开发者工具 → 导入项目 → 目录选择 `D:\移动互动课堂\小程序`；
3. `appid` 为 `touristappid`，`project.config.json` 已设置 `urlCheck=false`（本机演示允许 http://127.0.0.1:8081）；
4. `utils/config.js` 里 `BASE_URL = 'http://127.0.0.1:8081'`；真机调试改为电脑局域网 IP，并确保手机/电脑同一 Wi-Fi、8081 放行；生产需 HTTPS 合法域名；
5. 登录：`stu01 / 123456`（张三：签到/成绩/消息数据较全）、`stu06 / 123456`（周八：练习/空成绩/交作业）；`stu02~stu05` 也可用；
6. `teacher` 登录小程序会被拒绝（提示使用 PC 网页端）。

> 后端地址、账号、演示数据与网页端共用，不需要单独部署后端。

## 四、页面

| 页面 | 功能 |
| --- | --- |
| `pages/login/login` | 学生账号密码登录、演示账号填充、仅 student 可进、401 回登录 |
| `pages/index/index` | 工作台：当前课堂、签到/未读/待办/作业/成绩摘要、8 个功能入口 |
| `pages/checkin/checkin`（tab） | 输入口令（默认 DEMO01）签到或仅加入课堂、签到统计、签到记录 |
| `pages/homework/homework`（tab） | 作业列表、题干与 A-D 选项、提交、得分/评语、打回重交 |
| `pages/profile/profile`（tab） | 学生资料、当前课堂、学习档案、退出登录 |
| `pages/answer/answer` | 课堂答题（答题 / 我的记录 / 错题本），提交后显示对错、正确答案、解析 |
| `pages/practice/practice` | 在线练习、逐题作答、解析、统计/薄弱题 |
| `pages/grades/grades` | 我的公示成绩、排名、逐题明细 |
| `pages/mood/mood` | 课堂心情（4 种表情 + 理由匿名提交） |
| `pages/files/files` | 课件与附件：列表/筛选/详情/带 token 下载 |
| `pages/messages/messages` | 消息（已读/全部已读/删除）+ 待办（增删改/完成/统计） |

## 五、和后端的接口适配（原 Spring Boot 版）

- 登录：`POST /api/auth/login { username, password }` → `data: { token, id, username, realName, role }`；
- 原后端没有 `/getInfo`；小程序登录直接用登录响应里的学生信息；已存 token 用 `GET /api/checkin/my/stats` 探测是否有效；
- 后续请求头：`token: <token>`（不是 `Authorization: Bearer ...`；原 `AuthInterceptor` 读取 `token`）；
- 所有业务接口：`/api/**`（原网页接口），不是若依版的 `/biz/**`；
- 后端为小程序补了两个字段（不影响原网页）：
  - `GET /api/homework/student/list` 增加 `exerciseId / questionTitle / options`，小程序能直接展示作业题干和 A-D 选项；
  - `POST /api/answer` 增加 `analysis`，课堂答题提交后可显示解析。

## 六、演示提示

- **签到**需要老师先有开放的口令考勤批次：教师网页 →「课堂考勤」→ 新建批次（课堂口令、今天、30/120 分钟）；或直接使用当前已开放批次（如果已运行重置/创建）；
- 当前旧版 `重置演示数据.bat` 会清除考勤批次；重置后请老师在网页端新建一个口令批次，再让学生小程序签到；
- 交作业：`stu06`（周八）没有交过作业，适合演示“选择答案 → 提交 → 自动判分”；
- 在线练习：`stu06` 没有练习记录，适合演示逐题作答；`stu01` 已有成绩/签到/答题记录，适合演示看成绩、记录；
- 微信开发者工具本机已安装但需扫码登录；本目录已做静态脚本校验与 Node 模拟 `wx` 页面运行时验证，尚未在 IDE 里实机渲染。
