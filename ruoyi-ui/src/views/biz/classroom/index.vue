<template>
  <div class="app-container biz-page">
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">建课与课堂</span>
            <span class="hero-sub">模块 2 · 课堂开设与课堂列表</span>
          </div>
          <div class="hero-actions">
            <el-button icon="Download" @click="exportLedger">导出课堂台账（CSV）</el-button>
            <el-button icon="Printer" @click="printLedger">打印课堂清单</el-button>
            <el-button type="success" plain icon="DataAnalysis" @click="showAllStats">全部课堂统计</el-button>
          </div>
        </div>
      </template>
      <el-form ref="createRef" :model="createForm" :rules="createRules" :inline="true" label-width="76px">
        <el-form-item label="课程名称" prop="name">
          <el-input v-model="createForm.name" placeholder="例如：第15周演示课堂" style="width: 210px" maxlength="100" />
        </el-form-item>
        <el-form-item label="学期" prop="term">
          <el-input v-model="createForm.term" placeholder="如 2026秋" style="width: 120px" />
        </el-form-item>
        <el-form-item label="开课日期" prop="startDate">
          <el-date-picker v-model="createForm.startDate" type="date" value-format="YYYY-MM-DD" placeholder="开课日期" style="width: 150px" />
        </el-form-item>
        <el-form-item label="结课日期" prop="endDate">
          <el-date-picker v-model="createForm.endDate" type="date" value-format="YYYY-MM-DD" placeholder="结课日期" style="width: 150px" />
        </el-form-item>
        <el-form-item label="入课方式">
          <el-radio-group v-model="createForm.joinMode">
            <el-radio value="code">口令入课</el-radio>
            <el-radio value="free">自由加入</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Plus" :loading="creating" @click="createClassroom">生成课堂口令并建课</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="lastCreated" type="success" :closable="true" class="mt8" @close="lastCreated = null">
        <template #title>
          建课成功：{{ lastCreated.name }}（{{ lastCreated.term || '未填学期' }}） · 课堂口令
          <b class="code-text">{{ lastCreated.code }}</b>
          <el-button link type="primary" @click="copyCode">复制口令</el-button>
        </template>
      </el-alert>
      <div class="tip-line">先建课生成 6 位课堂口令，学生用口令入课；“进入”会把当前课堂切到该课堂，之后的发题、大屏、报表都默认用当前课堂。</div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <el-form :inline="true" :model="query" class="query-form">
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="课程名称 / 编号 / 学期" clearable style="width: 230px" @keyup.enter="loadList" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
            <el-option label="进行中" value="1" />
            <el-option label="已结课" value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 150px">
            <el-option label="按编号" value="id" />
            <el-option label="按名称" value="name" />
            <el-option label="按状态" value="status" />
            <el-option label="按开课日期" value="startDate" />
            <el-option label="按结课日期" value="endDate" />
            <el-option label="按成员数" value="memberCount" />
          </el-select>
        </el-form-item>
        <el-form-item label="顺序">
          <el-select v-model="query.order" style="width: 100px">
            <el-option label="升序" value="asc" />
            <el-option label="降序" value="desc" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="loadList">查询</el-button>
          <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <span class="count-text">共 {{ rows.length }} 节课堂</span>
        <span class="current-class">当前课堂：<b>{{ currentName }}</b></span>
      </div>
      <el-table v-loading="loading" :data="pagedRows" border stripe>
        <el-table-column label="编号" prop="id" width="64" align="center" />
        <el-table-column label="课堂名称" prop="name" min-width="150" show-overflow-tooltip />
        <el-table-column label="口令" width="96" align="center">
          <template #default="scope"><span class="code-text">{{ scope.row.code }}</span></template>
        </el-table-column>
        <el-table-column label="学期" prop="term" width="92" />
        <el-table-column label="起止日期" min-width="190">
          <template #default="scope">{{ scope.row.startDate || '—' }} ~ {{ scope.row.endDate || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="88" align="center">
          <template #default="scope">
            <el-tag :type="scope.row.status !== 0 ? 'success' : 'info'">{{ scope.row.status !== 0 ? '进行中' : '已结课' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="成员" width="62" align="center" prop="memberCount" />
        <el-table-column label="题目" width="62" align="center" prop="exerciseCount" />
        <el-table-column label="签到" width="62" align="center" prop="checkinCount" />
        <el-table-column label="答题" width="62" align="center" prop="answerCount" />
        <el-table-column label="均分" width="72" align="center" prop="avgScore" />
        <el-table-column label="操作" width="430" fixed="right">
          <template #default="scope">
            <el-button link type="primary" @click="enterClassroom(scope.row)">进入</el-button>
            <el-button link type="primary" @click="openEdit(scope.row)">改课</el-button>
            <el-button link type="primary" @click="showRoster(scope.row)">点名册</el-button>
            <el-button link type="primary" @click="printCard(scope.row)">信息卡</el-button>
            <el-button link type="primary" @click="showStats(scope.row)">统计</el-button>
            <el-button v-if="scope.row.status !== 0" link type="warning" @click="closeClassroom(scope.row)">结课</el-button>
            <el-button v-else link type="success" @click="reopenClassroom(scope.row)">重开</el-button>
            <el-button link type="danger" @click="deleteClassroom(scope.row)">删除</el-button>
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
    </el-card>

    <!-- 改课 -->
    <el-dialog v-model="editOpen" :title="'改课：' + editForm.name" width="620px" append-to-body>
      <el-form :model="editForm" label-width="84px">
        <el-form-item label="课程名称"><el-input v-model="editForm.name" maxlength="100" /></el-form-item>
        <el-form-item label="学期"><el-input v-model="editForm.term" /></el-form-item>
        <el-form-item label="开课日期"><el-date-picker v-model="editForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="结课日期"><el-date-picker v-model="editForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="入课方式">
          <el-radio-group v-model="editForm.joinMode">
            <el-radio value="code">口令入课</el-radio>
            <el-radio value="free">自由加入</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="课堂口令"><el-input :model-value="editForm.code" disabled /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 点名册 -->
    <el-dialog v-model="rosterOpen" :title="'点名册 · ' + roster.title" width="760px" append-to-body>
      <div class="dialog-actions">
        <el-button size="small" icon="Printer" @click="printRoster">打印点名册</el-button>
      </div>
      <el-table :data="roster.rows" border size="small">
        <el-table-column type="index" label="#" width="50" />
        <el-table-column label="学号" prop="studentNo" />
        <el-table-column label="姓名" prop="realName" />
        <el-table-column label="账号" prop="username" />
        <el-table-column label="角色" prop="role" />
        <el-table-column label="来源" prop="source" />
        <el-table-column label="签到次数" prop="checkinCount" width="90" align="center" />
      </el-table>
      <div v-if="!(roster.rows || []).length" class="empty-tip">暂无成员</div>
    </el-dialog>

    <!-- 课堂统计 -->
    <el-dialog v-model="statsOpen" :title="'课堂统计 · ' + (stats.name || '')" width="720px" append-to-body>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="成员数">{{ stats.memberCount }}</el-descriptions-item>
        <el-descriptions-item label="题目数">{{ stats.exerciseCount }}</el-descriptions-item>
        <el-descriptions-item label="签到次数">{{ stats.checkinCount }}</el-descriptions-item>
        <el-descriptions-item label="答题次数">{{ stats.answerCount }}</el-descriptions-item>
        <el-descriptions-item label="互动次数">{{ stats.interactCount }}</el-descriptions-item>
        <el-descriptions-item label="正确率">{{ stats.accuracy }}%</el-descriptions-item>
        <el-descriptions-item label="签到率">{{ stats.checkinRate }}%</el-descriptions-item>
        <el-descriptions-item label="作业数">{{ stats.homeworkCount }}</el-descriptions-item>
        <el-descriptions-item label="作业提交">{{ stats.homeworkSubmitCount }}</el-descriptions-item>
      </el-descriptions>
      <div class="stat-bars">
        <div class="bar-row"><span>签到率</span><el-progress :percentage="Number(stats.checkinRate || 0)" :stroke-width="14" /></div>
        <div class="bar-row"><span>正确率</span><el-progress :percentage="Number(stats.accuracy || 0)" :stroke-width="14" color="#67c23a" /></div>
      </div>
    </el-dialog>

    <!-- 全部课堂统计 -->
    <el-dialog v-model="allStatsOpen" title="全部课堂统计" width="820px" append-to-body>
      <el-table :data="allStats" border size="small">
        <el-table-column label="课堂" prop="name" />
        <el-table-column label="成员" prop="memberCount" width="70" align="center" />
        <el-table-column label="题目" prop="exerciseCount" width="70" align="center" />
        <el-table-column label="签到" prop="checkinCount" width="70" align="center" />
        <el-table-column label="答题" prop="answerCount" width="70" align="center" />
        <el-table-column label="签到率" width="90" align="center"><template #default="s">{{ s.row.checkinRate }}%</template></el-table-column>
        <el-table-column label="正确率" width="90" align="center"><template #default="s">{{ s.row.accuracy }}%</template></el-table-column>
        <el-table-column label="作业提交" prop="homeworkSubmitCount" width="90" align="center" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { bizDel, bizDownload, bizGet, bizPost, bizPut, esc, getClassroomId, printHeader, printHtml, setCurrentClassroom } from '@/utils/biz'

const loading = ref(false)
const creating = ref(false)
const saving = ref(false)
const rows = ref([])
const page = ref(1)
const pageSize = ref(8)
const currentId = ref(getClassroomId())
const currentName = computed(() => rows.value.find(r => r.id === currentId.value)?.name || localStorage.getItem('classroomName') || '软件工程')
const pagedRows = computed(() => rows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))

const query = reactive({ keyword: '', status: '', term: '', sortBy: 'id', order: 'desc' })
const createForm = reactive({ name: '', term: '2026秋', startDate: '', endDate: '', joinMode: 'code' })
const createRef = ref()
const createRules = {
  name: [{ required: true, message: '课程名称不能为空', trigger: 'blur' }],
  endDate: [{ validator: (rule, value, cb) => {
    if (value && createForm.startDate && value < createForm.startDate) cb(new Error('结课日期不能早于开课日期'))
    else cb()
  }, trigger: 'change' }]
}
const lastCreated = ref(null)

const editOpen = ref(false)
const editForm = reactive({ id: null, name: '', term: '', startDate: '', endDate: '', joinMode: 'code', code: '' })

const rosterOpen = ref(false)
const roster = reactive({ title: '', rows: [] })
const statsOpen = ref(false)
const stats = reactive({})
const allStatsOpen = ref(false)
const allStats = ref([])

async function loadList() {
  loading.value = true
  try {
    const res = await bizGet('classroom/list', { ...query })
    rows.value = (res && res.code === 200 ? res.data : []) || []
    const total = Math.max(1, Math.ceil(rows.value.length / pageSize.value))
    if (page.value > total) page.value = total
    const cur = rows.value.find(r => r.id === currentId.value)
    if (cur) localStorage.setItem('classroomName', cur.name)
  } finally { loading.value = false }
}

function resetQuery() {
  query.keyword = ''
  query.status = ''
  query.term = ''
  query.sortBy = 'id'
  query.order = 'desc'
  loadList()
}

async function createClassroom() {
  try {
    await createRef.value.validate()
  } catch (e) { return }
  creating.value = true
  try {
    const res = await bizPost('classroom', { ...createForm })
    if (res.code === 200) {
      lastCreated.value = res.data
      ElMessage.success('建课成功，课堂口令：' + res.data.code)
      createForm.name = ''
      createForm.startDate = ''
      createForm.endDate = ''
      await loadList()
    }
  } finally { creating.value = false }
}

function copyCode() {
  if (!lastCreated.value) return
  navigator.clipboard?.writeText(lastCreated.value.code).then(() => ElMessage.success('已复制口令')).catch(() => {})
}

function enterClassroom(row) {
  setCurrentClassroom(row)
  currentId.value = row.id
  ElMessage.success('已切换到课堂「' + row.name + '」')
}

function openEdit(row) {
  Object.assign(editForm, { id: row.id, name: row.name || '', term: row.term || '', startDate: row.startDate || '', endDate: row.endDate || '', joinMode: row.joinMode || 'code', code: row.code || '' })
  editOpen.value = true
}

async function saveEdit() {
  if (!editForm.name.trim()) { ElMessage.warning('课程名称不能为空'); return }
  if (editForm.startDate && editForm.endDate && editForm.endDate < editForm.startDate) { ElMessage.warning('结课日期不能早于开课日期'); return }
  saving.value = true
  try {
    const res = await bizPut('classroom/' + editForm.id, { name: editForm.name.trim(), term: editForm.term, startDate: editForm.startDate, endDate: editForm.endDate, joinMode: editForm.joinMode })
    if (res.code === 200) { ElMessage.success('修改成功'); editOpen.value = false; await loadList() }
  } finally { saving.value = false }
}

async function closeClassroom(row) {
  try { await ElMessageBox.confirm('结课后课堂数据全部保留，但不能再发题/发起互动，确定结课「' + row.name + '」？', '结课确认', { type: 'warning' }) } catch (e) { return }
  const res = await bizPost('classroom/' + row.id + '/close')
  if (res.code === 200) { ElMessage.success('已结课'); loadList() }
}
async function reopenClassroom(row) {
  try { await ElMessageBox.confirm('重新开放课堂「' + row.name + '」？', '重开确认', { type: 'info' }) } catch (e) { return }
  const res = await bizPost('classroom/' + row.id + '/reopen')
  if (res.code === 200) { ElMessage.success('已重新开课'); loadList() }
}
async function deleteClassroom(row) {
  try { await ElMessageBox.confirm('删除课堂「' + row.name + '」？有成员的课堂只能结课，不能删除。', '删除确认', { type: 'warning' }) } catch (e) { return }
  const res = await bizDel('classroom/' + row.id)
  if (res.code === 200) { ElMessage.success('已删除'); loadList() }
}

async function showRoster(row) {
  const res = await bizGet('classroom/' + row.id + '/roster')
  if (res.code === 200) {
    roster.title = res.data.classroomName || row.name
    roster.rows = res.data.rows || []
    rosterOpen.value = true
  }
}
function printRoster() {
  const html = printHeader('点名册 · ' + roster.title, '课堂成员') +
    '<table><thead><tr><th>#</th><th>学号</th><th>姓名</th><th>账号</th><th>角色</th><th>来源</th><th>签到次数</th></tr></thead><tbody>' +
    roster.rows.map((r, i) => '<tr><td>' + (i + 1) + '</td><td>' + esc(r.studentNo) + '</td><td>' + esc(r.realName) + '</td><td>' + esc(r.username) + '</td><td>' + esc(r.role) + '</td><td>' + esc(r.source) + '</td><td>' + (r.checkinCount || 0) + '</td></tr>').join('') +
    '</tbody></table>'
  printHtml('点名册', html)
}
async function showStats(row) {
  const res = await bizGet('classroom/' + row.id + '/stats')
  if (res.code === 200) { Object.assign(stats, res.data || {}); statsOpen.value = true }
}
async function showAllStats() {
  const list = rows.value
  const results = await Promise.all(list.map(r => bizGet('classroom/' + r.id + '/stats')))
  allStats.value = results.map(r => (r.code === 200 ? r.data : null)).filter(Boolean)
  allStatsOpen.value = true
}
async function exportLedger() {
  await bizDownload('classroom/export', { ...query }, '课堂台账.csv')
  ElMessage.success('课堂台账已下载')
}
function printLedger() {
  const html = printHeader('课堂清单', '全部课堂') +
    '<table><thead><tr><th>编号</th><th>课堂名称</th><th>口令</th><th>学期</th><th>起止日期</th><th>状态</th><th>成员</th><th>题目</th><th>签到</th><th>答题</th><th>均分</th></tr></thead><tbody>' +
    rows.value.map(r => '<tr><td>' + r.id + '</td><td>' + esc(r.name) + '</td><td>' + esc(r.code) + '</td><td>' + esc(r.term) + '</td><td>' + esc(r.startDate) + ' ~ ' + esc(r.endDate) + '</td><td>' + (r.status !== 0 ? '进行中' : '已结课') + '</td><td>' + (r.memberCount || 0) + '</td><td>' + (r.exerciseCount || 0) + '</td><td>' + (r.checkinCount || 0) + '</td><td>' + (r.answerCount || 0) + '</td><td>' + (r.avgScore == null ? 0 : r.avgScore) + '</td></tr>').join('') +
    '</tbody></table>'
  printHtml('课堂清单', html)
}
function printCard(row) {
  const html = printHeader('课堂信息卡 · ' + row.name, '课堂编号 ' + row.id) +
    '<div class="kv"><div><b>课程名称：</b>' + esc(row.name) + '</div><div><b>课堂口令：</b>' + esc(row.code) + '</div><div><b>学期：</b>' + esc(row.term) + '</div><div><b>状态：</b>' + (row.status !== 0 ? '进行中' : '已结课') + '</div><div><b>开课日期：</b>' + esc(row.startDate) + '</div><div><b>结课日期：</b>' + esc(row.endDate) + '</div><div><b>入课方式：</b>' + (row.joinMode === 'free' ? '自由加入' : '口令入课') + '</div><div><b>教师：</b>' + esc(row.teacherName) + '</div></div>' +
    '<table><thead><tr><th>成员数</th><th>题目数</th><th>签到次数</th><th>答题次数</th><th>正确率</th><th>均分</th></tr></thead><tbody><tr><td>' + (row.memberCount || 0) + '</td><td>' + (row.exerciseCount || 0) + '</td><td>' + (row.checkinCount || 0) + '</td><td>' + (row.answerCount || 0) + '</td><td>' + (row.avgScore == null ? 0 : row.avgScore) + '</td><td>' + (row.avgScore == null ? 0 : row.avgScore) + '</td></tr></tbody></table>'
  printHtml('课堂信息卡', html)
}

onMounted(loadList)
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
.code-text { font-family: Consolas, monospace; font-weight: 700; color: #1677ff; letter-spacing: 1px; }
.query-form { margin-bottom: 2px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; margin: 6px 0 10px; font-size: 13px; color: #606266; }
.current-class b { color: #1677ff; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }
.dialog-actions { margin-bottom: 10px; }
.empty-tip { padding: 14px; text-align: center; color: #909399; }
.stat-bars { margin-top: 16px; }
.bar-row { display: flex; align-items: center; gap: 12px; margin: 10px 0; font-size: 13px; color: #606266; }
.bar-row > span { width: 60px; flex: none; }
.bar-row :deep(.el-progress) { flex: 1; }
</style>
