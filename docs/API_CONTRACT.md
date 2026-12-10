# 移动互动课堂 · 接口契约

> **因为大家各写各的，接口入参出参必须按照以下格式来，谁改字段名谁负责请全组喝奶茶。**
>
> 这份文档就是前后端之间的“合同”。写代码前先看，改代码前先改这里，改完在群里说一声。
>
> 模块之间怎么配合、每个人要写到什么程度，看 [MODULE_FLOW.md](MODULE_FLOW.md)。

## 0. 三句话记住全部规则

1. 后端永远返回 `{ code, msg, data }`，前端只认 `code === 200`。
2. 登录后每个请求都要带请求头 `token`，前端统一用 `myFetch`，它已经自动带了。
3. JSON 字段一律**小驼峰**（`classroomId`、`realName`），数据库字段是**下划线**（`classroom_id`、`real_name`），MyBatis-Plus 自动转换，不要手写映射。

---

## 1. 统一返回格式

所有 `/api/**` 接口（除了导出 CSV）都返回这个结构：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {}
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| code | number | 200 成功；400 业务失败；401 没登录；500 服务器错误 |
| msg | string | 给用户看的提示，前端可以直接 alert |
| data | 任意 | 成功时的数据；可以是对象、数组，也可以为 null |

**成功（有数据）**

```json
{
  "code": 200,
  "msg": "成功",
  "data": { "id": 1, "name": "软件工程" }
}
```

**成功（没有数据）**

```json
{
  "code": 200,
  "msg": "注册成功",
  "data": null
}
```

**业务失败**

```json
{
  "code": 400,
  "msg": "用户名已存在，换一个吧",
  "data": null
}
```

> 注意：HTTP 状态码一律是 200，业务成功失败只看 `code`。只有拦截器发现没带 token 时返回 `{"code":401,"msg":"请先登录","data":null}`。

---

## 2. 登录状态怎么传

### 2.1 请求头

```
token: 3f2a9c1d8b7e4f6a9c0d1e2f3a4b5c6d
```

- Token 是登录接口返回的一串 UUID（去掉横杠，32 位）。
- 前端存在 `localStorage`，`js/common.js` 的 `myFetch` 自动读取并放进请求头。
- **不要**放 URL 参数里，也**不要**用 Cookie。

### 2.2 前端 localStorage 约定

| key | 值 | 什么时候写 |
| --- | --- | --- |
| token | 登录返回的 token | 登录成功后 |
| role | `teacher` / `student` | 登录成功后 |
| realName | 姓名 | 登录成功后 |
| userId | 用户 id（数字） | 登录成功后 |
| classroomId | 当前课堂 id（数字） | M2 建课后 / M1 签到后 |
| classroomCode | 当前课堂口令 | M2 建课后 / M1 签到后 |
| classroomName | 当前课堂名称 | M2 建课后 / M1 签到后 |

退出登录时 `common.js` 会把这些一起清掉。

### 2.3 没登录会怎样

任何 `/api/**`（除 `/api/auth/**`）没带 token，都会收到：

```json
{ "code": 401, "msg": "请先登录", "data": null }
```

`myFetch` 会自动清空 localStorage 并跳回 `/index.html`（登录页）。

### 2.4 页面入口

| 页面 | 路径 | 负责人 |
| --- | --- | --- |
| 登录 | `/index.html` | PM |
| 注册 | `/register.html` | PM |
| 教师端（建课） | `/teacher/` | M2 |
| 教师发题 | `/teacher/publish.html` | M2 |
| 学生端（签到） | `/student/` | M1 |
| 学生答题 | `/student/answer.html` | M4 |
| 课堂大屏 | `/screen/` | M5 |
| 数据导出 | `/report/` | M3 |

登录成功后：老师跳 `/teacher/`，学生跳 `/student/`。

---

## 3. 接口总表

