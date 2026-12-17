<template>
  <div class="app-container dash-page">
    <el-card shadow="never" class="dash-hero">
      <template #header>
        <div class="hero-head">
          <div class="hero-heading">
            <span class="hero-title">教学数据总览与学情分析</span>
            <span class="hero-sub">模块 30 · 课堂学情总览 · 手动刷新 / CSV 导出</span>
          </div>
          <div class="hero-actions">
            <el-button type="primary" :icon="Refresh" :loading="loading" :disabled="!currentId" @click="refreshData">
              刷新数据
            </el-button>
            <el-button :icon="Download" :loading="exporting" :disabled="!currentId" @click="exportCsv">导出 CSV</el-button>
          </div>
        </div>
      </template>
      <div class="hero-body">
        <div class="class-picker">
          <span class="picker-label">当前课堂</span>
          <el-select
            v-model="currentId"
            placeholder="请选择课堂"
            class="class-select"
            :loading="classLoading"
            @change="onClassroomChange"
          >
            <el-option
              v-for="c in classrooms"
              :key="c.id"
              :label="c.name + '（口令 ' + (c.code || '—') + '）'"
              :value="c.id"
            />
          </el-select>
          <el-tag v-if="currentClassroom" effect="plain" round class="code-tag">
            课堂口令 <b>{{ currentClassroom.code || '—' }}</b>
          </el-tag>
          <span class="tip-line">切换课堂后自动保存，其他教学页同步当前课堂。</span>
        </div>
        <div class="hero-status">
          <span v-if="lastUpdated" class="status-pill"><i class="status-dot"></i>数据更新于 {{ lastUpdated }}</span>
          <span v-else-if="loading || classLoading" class="status-pill is-muted">
            <i class="status-dot is-loading"></i>正在汇总学情数据…
          </span>
          <span v-else class="status-pill is-muted"><i class="status-dot"></i>等待读取数据</span>
        </div>
      </div>
      <div class="hero-foot">
        <span class="foot-label">统计口径</span>
        <span>签到率 = 已签到人数 / 学生总数</span>
        <span>参与度 = 答题人数 / 学生总数</span>
        <span>完成率 = 答题人数 / 已签到人数</span>
        <span>正确率 = 答对次数 / 答题总次数</span>
      </div>
    </el-card>

    <el-alert
      v-if="errorText && overview"
      type="error"
      :title="errorText"
      show-icon
      :closable="false"
      class="mt12"
    />

    <!-- 首次加载 / 无数据空态 -->
    <el-card v-if="!overview" shadow="never" class="empty-card mt12">
      <div v-loading="loading || classLoading" class="empty-wrap">
        <el-empty v-if="!loading && !classLoading" :description="emptyDescription" :image-size="96">
          <el-button v-if="currentId" type="primary" :icon="Refresh" @click="refreshData">重新加载</el-button>
          <el-button v-else-if="!classLoading" :icon="Refresh" @click="initPage">刷新课堂列表</el-button>
        </el-empty>
        <div v-else class="loading-hold"></div>
      </div>
    </el-card>

    <div v-else v-loading="loading" element-loading-text="正在汇总学情数据…" class="dash-body">
      <!-- KPI 指标卡 -->
      <section class="kpi-grid" aria-label="课堂核心指标">
        <div v-for="k in kpiCards" :key="k.label" class="kpi-card" :class="'tone-' + k.tone">
          <div class="kpi-top">
            <span class="kpi-label">{{ k.label }}</span>
            <span class="kpi-icon"><el-icon><component :is="k.icon" /></el-icon></span>
          </div>
          <div class="kpi-value">{{ k.value }}<span v-if="k.unit" class="kpi-unit">{{ k.unit }}</span></div>
          <div class="kpi-sub">{{ k.sub }}</div>
        </div>
      </section>

      <!-- 预警提示 -->
      <section class="warn-section" aria-label="预警提示">
        <div v-if="warnings.length" class="warn-panel">
          <div class="warn-head">
            <span class="warn-title"><el-icon><WarningFilled /></el-icon>预警提示</span>
            <span class="warn-count">{{ warnings.length }} 条</span>
          </div>
          <ul class="warn-list">
            <li v-for="(w, i) in warnings" :key="i">{{ w }}</li>
          </ul>
        </div>
        <div v-else class="ok-panel">
          <el-icon><CircleCheckFilled /></el-icon>
          <span>各项指标正常，暂无预警。</span>
        </div>
      </section>

      <!-- 签到趋势 + 选项分布（横向条形图） -->
      <section class="charts-grid">
        <div class="chart-card">
          <div class="chart-head">
            <div>
              <span class="chart-title">签到趋势</span>
              <span class="chart-sub">按天统计签到人数</span>
            </div>
            <span class="chart-badge">单位：人</span>
          </div>
          <div v-if="trendRows.length" class="bar-list">
            <div v-for="t in trendRows" :key="t.day" class="bar-row trend-row">
              <span class="bar-label trend-label" :title="t.day">
                <el-icon><Calendar /></el-icon>{{ t.day }}
              </span>
              <div class="bar-track">
                <div class="bar-fill trend-fill" :style="{ width: t.width + '%' }"></div>
              </div>
              <span class="bar-val"><b>{{ t.count }}</b> 人</span>
            </div>
          </div>
          <div v-else class="chart-empty">
            <el-icon><Calendar /></el-icon>
            <span>暂无签到数据</span>
          </div>
        </div>

        <div class="chart-card">
          <div class="chart-head">
            <div>
              <span class="chart-title">选项分布</span>
              <span class="chart-sub">各选项被选次数 · 横向条形图</span>
            </div>
            <span class="chart-badge">共 {{ optionTotal }} 次</span>
          </div>
          <div v-if="hasOptionData" class="bar-list">
            <div v-for="o in optionRows" :key="o.key" class="bar-row option-row">
              <span class="bar-label option-label"><span class="option-key">{{ o.key }}</span>选项 {{ o.key }}</span>
              <div class="bar-track">
                <div class="bar-fill option-fill" :class="'opt-' + o.key.toLowerCase()" :style="{ width: o.width + '%' }"></div>
              </div>
              <span class="bar-val"><b>{{ o.count }}</b> 次 · {{ o.percent }}%</span>
            </div>
          </div>
          <div v-else class="chart-empty">
            <el-icon><DataAnalysis /></el-icon>
            <span>暂无答题数据</span>
          </div>
        </div>
      </section>

      <!-- 逐题正确率 -->
      <section class="chart-card rate-card" aria-label="逐题正确率">
        <div class="chart-head">
          <div>
            <span class="chart-title">逐题正确率</span>
            <span class="chart-sub">答对人数 / 作答人数 · 按题目顺序</span>
          </div>
          <span class="chart-badge">共 {{ rateRows.length }} 题</span>
        </div>
        <div v-if="rateRows.length" class="bar-list rate-list">
          <div v-for="r in rateRows" :key="r.exerciseId ?? r.no" class="bar-row rate-row">
            <span class="bar-label rate-label" :title="'第' + r.no + '题 ' + (r.title || '')">
              <span class="q-no-badge">{{ r.no }}</span>
              <span class="q-title-text">{{ r.title || '未命名题目' }}</span>
            </span>
            <div class="bar-track">
              <div class="bar-fill rate-fill" :class="'tone-' + r.tone" :style="{ width: r.width + '%' }"></div>
            </div>
            <span class="bar-val rate-val">
              <template v-if="r.total > 0"><b>{{ r.rate }}%</b><span class="sub">（{{ r.correct }}/{{ r.total }}）</span></template>
              <template v-else><b class="is-empty">暂无作答</b></template>
            </span>
          </div>
        </div>
        <div v-else class="chart-empty">
          <el-icon><DataAnalysis /></el-icon>
          <span>老师还没有发题</span>
        </div>
      </section>

      <!-- 学生画像 -->
      <section class="student-card" aria-label="学生画像">
        <div class="student-head">
          <div class="student-heading">
            <div>
              <span class="chart-title">学生画像</span>
              <span class="chart-sub">有签到或答题记录的学生 · 按活跃度降序</span>
            </div>
            <div class="student-counts">
              <span class="count-chip">共 <b>{{ students.length }}</b> 人</span>
              <span class="count-chip is-risk">需关注 <b>{{ atRiskCount }}</b> 人</span>
            </div>
          </div>
          <div class="student-filters">
            <el-input
              v-model="studentKeyword"
              placeholder="搜索学生姓名"
              clearable
              :prefix-icon="Search"
              class="student-search"
            />
            <el-select v-model="studentRisk" placeholder="全部风险" class="risk-select">
              <el-option label="全部风险" value="" />
              <el-option label="需关注" value="需关注" />
              <el-option label="正常" value="正常" />
            </el-select>
            <el-button v-if="studentKeyword || studentRisk" text type="primary" @click="resetStudentFilters">重置筛选</el-button>
          </div>
        </div>

        <el-table
          :data="filteredStudents"
          border
          stripe
          row-key="studentId"
          class="student-table"
          :empty-text="studentEmptyText"
        >
          <el-table-column label="姓名" min-width="102" fixed="left">
            <template #default="{ row }">
              <div class="student-name">
                <span class="avatar">{{ initialOf(row.name) }}</span>
                <span>{{ row.name }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="签到" width="62" align="center">
            <template #default="{ row }">{{ row.checkinCount }}<span class="unit">次</span></template>
          </el-table-column>
          <el-table-column label="答题" width="62" align="center">
            <template #default="{ row }">{{ row.answerCount }}<span class="unit">次</span></template>
          </el-table-column>
          <el-table-column label="答对" width="62" align="center">
            <template #default="{ row }">{{ row.correctCount }}<span class="unit">次</span></template>
          </el-table-column>
          <el-table-column label="正确率" width="132">
            <template #default="{ row }">
              <div class="rate-cell">
                <el-progress
                  :percentage="clampRate(row.correctRate)"
                  :stroke-width="7"
                  :show-text="false"
                  :color="rateColor(row.correctRate)"
                />
                <span class="rate-text" :class="'is-' + rateTone(row.correctRate)">{{ row.correctRate }}%</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="活跃度" width="76" align="center">
            <template #default="{ row }"><span class="active-score">{{ row.activeScore }}</span></template>
          </el-table-column>
          <el-table-column label="最近签到" width="102" align="center">
            <template #default="{ row }">
              <span :class="{ muted: !row.lastCheckin }">{{ row.lastCheckin || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="强项" min-width="200">
            <template #default="{ row }">
              <div v-if="row.strongPoints.length" class="point-list">
                <div v-for="(p, i) in row.strongPoints" :key="i" class="point-item is-strong">
                  <span class="point-sign">+</span><span>{{ p }}</span>
                </div>
              </div>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="薄弱项" min-width="200">
            <template #default="{ row }">
              <div v-if="row.weakPoints.length" class="point-list">
                <div v-for="(p, i) in row.weakPoints" :key="i" class="point-item is-weak">
                  <span class="point-sign">−</span><span>{{ p }}</span>
                </div>
              </div>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="风险" width="86" align="center" fixed="right">
            <template #default="{ row }">
              <el-tag :type="row.risk === '需关注' ? 'danger' : 'success'" effect="light" round size="small">
                {{ row.risk || '正常' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <div class="student-foot">
          显示 {{ filteredStudents.length }} / {{ students.length }} 人 · 活跃度 = 签到次数 + 答题次数 × 2；正确率低于 60% 或缺签到 / 答题时标记「需关注」。
        </div>
      </section>

      <div class="page-foot">
        数据来源：课堂签到、题目作答与系统学生账号；统计为实时聚合，点击右上角「刷新数据」获取最新结果。
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Calendar,
  Check,
  CircleCheck,
  CircleCheckFilled,
  DataAnalysis,
  Download,
  EditPen,
  Refresh,
  Search,
  Tickets,
  User,
  WarningFilled
} from '@element-plus/icons-vue'
import { bizDownload, bizGet, getClassroomId, setCurrentClassroom } from '@/utils/biz'

const num = (v) => {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}
const clamp = (n, min, max) => Math.min(max, Math.max(min, n))

/* ------------------------------ 课堂选择 ------------------------------ */
const classrooms = ref([])
const classLoading = ref(true)
const listError = ref('')
const currentId = ref(getClassroomId())
const currentClassroom = computed(() => classrooms.value.find(c => Number(c.id) === Number(currentId.value)) || null)

/* ------------------------------ 数据状态 ------------------------------ */
const overview = ref(null)
const students = ref([])
const loading = ref(false)
const exporting = ref(false)
const lastUpdated = ref('')
const errorText = ref('')
const studentKeyword = ref('')
const studentRisk = ref('')
let loadSeq = 0

const metrics = computed(() => overview.value?.metrics || {})
const warnings = computed(() => (Array.isArray(overview.value?.warnings) ? overview.value.warnings : []))

const kpiCards = computed(() => {
  const m = metrics.value
  return [
    { label: '学生总数', value: num(m.studentCount), unit: '人', sub: '系统学生账号数', icon: User, tone: 'blue' },
    { label: '已签到', value: num(m.checkinCount), unit: '人', sub: '签到率 ' + num(m.checkinRate) + '%', icon: Check, tone: 'green' },
    { label: '答题次数', value: num(m.answerCount), unit: '次', sub: '参与度 ' + num(m.participationRate) + '%', icon: EditPen, tone: 'cyan' },
    { label: '答对次数', value: num(m.correctCount), unit: '次', sub: '正确率 ' + num(m.correctRate) + '%', icon: CircleCheck, tone: 'purple' },
    { label: '完成率', value: num(m.completionRate), unit: '%', sub: '答题人数 / 签到人数', icon: DataAnalysis, tone: 'orange' },
    { label: '题目数', value: num(m.exerciseCount), unit: '题', sub: '本课堂已发题目', icon: Tickets, tone: 'indigo' }
  ]
})

const trendRows = computed(() => {
  const list = Array.isArray(overview.value?.checkinTrend) ? overview.value.checkinTrend : []
  const rows = list.map(t => ({ day: String(t?.day || '—'), count: num(t?.count) }))
  const max = Math.max(1, ...rows.map(r => r.count))
  return rows.map(r => ({
    ...r,
    width: r.count > 0 ? Math.max(4, Math.round(r.count / max * 100)) : 0
  }))
})

const optionRows = computed(() => {
  const counts = overview.value?.optionCount && typeof overview.value.optionCount === 'object'
    ? overview.value.optionCount
    : {}
  const keys = ['A', 'B', 'C', 'D']
  const values = keys.map(k => num(counts[k]))
  const total = values.reduce((a, b) => a + b, 0)
  const max = Math.max(0, ...values)
  return keys.map((k, i) => ({
    key: k,
    count: values[i],
    width: max > 0 && values[i] > 0 ? Math.max(4, Math.round(values[i] / max * 100)) : 0,
    percent: total > 0 ? Math.round(values[i] / total * 100) : 0
  }))
})
const optionTotal = computed(() => optionRows.value.reduce((sum, o) => sum + o.count, 0))
const hasOptionData = computed(() => optionTotal.value > 0)

const rateRows = computed(() => {
  const list = Array.isArray(overview.value?.exerciseRates) ? overview.value.exerciseRates : []
  return list.map((r, i) => {
    const total = num(r.total)
    const correct = num(r.correct)
    const rate = clamp(Math.round(num(r.rate)), 0, 100)
    const tone = total === 0 ? 'none' : rate >= 80 ? 'good' : rate >= 60 ? 'mid' : 'low'
    return {
      exerciseId: r.exerciseId,
      no: i + 1,
      title: r.title || '',
      total,
      correct,
      rate,
      tone,
      width: total > 0 ? rate : 0
    }
  })
})

const atRiskCount = computed(() => students.value.filter(s => s.risk === '需关注').length)
const filteredStudents = computed(() => {
  const kw = studentKeyword.value.trim().toLowerCase()
  return students.value.filter(s => {
    if (studentRisk.value && s.risk !== studentRisk.value) return false
    if (kw && !String(s.name || '').toLowerCase().includes(kw)) return false
    return true
  })
})
const studentEmptyText = computed(() => {
  if (!students.value.length) return '暂无签到或答题记录'
  return '没有符合筛选条件的学生'
})

const emptyDescription = computed(() => {
  if (classLoading.value) return '正在读取课堂列表…'
  if (!classrooms.value.length) return listError.value || '暂无课堂，请先到「建课与课堂」创建课堂'
  if (errorText.value) return errorText.value
  if (loading.value) return '正在汇总学情数据…'
  return '暂无学情数据'
})

const nowText = () => {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds())
}

function normalizeStudentRow(r) {
  return {
    ...r,
    checkinCount: num(r.checkinCount),
    answerCount: num(r.answerCount),
    correctCount: num(r.correctCount),
    correctRate: clamp(Math.round(num(r.correctRate)), 0, 100),
    activeScore: num(r.activeScore),
    lastCheckin: r.lastCheckin || '',
    strongPoints: Array.isArray(r.strongPoints) ? r.strongPoints.filter(Boolean) : [],
    weakPoints: Array.isArray(r.weakPoints) ? r.weakPoints.filter(Boolean) : [],
    risk: r.risk || '正常'
  }
}

function clampRate(v) {
  return clamp(Math.round(num(v)), 0, 100)
}
function rateTone(v) {
  const r = num(v)
  return r < 60 ? 'low' : r < 75 ? 'mid' : 'good'
}
function rateColor(v) {
  const tone = rateTone(v)
  return tone === 'low' ? '#f56c6c' : tone === 'mid' ? '#e6a23c' : '#67c23a'
}
function initialOf(name) {
  const s = String(name || '').trim()
  return s ? s.slice(0, 1) : '?'
}

/* ------------------------------ 读取 ------------------------------ */
async function loadClassrooms() {
  classLoading.value = true
  listError.value = ''
  try {
    const res = await bizGet('classroom/list')
    if (res && res.code === 200 && Array.isArray(res.data)) {
      classrooms.value = res.data
      if (!classrooms.value.length) {
        currentId.value = null
        return
      }
      let row = classrooms.value.find(c => Number(c.id) === Number(currentId.value))
      if (!row) {
        row = classrooms.value[0]
        currentId.value = Number(row.id)
      }
      setCurrentClassroom(row)
    } else {
      classrooms.value = []
      currentId.value = null
      listError.value = (res && res.msg) || '课堂列表读取失败，请稍后重试。'
    }
  } catch (e) {
    classrooms.value = []
    currentId.value = null
    listError.value = '课堂列表读取失败，请检查后端服务或稍后重试。'
  } finally {
    classLoading.value = false
  }
}

async function loadDashboard() {
  if (!currentId.value) return
  const seq = ++loadSeq
  const classroomId = currentId.value
  loading.value = true
  try {
    const [ovRes, stuRes] = await Promise.allSettled([
      bizGet('dashboard/overview', { classroomId }),
      bizGet('dashboard/students', { classroomId })
    ])
    if (seq !== loadSeq) return
    let err = ''
    let overviewOk = false
    if (ovRes.status === 'fulfilled' && ovRes.value && ovRes.value.code === 200) {
      overview.value = ovRes.value.data || {}
      overviewOk = true
    } else {
      err = ovRes.status === 'fulfilled'
        ? ((ovRes.value && ovRes.value.msg) || '总览数据读取失败')
        : '总览数据读取失败，请检查后端服务'
    }
    if (stuRes.status === 'fulfilled' && stuRes.value && stuRes.value.code === 200) {
      const raw = Array.isArray(stuRes.value.data) ? stuRes.value.data : []
      students.value = raw.map(normalizeStudentRow)
    } else {
      students.value = []
      if (!err) {
        err = stuRes.status === 'fulfilled'
          ? ((stuRes.value && stuRes.value.msg) || '学生画像读取失败')
          : '学生画像读取失败，请检查后端服务'
      }
    }
    if (overviewOk) lastUpdated.value = nowText()
    errorText.value = err
  } catch (e) {
    if (seq === loadSeq) errorText.value = '学情数据读取失败，请稍后重试'
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

async function initPage() {
  listError.value = ''
  await loadClassrooms()
  if (currentId.value) {
    await loadDashboard()
  } else {
    overview.value = null
    students.value = []
    loading.value = false
  }
}

function refreshData() {
  if (loading.value) return
  if (!currentId.value) {
    initPage()
    return
  }
  loadDashboard()
}

async function onClassroomChange(id) {
  const row = classrooms.value.find(c => Number(c.id) === Number(id))
  if (row) setCurrentClassroom(row)
  // 让旧请求失效，清空上一个课堂的数据后再读新课堂
  loadSeq++
  overview.value = null
  students.value = []
  loading.value = false
  lastUpdated.value = ''
  errorText.value = ''
  studentKeyword.value = ''
  studentRisk.value = ''
  await loadDashboard()
}

function resetStudentFilters() {
  studentKeyword.value = ''
  studentRisk.value = ''
}

/* ------------------------------ 导出 ------------------------------ */
async function exportCsv() {
  if (!currentId.value || exporting.value) return
  exporting.value = true
  const code = currentClassroom.value?.code || currentId.value
  try {
    await bizDownload('dashboard/export', { classroomId: currentId.value }, 'dashboard_' + code + '.csv')
    ElMessage.success('学情 CSV 已开始下载')
  } catch (e) {
    // 请求拦截器已统一提示错误
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  initPage()
})
</script>

<style scoped>
.dash-page {
  padding: 16px;
}
.mt12 {
  margin-top: 12px;
}
.dash-hero {
  border-radius: 12px;
  border: 1px solid #e4edf8;
  background: linear-gradient(135deg, #ffffff 0%, #f5f9ff 100%);
}
.dash-hero :deep(.el-card__header) {
  padding: 15px 20px;
  border-bottom: 1px solid #e8f0fa;
}
.hero-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.hero-title {
  font-size: 21px;
  font-weight: 700;
  color: #16283f;
  letter-spacing: 0.2px;
}
.hero-sub {
  margin-left: 10px;
  color: #7b8ba0;
  font-size: 13px;
}
.hero-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.hero-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
.hero-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.class-picker {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  min-width: 0;
}
.picker-label {
  font-size: 13px;
  color: #52647a;
  font-weight: 600;
  flex: none;
}
.class-select {
  width: 296px;
}
.code-tag {
  border-color: #cfe3ff;
  background: #f0f7ff;
  color: #3b6fa8;
}
.code-tag b {
  color: #1677ff;
  font-family: Consolas, 'Courier New', monospace;
  letter-spacing: 0.5px;
  margin-left: 2px;
}
.tip-line {
  font-size: 12px;
  color: #8a98ab;
}
.hero-status {
  flex: none;
}
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 12px;
  border-radius: 999px;
  background: #f2fbf5;
  border: 1px solid #cdeeda;
  color: #1f7a49;
  font-size: 12.5px;
  font-weight: 500;
  white-space: nowrap;
}
.status-pill.is-muted {
  background: #f5f8fc;
  border-color: #e4ecf5;
  color: #7d8da2;
}
.status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #22c55e;
  box-shadow: 0 0 0 3px rgba(34, 197, 94, 0.14);
  flex: none;
}
.status-pill.is-muted .status-dot {
  background: #a8b7c7;
  box-shadow: none;
}
.status-pill .status-dot.is-loading {
  background: #3b82f6;
  animation: blink 1.1s ease-in-out infinite;
}
@keyframes blink {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.25;
  }
}
.hero-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 5px 14px;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed #e4ebf4;
  font-size: 12px;
  color: #8b99ab;
  line-height: 1.6;
}
.foot-label {
  color: #52647a;
  font-weight: 600;
}

/* ------------------------------ 空态 ------------------------------ */
.empty-card {
  border-radius: 14px;
  border: 1px solid #e7eef7;
}
.empty-wrap {
  min-height: 260px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.loading-hold {
  width: 100%;
  height: 240px;
}

/* ------------------------------ KPI ------------------------------ */
.dash-body {
  min-height: 320px;
}
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-top: 14px;
}
.kpi-card {
  position: relative;
  background: #ffffff;
  border: 1px solid #e7eef7;
  border-radius: 14px;
  padding: 14px 15px 13px 17px;
  overflow: hidden;
  box-shadow: 0 4px 14px rgba(31, 74, 125, 0.04);
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}
.kpi-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  background: var(--tone, #409eff);
  opacity: 0.88;
}
.kpi-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 22px rgba(31, 74, 125, 0.09);
}
.tone-blue {
  --tone: #3b82f6;
  --tone-bg: #eff6ff;
}
.tone-green {
  --tone: #16a34a;
  --tone-bg: #eefaf2;
}
.tone-cyan {
  --tone: #0891b2;
  --tone-bg: #ecfeff;
}
.tone-purple {
  --tone: #7c3aed;
  --tone-bg: #f5f3ff;
}
.tone-orange {
  --tone: #ea580c;
  --tone-bg: #fff7ed;
}
.tone-indigo {
  --tone: #4f46e5;
  --tone-bg: #eef2ff;
}
.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.kpi-label {
  font-size: 13px;
  color: #6b7c92;
  font-weight: 600;
}
.kpi-icon {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--tone-bg);
  color: var(--tone);
  font-size: 16px;
  flex: none;
}
.kpi-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 700;
  color: #1b2f48;
  line-height: 1.15;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.2px;
}
.kpi-unit {
  font-size: 13px;
  font-weight: 500;
  color: #8695a8;
  margin-left: 3px;
}
.kpi-sub {
  margin-top: 5px;
  font-size: 12px;
  color: #8b99ab;
  line-height: 1.4;
}

