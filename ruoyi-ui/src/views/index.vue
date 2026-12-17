<template>
  <div class="app-container biz-home">
    <div class="hero-card">
      <div class="hero-left">
        <div class="eyebrow">移动互动课堂 · RuoYi-Vue 版</div>
        <h1>把课堂互动装进一个平台</h1>
        <p>基于若依（RuoYi-Vue）脚手架改造：Spring Boot + MyBatis + MySQL + Redis + Vue3 + Element Plus。</p>
        <div class="hero-tags">
          <el-tag effect="dark" round>18 个教学模块</el-tag>
          <el-tag effect="plain" round type="success">若依权限 / 菜单 / 代码生成</el-tag>
          <el-tag effect="plain" round type="warning">教师/管理端网页 + 学生微信小程序</el-tag>
          <el-tag effect="plain" round type="info">JWT + Redis</el-tag>
        </div>
        <div class="hero-btns">
          <el-button type="primary" size="large" @click="go('/teaching/dashboard')">进入教学总览</el-button>
          <el-button size="large" @click="go('/teaching/classroom')">课堂管理</el-button>
          <el-button size="large" plain @click="go('/teaching/screen')">打开课堂大屏</el-button>
        </div>
      </div>
      <div class="hero-right">
        <div class="hero-panel">
          <div class="panel-title">当前课堂</div>
          <div class="panel-class">{{ currentClassroom }}</div>
          <div class="panel-code">口令 <b>{{ currentCode }}</b></div>
          <div class="panel-meta">演示账号：teacher / 123456（教师） · stu01 ~ stu06 / 123456（学生）</div>
        </div>
      </div>
    </div>

    <el-row :gutter="14" class="stat-row">
      <el-col v-for="s in statCards" :key="s.label" :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card" :body-style="{ padding: '18px' }">
          <div class="stat-icon" :style="{ background: s.bg, color: s.color }"><el-icon size="22"><component :is="s.icon" /></el-icon></div>
          <div class="stat-info">
            <div class="stat-value">{{ s.value }}<span class="stat-unit">{{ s.unit }}</span></div>
            <div class="stat-label">{{ s.label }}</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="14" class="mt12">
      <el-col :md="15">
        <el-card shadow="never" class="module-card">
          <template #header>
            <div class="card-head"><span>教学模块（18 个 · 对应原项目 18 个模块）</span><el-button link type="primary" @click="go('/teaching/classroom')">查看全部</el-button></div>
          </template>
          <div class="module-grid">
            <div v-for="m in modules" :key="m.path" class="module-tile" @click="go(m.path)">
              <div class="module-ico"><el-icon size="18"><component :is="m.icon" /></el-icon></div>
              <div class="module-name">{{ m.name }}</div>
              <div class="module-desc">{{ m.desc }}</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :md="9">
        <el-card shadow="never" class="module-card">
          <template #header><div class="card-head"><span>框架能力（RuoYi）</span><el-tag size="small" type="success">已接入</el-tag></div></template>
          <ul class="cap-list">
            <li><b>登录与会话</b>：Spring Security + JWT + Redis，令牌 30 分钟自动续期</li>
            <li><b>权限</b>：教师（管理员）/学生角色，菜单与接口 <code>@PreAuthorize</code></li>
            <li><b>菜单管理</b>：教学管理 / 系统管理；可在后台增删改、配权限</li>
            <li><b>用户管理</b>：teacher、stu01~stu06；支持新增、编辑、重置密码、导入导出</li>
            <li><b>端侧分工</b>：教师/管理员用 PC 网页；学生用微信小程序（同一套 /biz 接口、同一批账号）</li>
            <li><b>代码生成 / 字典 / 参数 / 通知公告 / 操作日志 / 登录日志 / 在线用户</b></li>
            <li><b>接口文档</b>：Springdoc / Swagger UI（<a href="/swagger-ui.html" target="_blank">/swagger-ui.html</a>）</li>
          </ul>
          <div class="account-box">
            <div class="account-title">演示账号</div>
            <div><span>教师</span><code>teacher / 123456</code></div>
            <div><span>学生</span><code>stu01 ~ stu06 / 123456（微信小程序登录）</code></div>
            <div><span>当前用户</span><code>{{ userStore.name }}（{{ roleText }}）</code></div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="14" class="mt12">
      <el-col :md="24">
        <el-card shadow="never">
          <template #header><div class="card-head"><span>快速开始</span><span class="sub">按“照片作业”的若依改造方式：菜单管理 → 代码生成 → /biz 接口 → Element Plus 页面</span></div></template>
          <el-steps :active="4" align-center finish-status="success" process-status="process">
            <el-step title="若依底座" description="RuoYi-Vue 3.9.3 + Vue3 / Element Plus" />
            <el-step title="登录 / 角色" description="teacher 管理员、stu01 学生；Redis + JWT" />
            <el-step title="业务模块" description="原 18 个模块迁入 ruoyi-biz，/biz/** 接口" />
            <el-step title="菜单 / 权限" description="教学管理 + 学习中心菜单，@PreAuthorize 鉴权" />
            <el-step title="演示就绪" description="演示数据 + 全流程可跑" />
          </el-steps>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { bizGet, getClassroomId } from '@/utils/biz'
