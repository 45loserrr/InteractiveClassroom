<script setup>
import { computed, onMounted, ref } from 'vue'
import { download, get } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const user = getLoginUser()
const optionKeys = ['A', 'B', 'C', 'D']

const classrooms = ref([])
const classroomState = ref('loading')
const currentId = ref('')
const status = ref('请先选择课堂。')
const overview = ref(null)
const students = ref([])
const dashVisible = ref(false)
const exportReady = ref(false)

const metrics = computed(() => (overview.value && overview.value.metrics) || {})
const kpiCards = computed(() => {
  const m = metrics.value
  return [
    { label: '学生总数', value: m.studentCount, sub: '系统学生账号数' },
    { label: '已签到', value: m.checkinCount + ' 人', sub: '签到率 ' + m.checkinRate + '%' },
    { label: '答题次数', value: m.answerCount + ' 次', sub: '参与度 ' + m.participationRate + '%' },
    { label: '答对次数', value: m.correctCount + ' 次', sub: '正确率 ' + m.correctRate + '%' },
    { label: '完成率', value: m.completionRate + '%', sub: '答题人数 / 签到人数' },
    { label: '题目数', value: m.exerciseCount, sub: '本课堂已发题目' }
  ]
})
const warnings = computed(() => (overview.value && overview.value.warnings) || [])
const warningsClass = computed(() => {
  if (!overview.value) {
    return ''
  }
  return warnings.value.length ? 'notice-error' : 'notice-ok'
})
const checkinBars = computed(() => {
  const trend = (overview.value && overview.value.checkinTrend) || []
  const max = Math.max(...trend.map((item) => item.count))
  return trend.map((item) => ({
    label: item.day + ' 签到',
    text: item.count + ' 人',
    width: barWidth(item.count, max)
  }))
})
const exerciseBars = computed(() => {
  const rates = (overview.value && overview.value.exerciseRates) || []
  return rates.map((item, index) => ({
    label: '第' + (index + 1) + '题 ' + (item.title || ''),
    text: item.rate + '%（' + item.correct + '/' + item.total + '）',
    width: barWidth(item.rate, 100)
  }))
})
const optionMax = computed(() => {
  const counts = (overview.value && overview.value.optionCount) || {}
  return Math.max(...optionKeys.map((key) => counts[key] || 0))
})
const optionHasData = computed(() => optionMax.value > 0)
const optionBars = computed(() => {
  const counts = (overview.value && overview.value.optionCount) || {}
  return optionKeys.map((key) => {
    const n = counts[key] || 0
    return {
      name: key,
      text: n + ' 次',
      width: optionMax.value ? Math.round(n / optionMax.value * 100) : 0
    }
  })
})

function barWidth(value, max) {
  return max > 0 ? Math.round(value / max * 100) : 0
}

async function loadClassrooms() {
  let res
  try {
    res = await get('/api/classroom/list', { teacherId: user.userId })
  } catch (error) {
    classroomState.value = 'error'
    return
  }
  if (!Array.isArray(res.data)) {
    classroomState.value = 'error'
    return
  }
  if (!res.data.length) {
    classroomState.value = 'empty'
    return
  }
  classrooms.value = res.data
  classroomState.value = 'ready'
  currentId.value = String(res.data[0].id)
  load()
}

function onClassroomChange(event) {
  currentId.value = event.target.value
  load()
}

async function load() {
  if (!currentId.value) {
    status.value = '请先选择课堂。'
    return
  }
  status.value = '正在读取统计数据…'
  const [overviewResult, studentsResult] = await Promise.allSettled([
    get('/api/dashboard/overview', { classroomId: currentId.value }),
    get('/api/dashboard/students', { classroomId: currentId.value })
  ])
  if (overviewResult.status !== 'fulfilled') {
    status.value = (overviewResult.reason && overviewResult.reason.message) || '统计读取失败'
    return
  }
  status.value = '数据已更新：' + new Date().toLocaleTimeString()
  dashVisible.value = true
  overview.value = overviewResult.value.data || {}
  students.value = studentsResult.status === 'fulfilled' && Array.isArray(studentsResult.value.data)
    ? studentsResult.value.data
    : []
  exportReady.value = true
}

function exportCsv() {
  if (!exportReady.value || !currentId.value) {
    return
  }
  download('/api/dashboard/export?classroomId=' + currentId.value, 'dashboard.csv').catch(() => {})
}

onMounted(loadClassrooms)
</script>

