
/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
DROP TABLE IF EXISTS `answer`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `answer` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `batch_id` bigint DEFAULT NULL COMMENT '答题批次/练习id',
  `exercise_id` bigint NOT NULL COMMENT '题目 id',
  `student_id` bigint NOT NULL COMMENT '学生 user.id',
  `choose_option` varchar(10) NOT NULL COMMENT '学生选的答案，例如：A',
  `teacher_score` int DEFAULT NULL COMMENT '老师改判分（主观题）',
  `comment` varchar(300) DEFAULT NULL COMMENT '老师评语',
  `similar_flag` tinyint NOT NULL DEFAULT '0' COMMENT '雷同标记 0否1是',
  PRIMARY KEY (`id`),
  KEY `idx_exercise` (`exercise_id`),
  KEY `idx_student` (`student_id`)
) ENGINE=InnoDB AUTO_INCREMENT=42 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='答题表';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `answer` DISABLE KEYS */;
INSERT INTO `answer` VALUES (1,NULL,1,2,'A',NULL,NULL,0),(2,NULL,1,3,'B',NULL,NULL,0),(3,NULL,1,4,'A',NULL,NULL,0),(4,NULL,1,5,'C',NULL,NULL,0),(5,NULL,1,6,'A',NULL,NULL,0),(6,NULL,1,7,'D',NULL,NULL,0),(7,NULL,2,2,'A',NULL,NULL,0),(8,NULL,2,3,'A',NULL,NULL,0),(9,NULL,2,4,'B',NULL,NULL,0),(10,NULL,2,5,'A',NULL,NULL,0),(11,NULL,3,2,'A',NULL,NULL,0),(12,NULL,3,3,'B',NULL,NULL,0),(13,NULL,3,6,'A',NULL,NULL,0),(14,NULL,4,2,'A',NULL,NULL,0),(15,NULL,4,5,'B',NULL,NULL,0),(16,NULL,5,3,'A',NULL,NULL,0),(17,NULL,5,4,'A',NULL,NULL,0),(18,NULL,6,2,'B',NULL,NULL,0),(19,NULL,6,3,'A',NULL,NULL,0),(20,NULL,6,5,'B',NULL,NULL,0),(21,NULL,6,6,'B',NULL,NULL,0),(22,NULL,7,2,'B',NULL,NULL,0),(23,NULL,7,3,'B',NULL,NULL,0),(24,NULL,7,5,'A',NULL,NULL,0),(25,NULL,8,2,'C',NULL,NULL,0),(26,NULL,8,6,'B',NULL,NULL,0),(27,NULL,9,4,'A',NULL,NULL,0),(28,NULL,9,7,'A',NULL,NULL,0),(29,NULL,10,4,'A',NULL,NULL,0),(30,NULL,10,7,'B',NULL,NULL,0),(31,1,6,2,'B',NULL,NULL,0),(32,1,6,3,'A',NULL,NULL,0),(33,1,7,2,'B',NULL,NULL,0),(34,1,8,5,'B',NULL,NULL,0),(35,2,1,2,'A',NULL,NULL,0),(36,2,1,3,'B',NULL,NULL,0),(37,2,2,2,'A',NULL,NULL,0),(38,2,3,3,'B',NULL,NULL,0);
/*!40000 ALTER TABLE `answer` ENABLE KEYS */;
DROP TABLE IF EXISTS `answer_batch`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `answer_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint NOT NULL COMMENT '课堂id',
  `answer_type` varchar(20) NOT NULL DEFAULT 'single' COMMENT 'single/multi',
  `start_time` datetime NOT NULL COMMENT '开始时间',
  `duration` int NOT NULL DEFAULT '0' COMMENT '限时秒数，0不限',
  `scope_json` text COMMENT '参与范围（简化）',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0未开始 1进行中 2已结束 3作废',
  `name` varchar(100) DEFAULT NULL COMMENT '批次/练习名称',
  `end_time` datetime DEFAULT NULL COMMENT '开放结束时间（练习用）',
  PRIMARY KEY (`id`),
  KEY `idx_abatch_classroom` (`classroom_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课堂答题批次';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `answer_batch` DISABLE KEYS */;
