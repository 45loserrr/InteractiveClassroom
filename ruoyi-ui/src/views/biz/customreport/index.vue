<template>
  <div class="app-container biz-page custom-page">
    <el-card shadow="never" class="biz-hero">
      <div class="hero-head">
        <div>
          <div class="hero-title">自定义报表</div>
          <div class="hero-sub">模块 38 · 签到 / 答题 / 成绩 / 课堂台账 · 自选字段与排序 · 访问统计</div>
        </div>
        <div class="hero-side">
          <span class="hero-side-label">当前课堂</span>
          <el-select
            v-model="form.classroomId"
            placeholder="请选择课堂"
            style="width: 280px"
            :loading="classLoading"
            @change="onClassroomChange"
          >
            <el-option
              v-for="c in classrooms"
              :key="c.id"
              :label="c.name + '（' + c.code + ' · ID ' + c.id + '）'"
              :value="c.id"
            />
          </el-select>
          <el-button icon="Refresh" :loading="classLoading" @click="loadClassrooms(false)">刷新课堂</el-button>
        </div>
      </div>
      <div class="tip-line">
        选择课堂、报表类型与显示字段后查询；结果表格、CSV 下载与打印均以“上次查询”的条件为准。切换课堂或报表类型会自动重新查询。
      </div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">报表条件</span>
            <span class="card-sub">{{ currentType.scope }}</span>
          </div>
          <el-tag v-if="stale" type="warning" effect="light" round>条件已变化，请重新查询</el-tag>
        </div>
      </template>

      <el-form @submit.prevent>
        <div class="type-row">
          <span class="row-label">报表类型</span>
          <el-radio-group v-model="form.type" @change="onTypeChange">
            <el-radio-button v-for="(t, key) in REPORT_TYPES" :key="key" :value="key">
              {{ t.label }}
            </el-radio-button>
          </el-radio-group>
          <span class="type-key-tip">type={{ form.type }}</span>
        </div>

        <div class="form-grid">
          <div class="field-block">
            <div class="field-label">关键词</div>
            <el-input
              v-model="form.keyword"
              :placeholder="currentType.keywordPlaceholder"
              clearable
              @keyup.enter="runQuery"
            />
          </div>
          <div class="field-block">
            <div class="field-label">排序字段</div>
            <el-select v-model="form.sortBy" style="width: 100%">
              <el-option v-for="f in typeFields" :key="f" :label="labelOf(f)" :value="f" />
            </el-select>
          </div>
          <div class="field-block">
            <div class="field-label">开始时间（含）</div>
            <el-date-picker
              v-model="form.start"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              :default-time="startDefaultTime"
              placeholder="开始时间"
              clearable
              style="width: 100%"
            />
          </div>
          <div class="field-block">
            <div class="field-label">结束时间（含）</div>
            <el-date-picker
              v-model="form.end"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              :default-time="endDefaultTime"
              placeholder="结束时间"
              clearable
              style="width: 100%"
            />
          </div>
        </div>

        <div class="fields-row">
          <div class="fields-head">
            <span class="row-label">显示字段</span>
            <span class="fields-count">已选 {{ form.fields.length }} / {{ typeFields.length }}</span>
            <el-button link type="primary" size="small" @click="selectAllFields">全选</el-button>
            <el-button link type="primary" size="small" @click="form.fields = []">清空</el-button>
          </div>
          <el-checkbox-group v-model="form.fields" class="field-checks">
            <el-checkbox v-for="f in typeFields" :key="f" :value="f" border>{{ labelOf(f) }}</el-checkbox>
          </el-checkbox-group>
          <div class="fields-tip">字段顺序即查询结果与 CSV 的列顺序；排序字段可以是本报表类型的任意字段（不要求勾选显示）。</div>
        </div>

        <div class="query-actions">
          <el-button type="primary" icon="Search" :loading="loading" @click="runQuery">查询报表</el-button>
          <el-button icon="RefreshLeft" @click="resetForm">重置</el-button>
          <el-checkbox v-model="form.descending" class="desc-check">降序排列</el-checkbox>
          <span class="scope-hint">时间口径：{{ currentType.timeHint }}；不填则不限。每次查询都会计入访问统计。</span>
        </div>
      </el-form>
    </el-card>

    <el-card shadow="never" class="mt12 result-card">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">查询结果<template v-if="lastQuery"> · {{ lastQuery.reportLabel }}</template></span>
            <span v-if="lastQuery" class="card-sub">
              {{ lastQuery.classroomName }} · {{ resultScope }} · 共 {{ rows.length }} 条
            </span>
          </div>
          <div class="card-actions">
            <el-button
              type="success"
              plain
              icon="Download"
              :disabled="!canExport"
              @click="exportCsv"
            >下载 CSV</el-button>
            <el-button
              icon="Printer"
              plain
              :disabled="!canExport || !rows.length"
              @click="printReport"
            >打印报表</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading" element-loading-text="正在查询报表…">
        <el-alert
          v-if="errorMsg"
          type="error"
          :closable="false"
          show-icon
          class="mb10"
          :title="'查询失败：' + errorMsg"
        />
        <el-alert
          v-if="stale && lastQuery"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          title="条件已变化，下方仍是上次查询的结果；请重新点击“查询报表”后再下载或打印。"
        />
        <el-empty
          v-if="!lastQuery"
          :image-size="76"
          description="请选择课堂与报表类型，设置条件后点击“查询报表”"
        />
        <template v-else>
          <div v-if="rows.length" class="kpi-row">
            <div
              v-for="k in kpis"
              :key="k.label"
              class="kpi-item"
              :class="['kpi-' + k.tone, { 'kpi-small': k.small }]"
            >
              <span class="kpi-label">{{ k.label }}</span>
              <b class="kpi-value">{{ k.value }}<small v-if="k.unit">{{ k.unit }}</small></b>
            </div>
          </div>

          <el-empty
            v-if="!rows.length"
            :image-size="80"
            :description="emptyDesc"
          />
          <template v-else>
            <div class="result-meta">
              <span>排序：{{ labelOf(lastQuery.sortBy) }}（{{ lastQuery.descending ? '降序' : '升序' }}）</span>
              <span>本次查询耗时：{{ lastQuery.elapsedMs }} ms</span>
              <span>查询时间：{{ lastQuery.at }}</span>
              <span>显示字段：{{ resultFields.map(labelOf).join('、') }}</span>
            </div>
            <el-table :data="pagedRows" border stripe class="result-table">
              <el-table-column type="index" label="#" width="56" align="center" :index="rowIndex" />
              <el-table-column
                v-for="field in resultFields"
                :key="field"
                :prop="field"
                :label="labelOf(field)"
                :min-width="colWidth(field)"
                show-overflow-tooltip
              >
                <template #default="{ row }">
                  <template v-if="field === 'correct'">
                    <el-tag v-if="row[field] === '是'" type="success" size="small" effect="light" round>是</el-tag>
                    <el-tag v-else-if="row[field] === '否'" type="danger" size="small" effect="light" round>否</el-tag>
                    <span v-else class="muted">—</span>
                  </template>
                  <template v-else-if="field === 'chooseOption'">
                    <el-tag v-if="row[field]" effect="plain" size="small" round>{{ row[field] }}</el-tag>
                    <span v-else class="muted">—</span>
                  </template>
                  <template v-else-if="field === 'correctRate'">
                    <div v-if="row[field] != null" class="rate-cell">
                      <el-progress
                        :percentage="toPct(row[field])"
                        :stroke-width="8"
                        :show-text="false"
                        :color="rateColor(row[field])"
                        class="rate-bar"
                      />
                      <span class="rate-num">{{ row[field] }}%</span>
                    </div>
                    <span v-else class="muted">—</span>
                  </template>
                  <template v-else-if="field === 'classroomCode'">
                    <span class="code-text">{{ row[field] || '—' }}</span>
                  </template>
                  <template v-else>
                    <span :class="{ muted: row[field] == null || row[field] === '' }">
                      {{ row[field] == null || row[field] === '' ? '—' : row[field] }}
                    </span>
                  </template>
                </template>
              </el-table-column>
            </el-table>
            <div class="pager-line">
              <span class="pager-hint">
                第 {{ page }} / {{ Math.max(1, Math.ceil(rows.length / pageSize)) }} 页 ·
                本页 {{ pagedRows.length }} 条 · 共 {{ rows.length }} 条
              </span>
              <el-pagination
                v-model:current-page="page"
                v-model:page-size="pageSize"
                :page-sizes="[10, 20, 50, 100]"
                :total="rows.length"
                background
                layout="total, sizes, prev, pager, next, jumper"
                @size-change="page = 1"
              />
            </div>
          </template>
        </template>
      </div>
    </el-card>

    <el-card shadow="never" class="mt12 usage-card">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">报表访问统计</span>
            <span class="card-sub">当前教师各类报表的访问次数与平均查询耗时（含本次查询）</span>
          </div>
          <span v-if="lastQuery" class="card-sub">本次查询耗时 {{ lastQuery.elapsedMs }} ms</span>
        </div>
      </template>
      <div v-loading="loading">
        <el-empty
          v-if="!usageRows.length"
          :image-size="60"
          description="查询报表后，在这里查看各类报表的访问次数与平均查询耗时"
        />
        <template v-else>
          <div class="usage-grid">
            <div class="usage-panel">
              <div class="panel-title"><span class="panel-dot dot-blue"></span>各类报表访问次数</div>
              <div ref="usageCountRef" class="chart-box"></div>
            </div>
            <div class="usage-panel">
              <div class="panel-title"><span class="panel-dot dot-orange"></span>各类报表平均查询耗时</div>
              <div ref="usageTimeRef" class="chart-box"></div>
            </div>
          </div>
          <el-table :data="usageRows" border size="small" class="usage-table">
            <el-table-column label="报表类型" min-width="120">
              <template #default="{ row }">
                <el-tag :type="lastQuery && row.type === lastQuery.type ? 'primary' : 'info'" effect="light" size="small">
                  {{ row.label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="访问次数" width="120" align="center">
              <template #default="{ row }">{{ row.accessCount }} 次</template>
            </el-table-column>
            <el-table-column label="平均查询耗时" width="150" align="center">
              <template #default="{ row }">{{ row.averageMs }} ms</template>
            </el-table-column>
            <el-table-column prop="lastTime" label="最近访问时间" min-width="170" />
          </el-table>
          <div class="usage-note">
            访问次数与平均耗时由后端 <code>report_access</code> 统计并随查询返回；本次查询耗时 {{ lastQuery ? lastQuery.elapsedMs : 0 }} ms。
          </div>
        </template>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import {
  bizGet,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

const REPORT_TYPES = {
  checkin: {
    label: '签到报表',
    fields: ['account', 'realName', 'checkinTime'],
    keywordPlaceholder: '关键词匹配账号或姓名',
    scope: '关键词匹配账号或姓名，时间按签到时间筛选。',
    timeHint: '签到时间'
  },
  answer: {
    label: '答题报表',
    fields: ['account', 'realName', 'exerciseTitle', 'chooseOption', 'correct'],
    keywordPlaceholder: '关键词匹配学生或题干',
    scope: '关键词匹配学生或题干，时间按该学生在本课堂的首次签到筛选。',
    timeHint: '该学生在本课堂的首次签到时间'
  },
  grade: {
    label: '成绩报表',
    fields: ['account', 'realName', 'answerCount', 'score', 'correctRate'],
    keywordPlaceholder: '关键词匹配账号或姓名',
    scope: '每题 1 分，重复作答取最后一次；时间按首次签到筛选。',
    timeHint: '该学生在本课堂的首次签到时间'
  },
  classroom: {
    label: '课堂台账',
    fields: ['classroomName', 'classroomCode', 'memberCount', 'checkinCount', 'exerciseCount', 'answerCount'],
    keywordPlaceholder: '关键词匹配课堂名称或口令',
    scope: '关键词匹配课堂名称或口令，时间按课堂最近一次签到筛选。',
    timeHint: '课堂最近一次签到时间'
  }
}
const LABELS = {
  account: '账号',
  realName: '姓名',
  checkinTime: '签到时间',
  exerciseTitle: '题目',
  chooseOption: '选择',
  correct: '是否正确',
  answerCount: '答题数',
  score: '得分',
  correctRate: '正确率',
  classroomName: '课堂',
  classroomCode: '口令',
  memberCount: '名单人数',
  checkinCount: '签到人数',
  exerciseCount: '题目数'
}
const COL_WIDTH = {
  account: 110,
  realName: 100,
  checkinTime: 172,
  exerciseTitle: 280,
  chooseOption: 90,
  correct: 96,
  answerCount: 96,
  score: 86,
  correctRate: 150,
  classroomName: 170,
  classroomCode: 110,
  memberCount: 100,
  checkinCount: 100,
  exerciseCount: 90
}
const CHART_PALETTE = ['#409eff', '#67c23a', '#e6a23c', '#8b5cf6']
const startDefaultTime = new Date(2000, 0, 1, 0, 0, 0)
const endDefaultTime = new Date(2000, 0, 1, 23, 59, 59)

const route = useRoute()
const classrooms = ref([])
const classLoading = ref(false)
const loading = ref(false)
const errorMsg = ref('')

const form = reactive({
  classroomId: null,
  type: 'checkin',
  keyword: '',
  start: '',
  end: '',
  sortBy: 'account',
  descending: false,
  fields: []
})

const lastQuery = ref(null)
const lastResult = ref(null)
const page = ref(1)
const pageSize = ref(10)

const usageCountRef = ref(null)
const usageTimeRef = ref(null)
let usageCountChart = null
let usageTimeChart = null
let usageObserver = null
let querySeq = 0

const currentType = computed(() => REPORT_TYPES[form.type] || REPORT_TYPES.checkin)
const typeFields = computed(() => currentType.value.fields)
const rows = computed(() => (lastResult.value && lastResult.value.rows) || [])
const resultFields = computed(() => (lastResult.value && lastResult.value.fields) || [])
const usageRows = computed(() => {
  const usage = (lastResult.value && lastResult.value.usage) || []
  return usage.map(u => ({
    ...u,
    label: typeLabel(u.type),
    accessCount: Number(u.accessCount || 0),
    averageMs: Number(u.averageMs || 0)
  }))
})

const currentSignature = computed(() => JSON.stringify({
  classroomId: Number(form.classroomId) || 0,
  type: form.type,
  fields: [...form.fields],
  keyword: (form.keyword || '').trim(),
  start: form.start || '',
  end: form.end || '',
  sortBy: form.sortBy,
  descending: !!form.descending
}))
const stale = computed(() => !!lastQuery.value && currentSignature.value !== lastQuery.value.signature)
const canExport = computed(() => !!lastQuery.value && !!lastResult.value && !stale.value && !loading.value && rows.value.length > 0)

const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return rows.value.slice(start, start + pageSize.value)
})
const resultScope = computed(() => scopeOf(lastQuery.value))
const emptyDesc = computed(() => {
  const q = lastQuery.value
  if (!q) return ''
  return (q.keyword || q.start || q.end)
    ? '没有符合筛选条件的记录，请调整关键词或起止时间后重试'
    : '该课堂暂无此类报表数据'
})
const kpis = computed(() => {
  const q = lastQuery.value
  const list = rows.value
  if (!q || !list.length) return []
  if (q.type === 'checkin') {
    const accounts = new Set(list.map(r => r.account).filter(v => v != null))
    const times = list.map(r => r.checkinTime).filter(Boolean).sort()
    return [
      { label: '签到记录', value: list.length, unit: '条', tone: 'blue' },
      { label: '签到学生', value: accounts.size, unit: '人', tone: 'green' },
      { label: '首次签到', value: times.length ? String(times[0]).slice(0, 16) : '—', tone: 'cyan', small: true },
      { label: '最近签到', value: times.length ? String(times[times.length - 1]).slice(0, 16) : '—', tone: 'orange', small: true }
    ]
  }
  if (q.type === 'answer') {
    const accounts = new Set(list.map(r => r.account).filter(v => v != null))
    const correct = list.filter(r => r.correct === '是').length
    return [
      { label: '答题记录', value: list.length, unit: '条', tone: 'blue' },
      { label: '参与学生', value: accounts.size, unit: '人', tone: 'green' },
      { label: '答对条数', value: correct, unit: '条', tone: 'cyan' },
      { label: '正确率', value: fmtRate(list.length ? correct * 100 / list.length : 0), unit: '%', tone: 'orange' }
    ]
  }
  if (q.type === 'grade') {
    const scores = list.map(r => Number(r.score || 0))
    const rates = list.map(r => Number(r.correctRate || 0))
    const avg = (arr) => (arr.length ? arr.reduce((a, b) => a + b, 0) / arr.length : 0)
    return [
      { label: '参与学生', value: list.length, unit: '人', tone: 'blue' },
      { label: '平均得分', value: avg(scores).toFixed(1), unit: '分', tone: 'green' },
      { label: '平均正确率', value: avg(rates).toFixed(1), unit: '%', tone: 'cyan' },
      { label: '最高得分', value: Math.max(...scores), unit: '分', tone: 'orange' }
    ]
  }
  const sum = (key) => list.reduce((acc, r) => acc + Number(r[key] || 0), 0)
  return [
    { label: '名单人数', value: sum('memberCount'), unit: '人', tone: 'blue' },
    { label: '签到人数', value: sum('checkinCount'), unit: '人', tone: 'green' },
    { label: '题目数', value: sum('exerciseCount'), unit: '道', tone: 'cyan' },
    { label: '答题次数', value: sum('answerCount'), unit: '条', tone: 'orange' }
  ]
})

function labelOf(field) {
  return LABELS[field] || field
}
function typeLabel(type) {
  return (REPORT_TYPES[type] && REPORT_TYPES[type].label) || type || '未知类型'
}
function colWidth(field) {
  return COL_WIDTH[field] || 120
}
function fmtRate(value) {
  const n = Number(value)
  if (!Number.isFinite(n)) return '0'
  return Number.isInteger(n) ? String(n) : n.toFixed(1)
}
function toPct(value) {
  const n = Number(value)
  if (!Number.isFinite(n)) return 0
  return Math.min(100, Math.max(0, Math.round(n * 10) / 10))
}
function rateColor(value) {
  const n = Number(value)
  if (n >= 80) return '#67c23a'
  if (n >= 60) return '#409eff'
  if (n >= 40) return '#e6a23c'
  return '#f56c6c'
}
function rowIndex(index) {
  return (page.value - 1) * pageSize.value + index + 1
}
function scopeOf(q) {
  if (!q) return ''
  const parts = []
  if (q.keyword) parts.push('关键词“' + q.keyword + '”')
  if (q.start) parts.push('开始 ' + q.start)
  if (q.end) parts.push('结束 ' + q.end)
  return parts.length ? parts.join(' · ') : '全部记录（不限关键词与时间）'
}
function displayValue(field, value) {
  if (value == null || value === '') return '—'
  if (field === 'correctRate') return value + '%'
  return String(value)
}
function csvValue(field, value) {
  if (value == null) return ''
  if (field === 'correctRate') return value + '%'
  return value
}
function safeName(value) {
  return String(value == null ? '' : value).replace(/[\\/:*?"<>|\s]+/g, '_').slice(0, 40) || '课堂'
}
function timestamp() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return d.getFullYear() + p(d.getMonth() + 1) + p(d.getDate()) + '_' + p(d.getHours()) + p(d.getMinutes())
}

function applyTypeDefaults(type) {
  const t = REPORT_TYPES[type] || REPORT_TYPES.checkin
  form.fields = [...t.fields]
  form.sortBy = t.fields[0]
  form.descending = false
}

async function loadClassrooms(autoPreview = false) {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list', {})
    if (!res || res.code !== 200 || !Array.isArray(res.data)) {
      ElMessage.error((res && res.msg) || '课堂列表读取失败')
      return
    }
    classrooms.value = res.data
    const exists = classrooms.value.some(c => c.id === Number(form.classroomId))
    if (!exists) {
      const wanted = autoPreview
        ? (Number(route.query.classroomId) || Number(getClassroomId()) || 1)
        : Number(getClassroomId())
      const chosen = classrooms.value.find(c => c.id === wanted)
        || classrooms.value.find(c => c.id === 1)
        || classrooms.value[0]
        || null
      form.classroomId = chosen ? chosen.id : null
      if (chosen) setCurrentClassroom(chosen)
    }
    if (autoPreview && form.classroomId) await runQuery()
  } catch (e) {
    ElMessage.error((e && e.message) || '课堂列表读取失败')
  } finally {
    classLoading.value = false
  }
}

function onClassroomChange() {
  const c = classrooms.value.find(x => x.id === Number(form.classroomId))
  if (c) setCurrentClassroom(c)
  page.value = 1
  runQuery()
}

function onTypeChange() {
  applyTypeDefaults(form.type)
  page.value = 1
  runQuery()
}

function selectAllFields() {
  form.fields = [...typeFields.value]
}

function resetForm() {
  form.keyword = ''
  form.start = ''
  form.end = ''
  applyTypeDefaults(form.type)
  page.value = 1
  runQuery()
}

async function runQuery() {
  errorMsg.value = ''
  const classroomId = Number(form.classroomId)
  if (!classroomId) {
    ElMessage.warning('请先选择课堂')
    return
  }
  const meta = REPORT_TYPES[form.type]
  if (!meta) {
    ElMessage.warning('请选择一种报表类型')
    return
  }
  const fields = [...form.fields]
  if (!fields.length) {
    ElMessage.warning('请至少选择一个显示字段')
    return
  }
  const keyword = (form.keyword || '').trim()
  const start = form.start || ''
  const end = form.end || ''
  if (start && end && start > end) {
    ElMessage.warning('开始时间不能晚于结束时间')
    return
  }
  const sortBy = form.sortBy
  if (!meta.fields.includes(sortBy)) {
    ElMessage.warning('排序字段不正确，请重新选择')
    return
  }
  const descending = !!form.descending
  const type = form.type
  const params = {
    classroomId,
    type,
    fields: fields.join(','),
    keyword,
    start,
    end,
    sortBy,
    descending
  }
  const signature = JSON.stringify({ classroomId, type, fields, keyword, start, end, sortBy, descending })
  const classroom = classrooms.value.find(c => c.id === classroomId)
  const seq = ++querySeq
  loading.value = true
  try {
    const res = await bizGet('report/custom', params)
    if (seq !== querySeq) return
    if (!res || res.code !== 200 || !res.data) {
      const msg = (res && res.msg) || '报表查询失败'
      errorMsg.value = msg
      ElMessage.error(msg)
      return
    }
    const data = res.data
    const receivedFields = Array.isArray(data.fields) && data.fields.length ? data.fields : fields
    lastResult.value = {
      fields: receivedFields,
      rows: Array.isArray(data.rows) ? data.rows : [],
      usage: Array.isArray(data.usage) ? data.usage : [],
      elapsedMs: data.elapsedMs ?? 0,
      type: data.type || type
    }
    lastQuery.value = {
      classroomId,
      classroomName: classroom ? classroom.name : ('课堂 #' + classroomId),
      type,
      reportLabel: meta.label,
      fields: [...receivedFields],
      keyword,
      start,
      end,
      sortBy,
      descending,
      signature,
      elapsedMs: data.elapsedMs ?? 0,
      at: new Date().toLocaleString('zh-CN', { hour12: false })
    }
    page.value = 1
    await renderUsageCharts()
  } catch (e) {
    if (seq !== querySeq) return
    const msg = (e && e.message) || '报表查询失败，请稍后重试'
    errorMsg.value = msg
    ElMessage.error(msg)
  } finally {
    if (seq === querySeq) loading.value = false
  }
}

function downloadCsv(name, columns, dataRows) {
  const csvCell = (value) => {
    let text = String(value == null ? '' : value)
    if (/^[=+@\-\t\r\n]/.test(text)) text = "'" + text
    return '"' + text.replace(/"/g, '""') + '"'
  }
  const lines = [columns, ...dataRows].map(values => values.map(csvCell).join(','))
  const blob = new Blob(['\uFEFF' + lines.join('\r\n') + '\r\n'], { type: 'text/csv;charset=UTF-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = name + '.csv'
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function exportCsv() {
  if (!canExport.value || !lastQuery.value) {
    ElMessage.warning('请先查询当前条件下的报表')
    return
  }
  const q = lastQuery.value
  const fields = resultFields.value
  const columns = fields.map(labelOf)
  const data = rows.value.map(row => fields.map(f => csvValue(f, row[f])))
  downloadCsv(q.reportLabel + '_' + safeName(q.classroomName) + '_' + timestamp(), columns, data)
  ElMessage.success('CSV 已开始下载（' + data.length + ' 条）')
}

function printReport() {
  if (!canExport.value || !lastQuery.value || !rows.value.length) return
  const q = lastQuery.value
  const fields = resultFields.value
  let html = printHeader(
    q.reportLabel + ' · ' + q.classroomName,
    '筛选：' + resultScope.value + ' ｜ 排序：' + labelOf(q.sortBy) + '（' + (q.descending ? '降序' : '升序') + '） ｜ 查询耗时：' + q.elapsedMs + ' ms'
  )
  if (kpis.value.length) {
    html += '<div class="kv">'
    html += kpis.value.map(k => '<div><b>' + esc(k.label) + '：</b>' + esc(k.value) + (k.unit ? esc(k.unit) : '') + '</div>').join('')
    html += '</div>'
  }
  html += '<h2>明细记录（共 ' + rows.value.length + ' 条）</h2>'
  html += '<table><thead><tr><th>#</th>' + fields.map(f => '<th>' + esc(labelOf(f)) + '</th>').join('') + '</tr></thead><tbody>'
  rows.value.forEach((row, i) => {
    html += '<tr><td>' + (i + 1) + '</td>'
    for (const f of fields) {
      html += '<td>' + esc(displayValue(f, row[f])) + '</td>'
    }
    html += '</tr>'
  })
  html += '</tbody></table>'
  html += '<p style="color:#6b7280;font-size:12px">报表类型：' + esc(q.reportLabel) + '（type=' + esc(q.type) + '） ｜ 课堂编号：' + esc(q.classroomId) + ' ｜ 字段：' + esc(fields.map(labelOf).join('、')) + '</p>'
  printHtml(q.reportLabel, html)
}

function disposeUsageCharts() {
  if (usageObserver) {
    usageObserver.disconnect()
    usageObserver = null
  }
  if (usageCountChart) { try { usageCountChart.dispose() } catch (e) { /* 忽略 */ } usageCountChart = null }
  if (usageTimeChart) { try { usageTimeChart.dispose() } catch (e) { /* 忽略 */ } usageTimeChart = null }
}

async function renderUsageCharts() {
  disposeUsageCharts()
  await nextTick()
  const list = usageRows.value
  if (!list.length) return
  const names = list.map(u => u.label)
  const baseAxis = {
    axisTick: { show: false },
    axisLine: { lineStyle: { color: '#dcdfe6' } },
    axisLabel: { color: '#606266', fontSize: 12 }
  }

  if (usageCountRef.value) {
    usageCountChart = echarts.init(usageCountRef.value)
    usageCountChart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (ps) => ps[0].name + '：' + ps[0].value + ' 次'
      },
      grid: { left: 44, right: 18, top: 30, bottom: 28 },
      xAxis: { type: 'category', data: names, ...baseAxis },
      yAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: '#909399' },
        splitLine: { lineStyle: { type: 'dashed', color: '#ebeef5' } }
      },
      series: [{
        type: 'bar',
        barWidth: '38%',
        data: list.map((u, i) => ({
          value: u.accessCount,
          itemStyle: { color: CHART_PALETTE[i % CHART_PALETTE.length], borderRadius: [6, 6, 0, 0] }
        })),
        label: { show: true, position: 'top', color: '#606266', formatter: '{c} 次' }
      }]
    })
  }

  if (usageTimeRef.value) {
    usageTimeChart = echarts.init(usageTimeRef.value)
    usageTimeChart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (ps) => ps[0].name + '：平均 ' + ps[0].value + ' ms'
      },
      grid: { left: 56, right: 18, top: 30, bottom: 28 },
      xAxis: { type: 'category', data: names, ...baseAxis },
      yAxis: {
        type: 'value',
        minInterval: 5,
        axisLabel: { color: '#909399', formatter: (v) => v + ' ms' },
        splitLine: { lineStyle: { type: 'dashed', color: '#ebeef5' } }
      },
      series: [{
        type: 'bar',
        barWidth: '38%',
        data: list.map((u, i) => ({
          value: u.averageMs,
          itemStyle: { color: CHART_PALETTE[i % CHART_PALETTE.length], borderRadius: [6, 6, 0, 0] }
        })),
        label: { show: true, position: 'top', color: '#606266', formatter: (p) => p.value + ' ms' }
      }]
    })
  }

  if (typeof ResizeObserver !== 'undefined') {
    usageObserver = new ResizeObserver(() => {
      if (usageCountChart) { try { usageCountChart.resize() } catch (e) { /* 忽略 */ } }
      if (usageTimeChart) { try { usageTimeChart.resize() } catch (e) { /* 忽略 */ } }
    })
    if (usageCountRef.value) usageObserver.observe(usageCountRef.value)
    if (usageTimeRef.value) usageObserver.observe(usageTimeRef.value)
  }
}