| 模块 | 方法 | 路径 | 负责人 | 状态 |
| --- | --- | --- | --- | --- |
| 登录 | POST | `/api/auth/login` | PM | ✅ 已完成 |
| 注册 | POST | `/api/auth/register` | PM | ✅ 已完成 |
| 建课 | POST | `/api/classroom` | M2 | ⬜ 待开发 |
| 课堂列表 | GET | `/api/classroom/list` | M2 | ⬜ 待开发 |
| 按口令查课堂 | GET | `/api/classroom/byCode` | M2 | ⬜ 待开发 |
| 签到 | POST | `/api/checkin` | M1 | ✅ 已实现 |
| 签到列表 | GET | `/api/checkin/list` | M1 | ✅ 已实现 |
| 我的签到记录 | GET | `/api/checkin/my` | M1 | ✅ 已实现 |
| 我的签到统计 | GET | `/api/checkin/my/stats` | M1 | ✅ 已实现 |
| 考勤与签到墙 | GET/POST/PUT/DELETE | `/api/attendance/**` | 于文博 | ✅ 已实现 |
| 课堂成员与名单 | GET/POST/PUT/DELETE | `/api/member/**` | 于文博 | ✅ 已实现 |
| 附件与文件存储 | GET/POST/PUT/DELETE | `/api/file/**` | 于文博 | ✅ 已实现 |
| 发布题目 | POST | `/api/exercise` | M2 | ⬜ 待开发 |
| 题目列表 | GET | `/api/exercise/list` | M2 | ⬜ 待开发 |
| 提交答案 | POST | `/api/answer` | M4 | ⬜ 待开发 |
| 大屏统计 | GET | `/api/screen/stats` | M5 | ⬜ 待开发 |
| 导出报表 | GET | `/api/report/export` | M3 | ⬜ 待开发 |

> 状态改成 ✅ 之前，请自己用浏览器或 Postman 调通，并把示例贴回本文档。

---

## 4. 每个接口的详细定义

### 4.1 登录（已完成）

`POST /api/auth/login`

**请求**

```json
{
  "username": "stu01",
  "password": "123456"
}
```

**成功返回**

```json
{
  "code": 200,
  "msg": "登录成功",
  "data": {
    "token": "3f2a9c1d8b7e4f6a9c0d1e2f3a4b5c6d",
    "id": 2,
    "username": "stu01",
    "role": "student",
    "realName": "张三"
  }
}
```

**失败返回**

```json
{ "code": 400, "msg": "账号或密码错误", "data": null }
```

---

### 4.2 注册（已完成）

`POST /api/auth/register`

**请求**

```json
{
  "username": "stu04",
  "password": "123456",
  "realName": "赵六",
  "role": "student"
}
```

- `role` 只能是 `teacher` 或 `student`，不传默认 `student`。
- `realName` 不传就用账号名。
- 账号重复会返回 400。

**成功返回**

```json
{ "code": 200, "msg": "注册成功", "data": null }
```

---

### 4.3 建课（M2）

`POST /api/classroom`

**请求**

```json
{
  "name": "软件工程",
  "teacherId": 1
}
```

- `teacherId` 从 localStorage 的 `userId` 拿，不要让学生手填。
- 后端生成一个 6 位课堂口令 `code`（大写字母 + 数字），学生凭它签到。

**成功返回**

```json
{
  "code": 200,
  "msg": "创建成功",
  "data": {
    "id": 1,
    "code": "A1B2C3",
    "name": "软件工程",
    "teacherId": 1,
    "teacherName": "王老师"
  }
}
```

> 返回的 `id` 和 `code` 是后面所有模块的入口：M1 用 code 找课堂，M4/M5/M3 用 id 查数据。

---

### 4.4 查课堂列表（M2）

`GET /api/classroom/list`

| 参数 | 位置 | 必填 | 说明 |
| --- | --- | --- | --- |
| teacherId | query | 否 | 传了就只查这个老师建的课；不传查全部 |