/* ------------------------------ 预警 ------------------------------ */
.warn-section {
  margin-top: 14px;
}
.warn-panel {
  border: 1px solid #fde3b8;
  background: linear-gradient(135deg, #fffaf1, #fff7e8);
  border-radius: 14px;
  padding: 13px 16px;
}
.warn-head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.warn-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 700;
  color: #b45309;
}
.warn-title .el-icon {
  font-size: 17px;
  color: #f59e0b;
}
.warn-count {
  font-size: 12px;
  color: #b45309;
  background: #ffedd5;
  border-radius: 999px;
  padding: 1px 8px;
  font-weight: 600;
}
.warn-list {
  margin: 7px 0 0;
  padding: 0 0 0 26px;
  display: grid;
  gap: 4px;
  color: #8a5a1a;
  font-size: 13px;
  line-height: 1.65;
}
.warn-list li::marker {
  color: #f59e0b;
}
.ok-panel {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 16px;
  border-radius: 14px;
  border: 1px solid #c8efd8;
  background: linear-gradient(135deg, #f3fcf7, #eefaf3);
  color: #1f7a49;
  font-size: 13.5px;
  font-weight: 600;
}
.ok-panel .el-icon {
  font-size: 18px;
  color: #22c55e;
}

/* ------------------------------ 图表 ------------------------------ */
.charts-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  margin-top: 14px;
  align-items: stretch;
}
.chart-card {
  background: #ffffff;
  border: 1px solid #e7eef7;
  border-radius: 14px;
  padding: 16px 18px;
  box-shadow: 0 4px 14px rgba(31, 74, 125, 0.04);
  min-width: 0;
}
.rate-card {
  margin-top: 14px;
}
.chart-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}
.chart-title {
  font-size: 15px;
  font-weight: 700;
  color: #1b2d44;
}
.chart-sub {
  margin-left: 8px;
  font-size: 12px;
  color: #8b99ab;
}
.chart-badge {
  flex: none;
  font-size: 12px;
  color: #6b7c92;
  background: #f3f7fc;
  border: 1px solid #e4edf8;
  border-radius: 999px;
  padding: 2px 9px;
  white-space: nowrap;
}
.bar-list {
  display: flex;
  flex-direction: column;
  gap: 11px;
}
.bar-row {
  display: grid;
  align-items: center;
  gap: 10px;
}
.trend-row {
  grid-template-columns: 110px minmax(0, 1fr) 64px;
}
.option-row {
  grid-template-columns: 76px minmax(0, 1fr) 116px;
}
.rate-row {
  grid-template-columns: minmax(170px, 34%) minmax(0, 1fr) minmax(132px, 160px);
}
.bar-label {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #53657b;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.trend-label {
  font-variant-numeric: tabular-nums;
  color: #42566d;
}
.trend-label .el-icon {
  color: #8fb3d9;
  flex: none;
}
.option-label {
  color: #42566d;
  font-weight: 600;
}
.option-key {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border-radius: 7px;
  background: #eef4fc;
  color: #3b6fa8;
  font-size: 12px;
  font-weight: 700;
  flex: none;
}
.bar-track {
  position: relative;
  height: 12px;
  border-radius: 999px;
  background: #eef3f9;
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #409eff, #69b7ff);
  transition: width 0.5s cubic-bezier(0.22, 0.8, 0.24, 1);
}
.trend-fill {
  background: linear-gradient(90deg, #38bdf8, #60a5fa);
}
.option-fill.opt-a {
  background: linear-gradient(90deg, #3b82f6, #60a5fa);
}
.option-fill.opt-b {
  background: linear-gradient(90deg, #10b981, #34d399);
}
.option-fill.opt-c {
  background: linear-gradient(90deg, #f59e0b, #fbbf24);
}
.option-fill.opt-d {
  background: linear-gradient(90deg, #8b5cf6, #a78bfa);
}
.bar-val {
  text-align: right;
  font-size: 12px;
  color: #7d8da2;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}
.bar-val b {
  font-size: 16px;
  color: #1e2f45;
  font-weight: 700;
  margin-right: 2px;
}
.bar-val .sub {
  font-size: 11px;
  color: #9aa8b8;
}
.rate-list {
  gap: 13px;
}
.q-no-badge {
  flex: none;
  min-width: 22px;
  height: 22px;
  padding: 0 5px;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #eef4fc;
  color: #3b6fa8;
  font-size: 12px;
  font-weight: 700;
}
.q-title-text {
  overflow: hidden;
  text-overflow: ellipsis;
}
.rate-fill.tone-good {
  background: linear-gradient(90deg, #22c55e, #4ade80);
}
.rate-fill.tone-mid {
  background: linear-gradient(90deg, #3b82f6, #60a5fa);
}
.rate-fill.tone-low {
  background: linear-gradient(90deg, #f97316, #fb923c);
}
.rate-fill.tone-none {
  background: #d5dde7;
}
.rate-val b {
  font-size: 15px;
}
.rate-val b.is-empty {
  font-size: 12px;
  font-weight: 500;
  color: #a0adbd;
}
.chart-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 132px;
  color: #a0adbd;
  font-size: 13px;
}
.chart-empty .el-icon {
  font-size: 26px;
  color: #c5d2e0;
}

/* ------------------------------ 学生画像 ------------------------------ */
.student-card {
  margin-top: 14px;
  background: #ffffff;
  border: 1px solid #e7eef7;
  border-radius: 14px;
  padding: 16px 18px 14px;
  box-shadow: 0 4px 14px rgba(31, 74, 125, 0.04);
}
.student-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.student-heading {
  display: flex;
  flex-direction: column;
  gap: 7px;
  min-width: 0;
}
.student-counts {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.count-chip {
  font-size: 12px;
  color: #60748b;
  background: #f4f8fd;
  border: 1px solid #e5eef8;
  border-radius: 999px;
  padding: 2px 10px;
  line-height: 1.6;
}
.count-chip b {
  color: #1b2d44;
  font-size: 13px;
}
.count-chip.is-risk {
  background: #fff5f5;
  border-color: #fde2e2;
  color: #b45454;
}
.count-chip.is-risk b {
  color: #dc2626;
}
.student-filters {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.student-filters :deep(.el-button + .el-button) {
  margin-left: 0;
}
.student-search {
  width: 188px;
}
.risk-select {
  width: 126px;
}
.student-table {
  border-radius: 8px;
}
.student-table :deep(th.el-table__cell) {
  background: #f6f9fd;
  color: #455a72;
  font-weight: 600;
}
.student-table :deep(.el-table__cell) {
  padding: 9px 0;
  vertical-align: top;
}
.student-table :deep(.cell) {
  line-height: 1.55;
}
.student-name {
  display: flex;
  align-items: center;
  gap: 7px;
  font-weight: 600;
  color: #1e2f45;
}
.avatar {
  flex: none;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #e0efff, #cfe4ff);
  color: #2563eb;
  font-size: 12px;
  font-weight: 700;
}
.unit {
  font-size: 11px;
  color: #9aa8b8;
  margin-left: 2px;
}
.rate-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 5px;
}
.rate-cell :deep(.el-progress) {
  flex: 1;
  min-width: 36px;
}
.rate-text {
  flex: none;
  width: 38px;
  text-align: right;
  font-size: 12.5px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.rate-text.is-good {
  color: #16a34a;
}
.rate-text.is-mid {
  color: #d97706;
}
.rate-text.is-low {
  color: #dc2626;
}
.active-score {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 30px;
  height: 24px;
  padding: 0 8px;
  border-radius: 7px;
  background: #eff6ff;
  color: #2563eb;
  font-weight: 700;
  font-size: 13px;
}
.point-list {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.point-item {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  font-size: 12px;
  line-height: 1.55;
  color: #4d6078;
}
.point-sign {
  flex: none;
  width: 15px;
  height: 15px;
  border-radius: 5px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  margin-top: 1px;
}
.point-item.is-strong .point-sign {
  background: #eafaf0;
  color: #16a34a;
}
.point-item.is-weak .point-sign {
  background: #fff1f0;
  color: #dc2626;
}
.muted {
  color: #a0adbd;
}
.student-foot {
  margin-top: 10px;
  font-size: 12px;
  line-height: 1.6;
  color: #8b99ab;
}
.page-foot {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.6;
  color: #8b99ab;
  padding: 0 2px;
}

@media (max-width: 1360px) {
  .kpi-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 1080px) {
  .charts-grid {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 860px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .rate-row {
    grid-template-columns: minmax(120px, 40%) minmax(0, 1fr) minmax(108px, 130px);
  }
  .hero-status {
    flex: 1 1 100%;
  }
}
@media (max-width: 560px) {
  .dash-page {
    padding: 12px;
  }
  .kpi-grid {
    grid-template-columns: 1fr;
  }
  .class-select {
    width: 100%;
  }
  .student-filters {
    width: 100%;
  }
  .student-search {
    width: 100%;
  }
  .trend-row {
    grid-template-columns: 92px minmax(0, 1fr) 54px;
  }
  .option-row {
    grid-template-columns: 66px minmax(0, 1fr) 100px;
  }
  .rate-row {
    grid-template-columns: minmax(0, 1fr) 110px;
    row-gap: 5px;
  }
  .rate-row .bar-track {
    grid-column: 1 / -1;
    grid-row: 2;
  }
  .rate-row .bar-val {
    grid-column: 2;
    grid-row: 1;
  }
  .rate-row .bar-label {
    grid-column: 1;
    grid-row: 1;
  }
}
</style>
