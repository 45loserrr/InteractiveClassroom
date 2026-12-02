# M4 实时服务（WebSocket）接入说明

> 负责人：M4｜适用：第 1 ~ 5 周｜契约来源：`docs/04 §8`、`docs/05 §5`
> 这份 README 的目标是：**新人照着做就能把前端接上实时推送**。

---

## 1. 一句话原理

后端在 `ws://host:8080/ws` 上开一条 STOMP 通道，前端按课堂订阅 `/topic/classroom/{classroomId}`；
业务动作（签到/发题/交卷/抢答）成功后，M3 调 `RealtimePushService`，M4 组装统一消息体广播到该房间。
**消息只做通知，状态以 HTTP 为准。**

---

## 2. 连接与订阅（前端照抄）

### 2.1 依赖

```bash
npm i sockjs-client @stomp/stompjs
```

### 2.2 建立连接

```ts
import SockJS from 'sockjs-client';
import { Client } from '@stomp/stompjs';

// 握手参数 classroomId/role/userId 可选，仅用于后端日志追踪；
// 房间归属最终以 SUBSCRIBE 的 /topic/classroom/{id} 为准。
const classroomId = 12;
const stomp = new Client({
  webSocketFactory: () => new SockJS('http://localhost:8080/ws'),
  reconnectDelay: 1000,                 // 首次重连延迟 1s，指数退避见 §5
  heartbeatIncoming: 30000,             // 客户端 30s 无消息主动重连
  heartbeatOutgoing: 25000,             // 与服务端心跳 25s 对齐（见 §5）
  debug: (str) => console.debug('[WS]', str),
});

stomp.onConnect = () => {
  stomp.subscribe(`/topic/classroom/${classroomId}`, (frame) => {
    const msg = JSON.parse(frame.body);
    // msg = { type, timestamp, payload }
    handleMessage(msg);
  });

  // 第 2 周起：教师端与大屏额外订阅此路径接收 ANSWER_SUBMITTED
  stomp.subscribe(`/topic/classroom/${classroomId}/teacher`, (frame) => {
    handleMessage(JSON.parse(frame.body));
  });
};

stomp.activate();

function handleMessage(msg: { type: string; timestamp: number; payload: any }) {
  switch (msg.type) {
    case 'CHECKIN':            /* 更新已签到人数、大屏滚动姓名 */ break;
    case 'EXERCISE_PUBLISHED': /* 弹出题目与倒计时 */ break;
    case 'ANSWER_SUBMITTED':   /* 教师/大屏更新已交 X/应到 Y */ break;
    case 'RACE_STARTED':       /* 开启抢答倒计时 */ break;
    case 'RACE_FIRST':         /* 高亮首位答对者（只会出现一条） */ break;
    case 'CLASS_CLOSED':       /* 跳转结束页 */ break;
  }
  // ⚠️ 收到消息后如需完整数据，再拉一次对应 HTTP 接口（消息只做通知）
}
```

### 2.3 发送路径（本期前端只需订阅，无需主动发）

- 发送前缀：`/app/classroom/{classroomId}`
- 订阅前缀：`/topic/classroom/{classroomId}`
- 教师/大屏专用：`/topic/classroom/{classroomId}/teacher`

---

## 3. 消息协议表

统一消息体：`{ "type": "CHECKIN", "timestamp": 1735689600000, "payload": { } }`
`timestamp` 是服务端毫秒时间戳（不使用客户端时间），`payload` 字段如下：

| type | 触发时机 | 订阅路径 | payload 关键字段 |
| :--- | :--- | :--- | :--- |
| `CHECKIN` | 学生签到成功 | `/topic/classroom/{id}` | `studentId`、`realName`（脱敏）、`checkedInCount` |
| `EXERCISE_PUBLISHED` | 教师发布题目 | `/topic/classroom/{id}` | `exerciseId`、`type`、`stem`、`options`、`durationSeconds` |
| `ANSWER_SUBMITTED` | 学生交卷 | `/topic/classroom/{id}/teacher` | `exerciseId`、`submittedCount`、`totalStudents` |
| `RACE_STARTED` | 抢答开始 | `/topic/classroom/{id}` | `raceId`、`endAt` |
| `RACE_FIRST` | 首个抢答成功 | `/topic/classroom/{id}` | `studentId`、`realName`、`racedAt`（只有一条） |
| `DANMU`（P1） | 学生发弹幕 | `/topic/classroom/{id}` | `studentId`、`content` |
| `CLASS_CLOSED` | 课堂结束 | `/topic/classroom/{id}` | `classroomId` |

**脱敏口径**：`张三` → `张*`，`张三丰` → `张*明`（保留首尾，中间一个 `*`）。教师端如需全名，走 HTTP 名单接口 `?mask=false`。

---

## 4. M3 后端如何触发推送（Service 调用，推荐）

M3 在自己的 Service 里注入 `RealtimePushService`，业务成功后一行调用：

```java
// 签到成功后（第 1 周）
realtimePushService.pushCheckin(classroomId, studentId, MaskUtil.mask(name), checkedInCount);

// 发题成功后（第 2 周）
realtimePushService.pushExercisePublished(classroomId, exerciseDto);

// 交卷成功后（第 2 周，只推教师/大屏）
realtimePushService.pushAnswerSubmitted(classroomId, exerciseId, submittedCount, totalStudents);

// 抢答（第 3 周）
realtimePushService.pushRaceStarted(classroomId, raceId, endAt);
realtimePushService.pushRaceFirst(classroomId, studentId, maskedName, racedAt); // 仅首个成功者调用一次
```