**返回**

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 1,
      "code": "A1B2C3",
      "name": "软件工程",
      "teacherId": 1,
      "teacherName": "王老师"
    }
  ]
}
```

- `data` 直接是数组，不要再包一层 `{ "list": [...] }`。
- `teacherName` 是联表查出来的额外字段，数据库 `classroom` 表里没有，没关系。

---

### 4.5 按口令查课堂（M2）

`GET /api/classroom/byCode?code=A1B2C3`

学生签到前先用口令找到课堂。

**返回**：和 4.3 的单个对象一样，`data` 是一个对象；查不到返回 400。

> M1 的学生签到页先调这个接口，拿到课堂 id 再去签到。

```json
{
  "code": 200,
  "msg": "成功",
  "data": { "id": 1, "code": "A1B2C3", "name": "软件工程", "teacherId": 1, "teacherName": "王老师" }
}
```

---

### 4.6 签到（M1）

`POST /api/checkin`

**请求**

```json
{
  "code": "DEMO01"
}
```

- 学生身份来自服务端登录会话。可带 `classroomId` 校验口令所属课堂。
- 课堂使用考勤批次后，只有在有效的口令批次内可以自助签到。同一学生在同批次重复签到返回业务码 400。
- 无批次的课堂沿用课堂级签到；同一学生每课堂保存一条首次签到供旧版页面读取。

**成功返回**

```json
{
  "code": 200,
  "msg": "签到成功",
  "data": {
    "id": 10,
    "classroomId": 1,
    "classroomName": "软件工程",
    "classroomCode": "DEMO01",
    "studentId": 2,
    "studentName": "张三",
    "createTime": "2026-11-19 18:30:00",
    "batchId": 3
  }
}
```

**重复签到**

```json
{ "code": 400, "msg": "你已经签到过了", "data": null }
```

> 签到成功后，M1 要把 `classroomId`、`classroomCode`、`classroomName` 存到 localStorage，M4 的答题页要用。

---

### 4.7 签到列表（M1）

`GET /api/checkin/list?classroomId=1`

老师看谁签到了，大屏和报表也会用。

需使用课堂所属老师的会话。

**返回**

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 10,
      "classroomId": 1,
      "studentId": 2,
      "studentName": "张三",
      "createTime": "2026-11-19 18:30:00"
    }
  ]
}
```

---

### 4.7.1 我的签到记录（M1）

`GET /api/checkin/my`

- 返回登录学生的首次课堂签到。每个课堂最多一条记录。
- 按签到时间倒序返回。同一秒的记录按签到 ID 倒序排列。
- 没有签到记录时，`data` 返回空数组。课堂不存在时，`classroomName` 为 `null`。

**返回**

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "classroomId": 1,
      "classroomName": "软件工程",
      "createTime": "2026-11-19 18:30:00"
    }
  ]
}
```

`GET /api/checkin/my/stats` 返回 `{ total, monthCount, lastTime, lastClassroomName }`，
按课堂首次签到统计，总量及当月数量以北京时间计算。

---

### 4.8 发布题目（M2）

`POST /api/exercise`

**请求**

```json
{
  "classroomId": 1,
  "title": "HTTP 协议默认端口是？",
  "options": "A.80|B.443|C.8080|D.3306",
  "answer": "A"
}
```

- `options` 就存一个字符串，选项之间用竖线 `|` 分隔，前端 `split('|')` 拆开。
- `answer` 只能是 `A`、`B`、`C`、`D` 之一。

**成功返回**

```json
{
  "code": 200,
  "msg": "发布成功",
  "data": { "id": 1 }
}
```

> 返回的题目 id 是 M4 提交答案时要用的。

---

### 4.9 题目列表（M2）

`GET /api/exercise/list?classroomId=1`

**返回**

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 1,
      "classroomId": 1,
      "title": "HTTP 协议默认端口是？",
      "options": "A.80|B.443|C.8080|D.3306"
    }
  ]
}
```

> **注意：学生用的题目列表绝对不能返回 `answer` 字段**，不然打开 F12 就作弊了。
> 对错由 4.10 的答题接口在后台判断。
>
> M4 答题页用 `classroomId` 调这个接口，拿到题目 id 后再提交答案。

---

### 4.10 提交答案（M4）

`POST /api/answer`

**请求**

