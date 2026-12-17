<template>
  <div class="app-container biz-page review-page">
    <!-- 顶部：标题 + 全局动作 + 筛选 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">答卷批改</span>
            <span class="hero-sub">模块 11 · 答卷监控、人工批改与雷同提示</span>
          </div>
          <div class="hero-actions">
            <el-button icon="Warning" :loading="similarLoading" @click="openSimilar">雷同提示</el-button>
            <el-button icon="Refresh" :loading="loading || metaLoading" @click="refreshAll">刷新数据</el-button>
          </div>
        </div>
      </template>

      <el-alert
        v-if="!classroomLoading && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        class="mb10"
        title="暂无可选课堂：课堂列表为空或加载失败，请先到「建课与课堂」创建课堂后点击刷新数据。"
      />

      <el-form :inline="true" class="filter-form" @submit.prevent>
        <el-form-item label="课堂">
          <el-select
            v-model="classroomId"
            placeholder="请选择课堂"
            style="width: 205px"
            :loading="classroomLoading"
            :disabled="!classrooms.length"
            @change="onClassroomChange"
          >
            <el-option
              v-for="c in classrooms"
              :key="c.id"
              :label="c.name + '（ID ' + c.id + '）'"
              :value="c.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="答题批次">
          <el-select v-model="batchId" style="width: 240px" :disabled="!batches.length" @change="onBatchChange">
            <el-option :value="0" label="全部批次（含未分批次答卷）" />
            <el-option
              v-for="b in batches"
              :key="b.id"
              :label="'#' + b.id + ' ' + (b.name || '未命名批次') + ' · ' + statusLabel(b.status)"
              :value="b.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="答题结果">
          <el-radio-group v-model="query.status">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button value="right">答对</el-radio-button>
            <el-radio-button value="wrong">答错</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input
            v-model="query.keyword"
            placeholder="学生姓名 / 账号 / 学号 / 题目"
            clearable
            style="width: 220px"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 138px">
            <el-option label="最新提交" value="latest" />
            <el-option label="按学生" value="student" />
            <el-option label="按题目" value="question" />
            <el-option label="按批改分" value="score" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="loading" @click="onSearch">查询</el-button>
          <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="tip-line">
        当前范围：<b>{{ scopeText }}</b>。答卷按所选课堂的题库归集（并可按答题批次进一步筛选）；答题结果、关键词、排序、分页为前端即时筛选。统计口径为当前范围全部答卷，不受列表筛选影响。
      </div>
    </el-card>

    <!-- 统计卡片 -->
    <div
      v-loading="statsLoading"
      element-loading-background="rgba(255, 255, 255, 0.6)"
      class="stat-grid mt12"
    >
      <div class="stat-card tile-blue">
        <div class="stat-label">答卷总数</div>
        <div class="stat-value">{{ statsView.total }}<span class="unit">份</span></div>
        <div class="stat-sub">当前范围全部答卷</div>
      </div>
      <div class="stat-card tile-cyan">
        <div class="stat-label">参与学生</div>
        <div class="stat-value">{{ statsView.students }}<span class="unit">人</span></div>
        <div class="stat-sub">按学生去重</div>
      </div>
      <div class="stat-card tile-green">
        <div class="stat-label">已批改</div>
        <div class="stat-value">{{ statsView.graded }}<span class="unit">份</span></div>
        <div class="stat-sub">待批改 {{ statsView.pending }} 份</div>
      </div>
      <div class="stat-card tile-orange">
        <div class="stat-label">正确率</div>
        <div class="stat-value">{{ statsView.correctRate }}<span class="unit">%</span></div>
        <div class="stat-sub">答对 {{ statsView.correct }} 条作答</div>
      </div>
      <div class="stat-card tile-red">
        <div class="stat-label">雷同标记</div>
        <div class="stat-value">{{ statsView.similar }}<span class="unit">份</span></div>
        <div class="stat-sub">已人工标记为雷同的答卷</div>
      </div>
    </div>
    <el-alert
      v-if="statsError"
      type="warning"
      :closable="false"
      show-icon
      class="mt8"
      :title="'统计接口异常，已按当前答卷本地汇总：' + statsError"
    />

    <!-- 答卷列表 -->
    <el-card shadow="never" class="mt12">
      <div class="list-head">
        <div class="list-title">
          答卷列表
          <span class="count-text">
            共 {{ filteredRows.length }} 份<template v-if="filteredRows.length !== rows.length">（范围共 {{ rows.length }} 份）</template>
          </span>
        </div>
        <div class="list-tools">
          <span class="scope-chip">{{ batchId ? '批次 #' + batchId + ' ' + (currentBatch?.name || '') : '全部批次' }}</span>
          <span class="scope-chip subtle">{{ currentClassroomName }}</span>
          <el-button icon="Refresh" :loading="loading" @click="onSearch">刷新列表</el-button>
        </div>
      </div>

      <el-alert v-if="metaError" type="warning" :closable="false" show-icon class="mb10" :title="metaError" />
      <el-alert
        v-if="loadError"
        type="warning"
        :closable="false"
        show-icon
        class="mb10"
        :title="'答卷列表加载失败：' + loadError"
      />

      <el-table
        v-loading="loading"
        :data="pagedRows"
        border
        stripe
        empty-text="当前范围暂无答卷，可切换批次或清空筛选后重试"
      >
        <el-table-column label="答卷" prop="id" width="62" align="center" />
        <el-table-column label="学生" min-width="132">
          <template #default="scope">
            <div class="stu-name">{{ scope.row._studentName || ('学生 #' + scope.row.studentId) }}</div>
            <div class="stu-sub">{{ scope.row._studentNo || scope.row._studentAccount || ('ID ' + scope.row.studentId) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="题目" min-width="235">
          <template #default="scope">
            <div class="q-cell">
              <span class="q-id">Q{{ scope.row.exerciseId }}</span>
              <span class="q-text" :title="scope.row.title">{{ scope.row.title || '—' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="作答" width="72" align="center">
          <template #default="scope">
            <span class="opt-pill" :class="{ empty: !scope.row.chooseOption }">{{ scope.row.chooseOption || '未作答' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="正确答案" width="80" align="center">
          <template #default="scope"><b class="right-opt">{{ scope.row.rightAnswer || '—' }}</b></template>
        </el-table-column>
        <el-table-column label="判定" width="74" align="center">
          <template #default="scope">
            <el-tag :type="scope.row.correct ? 'success' : 'danger'" size="small">
              {{ scope.row.correct ? '答对' : '答错' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="批改分" width="82" align="center">
          <template #default="scope">
            <span v-if="scope.row.teacherScore !== null && scope.row.teacherScore !== undefined" class="score-val">
              {{ scope.row.teacherScore }}<span class="score-unit"> 分</span>
            </span>
            <span v-else class="muted">未批</span>
          </template>
        </el-table-column>
        <el-table-column label="雷同" width="72" align="center">
          <template #default="scope">
            <el-tag v-if="scope.row.similarFlag === 1" type="warning" size="small">雷同</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="评语" min-width="120">
          <template #default="scope">
            <el-tooltip :content="scope.row.comment || '—'" :disabled="!scope.row.comment" placement="top">
              <span class="ellipsis">{{ scope.row.comment || '—' }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="118" align="center" fixed="right">
          <template #default="scope">
            <el-button link type="primary" @click="openDetail(scope.row)">详情</el-button>
            <el-button link type="primary" @click="openEdit(scope.row)">批改</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager-line">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[5, 10, 20, 50]"
          :total="filteredRows.length"
          layout="total, sizes, prev, pager, next"
          @size-change="page = 1"
        />
      </div>
      <div class="foot-note">
        统计 / 排序 / 分页为前端计算：最新提交按答卷 ID 倒序；按批改分时未批改排在最后。已批改 = 已填写改判分的答卷；雷同标记 = 人工标记为雷同（similarFlag=1）的答卷。
      </div>
    </el-card>

    <!-- 答卷详情 -->
    <el-dialog v-model="detailOpen" title="答卷详情" width="720px" append-to-body>
      <div v-loading="detailLoading" class="dialog-body">
        <el-alert
          v-if="detailError"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          :title="'答卷详情加载失败：' + detailError"
        />
        <template v-if="detailData">
          <div class="detail-head">
            <div>
              <span class="detail-name">{{ detailStudent.name }}</span>
              <span v-if="detailStudent.studentNo || detailStudent.account" class="detail-sub">
                {{ detailStudent.studentNo || detailStudent.account }}
              </span>
            </div>
            <el-tag :type="detailCorrect ? 'success' : 'danger'" effect="dark">
              {{ detailCorrect ? '答对' : '答错' }}
            </el-tag>
          </div>
          <div class="detail-question">{{ detailData.title || '—' }}</div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="学生作答">
              <span class="opt-pill" :class="{ empty: !detailAnswer?.chooseOption }">{{ detailAnswer?.chooseOption || '未作答' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="正确答案">
              <b class="right-opt">{{ detailData.rightAnswer || '—' }}</b>
            </el-descriptions-item>
            <el-descriptions-item label="自动判定">
              <el-tag :type="detailCorrect ? 'success' : 'danger'" size="small">{{ detailCorrect ? '答对' : '答错' }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="批改分">
              <template v-if="detailAnswer && detailAnswer.teacherScore !== null && detailAnswer.teacherScore !== undefined">
                <b>{{ detailAnswer.teacherScore }}</b> 分
              </template>
              <span v-else class="muted">未批改</span>
            </el-descriptions-item>
            <el-descriptions-item label="雷同标记">
              <el-tag v-if="detailAnswer && detailAnswer.similarFlag === 1" type="warning" size="small">已标记雷同</el-tag>
              <span v-else class="muted">正常</span>
            </el-descriptions-item>
            <el-descriptions-item label="评语">{{ detailAnswer?.comment || '—' }}</el-descriptions-item>
          </el-descriptions>
          <div class="analysis-box">
            <div class="analysis-title">题目解析</div>
            <div class="analysis-text">{{ detailData.analysis || '暂无解析' }}</div>
          </div>
        </template>
        <el-empty v-else-if="!detailLoading && !detailError" description="暂无答卷详情" :image-size="64" />
      </div>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
        <el-button type="primary" :disabled="detailLoading || !detailCtx" @click="editFromDetail">批改此题</el-button>
      </template>
    </el-dialog>

    <!-- 批改 -->
    <el-dialog
      v-model="editOpen"
      :title="'批改答卷' + (editRow ? ' · 答卷 #' + editRow.id : '')"
      width="640px"
      append-to-body
      :close-on-click-modal="false"
    >
      <div v-if="editRow" class="dialog-body">
        <div class="edit-brief">
          <div class="brief-row">
            <span class="brief-label">学生</span>
            <span class="brief-text">
              {{ editStudentName }}<span v-if="editStudentSub" class="muted">（{{ editStudentSub }}）</span>
            </span>
          </div>
          <div class="brief-row">
            <span class="brief-label">题目</span>
            <span class="brief-text">{{ editRow.title || '—' }}</span>
          </div>
          <div class="brief-row">
            <span class="brief-label">作答</span>
            <span class="brief-text">
              <span class="opt-pill" :class="{ empty: !editRow.chooseOption }">{{ editRow.chooseOption || '未作答' }}</span>
              <el-tag :type="editRow.correct ? 'success' : 'danger'" size="small" class="ml8">{{ editRow.correct ? '答对' : '答错' }}</el-tag>
              <span class="muted ml8">正确答案 {{ editRow.rightAnswer || '—' }}</span>
            </span>
          </div>
        </div>
        <el-form :model="editForm" label-width="88px" class="edit-form" @submit.prevent>
          <el-form-item label="改判分">
            <div class="field-line">
              <el-input-number
                v-model="editForm.teacherScore"
                :min="0"
                :max="100"
                :step="1"
                :precision="0"
                :value-on-clear="null"
                controls-position="right"
                placeholder="不修改"
                style="width: 160px"
              />
              <span class="field-hint">
                整数 0–100；留空表示不修改改判分<template v-if="editRow.teacherScore !== null && editRow.teacherScore !== undefined">（已有改判分会保留原值，清空暂不生效）</template>。
              </span>
            </div>
          </el-form-item>
          <el-form-item label="评语">
            <el-input
              v-model="editForm.comment"
              type="textarea"
              :rows="3"
              maxlength="300"
              show-word-limit
              placeholder="填写给学生的评语（留空将清空原有评语）"
            />
          </el-form-item>
          <el-form-item label="雷同标记">
            <div class="field-line">
              <el-switch
                v-model="editForm.similarFlag"
                :active-value="1"
                :inactive-value="0"
                active-text="标记为雷同"
                inactive-text="正常"
              />
              <span class="field-hint">用于人工复核；统计卡片中的“雷同标记”数量取自该字段。</span>
            </div>
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="editOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!editRow" @click="saveEdit">保存批改</el-button>
      </template>
    </el-dialog>

    <!-- 雷同提示 -->
    <el-dialog v-model="similarOpen" :title="'雷同提示' + similarTitleSuffix" width="800px" append-to-body>
      <div class="similar-intro">
        <el-icon class="similar-icon"><Warning /></el-icon>
        <span>
          同一道题选择相同选项的答卷数量大于 1 时会被列出（后端简化口径），仅供人工复核。可在本窗口一键标记为雷同，也可在「批改」中逐份调整或取消雷同标记。
        </span>
      </div>
      <div v-loading="similarLoading" class="dialog-body similar-body">
        <el-alert
          v-if="similarError"
          type="warning"
          :closable="false"
          show-icon
          class="mb10"
          :title="'雷同检测失败：' + similarError"
        />
        <template v-else>
          <div class="similar-summary">
            共 <b>{{ similarGroups.length }}</b> 组相同答案集中，涉及 <b>{{ similarStudentCount }}</b> 份答卷
            <span class="muted">（当前范围：{{ scopeText }}）</span>
          </div>
          <el-table v-if="similarGroups.length" :data="similarGroups" border size="small" max-height="360">
            <el-table-column label="题目" min-width="250">
              <template #default="scope">
                <span class="q-id">Q{{ scope.row.exerciseId }}</span>
                <span class="similar-title" :title="scope.row.title">{{ scope.row.title }}</span>
              </template>
            </el-table-column>
            <el-table-column label="相同选项" width="88" align="center">
              <template #default="scope">
                <span class="opt-pill">{{ scope.row.option || '未作答' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="相同份数" width="86" align="center">
              <template #default="scope"><b>{{ scope.row.count }}</b> 份</template>
            </el-table-column>
            <el-table-column label="涉及学生" min-width="150">
              <template #default="scope">
                <span class="ellipsis" :title="scope.row.students.join('、')">{{ scope.row.students.join('、') || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="112" align="center">
              <template #default="scope">
                <el-button
                  link
                  type="warning"
                  :loading="markingKey === scope.row.key"
                  :disabled="!scope.row.unmarkedIds.length"
                  @click="markGroup(scope.row)"
                >{{ scope.row.unmarkedIds.length ? '标记雷同' : '已标记' }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty
            v-else-if="!similarLoading"
            description="暂无雷同提示：当前范围没有相同题目 + 相同选项重复的答卷"
            :image-size="72"
          />
        </template>
      </div>
      <template #footer>
        <el-button @click="similarOpen = false">关闭</el-button>
        <el-button type="primary" plain :loading="similarLoading" @click="loadSimilar">重新检测</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizGet,
  bizPut,
  getClassroomId,
  setCurrentClassroom
} from '@/utils/biz'

/* ---------------- 基础状态 ---------------- */
const classrooms = ref([])
const classroomLoading = ref(false)
const classroomId = ref(getClassroomId())
const metaLoading = ref(false)
const metaError = ref('')
const batches = ref([])
const batchId = ref(0)
const bank = ref([])
const roster = ref([])
const rows = ref([])
const loading = ref(false)
const loadError = ref('')
const query = reactive({ status: '', keyword: '', sortBy: 'latest' })
const page = ref(1)
const pageSize = ref(10)

const emptyStats = () => ({ total: 0, graded: 0, similar: 0, correctRate: 0, students: 0, correct: 0 })
const stats = ref(emptyStats())
const statsLoading = ref(false)
const statsError = ref('')
const statsSource = ref('local')

/* 异步令牌 */
let metaSeq = 0
let answerSeq = 0
let statsSeq = 0

/* ---------------- 计算属性 ---------------- */
const currentClassroomName = computed(() => {
  const found = classrooms.value.find(c => Number(c.id) === Number(classroomId.value))
  return found?.name || localStorage.getItem('classroomName') || '软件工程'
})
const currentBatch = computed(() => batches.value.find(b => Number(b.id) === Number(batchId.value)) || null)
const rosterMap = computed(() => {
  const m = new Map()
  roster.value.forEach(r => {
    if (r && r.userId != null) m.set(Number(r.userId), r)
  })
  return m
})
const exerciseIdSet = computed(() => new Set(bank.value.map(q => Number(q.id))))
const scopeText = computed(() => {
  const base = currentClassroomName.value
  if (!Number(batchId.value)) return base + ' · 全部批次（含未分批次答卷）'
  return base + ' · 批次 #' + batchId.value + (currentBatch.value?.name ? ' ' + currentBatch.value.name : '')
})
const filteredRows = computed(() => {
  const kw = String(query.keyword || '').trim().toLowerCase()
  const list = rows.value.filter(r => {
    if (query.status === 'right' && !r.correct) return false
    if (query.status === 'wrong' && r.correct) return false
    if (kw) {
      const hay = [r.title, r._studentName, r._studentAccount, r._studentNo, r.comment, r.chooseOption]
        .filter(Boolean).join(' ').toLowerCase()
      if (!hay.includes(kw)) return false
    }
    return true
  })
  const arr = list.slice()
  const scoreVal = r => (r.teacherScore === null || r.teacherScore === undefined ? -1 : Number(r.teacherScore))
  switch (query.sortBy) {
    case 'student':
      arr.sort((a, b) =>
        String(a._studentNo || a._studentName || '').localeCompare(String(b._studentNo || b._studentName || ''), 'zh-CN') ||
        Number(a.exerciseId) - Number(b.exerciseId) || Number(a.id) - Number(b.id))
      break
    case 'question':
      arr.sort((a, b) =>
        Number(a.exerciseId) - Number(b.exerciseId) || Number(a.studentId) - Number(b.studentId) || Number(a.id) - Number(b.id))
      break
    case 'score':
      arr.sort((a, b) => scoreVal(b) - scoreVal(a) || Number(b.id) - Number(a.id))
      break
    default:
      arr.sort((a, b) => Number(b.id) - Number(a.id))
  }
  return arr
})
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredRows.value.slice(start, start + pageSize.value)
})
const statsView = computed(() => {
  const s = stats.value || {}
  const total = Number(s.total ?? 0)
  const graded = Number(s.graded ?? 0)
  return {
    total,
    graded,
    pending: Math.max(0, total - graded),
    similar: Number(s.similar ?? 0),
    correctRate: Number(s.correctRate ?? 0),
    students: Number(s.students ?? 0),
    correct: Number(s.correct ?? 0)
  }
})

watch(() => [query.status, query.keyword, query.sortBy], () => {
  if (page.value !== 1) page.value = 1
})
watch(pageSize, () => {
  page.value = 1
})

/* ---------------- 工具函数 ---------------- */
function statusLabel(s) {
  return { 0: '未开始', 1: '进行中', 2: '已结束', 3: '已作废' }[s] || '未知状态'
}
function rosterInfo(studentId) {
  const r = rosterMap.value.get(Number(studentId))
  if (r) {
    return {
      name: r.realName || r.username || ('学生 #' + studentId),
      account: r.username || '',
      studentNo: r.studentNo || ''
    }
  }
  return { name: '学生 #' + studentId, account: '', studentNo: '' }
}
function enrichRow(a) {
  const info = rosterInfo(a.studentId)
  return { ...a, _studentName: info.name, _studentAccount: info.account, _studentNo: info.studentNo }
}
function computeStats(list) {
  const total = list.length
  let graded = 0
  let similar = 0
  let correct = 0
  const students = new Set()
  list.forEach(a => {
    if (a.teacherScore !== null && a.teacherScore !== undefined) graded += 1
    if (a.similarFlag === 1) similar += 1
    if (a.correct) correct += 1
    students.add(a.studentId)
  })
  return {
    total,
    graded,
    similar,
    correctRate: total === 0 ? 0 : Math.round(correct * 1000 / total) / 10,
    students: students.size,
    correct
  }
}

/* ---------------- 加载：课堂 / 范围 ---------------- */
async function loadClassrooms() {
  classroomLoading.value = true
  try {
    const res = await bizGet('classroom/list')
    classrooms.value = Array.isArray(res?.data) ? res.data : []
  } catch (e) {
    if (!classrooms.value.length) classrooms.value = []
  } finally {
    classroomLoading.value = false
  }
}

async function loadMeta() {
  const seq = ++metaSeq
  const cid = Number(classroomId.value)
  metaLoading.value = true
  metaError.value = ''
  try {
    const results = await Promise.allSettled([
      bizGet('batch/list', { classroomId: cid, sortBy: 'id' }),
      bizGet('exercise/bank', { classroomId: cid }),
      bizGet('classroom/' + cid + '/roster')
    ])
    if (seq !== metaSeq) return false
    const [bRes, bankRes, rosterRes] = results
    const errs = []
    if (bRes.status === 'fulfilled' && bRes.value?.code === 200) {
      batches.value = Array.isArray(bRes.value.data) ? bRes.value.data : []
    } else {
      batches.value = []
      errs.push('批次列表加载失败')
    }
    if (bankRes.status === 'fulfilled' && bankRes.value?.code === 200) {
      bank.value = Array.isArray(bankRes.value.data) ? bankRes.value.data : []
    } else {
      bank.value = []
      errs.push('课堂题库加载失败，无法按课堂归集答卷')
    }
    if (rosterRes.status === 'fulfilled' && rosterRes.value?.code === 200) {
      const d = rosterRes.value.data
      roster.value = Array.isArray(d?.rows) ? d.rows : (Array.isArray(d) ? d : [])
    } else {
      roster.value = []
      errs.push('学生名单加载失败，学生信息可能只显示 ID')
    }
    if (Number(batchId.value) && !batches.value.some(b => Number(b.id) === Number(batchId.value))) {
      batchId.value = 0
    }
    metaError.value = errs.length ? errs.join('；') + '。可点击「刷新数据」重试。' : ''
    return true
  } catch (e) {
    if (seq === metaSeq) metaError.value = e?.message || '课堂范围数据加载失败，请点击「刷新数据」重试。'
    return false
  } finally {
    if (seq === metaSeq) metaLoading.value = false
  }
}

async function loadAnswers() {
  if (!classroomId.value) return
  const seq = ++answerSeq
  loading.value = true
  loadError.value = ''
  try {
    const cid = Number(classroomId.value)
    const bid = Number(batchId.value || 0)
    const params = { classroomId: cid }
    if (bid) params.batchId = bid
    const res = await bizGet('review/list', params)
    if (seq !== answerSeq) return
    let list = Array.isArray(res?.data) ? res.data : []
    if (!bid) {
      // ReviewController 的 list 不接收 classroomId：这里按本课堂题库的 exerciseId 归集本课堂答卷
      const set = exerciseIdSet.value
      list = list.filter(a => set.has(Number(a.exerciseId)))
    }
    rows.value = list.map(enrichRow)
    const maxPage = Math.max(1, Math.ceil(filteredRows.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  } catch (e) {
    if (seq === answerSeq) {
      rows.value = []
      loadError.value = e?.message || '答卷加载失败，请稍后重试'
    }
  } finally {
    if (seq === answerSeq) loading.value = false
  }
  if (seq === answerSeq) await loadStats()
}

async function loadStats() {
  const seq = ++statsSeq
  const bid = Number(batchId.value || 0)
  const local = computeStats(rows.value)
  statsLoading.value = true
  statsError.value = ''
  try {
    if (bid) {
      // ReviewController 的 stats 支持 batchId；classroomId 仅作为上下文一并传入
      const res = await bizGet('review/stats', { batchId: bid, classroomId: Number(classroomId.value) })
      if (seq !== statsSeq) return
      if (res?.code === 200 && res.data) {
        stats.value = {
          total: Number(res.data.total ?? 0),
          graded: Number(res.data.graded ?? 0),
          similar: Number(res.data.similar ?? 0),
          correctRate: Number(res.data.correctRate ?? 0),
          students: local.students,
          correct: local.correct
        }
        statsSource.value = 'api'
      } else {
        stats.value = local
        statsSource.value = 'local'
        statsError.value = res?.msg || '统计接口返回异常'
      }
    } else {
      // 全部批次时后端 stats 无法按课堂过滤（传 classroomId 会被忽略），按相同口径本地汇总
      stats.value = local
      statsSource.value = 'local'
    }
  } catch (e) {
    if (seq === statsSeq) {
      stats.value = local
      statsSource.value = 'local'
      statsError.value = e?.message || '统计接口异常'
    }
  } finally {
    if (seq === statsSeq) statsLoading.value = false
  }
}

async function applyScope() {
  rows.value = []
  stats.value = emptyStats()
  statsError.value = ''
  loadError.value = ''
  const applied = await loadMeta()
  if (!applied) return
  if (Number(classroomId.value) === 0) return
  await loadAnswers()
}

async function onClassroomChange(cid) {
  const cls = classrooms.value.find(c => Number(c.id) === Number(cid))
  if (cls) setCurrentClassroom(cls)
  batchId.value = 0
  batches.value = []
  bank.value = []
  roster.value = []
  query.status = ''
  query.keyword = ''
  query.sortBy = 'latest'
  page.value = 1
  await applyScope()
}

async function onBatchChange() {
  page.value = 1
  rows.value = []
  stats.value = emptyStats()
  statsError.value = ''
  await loadAnswers()
}

async function onSearch() {
  page.value = 1
  await loadAnswers()
}

async function resetQuery() {
  query.status = ''
  query.keyword = ''
  query.sortBy = 'latest'
  page.value = 1
  if (Number(batchId.value) !== 0) {
    batchId.value = 0
    rows.value = []
    stats.value = emptyStats()
  }
  await loadAnswers()
}

async function refreshAll() {
  await loadClassrooms()
  if (!classrooms.value.length) return
  if (!classrooms.value.some(c => Number(c.id) === Number(classroomId.value))) {
    classroomId.value = classrooms.value[0].id
    batchId.value = 0
  }
  const selected = classrooms.value.find(c => Number(c.id) === Number(classroomId.value))
  if (selected) setCurrentClassroom(selected)
  await applyScope()
}

/* ---------------- 详情 ---------------- */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailData = ref(null)
const detailCtx = ref(null)
let detailSeq = 0

const detailAnswer = computed(() => detailData.value?.answer || null)
const detailStudent = computed(() => rosterInfo(detailAnswer.value?.studentId ?? detailCtx.value?.studentId))
const detailCorrect = computed(() => {
  const ans = detailAnswer.value
  if (!ans) return false
  const right = String(detailData.value?.rightAnswer || '').toUpperCase()
  const chosen = String(ans.chooseOption || '').toUpperCase()
  return !!right && chosen === right
})

async function openDetail(row) {
  const seq = ++detailSeq
  detailCtx.value = row
  detailData.value = null
  detailError.value = ''
  detailOpen.value = true
  detailLoading.value = true
  try {
    const res = await bizGet('review/' + row.id)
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
  const base = detailCtx.value
  const ans = detailData.value?.answer
  detailOpen.value = false
  if (!base) return
  openEdit({
    ...base,
    ...(ans || {}),
    title: detailData.value?.title || base.title,
    rightAnswer: detailData.value?.rightAnswer || base.rightAnswer
  })
}

/* ---------------- 批改 ---------------- */
const editOpen = ref(false)
const saving = ref(false)
const editRow = ref(null)
const editForm = reactive({ teacherScore: null, comment: '', similarFlag: 0 })
const editStudentName = computed(() => editRow.value?._studentName || ('学生 #' + (editRow.value?.studentId ?? '')))
const editStudentSub = computed(() => editRow.value?._studentNo || editRow.value?._studentAccount || '')

function openEdit(row) {
  if (!row) return
  editRow.value = row
  editForm.teacherScore = row.teacherScore === null || row.teacherScore === undefined ? null : Number(row.teacherScore)
  editForm.comment = row.comment || ''
  editForm.similarFlag = row.similarFlag === 1 ? 1 : 0
  editOpen.value = true
}

async function saveEdit() {
  if (saving.value || !editRow.value) return
  const score = editForm.teacherScore
  const payload = {
    comment: String(editForm.comment || '').trim(),
    similarFlag: editForm.similarFlag === 1 ? 1 : 0
  }
  if (score !== null && score !== undefined && score !== '') {
    const n = Number(score)
    if (!Number.isInteger(n) || n < 0 || n > 100) {
      ElMessage.warning('改判分须为 0–100 的整数')
      return
    }
    payload.teacherScore = n
  }
  saving.value = true
  try {
    const res = await bizPut('review/' + editRow.value.id, payload)
    if (res?.code === 200) {
      ElMessage.success('批改已保存')
      editOpen.value = false
      await refreshAfterChange()
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    saving.value = false
  }
}

/* ---------------- 雷同提示 ---------------- */
const similarOpen = ref(false)
const similarLoading = ref(false)
const similarError = ref('')
const similarGroups = ref([])
const markingKey = ref('')
let similarSeq = 0

const similarTitleSuffix = computed(() => {
  return ' · ' + (Number(batchId.value)
    ? '批次 #' + batchId.value + (currentBatch.value?.name ? ' ' + currentBatch.value.name : '')
    : '全部批次（本课堂）')
})
const similarStudentCount = computed(() => {
  const ids = new Set()
  similarGroups.value.forEach(g => g.rows.forEach(r => ids.add(r.id)))
  return ids.size
})

function openSimilar() {
  if (loading.value || metaLoading.value) {
    ElMessage.info('数据加载中，请稍候再试')
    return
  }
  similarOpen.value = true
  loadSimilar()
}

async function loadSimilar() {
  if (similarLoading.value) return
  const seq = ++similarSeq
  similarLoading.value = true
  similarError.value = ''
  try {
    const bid = Number(batchId.value || 0)
    const params = { classroomId: Number(classroomId.value) }
    if (bid) params.batchId = bid
    const res = await bizGet('review/similar', params)
    if (seq !== similarSeq) return
    let raw = Array.isArray(res?.data) ? res.data : []
    if (!bid) {
      // similar 接口同样只支持 batchId；按本课堂题库的 exerciseId 过滤掉其他课堂的题目
      const set = exerciseIdSet.value
      raw = raw.filter(g => set.has(Number(String(g.key || '').split(':')[0])))
    }
    const scopeRows = rows.value
    const groups = raw.map(g => {
      const key = String(g.key || '')
      const sep = key.indexOf(':')
      const exId = Number(sep >= 0 ? key.slice(0, sep) : key)
      const option = sep >= 0 ? key.slice(sep + 1) : ''
      const matched = scopeRows.filter(r => Number(r.exerciseId) === exId && String(r.chooseOption ?? '') === option)
      const title = matched[0]?.title || ('题目 #' + exId)
      const students = Array.from(new Set(matched.map(r => r._studentName)))
      return {
        key,
        exerciseId: exId,
        option,
        count: Number(g.count) || matched.length || 0,
        title,
        students,
        rows: matched,
        unmarkedIds: matched.filter(r => r.similarFlag !== 1).map(r => r.id)
      }
    }).sort((a, b) =>
      (b.count - a.count) || (a.exerciseId - b.exerciseId) || String(a.option).localeCompare(String(b.option)))
    similarGroups.value = groups
  } catch (e) {
    if (seq === similarSeq) {
      similarError.value = e?.message || '雷同检测失败，请稍后重试'
      similarGroups.value = []
    }
  } finally {
    if (seq === similarSeq) similarLoading.value = false
  }
}

async function markGroup(group) {
  if (markingKey.value || !group || !group.unmarkedIds.length) return
  try {
    await ElMessageBox.confirm(
      '将「' + (group.title || '') + '」选择 ' + (group.option || '未作答') + ' 的 ' +
        group.unmarkedIds.length + ' 份答卷标记为雷同？可稍后在「批改」中取消雷同标记。',
      '标记雷同',
      { type: 'warning', confirmButtonText: '标记雷同', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  markingKey.value = group.key
  try {
    const results = await Promise.allSettled(
      group.unmarkedIds.map(id => bizPut('review/' + id, { similarFlag: 1 }))
    )
    const ok = results.filter(r => r.status === 'fulfilled' && r.value?.code === 200).length
    if (ok === group.unmarkedIds.length) {
      ElMessage.success('已将 ' + ok + ' 份答卷标记为雷同')
    } else if (ok > 0) {
      ElMessage.warning('已标记 ' + ok + ' 份，其余 ' + (group.unmarkedIds.length - ok) + ' 份保存失败')
    } else {
      ElMessage.error('标记失败，请稍后重试')
    }
    if (ok > 0) await refreshAfterChange()
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    markingKey.value = ''
  }
}

async function refreshAfterChange() {
  await loadAnswers()
  if (similarOpen.value) await loadSimilar()
}

/* ---------------- 生命周期 ---------------- */
async function initPage() {
  await loadClassrooms()
  if (!classrooms.value.length) return
  if (!classrooms.value.some(c => Number(c.id) === Number(classroomId.value))) {
    classroomId.value = classrooms.value[0].id
    batchId.value = 0
  }
  const selected = classrooms.value.find(c => Number(c.id) === Number(classroomId.value))
  if (selected) setCurrentClassroom(selected)
  await applyScope()
}

onMounted(initPage)
</script>

<style scoped>
.review-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.mt8 { margin-top: 8px; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }
.ml8 { margin-left: 8px; }
.muted { color: #909399; }

.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; gap: 8px; flex-wrap: wrap; }

.filter-form { display: flex; flex-wrap: wrap; align-items: flex-start; }
.filter-form :deep(.el-form-item) { margin-right: 16px; margin-bottom: 12px; }
.tip-line { color: #7b8798; font-size: 13px; line-height: 1.7; margin-top: 0; }
.tip-line b { color: #1677ff; font-weight: 600; }

.stat-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 12px; }
.stat-card {
  position: relative; padding: 14px 16px; border-radius: 10px; background: #fff;
  border: 1px solid #edf1f7; overflow: hidden; box-shadow: 0 1px 3px rgba(31, 45, 61, 0.03);
}
.stat-card::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: #409eff; }
.stat-card.tile-blue::before { background: #409eff; }
.stat-card.tile-cyan::before { background: #17a2b8; }
.stat-card.tile-green::before { background: #67c23a; }
.stat-card.tile-orange::before { background: #e6a23c; }
.stat-card.tile-red::before { background: #f56c6c; }
.stat-label { font-size: 12px; color: #909399; }
.stat-value { font-size: 26px; font-weight: 700; color: #1f2d3d; line-height: 1.35; margin-top: 2px; }
.stat-value .unit { font-size: 12px; font-weight: 400; color: #909399; margin-left: 3px; }
.stat-sub { font-size: 12px; color: #909399; margin-top: 1px; line-height: 1.5; }

.list-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 10px; }
.list-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.count-text { font-size: 13px; font-weight: 400; color: #909399; margin-left: 8px; }
.list-tools { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.scope-chip { display: inline-block; padding: 2px 10px; border-radius: 10px; font-size: 12px; color: #1677ff; background: #eef5ff; line-height: 20px; }
.scope-chip.subtle { color: #606266; background: #f4f4f5; }

.stu-name { font-size: 13px; font-weight: 600; color: #303133; line-height: 1.5; }
.stu-sub { font-size: 12px; color: #909399; line-height: 1.5; }
.q-cell { display: flex; align-items: center; gap: 6px; min-width: 0; }
.q-id { flex: none; font-family: Consolas, monospace; font-size: 12px; font-weight: 700; color: #409eff; }
.q-text { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; color: #303133; }
.opt-pill { display: inline-block; min-width: 26px; padding: 1px 8px; border-radius: 5px; font-weight: 600; font-size: 13px; color: #1f2d3d; background: #f0f4fa; border: 1px solid #e3ebf5; line-height: 20px; }
.opt-pill.empty { color: #909399; font-weight: 400; background: #f7f7f7; border-color: #eee; }
.right-opt { color: #529b2e; font-size: 13px; }
.score-val { font-weight: 700; color: #1f2d3d; font-size: 14px; }
.score-unit { font-weight: 400; font-size: 12px; color: #909399; }
.ellipsis { display: inline-block; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: bottom; }

.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }
.foot-note { margin-top: 8px; font-size: 12px; color: #909399; line-height: 1.65; }

.dialog-body { min-height: 80px; }
.detail-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 6px; }
.detail-name { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.detail-sub { margin-left: 8px; font-size: 12px; color: #909399; }
.detail-question { font-size: 15px; color: #303133; line-height: 1.65; margin: 4px 0 12px; font-weight: 600; }
.analysis-box { margin-top: 14px; padding: 10px 12px; border-radius: 8px; background: #f7f9fc; border: 1px solid #edf1f7; }
.analysis-title { font-size: 13px; font-weight: 600; color: #1f2d3d; margin-bottom: 4px; }
.analysis-text { font-size: 13px; color: #606266; line-height: 1.7; white-space: pre-wrap; word-break: break-word; }

.edit-brief { padding: 10px 12px; margin-bottom: 14px; border-radius: 8px; background: #f7f9fc; border: 1px solid #edf1f7; }
.brief-row { display: flex; align-items: flex-start; gap: 8px; margin: 5px 0; font-size: 13px; line-height: 1.65; }
.brief-label { flex: none; width: 44px; color: #909399; }
.brief-text { flex: 1; min-width: 0; color: #303133; word-break: break-word; }
.edit-form :deep(.el-form-item) { margin-bottom: 16px; }
.field-line { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.field-hint { font-size: 12px; color: #909399; line-height: 1.55; }

.similar-intro { display: flex; align-items: flex-start; gap: 8px; padding: 9px 12px; margin-bottom: 10px; border-radius: 8px; background: #fdf6ec; color: #8a5a12; font-size: 13px; line-height: 1.65; }
.similar-icon { flex: none; margin-top: 2px; color: #e6a23c; font-size: 15px; }
.similar-summary { font-size: 13px; color: #606266; margin-bottom: 10px; line-height: 1.6; }
.similar-summary b { color: #e6a23c; font-size: 15px; }
.similar-title { margin-left: 4px; font-size: 13px; color: #303133; }
.similar-body { min-height: 120px; }

@media (max-width: 1200px) {
  .stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 900px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .hero-sub { display: block; margin-left: 0; margin-top: 4px; }
}
@media (max-width: 560px) {
  .stat-grid { grid-template-columns: minmax(0, 1fr); }
}
</style>