约定：
- **Service 调用 vs AOP**：当前采用 Service 调用（方案 A）。若改 AOP，由 M4 写切面监听 M3 Service 返回，需 M3 提供方法签名，且切面内不查库。
- **绝不重复推送**：一次业务动作只触发一次推送；M3 与 M4 在周二联调日核对触发点。
- **推送失败不影响主流程**：`RealtimeBroadcaster` 内部 try/catch，失败只记日志，业务照常返回成功。

### 4.1 自测触发器（M3 接入前 / 压测演示用）

```
# 第 1 周：签到
POST /api/ws/demo/checkin/12?name=张三&studentId=101
→ 广播 CHECKIN 到课堂 12 全房间，返回当前累计人数

# 第 2 周：发题（全房间：学生端 + 教师端 + 大屏）
POST /api/ws/demo/exercise/12?exerciseId=7&duration=30
→ 广播 EXERCISE_PUBLISHED，题干/选项用默认值，可加 type/stem 参数覆盖

# 第 2 周：交卷（仅 /teacher 子频道：教师端 + 大屏，学生端收不到）
POST /api/ws/demo/answer/12?exerciseId=7&submitted=5&total=45
→ 广播 ANSWER_SUBMITTED 到 /topic/classroom/12/teacher

POST /api/ws/demo/reset   → 计数器清零
```

> 这是开发/演示开关，不是业务接口；M3 各 Service 接通后业务侧不再走它。

**第 2 周定向推送验证**：仓库自带 `scripts/ws-week2-verify.mjs`（用项目依赖 SockJS+STOMP 连真实后端），
一键验证「发题全班收到 / 交卷只到教师频道 / payload 字段正确」，5 项断言全过：
```
node scripts/ws-week2-verify.mjs
```

---

## 5. 心跳与断线重连

| 参数 | 值 | 说明 |
| :--- | :--- | :--- |
| 服务端心跳 | 25s | 由 STOMP 心跳帧维持连接活跃 |
| 客户端无消息超时 | 30s | 超过则客户端主动断开并重连 |
| 重连退避 | 1s → 2s → 4s → 上限 10s | 前端 `reconnectDelay` 指数退避 |
| 重连后动作 | 拉一次 `GET /api/classroom/{id}/overview` | 用 HTTP 状态对齐，弥补消息丢失 |

**为什么 25s / 30s**：客户端超时必须大于服务端心跳，否则会误判断线。两个参数写死在这里，前端照抄，避免「一个 25s 一个 30s 永远对不上」。

---

## 6. 错误处理与降级

- **广播失败**：`RealtimeBroadcaster.send()` 内 try/catch，记录 `dest/type/err`，不向业务抛异常。
- **消息丢失**：关键状态（签到人数、答题统计、抢答排名）以 HTTP 查询为准，消息仅作通知触发刷新。
- **WS 整体挂掉**：前端降级为轮询：
  - 大屏每 3s 拉 `/api/classroom/{id}/overview`
  - 教师端拉签到名单 / 答题统计 / 抢答排名
  - WS 恢复后停止轮询、重新订阅
- **串台防护**：订阅路径严格带 `classroomId`，服务端会话按房间隔离（`SessionRegistry`），不同课堂互不可见。
- **会话泄漏**：STOMP DISCONNECT 帧 + 底层连接断开事件双重清理会话。

---

## 7. 类结构与职责

| 类 | 职责 |
| :--- | :--- |
| `config/WebSocketConfig` | 注册 `/ws` 端点、启用 `/topic` broker、配置 `/app` 前缀 |
| `config/ClassroomHandshakeInterceptor` | 握手时读取 classroomId/role/userId 写入 session 属性 |
| `config/StompInboundChannelInterceptor` | 监听 SUBSCRIBE 登记房间、DISCONNECT 清理 |
| `session/SessionRegistry` | 并发安全的房间-会话映射，按课堂隔离 |
| `session/SessionEventListener` | 底层断开事件兜底清理会话 |
| `message/WsMessage` | 统一消息体 `{type,timestamp,payload}` + payload 构造器 |
| `message/MessageType` | 7 种消息类型常量（契约） |
| `message/MaskUtil` | 姓名脱敏 |
| `push/RealtimeBroadcaster` | 按房间广播，try/catch 保护 |
| `push/RealtimePushService` | 给 M3 调用的一行式推送入口 |
| `push/WebSocketDemoController` | 自测/演示触发器（非业务接口） |

---

## 8. 联调自测清单（第 1 周）

```
① 后端启动：cd backend && ./mvnw spring-boot:run
② 浏览器打开两个页面，都订阅 /topic/classroom/12；第三个订阅 /topic/classroom/13
③ POST /api/ws/demo/checkin/12?name=张三&studentId=101
④ 预期：页面①② 同时收到 CHECKIN，页面③ 收不到 → 同课堂广播 + 跨课堂隔离 ✅
⑤ 关闭页面① 的 WS 连接，观察后端日志「会话已移除」→ 会话清理 ✅
⑥ 人为断网 30s 后恢复 → 客户端自动重连并拉 overview 对齐 ✅
```

---

## 9. 变更流程

改消息字段必须先改 `docs/04-接口契约模板.md §8` 并提 PR，PM 审核后通知 M2/M5；**新增字段允许，删除/改名不允许**。本 README 与契约同步更新。
