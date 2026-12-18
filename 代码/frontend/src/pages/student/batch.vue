<script setup>
import { onMounted, ref } from 'vue'
import { del, download, get, post, put } from '@/api/http'

const statusMap = { 0: '未开始', 1: '进行中', 2: '已结束', 3: '作废' }

const panel = ref('batch')
const classrooms = ref([])
const classId = ref('')
const questions = ref(null)
const selectedQuestions = ref([])
const name = ref('')
const start = ref('')
const duration = ref('0')
const creating = ref(false)
const sortBy = ref('id')
const batches = ref(null)
const statBatches = ref([])
const statBatch = ref('')
const reviewStatus = ref('')
const reviews = ref(null)
const reviewStatsText = ref('')
const stat = ref(null)

function showPanel(target) {
  panel.value = target
  if (target === 'review') loadReviews()
  if (target === 'stat') loadStat()
}

async function loadClasses() {
  try {
    const res = await get('/api/classroom/list')
    classrooms.value = res.data || []
    classId.value = classrooms.value.length ? String(classrooms.value[0].id) : ''
    loadQuestions()
  } catch {}
}

async function loadQuestions() {
  const cid = classId.value
  if (!cid) return
  try {
    const res = await get('/api/exercise/bank?classroomId=' + cid)
    questions.value = res.data || []
    selectedQuestions.value = []
  } catch {}
}

function selectedIds() {
  if (!questions.value) return []
  const chosen = new Set(selectedQuestions.value.map(String))
  return questions.value.filter((q) => chosen.has(String(q.id))).map((q) => Number(q.id))
}

async function createBatch() {
  const batchName = name.value.trim()
  if (!batchName) {
    window.alert('请填名称')
    return
  }
  if (creating.value) return
  const startValue = start.value
  creating.value = true
  try {
    await post('/api/batch', {
      classroomId: Number(classId.value),
      name: batchName,
      startTime: startValue ? startValue.replace('T', ' ') + ':00' : null,
      duration: Number(duration.value || 0),
      exerciseIds: selectedIds()
    })
    name.value = ''
    loadBatches()
    loadReviewStats()
  } catch {
  } finally {
    creating.value = false
  }
}

async function loadBatches(sort = sortBy.value) {
  try {
    const res = await get('/api/batch/list?sortBy=' + sort)
    const list = res.data || []
    batches.value = list
    if (!list.length) return
    statBatches.value = list
    statBatch.value = String(list[0].id)
  } catch {}
}

async function viewBatch(id) {
  try {
    const res = await get('/api/batch/' + id)
    const d = res.data
    window.alert('批次：' + d.batch.name + '\n共 ' + (d.questions || []).length + ' 题\n' + (d.questions || []).map((q, i) => (i + 1) + '. ' + q.title + ' [' + q.answer + ']').join('\n'))
  } catch {}
}

async function updateBatch(id, status) {
  try {
    await put('/api/batch/' + id, { status })
    loadBatches()
  } catch {}
}

async function delBatch(id) {
  if (!window.confirm('确定删除这个批次？未开始的批次才能删。')) return
  try {
    await del('/api/batch/' + id)
    loadBatches()
  } catch {}
}

async function pickBatch(id) {
  const ids = selectedIds()
  if (!ids.length) {
    window.alert('先在上面勾选题目')
    return
  }
  try {
    await post('/api/batch/' + id + '/items', { exerciseIds: ids })
    window.alert('题目已更新')
    loadBatches()
  } catch {}
}

async function exportBatch() {
  const id = statBatch.value
  if (!id) {
    window.alert('先选批次')
    return
  }
  try {
    await download('/api/batch/' + id + '/export', '批次-' + id + '.csv')
  } catch {}
}

async function loadReviews(status = reviewStatus.value) {
  try {
    const res = await get('/api/review/list?status=' + status)
    reviews.value = res.data || []
  } catch {}
}

async function review(id) {
  const score = window.prompt('改判分（留空不改）：', '')
  const comment = window.prompt('评语（留空不改）：', '')
  const req = {}
  if (score !== null && score !== '') req.teacherScore = Number(score)
  if (comment !== null && comment !== '') req.comment = comment
  try {
    await put('/api/review/' + id, req)
    loadReviews()
  } catch {}
}

async function loadReviewStats() {
  try {
    const res = await get('/api/review/stats')
    const d = res.data || {}
    reviewStatsText.value = '共 ' + d.total + ' 份，已批 ' + d.graded + '，正确率 ' + d.correctRate + '%'
  } catch {}
}

async function loadSimilar() {
  try {
    const res = await get('/api/review/similar')
    const list = res.data || []
    window.alert(list.length ? '相同答案集中：\n' + list.map((x) => x.key + ' × ' + x.count).join('\n') : '暂无雷同提示')
  } catch {}
}

async function loadStat(id = statBatch.value) {
  if (!id) return
  try {
    const res = await get('/api/batch/' + id + '/stats')
    stat.value = res.data || {}
  } catch {}
}

onMounted(() => {
  loadClasses()
  loadBatches()
  loadReviewStats()
})
</script>