```json
{
  "exerciseId": 1,
  "studentId": 2,
  "chooseOption": "A"
}
```

- 同一题重复提交，返回 400「你已经答过这题了」。
- 对错由后端查 `exercise.answer` 判断，**不要信前端传来的“正确/错误”**。

**成功返回**

```json
{
  "code": 200,
  "msg": "提交成功",
  "data": {
    "correct": true,
    "rightAnswer": "A"
  }
}
```

**重复提交**

```json
{ "code": 400, "msg": "你已经答过这题了", "data": null }
```

---

### 4.11 大屏统计（M5）

`GET /api/screen/stats?classroomId=1`

**返回**

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "classroomName": "软件工程",
    "classroomCode": "A1B2C3",
    "studentCount": 3,
    "checkinCount": 2,
    "answerCount": 5,
    "optionCount": { "A": 3, "B": 1, "C": 1, "D": 0 }
  }
}
```

| 字段 | 说明 |
| --- | --- |
| classroomName | 课堂名称 |
| classroomCode | 课堂口令，大屏上要显示出来，学生照着输 |
| studentCount | 学生总人数（user 表里 role = student 的人数） |
| checkinCount | 本课堂已签到人数 |
| answerCount | 本课堂已提交的答题总数 |
| optionCount | 每个选项被选了多少次，键就是选项字母 |

> `optionCount` 的 A/B/C/D 四个键**永远都要有**，没人选就是 0，不然大屏柱子会缺一根。

---

### 4.12 导出报表（M3）

`GET /api/report/export?classroomId=1`

**这是唯一一个不返回 JSON 的接口**，直接返回 CSV 文件：

- `Content-Type: text/csv;charset=UTF-8`
- `Content-Disposition: attachment; filename="classroom_1_report.csv"`
- 文件开头加 UTF-8 BOM（`\uFEFF`），不然 Excel 打开中文会乱码。

CSV 列顺序固定为：

```csv
账号,姓名,签到时间,题目,选择,是否正确
stu01,张三,2026-11-19 18:30:00,HTTP 协议默认端口是？,A,是
```

**前端下载示例**（因为 `<a href>` 带不了 token 请求头，要用 fetch + blob）：

```js
async function exportReport(classroomId) {
  const res = await fetch('/api/report/export?classroomId=' + classroomId, {
    headers: { token: localStorage.getItem('token') }
  });
  const blob = await res.blob();
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'classroom_report.csv';
  a.click();
  URL.revokeObjectURL(a.href);
}
```

---

## 5. 字段对照表（数据库 → JSON）

> 后端实体用 Lombok `@Data`，字段名就是 JSON 字段名。数据库下划线由 MyBatis-Plus 自动映射。

### user（用户）

| 数据库 | JSON | 类型 | 说明 |
| --- | --- | --- | --- |
| id | id | number | 主键 |
| username | username | string | 登录账号 |
| password | password | string | 明文，**永远不要返回给前端** |
| role | role | string | `teacher` / `student` |
| real_name | realName | string | 姓名 |

### classroom（课堂）

| 数据库 | JSON | 类型 | 说明 |
| --- | --- | --- | --- |
| id | id | number | 主键 |
| code | code | string | 邀请码，例如 `A1B2C3` |
| name | name | string | 课程名 |
| teacher_id | teacherId | number | 老师 id |
| - | teacherName | string | 联表查出来的，数据库没有 |

### checkin（签到）

| 数据库 | JSON | 类型 | 说明 |
| --- | --- | --- | --- |
| id | id | number | 主键 |
| classroom_id | classroomId | number | 课堂 id |
| student_id | studentId | number | 学生 id |
| create_time | createTime | string | `yyyy-MM-dd HH:mm:ss` |
| - | studentName | string | 联表查出来的 |

### exercise（题目）

| 数据库 | JSON | 类型 | 说明 |
| --- | --- | --- | --- |
| id | id | number | 主键 |
| classroom_id | classroomId | number | 课堂 id |
| title | title | string | 题干 |
| options | options | string | 选项，用竖线分隔 |
| answer | answer | string | 正确答案；**学生端不返回** |

### answer（答题）

| 数据库 | JSON | 类型 | 说明 |
| --- | --- | --- | --- |
| id | id | number | 主键 |
| exercise_id | exerciseId | number | 题目 id |
| student_id | studentId | number | 学生 id |
| choose_option | chooseOption | string | 学生选的答案 |

---

## 6. 错误码和提示语

| code | 什么时候用 | msg 示例 |
| --- | --- | --- |
| 200 | 成功 | `成功` / `登录成功` / `签到成功` |
| 400 | 参数不对、业务不允许 | `账号或密码错误` / `你已经签到过了` / `用户名已存在，换一个吧` |
| 401 | 没带 token（拦截器统一返回） | `请先登录` |
| 500 | 代码抛异常 | `服务器开小差了` |

- 400 的 `msg` 要写成**人话**，能直接 alert 给用户看。
- 不要返回 `null` 当整个响应体，也不要把异常堆栈返回给前端。

---

## 7. 改字段的流程（奶茶条款）

1. 先改这份 `API_CONTRACT.md`。
2. 在群里 @ 所有人，说清楚：**改哪个接口、哪个字段、为什么改**。
3. 前端和后端同一天改完，不要只改一半。
4. 谁没按流程改，导致别人联调半小时以上，**谁请全组喝奶茶**（大杯，少冰）。

**禁止事项**

- 禁止把 `data` 从数组改成 `{ list: [] }`。
- 禁止把 `classroomId` 改成 `class_id`、`cid` 这种名字。
- 禁止自己另写一套返回格式（比如直接返回字符串或 `{ success: true }`）。
- 禁止在 JSON 里返回数据库下划线字段名。

---

## 8. 前端调用示例

`common.js` 已经提供了 `myFetch(url, method, data)`，**不要自己写 fetch**。

**GET**

```js
const res = await myFetch('/api/checkin/list?classroomId=1', 'GET');
if (res.code === 200) {
  console.log(res.data); // 数组
}
```

**POST**

```js
const res = await myFetch('/api/checkin', 'POST', {
  code: 'DEMO01'
});
if (res.code === 200) {
  alert('签到成功');
}
```

**渲染列表（原生 JS）**

```js
let html = '';
for (let i = 0; i < res.data.length; i++) {
  html += '<tr><td>' + res.data[i].studentName + '</td><td>' + res.data[i].createTime + '</td></tr>';
}
document.getElementById('tbody').innerHTML = html;
```

---

## 9. 联调前自查清单

- [ ] 请求头带了 `token`（打开 F12 → Network 看 Request Headers）。
- [ ] JSON 字段名是小驼峰，和本文档一字不差。
- [ ] id 是数字，不是字符串（`2` 不是 `"2"`）。
- [ ] 普通列表返回 `data` 数组，分页列表按各接口文档返回 `{ rows, total, page, pageSize }`。
- [ ] 时间统一 `yyyy-MM-dd HH:mm:ss`。
- [ ] 没登录调接口能看到 401，并且自动跳回登录页。
- [ ] 自己负责的接口状态在本文档第 3 节改成 ✅。

---

## 10. 课堂成员与名单（模块 3）

老师操作由会话识别，课堂仅限自己开设。列表返回 `data: { rows, total, page, pageSize }`，页码从 1 开始，每页最多 100 条。

| 方法 | 路径 | 请求与结果 |
| --- | --- | --- |
| GET | `/api/member/list` | `classroomId` 必填，可按 `studentNo`、`name`、`role`、`source` 筛选。排序 `sortBy=studentNo/name/joined`，支持 `page`、`pageSize`。 |
| GET | `/api/member/summary` | `classroomId`，返回 `total, bound, active, manual, imported, code` 人数。 |
| GET | `/api/member/{id}` | `classroomId`，返回 `member` 和其历史签到、答题、答对次数 `activity`。 |
| POST | `/api/member` | `{ classroomId, studentNo, studentName, username?, role?, nickname? }`，返回成员 ID。 |
| PUT | `/api/member/{id}` | `{ classroomId, role, nickname }`。角色为 `student/assistant/audit`。 |
| DELETE | `/api/member/{id}` | `classroomId`；移出名单，保留签到和答题历史。 |
| POST | `/api/member/import` | URL 带 `classroomId`，multipart 字段 `file`。UTF-8 CSV 首行为「学号,姓名,账号,角色,课堂昵称」，后三列可选。返回 `{ total, inserted, skipped, errors: [{ row, studentNo, reason }] }`。 |
| POST | `/api/member/join` | 学生用 `{ code }` 入课，返回 `{ classroomId, classroomName }`。按会话账号绑定既有名单，重复入课幂等。 |

---

## 11. 签到批次与考勤（模块 7）

下列接口限所属课堂的老师。批次状态 `0` 已结束、`1` 进行中、`2` 作废。进行中的口令批次也有到期时间，以 `codeOpen` 为准。

| 方法 | 路径 | 请求与结果 |
| --- | --- | --- |
| GET | `/api/attendance/batch` | `classroomId` 必填。批次含 `id, classroomId, classroomName, lessonNo, signDate, signType, expiresAt, status, codeOpen, code`。 |
| POST | `/api/attendance/batch` | `{ classroomId, lessonNo, signDate?, signType, durationMinutes? }`。日期用 `yyyy-MM-dd`，方式为 `code/manual`。 |
| PUT | `/api/attendance/batch/{id}` | `{ lessonNo?, close? }`，改节次或结束批次。 |
| DELETE | `/api/attendance/batch/{id}` | 删除未登记的批次，已有明细时作废。返回 `{ voided }`。 |
| GET | `/api/attendance/records` | 可按 `classroomId`（必填）、`batchId`、`from`、`to`、`student`、`status` 查询。支持 `sortBy=date/studentNo/status/signTime`、`page`、`pageSize`。 |
| GET | `/api/attendance/stats` | 与明细使用同样的筛选，返回 `{ total, present, late, excused, absent, absentRows }`。作废批次不计。 |
| PUT | `/api/attendance/record` | `{ batchId, status, recordId?, memberId? }`。更新旧记录传 `recordId`，登记课堂成员传 `memberId`。状态为 `present/late/excused/absent`。 |
| GET | `/api/attendance/wall` | `batchId`，返回批次及 `signed: [{name, status, signTime}]`，供老师轮询。 |

---

## 12. 附件与文件（模块 36）

老师管理本人上传的文件。设为 `classroom` 的文件向所属课堂的已绑定成员开放。文件路径只在服务端使用。

| 方法 | 路径 | 请求与结果 |
| --- | --- | --- |
| GET | `/api/file/list` | 可按 `classroomId`、`name`、`type`、`uploader`、`sha256` 查询。支持 `sortBy=time/name/size/downloads`、`page`、`pageSize`。 |
| GET | `/api/file/summary` | 使用同样的筛选，返回 `{ count, bytes, downloads, bytesByType, maxBytes }`。 |
| GET | `/api/file/{id}` | 返回 `{ file, references }`。题目引用明细向上传者开放。 |
| POST | `/api/file/upload` | 教师 multipart 上传。字段 `file` 必填，`classroomId` 可选，`visibility=private/classroom`。返回 `{ id, name, duplicate }`。 |
| PUT | `/api/file/{id}` | 教师更新 `{ classroomId, visibility }`。共享文件须指定课堂。 |
| DELETE | `/api/file/{id}` | 返回 `{ deleted, detachedReferences }`。文件有引用时解除引用并保留文件。 |
| POST | `/api/file/{id}/references` | 教师传 `{ exerciseId }`，关联同一课堂的题目。 |
| DELETE | `/api/file/{id}/references/{referenceId}` | 教师解除指定引用。 |
| GET | `/api/file/{id}/download` | 成功返回 `application/octet-stream` 和 `Content-Disposition`，失败返回 JSON。 |

---

**最后再说一遍：谁改字段名谁负责请全组喝奶茶。**