import useUserStore from '@/store/modules/user'

const router = useRouter()
const userStore = useUserStore()
const currentClassroom = ref(localStorage.getItem('classroomName') || '软件工程')
const currentCode = ref(localStorage.getItem('classroomCode') || 'DEMO01')
const overview = ref(null)
const classrooms = ref([])
const roleText = computed(() => (userStore.roles || []).includes('admin') ? '教师 / 管理员' : ((userStore.roles || []).includes('student') ? '学生' : (userStore.roles || []).join(',')))

const statCards = computed(() => {
  const m = overview.value || {}
  return [
    { label: '课堂数', value: classrooms.value.length, unit: '个', icon: 'School', bg: '#e8f3ff', color: '#1677ff' },
    { label: '当前课堂学生', value: m.studentCount ?? '—', unit: '人', icon: 'User', bg: '#e9f8ef', color: '#18a058' },
    { label: '当前课堂答题', value: m.answerCount ?? '—', unit: '次', icon: 'EditPen', bg: '#fff4e6', color: '#e67700' },
    { label: '当前课堂正确率', value: m.correctRate ?? '—', unit: '%', icon: 'TrendCharts', bg: '#f3e8ff', color: '#7c3aed' }
  ]
})

const modules = [
  { name: '建课与课堂', desc: '模块2 · 课堂/口令', path: '/teaching/classroom', icon: 'School' },
  { name: '课堂成员', desc: '模块3 · 成员/导入', path: '/teaching/members', icon: 'UserFilled' },
  { name: '签到考勤', desc: '模块7 · 批次/签到墙', path: '/teaching/attendance', icon: 'Calendar' },
  { name: '题库管理', desc: '模块21 · 发题/题库', path: '/teaching/exercise', icon: 'Notebook' },
  { name: '作业管理', desc: '模块26 · 发布/批改', path: '/teaching/homework', icon: 'Document' },
  { name: '答题批次', desc: '模块10 · 批次/出题', path: '/teaching/batch', icon: 'List' },
  { name: '答卷批改', desc: '模块11 · 监控/改判', path: '/teaching/review', icon: 'Edit' },
  { name: '成绩分析', desc: '模块12 · 分析/公示', path: '/teaching/grade', icon: 'DataAnalysis' },
  { name: '课堂心情', desc: '模块9 · 匿名反馈', path: '/teaching/mood', icon: 'Star' },
  { name: '在线练习', desc: '模块22 · 练习统计', path: '/teaching/practice', icon: 'Reading' },
  { name: '竞赛组队', desc: '模块28 · 队伍/赛果', path: '/teaching/competition', icon: 'Trophy' },
  { name: '课堂大屏', desc: '模块28 · 全屏互动', path: '/teaching/screen', icon: 'Monitor' },
  { name: '教学总览', desc: '模块30 · 学情画像', path: '/teaching/dashboard', icon: 'Odometer' },
  { name: '课件与附件', desc: '模块36 · 上传/引用', path: '/teaching/files', icon: 'FolderOpened' },
  { name: '消息与待办', desc: '模块35 · 消息/待办', path: '/teaching/messages', icon: 'Message' },
  { name: '数据导出', desc: '报表筛选/导出', path: '/teaching/report', icon: 'Download' },
  { name: '导入导出', desc: '模块37 · CSV 校验', path: '/teaching/import', icon: 'UploadFilled' },
  { name: '自定义报表', desc: '模块38 · 自选字段', path: '/teaching/customreport', icon: 'Grid' }
]

const go = (path) => router.push(path)