onMounted(async () => {
  const routeType = String(route.query.type || '')
  form.type = REPORT_TYPES[routeType] ? routeType : 'checkin'
  applyTypeDefaults(form.type)
  await loadClassrooms(true)
})
onBeforeUnmount(disposeUsageCharts)
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-top: 4px; color: #8a94a6; font-size: 13px; }
.hero-side { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.hero-side-label { font-size: 13px; color: #606266; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 10px; line-height: 1.6; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.card-head-left { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.card-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.card-sub { font-size: 12px; color: #8a94a6; }
.card-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.type-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 12px; }
.row-label { font-size: 13px; font-weight: 600; color: #303133; }
.type-key-tip { font-size: 12px; color: #b1b7c2; font-family: Consolas, Monaco, monospace; }
.form-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.field-block { min-width: 0; }
.field-label { font-size: 13px; color: #606266; margin-bottom: 6px; }
.fields-row { margin-top: 14px; }
.fields-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 8px; }
.fields-count { font-size: 12px; color: #909399; }
.field-checks { display: flex; flex-wrap: wrap; gap: 8px; }
.field-checks :deep(.el-checkbox) { margin-right: 0; border-radius: 6px; }
.field-checks :deep(.el-checkbox.is-bordered) { height: 32px; }
.fields-tip { margin-top: 6px; font-size: 12px; color: #909399; line-height: 1.6; }
.query-actions { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-top: 14px; }
.desc-check { margin-right: 0; }
.scope-hint { font-size: 12px; color: #909399; line-height: 1.6; }
.kpi-row { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-bottom: 12px; }
.kpi-item { position: relative; padding: 11px 14px; border-radius: 9px; background: #f7f9fc; border: 1px solid #edf1f7; overflow: hidden; }
.kpi-item::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 3px; background: #409eff; }
.kpi-item.kpi-green::before { background: #67c23a; }
.kpi-item.kpi-cyan::before { background: #17a2b8; }
.kpi-item.kpi-orange::before { background: #e6a23c; }
.kpi-label { display: block; font-size: 12px; color: #8a94a6; }
.kpi-value { display: block; margin-top: 2px; font-size: 23px; font-weight: 700; color: #1f2d3d; line-height: 1.35; word-break: break-word; }
.kpi-value small { margin-left: 3px; font-size: 12px; font-weight: 500; color: #909399; }
.kpi-item.kpi-small .kpi-value { font-size: 16px; }
.result-meta { display: flex; flex-wrap: wrap; gap: 4px 22px; margin-bottom: 10px; font-size: 12px; color: #7b8798; }
.result-table :deep(.el-table__header th) { background: #f5f7fa; color: #303133; font-weight: 600; }
.rate-cell { display: flex; align-items: center; gap: 8px; }
.rate-bar { flex: 1; min-width: 50px; }
.rate-num { flex: none; font-size: 12px; color: #606266; font-variant-numeric: tabular-nums; }
.code-text { font-family: Consolas, Monaco, monospace; font-weight: 700; color: #1677ff; letter-spacing: 1px; }
.muted { color: #b1b7c2; }
.pager-line { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.pager-hint { font-size: 12px; color: #909399; }
.usage-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.usage-panel { padding: 10px 12px 4px; border: 1px solid #edf1f7; border-radius: 10px; min-width: 0; }
.panel-title { display: flex; align-items: center; gap: 6px; font-size: 14px; font-weight: 600; color: #303133; }
.panel-dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #409eff; }
.dot-orange { background: #e6a23c; }
.chart-box { width: 100%; height: 230px; }
.usage-table { margin-top: 12px; }
.usage-note { margin-top: 8px; font-size: 12px; color: #909399; line-height: 1.6; }
.usage-note code { padding: 1px 5px; border-radius: 3px; background: #eef2f7; color: #337ecc; font-family: Consolas, Monaco, monospace; font-size: 12px; }
@media (max-width: 1100px) {
  .form-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .usage-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 640px) {
  .form-grid { grid-template-columns: minmax(0, 1fr); }
  .kpi-row { grid-template-columns: minmax(0, 1fr); }
  .hero-side { width: 100%; }
}
</style>
