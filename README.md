# 移动互动课堂系统（RuoYi-Vue 版）

> 原 18 个模块迁移到 **RuoYi-Vue（若依）脚手架**：后端 Spring Boot + MyBatis + MySQL + Redis，管理端 PC 网页用 RuoYi-Vue3（Vue3 + Element Plus），学生端用原生 **微信小程序**。一套后端、同一批账号、统一的 `/biz/**` 接口。

---

## 1. 端侧与角色分工（按项目照片）

| 角色 | 主要终端 | 负责功能 |
| --- | --- | --- |
| **教师** | PC 网页（RuoYi-Vue3） | 建课、开课堂、导入名单、上传课件、建题库、发题/答题批次、发作业/批改、发起考勤/心情、成绩公示、教学总览、导入导出、自定义报表、竞赛/大屏 |
| **学生** | **微信小程序**（`miniprogram/`） | 签到/入课、课堂答题（含我的记录/错题本）、在线练习、交作业、看成绩、课堂心情、课件与附件、消息与待办、个人中心 |
| **教务管理员** | PC 网页（RuoYi 系统管理） | 课程/课堂/学籍相关基础数据（本演示中由 `teacher` 管理员账号承担） |
| **系统管理员** | PC 网页（RuoYi 系统管理） | 用户、角色、菜单、部门、岗位、字典、参数、通知公告、登录日志、操作日志、在线用户、定时任务、代码生成 |

> 网页端 **只保留教师 / 管理员入口**：学生账号在网页端登录会被提示“学生端请使用微信小程序登录”，学生网页菜单已删除；学生账号登录后仅用于小程序调用 `/biz/**` 接口。
> 仍按之前的 **18 个模块**，没有新增模块，也没有扩展到 46 个模块。小程序覆盖这 18 个模块中学生可用的部分；**“抢答/投票”不在原 18 个模块里，本次没有另开投票、抢答管理模块**；课堂答题用原“答题/练习”，课堂互动用原“课堂心情”。

---

## 2. 技术栈

| 层 | 技术 |
| --- | --- |
| 后端框架 | **RuoYi-Vue 3.9.3（springboot3 分支）**，Spring Boot 3.5.16、JDK 17、Maven |
| 持久层 | RuoYi 自带 MyBatis（`ruoyi-system` 等 XML Mapper）+ `ruoyi-biz` 复用原业务 Mapper（MyBatis-Plus 3.5.18，MyBatis 增强） |
| 数据库 | MySQL 8.0（本机 3307，库 `classroom`） |
| 缓存/会话 | Redis（登录令牌、验证码、在线用户、字典/参数缓存） |
| 认证/权限 | Spring Security + JWT + `@PreAuthorize("@ss.hasPermi('biz:...:access')")` |
| 管理端前端 | RuoYi-Vue3（Vue 3 + Element Plus + Vite，端口 8090，Vite 代理 `/dev-api` → 8081） |
| 学生端 | 原生微信小程序（WXML/WXSS/JS，`miniprogram/`） |
| 接口文档 | Springdoc / Swagger UI：`http://localhost:8081/swagger-ui.html` |
| 导出 | 业务原接口 CSV（可继续改 Excel；详见第 10 节“已知限制”） |

---

## 3. 目录结构

