<template>
  <div class="app-container comp-page">
    <el-card shadow="never" class="comp-hero">
      <template #header>
        <div class="hero-head">
          <div class="hero-heading">
            <span class="hero-title">学科竞赛与组队</span>
            <span class="hero-sub">模块 28 · 组队竞赛 · 按队员答对题数计分</span>
          </div>
          <div class="hero-actions">
            <el-button icon="Printer" :disabled="!teams.length" @click="printResults">打印赛果</el-button>
            <el-button icon="Download" :loading="exporting" :disabled="!currentId" @click="exportCsv">导出赛果 CSV</el-button>
            <el-button type="primary" icon="Refresh" :loading="loading" @click="refreshAll">刷新</el-button>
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
        <div class="summary-grid">
          <div class="summary-item">
            <span class="summary-label">参赛队伍</span>
            <span class="summary-value">{{ teams.length }}<small>支</small></span>
          </div>
          <div class="summary-item">
            <span class="summary-label">参赛人数</span>
            <span class="summary-value">{{ participantCount }}<small>人</small></span>
          </div>
          <div class="summary-item is-accent">
            <span class="summary-label">最高分</span>
            <span class="summary-value">{{ topScore }}<small>题</small></span>
          </div>
          <div class="summary-item">
            <span class="summary-label">课堂题目</span>
            <span class="summary-value">{{ exerciseCount }}<small>题</small></span>
          </div>
        </div>
      </div>
    </el-card>

    <div class="comp-body">
      <el-card ref="formCardRef" shadow="never" class="form-card">
        <template #header>
          <div class="card-head">
            <div class="card-heading">
              <span class="card-title">{{ editingId ? '编辑队伍' : '新建队伍' }}</span>
              <span class="card-sub">{{ editingId ? '修改队名、队员或备注' : '起个响亮的队名，挑选队员' }}</span>
            </div>
            <el-tag v-if="editingId" type="warning" effect="light" size="small" round>编辑中</el-tag>
          </div>
        </template>
        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="team-form"
          @submit.prevent="submitTeam"
        >
          <el-form-item label="队名" prop="name">
            <el-input
              v-model="form.name"
              placeholder="例如：闪电队"
              maxlength="40"
              show-word-limit
              clearable
              @keyup.enter="submitTeam"
            />
          </el-form-item>
          <el-form-item label="队员" prop="memberIds">
            <el-select
              v-model="form.memberIds"
              multiple
              filterable
              clearable
              collapse-tags
              collapse-tags-tooltip
              :max-collapse-tags="3"
              :loading="candidateLoading"
              :teleported="false"
              placeholder="选择队员（可多选，也可暂不选）"
              class="member-select"
              :no-data-text="candidateEmptyText"
            >
              <el-option v-for="s in memberOptions" :key="s.id" :label="optionLabel(s)" :value="s.id">
                <div class="student-option">
                  <span class="student-option-name">{{ s.name }}</span>
                  <span class="student-option-meta">
                    {{ s.username || '无账号' }}<template v-if="s.studentNo"> · {{ s.studentNo }}</template>
                  </span>
                </div>
              </el-option>
            </el-select>
            <div class="form-hint">
              <span>候选来自本课堂学生成员，并补充学生账号；可不选队员直接建队。</span>
              <span v-if="form.memberIds.length" class="hint-count">已选 {{ form.memberIds.length }} 人</span>
            </div>
          </el-form-item>
          <el-form-item label="备注（选填）" prop="remark">
            <el-input
              v-model="form.remark"
              type="textarea"
              :rows="3"
              maxlength="120"
              show-word-limit
              resize="none"
              placeholder="例如：口号、分工或参赛宣言"
            />
          </el-form-item>
          <div class="form-actions">
            <el-button
              type="primary"
              :icon="editingId ? Check : Plus"
              :loading="saving"
              @click="submitTeam"
            >
              {{ editingId ? '保存修改' : '创建队伍' }}
            </el-button>
            <el-button v-if="editingId" @click="resetForm">取消编辑</el-button>
            <el-button v-else-if="form.name || form.remark || form.memberIds.length" text @click="resetForm">清空</el-button>
          </div>
        </el-form>
        <div class="form-note">
          <span class="note-dot"></span>
          <span>得分规则：队员答对题数之和。队员答题后点击「刷新」，即可看到最新得分与排名。</span>
        </div>
      </el-card>

      <el-card shadow="never" class="table-card">
        <template #header>
          <div class="card-head">
            <div class="card-heading">
              <span class="card-title">队伍列表与得分排名</span>
              <span class="card-sub">共 {{ teams.length }} 支队伍 · 按得分从高到低</span>
            </div>
            <div class="table-legend">
              <span class="legend-item"><i class="legend-dot gold"></i>第 1 名</span>
              <span class="legend-item"><i class="legend-dot blue"></i>答对题数</span>
            </div>
          </div>
        </template>
        <el-table
          v-loading="loading"
          :data="teams"
          border
          stripe
          row-key="id"
          class="team-table"
          :empty-text="loading ? '正在读取队伍…' : '还没有队伍，先在左侧创建第一支队伍'"
        >
          <el-table-column label="排名" width="68" align="center">
            <template #default="{ row }">
              <span class="rank-badge" :class="{ 'is-first': Number(row.rank) === 1 }">{{ row.rank ?? '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="队伍" min-width="118">
            <template #default="{ row }">
              <div class="team-name-cell">
                <span class="team-name">{{ row.name }}</span>
                <el-tag v-if="Number(row.rank) === 1" size="small" effect="dark" type="warning" round class="lead-tag">领先</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="队员" min-width="190">
            <template #default="{ row }">
              <div v-if="memberTags(row).length" class="member-tags">
                <el-tag v-for="(n, i) in memberTags(row)" :key="i" size="small" effect="plain" round class="member-tag">{{ n }}</el-tag>
              </div>
              <span v-else class="muted">（无队员）</span>
            </template>
          </el-table-column>
          <el-table-column label="答对题数" width="100" align="center">
            <template #default="{ row }">
              <span class="score-num">{{ Number(row.score) || 0 }}</span><span class="score-unit">题</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="108">
            <template #default="{ row }">
              <span v-if="remarkOf(row)" class="remark-text">{{ remarkOf(row) }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" :icon="EditPen" @click="startEdit(row)">编辑</el-button>
              <el-button link type="danger" :icon="DeleteIcon" @click="removeTeam(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-foot">
          计分口径：队员答对题数相加；排名按得分降序，由后端实时计算。未选队员的队伍得分记为 0。
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Check, Delete as DeleteIcon, EditPen, Plus } from '@element-plus/icons-vue'
import request from '@/utils/request'
import {
  bizDel,
  bizDownload,
  bizGet,
  bizPost,
  bizPut,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

const hasOwn = (obj, key) => Object.prototype.hasOwnProperty.call(obj || {}, key)

/* ------------------------------ 课堂选择 ------------------------------ */
const classrooms = ref([])
const classLoading = ref(false)
const currentId = ref(getClassroomId())
const currentClassroom = computed(() => classrooms.value.find(c => Number(c.id) === Number(currentId.value)) || null)
const exerciseCount = computed(() => {
  const n = Number(currentClassroom.value?.exerciseCount)
  return Number.isFinite(n) ? n : 0
})

/* ------------------------------ 队伍与候选学生 ------------------------------ */
const teams = ref([])
const loading = ref(false)
const saving = ref(false)
const exporting = ref(false)
const candidates = ref([])
const candidateLoading = ref(false)
const teamRemarks = ref({})
let teamSeq = 0
let candidateSeq = 0

const editingId = ref(null)
let editingRemarkKnown = false
const formRef = ref(null)
const formCardRef = ref(null)
const form = reactive({ name: '', memberIds: [], remark: '' })
const rules = {
  name: [
    { required: true, message: '请输入队名', trigger: 'blur' },
    { max: 40, message: '队名不能超过 40 个字符', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value && !String(value).trim()) callback(new Error('队名不能全为空格'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

const participantCount = computed(() => {
  const ids = new Set()
  for (const t of teams.value) {
    for (const id of Array.isArray(t.memberIds) ? t.memberIds : []) {
      const n = Number(id)
      if (Number.isFinite(n) && n > 0) ids.add(n)
    }
  }
  return ids.size
})
const topScore = computed(() => Math.max(0, ...teams.value.map(t => Number(t.score) || 0)))

const memberOptions = computed(() => {
  const list = candidates.value.slice()
  const seen = new Set(list.map(s => Number(s.id)))
  for (const t of teams.value) {
    const ids = Array.isArray(t.memberIds) ? t.memberIds : []
    const names = Array.isArray(t.memberNames) ? t.memberNames : []
    ids.forEach((rawId, index) => {
      const id = Number(rawId)
      if (!Number.isFinite(id) || id <= 0 || seen.has(id)) return
      seen.add(id)
      list.push({ id, name: names[index] || ('学生' + id), username: '', studentNo: '' })
    })
  }
  return list
})
const candidateEmptyText = computed(() =>
  candidateLoading.value ? '正在读取学生名单…' : '当前课堂暂无可选学生，请先到「课堂成员」添加学生'
)

function optionLabel(s) {
  return s.username ? s.name + '（' + s.username + '）' : s.name
}

function memberTags(row) {
  if (Array.isArray(row.memberNames) && row.memberNames.length) return row.memberNames
  const text = row.memberNamesText
  return text ? String(text).split('、').filter(Boolean) : []
}

function remarkOf(row) {
  if (row && hasOwn(row, 'remark')) return row.remark || ''
  return teamRemarks.value[row?.id] || ''
}

function normalizeStudent(id, name, username, studentNo) {
  const uid = Number(id)
  if (!Number.isFinite(uid) || uid <= 0) return null
  return {
    id: uid,
    name: String(name || username || ('学生' + uid)).trim(),
    username: String(username || '').trim(),
    studentNo: String(studentNo || '').trim()
  }
}

/** 本课堂学生成员（分页拉全，接口单页上限 100） */
async function fetchClassroomMembers(classroomId) {
  const map = new Map()
  for (let page = 1; page <= 50; page++) {
    const res = await bizGet('member/list', { classroomId, page, pageSize: 100 })
    if (!res || res.code !== 200) break
    const data = res.data || {}
    const rows = Array.isArray(data.rows) ? data.rows : []
    for (const r of rows) {
      if (r.role && r.role !== 'student') continue
      const s = normalizeStudent(r.userId, r.studentName || r.nickname || r.username, r.username, r.studentNo)
      if (s && !map.has(s.id)) map.set(s.id, s)
    }
    const total = Number(data.total || 0)
    if (rows.length < 100 || page * 100 >= total) break
  }
  return map
}

/** RuoYi 学生账号（/system/user/list 不经过 /biz 前缀，直接走 request）；教师无权限时静默降级 */
async function fetchStudentAccounts() {
  const list = []
  for (let page = 1; page <= 50; page++) {
    const res = await request({ url: '/system/user/list', method: 'get', params: { pageNum: page, pageSize: 100 } })
    const rows = Array.isArray(res?.rows) ? res.rows : (Array.isArray(res?.data?.rows) ? res.data.rows : [])
    for (const u of rows) {
      const uname = String(u.userName || '')
      const roles = Array.isArray(u.roles) ? u.roles : []
      const isStudent = /^stu\d+$/i.test(uname) ||
        roles.some(r => ['student', '学生'].includes(String(r?.roleKey || r?.roleName || '')))
      if (!isStudent) continue
      const s = normalizeStudent(u.userId, u.nickName || u.userName, u.userName, '')
      if (s) list.push(s)
    }
    const total = Number(res?.total || 0)
    if (rows.length < 100 || page * 100 >= total) break
  }
  return list
}

async function loadCandidates() {
  const seq = ++candidateSeq
  const classroomId = currentId.value
  if (!classroomId) {
    candidates.value = []
    candidateLoading.value = false
    return
  }
  candidateLoading.value = true
  try {
    const [memberMap, accounts] = await Promise.all([
      fetchClassroomMembers(classroomId).catch(() => new Map()),
      fetchStudentAccounts().catch(() => [])
    ])
    if (seq !== candidateSeq) return
    const merged = new Map(memberMap)
    for (const s of accounts) if (!merged.has(s.id)) merged.set(s.id, s)
    candidates.value = [...merged.values()].sort((a, b) =>
      (a.studentNo || a.username || '').localeCompare(b.studentNo || b.username || '', 'zh-CN')
    )
  } catch (e) {
    if (seq === candidateSeq) candidates.value = []
  } finally {
    if (seq === candidateSeq) candidateLoading.value = false
  }
}

/* ------------------------------ 数据读取 ------------------------------ */
async function loadClassrooms() {
  classLoading.value = true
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
    }
  } catch (e) {
    classrooms.value = []
    currentId.value = null
  } finally {
    classLoading.value = false
  }
}

async function loadTeams() {
  const seq = ++teamSeq
  const classroomId = currentId.value
  if (!classroomId) {
    teams.value = []
    loading.value = false
    return
  }
  loading.value = true
  try {
    const res = await bizGet('screen/teams', { classroomId })
    if (seq !== teamSeq) return
    if (res && res.code === 200) {
      teams.value = Array.isArray(res.data) ? res.data : []
      // 列表接口当前未返回 remark；把接口返回过的备注缓存在内存里，编辑/展示时沿用，避免误清空
      const next = { ...teamRemarks.value }
      for (const t of teams.value) {
        if (hasOwn(t, 'remark')) next[t.id] = t.remark || ''
      }
      teamRemarks.value = next
    } else {
      teams.value = []
    }
  } catch (e) {
    if (seq === teamSeq) teams.value = []
  } finally {
    if (seq === teamSeq) loading.value = false
  }
}

async function refreshAll() {
  if (!classrooms.value.length) await loadClassrooms()
  if (!currentId.value) return
  await Promise.all([loadTeams(), loadCandidates()])
}

async function onClassroomChange(id) {
  const row = classrooms.value.find(c => Number(c.id) === Number(id))
  if (row) setCurrentClassroom(row)
  resetForm()
  teamRemarks.value = {}
  teams.value = []
  candidates.value = []
  await Promise.all([loadTeams(), loadCandidates()])
}

/* ------------------------------ 表单与 CRUD ------------------------------ */
function resetForm() {
  editingId.value = null
  editingRemarkKnown = false
  form.name = ''
  form.remark = ''
  form.memberIds = []
  nextTick(() => {
    formRef.value?.clearValidate?.()
  })
}

function scrollToForm() {
  nextTick(() => {
    const el = formCardRef.value?.$el || formCardRef.value
    if (el && typeof el.scrollIntoView === 'function') {
      el.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  })
}

function startEdit(row) {
  editingRemarkKnown = hasOwn(row, 'remark') || hasOwn(teamRemarks.value, row.id)
  editingId.value = row.id
  form.name = row.name || ''
  form.remark = hasOwn(row, 'remark') ? (row.remark || '') : (teamRemarks.value[row.id] || '')
  form.memberIds = (Array.isArray(row.memberIds) ? row.memberIds : [])
    .map(Number)
    .filter(n => Number.isFinite(n) && n > 0)
  scrollToForm()
  nextTick(() => formRef.value?.clearValidate?.())
}

async function submitTeam() {
  if (saving.value) return
  if (!currentId.value) {
    ElMessage.warning('请先选择课堂')
    return
  }
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  const name = form.name.trim()
  if (!name) {
    ElMessage.warning('队名不能为空')
    return
  }
  const memberIds = [...new Set(form.memberIds.map(Number).filter(n => Number.isFinite(n) && n > 0))]
  const remark = form.remark.trim()
  const wasEdit = editingId.value != null
  const editId = editingId.value
  saving.value = true
  try {
    let res
    if (wasEdit) {
      const payload = { name, memberIds }
      // 列表接口没给 remark 时，用户没动备注就不传，避免把已有备注清空
      if (editingRemarkKnown || remark !== '') payload.remark = remark
      res = await bizPut('screen/team/' + editId, payload)
    } else {
      res = await bizPost('screen/team', { classroomId: currentId.value, name, memberIds, remark })
    }
    if (res && res.code === 200) {
      const saved = res.data || {}
      const savedId = saved.id != null ? Number(saved.id) : (editId != null ? Number(editId) : null)
      if (savedId != null) {
        if (hasOwn(saved, 'remark')) teamRemarks.value = { ...teamRemarks.value, [savedId]: saved.remark || '' }
        else if (editingRemarkKnown || remark !== '') teamRemarks.value = { ...teamRemarks.value, [savedId]: remark }
      }
      ElMessage.success(wasEdit ? '队伍已更新' : '队伍创建成功')
      resetForm()
      await loadTeams()
    }
  } catch (e) {
    // 请求拦截器已统一提示错误
  } finally {
    saving.value = false
  }
}

async function removeTeam(row) {
  try {
    await ElMessageBox.confirm(
      '确定删除队伍「' + row.name + '」吗？删除后该队成员可重新组队，本操作不可撤销。',
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('screen/team/' + row.id)
    if (res && res.code === 200) {
      ElMessage.success('已删除队伍「' + row.name + '」')
      if (editingId.value === row.id) resetForm()
      const next = { ...teamRemarks.value }
      delete next[row.id]
      teamRemarks.value = next
      await loadTeams()
    }
  } catch (e) {
    // 请求拦截器已统一提示错误
  }
}

/* ------------------------------ 导出与打印 ------------------------------ */
async function exportCsv() {
  if (!currentId.value || exporting.value) return
  exporting.value = true
  const code = currentClassroom.value?.code || currentId.value
  try {
    await bizDownload('screen/competition/export', { classroomId: currentId.value }, 'competition_' + code + '.csv')
    ElMessage.success('赛果 CSV 已开始下载')
  } catch (e) {
    // 请求拦截器已统一提示错误
  } finally {
    exporting.value = false
  }
}

function printResults() {
  if (!teams.value.length) {
    ElMessage.info('暂无队伍可打印')
    return
  }
  const cname = currentClassroom.value?.name || '当前课堂'
  const rows = teams.value.map(t => {
    const members = t.memberNamesText || memberTags(t).join('、') || '（无队员）'
    return '<tr><td>' + esc(t.rank ?? '') + '</td><td>' + esc(t.name) + '</td><td>' + esc(members) +
      '</td><td>' + (Number(t.score) || 0) + '</td><td>' + esc(remarkOf(t) || '—') + '</td></tr>'
  }).join('')
  const html = printHeader('竞赛赛果 · ' + cname, '课堂口令 ' + (currentClassroom.value?.code || '—') + ' ｜ 共 ' + teams.value.length + ' 支队伍') +
    '<table><thead><tr><th>排名</th><th>队名</th><th>队员</th><th>答对题数</th><th>备注</th></tr></thead><tbody>' + rows + '</tbody></table>' +
    '<p style="color:#6b7280;font-size:13px">计分规则：队员答对题数相加；排名按得分降序。</p>'
  printHtml('竞赛赛果', html)
}

onMounted(async () => {
  await loadClassrooms()
  if (currentId.value) {
    await Promise.all([loadTeams(), loadCandidates()])
  }
})
</script>

<style scoped>
.comp-page {
  padding: 16px;
}
.comp-hero {
  border-radius: 12px;
  border: 1px solid #e4edf8;
  background: linear-gradient(135deg, #ffffff 0%, #f4f9ff 100%);
}
.comp-hero :deep(.el-card__header) {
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
.hero-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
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
.summary-grid {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.summary-item {
  min-width: 88px;
  padding: 8px 14px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.86);
  border: 1px solid #e4edf8;
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.summary-label {
  font-size: 12px;
  color: #7d8da2;
}
.summary-value {
  font-size: 22px;
  font-weight: 700;
  color: #1c3f6e;
  line-height: 1.25;
  font-variant-numeric: tabular-nums;
}
.summary-value small {
  font-size: 12px;
  font-weight: 500;
  color: #7d8da2;
  margin-left: 3px;
}
.summary-item.is-accent {
  background: linear-gradient(135deg, #edf5ff, #f7fbff);
  border-color: #cfe2fb;
}
.summary-item.is-accent .summary-value {
  color: #1677ff;
}
.comp-body {
  display: grid;
  grid-template-columns: 360px minmax(0, 1fr);
  gap: 14px;
  margin-top: 14px;
  align-items: start;
}
.form-card {
  border-radius: 12px;
  position: sticky;
  top: 10px;
}
.form-card :deep(.el-card__header),
.table-card :deep(.el-card__header) {
  padding: 13px 18px;
  border-bottom: 1px solid #edf2f8;
}
.form-card :deep(.el-card__body) {
  padding: 16px 18px 14px;
}
.table-card {
  border-radius: 12px;
  min-width: 0;
}
.table-card :deep(.el-card__body) {
  padding: 14px 18px 16px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.card-heading {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-wrap: wrap;
  min-width: 0;
}
.card-title {
  font-size: 15px;
  font-weight: 700;
  color: #1b2d44;
}
.card-sub {
  font-size: 12px;
  color: #8b99ab;
}
.team-form :deep(.el-form-item) {
  margin-bottom: 15px;
}
.team-form :deep(.el-form-item__label) {
  padding-bottom: 4px;
  font-size: 13px;
  color: #4c5d72;
  font-weight: 600;
  line-height: 1.4;
}
.member-select {
  width: 100%;
}
.form-hint {
  width: 100%;
  display: flex;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 5px;
  font-size: 12px;
  line-height: 1.5;
  color: #8a98ab;
}
.hint-count {
  color: #1677ff;
  font-weight: 600;
  flex: none;
}
.form-actions {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}
.form-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
.form-note {
  display: flex;
  gap: 7px;
  align-items: flex-start;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed #e4ebf4;
  font-size: 12px;
  line-height: 1.65;
  color: #8a98ab;
}
.note-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #7cb6ff;
  flex: none;
  margin-top: 6px;
}
.table-legend {
  display: flex;
  gap: 12px;
  font-size: 12px;
  color: #7d8da2;
  flex: none;
}
.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}
.legend-dot.gold {
  background: #f0b429;
}
.legend-dot.blue {
  background: #409eff;
}
.team-table {
  border-radius: 8px;
}
.team-table :deep(th.el-table__cell) {
  background: #f6f9fd;
  color: #455a72;
  font-weight: 600;
}
.team-table :deep(.el-table__cell) {
  padding: 9px 0;
}
.team-table :deep(.el-button + .el-button) {
  margin-left: 4px;
}
.rank-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 26px;
  height: 26px;
  padding: 0 7px;
  border-radius: 8px;
  background: #eef4fc;
  color: #3b6fa8;
  font-weight: 700;
  font-size: 13px;
}
.rank-badge.is-first {
  background: linear-gradient(135deg, #ffe08a, #ffc94d);
  color: #7a4b00;
  box-shadow: 0 2px 6px rgba(240, 180, 41, 0.28);
}
.team-name-cell {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}
.team-name {
  font-weight: 600;
  color: #1e2f45;
}
.lead-tag {
  border: none;
}
.member-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}
.member-tag {
  background: #f3f8ff;
  border-color: #d9e8fb;
  color: #3d628c;
}
.score-num {
  font-size: 20px;
  font-weight: 700;
  color: #1f8a4c;
  font-variant-numeric: tabular-nums;
}
.score-unit {
  font-size: 12px;
  color: #7d8da2;
  margin-left: 2px;
}
.remark-text {
  color: #53657b;
  font-size: 13px;
}
.muted {
  color: #a0adbd;
}
.table-foot {
  margin-top: 10px;
  font-size: 12px;
  line-height: 1.6;
  color: #8b99ab;
}
.student-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.student-option-name {
  color: #24384f;
}
.student-option-meta {
  font-size: 12px;
  color: #93a1b3;
}
@media (max-width: 1180px) {
  .comp-body {
    grid-template-columns: 1fr;
  }
  .form-card {
    position: static;
  }
}
@media (max-width: 720px) {
  .comp-page {
    padding: 12px;
  }
  .class-select {
    width: 100%;
  }
  .summary-grid {
    width: 100%;
  }
  .summary-item {
    flex: 1;
  }
  .hero-sub {
    display: block;
    margin: 4px 0 0;
  }
}
</style>