INSERT INTO `answer_batch` VALUES (1,2,'practice','2026-12-09 15:00:00',0,NULL,1,'数据结构练习一',NULL),(2,1,'single','2026-12-10 10:00:00',300,NULL,2,'第12周随堂测',NULL);
/*!40000 ALTER TABLE `answer_batch` ENABLE KEYS */;
DROP TABLE IF EXISTS `answer_item`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `answer_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `batch_id` bigint NOT NULL COMMENT '批次id',
  `exercise_id` bigint NOT NULL COMMENT '题目id',
  `score` int NOT NULL DEFAULT '5' COMMENT '分值',
  `sort` int NOT NULL DEFAULT '0' COMMENT '顺序',
  PRIMARY KEY (`id`),
  KEY `idx_item_batch` (`batch_id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='答题批次题目';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `answer_item` DISABLE KEYS */;
INSERT INTO `answer_item` VALUES (1,1,6,0,0),(2,1,7,0,1),(3,1,8,0,2),(4,2,1,5,0),(5,2,2,5,1),(6,2,3,5,2);
/*!40000 ALTER TABLE `answer_item` ENABLE KEYS */;
DROP TABLE IF EXISTS `attendance_batch`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `attendance_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint NOT NULL COMMENT '课堂id',
  `lesson_no` varchar(50) DEFAULT NULL COMMENT '节次',
  `sign_date` date DEFAULT NULL COMMENT '签到日期',
  `sign_type` varchar(20) NOT NULL DEFAULT 'code' COMMENT 'code/manual',
  `qr_expire` datetime DEFAULT NULL COMMENT '口令/二维码过期时间',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1进行中 0已结束 2作废',
  PRIMARY KEY (`id`),
  KEY `idx_batch_classroom` (`classroom_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='考勤批次';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `attendance_batch` DISABLE KEYS */;