```text
D:\移动互动课堂\
├─ ruoyi-admin\           RuoYi Web 入口（8081）
├─ ruoyi-common\          RuoYi 通用工具
├─ ruoyi-framework\       安全、Redis、数据源、MyBatis 配置
├─ ruoyi-system\          RuoYi 系统管理（用户/角色/菜单/日志等）
├─ ruoyi-generator\       若依代码生成器（系统工具 → 代码生成）
├─ ruoyi-quartz\          若依定时任务
├─ ruoyi-biz\             原 18 个模块的业务后端（包名仍 com.classroom，尽量不改旧代码）
├─ ruoyi-ui\              RuoYi-Vue3 管理端 / 教师端
│  ├─ src\views\biz\      18 个模块的 Element Plus 页面
│  ├─ src\utils\biz.js    /biz 请求、下载、上传、打印工具
│  └─ public\legacy\      旧原生页面备份（不参与运行，仅参考）
├─ miniprogram\           微信小程序（学生端）
│  ├─ pages\login|index|checkin|homework|grades|answer|practice|mood|files|messages|profile
│  ├─ utils\              config/request/api/session/auth/format/download
│  ├─ images\             tabBar 图标
│  └─ tests\              static-check.js、api-smoke.js 等（Node 自测，不进小程序包）
├─ sql\
│  ├─ ry_20261117.sql                若依系统表 + 默认数据（官方）
│  ├─ ruoyi-biz.sql                  业务 24 表结构 + 演示数据基线
│  ├─ ruoyi-classroom-seed.sql       教师/学生账号、角色、教学管理菜单
│  ├─ ruoyi-mobile-split.sql         网页/小程序账号权限拆分（学生隐藏权限）
│  ├─ ruoyi-demo-extra.sql           重置后自动开一个今天的口令考勤批次（用于小程序签到）
│  └─ legacy\                        旧版 V1~V10 SQL（历史参考）
├─ docs\                  API_CONTRACT.md / MODULE_FLOW.md 等（旧文档，按需参考）
├─ uploads\               课件/附件上传目录
├─ 演示素材\               演示 CSV / 课件
├─ 启动数据库.bat / 启动后端.bat / 启动网页端.bat / 启动演示环境.bat
├─ 重置演示数据.bat        一键恢复 RuoYi 演示数据
└─ README.md
```

---

## 4. 启动（按顺序）

### 4.1 环境

- JDK 17、Maven 3.9+、Node.js 20+、MySQL 8（本机 3307）
- Redis：本机已安装 `Redis` 服务（`net start Redis`）；`C:\Program Files\Redis\redis-cli.exe ping` 返回 `PONG`
- 微信开发者工具：本机已安装（开始菜单“微信开发者工具”）；用于打开 `miniprogram/`

### 4.2 启动步骤

```powershell
# 1. MySQL（若没有运行）
.\启动数据库.bat

# 2. Redis
net start Redis

# 3. 后端 8081（已打包）
.\启动后端.bat
# 或：java -jar ruoyi-admin\target\ruoyi-admin.jar --server.port=8081

# 4. 管理端/教师端 8090
.\启动网页端.bat
# 或：cd ruoyi-ui; npm run dev

# 5. 一键（会新开两个窗口启动后端 + 网页端）
.\启动演示环境.bat
```

- 管理端/教师端：**http://localhost:8090**（`teacher / 123456`）
- 后端：http://localhost:8081；Swagger：http://localhost:8081/swagger-ui.html
- 首次拉代码后需 `mvn -DskipTests package` 和 `cd ruoyi-ui; npm install`（本机已执行）。
- 如果 8081 被占用：先确认旧后端进程已结束；8090 被占用：修改 `ruoyi-ui/vite.config.js` 的 `server.port`。

### 4.3 重置演示数据

```powershell
.\重置演示数据.bat
# 自动执行：ry_20261117.sql → ruoyi-biz.sql → ruoyi-classroom-seed.sql → ruoyi-mobile-split.sql → ruoyi-demo-extra.sql
```

重置后：

- 3 个课堂（软件工程 DEMO01、数据结构 DS2026、数据库原理 DB2026）
- 6 个学生（stu01~stu06，绑 sys_user 2~7）；教师 teacher 为 sys_user 1（若依超级管理员）
- 10 道题、38 条答题、2 份作业、2 支队伍、1 个心情批次、1 个文件、1 个导入任务
- 自动为课堂 1 创建 **今天、口令开放 120 分钟** 的考勤批次（供小程序“签到”直接演示）
- 登录日志、Redis 旧会话不会自动清；如需彻底清会话：`redis-cli FLUSHDB`（随后重新登录）

