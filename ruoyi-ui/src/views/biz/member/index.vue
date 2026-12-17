<template>
  <div class="app-container biz-page">
    <!-- 标题 + 课堂切换 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">课堂成员</span>
            <span class="hero-sub">成员名册 · 账号绑定 · 入课来源与课堂活跃</span>
          </div>
          <div class="hero-actions">
            <span class="classroom-label">当前课堂</span>
            <el-select
              v-model="currentId"
              placeholder="请选择课堂"
              filterable
              :loading="classLoading"
              style="width: 260px"
              @change="onClassroomChange"
            >
              <el-option
                v-for="c in classrooms"
                :key="c.id"
                :label="c.name + '（' + c.code + '）'"
                :value="c.id"
              />
            </el-select>
            <el-button icon="Refresh" :loading="loading" @click="loadList">刷新</el-button>
          </div>
        </div>
      </template>

      <el-alert
        v-if="classroomsLoaded && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        title="暂无课堂：请先到「建课与课堂」创建课堂并生成课堂口令，再维护成员名单。"
      />
      <template v-else>
        <div v-loading="loading" class="stat-grid">
          <div v-for="m in metricCards" :key="m.key" class="stat-card" :class="'tone-' + m.tone">
            <div class="stat-label">{{ m.label }}</div>
            <div class="stat-value">{{ m.value }}</div>
            <div class="stat-bar"><span :style="{ width: m.pct + '%' }"></span></div>
            <div class="stat-hint">{{ m.hint }}</div>
          </div>
        </div>
        <div class="tip-line">
          数据来自当前课堂的成员名册：「已绑定」表示成员已关联平台学生账号；「互动活跃」表示有过签到或答题记录；来源分为手工添加、CSV 导入与口令入课。历史签到与答题记录在成员移出后仍会保留。
        </div>
      </template>
    </el-card>

    <!-- 查询 + 工具栏 + 成员表 -->
    <el-card shadow="never" class="mt12">
      <el-form :inline="true" :model="query" class="query-form" @submit.prevent="search">
        <el-form-item label="学号">
          <el-input
            v-model="query.studentNo"
            placeholder="学号（支持部分匹配）"
            clearable
            style="width: 150px"
            @keyup.enter.stop.prevent="search"
          />
        </el-form-item>
        <el-form-item label="关键词">
          <el-input
            v-model="query.name"
            placeholder="姓名或课堂昵称"
            clearable
            style="width: 160px"
            @keyup.enter.stop.prevent="search"
          />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="query.role" placeholder="全部角色" clearable style="width: 110px">
            <el-option label="学生" value="student" />
            <el-option label="助教" value="assistant" />
            <el-option label="旁听" value="audit" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源">
          <el-select v-model="query.source" placeholder="全部来源" clearable style="width: 120px">
            <el-option label="手工添加" value="manual" />
            <el-option label="CSV 导入" value="import" />
            <el-option label="口令入课" value="code" />
            <el-option label="名单导入" value="roster" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 120px">
            <el-option label="按学号" value="studentNo" />
            <el-option label="按姓名" value="name" />
            <el-option label="最新加入" value="joined" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="search">查询</el-button>
          <el-button icon="RefreshLeft" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <div class="toolbar-actions">
          <el-button type="primary" icon="Plus" :disabled="!currentId" @click="openAdd">添加成员</el-button>
          <el-button icon="Upload" :disabled="!currentId" @click="openImport">导入 CSV</el-button>
          <el-button icon="Tickets" @click="downloadTemplate">下载模板</el-button>
          <el-button icon="Download" :loading="exporting" :disabled="!currentId" @click="exportMembers">导出名单</el-button>
          <el-button icon="Printer" :loading="exporting" :disabled="!currentId" @click="printRoster">打印花名册</el-button>
          <el-button icon="Grid" :loading="exporting" :disabled="!currentId" @click="printSeats">打印座次表</el-button>
        </div>
        <span class="count-text">共 <b>{{ total }}</b> 人<template v-if="filterActive">（按当前条件筛选）</template></span>
      </div>

      <el-alert
        v-if="lastImport"
        class="mb10"
        :type="(lastImport.skipped || 0) > 0 ? 'warning' : 'success'"
        show-icon
        @close="lastImport = null"
      >
        <template #title>
          上次导入：共 {{ lastImport.total }} 条，添加 {{ lastImport.inserted }} 条，跳过 {{ lastImport.skipped }} 条。
          <el-button
            v-if="(lastImport.errors || []).length"
            link
            type="primary"
            @click="downloadImportErrors(lastImport.errors)"
          >
            下载错误清单（{{ lastImport.errors.length }} 条）
          </el-button>
        </template>
      </el-alert>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column label="学号" prop="studentNo" min-width="112" show-overflow-tooltip />
        <el-table-column label="姓名" min-width="90" show-overflow-tooltip>
          <template #default="{ row }">{{ row.studentName || '—' }}</template>
        </el-table-column>
        <el-table-column label="课堂昵称" min-width="100" show-overflow-tooltip>
          <template #default="{ row }">{{ row.nickname || '—' }}</template>
        </el-table-column>
        <el-table-column label="账号 / 绑定状态" min-width="190">
          <template #default="{ row }">
            <span class="mono">{{ row.username || '—' }}</span>
            <el-tag size="small" :type="row.userId ? 'success' : 'info'" effect="plain" class="ml6">
              {{ row.userId ? '已绑定' : '待绑定' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="82" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="roleTag(row.role)" effect="plain">{{ roleLabel(row.role) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="sourceTag(row.source)" effect="plain">{{ sourceLabel(row.source) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="加入时间" width="162">
          <template #default="{ row }">{{ row.joinTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="课堂活动" width="96" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.active ? 'success' : 'info'" effect="plain">
              {{ row.active ? '有记录' : '暂无' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="168" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="showDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="removeMember(row)">移出</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty
            :description="currentId ? '暂无符合条件的成员，可添加成员或导入 CSV 名单' : '请先选择课堂'"
            :image-size="64"
          />
        </template>
      </el-table>

      <div class="pager-line">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[8, 10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          @change="onPageChange"
        />
      </div>
    </el-card>

    <!-- 添加 / 编辑成员 -->
    <el-dialog
      v-model="editOpen"
      :title="editMode === 'edit' ? '编辑课堂成员' : '添加成员'"
      width="580px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="94px">
        <template v-if="editMode === 'add'">
          <el-form-item label="学号" prop="studentNo">
            <el-input v-model="editForm.studentNo" maxlength="50" placeholder="如 20260107" />
          </el-form-item>
          <el-form-item label="姓名" prop="studentName">
            <el-input v-model="editForm.studentName" maxlength="50" placeholder="学生真实姓名" />
          </el-form-item>
          <el-form-item label="平台账号" prop="username">
            <el-input v-model="editForm.username" maxlength="50" placeholder="选填，留空默认与学号一致" />
            <div class="field-tip">填写的账号若已存在且为启用状态的学生账号，会直接绑定；否则先建为「待绑定」成员，学生用该账号口令入课后自动绑定。</div>
          </el-form-item>
        </template>
        <template v-else>
          <el-form-item label="学号" prop="studentNo">
            <el-input v-model="editForm.studentNo" disabled />
          </el-form-item>
          <el-form-item label="姓名" prop="studentName">
            <el-input v-model="editForm.studentName" disabled />
          </el-form-item>
          <el-form-item label="平台账号">
            <el-input v-model="editForm.username" disabled />
            <div class="field-tip">学号、姓名与账号由名单身份决定，不可在此修改；可调整课堂昵称与角色。</div>
          </el-form-item>
        </template>
        <el-form-item label="课堂昵称" prop="nickname">
          <el-input v-model="editForm.nickname" maxlength="50" placeholder="选填，签到/答题时显示的称呼" />
        </el-form-item>
        <el-form-item label="课堂角色" prop="role">
          <el-radio-group v-model="editForm.role">
            <el-radio value="student">学生</el-radio>
            <el-radio value="assistant">助教</el-radio>
            <el-radio value="audit">旁听</el-radio>
          </el-radio-group>
          <div class="field-tip">角色只影响本课堂内的身份标识，不改变平台的登录角色。</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveMember">
          {{ editMode === 'edit' ? '保存修改' : '添加成员' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 成员详情 -->
    <el-dialog v-model="detailOpen" title="成员详情" width="700px" append-to-body>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail.member">
          <div class="detail-head">
            <div class="detail-avatar">{{ (detail.member.studentName || '?').slice(0, 1) }}</div>
            <div class="detail-head-main">
              <div class="detail-name">
                {{ detail.member.studentName || '—' }}
                <el-tag size="small" :type="detail.member.userId ? 'success' : 'info'" effect="plain">
                  {{ detail.member.userId ? '已绑定账号' : '待绑定账号' }}
                </el-tag>
                <el-tag size="small" :type="roleTag(detail.member.role)" effect="plain">{{ roleLabel(detail.member.role) }}</el-tag>
              </div>
              <div class="muted">学号 {{ detail.member.studentNo || '—' }} · 账号 {{ detail.member.username || '—' }}</div>
            </div>
          </div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="课堂昵称">{{ detail.member.nickname || '—' }}</el-descriptions-item>
            <el-descriptions-item label="入课来源">{{ sourceLabel(detail.member.source) }}</el-descriptions-item>
            <el-descriptions-item label="加入时间">{{ detail.member.joinTime || '—' }}</el-descriptions-item>
            <el-descriptions-item label="课堂活动">
              <el-tag size="small" :type="detail.member.active ? 'success' : 'info'" effect="plain">
                {{ detail.member.active ? '有记录' : '暂无' }}
              </el-tag>
            </el-descriptions-item>
          </el-descriptions>
          <div class="section-title">课堂活动统计</div>
          <div class="activity-grid">
            <div class="activity-item">
              <span>历史签到</span>
              <b>{{ activityValue('checkins') }}</b>
              <em>次</em>
            </div>
            <div class="activity-item">
              <span>答题次数</span>
              <b>{{ activityValue('answers') }}</b>
              <em>次</em>
            </div>
            <div class="activity-item">
              <span>答对次数</span>
              <b>{{ activityValue('correctAnswers') }}</b>
              <em>次</em>
            </div>
            <div class="activity-item">
              <span>答题正确率</span>
              <b>{{ detailAccuracy }}</b>
            </div>
          </div>
          <div class="tip-line">历史签到取课堂签到记录，答题次数取该课堂内的答题记录；仅关联了平台账号的成员才会产生活动数据。</div>
        </template>
        <el-empty v-else-if="!detailLoading" description="未获取到成员详情，请稍后重试" :image-size="64" />
      </div>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
        <el-button v-if="detail.member" type="primary" plain icon="Edit" @click="editFromDetail">编辑成员</el-button>
      </template>
    </el-dialog>

    <!-- CSV 导入 -->
    <el-dialog
      v-model="importOpen"
      title="导入课堂成员（CSV）"
      width="660px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-alert type="info" :closable="false" show-icon class="mb12">
        <template #title>
          导入到当前课堂「{{ currentName }}」：CSV 表头前两列为「学号、姓名」，可选列为「账号、角色、课堂昵称」，每条 2~5 列，UTF-8 编码；重复学号/账号会跳过并列进错误清单。
        </template>
      </el-alert>
      <div class="import-pick">
        <el-button type="primary" plain icon="FolderOpened" @click="pickImportFile">选择 CSV 文件</el-button>
        <span v-if="importFile" class="file-picked">{{ importFile.name }}（{{ sizeLabel(importFile.size) }}）</span>
        <span v-else class="muted">尚未选择文件</span>
        <input ref="importInputRef" type="file" accept=".csv,text/csv" class="hidden-file" @change="onImportFilePicked" />
      </div>
      <div class="import-links">
        <el-button link type="primary" icon="Download" @click="downloadTemplate">下载导入模板（课堂成员模板.csv）</el-button>
        <span class="muted">模板列为：学号、姓名、账号、角色、课堂昵称；角色可填 学生 / 助教 / 旁听 或 student / assistant / audit。</span>
      </div>
      <template v-if="importResult">
        <el-divider class="import-divider" />
        <el-alert :type="(importResult.skipped || 0) > 0 ? 'warning' : 'success'" :closable="false" show-icon>
          <template #title>
            共 {{ importResult.total }} 条，添加 {{ importResult.inserted }} 条，跳过 {{ importResult.skipped }} 条。
          </template>
        </el-alert>
        <template v-if="(importResult.errors || []).length">
          <div class="report-head">
            <span>错误清单（{{ importResult.errors.length }} 条）</span>
            <el-button size="small" icon="Download" @click="downloadImportErrors(importResult.errors)">下载错误清单</el-button>
          </div>
          <el-table :data="importResult.errors" border size="small" max-height="220">
            <el-table-column label="记录行" prop="row" width="80" align="center" />
            <el-table-column label="学号" prop="studentNo" min-width="130" />
            <el-table-column label="原因" prop="reason" min-width="240" show-overflow-tooltip />
          </el-table>
        </template>
      </template>
      <template #footer>
        <el-button @click="importOpen = false">关闭</el-button>
        <el-button type="primary" icon="Upload" :loading="importing" :disabled="!importFile" @click="doImport">开始导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizDel,
  bizGet,
  bizPost,
  bizPut,
  bizUpload,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

/* ------------------------------ 基础数据 ------------------------------ */
const ROLE_LABELS = { student: '学生', assistant: '助教', audit: '旁听' }
const SOURCE_LABELS = { manual: '手工添加', import: 'CSV 导入', code: '口令入课', roster: '名单导入' }
const roleLabel = (v) => ROLE_LABELS[v] || v || '—'
const sourceLabel = (v) => SOURCE_LABELS[v] || v || '—'
const roleTag = (role) => (role === 'assistant' ? 'warning' : role === 'audit' ? 'info' : 'primary')
const sourceTag = (source) => (source === 'code' ? 'success' : source === 'manual' ? 'warning' : source === 'import' ? 'primary' : 'info')

const classrooms = ref([])
const classroomsLoaded = ref(false)
const classLoading = ref(false)
const currentId = ref(null)
const currentName = computed(() => {
  const hit = classrooms.value.find((c) => c.id === currentId.value)
  return hit ? hit.name : localStorage.getItem('classroomName') || '当前课堂'
})

const emptySummary = () => ({ total: 0, bound: 0, active: 0, manual: 0, imported: 0, code: 0 })
const summary = ref(emptySummary())
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(8)
let requestSeq = 0

const query = reactive({ studentNo: '', name: '', role: '', source: '', sortBy: 'studentNo' })
const filterActive = computed(() => !!(query.studentNo || query.name || query.role || query.source))

const metricCards = computed(() => {
  const s = summary.value || {}
  const n = (v) => Number(v) || 0
  const t = n(s.total)
  const pct = (v) => (t ? Math.round((100 * n(v) / t) * 10) / 10 : 0)
  const rate = (v) => (t ? (100 * n(v) / t).toFixed(1) + '%' : '0.0%')
  return [
    { key: 'total', label: '成员总数', value: t, hint: '当前课堂名单人数', pct: t ? 100 : 0, tone: 'blue' },
    { key: 'bound', label: '已绑定账号', value: n(s.bound), hint: '绑定率 ' + rate(s.bound) + '，已关联平台学生账号', pct: pct(s.bound), tone: 'green' },
    { key: 'active', label: '互动活跃', value: n(s.active), hint: '活跃率 ' + rate(s.active) + '，有签到或答题记录', pct: pct(s.active), tone: 'purple' },
    { key: 'manual', label: '手工添加', value: n(s.manual), hint: '占总人数 ' + rate(s.manual) + '，由教师逐个添加', pct: pct(s.manual), tone: 'orange' },
    { key: 'imported', label: 'CSV 导入', value: n(s.imported), hint: '占总人数 ' + rate(s.imported) + '，由 CSV 名单导入', pct: pct(s.imported), tone: 'cyan' },
    { key: 'code', label: '口令入课', value: n(s.code), hint: '占总人数 ' + rate(s.code) + '，学生凭课堂口令加入', pct: pct(s.code), tone: 'pink' }
  ]
})

/* ------------------------------ 列表加载 ------------------------------ */
function listParams() {
  return {
    classroomId: currentId.value,
    studentNo: (query.studentNo || '').trim(),
    name: (query.name || '').trim(),
    role: query.role || '',
    source: query.source || '',
    sortBy: query.sortBy
  }
}

async function loadList() {
  if (!currentId.value) {
    rows.value = []
    total.value = 0
    summary.value = emptySummary()
    return
  }
  const seq = ++requestSeq
  loading.value = true
  try {
    const params = { ...listParams(), page: page.value, pageSize: pageSize.value }
    const [listRes, sumRes] = await Promise.all([
      bizGet('member/list', params),
      bizGet('member/summary', { classroomId: currentId.value })
    ])
    if (seq !== requestSeq) return
    if (listRes && listRes.code === 200 && listRes.data) {
      rows.value = listRes.data.rows || []
      total.value = Number(listRes.data.total) || 0
      const target = Math.max(1, Math.ceil(total.value / pageSize.value))
      if (!rows.value.length && page.value > target) {
        page.value = target
        loading.value = false
        return loadList()
      }
    }
    if (sumRes && sumRes.code === 200 && sumRes.data) {
      summary.value = { ...emptySummary(), ...sumRes.data }
    }
  } catch (e) {
    // 请求拦截器已统一提示错误，这里只避免未处理的 Promise 拒绝
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

async function fetchAllRows(params) {
  const all = []
  for (let p = 1; p <= 100; p++) {
    const res = await bizGet('member/list', { ...params, page: p, pageSize: 100 })
    if (!res || res.code !== 200 || !res.data) break
    const chunk = res.data.rows || []
    all.push(...chunk)
    if (!chunk.length || all.length >= (Number(res.data.total) || 0)) break
  }
  return all
}

function search() {
  page.value = 1
  loadList()
}

function resetQuery() {
  query.studentNo = ''
  query.name = ''
  query.role = ''
  query.source = ''
  query.sortBy = 'studentNo'
  page.value = 1
  loadList()
}

function onPageChange(p, s) {
  page.value = p
  pageSize.value = s
  loadList()
}

function onClassroomChange(id) {
  const row = classrooms.value.find((c) => c.id === id)
  if (row) setCurrentClassroom(row)
  page.value = 1
  lastImport.value = null
  loadList()
}

/* ------------------------------ 弹窗字段 ------------------------------ */
const editOpen = ref(false)
const editMode = ref('add')
const editFormRef = ref()
const saving = ref(false)
const editForm = reactive({ id: null, studentNo: '', studentName: '', username: '', nickname: '', role: 'student' })
const requiredText = (label) => ({
  validator: (rule, value, cb) => {
    if (!value || !String(value).trim()) cb(new Error('请输入' + label))
    else cb()
  },
  trigger: 'blur'
})
const editRules = {
  studentNo: [requiredText('学号'), { max: 50, message: '学号最多 50 个字', trigger: 'blur' }],
  studentName: [requiredText('姓名'), { max: 50, message: '姓名最多 50 个字', trigger: 'blur' }],
  username: [{ max: 50, message: '账号最多 50 个字', trigger: 'blur' }],
  nickname: [{ max: 50, message: '课堂昵称最多 50 个字', trigger: 'blur' }]
}

function openAdd() {
  if (!currentId.value) { ElMessage.warning('请先选择课堂'); return }
  editMode.value = 'add'
  Object.assign(editForm, { id: null, studentNo: '', studentName: '', username: '', nickname: '', role: 'student' })
  editOpen.value = true
  nextTick(() => editFormRef.value && editFormRef.value.clearValidate())
}

function openEdit(row) {
  editMode.value = 'edit'
  Object.assign(editForm, {
    id: row.id,
    studentNo: row.studentNo || '',
    studentName: row.studentName || '',
    username: row.username || '',
    nickname: row.nickname || '',
    role: row.role || 'student'
  })
  editOpen.value = true
  nextTick(() => editFormRef.value && editFormRef.value.clearValidate())
}

async function saveMember() {
  if (!currentId.value) return
  try {
    await editFormRef.value.validate()
  } catch (e) {
    return
  }
  saving.value = true
  try {
    let res
    if (editMode.value === 'edit') {
      res = await bizPut('member/' + editForm.id, {
        classroomId: currentId.value,
        role: editForm.role,
        nickname: (editForm.nickname || '').trim()
      })
    } else {
      res = await bizPost('member', {
        classroomId: currentId.value,
        studentNo: (editForm.studentNo || '').trim(),
        studentName: (editForm.studentName || '').trim(),
        username: (editForm.username || '').trim(),
        role: editForm.role,
        nickname: (editForm.nickname || '').trim()
      })
    }
    if (res && res.code === 200) {
      ElMessage.success(res.msg || (editMode.value === 'edit' ? '已更新成员' : '已添加成员'))
      editOpen.value = false
      if (editMode.value === 'add') page.value = 1
      await loadList()
    }
  } catch (e) {
    // 业务错误（如学号/账号重复）由请求拦截器提示
  } finally {
    saving.value = false
  }
}

/* ------------------------------ 成员详情 ------------------------------ */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref({ member: null, activity: null })

const detailAccuracy = computed(() => {
  const a = detail.value.activity
  if (!a || !a.answers) return '—'
  return (Math.round((Number(a.correctAnswers || 0) * 1000) / Number(a.answers)) / 10) + '%'
})
function activityValue(key) {
  const a = detail.value.activity
  return a && a[key] != null ? a[key] : 0
}

async function showDetail(row) {
  if (!currentId.value) return
  detailOpen.value = true
  detailLoading.value = true
  detail.value = { member: null, activity: null }
  try {
    const res = await bizGet('member/' + row.id, { classroomId: currentId.value })
    if (res && res.code === 200 && res.data) detail.value = res.data
  } catch (e) {
    // 拦截器已提示
  } finally {
    detailLoading.value = false
  }
}

function editFromDetail() {
  const m = detail.value.member
  if (!m) return
  detailOpen.value = false
  openEdit(m)
}

/* ------------------------------ 移出成员 ------------------------------ */
async function removeMember(row) {
  try {
    await ElMessageBox.confirm(
      '移出成员「' + (row.studentName || row.studentNo || '') + '」？历史签到和答题记录会保留。',
      '移出确认',
      { type: 'warning', confirmButtonText: '确认移出', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('member/' + row.id, { classroomId: currentId.value })
    if (res && res.code === 200) {
      ElMessage.success(res.msg || '已移出成员')
      await loadList()
    }
  } catch (e) {
    // 拦截器已提示
  }
}

/* ------------------------------ CSV 导入 ------------------------------ */
const importOpen = ref(false)
const importInputRef = ref()
const importFile = ref(null)
const importing = ref(false)
const importResult = ref(null)
const lastImport = ref(null)

function openImport() {
  if (!currentId.value) { ElMessage.warning('请先选择课堂'); return }
  importFile.value = null
  importResult.value = null
  importOpen.value = true
  nextTick(() => { if (importInputRef.value) importInputRef.value.value = '' })
}

function pickImportFile() {
  if (importInputRef.value) importInputRef.value.click()
}

function onImportFilePicked(e) {
  const file = (e.target.files && e.target.files[0]) || null
  if (file && !/\.csv$/i.test(file.name)) {
    ElMessage.warning('请选择 .csv 格式的名单文件')
    importFile.value = null
    e.target.value = ''
    return
  }
  importFile.value = file
}

async function doImport() {
  if (!currentId.value) return
  if (!importFile.value) { ElMessage.warning('请先选择 UTF-8 CSV 文件'); return }
  try {
    await ElMessageBox.confirm('导入该课堂的名单？重复条目会列入错误清单。', '导入确认', {
      type: 'info',
      confirmButtonText: '开始导入',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  importing.value = true
  try {
    const fd = new FormData()
    fd.append('file', importFile.value)
    const res = await bizUpload('member/import?classroomId=' + currentId.value, fd)
    if (res && res.code === 200) {
      const report = res.data || { total: 0, inserted: 0, skipped: 0, errors: [] }
      if (!Array.isArray(report.errors)) report.errors = []
      importResult.value = report
      lastImport.value = report
      ElMessage.success(res.msg || '导入完成')
      importFile.value = null
      if (importInputRef.value) importInputRef.value.value = ''
      page.value = 1
      await loadList()
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    importing.value = false
  }
}

function downloadImportErrors(list) {
  const errs = (list && list.length ? list : (importResult.value && importResult.value.errors) || [])
  if (!errs.length) { ElMessage.info('没有导入错误'); return }
  downloadCsv(
    '课堂成员导入错误.csv',
    ['记录行', '学号', '原因'],
    errs.map((row) => [row.row, row.studentNo || '', row.reason || ''])
  )
}

/* ------------------------------ 导出 / 打印 ------------------------------ */
const exporting = ref(false)
const headings = ['学号', '姓名', '课堂昵称', '账号', '绑定状态', '角色', '来源', '加入时间', '课堂活动']

function rowCells(row) {
  return [
    row.studentNo || '',
    row.studentName || '',
    row.nickname || '',
    row.username || '',
    row.userId ? '已绑定' : '待绑定',
    roleLabel(row.role),
    sourceLabel(row.source),
    row.joinTime || '',
    row.active ? '有记录' : '暂无'
  ]
}

function csvCell(value) {
  let text = String(value == null ? '' : value)
  if (typeof value !== 'number' && /^[\s]*[=+\-@\t\r]/.test(text)) text = "'" + text
  return '"' + text.replace(/"/g, '""') + '"'
}

function downloadCsv(filename, cols, dataRows) {
  const text = [cols, ...dataRows].map((row) => row.map(csvCell).join(',')).join('\r\n')
  const blob = new Blob(['\uFEFF', text], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1500)
}

function downloadTemplate() {
  downloadCsv('课堂成员模板.csv', ['学号', '姓名', '账号', '角色', '课堂昵称'], [])
  ElMessage.success('已下载课堂成员模板')
}

function sizeLabel(bytes) {
  const n = Number(bytes) || 0
  if (n < 1024) return n + ' B'
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB'
  return (n / (1024 * 1024)).toFixed(1) + ' MB'
}

async function exportMembers() {
  if (!currentId.value) return
  exporting.value = true
  try {
    const all = await fetchAllRows(listParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可导出的成员'); return }
    downloadCsv('课堂成员.csv', headings, all.map(rowCells))
    ElMessage.success('已导出 ' + all.length + ' 名成员')
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

function printTable(tableHeadings, dataRows) {
  return (
    '<table><thead><tr>' + tableHeadings.map((h) => '<th>' + esc(h) + '</th>').join('') + '</tr></thead><tbody>' +
    dataRows.map((row) => '<tr>' + row.map((v) => '<td>' + esc(v) + '</td>').join('') + '</tr>').join('') +
    '</tbody></table>'
  )
}

async function printRoster() {
  if (!currentId.value) return
  exporting.value = true
  try {
    const all = await fetchAllRows(listParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可打印的成员'); return }
    const html = printHeader(currentName.value + '花名册', '课堂成员 · 共 ' + all.length + ' 人') +
      printTable(headings, all.map(rowCells))
    printHtml(currentName.value + '花名册', html)
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

async function printSeats() {
  if (!currentId.value) return
  exporting.value = true
  try {
    const all = await fetchAllRows(listParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可打印的成员'); return }
    const seats = all.map((row, index) =>
      '<div class="seat"><div class="seat-no">' + (index + 1) + ' 号</div>' +
      '<div class="seat-name">' + esc(row.studentName || '—') + '</div>' +
      '<div class="seat-sub">' + esc(row.studentNo || '—') + '</div></div>'
    ).join('')
    const style = '<style>' +
      '.seats{display:grid;grid-template-columns:repeat(6,1fr);gap:12px;margin-top:10px}' +
      '.seat{border:1px solid #cbd5e1;border-radius:8px;padding:10px 6px;text-align:center;min-height:78px;break-inside:avoid}' +
      '.seat-no{font-size:12px;color:#6b7280}.seat-name{font-size:16px;font-weight:600;margin:4px 0;color:#1f2937}' +
      '.seat-sub{font-size:12px;color:#6b7280}@media print{.seats{grid-template-columns:repeat(6,1fr)}}' +
      '</style>'
    const html = printHeader(currentName.value + '座次表', '课堂成员 · 共 ' + all.length + ' 人 · 按当前排序编号') +
      style + '<div class="seats">' + seats + '</div>'
    printHtml(currentName.value + '座次表', html)
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

/* ------------------------------ 初始化 ------------------------------ */
async function init() {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list', { sortBy: 'id', order: 'asc' })
    if (res && res.code === 200 && Array.isArray(res.data)) classrooms.value = res.data
  } catch (e) {
    // 拦截器已提示
  } finally {
    classLoading.value = false
    classroomsLoaded.value = true
  }
  if (!classrooms.value.length) return
  const stored = getClassroomId()
  const chosen = classrooms.value.find((c) => c.id === stored) || classrooms.value[0]
  currentId.value = chosen.id
  setCurrentClassroom(chosen)
  await loadList()
}

onMounted(init)
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.classroom-label { color: #606266; font-size: 13px; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }
.mb12 { margin-bottom: 12px; }
.ml6 { margin-left: 6px; }
.muted { color: #909399; font-size: 12px; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 10px; line-height: 1.6; }
.mono { font-family: Consolas, 'Courier New', monospace; }
.code-text { font-family: Consolas, monospace; font-weight: 700; color: #1677ff; letter-spacing: 1px; }

/* 统计卡 */
.stat-grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 12px; }
.stat-card { position: relative; border: 1px solid #e8edf5; border-radius: 10px; padding: 14px 16px 12px; background: #f8fafd; overflow: hidden; }
.stat-card::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 3px; background: #1677ff; }
.stat-card.tone-blue::before { background: #1677ff; }
.stat-card.tone-green::before { background: #22a35a; }
.stat-card.tone-purple::before { background: #7c5cff; }
.stat-card.tone-orange::before { background: #f59e0b; }
.stat-card.tone-cyan::before { background: #0ea5b7; }
.stat-card.tone-pink::before { background: #e0529c; }
.stat-label { font-size: 13px; color: #6b778c; }
.stat-value { margin-top: 6px; font-size: 26px; font-weight: 700; color: #1f2d3d; line-height: 1.2; }
.stat-bar { height: 4px; border-radius: 2px; background: #e9eef6; margin: 8px 0 6px; overflow: hidden; }
.stat-bar > span { display: block; height: 100%; border-radius: 2px; background: #1677ff; transition: width 0.3s; }
.tone-green .stat-bar > span { background: #22a35a; }
.tone-purple .stat-bar > span { background: #7c5cff; }
.tone-orange .stat-bar > span { background: #f59e0b; }
.tone-cyan .stat-bar > span { background: #0ea5b7; }
.tone-pink .stat-bar > span { background: #e0529c; }
.stat-hint { font-size: 12px; color: #98a2b3; line-height: 1.5; min-height: 36px; }

/* 查询与工具栏 */
.query-form { margin-bottom: 2px; }
.query-form :deep(.el-form-item) { margin-right: 12px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin: 4px 0 10px; }
.toolbar-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.count-text { font-size: 13px; color: #606266; white-space: nowrap; }
.count-text b { color: #1677ff; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

/* 弹窗 */
.field-tip { width: 100%; margin-top: 4px; font-size: 12px; line-height: 1.55; color: #909399; }
.detail-body { min-height: 160px; }
.detail-head { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.detail-avatar { width: 48px; height: 48px; border-radius: 50%; background: #e8f1ff; color: #1677ff; font-size: 20px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex: none; }
.detail-head-main { min-width: 0; }
.detail-name { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; font-size: 17px; font-weight: 600; color: #1f2d3d; margin-bottom: 4px; }
.section-title { font-size: 14px; font-weight: 600; color: #303133; margin: 16px 0 8px; }
.activity-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.activity-item { border: 1px solid #e8edf5; border-radius: 8px; background: #f8fafd; padding: 10px 12px; display: flex; flex-direction: column; gap: 4px; }
.activity-item span { font-size: 12px; color: #7b8798; }
.activity-item b { font-size: 20px; color: #1f2d3d; line-height: 1.2; }
.activity-item em { font-style: normal; font-size: 12px; color: #909399; margin-top: -14px; margin-left: 2px; }

/* CSV 导入 */
.hidden-file { display: none; }
.import-pick { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; border: 1px dashed #c9d5e8; border-radius: 8px; padding: 14px 16px; background: #f8fafd; }
.file-picked { color: #303133; font-size: 13px; word-break: break-all; }
.import-links { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 8px; }
.import-divider { margin: 16px 0 12px; }
.report-head { display: flex; align-items: center; justify-content: space-between; margin: 12px 0 8px; font-size: 13px; color: #606266; }

@media (max-width: 1280px) {
  .stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 760px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .activity-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
