<template>
  <div class="app-container biz-page report-page">
    <el-card shadow="never" class="biz-hero">
      <div class="hero-head">
        <div>
          <div class="hero-title">数据导出</div>
          <div class="hero-sub">签到与答题数据 · 报表筛选 · 统计图表 · CSV 导出与打印</div>
        </div>
        <div class="hero-side">
          <span class="hero-side-label">当前课堂</span>
          <el-select
            v-model="query.classroomId"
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
        选择课堂并设置筛选条件后点击“预览报表”。统计图表、预览结果、导出与打印均以“上次预览”的条件为准；切换课堂会自动重新预览。
      </div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <el-form :inline="true" :model="query" class="query-form" @submit.prevent>
        <el-form-item label="学生账号 / 姓名">
          <el-input
            v-model="query.keyword"
            placeholder="输入部分账号或姓名"
            clearable
            style="width: 220px"
            @keyup.enter="previewReport"
          />
        </el-form-item>
        <el-form-item label="签到开始">
          <el-date-picker
            v-model="query.start"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            :default-time="startDefaultTime"
            placeholder="开始时间（含）"
            clearable
            style="width: 205px"
          />
        </el-form-item>
        <el-form-item label="签到结束">
          <el-date-picker
            v-model="query.end"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            :default-time="endDefaultTime"
            placeholder="结束时间（含）"
            clearable
            style="width: 205px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="loading" @click="previewReport">预览报表</el-button>
          <el-button icon="RefreshLeft" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>
      <div class="filter-foot">
        <span class="filter-hint">关键词匹配学生账号或姓名；起止时间按签到时间筛选（含起止），不填则不限。</span>
        <el-tag v-if="stale" type="warning" effect="light" round>筛选条件已变化，请重新预览</el-tag>
      </div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">统计图表</span>
            <span v-if="lastPreview" class="card-sub">
              {{ lastPreview.classroomName }} · 按上次预览条件统计
            </span>
          </div>
          <el-tag v-if="stale" type="warning" effect="plain" size="small">结果待刷新</el-tag>
        </div>
      </template>
      <div v-loading="loading" element-loading-text="正在读取报表…">
        <el-alert
          v-if="errorMsg"
          type="error"
          :closable="false"
          show-icon
          class="mb10"
          :title="'读取失败：' + errorMsg"
        />
        <el-empty
          v-if="!summary"
          :image-size="72"
          description="预览报表后，在这里查看签到率、答题正确率与选项分布"
        />
        <template v-else>
          <div class="stat-tiles">
            <div class="stat-tile tile-blue">
              <div class="tile-label">签到率</div>
              <div class="tile-value">{{ fmtRate(summary.checkinRate) }}<small>%</small></div>
              <div class="tile-desc">已签到 {{ summary.checkinCount || 0 }} 人 / 系统学生 {{ summary.studentCount || 0 }} 人</div>
              <el-progress
                :percentage="toPct(summary.checkinRate)"
                :stroke-width="8"
                :show-text="false"
                color="#409eff"
                class="tile-progress"
              />
            </div>
            <div class="stat-tile tile-green">
              <div class="tile-label">答题正确率</div>
              <div class="tile-value">{{ fmtRate(summary.correctRate) }}<small>%</small></div>
              <div class="tile-desc">答对 {{ summary.correctCount || 0 }} 条 / 答题 {{ summary.answerCount || 0 }} 条</div>
              <el-progress
                :percentage="toPct(summary.correctRate)"
                :stroke-width="8"
                :show-text="false"
                color="#67c23a"
                class="tile-progress"
              />
            </div>
            <div class="stat-tile tile-cyan">
              <div class="tile-label">签到人数</div>
              <div class="tile-value">{{ summary.checkinCount || 0 }}<small>人</small></div>
              <div class="tile-desc">当前筛选条件下有签到记录的学生人数</div>
            </div>
            <div class="stat-tile tile-orange">
              <div class="tile-label">答题记录</div>
              <div class="tile-value">{{ summary.answerCount || 0 }}<small>条</small></div>
              <div class="tile-desc">其中答对 {{ summary.correctCount || 0 }} 条</div>
            </div>
          </div>

          <div class="chart-grid">
            <div class="chart-panel">
              <div class="panel-title"><span class="panel-dot dot-blue"></span>签到情况</div>
              <template v-if="hasCheckinData">
                <div ref="checkinChartRef" class="chart-box"></div>
                <div class="panel-foot">签到率以系统学生总数为基数，随关键词与签到时间筛选变化</div>
              </template>
              <el-empty v-else :image-size="52" description="暂无签到数据" />
            </div>
            <div class="chart-panel">
              <div class="panel-title"><span class="panel-dot dot-green"></span>答题正误</div>
              <template v-if="hasAnswerData">
                <div ref="correctChartRef" class="chart-box"></div>
                <div class="panel-foot">答对 {{ summary.correctCount || 0 }} 条 / 答题 {{ summary.answerCount || 0 }} 条</div>
              </template>
              <el-empty v-else :image-size="52" description="暂无答题数据" />
            </div>
            <div class="chart-panel">
              <div class="panel-title"><span class="panel-dot dot-orange"></span>选项分布</div>
              <template v-if="hasAnswerData">
                <div ref="optionChartRef" class="chart-box"></div>
                <div class="panel-foot">
                  <span v-for="o in optionRows" :key="o.key" class="option-chip">
                    <i class="option-dot" :style="{ background: o.color }"></i>{{ o.key }}：{{ o.count }} 次（{{ o.percent }}%）
                  </span>
                </div>
              </template>
              <el-empty v-else :image-size="52" description="暂无选项数据" />
            </div>
          </div>
          <div v-if="summary && !summary.checkinCount && !summary.answerCount" class="summary-none">
            <el-icon><InfoFilled /></el-icon>
            当前筛选条件下暂无签到或答题数据，可调整关键词或起止时间后重新预览。
          </div>
        </template>
      </div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">预览结果</span>
            <span v-if="lastPreview" class="card-sub">
              共 {{ rows.length }} 条记录 · {{ filterSummary }}
            </span>
          </div>
          <div class="card-actions">
            <el-button
              type="success"
              plain
              icon="Download"
              :disabled="!canExport"
              :loading="exporting"
              @click="exportCsv"
            >导出 CSV</el-button>
            <el-button
              icon="Printer"
              plain
              :disabled="!rows.length || stale || loading"
              @click="printReport"
            >打印报表</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading" element-loading-text="正在读取报表…">
        <el-alert
          v-if="stale && lastPreview"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          title="筛选条件已变化，下方仍是上次预览的数据；请重新点击“预览报表”后再导出或打印。"
        />
        <el-empty
          v-if="!lastPreview"
          :image-size="80"
          description="请选择课堂和筛选条件，点击“预览报表”查看结果"
        />
        <template v-else>
          <div class="result-meta">
            <span><el-icon><Collection /></el-icon> 筛选：{{ filterSummary }}</span>
            <span><el-icon><Clock /></el-icon> 预览时间：{{ lastPreview.at }}</span>
            <span v-if="rows.length"><el-icon><Sort /></el-icon> 点击表头可对当前结果排序</span>
          </div>
          <el-empty
            v-if="!rows.length"
            :image-size="80"
            :description="isFiltered ? '没有符合筛选条件的记录，可调整关键词或起止时间后重试' : '该课堂暂无签到或答题数据'"
          />
          <template v-else>
            <el-table
              :data="pagedRows"
              border
              stripe
              class="report-table"
              @sort-change="onSortChange"
            >
              <el-table-column type="index" label="#" width="56" align="center" :index="rowIndex" />
              <el-table-column prop="account" label="账号" width="110" sortable="custom" show-overflow-tooltip />
              <el-table-column prop="realName" label="姓名" width="105" sortable="custom" show-overflow-tooltip />
              <el-table-column prop="checkinTime" label="签到时间" width="172" sortable="custom">
                <template #default="{ row }">
                  <span v-if="row.checkinTime">{{ row.checkinTime }}</span>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column prop="exerciseTitle" label="题目" min-width="280" sortable="custom" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="row.exerciseTitle">{{ row.exerciseTitle }}</span>
                  <span v-else class="muted">—（仅签到，无答题）</span>
                </template>
              </el-table-column>
              <el-table-column prop="chooseOption" label="选择" width="86" align="center" sortable="custom">
                <template #default="{ row }">
                  <el-tag v-if="row.chooseOption" effect="plain" size="small" round>{{ row.chooseOption }}</el-tag>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column prop="correct" label="是否正确" width="116" align="center" sortable="custom">
                <template #default="{ row }">
                  <el-tag v-if="row.correct === '是'" type="success" size="small" effect="light" round>是</el-tag>
                  <el-tag v-else-if="row.correct === '否'" type="danger" size="small" effect="light" round>否</el-tag>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
            </el-table>
            <div class="pager-line">
              <span class="pager-hint">
                第 {{ page }} / {{ Math.max(1, Math.ceil(rows.length / pageSize)) }} 页 ·
                本页 {{ pagedRows.length }} 条 · 签到 {{ summary ? summary.checkinCount : 0 }} 人 · 答题 {{ summary ? summary.answerCount : 0 }} 条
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
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import {
  bizDownload,
  bizGet,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

const OPTION_KEYS = ['A', 'B', 'C', 'D']
const OPTION_COLORS = ['#409eff', '#67c23a', '#e6a23c', '#f56c6c']
const startDefaultTime = new Date(2000, 0, 1, 0, 0, 0)
const endDefaultTime = new Date(2000, 0, 1, 23, 59, 59)

const route = useRoute()
const classrooms = ref([])
const classLoading = ref(false)
const loading = ref(false)
const exporting = ref(false)

const query = reactive({ classroomId: null, keyword: '', start: '', end: '' })
const rows = ref([])
const summary = ref(null)
const lastPreview = ref(null)
const errorMsg = ref('')

const page = ref(1)
const pageSize = ref(10)
const sortProp = ref('')
const sortOrder = ref(null)

const checkinChartRef = ref(null)
const correctChartRef = ref(null)
const optionChartRef = ref(null)
const charts = { checkin: null, correct: null, option: null }
let resizeObserver = null
let previewSeq = 0

const currentSignature = computed(() => JSON.stringify({
  classroomId: Number(query.classroomId) || 0,
  keyword: (query.keyword || '').trim(),
  start: query.start || '',
  end: query.end || ''
}))
const stale = computed(() => !!lastPreview.value && currentSignature.value !== lastPreview.value.signature)
const isFiltered = computed(() => {
  const p = lastPreview.value
  return !!(p && (p.keyword || p.start || p.end))
})
const hasCheckinData = computed(() => !!summary.value && Number(summary.value.studentCount || 0) > 0)
const hasAnswerData = computed(() => !!summary.value && Number(summary.value.answerCount || 0) > 0)
const canExport = computed(() => !!lastPreview.value && !stale.value && !loading.value)

const sortedRows = computed(() => {
  if (!sortProp.value || !sortOrder.value) return rows.value
  const dir = sortOrder.value === 'ascending' ? 1 : -1
  return [...rows.value].sort((a, b) => {
    const av = a[sortProp.value] == null ? '' : String(a[sortProp.value])
    const bv = b[sortProp.value] == null ? '' : String(b[sortProp.value])
    return av.localeCompare(bv, 'zh-Hans-CN') * dir
  })
})
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return sortedRows.value.slice(start, start + pageSize.value)
})
const optionRows = computed(() => {
  const oc = (summary.value && summary.value.optionCount) || {}
  const total = Number((summary.value && summary.value.answerCount) || 0)
  return OPTION_KEYS.map((key, i) => {
    const count = Number(oc[key] || 0)
    return {
      key,
      count,
      percent: total ? Math.round(count * 1000 / total) / 10 : 0,
      color: OPTION_COLORS[i]
    }
  })
})
const filterSummary = computed(() => {
  const p = lastPreview.value
  if (!p) return ''
  const parts = []
  if (p.keyword) parts.push('关键词“' + p.keyword + '”')
  if (p.start) parts.push('签到开始 ' + p.start)
  if (p.end) parts.push('签到结束 ' + p.end)
  return parts.length ? parts.join(' · ') : '全部记录（不限关键词与签到时间）'
})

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
function rowIndex(index) {
  return (page.value - 1) * pageSize.value + index + 1
}
function safeName(value) {
  return String(value == null ? '' : value).replace(/[\\/:*?"<>|\s]+/g, '_').slice(0, 40) || '课堂'
}
function timestamp() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return d.getFullYear() + p(d.getMonth() + 1) + p(d.getDate()) + '_' + p(d.getHours()) + p(d.getMinutes())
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
    const exists = classrooms.value.some(c => c.id === Number(query.classroomId))
    if (!exists) {
      const wanted = autoPreview
        ? (Number(route.query.classroomId) || Number(getClassroomId()) || 1)
        : Number(getClassroomId())
      const chosen = classrooms.value.find(c => c.id === wanted)
        || classrooms.value.find(c => c.id === 1)
        || classrooms.value[0]
        || null
      query.classroomId = chosen ? chosen.id : null
      if (chosen) setCurrentClassroom(chosen)
    }
    if (autoPreview && query.classroomId) await previewReport()
  } catch (e) {
    ElMessage.error((e && e.message) || '课堂列表读取失败')
  } finally {
    classLoading.value = false
  }
}