### 4.4 微信小程序启动

1. 打开微信开发者工具 → 导入项目 → 目录选 `D:\移动互动课堂\miniprogram`；
2. 项目配置里 `appid` 为 `touristappid`（游客模式）；如需真实 AppID 请替换；
3. 本机演示：`project.config.json` 已设置 `setting.urlCheck=false`，`BASE_URL` 在 `miniprogram/utils/config.js` 中，默认 `http://127.0.0.1:8081`；
4. 真机调试：将 `BASE_URL` 改为电脑局域网 IP（如 `http://192.168.x.x:8081`），手机与电脑同一 Wi-Fi，防火墙放行 8081；生产环境需 HTTPS 且配置微信公众平台合法域名；
5. 登录页演示账号：`stu01 / 123456`（张三，有成绩、有签到记录、有作业）、`stu06 / 123456`（周八，练习/答题演示）；
6. 小程序 **仅允许 student 角色**；用 `teacher` 登录会提示“仅学生账号可使用学生端小程序”。

> 说明：当前小程序用 **RuoYi 账号密码登录**（`POST /login` + `GET /getInfo`），不是 `wx.login` 的 openid 静默登录；因为本项目没有可用的小程序 AppID/Secret。账号绑定/扫码登录等可在拿到 AppID 后扩展。

---

## 5. 演示账号

| 账号 | 密码 | 角色/身份 | 使用端 | 说明 |
| --- | --- | --- | --- | --- |
| `teacher` | `123456` | 若依超级管理员（`admin`），业务上是王老师 | PC 网页 | 教师端 + 系统管理（用户/角色/菜单/日志等） |
| `stu01` | `123456` | 学生（student），张三 | 微信小程序 | 签到记录、成绩（10/15，第1）、全部作业已交；适合签到/成绩演示 |
| `stu02` | `123456` | 学生，李四 | 微信小程序 | 有成绩（0/15，第2） |
| `stu03` | `123456` | 学生，王五 | 微信小程序 | 作业 2 未交，适合“交作业”演示 |
| `stu04` | `123456` | 学生，赵六 | 微信小程序 | 有签到/答题记录 |
| `stu05` | `123456` | 学生，孙七 | 微信小程序 | 作业 1 待批改 |
| `stu06` | `123456` | 学生，周八 | 微信小程序 | 无成绩、作业未交、练习适合演示；适合“在线练习/课堂答题/交作业” |

> `teacher` 在若依里是 user_id=1 的超级管理员；原业务表 `teacher_id=1`、`student_id=2~7` 保持不变；`user` 表已改为 `sys_user` 的兼容视图，旧 SQL 的 `JOIN user` 继续可用。
> 学生角色没有网页菜单；网页登录学生账号会被拦截并提示使用小程序。

---

## 6. 18 个模块与页面