onMounted(async () => {
  try {
    const [cl, ov] = await Promise.all([
      bizGet('classroom/list', { sortBy: 'id', order: 'asc' }),
      bizGet('dashboard/overview', { classroomId: getClassroomId() })
    ])
    if (cl.code === 200) classrooms.value = cl.data || []
    if (ov.code === 200) overview.value = ov.data?.metrics || null
  } catch (e) { /* 首页统计失败不影响使用 */ }
})
</script>

<style scoped>
.biz-home { padding: 18px; }
.hero-card { display: flex; gap: 24px; justify-content: space-between; padding: 30px 34px; border-radius: 16px; color: #fff; background: radial-gradient(circle at 85% 15%, rgba(90, 170, 255, .35), transparent 38%), linear-gradient(120deg, #123d7a 0%, #1b5fc1 55%, #2f7de1 100%); box-shadow: 0 10px 28px rgba(20, 76, 160, .18); }
.hero-left { flex: 1; min-width: 0; }
.eyebrow { font-size: 13px; letter-spacing: 2px; opacity: .8; margin-bottom: 10px; }
.hero-left h1 { font-size: 32px; font-weight: 800; margin: 0 0 10px; letter-spacing: 1px; }
.hero-left p { margin: 0 0 14px; opacity: .9; font-size: 14px; }
.hero-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 20px; }
.hero-btns { display: flex; flex-wrap: wrap; gap: 10px; }
.hero-right { width: 340px; flex: none; display: flex; align-items: stretch; }
.hero-panel { flex: 1; border-radius: 12px; padding: 20px 22px; background: rgba(255, 255, 255, .12); border: 1px solid rgba(255, 255, 255, .22); backdrop-filter: blur(6px); }
.panel-title { font-size: 12px; letter-spacing: 2px; opacity: .8; }
.panel-class { font-size: 28px; font-weight: 800; margin: 8px 0 4px; }
.panel-code { font-size: 14px; margin-bottom: 10px; }
.panel-code b { font-family: Consolas, monospace; font-size: 20px; letter-spacing: 2px; background: rgba(255,255,255,.18); padding: 1px 8px; border-radius: 6px; }
.panel-meta { font-size: 12px; line-height: 1.7; opacity: .8; border-top: 1px solid rgba(255,255,255,.2); padding-top: 10px; }
.stat-row { margin-top: 14px; }
.stat-card { display: flex; align-items: center; gap: 14px; border-radius: 12px; }
.stat-card :deep(.el-card__body) { display: flex; align-items: center; gap: 14px; width: 100%; }
.stat-icon { width: 46px; height: 46px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex: none; }
.stat-value { font-size: 26px; font-weight: 800; color: #1f2d3d; line-height: 1.1; }
.stat-unit { font-size: 12px; font-weight: 400; color: #909399; margin-left: 3px; }
.stat-label { font-size: 13px; color: #7b8798; margin-top: 3px; }
.mt12 { margin-top: 14px; }
.card-head { display: flex; align-items: center; justify-content: space-between; font-weight: 700; color: #1f2d3d; }
.card-head .sub { font-size: 12px; font-weight: 400; color: #909399; }
.module-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.module-tile { display: flex; flex-direction: column; gap: 2px; padding: 10px 12px; border: 1px solid #eef1f6; border-radius: 10px; cursor: pointer; transition: all .18s; background: #fbfcfe; position: relative; }
.module-tile:hover { border-color: #b8d4ff; background: #f3f8ff; transform: translateY(-1px); }
.module-ico { color: #1677ff; margin-bottom: 2px; }
.module-name { font-size: 14px; font-weight: 600; color: #1f2d3d; }
.module-desc { font-size: 12px; color: #909399; }
.cap-list { margin: 0; padding-left: 18px; color: #4b5563; font-size: 13px; line-height: 1.95; }
.cap-list code { color: #1677ff; background: #f0f7ff; padding: 0 4px; border-radius: 3px; }
.account-box { margin-top: 14px; padding: 12px 14px; background: #f6f9fe; border-radius: 10px; font-size: 13px; display: grid; gap: 5px; }
.account-title { font-weight: 700; color: #1f2d3d; margin-bottom: 2px; }
.account-box span { display: inline-block; width: 64px; color: #7b8798; }
.account-box code { color: #1b5fc1; font-family: Consolas, monospace; }
@media (max-width: 1100px) { .hero-right { display: none; } .module-grid { grid-template-columns: repeat(2, 1fr); } }
</style>
