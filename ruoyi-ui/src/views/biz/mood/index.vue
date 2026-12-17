<template>
  <div class="app-container biz-page">
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">课堂心情反馈</span>
            <span class="hero-sub">模块 9 · 匿名心情采集与情绪分布</span>
          </div>
          <div class="hero-actions">
            <span class="class-label">当前课堂</span>
            <el-select
              v-model="currentId"
              placeholder="请选择课堂"
              style="width: 250px"
              :loading="classLoading"
              :disabled="!classrooms.length"
              @change="onClassroomChange"
            >
              <el-option
                v-for="c in classrooms"
                :key="c.id"
                :label="c.name + '（口令 ' + c.code + '）'"
                :value="c.id"
              />
            </el-select>
            <el-button icon="Refresh" :loading="classLoading || loading" @click="refresh">刷新</el-button>
            <el-button icon="Download" :loading="exporting" :disabled="!rows.length" @click="exportCsv">
              导出匿名明细 CSV
            </el-button>
          </div>
        </div>
      </template>

      <el-alert
        v-if="!classLoading && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        class="mb10"
        title="暂无可选课堂。请先到「建课与课堂」创建课堂，再发起心情采集。"
      />

      <div class="form-head">
        <div>
          <span class="section-title">{{ editingId ? '编辑采集 / 延长限时' : '发起心情采集' }}</span>
          <span v-if="editingId" class="edit-hint">正在编辑批次 #{{ editingId }}</span>
        </div>
        <el-button v-if="editingId" link type="primary" icon="Close" @click="resetForm">取消编辑</el-button>
      </div>

      <el-alert
        v-if="editingId"
        type="warning"
        :closable="false"
        show-icon
        class="mb10"
        :title="'保存后问题与可选表情将更新，并在原结束时间基础上延长 ' + form.durationSec + ' 秒（若已结束则从现在起算）。如只想查看，请点击右上角「取消编辑」。'"
      />

      <el-form :model="form" label-width="96px" class="mood-form" @submit.prevent>
        <el-form-item label="采集问题">
          <el-input
            v-model="form.question"
            placeholder="例如：你现在的心情怎么样？"
            maxlength="200"
            show-word-limit
            style="max-width: 580px"
            @keyup.enter="submitForm"
          />
        </el-form-item>
        <el-form-item label="可选表情">
          <el-checkbox-group v-model="form.emojis" class="emoji-checks">
            <el-checkbox v-for="m in MOODS" :key="m.key" :value="m.key" border class="emoji-check">
              <span class="emoji-check-emoji">{{ m.emoji }}</span>{{ m.label }}
            </el-checkbox>
          </el-checkbox-group>
          <span class="field-tip">至少选一种；学生端只展示勾选的表情</span>
        </el-form-item>
        <el-form-item :label="editingId ? '延长（秒）' : '限时（秒）'">
          <el-input-number
            v-model="form.durationSec"
            :min="10"
            :max="3600"
            :step="10"
            step-strictly
            controls-position="right"
            style="width: 150px"
          />
          <span class="field-tip">
            {{ editingId ? '保存时在原结束时间基础上延长；已结束时从现在起算（10~3600 秒）' : '限时 10~3600 秒，到期自动停止收集；默认 60 秒' }}
          </span>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Promotion" :loading="submitting" :disabled="!currentId" @click="submitForm">
            {{ editingId ? '保存修改并延长' : '发起采集' }}
          </el-button>
          <el-button v-if="editingId" icon="RefreshLeft" @click="resetForm">取消</el-button>
          <span class="field-tip">表情与理由全程匿名，不计入成绩；请提醒学生认真填写，便于教师了解课堂状态。</span>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="mt12">
      <el-form :inline="true" :model="query" class="query-form" @submit.prevent>
        <el-form-item label="采集日期">
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            unlink-panels
            style="width: 260px"
            @change="applyQuery"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 220px" @change="applyQuery">
            <el-option label="按开始时间（最新在前）" value="start" />
            <el-option label="按提交总数（多在前）" value="total" />
            <el-option label="按开心数（多在前）" value="happy" />
            <el-option label="按平静数（多在前）" value="calm" />
            <el-option label="按困惑数（多在前）" value="confused" />
            <el-option label="按疲惫数（多在前）" value="tired" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="loading" @click="applyQuery">查询</el-button>
          <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="overview-head">
        <div>
          <span class="section-title">情绪分布总览</span>
          <span class="overview-sub">当前筛选 {{ totals.batches }} 个批次 · 共 {{ totals.total }} 次匿名提交</span>
        </div>
        <span class="overview-note">人数 / 比例双维度 · 按匿名提交条数统计</span>
      </div>
      <div class="mood-tiles">
        <div
          v-for="m in MOODS"
          :key="m.key"
          class="mood-tile"
          :style="{ '--mood-color': m.color, '--mood-soft': m.soft }"
        >
          <div class="mood-tile-head">
            <span class="mood-tile-emoji">{{ m.emoji }}</span>
            <span class="mood-tile-name">{{ m.label }}</span>
            <span class="mood-tile-rate">{{ totals.rates[m.key] }}%</span>
          </div>
          <div class="mood-tile-count"><b>{{ totals.counts[m.key] }}</b><span> 人</span></div>
          <div class="mood-track">
            <div class="mood-fill" :style="{ width: totals.rates[m.key] + '%', background: m.color }"></div>
          </div>
        </div>
      </div>

      <div class="toolbar-line">
        <span class="count-text">
          共 {{ rows.length }} 个采集批次
          <template v-if="query.dateRange && query.dateRange.length === 2">
            （{{ query.dateRange[0] }} ~ {{ query.dateRange[1] }}）
          </template>
        </span>
        <span class="current-class">当前课堂：<b>{{ currentName }}</b></span>
      </div>

      <el-table v-loading="loading" :data="pagedRows" border stripe row-key="id" :empty-text="emptyText">
        <el-table-column label="开始 / 结束时间" min-width="158">
          <template #default="scope">
            <div class="time-main">{{ scope.row.startTime || '—' }}</div>
            <div class="time-sub">结束 {{ scope.row.endTime || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="采集问题" min-width="190">
          <template #default="scope">
            <div class="question-text">{{ scope.row.question || '（未填写问题）' }}</div>
            <div class="emoji-line">
              <span v-for="key in (scope.row.emojis || [])" :key="key" class="emoji-chip">
                {{ moodOf(key).emoji }} {{ moodOf(key).label }}
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-for="m in MOODS" :key="m.key" :label="m.emoji + ' ' + m.label" width="86" align="center">
          <template #default="scope">
            <div class="mood-cell">
              <span class="mood-cell-count" :style="{ color: m.color }">{{ countOf(scope.row, m.key) }}</span>
              <span class="mood-cell-rate">{{ rateOf(scope.row, m.key) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="提交" width="58" align="center">
          <template #default="scope"><b>{{ totalOf(scope.row) }}</b></template>
        </el-table-column>
        <el-table-column label="状态" width="84" align="center">
          <template #default="scope">
            <el-tag :type="batchEnded(scope.row) ? 'info' : 'success'" effect="light" round>
              {{ batchEnded(scope.row) ? '已结束' : '进行中' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="scope">
            <el-button link type="primary" icon="View" @click="openDetail(scope.row)">表情墙</el-button>
            <el-button link type="primary" icon="Edit" @click="startEdit(scope.row)">编辑/延长</el-button>
            <el-button link type="danger" icon="Delete" @click="removeBatch(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager-line">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[5, 8, 10, 20]"
          :total="rows.length"
          layout="total, sizes, prev, pager, next"
          background
          @size-change="page = 1"
        />
      </div>
    </el-card>

    <!-- 表情墙 / 匿名理由 -->
    <el-dialog
      v-model="detailOpen"
      :title="'表情墙 · 批次 #' + (detail.batchId || '')"
      width="800px"
      top="5vh"
      append-to-body
      @closed="detailOpen = false"
    >
      <div v-loading="detailLoading" class="detail-wrap">
        <template v-if="!detailError">
          <div class="detail-top">
            <div class="detail-question">
              <span class="detail-label">采集问题</span>
              <span class="detail-question-text">{{ detail.question || '—' }}</span>
            </div>
            <div class="detail-meta">
              <span>开始：{{ detail.startTime || '—' }}</span>
              <span>结束：{{ detail.endTime || '—' }}</span>
              <span>匿名提交：<b>{{ detailTotal }}</b> 人</span>
            </div>
          </div>

          <div class="detail-section-title">
            情绪分布
            <span class="detail-section-sub">本批次人数与比例</span>
          </div>
          <div class="dist-list">
            <div v-for="m in MOODS" :key="m.key" class="dist-row">
              <span class="dist-label"><span class="dist-emoji">{{ m.emoji }}</span>{{ m.label }}</span>
              <div class="dist-track">
                <div class="dist-fill" :style="{ width: detailRate(m.key) + '%', background: m.color }"></div>
              </div>
              <span class="dist-val">
                <b :style="{ color: m.color }">{{ detailCounts[m.key] }}</b> 人 · {{ detailRate(m.key) }}%
              </span>
            </div>
          </div>

          <div class="detail-section-title wall-title">
            表情墙
            <span class="detail-section-sub">匿名理由，按提交时间从早到晚 · 不显示学生身份</span>
          </div>
          <div v-if="detail.rows.length" class="wall-grid">
            <div
              v-for="(r, idx) in detail.rows"
              :key="r.id || idx"
              class="wall-card"
              :style="{ '--mood-color': moodOf(r.moodType).color, '--mood-soft': moodOf(r.moodType).soft }"
            >
              <div class="wall-head">
                <span class="wall-emoji">{{ moodOf(r.moodType).emoji }}</span>
                <span class="wall-type">{{ moodOf(r.moodType).label }}</span>
                <span class="wall-index">#{{ idx + 1 }}</span>
              </div>
              <div class="wall-reason" :class="{ 'is-empty': !r.reason }">{{ r.reason || '未填写理由' }}</div>
              <div class="wall-time">{{ r.time || '—' }} · 匿名</div>
            </div>
          </div>
          <el-empty v-else-if="!detailLoading" description="还没有人提交，等待学生匿名反馈" :image-size="72" />
        </template>
        <el-empty v-else description="表情墙加载失败，请稍后重试" :image-size="72">
          <el-button type="primary" plain icon="Refresh" @click="reloadDetail">重新加载</el-button>
        </el-empty>
      </div>
      <template #footer>
        <div class="detail-footer">
          <el-button
            icon="Download"
            :disabled="detailLoading || detailError || !detail.rows.length"
            @click="exportDetailCsv"
          >
            导出本批明细 CSV
          </el-button>
          <div class="detail-footer-right">
            <el-button @click="detailOpen = false">关闭</el-button>
            <el-button type="primary" icon="Refresh" :loading="detailLoading" @click="reloadDetail">刷新表情墙</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { saveAs } from 'file-saver'
import { bizDel, bizDownload, bizGet, bizPost, bizPut, getClassroomId, setCurrentClassroom } from '@/utils/biz'

/** 四种心情：key 与后端 / MoodController 的 happy、calm、confused、tired 对齐 */
const MOODS = [
  { key: 'happy', label: '开心', emoji: '😊', color: '#4caf50', soft: '#eef9ec' },
  { key: 'calm', label: '平静', emoji: '😌', color: '#1a73e8', soft: '#eaf2ff' },
  { key: 'confused', label: '困惑', emoji: '🤔', color: '#ff9800', soft: '#fff4e5' },
  { key: 'tired', label: '疲惫', emoji: '😪', color: '#e91e63', soft: '#fdecf2' }
]
const MOOD_MAP = Object.fromEntries(MOODS.map(m => [m.key, m]))

function moodOf(key) {
  return MOOD_MAP[key] || { key, label: key || '未知', emoji: '🙂', color: '#909399', soft: '#f4f4f5' }
}

const classrooms = ref([])
const currentId = ref(getClassroomId())
const classLoading = ref(false)
const loading = ref(false)
const exporting = ref(false)
const submitting = ref(false)
const rows = ref([])
const page = ref(1)
const pageSize = ref(8)
const nowTs = ref(Date.now())
let clock = null

const query = reactive({ dateRange: [], sortBy: 'start' })
const form = reactive({
  question: '你现在的心情怎么样？',
  emojis: MOODS.map(m => m.key),
  durationSec: 60
})
const editingId = ref(null)

const currentClassroom = computed(() => classrooms.value.find(c => c.id === currentId.value) || null)
const currentName = computed(() => {
  return currentClassroom.value?.name || localStorage.getItem('classroomName') || ('课堂 #' + (currentId.value || '—'))
})
const pagedRows = computed(() => rows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))

const totals = computed(() => {
  const counts = { happy: 0, calm: 0, confused: 0, tired: 0 }
  let total = 0
  for (const row of rows.value) {
    for (const m of MOODS) counts[m.key] += countOf(row, m.key)
    total += totalOf(row)
  }
  const rates = {}
  for (const m of MOODS) rates[m.key] = total ? Math.round((counts[m.key] * 100) / total) : 0
  return { counts, rates, total, batches: rows.value.length }
})

const emptyText = computed(() => {
  if (loading.value) return '加载中…'
  if (!currentId.value) return '请先选择或创建课堂'
  if (query.dateRange && query.dateRange.length === 2) return '当前日期筛选条件下暂无采集记录'
  return '还没有心情采集，先在上方发起一次吧'
})

function countOf(row, key) {
  return Number(row?.counts?.[key] || 0)
}
function rateOf(row, key) {
  return Number(row?.rates?.[key] || 0)
}
function totalOf(row) {
  if (row && row.total != null) return Number(row.total)
  return MOODS.reduce((sum, m) => sum + countOf(row, m.key), 0)
}
/** 状态以“启用且在有效期内”为准：后端列表的 status 不会随超时自动改写 */
function batchEnded(row) {
  if (Number(row?.status) !== 1) return true
  const end = row?.endTime ? new Date(String(row.endTime).replace(' ', 'T')).getTime() : NaN
  return Number.isFinite(end) && end <= nowTs.value
}
function clip(text, len = 32) {
  const s = String(text == null ? '' : text)
  return s.length > len ? s.slice(0, len) + '…' : s
}
function filenameStamp() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + p(d.getMonth() + 1) + p(d.getDate()) + '_' + p(d.getHours()) + p(d.getMinutes()) + p(d.getSeconds())
}

/* ------------------------------ 课堂与批次 ------------------------------ */

async function loadClassrooms() {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list')
    const list = res && res.code === 200 ? (res.data || []) : []
    classrooms.value = list
    if (!list.length) {
      currentId.value = null
      rows.value = []
      return
    }
    // 默认使用 localStorage.classroomId（缺省为 1）；若不存在则回退到第一节课堂并保存
    const target = list.find(c => c.id === currentId.value) || list.find(c => c.id === getClassroomId()) || list[0]
    currentId.value = target.id
    setCurrentClassroom(target)
    await loadBatches()
  } catch (e) {
    // 请求拦截器已提示，保留现有页面状态
  } finally {
    classLoading.value = false
  }
}

function buildFilterParams() {
  const params = { classroomId: currentId.value, sortBy: query.sortBy }
  if (Array.isArray(query.dateRange) && query.dateRange.length === 2 && query.dateRange[0] && query.dateRange[1]) {
    params.start = query.dateRange[0]
    params.end = query.dateRange[1]
  }
  return params
}

async function loadBatches() {
  if (!currentId.value) {
    rows.value = []
    return
  }
  loading.value = true
  try {
    const res = await bizGet('mood/batches', buildFilterParams())
    if (res && res.code === 200) {
      rows.value = res.data || []
      const maxPage = Math.max(1, Math.ceil(rows.value.length / pageSize.value))
      if (page.value > maxPage) page.value = maxPage
    }
  } catch (e) {
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function refresh() {
  await loadClassrooms()
}

function onClassroomChange(val) {
  const target = classrooms.value.find(c => c.id === val)
  if (!target) return
  currentId.value = target.id
  setCurrentClassroom(target)
  resetForm()
  query.dateRange = []
  query.sortBy = 'start'
  page.value = 1
  detailOpen.value = false
  loadBatches()
  ElMessage.success('已切换到课堂「' + target.name + '」')
}

function applyQuery() {
  page.value = 1
  loadBatches()
}

function resetQuery() {
  query.dateRange = []
  query.sortBy = 'start'
  page.value = 1
  loadBatches()
}

/* ------------------------------ 发起 / 编辑 / 删除 ------------------------------ */

function resetForm() {
  editingId.value = null
  form.question = '你现在的心情怎么样？'
  form.emojis = MOODS.map(m => m.key)
  form.durationSec = 60
}

function startEdit(row) {
  editingId.value = row.id
  form.question = row.question || '你现在的心情怎么样？'
  const allowed = MOODS.map(m => m.key).filter(k => (row.emojis || []).includes(k))
  form.emojis = allowed.length ? allowed : MOODS.map(m => m.key)
  // 与旧页面一致：编辑时“秒数”表示本次要延长的 addSec，默认 60
  form.durationSec = 60
  if (typeof window !== 'undefined') window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function submitForm() {
  if (submitting.value) return
  if (!currentId.value) {
    ElMessage.warning('请先选择课堂')
    return
  }
  const question = form.question.trim()
  if (!question) {
    ElMessage.warning('请填写采集问题')
    return
  }
  if (!form.emojis.length) {
    ElMessage.warning('至少选择一种表情')
    return
  }
  const seconds = Number(form.durationSec)
  if (!Number.isInteger(seconds) || seconds < 10 || seconds > 3600) {
    ElMessage.warning('限时须为 10~3600 的整数秒')
    return
  }

  const wasEdit = !!editingId.value
  const targetId = editingId.value
  submitting.value = true
  try {
    let res
    if (wasEdit) {
      // 旧 JS：PUT { question, emojis, addSec } —— addSec 是在原结束时间上延长
      res = await bizPut('mood/batch/' + targetId, { question, emojis: [...form.emojis], addSec: seconds })
    } else {
      // 旧 JS：POST { classroomId, question, emojis, durationSec }
      res = await bizPost('mood/batch', {
        classroomId: currentId.value,
        question,
        emojis: [...form.emojis],
        durationSec: seconds
      })
    }
    if (res && res.code === 200) {
      ElMessage.success(wasEdit ? '已保存修改，结束时间延长 ' + seconds + ' 秒' : '心情采集已发起，限时 ' + seconds + ' 秒')
      resetForm()
      if (!wasEdit) {
        // 新批次按“最新在前”展示：清掉可能把新批次过滤掉的日期条件
        query.dateRange = []
        query.sortBy = 'start'
        page.value = 1
      }
      await loadBatches()
      if (wasEdit && detailOpen.value && detail.batchId === targetId) loadDetail(targetId)
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function removeBatch(row) {
  try {
    await ElMessageBox.confirm(
      '确定删除这次采集「' + clip(row.question, 36) + '」及其全部匿名记录吗？删除后不可恢复。',
      '删除采集确认',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('mood/batch/' + row.id)
    if (res && res.code === 200) {
      ElMessage.success('采集及匿名记录已删除')
      if (editingId.value === row.id) resetForm()
      if (detailOpen.value && detail.batchId === row.id) detailOpen.value = false
      await loadBatches()
    }
  } catch (e) {
    // 请求拦截器已提示
  }
}

/* ------------------------------ 导出（整课堂 / 单批次） ------------------------------ */

async function exportCsv() {
  if (!currentId.value) {
    ElMessage.warning('请先选择课堂')
    return
  }
  if (!rows.value.length) {
    ElMessage.warning('当前筛选条件下没有可导出的心情记录')
    return
  }
  exporting.value = true
  try {
    // 后端实际接口：GET /biz/mood/export?classroomId=&start=&end= （按课堂导出匿名明细，可按日期过滤）
    const params = buildFilterParams()
    delete params.sortBy
    await bizDownload('mood/export', params, '心情反馈_匿名明细_课堂' + currentId.value + '_' + filenameStamp() + '.csv')
    ElMessage.success('匿名明细 CSV 已开始下载')
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    exporting.value = false
  }
}

function csvCell(value) {
  let s = value == null ? '' : String(value)
  if (/^[=+\-@\t\r]/.test(s)) s = "'" + s
  if (/[",\r\n]/.test(s)) s = '"' + s.replace(/"/g, '""') + '"'
  return s
}

function exportDetailCsv() {
  if (!detail.rows.length) return
  const lines = [['批次开始时间', '心情', '匿名理由', '提交时间'].map(csvCell).join(',')]
  for (const r of detail.rows) {
    lines.push([detail.startTime || '', moodOf(r.moodType).label || r.moodLabel || '', r.reason || '', r.time || ''].map(csvCell).join(','))
  }
  const blob = new Blob(['\ufeff' + lines.join('\r\n') + '\r\n'], { type: 'text/csv;charset=utf-8' })
  saveAs(blob, '心情反馈_批次' + detail.batchId + '_匿名明细.csv')
  ElMessage.success('本批匿名明细 CSV 已导出')
}

/* ------------------------------ 表情墙（匿名） ------------------------------ */

const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref(false)
const detail = reactive({ batchId: null, question: '', startTime: '', endTime: '', rows: [] })

const detailCounts = computed(() => {
  const counts = { happy: 0, calm: 0, confused: 0, tired: 0 }
  for (const r of detail.rows) {
    if (counts[r.moodType] != null) counts[r.moodType] += 1
  }
  return counts
})
const detailTotal = computed(() => detail.rows.length)

function detailRate(key) {
  return detailTotal.value ? Math.round((detailCounts.value[key] * 100) / detailTotal.value) : 0
}

async function loadDetail(batchId) {
  detailLoading.value = true
  detailError.value = false
  try {
    const res = await bizGet('mood/detail', { batchId })
    if (res && res.code === 200 && res.data) {
      detail.question = res.data.question || ''
      detail.startTime = res.data.startTime || ''
      detail.endTime = res.data.endTime || ''
      detail.rows = res.data.rows || []
    } else {
      detailError.value = true
    }
  } catch (e) {
    detailError.value = true
  } finally {
    detailLoading.value = false
  }
}

function openDetail(row) {
  detail.batchId = row.id
  detail.question = row.question || ''
  detail.startTime = row.startTime || ''
  detail.endTime = row.endTime || ''
  detail.rows = []
  detailError.value = false
  detailOpen.value = true
  loadDetail(row.id)
}

function reloadDetail() {
  if (detail.batchId != null) loadDetail(detail.batchId)
}

onMounted(async () => {
  clock = setInterval(() => {
    nowTs.value = Date.now()
  }, 30000)
  await loadClassrooms()
})

onBeforeUnmount(() => {
  if (clock) clearInterval(clock)
  clock = null
})
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.class-label { font-size: 13px; color: #606266; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }

.form-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin: 2px 0 10px; }
.section-title { font-size: 15px; font-weight: 700; color: #1f2d3d; }
.edit-hint { margin-left: 8px; font-size: 12px; color: #e6a23c; }
.mood-form :deep(.el-form-item) { margin-bottom: 14px; }
.emoji-checks { display: flex; flex-wrap: wrap; gap: 8px 0; }
.emoji-check { margin-right: 10px !important; border-radius: 8px; }
.emoji-check :deep(.el-checkbox__label) { font-size: 13px; }
.emoji-check-emoji { font-size: 16px; margin-right: 3px; }
.field-tip { margin-left: 10px; color: #909399; font-size: 12px; line-height: 1.5; }

.query-form { margin-bottom: 2px; }
.overview-head { display: flex; align-items: baseline; justify-content: space-between; gap: 8px; flex-wrap: wrap; margin: 4px 0 10px; }
.overview-sub { margin-left: 8px; color: #8a94a6; font-size: 12px; }
.overview-note { color: #a0a8b6; font-size: 12px; }
.mood-tiles { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-bottom: 14px; }
.mood-tile {
  border: 1px solid #edf0f5;
  border-top: 3px solid var(--mood-color);
  border-radius: 10px;
  padding: 10px 14px 12px;
  background: linear-gradient(180deg, var(--mood-soft), #fff 72%);
}
.mood-tile-head { display: flex; align-items: center; gap: 6px; }
.mood-tile-emoji { font-size: 20px; line-height: 1; }
.mood-tile-name { flex: 1; font-size: 13px; font-weight: 600; color: #303133; }
.mood-tile-rate { font-size: 20px; font-weight: 700; color: var(--mood-color); }
.mood-tile-count { margin-top: 4px; color: #606266; font-size: 12px; }
.mood-tile-count b { margin-right: 2px; font-size: 18px; color: #1f2d3d; }
.mood-track { height: 6px; margin-top: 8px; background: #eef1f5; border-radius: 999px; overflow: hidden; }
.mood-fill { height: 100%; border-radius: 999px; transition: width 0.3s ease; }

.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; margin: 6px 0 10px; font-size: 13px; color: #606266; }
.current-class b { color: #1677ff; }

.time-main { color: #303133; font-size: 13px; line-height: 1.5; }
.time-sub { margin-top: 2px; color: #909399; font-size: 12px; line-height: 1.5; }
.question-text { color: #303133; line-height: 1.5; word-break: break-word; }
.emoji-line { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 5px; }
.emoji-chip { display: inline-block; height: 20px; padding: 0 6px; border-radius: 10px; background: #f4f7fb; color: #606266; font-size: 12px; line-height: 20px; white-space: nowrap; }
.mood-cell { display: flex; align-items: baseline; justify-content: center; gap: 4px; }
.mood-cell-count { font-size: 16px; font-weight: 700; }
.mood-cell-rate { font-size: 12px; color: #909399; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

/* 表情墙弹窗 */
.detail-wrap { min-height: 260px; max-height: 66vh; overflow-y: auto; padding-right: 4px; }
.detail-top { padding: 12px 14px; margin-bottom: 14px; background: #f7f9fc; border: 1px solid #eef1f6; border-radius: 10px; }
.detail-question { display: flex; align-items: flex-start; gap: 10px; }
.detail-label { flex: none; padding: 2px 7px; margin-top: 1px; border-radius: 4px; background: #1677ff; color: #fff; font-size: 12px; line-height: 18px; }
.detail-question-text { font-size: 15px; font-weight: 600; color: #1f2d3d; line-height: 1.6; word-break: break-word; }
.detail-meta { display: flex; flex-wrap: wrap; gap: 6px 18px; margin-top: 8px; color: #7b8798; font-size: 12px; }
.detail-meta b { color: #303133; }
.detail-section-title { display: flex; align-items: baseline; gap: 8px; margin: 14px 0 8px; font-size: 14px; font-weight: 700; color: #1f2d3d; }
.detail-section-sub { font-size: 12px; font-weight: 400; color: #909399; }
.dist-list { display: flex; flex-direction: column; gap: 8px; }
.dist-row { display: flex; align-items: center; gap: 10px; font-size: 13px; }
.dist-label { flex: none; display: flex; align-items: center; gap: 4px; width: 82px; color: #303133; }
.dist-emoji { font-size: 16px; }
.dist-track { flex: 1; height: 14px; background: #eef1f5; border-radius: 7px; overflow: hidden; }
.dist-fill { height: 100%; border-radius: 7px; transition: width 0.3s ease; }
.dist-val { flex: none; width: 120px; text-align: right; color: #606266; font-size: 12px; }
.dist-val b { font-size: 14px; }
.wall-title { margin-top: 18px; }
.wall-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.wall-card { padding: 10px 12px; border: 1px solid #ebeef5; border-left: 3px solid var(--mood-color); border-radius: 8px; background: linear-gradient(180deg, var(--mood-soft), #fff 60%); }
.wall-head { display: flex; align-items: center; gap: 6px; }
.wall-emoji { font-size: 20px; line-height: 1; }
.wall-type { font-size: 13px; font-weight: 600; color: var(--mood-color); }
.wall-index { margin-left: auto; font-size: 11px; color: #c0c4cc; }
.wall-reason { margin-top: 7px; color: #303133; font-size: 13px; line-height: 1.6; white-space: pre-wrap; word-break: break-word; }
.wall-reason.is-empty { color: #c0c4cc; font-style: italic; }
.wall-time { margin-top: 8px; color: #909399; font-size: 12px; }
.detail-footer { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
.detail-footer-right { display: flex; gap: 8px; }

@media (max-width: 900px) {
  .mood-tiles { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .wall-grid { grid-template-columns: 1fr; }
  .field-tip { display: block; margin-left: 0; }
}
</style>