async function onClassroomChange() {
  const c = classrooms.value.find(x => x.id === Number(query.classroomId))
  if (c) setCurrentClassroom(c)
  page.value = 1
  await previewReport()
}

async function previewReport() {
  errorMsg.value = ''
  const classroomId = Number(query.classroomId)
  if (!classroomId) {
    ElMessage.warning('请先选择课堂')
    return
  }
  const keyword = (query.keyword || '').trim()
  const start = query.start || ''
  const end = query.end || ''
  if (start && end && start > end) {
    ElMessage.warning('签到开始时间不能晚于结束时间')
    return
  }
  const params = { classroomId, keyword, start, end }
  const signature = JSON.stringify({ classroomId, keyword, start, end })
  const classroom = classrooms.value.find(x => x.id === classroomId)
  const seq = ++previewSeq
  loading.value = true
  try {
    const [listRes, sumRes] = await Promise.all([
      bizGet('report/list', params),
      bizGet('report/summary', params)
    ])
    if (seq !== previewSeq) return
    if (!listRes || listRes.code !== 200 || !Array.isArray(listRes.data)) {
      const msg = (listRes && listRes.msg) || '报表数据读取失败'
      errorMsg.value = msg
      ElMessage.error(msg)
      return
    }
    if (!sumRes || sumRes.code !== 200 || !sumRes.data) {
      const msg = (sumRes && sumRes.msg) || '统计读取失败'
      errorMsg.value = msg
      ElMessage.error(msg)
      return
    }
    rows.value = listRes.data
    summary.value = sumRes.data
    page.value = 1
    lastPreview.value = {
      classroomId,
      classroomName: classroom ? classroom.name : ('课堂 #' + classroomId),
      keyword,
      start,
      end,
      signature,
      at: new Date().toLocaleString('zh-CN', { hour12: false })
    }
    await renderCharts()
  } catch (e) {
    if (seq !== previewSeq) return
    const msg = (e && e.message) || '报表读取失败，请稍后重试'
    errorMsg.value = msg
    ElMessage.error(msg)
  } finally {
    if (seq === previewSeq) loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.start = ''
  query.end = ''
  page.value = 1
  if (query.classroomId) previewReport()
}

function onSortChange({ prop, order }) {
  sortProp.value = order ? prop : ''
  sortOrder.value = order || null
  page.value = 1
}

async function exportCsv() {
  if (!canExport.value || !lastPreview.value) {
    ElMessage.warning('请先预览当前筛选条件下的报表')
    return
  }
  const p = lastPreview.value
  exporting.value = true
  try {
    await bizDownload(
      'report/export',
      { classroomId: p.classroomId, keyword: p.keyword, start: p.start, end: p.end },
      '数据导出_' + safeName(p.classroomName) + '_' + timestamp() + '.csv'
    )
    ElMessage.success('CSV 已开始下载')
  } catch (e) {
    ElMessage.error((e && e.message) || '导出失败，请稍后重试')
  } finally {
    exporting.value = false
  }
}

function printReport() {
  if (!lastPreview.value || !rows.value.length || stale.value) return
  const p = lastPreview.value
  const s = summary.value || {}
  let html = printHeader(
    '数据导出报表 · ' + p.classroomName,
    '筛选：' + filterSummary.value + ' ｜ 课堂编号：' + p.classroomId
  )
  html += '<div class="kv">'
    + '<div><b>签到率：</b>' + fmtRate(s.checkinRate) + '%（' + (s.checkinCount || 0) + ' / ' + (s.studentCount || 0) + ' 人）</div>'
    + '<div><b>答题正确率：</b>' + fmtRate(s.correctRate) + '%（' + (s.correctCount || 0) + ' / ' + (s.answerCount || 0) + ' 条）</div>'
    + '<div><b>签到人数：</b>' + (s.checkinCount || 0) + ' 人</div>'
    + '<div><b>答题记录：</b>' + (s.answerCount || 0) + ' 条</div>'
    + '</div>'
  html += '<h2>选项分布</h2><table><thead><tr><th>选项</th><th>选择次数</th><th>占比</th></tr></thead><tbody>'
  for (const o of optionRows.value) {
    html += '<tr><td>' + esc(o.key) + '</td><td>' + o.count + '</td><td>' + o.percent + '%</td></tr>'
  }
  html += '</tbody></table>'
  html += '<h2>明细记录（共 ' + sortedRows.value.length + ' 条）</h2>'
  html += '<table><thead><tr><th>#</th><th>账号</th><th>姓名</th><th>签到时间</th><th>题目</th><th>选择</th><th>是否正确</th></tr></thead><tbody>'
  sortedRows.value.forEach((r, i) => {
    html += '<tr>'
      + '<td>' + (i + 1) + '</td>'
      + '<td>' + esc(r.account) + '</td>'
      + '<td>' + esc(r.realName) + '</td>'
      + '<td>' + esc(r.checkinTime || '—') + '</td>'
      + '<td>' + (r.exerciseTitle ? esc(r.exerciseTitle) : '—（仅签到）') + '</td>'
      + '<td>' + esc(r.chooseOption || '—') + '</td>'
      + '<td>' + esc(r.correct || '—') + '</td>'
      + '</tr>'
  })
  html += '</tbody></table>'
  printHtml('数据导出报表', html)
}

function initDonut(el, data, rateText, centerLabel, unit) {
  const chart = echarts.init(el)
  chart.setOption({
    tooltip: {
      trigger: 'item',
      formatter: (p) => p.name + '：' + p.value + unit + '（' + p.percent + '%）'
    },
    legend: {
      bottom: 0,
      icon: 'circle',
      itemWidth: 10,
      itemHeight: 10,
      itemGap: 18,
      textStyle: { color: '#606266', fontSize: 12 }
    },
    series: [{
      type: 'pie',
      radius: ['56%', '76%'],
      center: ['50%', '45%'],
      avoidLabelOverlap: false,
      itemStyle: { borderColor: '#fff', borderWidth: 2 },
      label: {
        show: true,
        position: 'center',
        formatter: '{rate|' + rateText + '%}\n{tip|' + centerLabel + '}',
        rich: {
          rate: { fontSize: 24, fontWeight: 700, color: '#303133', lineHeight: 32 },
          tip: { fontSize: 12, color: '#909399', lineHeight: 20 }
        }
      },
      labelLine: { show: false },
      emphasis: { scale: true, scaleSize: 4 },
      data
    }]
  })
  return chart
}

function disposeCharts() {
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }
  for (const key of Object.keys(charts)) {
    if (charts[key]) {
      try { charts[key].dispose() } catch (e) { /* 忽略重复释放 */ }
      charts[key] = null
    }
  }
}

