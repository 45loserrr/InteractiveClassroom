<template>
  <div class="app-container biz-page batch-page">
    <!-- 顶部：标题 + 当前课堂 + 新建批次 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">答题批次</span>
            <span class="hero-sub">模块 10 · 课堂答题批次与出题</span>
          </div>
          <div class="hero-side">
            <span class="hero-side-label">当前课堂</span>
            <el-select
              v-model="createForm.classroomId"
              placeholder="请选择课堂"
              style="width: 260px"
              :loading="classLoading"
              :disabled="!classrooms.length"
              @change="onClassroomChange"
            >
              <el-option
                v-for="c in classrooms"
                :key="c.id"
                :label="c.name + '（' + (c.code || '—') + ' · ID ' + c.id + '）'"
                :value="c.id"
              />
            </el-select>
            <el-button icon="Refresh" :loading="loading || classLoading" @click="refreshAll">刷新</el-button>
          </div>
        </div>
      </template>

      <el-alert
        v-if="!classLoading && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        class="mb10"
        title="暂无可选课堂：课堂列表为空或加载失败，请先到「建课与课堂」创建课堂后点击刷新。"
      />

      <el-form
        ref="createRef"
        :model="createForm"
        :rules="createRules"
        :inline="true"
        label-width="82px"
        class="create-form"
        @submit.prevent
      >
        <el-form-item label="批次名称" prop="name">
          <el-input
            v-model="createForm.name"
            placeholder="如：第13周随堂测"
            maxlength="100"
            clearable
            style="width: 210px"
            @keyup.enter="createBatch"
          />
        </el-form-item>
        <el-form-item label="开始时间" prop="startTime">
          <el-date-picker
            v-model="createForm.startTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            :default-time="defaultStartTime"
            placeholder="选择开始时间"
            style="width: 195px"
          />
        </el-form-item>
        <el-form-item label="限时(秒)" prop="duration">
          <el-input-number
            v-model="createForm.duration"
            :min="0"
            :max="86400"
            :step="60"
            controls-position="right"
            style="width: 125px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Plus" :loading="creating" @click="createBatch">创建批次</el-button>
          <el-button icon="RefreshLeft" @click="resetCreate(true)">清空</el-button>
        </el-form-item>
      </el-form>

      <div class="pick-block">
        <div class="pick-head">
          <span class="pick-label">从题库选题</span>
          <span class="pick-sub">{{ currentClassroomName }}</span>
          <span class="pick-count">已选 <b>{{ createForm.exerciseIds.length }}</b> / {{ bank.length }} 题</span>
          <span class="pick-tools">
            <el-button link type="primary" :disabled="!bank.length || bankLoading" @click="selectAllBank">全选</el-button>
            <el-button link :disabled="!createForm.exerciseIds.length" @click="clearSelected">清空已选</el-button>
            <el-button link type="primary" icon="Refresh" :loading="bankLoading" @click="loadBank">刷新题库</el-button>
          </span>
        </div>
        <el-checkbox-group v-if="bank.length" v-model="createForm.exerciseIds" class="q-picker">
          <el-checkbox v-for="(q, idx) in bank" :key="q.id" :value="q.id" class="q-item">
            <span class="q-no">Q{{ idx + 1 }}</span>
            <span class="q-title">{{ q.title }}</span>
            <el-tag size="small" type="success" effect="plain" class="q-ans">答案 {{ q.answer || '—' }}</el-tag>
            <span v-if="q.difficulty" class="q-diff">{{ difficultyText(q.difficulty) }}</span>
          </el-checkbox>
        </el-checkbox-group>
        <div v-else class="empty-tip">
          {{ bankLoading ? '正在加载题库…' : '该课堂暂无题目，请先到「题库管理」添加题目后再创建批次。' }}
        </div>
      </div>

      <div class="tip-line">
        状态流转：未开始 → 进行中 → 已结束；未开始/进行中可改题，已结束/已作废不可改题；仅未开始或已作废的批次可删除（已结束的批次可先作废再删除）。限时填 0 表示不限时。
      </div>
    </el-card>

    <!-- 批次列表 -->
    <el-card shadow="never" class="mt12">
      <div class="list-head">
        <div class="list-title">
          批次列表 <span class="count-text">共 {{ rows.length }} 个批次</span>
        </div>
        <div class="list-tools">
          <span class="tool-label">排序</span>
          <el-select v-model="sortBy" style="width: 130px" @change="onSortChange">
            <el-option label="最新" value="id" />
            <el-option label="开始时间" value="startTime" />
            <el-option label="状态" value="status" />
          </el-select>
          <el-button icon="Refresh" :loading="loading" @click="refreshAll">刷新列表</el-button>
        </div>
      </div>

      <div class="scope-line">
        <span>当前课堂：<b>{{ currentClassroomName }}</b></span>
        <span class="dot">·</span>
        <span>按「{{ sortLabel }}」排序</span>
        <span class="status-chips">
          <span class="chip chip-wait">未开始 {{ statusSummary[0] }}</span>
          <span class="chip chip-run">进行中 {{ statusSummary[1] }}</span>
          <span class="chip chip-done">已结束 {{ statusSummary[2] }}</span>
          <span class="chip chip-void">已作废 {{ statusSummary[3] }}</span>
        </span>
      </div>

      <div class="current-bar">
        <div class="current-left">
          <span class="current-label">当前批次</span>
          <el-select
            v-model="currentBatchId"
            placeholder="请选择当前批次"
            style="width: 240px"
            :disabled="!rows.length"
          >
            <el-option
              v-for="b in rows"
              :key="b.id"
              :label="'#' + b.id + ' ' + (b.name || '未命名批次')"
              :value="b.id"
            />
          </el-select>
          <span v-if="currentBatch" class="current-meta">
            {{ statusLabel(currentBatch.status) }} · {{ currentBatch.startTime || '未设置开始时间' }} · {{ durationText(currentBatch.duration) }}
          </span>
          <span v-else class="current-meta">暂无可选批次</span>
        </div>
        <div class="current-actions">
          <el-button icon="Download" :disabled="!currentBatchId" :loading="exporting" @click="exportCurrent">
            导出当前批次 CSV
          </el-button>
          <el-button type="primary" plain icon="DataAnalysis" :disabled="!currentBatchId" @click="openStats(currentBatchId)">
            批次统计
          </el-button>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="pagedRows"
        border
        stripe
        :row-class-name="rowClassName"
        empty-text="暂无批次，可在上方新建"
      >
        <el-table-column label="编号" prop="id" width="64" align="center" />
        <el-table-column label="批次名称" min-width="190">
          <template #default="scope">
            <span class="batch-name">{{ scope.row.name || '未命名批次' }}</span>
            <el-tag v-if="scope.row.id === currentBatchId" size="small" effect="plain" class="cur-tag">当前</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="开始时间" width="168">
          <template #default="scope">{{ scope.row.startTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="限时" width="96" align="center">
          <template #default="scope">
            <span :class="{ muted: !scope.row.duration }">{{ durationText(scope.row.duration) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="92" align="center">
          <template #default="scope">
            <el-tag :type="statusType(scope.row.status)">{{ statusLabel(scope.row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" align="center" fixed="right">
          <template #default="scope">
            <el-button link type="primary" @click="viewBatch(scope.row)">详情</el-button>
            <el-button link type="primary" :disabled="!canEdit(scope.row)" @click="openPick(scope.row)">改题</el-button>
            <el-button
              v-if="scope.row.status === 0"
              link
              type="success"
              :disabled="busyId === scope.row.id"
              @click="startBatch(scope.row)"
            >开始</el-button>
            <el-button
              v-else-if="scope.row.status === 1"
              link
              type="warning"
              :disabled="busyId === scope.row.id"
              @click="endBatch(scope.row)"
            >结束</el-button>
            <el-button
              v-if="scope.row.status !== 3"
              link
              type="warning"
              :disabled="busyId === scope.row.id"
              @click="voidBatch(scope.row)"
            >作废</el-button>
            <el-button
              link
              type="danger"
              :disabled="!canDelete(scope.row) || busyId === scope.row.id"
              @click="deleteBatch(scope.row)"
            >删除</el-button>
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
          @size-change="page = 1"
        />
      </div>
      <div class="foot-note">
        提示：删除仅对「未开始」或「已作废」批次开放；已结束批次可在列表中点「作废」后再删除。导出与统计作用于上方「当前批次」。
      </div>
    </el-card>

    <!-- 批次详情 -->
    <el-dialog v-model="detailOpen" :title="detailTitle" width="900px" append-to-body>
      <div v-loading="detailLoading" class="dialog-body">
        <el-alert
          v-if="detailError"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          :title="'批次详情加载失败：' + detailError"
        />
        <template v-if="detailData">
          <el-descriptions :column="3" border size="small">
            <el-descriptions-item label="批次名称">{{ detailBatchInfo.name || '未命名批次' }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusType(detailBatchInfo.status)" size="small">{{ statusLabel(detailBatchInfo.status) }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="所属课堂">{{ currentClassroomName }}（#{{ detailBatchInfo.classroomId }}）</el-descriptions-item>
            <el-descriptions-item label="开始时间">{{ detailBatchInfo.startTime || '—' }}</el-descriptions-item>
            <el-descriptions-item label="限时">{{ durationText(detailBatchInfo.duration) }}</el-descriptions-item>
            <el-descriptions-item label="题目 / 总分">{{ (detailData.questions || []).length }} 题 / {{ detailTotalScore }} 分</el-descriptions-item>
          </el-descriptions>
          <div class="dialog-sec-title">
            批次题目 <span class="muted">（老师端视角，含正确答案与解析）</span>
          </div>
          <el-table v-if="(detailData.questions || []).length" :data="detailData.questions" border size="small">
            <el-table-column type="index" label="#" width="48" align="center" />
            <el-table-column label="题目与解析" min-width="300">
              <template #default="scope">
                <div class="q-title-text">{{ scope.row.title }}</div>
                <div v-if="scope.row.analysis" class="q-analysis">解析：{{ scope.row.analysis }}</div>
              </template>
            </el-table-column>
            <el-table-column label="选项" min-width="230">
              <template #default="scope">
                <div v-for="(opt, oi) in splitOptions(scope.row.options)" :key="oi" class="opt-line">{{ opt }}</div>
                <span v-if="!splitOptions(scope.row.options).length" class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="答案" width="72" align="center">
              <template #default="scope">
                <el-tag v-if="scope.row.answer" type="success" size="small">{{ scope.row.answer }}</el-tag>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="分值" width="70" align="center">
              <template #default="scope">{{ scope.row.score }} 分</template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="该批次暂无题目，可通过「改题」补充" :image-size="64" />
        </template>
        <el-empty v-else-if="!detailLoading && !detailError" description="暂无批次详情" :image-size="64" />
      </div>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
        <el-button
          v-if="detailData && canEdit(detailData.batch)"
          type="primary"
          plain
          @click="editFromDetail"
        >改题</el-button>
      </template>
    </el-dialog>

    <!-- 改题 -->
    <el-dialog
      v-model="pickOpen"
      :title="'改题' + (pickRow ? ' · #' + pickRow.id + ' ' + (pickRow.name || '未命名批次') : '')"
      width="780px"
      append-to-body
      :close-on-click-modal="false"
    >
      <div class="dialog-body">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="mb10"
          title="保存后将用本次勾选的题目替换该批次原有题目；已结束或已作废的批次不可改题。"
        />
        <el-alert
          v-if="pickError"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          :title="'题目加载失败：' + pickError"
        />
        <div v-loading="pickLoading" class="pick-dialog-body">
          <div class="pick-head">
            <span class="pick-label">从题库选题</span>
            <span class="pick-sub">{{ currentClassroomName }}</span>
            <span class="pick-count">已选 <b>{{ pickIds.length }}</b> / {{ pickBank.length }} 题</span>
            <span class="pick-tools">
              <el-button link type="primary" :disabled="!pickBank.length || pickLoading" @click="pickAll">全选</el-button>
              <el-button link :disabled="!pickIds.length || pickLoading" @click="clearPick">清空已选</el-button>
            </span>
          </div>
          <el-checkbox-group v-if="pickBank.length" v-model="pickIds" class="q-picker pick-scroll">
            <el-checkbox v-for="(q, idx) in pickBank" :key="q.id" :value="q.id" class="q-item">
              <span class="q-no">Q{{ idx + 1 }}</span>
              <span class="q-title">{{ q.title }}</span>
              <el-tag size="small" type="success" effect="plain" class="q-ans">答案 {{ q.answer || '—' }}</el-tag>
              <span v-if="q.difficulty" class="q-diff">{{ difficultyText(q.difficulty) }}</span>
            </el-checkbox>
          </el-checkbox-group>
          <el-empty
            v-else-if="!pickLoading && !pickError"
            description="该课堂题库暂无题目，请先到「题库管理」添加题目"
            :image-size="64"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="pickOpen = false">取消</el-button>
        <el-button
          type="primary"
          :loading="pickSaving"
          :disabled="pickLoading || !!pickError || !pickIds.length"
          @click="savePick"
        >保存题目（{{ pickIds.length }} 题）</el-button>
      </template>
    </el-dialog>

    <!-- 批次统计 -->
    <el-dialog
      v-model="statsOpen"
      :title="'批次统计' + (statsBatch && statsBatch.name ? ' · ' + statsBatch.name : '')"
      width="640px"
      append-to-body
    >
      <div v-loading="statsLoading" class="dialog-body stats-body">
        <el-alert
          v-if="statsError"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          :title="'批次统计加载失败：' + statsError"
        />
        <template v-if="statsData">
          <div class="stat-grid">
            <div class="stat-card">
              <div class="stat-label">参与人数</div>
              <div class="stat-value">{{ statsData.joinCount ?? 0 }}<span class="unit">人</span></div>
              <div class="stat-sub">有作答记录的学生数</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">答卷数</div>
              <div class="stat-value">{{ statsData.answerCount ?? 0 }}<span class="unit">条</span></div>
              <div class="stat-sub">已提交的作答记录</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">平均分</div>
              <div class="stat-value">{{ statsData.avgScore ?? 0 }}<span class="unit">分</span></div>
              <div class="stat-sub">按每题分值累计 ÷ 参与人数</div>
            </div>
            <div class="stat-card">
              <div class="stat-label">正确率</div>
              <div class="stat-value">{{ statsData.correctRate ?? 0 }}<span class="unit">%</span></div>
              <div class="stat-sub">答对条数 ÷ 答卷数</div>
            </div>
          </div>
          <div class="stat-progress">
            <div class="bar-head">
              <span>整体正确率</span>
              <b>{{ statsData.correctRate ?? 0 }}%</b>
            </div>
            <el-progress
              :percentage="clampPercent(statsData.correctRate)"
              :stroke-width="14"
              :color="rateColor(statsData.correctRate)"
            />
          </div>
          <div v-if="!Number(statsData.answerCount)" class="empty-note">该批次暂无学生作答数据，统计值均为 0。</div>
          <div class="stats-note">
            统计口径：该批次全部已提交答卷；参与人数按学生去重；平均分 = 答对题目分值之和 ÷ 参与人数；正确率 = 答对条数 ÷ 答卷条数。
          </div>
        </template>
        <el-empty v-else-if="!statsLoading && !statsError" description="暂无统计数据" :image-size="64" />
      </div>
      <template #footer>
        <el-button @click="statsOpen = false">关闭</el-button>
        <el-button type="primary" plain :loading="statsLoading" @click="retryStats">重新统计</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizDel,
  bizDownload,
  bizGet,
  bizPost,
  bizPut,
  getClassroomId,
  setCurrentClassroom
} from '@/utils/biz'

/* ---------------- 状态 ---------------- */
const STATUS = {
  0: { label: '未开始', type: 'info' },
  1: { label: '进行中', type: 'success' },
  2: { label: '已结束', type: 'warning' },
  3: { label: '已作废', type: 'danger' }
}

const classrooms = ref([])
const classLoading = ref(false)
const loading = ref(false)
const bankLoading = ref(false)
const creating = ref(false)
const exporting = ref(false)
const busyId = ref(null)
const bank = ref([])
const rows = ref([])
const page = ref(1)
const pageSize = ref(8)
const sortBy = ref('id')
const currentBatchId = ref(null)

const createRef = ref()
const defaultStartTime = new Date(2000, 1, 1, 8, 0, 0)
const createForm = reactive({
  classroomId: getClassroomId(),
  name: '',
  startTime: '',
  duration: 0,
  exerciseIds: []
})

const createRules = {
  name: [
    { required: true, message: '请填写批次名称', trigger: 'blur' },
    { max: 100, message: '批次名称不能超过 100 个字符', trigger: 'blur' }
  ],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  duration: [
    {
      validator: (rule, value, cb) => {
        const n = Number(value)
        if (value === null || value === undefined || value === '' || !Number.isInteger(n) || n < 0) {
          cb(new Error('限时须为不小于 0 的整数'))
        } else {
          cb()
        }
      },
      trigger: 'change'
    }
  ]
}

/* 统计 / 详情 / 改题 */
const statsOpen = ref(false)
const statsLoading = ref(false)
const statsError = ref('')
const statsData = ref(null)
const statsBatch = ref(null)
let statsSeq = 0
let statsBatchId = null

const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailData = ref(null)
const detailBatch = ref(null)
let detailSeq = 0

const pickOpen = ref(false)
const pickLoading = ref(false)
const pickError = ref('')
const pickSaving = ref(false)
const pickRow = ref(null)
const pickBank = ref([])
const pickIds = ref([])
let pickSeq = 0

/* 异步令牌，避免快速切换课堂/排序时旧响应覆盖新数据 */
let batchSeq = 0
let bankSeq = 0

/* ---------------- 计算属性 ---------------- */
const currentClassroomName = computed(() => {
  const found = classrooms.value.find(c => Number(c.id) === Number(createForm.classroomId))
  return found?.name || localStorage.getItem('classroomName') || '软件工程'
})
const currentBatch = computed(() => rows.value.find(b => b.id === currentBatchId.value) || null)
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return rows.value.slice(start, start + pageSize.value)
})
const sortLabel = computed(() => ({ id: '最新', startTime: '开始时间', status: '状态' }[sortBy.value] || '最新'))
const statusSummary = computed(() => {
  const c = { 0: 0, 1: 0, 2: 0, 3: 0 }
  rows.value.forEach(b => {
    if (c[b.status] !== undefined) c[b.status] += 1
  })
  return c
})
const detailBatchInfo = computed(() => detailData.value?.batch || detailBatch.value || {})
const detailTotalScore = computed(() =>
  (detailData.value?.questions || []).reduce((sum, q) => sum + (Number(q.score) || 0), 0)
)
const detailTitle = computed(() => {
  const name = detailBatchInfo.value?.name
  return '批次详情' + (name ? ' · ' + name : '')
})

/* ---------------- 工具函数 ---------------- */
function pad2(n) {
  return String(n).padStart(2, '0')
}
function fmtDateTime(d) {
  const date = d instanceof Date ? d : new Date()
  return (
    date.getFullYear() + '-' + pad2(date.getMonth() + 1) + '-' + pad2(date.getDate()) +
    ' ' + pad2(date.getHours()) + ':' + pad2(date.getMinutes()) + ':' + pad2(date.getSeconds())
  )
}
function statusLabel(s) {
  return STATUS[s]?.label || '未知状态'
}
function statusType(s) {
  return STATUS[s]?.type || 'info'
}
function canEdit(b) {
  return !!b && (b.status === 0 || b.status === 1)
}
function canDelete(b) {
  return !!b && (b.status === 0 || b.status === 3)
}
function durationText(d) {
  const n = Number(d || 0)
  return n > 0 ? n + ' 秒' : '不限时'
}
function difficultyText(d) {
  return { easy: '简单', normal: '中等', hard: '困难' }[d] || d
}
function splitOptions(options) {
  if (!options) return []
  if (Array.isArray(options)) return options.map(String)
  return String(options).split('|').map(s => s.trim()).filter(Boolean)
}
function clampPercent(v) {
  const n = Number(v)
  if (!Number.isFinite(n)) return 0
  return Math.min(100, Math.max(0, n))
}
function rateColor(v) {
  const n = Number(v) || 0
  if (n >= 80) return '#67c23a'
  if (n >= 60) return '#e6a23c'
  return '#f56c6c'
}
function safeFileName(name) {
  return String(name || '批次')
    .replace(/[\\/:*?"<>|\r\n]+/g, '_')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 60) || '批次'
}
function rowClassName({ row }) {
  return row.id === currentBatchId.value ? 'is-current-row' : ''
}

/* ---------------- 加载 ---------------- */
async function loadClassrooms() {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list')
    classrooms.value = Array.isArray(res?.data) ? res.data : []
  } catch (e) {
    classrooms.value = []
  } finally {
    classLoading.value = false
  }
  if (classrooms.value.length) {
    const has = classrooms.value.some(c => Number(c.id) === Number(createForm.classroomId))
    if (!has) createForm.classroomId = classrooms.value[0].id
    const selected = classrooms.value.find(c => Number(c.id) === Number(createForm.classroomId))
    if (selected) setCurrentClassroom(selected)
  }
}

async function loadBank() {
  const cid = Number(createForm.classroomId)
  const seq = ++bankSeq
  bankLoading.value = true
  try {
    const res = await bizGet('exercise/bank', { classroomId: cid })
    if (seq !== bankSeq) return
    bank.value = Array.isArray(res?.data) ? res.data : []
    // 切换课堂后只保留仍属于当前课堂题库的已选题目
    const allowed = new Set(bank.value.map(q => Number(q.id)))
    createForm.exerciseIds = createForm.exerciseIds.filter(id => allowed.has(Number(id)))
  } catch (e) {
    if (seq === bankSeq) {
      bank.value = []
      createForm.exerciseIds = []
    }
  } finally {
    if (seq === bankSeq) bankLoading.value = false
  }
}

async function loadBatches(preferId) {
  const cid = Number(createForm.classroomId)
  const seq = ++batchSeq
  loading.value = true
  try {
    const res = await bizGet('batch/list', { classroomId: cid, sortBy: sortBy.value })
    if (seq !== batchSeq) return
    rows.value = Array.isArray(res?.data) ? res.data : []
    const ids = new Set(rows.value.map(b => Number(b.id)))
    const target = preferId != null ? Number(preferId) : Number(currentBatchId.value)
    currentBatchId.value = ids.has(target) ? target : (rows.value[0]?.id ?? null)
    const maxPage = Math.max(1, Math.ceil(rows.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  } catch (e) {
    if (seq === batchSeq) {
      rows.value = []
      currentBatchId.value = null
    }
  } finally {
    if (seq === batchSeq) loading.value = false
  }
}

async function refreshAll() {
  await loadClassrooms()
  await Promise.all([loadBank(), loadBatches()])
}

async function onClassroomChange(cid) {
  const cls = classrooms.value.find(c => Number(c.id) === Number(cid))
  if (cls) setCurrentClassroom(cls)
  currentBatchId.value = null
  page.value = 1
  createForm.exerciseIds = []
  await Promise.all([loadBank(), loadBatches()])
  nextTick(() => createRef.value?.clearValidate())
}

async function onSortChange() {
  page.value = 1
  await loadBatches()
}

/* ---------------- 新建 ---------------- */
function resetCreate(showTip) {
  createForm.name = ''
  createForm.startTime = fmtDateTime(new Date())
  createForm.duration = 0
  createForm.exerciseIds = []
  nextTick(() => createRef.value?.clearValidate())
  if (showTip) ElMessage.info('已清空新建表单')
}

function selectAllBank() {
  createForm.exerciseIds = bank.value.map(q => q.id)
}
function clearSelected() {
  createForm.exerciseIds = []
}

async function createBatch() {
  if (creating.value) return
  try {
    await createRef.value.validate()
  } catch (e) {
    return
  }
  const name = String(createForm.name || '').trim()
  if (!name) {
    ElMessage.warning('请填写批次名称')
    return
  }
  if (!createForm.exerciseIds.length) {
    ElMessage.warning('请至少选择一道题目')
    return
  }
  creating.value = true
  try {
    const res = await bizPost('batch', {
      classroomId: Number(createForm.classroomId),
      name,
      startTime: createForm.startTime || fmtDateTime(new Date()),
      duration: Number(createForm.duration || 0),
      exerciseIds: createForm.exerciseIds.map(Number)
    })
    if (res?.code === 200) {
      ElMessage.success('批次「' + name + '」创建成功')
      const newId = res.data?.id
      resetCreate(false)
      sortBy.value = 'id'
      page.value = 1
      await loadBatches(newId)
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    creating.value = false
  }
}

/* ---------------- 状态流转 / 删除 ---------------- */
async function changeStatus(row, status, okMsg) {
  if (!row || busyId.value) return
  busyId.value = row.id
  try {
    const res = await bizPut('batch/' + row.id, { status })
    if (res?.code === 200) {
      ElMessage.success(okMsg || res.msg || '状态已更新')
      await loadBatches()
      if (statsOpen.value && statsBatch.value?.id === row.id) await openStats(row.id)
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    busyId.value = null
  }
}

async function startBatch(row) {
  await changeStatus(row, 1, '批次已开始，学生端可作答')
}

async function endBatch(row) {
  try {
    await ElMessageBox.confirm(
      '结束批次「' + (row.name || '未命名批次') + '」？结束后不能再改题，学生端也将不能继续作答。',
      '结束批次',
      { type: 'warning', confirmButtonText: '确定结束', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  await changeStatus(row, 2, '批次已结束')
}

async function voidBatch(row) {
  try {
    await ElMessageBox.confirm(
      '作废批次「' + (row.name || '未命名批次') + '」？作废后不可改题、学生端不可作答，记录会保留；作废后可删除该批次。',
      '作废批次',
      { type: 'warning', confirmButtonText: '确定作废', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  await changeStatus(row, 3, '批次已作废')
}

async function deleteBatch(row) {
  if (!canDelete(row)) {
    ElMessage.warning('仅未开始或已作废的批次可删除，已开始的批次请先作废')
    return
  }
  try {
    await ElMessageBox.confirm(
      '确定删除批次「' + (row.name || '未命名批次') + '」？将同时删除该批次的题目安排，且不可恢复。',
      '删除批次',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  if (busyId.value) return
  busyId.value = row.id
  try {
    const res = await bizDel('batch/' + row.id)
    if (res?.code === 200) {
      ElMessage.success('批次已删除')
      if (currentBatchId.value === row.id) currentBatchId.value = null
      if (statsOpen.value && statsBatch.value?.id === row.id) statsOpen.value = false
      await loadBatches()
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    busyId.value = null
  }
}

/* ---------------- 详情 ---------------- */
async function viewBatch(row) {
  const seq = ++detailSeq
  detailBatch.value = row
  detailData.value = null
  detailError.value = ''
  detailOpen.value = true
  detailLoading.value = true
  try {
    const res = await bizGet('batch/' + row.id)
    if (seq !== detailSeq) return
    if (res?.code === 200) {
      detailData.value = res.data || null
    } else {
      detailError.value = res?.msg || '加载失败'
    }
  } catch (e) {
    if (seq === detailSeq) detailError.value = e?.message || '加载失败'
  } finally {
    if (seq === detailSeq) detailLoading.value = false
  }
}

function editFromDetail() {
  const b = detailData.value?.batch
  detailOpen.value = false
  if (b) openPick(b)
}

/* ---------------- 改题 ---------------- */
async function openPick(row) {
  if (!row) return
  if (!canEdit(row)) {
    ElMessage.warning('已结束或已作废的批次不能改题')
    return
  }
  const seq = ++pickSeq
  pickRow.value = row
  pickIds.value = []
  pickBank.value = []
  pickError.value = ''
  pickLoading.value = true
  pickOpen.value = true
  try {
    const [dRes, bRes] = await Promise.all([
      bizGet('batch/' + row.id),
      bizGet('exercise/bank', { classroomId: row.classroomId || createForm.classroomId })
    ])
    if (seq !== pickSeq) return
    pickIds.value = (dRes?.data?.questions || []).map(q => Number(q.exerciseId))
    pickBank.value = Array.isArray(bRes?.data) ? bRes.data : []
  } catch (e) {
    if (seq === pickSeq) pickError.value = e?.message || '题目加载失败'
  } finally {
    if (seq === pickSeq) pickLoading.value = false
  }
}

function pickAll() {
  pickIds.value = pickBank.value.map(q => q.id)
}
function clearPick() {
  pickIds.value = []
}

async function savePick() {
  if (pickSaving.value || !pickRow.value) return
  if (!pickIds.value.length) {
    ElMessage.warning('请至少选择一道题目')
    return
  }
  pickSaving.value = true
  try {
    const res = await bizPost('batch/' + pickRow.value.id + '/items', {
      exerciseIds: pickIds.value.map(Number)
    })
    if (res?.code === 200) {
      ElMessage.success('题目已更新')
      pickOpen.value = false
      await loadBatches()
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    pickSaving.value = false
  }
}

/* ---------------- 导出 / 统计 ---------------- */
async function exportCurrent() {
  const id = currentBatchId.value
  if (!id) {
    ElMessage.warning('请先选择当前批次')
    return
  }
  if (exporting.value) return
  exporting.value = true
  try {
    const row = currentBatch.value
    const filename = '答题批次_' + id + '_' + safeFileName(row?.name) + '.csv'
    await bizDownload('batch/' + id + '/export', {}, filename)
    ElMessage.success('当前批次题目与答案 CSV 已开始下载')
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    exporting.value = false
  }
}

async function openStats(id) {
  if (!id) {
    ElMessage.warning('请先选择当前批次')
    return
  }
  const batchIdNum = Number(id)
  currentBatchId.value = batchIdNum
  statsBatchId = batchIdNum
  statsBatch.value = rows.value.find(b => Number(b.id) === batchIdNum) || { id: batchIdNum, name: '' }
  statsOpen.value = true
  statsLoading.value = true
  statsError.value = ''
  statsData.value = null
  const seq = ++statsSeq
  try {
    const res = await bizGet('batch/' + batchIdNum + '/stats')
    if (seq !== statsSeq) return
    if (res?.code === 200) {
      statsData.value = res.data || {}
    } else {
      statsError.value = res?.msg || '获取统计失败'
    }
  } catch (e) {
    if (seq === statsSeq) statsError.value = e?.message || '获取统计失败'
  } finally {
    if (seq === statsSeq) statsLoading.value = false
  }
}

async function retryStats() {
  if (statsBatchId) await openStats(statsBatchId)
}

/* ---------------- 生命周期 ---------------- */
onMounted(async () => {
  createForm.startTime = fmtDateTime(new Date())
  await loadClassrooms()
  await Promise.all([loadBank(), loadBatches()])
})
</script>

<style scoped>
.batch-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }
.muted { color: #909399; }

.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-side { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.hero-side-label { font-size: 13px; color: #606266; }

.create-form { display: flex; flex-wrap: wrap; align-items: flex-start; }
.create-form :deep(.el-form-item) { margin-right: 14px; margin-bottom: 14px; }
.create-form :deep(.el-form-item:last-child) { margin-right: 0; }

.pick-block { margin-top: 0; padding: 12px 14px; border: 1px dashed #d9e2ef; border-radius: 10px; background: #fafcff; }
.pick-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 6px; }
.pick-label { font-size: 13px; font-weight: 600; color: #303133; }
.pick-sub { font-size: 12px; color: #606266; padding: 1px 8px; border-radius: 9px; background: #eef5ff; }
.pick-count { font-size: 12px; color: #909399; }
.pick-count b { color: #409eff; font-size: 13px; }
.pick-tools { margin-left: auto; display: flex; align-items: center; gap: 2px; flex-wrap: wrap; }
.pick-tools :deep(.el-button + .el-button) { margin-left: 6px; }

.q-picker { display: flex; flex-direction: column; gap: 0; width: 100%; }
.q-item { display: flex; align-items: center; width: 100%; height: auto; margin-right: 0; padding: 7px 8px; border-radius: 6px; box-sizing: border-box; }
.q-item:hover { background: #f0f7ff; }
.q-item :deep(.el-checkbox__input) { flex: none; }
.q-item :deep(.el-checkbox__label) {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  gap: 8px;
  white-space: normal;
  line-height: 1.55;
}
.q-no { flex: none; font-family: Consolas, monospace; font-size: 12px; font-weight: 700; color: #409eff; }
.q-title { flex: 1; min-width: 0; font-size: 13px; color: #303133; word-break: break-word; }
.q-ans { flex: none; }
.q-diff { flex: none; font-size: 12px; color: #909399; }

.empty-tip { padding: 16px 8px; text-align: center; color: #909399; font-size: 13px; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 10px; line-height: 1.7; }

.list-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 8px; }
.list-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.count-text { font-size: 13px; font-weight: 400; color: #909399; margin-left: 8px; }
.list-tools { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.tool-label { font-size: 13px; color: #606266; }

.scope-line { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; font-size: 13px; color: #606266; margin-bottom: 10px; }
.scope-line b { color: #1677ff; }
.scope-line .dot { color: #c0c4cc; }
.status-chips { display: inline-flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-left: auto; }
.chip { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; line-height: 20px; white-space: nowrap; }
.chip-wait { color: #909399; background: #f4f4f5; }
.chip-run { color: #529b2e; background: #f0f9eb; }
.chip-done { color: #b88230; background: #fdf6ec; }
.chip-void { color: #c45656; background: #fef0f0; }

.current-bar {
  display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap;
  padding: 10px 12px; margin-bottom: 12px; border-radius: 8px;
  background: #f7f9fc; border: 1px solid #edf1f7;
}
.current-left { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; min-width: 0; }
.current-label { font-size: 13px; color: #606266; }
.current-meta { font-size: 12px; color: #909399; }
.current-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }

.batch-name { font-weight: 600; color: #303133; }
.cur-tag { margin-left: 8px; }
:deep(.el-table__row.is-current-row) { --el-table-tr-bg-color: #eef6ff; }
:deep(.el-table__row.is-current-row td.el-table__cell) { background-color: #eef6ff !important; }

.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }
.foot-note { margin-top: 8px; font-size: 12px; color: #909399; line-height: 1.6; }

.dialog-body { min-height: 80px; }
.dialog-sec-title { margin: 16px 0 8px; font-size: 14px; font-weight: 600; color: #1f2d3d; }
.dialog-sec-title .muted { font-weight: 400; font-size: 12px; margin-left: 4px; }
.q-title-text { font-size: 13px; color: #303133; line-height: 1.55; }
.q-analysis { margin-top: 4px; font-size: 12px; color: #909399; line-height: 1.6; }
.opt-line { font-size: 13px; line-height: 1.65; color: #303133; }

.pick-dialog-body { min-height: 120px; }
.pick-scroll { max-height: 330px; overflow-y: auto; padding-right: 4px; }
.pick-dialog-body .pick-head { margin-bottom: 8px; }

.stats-body { min-height: 150px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.stat-card { padding: 14px 10px; text-align: center; border-radius: 10px; background: #f7f9fc; border: 1px solid #edf1f7; }
.stat-label { font-size: 12px; color: #909399; }
.stat-value { font-size: 26px; font-weight: 700; color: #1f2d3d; margin: 4px 0 2px; line-height: 1.25; }
.stat-value .unit { font-size: 12px; font-weight: 400; color: #909399; margin-left: 3px; }
.stat-sub { font-size: 12px; color: #909399; line-height: 1.5; }
.stat-progress { margin-top: 16px; }
.bar-head { display: flex; justify-content: space-between; align-items: center; font-size: 13px; color: #606266; margin-bottom: 6px; }
.bar-head b { color: #1f2d3d; }
.empty-note { margin-top: 10px; font-size: 12px; color: #e6a23c; }
.stats-note { margin-top: 12px; font-size: 12px; color: #909399; line-height: 1.7; }

@media (max-width: 1100px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .status-chips { margin-left: 0; }
}
@media (max-width: 640px) {
  .stat-grid { grid-template-columns: minmax(0, 1fr); }
  .hero-sub { display: block; margin-left: 0; margin-top: 4px; }
  .hero-side { width: 100%; }
}
</style>