<template>
  <div class="container">
    <h1 class="page-title">答题批次与批改</h1>

    <div style="margin-bottom:14px;">
      <button id="tabBatch" :class="panel === 'batch' ? 'btn btn-primary' : 'btn'" @click="showPanel('batch')">答题批次</button>
      <button id="tabReview" :class="panel === 'review' ? 'btn btn-primary' : 'btn'" @click="showPanel('review')">答卷批改</button>
      <button id="tabStat" :class="panel === 'stat' ? 'btn btn-primary' : 'btn'" @click="showPanel('stat')">统计</button>
    </div>

    <div id="batchPanel" v-show="panel === 'batch'">
      <div class="card">
        <h2>新建批次</h2>
        <div class="form-row"><label>课堂</label><select class="input" id="fClass" v-model="classId"><option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name || c.id }}</option></select></div>
        <div class="form-row"><label>名称</label><input class="input" id="fName" placeholder="如：第1次随堂测" v-model="name"></div>
        <div class="form-row"><label>开始时间</label><input class="input" id="fStart" type="datetime-local" v-model="start"></div>
        <div class="form-row"><label>限时(秒,0不限)</label><input class="input" id="fDuration" type="number" v-model="duration"></div>
        <div class="form-row"><label>选题</label><div id="fQuestions" style="flex:1">
          <template v-if="questions">
            <template v-if="questions.length">
              <label v-for="q in questions" :key="q.id" style="display:inline-block;margin:4px 10px 4px 0"><input type="checkbox" class="qid" :value="q.id" v-model="selectedQuestions"> {{ q.title }}</label>
            </template>
            <span v-else class="muted">该课堂暂无题目</span>
          </template>
        </div></div>
        <button class="btn btn-primary" id="btnCreate" :disabled="creating" @click="createBatch">{{ creating ? '创建中...' : '创建批次' }}</button>
      </div>
      <div class="card">
        <h2>批次列表 <button class="btn" @click="exportBatch">导出当前批次CSV</button></h2>
        <label>排序 <select class="input" id="sortBy" v-model="sortBy" @change="loadBatches($event.target.value)" style="width:auto">
          <option value="id">最新</option><option value="startTime">开始时间</option><option value="status">状态</option>
        </select></label>
        <div id="batchList">
          <template v-if="batches">
            <div v-if="!batches.length" class="notice">暂无批次</div>
            <table v-else class="table">
              <thead>
                <tr><th>名称</th><th>课堂</th><th>开始</th><th>限时</th><th>状态</th><th>操作</th></tr>
              </thead>
              <tbody>
                <tr v-for="b in batches" :key="b.id">
                  <td>{{ b.name }}</td>
                  <td>{{ b.classroomId }}</td>
                  <td>{{ b.startTime || '' }}</td>
                  <td>{{ b.duration }}s</td>
                  <td>{{ statusMap[b.status] || b.status }}</td>
                  <td><button class="btn" @click="viewBatch(b.id)">详情</button> <button class="btn" @click="updateBatch(b.id, 1)">开始</button> <button class="btn" @click="updateBatch(b.id, 2)">结束</button> <button class="btn" @click="delBatch(b.id)">删除</button> <button class="btn" @click="pickBatch(b.id)">改题</button></td>
                </tr>
              </tbody>
            </table>
          </template>
        </div>
      </div>
    </div>

    <div id="reviewPanel" v-show="panel === 'review'">
      <div class="card">
        <h2>答卷监控与批改</h2>
        <div class="form-row">
          <label>筛选</label>
          <select class="input" id="rStatus" v-model="reviewStatus" @change="loadReviews($event.target.value)" style="width:auto">
            <option value="">全部</option><option value="right">答对</option><option value="wrong">答错</option>
          </select>
          <button class="btn" @click="loadSimilar">雷同提示</button>
          <span id="statInline" class="muted">{{ reviewStatsText }}</span>
        </div>
        <div id="reviewList">
          <template v-if="reviews">
            <div v-if="!reviews.length" class="notice">暂无答卷</div>
            <table v-else class="table">
              <thead>
                <tr><th>学生</th><th>题目</th><th>选择</th><th>正确</th><th>批改分</th><th>评语</th><th>操作</th></tr>
              </thead>
              <tbody>
                <tr v-for="r in reviews" :key="r.id">
                  <td>{{ r.studentId }}</td>
                  <td>{{ r.title }}</td>
                  <td>{{ r.chooseOption }}</td>
                  <td>{{ r.correct ? '对' : '错' }}</td>
                  <td>{{ r.teacherScore == null ? '-' : r.teacherScore }}</td>
                  <td>{{ r.comment || '' }}</td>
                  <td><button class="btn" @click="review(r.id)">批改</button></td>
                </tr>
              </tbody>
            </table>
          </template>
        </div>
      </div>
    </div>

    <div id="statPanel" v-show="panel === 'stat'">
      <div class="card">
        <h2>答题统计</h2>
        <div class="form-row"><label>批次</label><select class="input" id="sBatch" v-model="statBatch" @change="loadStat($event.target.value)" style="width:auto"><option v-for="b in statBatches" :key="b.id" :value="String(b.id)">{{ b.name }}</option></select></div>
        <div id="statBox">
          <div v-if="stat" class="grid">
            <div class="card">参与人数<b>{{ stat.joinCount }}</b></div>
            <div class="card">答卷数<b>{{ stat.answerCount }}</b></div>
            <div class="card">平均分<b>{{ stat.avgScore }}</b></div>
            <div class="card">正确率<b>{{ stat.correctRate }}%</b></div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
