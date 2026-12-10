# 于文博的三个模块

| 模块 | 页面 | 说明 |
| --- | --- | --- |
| 3 课堂成员与名单导入 | `/teacher/members.html` | [名单维护、导入和统计](members.md) |
| 7 签到考勤与签到墙 | `/teacher/attendance.html`、`/student/join.html` | [考勤批次、补签及签到墙](attendance.md) |
| 36 附件与文件存储 | `/files.html` | [课件上传、引用和下载](files.md) |

## 本地数据库准备

1. 在 Navicat 中确认项目实际连接的库，例如 `classroom_m1`。新库在独立测试库里初始化 V1 和 V3–V4。既有库按已安装的结构补缺：`exercise` 缺 `analysis` 列时才需要 V2，已有 V3 或 V4 的库从后续版本开始。
2. V1–V4 自带 `USE classroom`。使用其他库名时，在这些脚本的副本里改目标库名后运行。V1 含删表语句，只在全新测试库执行。
3. 选中同一个项目库，依次运行 [V5 名单](../../src/main/resources/sql/V5__m1_members.sql)、[V6 考勤](../../src/main/resources/sql/V6__m1_attendance.sql)、[V7 附件](../../src/main/resources/sql/V7__m1_files.sql)，每份执行一次。新迁移会添加相应的左侧菜单。
4. 数据库初始化示例账号为 `teacher` 和 `stu01`，示例密码为 `123456`。使用自建课堂走演示流程。

## Windows 启动

在项目根目录打包 `mvn clean package`。VS Code PowerShell 可沿用此前配置的 MySQL 变量。下方命令会提示输入当前 Navicat 连接用的密码。

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://127.0.0.1:3306/classroom_m1?characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
$env:SPRING_DATASOURCE_USERNAME = 'root'
$dbPassword = Read-Host '输入 MySQL 连接密码' -AsSecureString
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $dbPassword).Password
java -jar target/classroom-1.0.0.jar --server.port=18080 --spring.servlet.multipart.max-file-size=10MB --spring.servlet.multipart.max-request-size=12MB
```

启动后访问 `http://127.0.0.1:18080/index.html`。按本机连接调整数据库地址和用户名。文件默认保存在当前用户目录的 `.interactive-classroom/files`，可通过环境变量 `CLASSROOM_FILES_DIRECTORY` 设置存储位置。文件模块单次上传上限为 10 MB，页面会显示实际服务端上限。

## 联调顺序

1. 教师建一节临时课堂，添加或导入学生名单。用重复学号检查跳过和导入错误 CSV。
2. 教师开启限时口令批次。另一浏览器登录学生账号签到，验证签到墙、重复提示、补签、考勤统计和到期后口令失效。
3. 教师在该课堂发题。学生退出并重新登录，从签到记录进入答题。大屏和报表继续按每课堂首次签到显示。
4. 教师上传文件并共享给课堂，验证成员能下载。切回仅自己时验证学生失去下载权限。绑定一道课堂题目，删除操作先解绑，文件仍可从清单找到。
