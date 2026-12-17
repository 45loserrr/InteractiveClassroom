<template>
  <div class="app-container biz-page">
    <!-- 顶部 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">在线练习管理</span>
            <span class="hero-sub">模块 22 · 新建练习 / 导入题目 / 查看统计</span>
          </div>
          <div class="hero-actions">
            <el-button icon="Refresh" :loading="reloading" @click="reloadAll">刷新</el-button>
            <el-button type="primary" icon="Plus" @click="openCreate">新建练习</el-button>
          </div>
        </div>
      </template>

      <div class="class-bar">
        <div class="class-pick">
          <span class="bar-label">当前课堂</span>
          <el-select
            v-model="currentId"
            placeholder="请选择课堂"
            filterable
            :loading="classLoading"
            style="width: 320px"
            @change="onClassroomChange"
          >
            <el-option v-for="c in classrooms" :key="c.id" :label="classroomLabel(c)" :value="c.id" />
          </el-select>
          <el-button icon="Refresh" circle :loading="reloading" title="刷新课堂与练习" @click="reloadAll" />
        </div>
        <div v-if="currentClassroom" class="class-meta">
          <span>课堂口令 <b class="code-text">{{ currentClassroom.code }}</b></span>
          <el-tag size="small" :type="currentClassroom.status === 0 ? 'info' : 'success'">
            {{ currentClassroom.status === 0 ? '已结课' : '进行中' }}
          </el-tag>
          <span>{{ currentClassroom.term || '未填学期' }}</span>
        </div>
        <div v-else class="class-meta muted">暂无课堂</div>
      </div>

      <el-alert
        v-if="!classLoading && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        class="mt8"
        title="还没有课堂，请先到「建课与课堂」创建课堂，再回来新建练习。"
      />
      <div class="tip-line">
        在线练习是不记分的随堂练习：学生通过微信小程序作答，即时看到对错与解析，错题自动进入错题本。
        教师在这里新建练习、导入本课堂题库的题目、调整名称与状态，并查看参与人数、作答次数、正确率与薄弱题目。
      </div>
    </el-card>

    <!-- 练习列表 -->
    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div>
            <span class="card-title">练习列表</span>
            <span class="card-sub">共 {{ rows.length }} 个练习 · 当前筛选 {{ filteredRows.length }} 个 · 按课堂管理</span>
          </div>
        </div>
      </template>

      <el-form :inline="true" :model="query" class="query-form" @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="模糊匹配练习名称" clearable style="width: 210px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 132px">
            <el-option label="未开始" value="0" />
            <el-option label="进行中" value="1" />
            <el-option label="已结束" value="2" />
            <el-option label="已归档" value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 160px" @change="onSortChange">
            <el-option label="按编号（新→旧）" value="id" />
            <el-option label="按名称（A→Z）" value="name" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button icon="Refresh" @click="resetQuery">重置筛选</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <div class="toolbar-left">
          <el-button type="primary" icon="Plus" @click="openCreate">新建练习</el-button>
          <span class="count-text">共 {{ filteredRows.length }} 个练习，已选课堂：{{ currentClassroom?.name || '—' }}</span>
        </div>
        <span class="hint-text">列表筛选与分页在前端完成（后端 /practice/list 仅支持 classroomId、sortBy）</span>
      </div>

      <el-table v-loading="loading" :data="pagedRows" border stripe class="practice-table">
        <el-table-column label="编号" prop="id" width="64" align="center" />
        <el-table-column label="练习名称" min-width="230" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="practice-name">{{ row.name || '未命名练习' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="课堂" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ classroomNameOf(row.classroomId) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="94" align="center">
          <template #default="{ row }">
            <el-tag :type="statusMeta(row.status).type" effect="light">{{ statusMeta(row.status).label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="开始时间" width="176">
          <template #default="{ row }"><span class="time-text">{{ fmtTime(row.startTime) || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="300" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openImport(row)">题目/导入</el-button>
            <el-button link type="primary" @click="openStats(row)">查看统计</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="removePractice(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">
            {{ classrooms.length ? '当前课堂还没有练习。点「新建练习」创建；也可以切换课堂查看其他课堂的练习。' : '请先创建课堂并选择课堂。' }}
          </div>
        </template>
      </el-table>

      <div class="pager-line">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[5, 10, 20, 50]"
          :total="filteredRows.length"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="page = 1"
        />
      </div>
      <div class="tip-line">
        提示：删除练习时，若已有学生作答，后端会自动改为「已归档」并保留作答记录；没有作答的练习会被彻底删除。当前版本创建/编辑不保存限时与截止时间。
      </div>
    </el-card>

    <!-- 新建练习 -->
    <el-dialog v-model="createOpen" title="新建练习" width="680px" append-to-body :close-on-click-modal="false">
      <el-form label-width="88px" @submit.prevent>
        <el-form-item label="所属课堂">
          <el-input :model-value="currentClassroom?.name || '—'" disabled />
        </el-form-item>
        <el-form-item label="练习名称" required>
          <el-input
            v-model="createForm.name"
            maxlength="100"
            show-word-limit
            placeholder="例如：数据结构 · 栈与队列随堂练习"
            @keyup.enter="saveCreate"
          />
        </el-form-item>
        <el-form-item label="选择题目">
          <el-select
            v-model="createForm.exerciseIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            :max-collapse-tags="3"
            :loading="exerciseOptionsLoading"
            placeholder="可先不选，创建后再通过「题目/导入」添加"
            style="width: 100%"
          >
            <el-option
              v-for="e in exerciseOptions"
              :key="e.id"
              :label="'#' + e.id + '  ' + cutText(e.title, 40) + '（' + typeText(e.type) + '）'"
              :value="e.id"
            />
          </el-select>
          <div class="field-tip block-tip">
            已选 <b>{{ createForm.exerciseIds.length }}</b> 题；不选也可以先创建空练习，题目可后续导入。
            <template v-if="!exerciseOptionsLoading && !exerciseOptions.length">
              当前课堂题库还没有题目，请先到
              <el-button link type="primary" @click="goExercise">「题库管理」</el-button>
              发布题目。
            </template>
          </div>
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="练习创建后默认「进行中」，学生通过微信小程序作答；当前版本暂不支持设置限时或截止时间，开始时间由后端自动记录。"
        />
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <span class="dialog-foot-tip">题目来自当前课堂题库；创建后可在「题目/导入」中继续追加。</span>
          <div>
            <el-button @click="createOpen = false">取消</el-button>
            <el-button type="primary" :loading="createSaving" @click="saveCreate">创建练习</el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 编辑练习 -->
    <el-dialog v-model="editOpen" :title="'编辑练习（编号 ' + (editForm.id || '') + '）'" width="560px" append-to-body :close-on-click-modal="false">
      <el-form label-width="88px" @submit.prevent>
        <el-form-item label="所属课堂">
          <el-input :model-value="editPracticeClassroom" disabled />
        </el-form-item>
        <el-form-item label="练习名称" required>
          <el-input v-model="editForm.name" maxlength="100" show-word-limit placeholder="练习名称" @keyup.enter="saveEdit" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="editForm.status" style="width: 180px">
            <el-option label="未开始" :value="0" />
            <el-option label="进行中" :value="1" />
            <el-option label="已结束" :value="2" />
            <el-option label="已归档" :value="3" />
          </el-select>
          <div class="field-tip block-tip">
            当前后端仅支持修改名称与状态；题目请在「题目/导入」中维护，限时/截止时间暂不保存。
          </div>
        </el-form-item>
        <el-form-item label="开始时间">
          <el-input :model-value="fmtTime(editStartTime) || '—'" disabled />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editOpen = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 题目 / 导入 -->
    <el-dialog
      v-model="importOpen"
      :title="'练习题目 · ' + (importPractice?.name || '')"
      width="920px"
      append-to-body
      :close-on-click-modal="false"
    >
      <div v-loading="importLoading" class="import-body">
        <div class="import-section">
          <div class="section-head">
            <span class="section-title">已加入的题目（{{ importQuestions.length }}）</span>
            <span class="section-sub">来自 /biz/practice/{id}：只返回题干与选项，不返回答案与解析</span>
          </div>
          <el-table v-if="importQuestions.length" :data="importQuestions" border size="small" max-height="210">
            <el-table-column type="index" label="#" width="46" align="center" />
            <el-table-column label="题干" min-width="270">
              <template #default="{ row }">{{ row.title }}</template>
            </el-table-column>
            <el-table-column label="选项" min-width="330">
              <template #default="{ row }"><span class="opt-summary">{{ optionSummary(row.options) }}</span></template>
            </el-table-column>
          </el-table>
          <div v-else class="empty-tip">这个练习还没有题目，从下方本课堂题库中勾选后导入。</div>
        </div>

        <div class="import-section">
          <div class="section-head">
            <span class="section-title">从本课堂题库导入</span>
            <span class="section-sub">可导入 {{ importAvailable.length }} 题 · 已加入的题目不会重复显示</span>
          </div>
          <el-table
            v-if="importAvailable.length"
            ref="importTableRef"
            :data="importAvailable"
            border
            size="small"
            row-key="id"
            max-height="250"
            @selection-change="onImportPick"
          >
            <el-table-column type="selection" width="44" align="center" />
            <el-table-column label="编号" prop="id" width="60" align="center" />
            <el-table-column label="题型" width="82" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="row.type === 'judge' ? 'warning' : 'primary'" effect="plain">{{ typeText(row.type) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="难度" width="72" align="center">
              <template #default="{ row }">{{ diffText(row.difficulty) }}</template>
            </el-table-column>
            <el-table-column label="题干" min-width="320" show-overflow-tooltip>
              <template #default="{ row }">{{ row.title }}</template>
            </el-table-column>
          </el-table>
          <div v-else class="empty-tip">
            {{ importBank.length ? '本课堂题库中的题目已全部加入这个练习，无需再导入。' : '当前课堂题库还没有题目，请先到「题库管理」发布题目，再回来导入。' }}
            <el-button v-if="!importBank.length" link type="primary" @click="goExercise">去题库管理</el-button>
          </div>
        </div>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <span class="dialog-foot-tip">已勾选 <b>{{ importPicked.length }}</b> 题；导入只追加到该练习，不会改动题库。</span>
          <div>
            <el-button icon="Refresh" :loading="importLoading" @click="reloadImport">刷新</el-button>
            <el-button @click="importOpen = false">关闭</el-button>
            <el-button
              type="primary"
              icon="Download"
              :loading="importSaving"
              :disabled="!importPicked.length || importLoading"
              @click="doImport"
            >
              导入所选（{{ importPicked.length }}）
            </el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 练习统计 -->
    <el-dialog
      v-model="statsOpen"
      :title="'练习统计 · ' + (statsRow?.name || '')"
      width="760px"
      append-to-body
    >
      <div v-loading="statsLoading" class="stats-body">
        <div class="stat-grid">
          <div class="stat-card">
            <div class="stat-label">参与人数</div>
            <div class="stat-value">{{ statsData.personCount }}<span class="stat-unit">人</span></div>
            <div class="stat-foot">有作答记录的学生</div>
          </div>
          <div class="stat-card">
            <div class="stat-label">作答人次</div>
            <div class="stat-value">{{ statsData.answerCount }}<span class="stat-unit">次</span></div>
            <div class="stat-foot">累计提交的答案数</div>
          </div>
          <div class="stat-card accent">
            <div class="stat-label">正确率</div>
            <div class="stat-value">{{ statsData.correctRate }}<span class="stat-unit">%</span></div>
            <div class="stat-foot">
              <el-progress :percentage="clampPct(statsData.correctRate)" :stroke-width="6" :show-text="false" :color="rateColor(statsData.correctRate)" />
            </div>
          </div>
        </div>

        <div class="weak-head">
          <span class="section-title">薄弱题目</span>
          <span class="section-sub">按正确率从低到高排列（仅统计已有作答的题目）</span>
        </div>
        <div v-if="weakList.length" class="weak-list">
          <div v-for="(w, i) in weakList" :key="i" class="weak-row">
            <div class="weak-title" :title="w.title || ''">
              <span class="weak-idx">{{ i + 1 }}</span><span class="weak-text">{{ w.title || '—' }}</span>
            </div>
            <div class="weak-bar">
              <el-progress :percentage="clampPct(w.rate)" :stroke-width="10" :show-text="false" :color="rateColor(w.rate)" />
              <span class="weak-rate">{{ w.rate }}%</span>
            </div>
          </div>
        </div>
        <el-empty v-else :image-size="58" description="还没有学生作答，暂时没有薄弱题目数据" />
      </div>
      <template #footer>
        <el-button icon="Refresh" :loading="statsLoading" @click="statsRow && fetchStats(statsRow.id)">刷新统计</el-button>
        <el-button @click="statsOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { bizDel, bizGet, bizPost, bizPut, getClassroomId, setCurrentClassroom } from '@/utils/biz'

const router = useRouter()

const LETTERS = ['A', 'B', 'C', 'D']
const TYPE_TEXT = { single: '单选题', judge: '判断题' }
const DIFF_TEXT = { easy: '简单', normal: '中等', hard: '困难' }
const STATUS_MAP = {
  0: { label: '未开始', type: 'info' },
  1: { label: '进行中', type: 'success' },
  2: { label: '已结束', type: 'warning' },
  3: { label: '已归档', type: 'info' }
}

/* ------------------------------ 课堂 ------------------------------ */
const classrooms = ref([])
const classLoading = ref(false)
const reloading = ref(false)
const currentId = ref(getClassroomId())
const currentClassroom = computed(() => classrooms.value.find(c => c.id === currentId.value) || null)

function classroomLabel(c) {
  return c.name + '（' + (c.term || '未填学期') + (c.status === 0 ? ' · 已结课' : '') + '）'
}
function classroomNameOf(id) {
  if (id === currentId.value && currentClassroom.value) return currentClassroom.value.name
  return classrooms.value.find(c => c.id === id)?.name || '—'
}

async function loadClassrooms() {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list', { sortBy: 'id', order: 'desc' })
    classrooms.value = Array.isArray(res.data) ? res.data : []
    if (classrooms.value.length) {
      const wanted = Number(currentId.value) || getClassroomId()
      const found = classrooms.value.find(c => c.id === wanted) || classrooms.value[0]
      currentId.value = found.id
      setCurrentClassroom(found)
    }
  } catch (e) {
    classrooms.value = []
  } finally {
    classLoading.value = false
  }
}

/* ------------------------------ 列表（前端筛选 / 分页） ------------------------------ */
const loading = ref(false)
const rows = ref([])
const page = ref(1)
const pageSize = ref(10)
const query = reactive({ keyword: '', status: '', sortBy: 'id' })

const filteredRows = computed(() => {
  const kw = query.keyword.trim().toLowerCase()
  return rows.value.filter(r => {
    if (kw && !String(r.name || '').toLowerCase().includes(kw)) return false
    if (query.status !== '' && String(r.status) !== String(query.status)) return false
    return true
  })
})
const pagedRows = computed(() => filteredRows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))

watch([() => query.keyword, () => query.status], () => {
  page.value = 1
})
watch(
  () => filteredRows.value.length,
  len => {
    const max = Math.max(1, Math.ceil(len / pageSize.value))
    if (page.value > max) page.value = max
  }
)

function statusMeta(status) {
  return STATUS_MAP[Number(status)] || { label: '未知状态', type: 'info' }
}
function typeText(type) {
  return TYPE_TEXT[type] || type || '题目'
}
function diffText(d) {
  return DIFF_TEXT[d] || d || '未设置'
}
function cutText(text, max) {
  const s = String(text == null ? '' : text)
  return s.length > max ? s.substring(0, max) + '…' : s
}
function fmtTime(v) {
  return String(v == null ? '' : v).replace('T', ' ')
}
function clampPct(v) {
  return Math.max(0, Math.min(100, Number(v) || 0))
}
function rateColor(v) {
  const n = Number(v) || 0
  if (n >= 80) return '#67c23a'
  if (n >= 60) return '#409eff'
  if (n >= 40) return '#e6a23c'
  return '#f56c6c'
}
function splitOptions(raw) {
  return String(raw == null ? '' : raw).split('|').map(s => s.trim()).filter(Boolean)
}
function stripOptionPrefix(text, letter) {
  const t = String(text == null ? '' : text).trim()
  const re = new RegExp('^' + letter + '\\s*[.、．:：)）]\\s*', 'i')
  return re.test(t) ? t.replace(re, '') : t
}
function optionRows(raw) {
  return splitOptions(raw).slice(0, 4).map((t, i) => ({ letter: LETTERS[i], text: stripOptionPrefix(t, LETTERS[i]) || t }))
}
function optionSummary(raw) {
  return optionRows(raw).map(o => o.letter + '. ' + o.text).join('　')
}

async function loadList() {
  if (!classrooms.value.length) {
    rows.value = []
    return
  }
  loading.value = true
  try {
    const res = await bizGet('practice/list', { classroomId: currentId.value, sortBy: query.sortBy })
    rows.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function onClassroomChange() {
  const c = classrooms.value.find(x => x.id === currentId.value)
  if (c) setCurrentClassroom(c)
  Object.assign(query, { keyword: '', status: '', sortBy: 'id' })
  page.value = 1
  exerciseOptions.value = []
  await loadList()
}

function onSortChange() {
  page.value = 1
  loadList()
}

function resetQuery() {
  Object.assign(query, { keyword: '', status: '', sortBy: 'id' })
  page.value = 1
  loadList()
}

async function reloadAll() {
  reloading.value = true
  try {
    await loadClassrooms()
    await loadList()
  } finally {
    reloading.value = false
  }
}

function goExercise() {
  createOpen.value = false
  importOpen.value = false
  router.push('/teaching/exercise')
}

/* ------------------------------ 题目下拉 ------------------------------ */
const exerciseOptions = ref([])
const exerciseOptionsLoading = ref(false)

async function loadExerciseOptions() {
  if (!classrooms.value.length) {
    exerciseOptions.value = []
    return
  }
  exerciseOptionsLoading.value = true
  try {
    const res = await bizGet('exercise/list', { classroomId: currentId.value })
    exerciseOptions.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    exerciseOptions.value = []
  } finally {
    exerciseOptionsLoading.value = false
  }
}

/* ------------------------------ 新建 ------------------------------ */
const createOpen = ref(false)
const createSaving = ref(false)
const createForm = reactive({ name: '', exerciseIds: [] })

async function openCreate() {
  if (!classrooms.value.length) {
    ElMessage.warning('还没有课堂，请先到「建课与课堂」创建课堂')
    return
  }
  Object.assign(createForm, { name: '', exerciseIds: [] })
  createOpen.value = true
  await loadExerciseOptions()
}

async function saveCreate() {
  const name = createForm.name.trim()
  if (!name) {
    ElMessage.warning('请填写练习名称')
    return
  }
  if (name.length > 100) {
    ElMessage.warning('练习名称最多 100 个字')
    return
  }
  createSaving.value = true
  try {
    await bizPost('practice', {
      classroomId: currentId.value,
      name,
      exerciseIds: [...createForm.exerciseIds]
    })
    ElMessage.success('练习「' + name + '」已创建')
    createOpen.value = false
    await loadList()
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    createSaving.value = false
  }
}

/* ------------------------------ 编辑 ------------------------------ */
const editOpen = ref(false)
const editSaving = ref(false)
const editForm = reactive({ id: null, name: '', status: 1, classroomId: null, startTime: '' })

const editPracticeClassroom = computed(() => classroomNameOf(editForm.classroomId))
const editStartTime = computed(() => editForm.startTime)

function openEdit(row) {
  Object.assign(editForm, {
    id: row.id,
    name: row.name || '',
    status: Number(row.status ?? 1),
    classroomId: row.classroomId,
    startTime: row.startTime || ''
  })
  editOpen.value = true
}

async function saveEdit() {
  const name = editForm.name.trim()
  if (!name) {
    ElMessage.warning('请填写练习名称')
    return
  }
  if (name.length > 100) {
    ElMessage.warning('练习名称最多 100 个字')
    return
  }
  editSaving.value = true
  try {
    const res = await bizPut('practice/' + editForm.id, { name, status: Number(editForm.status) })
    // PracticeController 的 update/delete/import 用 Result.ok("提示语")，提示语在 data 里（msg 固定为「成功」）
    ElMessage.success(typeof res.data === 'string' && res.data ? res.data : (res.msg || '已保存'))
    editOpen.value = false
    await loadList()
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    editSaving.value = false
  }
}

/* ------------------------------ 删除 ------------------------------ */
async function removePractice(row) {
  try {
    await ElMessageBox.confirm(
      '删除练习「' + cutText(row.name || '', 28) + '」？若已有学生作答，后端会自动改为归档并保留作答记录，不会真正删除；没有作答的练习会被彻底删除。',
      '删除练习确认',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('practice/' + row.id)
    ElMessage.success(typeof res.data === 'string' && res.data ? res.data : (res.msg || '已删除'))
    await loadList()
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  }
}

/* ------------------------------ 题目 / 导入 ------------------------------ */
const importOpen = ref(false)
const importLoading = ref(false)
const importSaving = ref(false)
const importPractice = ref(null)
const importDetail = ref(null)
const importBank = ref([])
const importPicked = ref([])
const importTableRef = ref()

const importQuestions = computed(() => importDetail.value?.questions || [])
const importedIds = computed(() => new Set(importQuestions.value.map(q => q.exerciseId)))
const importAvailable = computed(() => importBank.value.filter(e => !importedIds.value.has(e.id)))

async function openImport(row) {
  importPractice.value = row
  importDetail.value = null
  importBank.value = []
  importPicked.value = []
  importOpen.value = true
  await reloadImport()
}

async function reloadImport() {
  const row = importPractice.value
  if (!row) return
  importLoading.value = true
  try {
    const [d, ex] = await Promise.all([
      bizGet('practice/' + row.id),
      bizGet('exercise/list', { classroomId: row.classroomId || currentId.value })
    ])
    importDetail.value = d.data || null
    importBank.value = Array.isArray(ex.data) ? ex.data : []
    importPicked.value = []
    await nextTick()
    importTableRef.value?.clearSelection?.()
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    importLoading.value = false
  }
}

function onImportPick(list) {
  importPicked.value = list || []
}

async function doImport() {
  const row = importPractice.value
  if (!row) return
  if (!importPicked.value.length) {
    ElMessage.warning('请先勾选要导入的题目')
    return
  }
  importSaving.value = true
  try {
    const res = await bizPost('practice/' + row.id + '/import', {
      exerciseIds: importPicked.value.map(e => e.id)
    })
    ElMessage.success(typeof res.data === 'string' && res.data ? res.data : (res.msg || '导入 ' + importPicked.value.length + ' 题'))
    await reloadImport()
    await loadList()
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    importSaving.value = false
  }
}

/* ------------------------------ 统计 ------------------------------ */
const statsOpen = ref(false)
const statsLoading = ref(false)
const statsRow = ref(null)
const statsData = ref({ personCount: 0, answerCount: 0, correctRate: 0, weak: [] })
const weakList = computed(() => statsData.value.weak || [])

async function fetchStats(id) {
  statsLoading.value = true
  try {
    const res = await bizGet('practice/' + id + '/stats')
    const d = res.data || {}
    statsData.value = {
      personCount: Number(d.personCount) || 0,
      answerCount: Number(d.answerCount) || 0,
      correctRate: Number(d.correctRate) || 0,
      weak: Array.isArray(d.weak) ? d.weak : []
    }
  } catch (e) {
    statsData.value = { personCount: 0, answerCount: 0, correctRate: 0, weak: [] }
  } finally {
    statsLoading.value = false
  }
}

function openStats(row) {
  statsRow.value = row
  statsData.value = { personCount: 0, answerCount: 0, correctRate: 0, weak: [] }
  statsOpen.value = true
  fetchStats(row.id)
}

onMounted(async () => {
  await loadClassrooms()
  await loadList()
})
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.mt8 { margin-top: 8px; }
.mt12 { margin-top: 12px; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 8px; line-height: 1.6; }
.muted { color: #a0a8b5; }
.code-text { font-family: Consolas, monospace; font-weight: 700; color: #1677ff; letter-spacing: 1px; }

.class-bar { display: flex; align-items: center; justify-content: space-between; gap: 10px 18px; flex-wrap: wrap; }
.class-pick { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.class-pick .bar-label { color: #606266; font-size: 14px; }
.class-meta { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; color: #606266; font-size: 13px; }

.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.card-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.card-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }

.query-form { margin-bottom: 2px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 8px 12px; flex-wrap: wrap; margin: 6px 0 10px; font-size: 13px; color: #606266; }
.toolbar-left { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.count-text { color: #7b8798; }
.hint-text { color: #a0a8b5; font-size: 12px; }
.practice-name { color: #303133; font-weight: 600; }
.time-text { color: #606266; font-size: 13px; }
.table-empty { padding: 18px 0; color: #909399; font-size: 13px; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

.field-tip { color: #909399; font-size: 12px; line-height: 1.6; margin-left: 8px; }
.block-tip { display: block; margin: 4px 0 0; width: 100%; line-height: 1.7; }
.block-tip b { color: #1677ff; }
.dialog-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.dialog-foot-tip { color: #909399; font-size: 13px; text-align: left; line-height: 1.5; }
.dialog-foot-tip b { color: #1677ff; }

.import-body { min-height: 160px; }
.import-section + .import-section { margin-top: 16px; }
.section-head { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 8px; }
.section-title { font-size: 14px; font-weight: 700; color: #1f2d3d; }
.section-sub { font-size: 12px; color: #98a2b3; line-height: 1.6; }
.opt-summary { color: #606266; font-size: 12px; line-height: 1.7; }
.empty-tip { padding: 16px 12px; text-align: center; color: #909399; font-size: 13px; background: #fafbfc; border: 1px dashed #e4e7ed; border-radius: 6px; }

.stats-body { min-height: 180px; }
.stat-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.stat-card { border: 1px solid #e4ecf7; border-radius: 10px; padding: 14px 16px; background: linear-gradient(135deg, #f7faff 0%, #ffffff 70%); }
.stat-card.accent { border-color: #d7ead9; background: linear-gradient(135deg, #f4fbf5 0%, #ffffff 70%); }
.stat-label { font-size: 13px; color: #6b778c; }
.stat-value { font-size: 28px; line-height: 1.35; font-weight: 700; color: #1f2d3d; margin-top: 2px; }
.stat-unit { font-size: 13px; font-weight: 400; color: #8a94a6; margin-left: 4px; }
.stat-foot { margin-top: 4px; font-size: 12px; color: #98a2b3; min-height: 12px; }
.stat-card.accent .stat-foot { margin-top: 8px; }
.weak-head { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; margin: 18px 0 8px; }
.weak-list { border: 1px solid #eef1f6; border-radius: 8px; padding: 6px 12px; background: #fbfcfe; }
.weak-row { display: flex; align-items: center; gap: 12px; padding: 8px 0; border-bottom: 1px dashed #edf0f5; }
.weak-row:last-child { border-bottom: none; }
.weak-title { flex: 1; min-width: 0; display: flex; align-items: center; gap: 8px; font-size: 13px; color: #303133; }
.weak-idx { flex: none; width: 20px; height: 20px; line-height: 20px; text-align: center; border-radius: 50%; background: #eef4ff; color: #1677ff; font-size: 12px; font-weight: 600; }
.weak-text { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.weak-bar { flex: none; width: 240px; display: flex; align-items: center; gap: 8px; }
.weak-bar :deep(.el-progress) { flex: 1; }
.weak-rate { flex: none; width: 46px; text-align: right; font-size: 12px; color: #606266; }

@media (max-width: 1100px) {
  .stat-grid { grid-template-columns: 1fr; }
  .weak-row { flex-direction: column; align-items: stretch; }
  .weak-bar { width: 100%; }
}
</style>
