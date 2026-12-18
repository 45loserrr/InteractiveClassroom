<script setup>
import { computed, onMounted, ref } from 'vue'
import { del, download, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const user = getLoginUser()
const EMOJI_KEYS = ['happy', 'calm', 'confused', 'tired']
const LABEL = { happy: '😊 开心', calm: '😌 平静', confused: '🤔 困惑', tired: '😪 疲惫' }
const COLOR = { happy: '#4caf50', calm: '#1a73e8', confused: '#ff9800', tired: '#e91e63' }

const classrooms = ref([])
const classroomId = ref('')
const classroomPlaceholder = ref('读取中…')
const batches = ref([])
const batchesLoaded = ref(false)
const status = ref('请先选择课堂。')
const editId = ref(null)
const question = ref('你现在的心情怎么样？')
const selectedEmojis = ref([...EMOJI_KEYS])
const duration = ref('60')
const starting = ref(false)
const detailVisible = ref(false)
const detail = ref(null)

const formTitle = computed(() => (editId.value != null ? '修改采集（保存后延长所选秒数）' : '发起心情采集'))
const startLabel = computed(() => (editId.value != null ? '保存修改' : '发起采集'))
const detailRows = computed(() => (detail.value && Array.isArray(detail.value.rows) ? detail.value.rows : []))
const detailTitle = computed(() => (detail.value ? '表情分布 · ' + (detail.value.question || '') : '表情分布与时间点详情'))

const detailBars = computed(() => {
  const counts = {}
  detailRows.value.forEach(row => {
    counts[row.moodType] = (counts[row.moodType] || 0) + 1
  })
  const max = Math.max.apply(null, EMOJI_KEYS.map(key => counts[key] || 0))
  return EMOJI_KEYS.map(key => {
    const count = counts[key] || 0
    return {
      key,
      name: LABEL[key],
      color: COLOR[key],
      width: max > 0 ? Math.round(count / max * 100) : 0,
      count
    }
  })
})

function moodCount(batch, key) {
  return (batch.counts || {})[key] || 0
}

function stateText(batch) {
  return Number(batch.status) === 1 ? '进行中' : '已结束'
}

function moodLabel(row) {
  return LABEL[row.moodType] || row.moodLabel
}

async function loadClassrooms() {
  let result
  try {
    result = await get('/api/classroom/list?teacherId=' + user.userId)
  } catch (error) {
    classrooms.value = []
    classroomPlaceholder.value = '没有课堂，先去建课'
    return
  }
  if (result.code !== 200 || !Array.isArray(result.data) || !result.data.length) {
    classrooms.value = []
    classroomPlaceholder.value = '没有课堂，先去建课'
    return
  }
  classrooms.value = result.data
  classroomId.value = String(result.data[0].id)
  loadBatches()
}

async function loadBatches() {
  const id = classroomId.value
  if (!id) return
  status.value = '正在读取…'
  let result
  try {
    result = await get('/api/mood/batches?classroomId=' + id)
  } catch (error) {
    status.value = error.message || '读取失败'
    return
  }
  if (result.code !== 200) {
    status.value = result.msg || '读取失败'
    return
  }
  const list = Array.isArray(result.data) ? result.data : []
  status.value = '共 ' + list.length + ' 次采集。评估结果请以匿名明细为准。'
  batches.value = list
  batchesLoaded.value = true
}

function resetForm() {
  editId.value = null
  question.value = '你现在的心情怎么样？'
  selectedEmojis.value = [...EMOJI_KEYS]
  duration.value = '60'
}

function handleClassroomChange() {
  resetForm()
  loadBatches()
}

async function startBatch() {
  if (starting.value) return
  const id = classroomId.value
  if (!id) {
    alert('请先选择课堂')
    return
  }
  const types = EMOJI_KEYS.filter(key => selectedEmojis.value.includes(key))
  if (!types.length) {
    alert('至少选一种表情')
    return
  }
  const editingId = editId.value
  const body = editingId != null
    ? { question: question.value.trim(), emojis: types, addSec: Number(duration.value) || 60 }
    : { classroomId: Number(id), question: question.value.trim(), emojis: types, durationSec: Number(duration.value) || 60 }
  starting.value = true
  try {
    if (editingId != null) {
      await put('/api/mood/batch/' + editingId, body)
    } else {
      await post('/api/mood/batch', body)
    }
  } catch (error) {
    return
  } finally {
    starting.value = false
  }
  resetForm()
  loadBatches()
}

function toggleEmoji(key, checked) {
  const current = new Set(selectedEmojis.value)
  if (checked) current.add(key)
  else current.delete(key)
  selectedEmojis.value = EMOJI_KEYS.filter(item => current.has(item))
}

function startEdit(batchId) {
  const batch = batches.value.find(item => String(item.id) === String(batchId))
  if (!batch) return
  editId.value = String(batch.id)
  question.value = batch.question || ''
  const allowed = batch.emojis || []
  selectedEmojis.value = EMOJI_KEYS.filter(key => allowed.includes(key))
  duration.value = '60'
  window.scrollTo(0, 0)
}

async function loadDetail(batchId) {
  let result
  try {
    result = await get('/api/mood/detail?batchId=' + batchId)
  } catch (error) {
    return
  }
  if (result.code !== 200) return
  detail.value = result.data
  detailVisible.value = true
}

async function removeBatch(batchId) {
  if (!confirm('确定删除这次采集及其全部匿名记录吗？')) return
  try {
    await del('/api/mood/batch/' + batchId)
  } catch (error) {
    return
  }
  loadBatches()
}

async function exportDetail() {
  const id = classroomId.value
  if (!id) {
    alert('请先选择课堂')
    return
  }
  try {
    await download('/api/mood/export?classroomId=' + id, 'mood.csv')
  } catch (error) {
    return
  }
}

onMounted(loadClassrooms)
</script>

<template>
  <div class="container">
    <h1>课堂心情反馈</h1>

    <div class="card no-print">
      <div class="row-flex" style="display:flex; gap:10px; align-items:center; flex-wrap:wrap;">
        <label for="classroomSelect">选择课堂</label>
        <select class="input" id="classroomSelect" style="max-width:280px;" v-model="classroomId" @change="handleClassroomChange">
          <option v-if="!classrooms.length" value="">{{ classroomPlaceholder }}</option>
          <option v-for="item in classrooms" :key="item.id" :value="String(item.id)">{{ item.name + '（口令 ' + item.code + '）' }}</option>
        </select>
        <button class="btn" id="refreshBtn" @click="loadBatches">刷新</button>
        <button class="btn" id="exportBtn" @click="exportDetail">导出匿名明细 CSV</button>
      </div>
    </div>

    <div class="card no-print">
      <h2 id="formTitle">{{ formTitle }}</h2>
      <input type="hidden" id="editId" :value="editId ?? ''">
      <div class="form-row">
        <label for="question">采集问题</label>
        <input class="input" id="question" v-model="question" style="max-width:420px;">
      </div>
      <div class="form-row">
        <label>可选表情</label>
        <div class="emoji-line">
          <label v-for="key in EMOJI_KEYS" :key="key"><input type="checkbox" class="emoji" :value="key" :checked="selectedEmojis.includes(key)" @change="toggleEmoji(key, $event.target.checked)"> {{ LABEL[key] }}</label>
        </div>
      </div>
      <div class="form-row">
        <label for="duration">限时（秒，10~3600）</label>
        <input class="input" id="duration" type="number" min="10" max="3600" v-model="duration" style="max-width:160px;">
      </div>
      <button class="btn btn-primary" id="startBtn" :disabled="starting" @click="startBatch">{{ startLabel }}</button>
      <button class="btn" id="cancelBtn" :hidden="editId == null" @click="resetForm">取消编辑</button>
    </div>

    <div id="status" class="notice">{{ status }}</div>

    <div class="card">
      <h2>采集批次与情绪分布</h2>
      <div class="table-scroll">
        <table class="table">
          <thead><tr><th>开始时间</th><th>问题</th><th>开心</th><th>平静</th><th>困惑</th><th>疲惫</th><th>总数</th><th>状态</th><th class="no-print">操作</th></tr></thead>
          <tbody id="batchRows">
            <template v-if="batches.length">
              <tr v-for="b in batches" :key="b.id">
                <td>{{ b.startTime }}</td><td>{{ b.question }}</td>
                <td>{{ moodCount(b, 'happy') }}</td><td>{{ moodCount(b, 'calm') }}</td><td>{{ moodCount(b, 'confused') }}</td><td>{{ moodCount(b, 'tired') }}</td>
                <td>{{ b.total }}</td><td>{{ stateText(b) }}</td>
                <td class="no-print"><button class="btn" :data-detail="b.id" @click="loadDetail(b.id)">查看表情墙</button> <button class="btn" :data-edit="b.id" @click="startEdit(b.id)">改</button> <button class="btn" :data-del="b.id" @click="removeBatch(b.id)">删</button></td>
              </tr>
            </template>
            <tr v-else><td colspan="9">{{ batchesLoaded ? '还没有心情采集，先在上面发起一次' : '暂无采集记录' }}</td></tr>
          </tbody>
        </table>
      </div>
      <div id="detail" :hidden="!detailVisible">
        <h3 id="detailTitle">{{ detailTitle }}</h3>
        <div id="detailBars">
          <div v-for="bar in detailBars" :key="bar.key" class="bar-row"><span class="name">{{ bar.name }}</span><span class="track"><span class="fill" :style="{ width: bar.width + '%', background: bar.color }"></span></span><span class="val">{{ bar.count }} 条</span></div>
        </div>
        <h3>表情墙（匿名理由）</h3>
        <div class="wall" id="detailWall">
          <template v-if="detailRows.length">
            <div v-for="(row, index) in detailRows" :key="index" class="wall-item"><div>{{ moodLabel(row) }}</div><div v-if="row.reason">{{ row.reason }}</div><div class="t">{{ row.time }} · 匿名</div></div>
          </template>
          <p v-else class="muted">还没有提交</p>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.emoji-line { display: flex; gap: 12px; flex-wrap: wrap; margin-top: 6px; }
.emoji-line label { display: inline-flex; align-items: center; gap: 4px; font-weight: normal; }
.bar-row { display: flex; align-items: center; gap: 10px; margin: 8px 0; }
.bar-row .name { width: 60px; flex: none; }
.bar-row .track { flex: 1; height: 18px; background: #eef1f5; border-radius: 4px; }
.bar-row .fill { height: 100%; border-radius: 4px; }
.bar-row .val { width: 130px; flex: none; text-align: right; color: #555; }
.table-scroll { overflow-x: auto; }
.wall { display: flex; flex-wrap: wrap; gap: 10px; }
.wall-item { border: 1px solid #ddd; border-radius: 6px; padding: 8px 12px; background: #fafafa; max-width: 260px; }
.wall-item .t { color: #888; font-size: 12px; }
@media print {
  :global(.navbar), .no-print { display: none !important; }
  :global(body) { background: #fff; }
  .container { margin: 0; max-width: none; }
}
</style>