| # | 模块 | 网页端（教师/管理员） | 小程序学生端 |
| --- | --- | --- | --- |
| 2 | 课堂开设与课堂列表 | `/teaching/classroom` 建课、改课、结课/重开、点名册、统计、导出打印 | 首页/签到读取当前课堂 |
| 3 | 课堂成员与名单导入 | `/teaching/members` 成员 CRUD、来源/学号筛选、CSV 导入、打印 | 签到页“仅加入课堂” |
| 7 | 签到考勤与签到墙 | `/teaching/attendance` 批次、记录、补签/改状态、签到墙、统计、导出打印 | `/pages/checkin` 签到 + 记录 + 统计 |
| 9 | 课堂心情反馈 | `/teaching/mood` 批次 CRUD、表情墙、详情、导出、统计 | `/pages/mood` 当前批次提交 |
| 10 | 课堂答题批次与出题 | `/teaching/batch` 选题建批次、改题、开始/结束、删除、导出、统计 | `/pages/answer` 课堂答题（含我的记录、错题本） |
| 11 | 答题监控与批改 | `/teaching/review` 答卷筛选、雷同提示、改判+评语、统计、详情 | — |
| 12 | 答题分析与成绩公示 | `/teaching/grade` 批次查询、分布/逐题、公示设置/撤回、导出打印 | `/pages/grades` 我的公示成绩 |
| 21 | 题库管理 | `/teaching/exercise` 发题/编辑/删除、筛选、复制、导出（学生版/答案版）、打印、统计 | `/pages/answer` 通过 `/biz/exercise/list` 取题 |
| 22 | 在线练习 | `/teaching/practice` 练习列表、新建、导入题目、编辑、统计 | `/pages/practice` 练习作答 + 统计 |
| 26 | 作业发布与批改 | `/teaching/homework` 发布、延长期限、关闭/重开、详情批改/打回、统计、导出打印 | `/pages/homework` 作业列表、选 A-D 提交、得分/评语 |
| 28 | 学科竞赛与大屏 | `/teaching/competition` 队伍 CRUD、导出；`/teaching/screen` 课堂大屏（3 秒轮询、切题、解析、主题、全屏） | — |
| 30 | 教学数据总览与学情分析 | `/teaching/dashboard` KPI、预警、趋势、选项分布、逐题正确率、学生画像、导出 | 首页部分统计 |
| 31/46 | 账号登录安全 / 系统管理与权限底座 | RuoYi 内置：用户、角色、菜单、部门、岗位、字典、参数、通知公告、登录日志、操作日志、在线用户、个人中心；`/teaching` 各页 | 小程序登录（student 角色）；个人中心 |
| 35 | 消息通知与待办 | `/teaching/messages` 消息/待办 | `/pages/messages` 消息 + 待办 |
| 36 | 附件与文件存储 | `/teaching/files` 上传、详情、改可见范围、删除、引用题目、下载、统计、导出/打印 | `/pages/files` 课件列表、详情、下载/预览 |
| 37 | 导入导出中心 | `/teaching/import` 模板、上传校验、任务、回执、失败明细、打印 | — |
| 38 | 自定义报表与查询 | `/teaching/customreport` 类型/字段/关键词/排序、查询、导出、打印、访问统计；`/teaching/report` 数据导出 | — |

其他管理端页面：`/index` 首页；`/system/*`（RuoYi 用户/角色/菜单等）；`/monitor/*`（登录日志/在线用户/操作日志等）；`/user` 个人中心。

> 说明：RuoYi 内置还提供通知公告、字典、参数、部门、岗位、定时任务、代码生成等系统能力（比原 18 模块更多），属于脚手架自带能力，不算新增业务模块。

---

## 7. RuoYi 改造说明

1. **后端**：直接采用官方 RuoYi-Vue `springboot3` 分支（Spring Boot 3.5.16、JDK17、Spring Security、JWT、Redis、Druid、PageHelper、Springdoc）；`ruoyi-biz` 模块中保留原 `com.classroom` 业务代码（Controller/Service/Mapper/Entity），只做如下适配：
   - `@RequestMapping` 由 `/api/...` 改为 `/biz/...`；
   - 每个业务 Controller 增加 `@PreAuthorize("@ss.hasPermi('biz:<模块>:access')")`；
   - `AuthUtil` 从若依 `SecurityUtils.getLoginUser()` 取当前用户，`teacher`（user_id=1 / admin）映射为 `teacher`，其余学生为 `student`；原 `AuthInterceptor`、`LoginSessionRegistry` 内存会话不再使用；
   - 原 `UserMapper` 等的 `user` 表：数据库用 `sys_user` 的兼容视图 `user`（id/username/password/role/status/real_name），业务 SQL 不改；
   - MyBatis-Plus 3.5.18 与 RuoYi 的 MyBatis XML 共存：自定义 `MyBatisConfig` 使用 `MybatisSqlSessionFactoryBean`；修复 MP `selectOne` 自动 LIMIT 与原 `.last("LIMIT 1")` 冲突的问题；
   - 旧 `AuthController`、`AdminController`、`MenuController` 不再使用，登录/用户/角色/菜单/日志/在线全部用 RuoYi 内置（模块 31/46）。
