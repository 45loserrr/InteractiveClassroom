<script setup>
import { computed, onMounted, ref } from 'vue'
import { del, download, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const user = getLoginUser()

const classrooms = ref([])
const classroomState = ref('loading')
const classroomId = ref('')
const students = ref([])
const memberIds = ref([])

const teams = ref([])
const teamsLoaded = ref(false)
const teamsStatus = ref('请先选择课堂。')

const editId = ref('')
const teamName = ref('')
const remark = ref('')
const saving = ref(false)

const formTitle = computed(() => (editId.value ? '编辑队伍' : '新建队伍'))

async function loadClassrooms() {
  let res
  try {
    res = await get('/api/classroom/list', { teacherId: user.userId })
  } catch (error) {
    classroomState.value = 'empty'
    classroomId.value = ''
    return
  }
  if (!Array.isArray(res.data) || !res.data.length) {
    classroomState.value = 'empty'
    classroomId.value = ''
    return
  }
  classrooms.value = res.data
  classroomState.value = 'ready'
  classroomId.value = String(res.data[0].id)
  await loadStudents()
  loadTeams()
}

async function loadStudents() {
  let res
  try {
    res = await get('/api/admin/users', { role: 'student' })
  } catch (error) {
    students.value = []
    renderMemberOptions([])
    return
  }
  students.value = res.code === 200 && Array.isArray(res.data) ? res.data : []
  renderMemberOptions([])
}

function renderMemberOptions(selectedIds) {
  const ids = (selectedIds || []).map((id) => String(id))
  memberIds.value = students.value
    .filter((s) => ids.indexOf(String(s.id)) >= 0)
    .map((s) => s.id)
}

async function loadTeams() {
  const id = classroomId.value
  if (!id) {
    return
  }
  teamsStatus.value = '正在读取队伍…'
  let res
  try {
    res = await get('/api/screen/teams', { classroomId: id })
  } catch (error) {
    teamsStatus.value = error.message || '读取失败'
    return
  }
  const rows = res.data || []
  teamsStatus.value = '共 ' + rows.length + ' 支队伍。得分 = 队员答对题数之和。'
  teams.value = rows
  teamsLoaded.value = true
}

async function startEdit(id) {
  let res
  try {
    res = await get('/api/screen/teams', { classroomId: classroomId.value })
  } catch (error) {
    return
  }
  const list = Array.isArray(res.data) ? res.data : []
  const team = list.find((item) => String(item.id) === String(id))
  if (!team) {
    return
  }
  editId.value = team.id
  teamName.value = team.name || ''
  remark.value = team.remark || ''
  renderMemberOptions(team.memberIds || [])
  window.scrollTo(0, 0)
}

function resetForm() {
  editId.value = ''
  teamName.value = ''
  remark.value = ''
  renderMemberOptions([])
}

async function saveTeam() {
  const classId = classroomId.value
  if (!classId) {
    window.alert('请先选择课堂')
    return
  }
  const name = teamName.value.trim()
  if (!name) {
    window.alert('请填队名')
    return
  }
  const ids = memberIds.value.map((id) => Number(id)).filter(Boolean)
  const editing = editId.value
  const body = {
    classroomId: Number(classId),
    name: name,
    memberIds: ids,
    remark: remark.value.trim()
  }
  saving.value = true
  try {
    if (editing) {
      await put('/api/screen/team/' + editing, body)
    } else {
      await post('/api/screen/team', body)
    }
  } catch (error) {
    saving.value = false
    return
  }
  saving.value = false
  resetForm()
  loadTeams()
}

async function deleteTeam(id) {
  if (!window.confirm('确定删除这支队伍吗？')) {
    return
  }
  try {
    await del('/api/screen/team/' + id)
  } catch (error) {
    return
  }
  loadTeams()
}

function onClassroomChange(event) {
  classroomId.value = event.target.value
  resetForm()
  loadTeams()
}

function exportTeams() {
  const id = classroomId.value
  if (!id) {
    window.alert('请先选择课堂')
    return
  }
  download('/api/screen/competition/export?classroomId=' + id, 'competition.csv').catch(() => {})
}

onMounted(loadClassrooms)
</script>

<template>
  <div class="container">
    <h1>学科竞赛与组队</h1>

    <div class="card no-print">
      <div class="row-flex">
        <label for="classroomSelect">选择课堂</label>
        <select class="input" id="classroomSelect" style="max-width:280px;" :value="classroomId" @change="onClassroomChange">
          <option v-if="classroomState === 'loading'" value="">读取中…</option>
          <option v-else-if="classroomState === 'empty'" value="">没有课堂，先去建课</option>
          <template v-else>
            <option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name }}（口令 {{ c.code }}）</option>
          </template>
        </select>
        <button class="btn" id="refreshBtn" @click="loadTeams()">刷新</button>
        <button class="btn" id="exportBtn" @click="exportTeams()">导出赛果 CSV</button>
      </div>
    </div>

    <div class="card no-print">
      <h2 id="formTitle">{{ formTitle }}</h2>
      <input type="hidden" id="editId" :value="editId">
      <div class="form-row">
        <label for="teamName">队名</label>
        <input class="input" id="teamName" placeholder="例如：闪电队" style="max-width:320px;" v-model="teamName">
      </div>
      <div class="form-row">
        <label>队员（按住 Ctrl 可多选；不选也可以）</label>
        <select class="input" id="memberSelect" multiple size="5" style="max-width:420px;" v-model="memberIds">
          <option v-if="!students.length" disabled>（没有可挑选的学生，先让学生注册）</option>
          <template v-else>
            <option v-for="s in students" :key="s.id" :value="s.id">{{ s.realName || s.username }}（{{ s.username }}）</option>
          </template>
        </select>
      </div>
      <div class="form-row">
        <label for="remark">备注（选填）</label>
        <input class="input" id="remark" style="max-width:420px;" v-model="remark">
      </div>
      <button class="btn btn-primary" id="saveBtn" :disabled="saving" @click="saveTeam()">保存队伍</button>
      <button class="btn" id="cancelBtn" :hidden="!editId" @click="resetForm()">取消编辑</button>
    </div>

    <div id="status" class="notice">{{ teamsStatus }}</div>

    <div class="card">
      <h2>队伍列表与得分排名</h2>
      <div class="table-scroll">
        <table class="table">
          <thead><tr><th>排名</th><th>队名</th><th>队员</th><th>答对题数</th><th>备注</th><th class="no-print">操作</th></tr></thead>
          <tbody id="teamRows">
          <template v-if="teams.length">
            <tr v-for="t in teams" :key="t.id">
              <td><span class="rank-badge" :class="{ 'rank-1': t.rank === 1 }">{{ t.rank }}</span></td>
              <td>{{ t.name }}</td>
              <td>{{ t.memberNamesText || '（无队员）' }}</td>
              <td class="score">{{ t.score }}</td>
              <td>{{ t.remark || '' }}</td>
              <td class="no-print">
                <button class="btn" @click="startEdit(t.id)">编辑</button>
                <button class="btn" @click="deleteTeam(t.id)">删除</button>
              </td>
            </tr>
          </template>
          <tr v-else><td colspan="6">{{ teamsLoaded ? '还没有队伍，先在上面建一队' : '暂无数据' }}</td></tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.row-flex { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.member-box { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 6px; }
.member-box label { display: inline-flex; align-items: center; gap: 4px; font-weight: normal; }
.rank-badge { display: inline-block; min-width: 24px; padding: 2px 6px; border-radius: 4px; background: #e8f0fe; color: #1a73e8; font-weight: 700; }
.rank-1 { background: #ffd54f; color: #7a5b00; }
.score { font-size: 18px; font-weight: 700; color: #2e7d32; }
.table-scroll { overflow-x: auto; }
@media print {
  :global(.navbar), .no-print { display: none !important; }
  :global(body) { background: #fff; }
  .container { margin: 0; max-width: none; }
}
</style>