function observeCharts() {
  if (typeof ResizeObserver === 'undefined') return
  resizeObserver = new ResizeObserver(() => {
    for (const key of Object.keys(charts)) {
      if (charts[key]) {
        try { charts[key].resize() } catch (e) { /* 忽略尺寸抖动 */ }
      }
    }
  })
  ;[checkinChartRef.value, correctChartRef.value, optionChartRef.value].forEach(el => {
    if (el) resizeObserver.observe(el)
  })
}

async function renderCharts() {
  disposeCharts()
  await nextTick()
  const s = summary.value
  if (!s) return

  if (hasCheckinData.value && checkinChartRef.value) {
    const checked = Number(s.checkinCount || 0)
    const unchecked = Math.max(Number(s.studentCount || 0) - checked, 0)
    charts.checkin = initDonut(
      checkinChartRef.value,
      [
        { value: checked, name: '已签到', itemStyle: { color: '#409eff' } },
        { value: unchecked, name: '未签到', itemStyle: { color: '#e5e9f2' } }
      ],
      fmtRate(s.checkinRate),
      '签到率',
      ' 人'
    )
  }

  if (hasAnswerData.value && correctChartRef.value) {
    const correct = Number(s.correctCount || 0)
    const wrong = Math.max(Number(s.answerCount || 0) - correct, 0)
    charts.correct = initDonut(
      correctChartRef.value,
      [
        { value: correct, name: '答对', itemStyle: { color: '#67c23a' } },
        { value: wrong, name: '答错', itemStyle: { color: '#f56c6c' } }
      ],
      fmtRate(s.correctRate),
      '正确率',
      ' 条'
    )
  }

  if (hasAnswerData.value && optionChartRef.value) {
    const options = optionRows.value
    const chart = echarts.init(optionChartRef.value)
    chart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (ps) => {
          const p = ps[0]
          const item = options.find(x => x.key === p.name)
          return p.name + ' 选项：' + p.value + ' 次' + (item ? '（' + item.percent + '%）' : '')
        }
      },
      grid: { left: 42, right: 18, top: 30, bottom: 28 },
      xAxis: {
        type: 'category',
        data: options.map(o => o.key),
        axisTick: { show: false },
        axisLine: { lineStyle: { color: '#dcdfe6' } },
        axisLabel: { color: '#606266', fontWeight: 600, fontSize: 13 }
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: '#909399' },
        splitLine: { lineStyle: { type: 'dashed', color: '#ebeef5' } }
      },
      series: [{
        type: 'bar',
        barWidth: '42%',
        data: options.map(o => ({
          value: o.count,
          itemStyle: { color: o.color, borderRadius: [6, 6, 0, 0] }
        })),
        label: { show: true, position: 'top', color: '#606266', formatter: '{c} 次' }
      }]
    })
    charts.option = chart
  }

  observeCharts()
}