<template>
  <div class="container">
    <h1 class="page-title">教学数据总览与学情分析</h1>

    <div class="card no-print">
      <div class="form-row" style="display:flex; align-items:center; gap:10px; margin:0;">
        <label for="classroomSelect" style="margin:0;">选择课堂</label>
        <select class="input" id="classroomSelect" style="max-width:300px;" :value="currentId" @change="onClassroomChange">
          <option v-if="classroomState === 'loading'" value="">正在读取课堂…</option>
          <option v-else-if="classroomState === 'error'" value="">课堂列表读取失败</option>
          <option v-else-if="classroomState === 'empty'" value="">还没有课堂，先去建课</option>
          <template v-else>
            <option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name }}（口令 {{ c.code }}）</option>
          </template>
        </select>
        <button class="btn btn-primary" id="loadBtn" @click="load()">刷新数据</button>
        <button class="btn" id="exportBtn" @click="exportCsv()">导出 CSV</button>
      </div>
    </div>

    <div id="status" class="notice">{{ status }}</div>

    <div id="dashBody" :hidden="!dashVisible">
      <section class="card">
        <h2>指标卡 · <span id="kpiClass">{{ metrics.classroomName || '' }}</span></h2>
        <div class="kpi-grid" id="kpiGrid">
          <div class="kpi" v-for="card in kpiCards" :key="card.label">
            <div class="label">{{ card.label }}</div>
            <div class="value">{{ card.value }}</div>
            <div class="sub">{{ card.sub }}</div>
          </div>
        </div>
      </section>

      <section class="card">
        <h2>预警提示</h2>
        <div id="warnings" class="notice" :class="warningsClass">
          <template v-if="!overview">暂无预警。</template>
          <template v-else-if="warnings.length">
            <div class="warn" v-for="(w, index) in warnings" :key="index">· {{ w }}</div>
          </template>
          <template v-else>各项指标正常，暂无预警。</template>
        </div>
      </section>

      <div class="charts">
        <section class="card">
          <h2>签到趋势（按天）</h2>
          <div id="checkinTrend">
            <template v-if="checkinBars.length">
              <div class="bar-row" v-for="(bar, index) in checkinBars" :key="index">
                <span class="name" :title="bar.label">{{ bar.label }}</span>
                <span class="track"><span class="fill" :style="{ width: bar.width + '%' }"></span></span>
                <span class="val">{{ bar.text }}</span>
              </div>
            </template>
            <p v-else class="muted">暂无签到数据</p>
          </div>
        </section>
        <section class="card">
          <h2>选项分布</h2>
          <div id="optionBars">
            <template v-if="optionHasData">
              <div class="bar-row" v-for="bar in optionBars" :key="bar.name">
                <span class="name">{{ bar.name }}</span>
                <span class="track"><span class="fill" :style="{ width: bar.width + '%' }"></span></span>
                <span class="val">{{ bar.text }}</span>
              </div>
            </template>
            <p v-else class="muted">暂无答题数据</p>
          </div>
        </section>
      </div>

      <section class="card">
        <h2>逐题正确率</h2>
        <div id="exerciseRates">
          <template v-if="exerciseBars.length">
            <div class="bar-row" v-for="(bar, index) in exerciseBars" :key="index">
              <span class="name" :title="bar.label">{{ bar.label }}</span>
              <span class="track"><span class="fill" :style="{ width: bar.width + '%' }"></span></span>
              <span class="val">{{ bar.text }}</span>
            </div>
          </template>
          <p v-else class="muted">老师还没有发题</p>
        </div>
      </section>

      <section class="card">
        <h2>学生画像</h2>
        <div class="table-scroll">
          <table class="table">
            <thead><tr><th>姓名</th><th>签到</th><th>答题</th><th>答对</th><th>正确率</th><th>活跃度</th><th>最近签到</th><th>强项</th><th>薄弱项</th><th>风险</th></tr></thead>
            <tbody id="studentRows">
              <template v-if="students.length">
                <tr v-for="(r, index) in students" :key="index">
                  <td>{{ r.name }}</td>
                  <td>{{ r.checkinCount }}</td>
                  <td>{{ r.answerCount }}</td>
                  <td>{{ r.correctCount }}</td>
                  <td>{{ r.correctRate }}%</td>
                  <td>{{ r.activeScore }}</td>
                  <td>{{ r.lastCheckin }}</td>
                  <td>{{ (r.strongPoints || []).join('、') }}</td>
                  <td>{{ (r.weakPoints || []).join('、') }}</td>
                  <td :class="r.risk === '需关注' ? 'risk' : 'ok'">{{ r.risk }}</td>
                </tr>
              </template>
              <tr v-else><td colspan="10">暂无签到或答题记录</td></tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 12px; }
.kpi { background: #f8fafc; border: 1px solid #ddd; border-radius: 6px; padding: 14px; }
.kpi .label { color: #666; font-size: 13px; }
.kpi .value { font-size: 26px; font-weight: 700; color: #1a73e8; margin-top: 6px; }
.kpi .sub { color: #888; font-size: 12px; margin-top: 4px; }
.bar-row { display: flex; align-items: center; gap: 10px; margin: 9px 0; }
.bar-row .name { width: 130px; flex: none; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bar-row .track { flex: 1; background: #eef1f5; border-radius: 4px; height: 18px; }
.bar-row .fill { height: 100%; background: #4caf50; border-radius: 4px; min-width: 2px; }
.bar-row .val { width: 90px; flex: none; text-align: right; color: #555; }
.warn { color: #a33; }
.charts { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 16px; }
.table-scroll { overflow-x: auto; }
.risk { color: #a33; font-weight: 600; }
.ok { color: #2e7d32; }
@media print {
  :global(.navbar), .no-print { display: none !important; }
  :global(body) { background: #fff; }
  .container { margin: 0; max-width: none; }
  .card { break-inside: avoid; }
}
</style>