2. **前端**：`ruoyi-ui` 为官方 RuoYi-Vue3，增加 18 个 `src/views/biz/**` 页面；`src/utils/biz.js` 统一 `/biz` 请求、下载、上传、打印；菜单由 `sys_menu` 动态生成，教师 `teacher` 管理员看到“教学管理 / 系统管理 / 系统监控 / 系统工具”。
3. **代码生成 / 菜单管理**：RuoYi 自带 `ruoyi-generator` 与“系统工具 → 代码生成”保留可用；菜单管理在“系统管理 → 菜单管理”，教学管理 18 个菜单、学生隐藏权限均已入库（`sql/ruoyi-classroom-seed.sql` + `ruoyi-mobile-split.sql`）。
4. **学生端从网页拆出**：删除学生端网页菜单（3000~3199），学生角色只留 11 条隐藏接口权限（`menu_type='F'`，不出现在网页菜单）；学生通过微信小程序调用同一套 `/biz` 接口。
5. **Redis**：若依的 JWT 会话、验证码、在线用户、字典缓存等均已接入；本机 Redis 是 Windows 服务。

---

## 8. 小程序页面

| 页面 | 路径 | 对应模块 | 主要功能 |
| --- | --- | --- | --- |
| 登录 | `pages/login/login` | 31 | 学号/账号 + 密码登录，演示账号一键填充，仅 student 可进 |
| 首页 | `pages/index/index`（tab） | 30/7/26 | 当前课堂、签到/未读/待办/作业/成绩摘要、8 个功能入口 |
| 签到 | `pages/checkin/checkin`（tab） | 7/3 | 输入口令（默认 DEMO01）签到或仅加入课堂，记录、统计、当前课堂 |
| 作业 | `pages/homework/homework`（tab） | 26 | 作业列表（当前/全部）、题干与 A-D 选项、截止/迟交、提交、得分/评语/打回重交 |
| 我的 | `pages/profile/profile`（tab） | 31/46 | 学生信息、当前课堂、演示账号、退出登录 |
| 课堂答题 | `pages/answer/answer` | 10/21 | 当前课堂题目、作答、对错/解析、我的记录、错题本 |
| 在线练习 | `pages/practice/practice` | 22 | 练习列表、逐题作答、解析、阶段统计/薄弱题 |
| 我的成绩 | `pages/grades/grades` | 12 | 已公示成绩、排名、逐题明细、公示截止时间 |
| 课堂心情 | `pages/mood/mood` | 9 | 当前进行中的心情批次、选表情+理由、匿名提交 |
| 课件与附件 | `pages/files/files` | 36 | 当前课堂可见文件、搜索/类型筛选、详情、下载/预览 |
| 消息与待办 | `pages/messages/messages` | 35 | 消息已读/全部已读/删除；待办新增/完成/删除/统计 |
| 通用 | `utils/*` | — | `request.js`（Bearer token、401 回登录、错误提示）、`api.js`、`session.js`、`format.js`、`download.js` |

小程序自测（无开发者工具时）：

```powershell
cd miniprogram
node tests\static-check.js   # 静态检查：JS 语法 / JSON / 页面 / WXML 标签与事件 / WXSS
node tests\api-smoke.js      # 真实后端只读接口冒烟（需要后端 + Redis + MySQL 运行）
node tests\runtime-smoke.js  # Node 模拟 wx 运行时：全部 11 页真实读取 + 写操作 mock（121 项）
node tests\write-smoke.js    # 真实待办创建→完成→校验→删除自清理（8 项）
```