INSERT INTO `attendance_batch` VALUES (1,1,'第12周','2026-12-10','code','2026-12-10 09:10:00',0);
/*!40000 ALTER TABLE `attendance_batch` ENABLE KEYS */;
DROP TABLE IF EXISTS `attendance_record`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `attendance_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `batch_id` bigint NOT NULL,
  `member_id` bigint NOT NULL COMMENT '名单快照标识，移出成员后保留',
  `student_id` bigint DEFAULT NULL COMMENT '已绑定的平台账号',
  `student_no` varchar(50) DEFAULT NULL,
  `student_name` varchar(50) NOT NULL,
  `status` varchar(20) NOT NULL COMMENT 'present/late/excused/absent',
  `source` varchar(20) NOT NULL COMMENT 'roster/code/manual',
  `sign_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_attendance_batch_member` (`batch_id`,`member_id`),
  UNIQUE KEY `uq_attendance_batch_student` (`batch_id`,`student_id`),
  KEY `idx_attendance_student` (`student_id`)
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `attendance_record` DISABLE KEYS */;
INSERT INTO `attendance_record` VALUES (1,1,1,2,'20260101','张三','present','roster','2026-12-10 09:00:00'),(2,1,2,3,'20260102','李四','present','roster','2026-12-10 09:00:20'),(3,1,3,4,'20260103','王五','late','roster','2026-12-10 09:08:00'),(4,1,4,5,'20260104','赵六','present','roster','2026-12-10 09:02:00'),(5,1,5,6,'20260105','孙七','excused','roster',NULL),(6,1,6,7,'20260106','周八','absent','roster',NULL);
/*!40000 ALTER TABLE `attendance_record` ENABLE KEYS */;
DROP TABLE IF EXISTS `checkin`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `checkin` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `classroom_id` bigint NOT NULL COMMENT '课堂 id',
  `student_id` bigint NOT NULL COMMENT '学生 user.id',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签到时间',
  PRIMARY KEY (`id`),
  KEY `idx_classroom` (`classroom_id`),
  KEY `idx_student` (`student_id`)
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='签到表';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `checkin` DISABLE KEYS */;
INSERT INTO `checkin` VALUES (1,1,2,'2026-12-10 09:00:00'),(2,1,3,'2026-12-10 09:00:20'),(3,1,4,'2026-12-10 09:01:10'),(4,1,5,'2026-12-10 09:02:00'),(5,1,6,'2026-12-10 09:03:00'),(6,1,7,'2026-12-10 09:04:00'),(7,2,2,'2026-12-09 14:00:00'),(8,2,3,'2026-12-09 14:01:00'),(9,2,5,'2026-12-09 14:02:00'),(10,2,6,'2026-12-09 14:03:00'),(11,3,4,'2026-12-08 10:00:00'),(12,3,7,'2026-12-08 10:01:00');
/*!40000 ALTER TABLE `checkin` ENABLE KEYS */;
DROP TABLE IF EXISTS `classroom`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `classroom` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code` varchar(20) NOT NULL COMMENT '课堂口令/邀请码，学生用它签到',
  `name` varchar(100) NOT NULL COMMENT '课程名称',
  `teacher_id` bigint NOT NULL COMMENT '老师 user.id',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1进行中 0已结课',
  `start_date` date DEFAULT NULL COMMENT '开课日期',
  `end_date` date DEFAULT NULL COMMENT '结课日期',
  `term` varchar(50) DEFAULT NULL COMMENT '学期，例如 2026秋',
  `join_mode` varchar(20) NOT NULL DEFAULT 'code' COMMENT 'code 口令入课 / free 自由加入',
  PRIMARY KEY (`id`),
  KEY `idx_code` (`code`),
  KEY `idx_teacher` (`teacher_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课堂表';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `classroom` DISABLE KEYS */;
INSERT INTO `classroom` VALUES (1,'DEMO01','软件工程',1,1,'2026-09-01','2027-01-10','2026秋','code'),(2,'DS2026','数据结构',1,1,'2026-09-01','2027-01-10','2026秋','free'),(3,'DB2026','数据库原理',1,1,'2026-09-01','2027-01-10','2026秋','code');
/*!40000 ALTER TABLE `classroom` ENABLE KEYS */;
DROP TABLE IF EXISTS `classroom_member`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `classroom_member` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint NOT NULL COMMENT '课堂id',
  `user_id` bigint DEFAULT NULL COMMENT '平台账号 ID，未绑定时可为空',
  `student_no` varchar(50) DEFAULT NULL COMMENT '学号',
  `role` varchar(20) NOT NULL DEFAULT 'student' COMMENT 'student/assistant/audit',
  `source` varchar(20) NOT NULL DEFAULT 'manual' COMMENT 'manual/code/import',
  `join_time` datetime NOT NULL COMMENT '加入时间',
  `roster_name` varchar(50) DEFAULT NULL COMMENT '名单姓名',
  `expected_username` varchar(50) DEFAULT NULL COMMENT '待关联账号',
  `nickname` varchar(50) DEFAULT NULL COMMENT '课堂昵称',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_member_user` (`classroom_id`,`user_id`),
  UNIQUE KEY `uq_member_number` (`classroom_id`,`student_no`),
  UNIQUE KEY `uq_member_account` (`classroom_id`,`expected_username`),
  KEY `idx_member_classroom` (`classroom_id`),
  KEY `idx_member_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=15 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课堂成员';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `classroom_member` DISABLE KEYS */;
INSERT INTO `classroom_member` VALUES (1,1,2,'20260101','student','import','2026-09-02 08:30:00','张三','stu01','小张'),(2,1,3,'20260102','student','import','2026-09-02 08:31:00','李四','stu02','小李'),(3,1,4,'20260103','student','code','2026-09-02 08:32:00','王五','stu03','小王'),(4,1,5,'20260104','student','code','2026-09-02 08:33:00','赵六','stu04','小赵'),(5,1,6,'20260105','student','manual','2026-09-02 08:34:00','孙七','stu05','小孙'),(6,1,7,'20260106','student','manual','2026-09-02 08:35:00','周八','stu06','小周'),(7,2,2,'20260201','student','import','2026-09-03 09:00:00','张三','stu01','小张'),(8,2,3,'20260202','student','import','2026-09-03 09:01:00','李四','stu02','小李'),(9,2,5,'20260204','student','code','2026-09-03 09:03:00','赵六','stu04','小赵'),(10,2,6,'20260205','student','manual','2026-09-03 09:04:00','孙七','stu05','小孙'),(11,3,4,'20260303','student','code','2026-09-04 10:00:00','王五','stu03','小王'),(12,3,7,'20260306','student','manual','2026-09-04 10:01:00','周八','stu06','小周');
/*!40000 ALTER TABLE `classroom_member` ENABLE KEYS */;
DROP TABLE IF EXISTS `comp_team`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `comp_team` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint NOT NULL COMMENT '课堂 id',
  `name` varchar(50) NOT NULL COMMENT '队名',
  `member_ids` varchar(500) DEFAULT NULL COMMENT '队员 user.id，逗号分隔，如 2,3,4',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `remark` varchar(200) DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`id`),
  KEY `idx_comp_team_classroom` (`classroom_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='竞赛队伍（模块28）';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `comp_team` DISABLE KEYS */;
INSERT INTO `comp_team` VALUES (1,1,'需求分析一队','2,3,4','2026-12-10 10:00:00',NULL),(2,1,'需求分析二队','5,6,7','2026-12-10 10:00:00',NULL);
/*!40000 ALTER TABLE `comp_team` ENABLE KEYS */;
DROP TABLE IF EXISTS `exercise`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `exercise` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `classroom_id` bigint NOT NULL COMMENT '课堂 id',
  `title` varchar(500) NOT NULL COMMENT '题干',
  `options` text COMMENT '选项，用 | 分隔，例如：A.苹果|B.香蕉|C.橘子',
  `answer` varchar(10) NOT NULL COMMENT '正确答案，例如：A',
  `type` varchar(20) NOT NULL DEFAULT 'single' COMMENT 'single 单选 / judge 判断题',
  `difficulty` varchar(20) NOT NULL DEFAULT 'normal' COMMENT 'easy / normal / hard',
  `knowledge` varchar(100) DEFAULT NULL COMMENT '知识点',
  `analysis` text COMMENT '解析，发题时选填，可为空',
  PRIMARY KEY (`id`),
  KEY `idx_classroom` (`classroom_id`)
) ENGINE=InnoDB AUTO_INCREMENT=12 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='题目表';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `exercise` DISABLE KEYS */;
INSERT INTO `exercise` VALUES (1,1,'HTTP 协议默认端口是？','A.80|B.443|C.8080|D.3306','A','single','easy','网络基础','HTTP 默认使用 80 端口，HTTPS 默认 443，8080 常用于开发/代理，3306 是 MySQL。'),(2,1,'软件需求规格说明书（SRS）的主要作用是？','A.描述软件要做什么|B.给出数据库表结构|C.安排开发人员排班|D.记录测试用例执行结果','A','single','normal','需求分析','SRS 描述系统要做什么，是开发、测试和验收的共同依据。'),(3,1,'下列哪一项属于非功能需求？','A.页面响应时间不超过 2 秒|B.学生可以提交作业|C.老师可以发布题目|D.管理员可以导入名单','A','single','hard','需求分类','性能、安全、可用性属于非功能需求；能做什么属于功能需求。'),(4,1,'需求变更不需要评审，改完直接开发即可。','A.正确|B.错误|C.看情况|D.只通知开发','B','single','normal','需求管理','需求变更必须评审并留变更记录，否则范围会失控。'),(5,1,'用例图主要从谁的视角描述系统功能？','A.数据库管理员|B.用户/参与者|C.测试人员|D.运维人员','B','single','normal','UML','用例图描述参与者与用例之间的关系，属于功能需求视图。'),(6,2,'栈的存取特点是？','A.先进先出|B.后进先出|C.随机存取|D.按优先级','B','single','easy','线性表','栈是 LIFO，队列是 FIFO。'),(7,2,'二叉树中序遍历的顺序是？','A.根左右|B.左根右|C.左右根|D.右根左','B','single','normal','树','中序：左子树 → 根 → 右子树。'),(8,2,'快速排序的平均时间复杂度是？','A.O(n)|B.O(n log n)|C.O(n²)|D.O(log n)','B','single','normal','排序','快排平均 O(n log n)，最坏 O(n²)。'),(9,3,'关系数据库中主键的作用是？','A.唯一标识一行|B.加快所有查询|C.自动排序|D.保存图片','A','single','easy','关系模型','主键唯一标识一行记录。'),(10,3,'查询学生表全部字段的 SQL 是？','A.SELECT * FROM student|B.DELETE FROM student|C.UPDATE student|D.INSERT INTO student','A','single','easy','SQL','SELECT * 查询全部字段。');
/*!40000 ALTER TABLE `exercise` ENABLE KEYS */;
DROP TABLE IF EXISTS `file`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `file` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint DEFAULT NULL COMMENT '关联课堂，可为空',
  `uploader_id` bigint NOT NULL COMMENT '上传人',
  `name` varchar(200) NOT NULL COMMENT '文件名',
  `path` varchar(500) NOT NULL COMMENT '磁盘路径',
  `size` bigint NOT NULL DEFAULT '0' COMMENT '字节数',
  `type` varchar(50) DEFAULT NULL COMMENT '类型',
  `downloads` int NOT NULL DEFAULT '0' COMMENT '下载次数',
  `create_time` datetime NOT NULL COMMENT '上传时间',
  `visibility` varchar(20) NOT NULL DEFAULT 'private' COMMENT 'private/classroom',
  `sha256` char(64) DEFAULT NULL COMMENT '内容 SHA-256',
  PRIMARY KEY (`id`),
  KEY `idx_file_classroom` (`classroom_id`),
  KEY `idx_file_uploader_hash` (`uploader_id`,`sha256`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课件/附件文件';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `file` DISABLE KEYS */;
INSERT INTO `file` VALUES (1,1,1,'课程说明.txt','demo-course-notes.txt',133,'text/plain',3,'2026-12-10 12:00:00','classroom',NULL);
/*!40000 ALTER TABLE `file` ENABLE KEYS */;
DROP TABLE IF EXISTS `file_reference`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `file_reference` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `file_id` bigint NOT NULL,
  `exercise_id` bigint NOT NULL,
  `create_time` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_file_exercise` (`file_id`,`exercise_id`),
  KEY `idx_file_ref_exercise` (`exercise_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `file_reference` DISABLE KEYS */;
INSERT INTO `file_reference` VALUES (1,1,1,'2026-12-10 12:01:00');
/*!40000 ALTER TABLE `file_reference` ENABLE KEYS */;
DROP TABLE IF EXISTS `grade_publication`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `grade_publication` (
  `classroom_id` bigint NOT NULL,
  `batch_id` bigint DEFAULT NULL,
  `start_time` datetime NOT NULL,
  `end_time` datetime NOT NULL,
  `show_score` tinyint(1) NOT NULL,
  `show_rank` tinyint(1) NOT NULL,
  `show_detail` tinyint(1) NOT NULL,
  PRIMARY KEY (`classroom_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `grade_publication` DISABLE KEYS */;
INSERT INTO `grade_publication` VALUES (1,2,'2026-12-10 11:00:00','2026-12-31 23:59:59',1,1,1);
/*!40000 ALTER TABLE `grade_publication` ENABLE KEYS */;
DROP TABLE IF EXISTS `homework`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `homework` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint NOT NULL COMMENT '课堂id',
  `exercise_id` bigint NOT NULL COMMENT '题目id，复用 exercise',
  `title` varchar(200) NOT NULL COMMENT '作业标题',
  `deadline` datetime NOT NULL COMMENT '截止时间',
  `full_score` int NOT NULL DEFAULT '10' COMMENT '满分',
  `attach_note` varchar(500) DEFAULT NULL COMMENT '附件要求（只做说明，不做文件上传）',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1进行中 2已关闭（已提交的作业只关闭不删除）',
  `create_time` datetime NOT NULL COMMENT '发布时间',
  PRIMARY KEY (`id`),
  KEY `idx_hw_classroom` (`classroom_id`),
  KEY `idx_hw_deadline` (`deadline`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='作业发布';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `homework` DISABLE KEYS */;
INSERT INTO `homework` VALUES (1,1,2,'第12周作业：需求分析','2026-12-20 23:59:00',10,'交实验报告 PDF，命名 学号-姓名',1,'2026-12-08 09:00:00'),(2,1,3,'第13周作业：非功能需求','2026-12-18 23:59:00',10,'简答题，写出判断依据',1,'2026-12-09 09:00:00');
/*!40000 ALTER TABLE `homework` ENABLE KEYS */;
DROP TABLE IF EXISTS `homework_submit`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `homework_submit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `homework_id` bigint NOT NULL COMMENT '作业id',
  `student_id` bigint NOT NULL COMMENT '学生 user.id',
  `choose_option` varchar(10) NOT NULL COMMENT '提交的答案',
  `score` int DEFAULT NULL COMMENT '得分，未批改时为空',
  `comment` varchar(500) DEFAULT NULL COMMENT '老师评语',
  `submit_time` datetime NOT NULL COMMENT '提交时间',
  `late` tinyint NOT NULL DEFAULT '0' COMMENT '1迟交 0按时',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0待批改 1已批改 2已打回重做',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_hw_student` (`homework_id`,`student_id`),
  KEY `idx_sub_homework` (`homework_id`),
  KEY `idx_sub_student` (`student_id`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='作业提交与批改';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `homework_submit` DISABLE KEYS */;
INSERT INTO `homework_submit` VALUES (1,1,2,'A',10,'思路清楚，SRS 的作用答得很准','2026-12-12 20:15:00',0,1),(2,1,3,'B',0,'SRS 不是数据库表结构，复习第 2 章','2026-12-21 10:20:00',1,1),(3,1,4,'A',10,'回答完整','2026-12-13 19:00:00',0,1),(4,1,5,'A',8,'要点基本齐，补充验收标准更好','2026-12-14 20:00:00',0,1),(5,1,6,'B',0,NULL,'2026-12-15 21:00:00',0,0),(6,2,2,'A',NULL,NULL,'2026-12-15 10:00:00',0,0),(7,2,3,'B',NULL,NULL,'2026-12-15 10:05:00',0,0);
/*!40000 ALTER TABLE `homework_submit` ENABLE KEYS */;
DROP TABLE IF EXISTS `import_task`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `import_task` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `type` varchar(50) NOT NULL COMMENT '业务类型，如 member/attendance',
  `submitter_id` bigint NOT NULL COMMENT '提交人',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0处理中 1成功 2部分失败',
  `total` int NOT NULL DEFAULT '0' COMMENT '总行数',
  `success` int NOT NULL DEFAULT '0' COMMENT '成功行数',
  `fail` int NOT NULL DEFAULT '0' COMMENT '失败行数',
  `fail_detail` longtext,
  `create_time` datetime NOT NULL COMMENT '提交时间',
  `classroom_id` bigint DEFAULT NULL,
  `success_detail` longtext,
  `elapsed_ms` bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='导入任务';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `import_task` DISABLE KEYS */;
INSERT INTO `import_task` VALUES (1,'member',1,2,12,11,1,'20260199,学号不存在','2026-12-10 12:10:00',1,'11 条导入成功',320);
/*!40000 ALTER TABLE `import_task` ENABLE KEYS */;
DROP TABLE IF EXISTS `login_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `login_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL COMMENT '用户id，登录失败可能为空',
  `username` varchar(50) NOT NULL COMMENT '登录账号',
  `success` tinyint NOT NULL DEFAULT '0' COMMENT '1成功 0失败',
  `ip` varchar(50) DEFAULT NULL COMMENT '来源IP',
  `login_time` datetime NOT NULL COMMENT '登录时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=112 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='登录日志';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `login_log` DISABLE KEYS */;
INSERT INTO `login_log` VALUES (110,3,'stu02',1,'0:0:0:0:0:0:0:1','2026-12-16 21:30:54'),(111,1,'teacher',1,'0:0:0:0:0:0:0:1','2026-12-16 21:32:45');
/*!40000 ALTER TABLE `login_log` ENABLE KEYS */;
DROP TABLE IF EXISTS `menu`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `menu` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL COMMENT '菜单名',
  `path` varchar(200) NOT NULL COMMENT '页面路径',
  `role` varchar(20) NOT NULL DEFAULT 'all' COMMENT 'all/teacher/student',
  `sort` int NOT NULL DEFAULT '0' COMMENT '排序，小在前',
  `visible` tinyint NOT NULL DEFAULT '1' COMMENT '1显示 0隐藏',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=56 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='左侧菜单';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `menu` DISABLE KEYS */;
INSERT INTO `menu` VALUES (23,'建课','/teacher/','teacher',1,1),(24,'课堂成员','/teacher/members.html','teacher',2,1),(25,'课堂考勤','/teacher/attendance.html','teacher',3,1),(26,'发题与题库','/teacher/publish.html','teacher',4,1),(27,'作业','/teacher/homework.html','teacher',5,1),(28,'大屏','/screen/','teacher',6,1),(29,'教学总览','/teacher/dashboard.html','teacher',7,1),(30,'成绩分析','/report/grades.html','teacher',8,1),(31,'数据导出','/report/','teacher',9,1),(32,'导入导出','/report/import.html','teacher',10,1),(33,'自定义报表','/report/custom.html','teacher',11,1),(34,'竞赛组队','/teacher/competition.html','teacher',12,1),(35,'心情反馈','/teacher/mood.html','teacher',13,1),(36,'课件与附件','/files.html','teacher',14,1),(37,'消息与待办','/message.html','teacher',15,1),(38,'用户管理','/admin/users.html','teacher',16,1),(39,'菜单管理','/admin/menus.html','teacher',17,1),(40,'个人中心','/profile.html','teacher',18,1),(41,'签到','/student/','student',1,1),(42,'答题','/student/answer.html','student',2,1),(43,'课堂心情','/student/mood.html','student',3,1),(44,'我的成绩','/student/grades.html','student',4,1),(45,'课件与附件','/files.html','student',5,1),(46,'消息与待办','/message.html','student',6,1),(47,'个人中心','/profile.html','student',7,1),(54,'答题批次','/student/batch.html','teacher',5,1),(55,'在线练习','/student/practice.html','student',2,1);
/*!40000 ALTER TABLE `menu` ENABLE KEYS */;
DROP TABLE IF EXISTS `message`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `sender_id` bigint DEFAULT NULL COMMENT '发送人，系统消息为空',
  `receiver_id` bigint NOT NULL COMMENT '接收人',
  `title` varchar(100) NOT NULL COMMENT '标题',
  `content` text NOT NULL COMMENT '内容',
  `is_read` tinyint NOT NULL DEFAULT '0' COMMENT '1已读 0未读',
  `create_time` datetime NOT NULL COMMENT '发送时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站内消息';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `message` DISABLE KEYS */;
INSERT INTO `message` VALUES (1,1,2,'第12周作业提醒','第12周作业已经发布，请在 12 月 20 日前提交。',0,'2026-12-08 09:10:00'),(2,1,3,'第12周作业提醒','第12周作业已经发布，请在 12 月 20 日前提交。',1,'2026-12-08 09:10:00'),(3,1,2,'随堂测成绩已公示','第12周随堂测成绩已经公示，可以在“我的成绩”里查看。',0,'2026-12-10 11:05:00'),(4,1,4,'课堂考勤提醒','本周考勤已记录，迟到和请假请在考勤页查看。',0,'2026-12-10 11:10:00'),(5,3,1,'老师，第12周作业已提交','第12周作业已经提交，请老师批改。',0,'2026-12-10 11:20:00'),(6,2,1,'随堂测有一题想确认','第2题我选的 B，想确认一下正确答案。',0,'2026-12-10 11:25:00');
/*!40000 ALTER TABLE `message` ENABLE KEYS */;
DROP TABLE IF EXISTS `mood`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mood` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `batch_id` bigint NOT NULL COMMENT '批次id',
  `mood_type` varchar(20) NOT NULL COMMENT 'happy/calm/confused/tired',
  `reason` varchar(200) DEFAULT NULL COMMENT '匿名理由',
  `create_time` datetime NOT NULL COMMENT '提交时间',
  PRIMARY KEY (`id`),
  KEY `idx_mood_batch` (`batch_id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='心情反馈记录（匿名）';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `mood` DISABLE KEYS */;
INSERT INTO `mood` VALUES (1,1,'happy',NULL,'2026-12-10 10:10:10'),(2,1,'calm',NULL,'2026-12-10 10:10:15'),(3,1,'calm',NULL,'2026-12-10 10:10:20'),(4,1,'confused','需求分类还不太清楚','2026-12-10 10:10:30'),(5,1,'happy',NULL,'2026-12-10 10:10:40');
/*!40000 ALTER TABLE `mood` ENABLE KEYS */;
DROP TABLE IF EXISTS `mood_batch`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `mood_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `classroom_id` bigint NOT NULL COMMENT '课堂id',
  `question` varchar(200) DEFAULT NULL COMMENT '采集问题',
  `emojis` varchar(100) DEFAULT 'happy,calm,confused,tired' COMMENT '允许的表情',
  `start_time` datetime NOT NULL COMMENT '开始时间',
  `end_time` datetime DEFAULT NULL COMMENT '结束时间',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1进行中 0已结束/删除',
  `create_by` bigint DEFAULT NULL COMMENT '发起人 user.id',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='心情采集批次';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `mood_batch` DISABLE KEYS */;
INSERT INTO `mood_batch` VALUES (1,1,'你现在的听课状态怎么样？','happy,calm,confused,tired','2026-12-10 10:10:00','2026-12-31 23:59:59',1,1);
/*!40000 ALTER TABLE `mood_batch` ENABLE KEYS */;
DROP TABLE IF EXISTS `report_access`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `report_access` (
  `teacher_id` bigint NOT NULL,
  `report_type` varchar(20) NOT NULL,
  `access_count` bigint NOT NULL DEFAULT '0',
  `total_ms` bigint NOT NULL DEFAULT '0',
  `last_time` datetime NOT NULL,
  PRIMARY KEY (`teacher_id`,`report_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `report_access` DISABLE KEYS */;
INSERT INTO `report_access` VALUES (1,'answer',6,580,'2026-12-10 12:21:00'),(1,'checkin',10,657,'2026-12-17 22:40:16'),(1,'classroom',4,410,'2026-12-10 12:23:00'),(1,'grade',6,725,'2026-12-17 22:40:16');
/*!40000 ALTER TABLE `report_access` ENABLE KEYS */;
DROP TABLE IF EXISTS `todo`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `todo` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '所属用户',
  `title` varchar(100) NOT NULL COMMENT '标题',
  `content` text COMMENT '内容',
  `deadline` datetime DEFAULT NULL COMMENT '截止时间',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0未完成 1已完成',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='待办事项';
/*!40101 SET character_set_client = @saved_cs_client */;

/*!40000 ALTER TABLE `todo` DISABLE KEYS */;
INSERT INTO `todo` VALUES (1,1,'准备第13周课件','补需求变更案例','2026-12-15 18:00:00',0,'2026-12-09 09:00:00'),(2,1,'批改第12周作业','还有 2 份未批改','2026-12-16 18:00:00',0,'2026-12-10 09:00:00'),(3,2,'完成第12周作业','需求分析报告','2026-12-20 23:59:00',0,'2026-12-08 10:00:00'),(4,2,'复习非功能需求','看第 2 章','2026-12-18 20:00:00',1,'2026-12-08 10:10:00');
/*!40000 ALTER TABLE `todo` ENABLE KEYS */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