onMounted(() => loadClassrooms(true))
onBeforeUnmount(disposeCharts)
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
.query-form { margin-bottom: 2px; }
.filter-foot { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.filter-hint { color: #909399; font-size: 12px; line-height: 1.6; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.card-head-left { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.card-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.card-sub { font-size: 12px; color: #8a94a6; }
.card-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.stat-tiles { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-bottom: 14px; }
.stat-tile { position: relative; padding: 14px 16px; border-radius: 10px; background: #f7f9fc; border: 1px solid #edf1f7; overflow: hidden; }
.stat-tile::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: #409eff; }
.stat-tile.tile-green::before { background: #67c23a; }
.stat-tile.tile-cyan::before { background: #17a2b8; }
.stat-tile.tile-orange::before { background: #e6a23c; }
.tile-label { font-size: 13px; color: #606266; }
.tile-value { margin-top: 4px; font-size: 28px; font-weight: 700; color: #1f2d3d; line-height: 1.25; }
.tile-value small { margin-left: 3px; font-size: 13px; font-weight: 500; color: #909399; }
.tile-desc { margin-top: 6px; font-size: 12px; color: #8a94a6; line-height: 1.5; }
.tile-progress { margin-top: 8px; }
.chart-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.chart-panel { padding: 12px 12px 10px; border: 1px solid #edf1f7; border-radius: 10px; background: #fff; min-width: 0; }
.panel-title { display: flex; align-items: center; gap: 7px; font-size: 14px; font-weight: 600; color: #303133; margin-bottom: 2px; }
.panel-dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #409eff; }
.dot-green { background: #67c23a; }
.dot-orange { background: #e6a23c; }
.chart-box { width: 100%; height: 220px; }
.panel-foot { min-height: 20px; margin-top: 2px; font-size: 12px; color: #8a94a6; line-height: 1.7; text-align: center; }
.option-chip { display: inline-flex; align-items: center; margin: 0 5px; white-space: nowrap; }
.option-dot { display: inline-block; width: 7px; height: 7px; border-radius: 50%; margin-right: 3px; }
.summary-none { display: flex; align-items: center; justify-content: center; gap: 6px; margin-top: 10px; padding: 8px 12px; border-radius: 6px; background: #fdf6ec; color: #b88230; font-size: 13px; }
.result-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 22px; margin-bottom: 10px; font-size: 12px; color: #7b8798; }
.result-meta span { display: inline-flex; align-items: center; gap: 4px; }
.muted { color: #b1b7c2; }
.pager-line { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.pager-hint { font-size: 12px; color: #909399; }
.report-table :deep(.el-table__header th) { background: #f5f7fa; color: #303133; font-weight: 600; }
@media (max-width: 1200px) {
  .stat-tiles { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .chart-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 640px) {
  .stat-tiles { grid-template-columns: minmax(0, 1fr); }
  .hero-side { width: 100%; }
}
</style>