> 说明：本机虽然安装了微信开发者工具，但需要扫码登录/开启服务端口，本次未能在 IDE 里完成编译预览；已完成静态检查、真实接口冒烟和 Node 模拟 `wx` 页面运行时检查。你可在已登录的微信开发者工具中导入 `miniprogram/` 查看实际界面。

---

## 9. 接口与权限

- 统一前缀：`/biz/**`（业务） + RuoYi 自带 `/system/**`、`/monitor/**`、`/tool/**`；
- 业务返回：原 `{ code: 200, msg, data }`；RuoYi 自带接口返回 `{ code, msg, data/rows/total }`；
- 角色权限：`teacher`（admin）拥有全部；学生角色 11 条 `biz:*:access`（见 `ruoyi-mobile-split.sql`）；学生没有网页菜单；
- 教师接口内部仍有 `AuthUtil.requireTeacher` 二次校验（如发布作业、发起心情等）；学生即使知道接口也不能调用教师写操作；
- Swagger：`/swagger-ui.html`；`/v3/api-docs` 已包含 106 个 `/biz` 路径；
- 关键业务接口见 `ruoyi-biz/src/main/java/com/classroom/controller/*.java` 类头注释（原项目 API 说明仍适用，只是 `/api` 改为 `/biz`）。

---

## 10. 已知限制 / 与 HTML 46 模块要求的口径

本次只做原 18 个模块 + 端侧拆分，**没有**扩展到 HTML 的 46 个模块 / 19 个 P0 模块，也未新增投票/抢答/论坛/考试链等模块（用户明确“还是之前 18 个功能”）。因此：

- 18 个模块的“认领列”与 HTML 的十列验收标准并未逐条对齐；部分模块原实现缺少导出/打印/统计/详情；
- 导出接口多数仍为 **CSV**（不是 HTML 要求的 Excel）；如需按 HTML 验收需改 Excel；
- 原业务控制器继续返回 `{code,msg,data}`，未统一改成若依 `AjaxResult`/`TableDataInfo`；分页多为前端分页或原接口参数，不是全部 `startPage()/getDataTable()/toAjax()`；
- 微信小程序使用账号密码登录，不是微信 openid 绑定/扫码登录（无 AppID/Secret）；学生端页面没有抢答/投票；
- 教师端页面以原 18 模块旧功能为准；旧版网页学生页（`public/legacy`）仅备份，不再作为入口；
- 演示数据部分表少于 HTML 要求的 20 条/表（3 课堂、6 学生、10 题等为原演示基线）；
- 周报、旧演示脚本 `演示流程-全部功能.md` 与当前 RuoYi 版不完全一致，演示以本 README 和当前页面为准；
- 原项目 README/旧 docs 仅保留在 `docs/` 作历史参考；`sql/legacy` 为旧 SQL。

---

## 11. 本次改造的验证记录

- 后端：`mvn -q -DskipTests package` 通过；RuoYi 启动后 `/login`、`/getInfo`、`/getRouters` 正常；教师路由 = 系统管理/教学管理/系统监控/系统工具（无学生菜单）；学生 `/getRouters` 为空，`/getInfo` 返回 11 条 `biz:*:access`；
- 业务 API：教师端各页面真实接口、学生 32 项只读冒烟（`miniprogram/tests/api-smoke.js`）通过；签到、作业提交、课堂答题、练习作答、心情提交均实测成功；学生答题提交已返回 `analysis` 解析字段；
- Web UI：18 个 `/teaching/*` 页面 Playwright 冒烟无 console/pageerror；登录（teacher 成功、stu01 被提示走小程序）通过；
- 小程序：11 个页面 JS/JSON 静态检查通过（`static-check.js`）；真实接口冒烟 32/32、页面运行时 121/121、真实写入自清理 8/8 通过；
- 未完成：微信开发者工具内实际渲染预览（需用户扫码登录）、Excel 导出、HTML 46 模块全量补齐。
