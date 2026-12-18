<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { get } from '@/api/http'

const route = useRoute()
const routeClassroomId = Array.isArray(route.query.classroomId)
  ? route.query.classroomId[0]
  : route.query.classroomId
const classroomId = routeClassroomId || localStorage.getItem('classroomId')

const exercises = ref([])
const current = ref(-1)
const userPicked = ref(false)
const autoRefresh = ref(true)
const themeLight = ref(false)
const isFullscreen = ref(false)
const questionReady = ref(false)
const classroomCode = ref('------')
const classroomName = ref('')
const correctRate = ref(0)
const checkinCount = ref(0)
const answerCount = ref(0)
const studentCount = ref(0)
const analysis = reactive({
  visible: false,
  title: '查看解析',
  question: '',
  answer: '',
  text: '',
  foot: ''
})

let timer = null

const activeIndex = computed(() => {
  const len = exercises.value.length
  if (!len) return -1
  if (current.value < 0 || current.value >= len) return len - 1
  return current.value
})

const activeExercise = computed(() => (activeIndex.value < 0 ? null : exercises.value[activeIndex.value]))

const questionIndexText = computed(() => {
  if (!exercises.value.length) return '暂无题目'
  return '第 ' + (activeIndex.value + 1) + ' / ' + exercises.value.length + ' 题'
})

const questionTitle = computed(() => {
  if (!questionReady.value) return ''
  if (!exercises.value.length) return '老师还没有发题'
  return activeExercise.value.title || ''
})

const optionRows = computed(() => {
  const ex = activeExercise.value
  if (!ex) return []
  const texts = ex.options && ex.options.length ? ex.options : ['A', 'B', 'C', 'D']
  const counts = ex.optionCount || {}
  const keys = ['A', 'B', 'C', 'D']
  let max = 0
  keys.forEach((k) => {
    max = Math.max(max, counts[k] || 0)
  })
  const rows = []
  keys.forEach((k, i) => {
    if (i >= texts.length) return
    const n = counts[k] || 0
    const w = max > 0 ? (n / max * 100) : 0
    rows.push({ key: k, text: texts[i], count: n, width: w + '%' })
  })
  return rows
})

const questionFoot = computed(() => {
  const ex = activeExercise.value
  if (!ex) return ''
  return '本题已答 ' + ex.total + ' 人，答对 ' + ex.correctCount + ' 人，正确率 ' + ex.correctRate + '%'
})

const prevDisabled = computed(() => questionReady.value && (!exercises.value.length || activeIndex.value === 0))
const nextDisabled = computed(() => questionReady.value && (!exercises.value.length || activeIndex.value === exercises.value.length - 1))
const analysisDisabled = computed(() => questionReady.value && !exercises.value.length)

function fullscreenElement() {
  return document.fullscreenElement || document.webkitFullscreenElement || document.msFullscreenElement
}

function exitFullscreen() {
  const fn = document.exitFullscreen || document.webkitExitFullscreen || document.msExitFullscreen
  if (!fn) return
  try {
    const p = fn.call(document)
    if (p && p.catch) p.catch(() => {})
  } catch (error) {
    return
  }
}

function syncFullBtn() {
  isFullscreen.value = !!fullscreenElement()
}

function toggleFullscreen() {
  if (fullscreenElement()) {
    exitFullscreen()
    return
  }
  const el = document.documentElement
  const fn = el.requestFullscreen || el.webkitRequestFullscreen || el.msRequestFullscreen
  if (!fn) {
    window.alert('当前浏览器不支持全屏，可按 F11')
    return
  }
  try {
    const p = fn.call(el)
    if (p && p.catch) {
      p.catch(() => {
        window.alert('当前预览窗口不允许网页全屏，请按 F11 或在新窗口打开')
      })
    }
  } catch (error) {
    window.alert('当前预览窗口不允许网页全屏，请按 F11 或在新窗口打开')
  }
}

function toggleTheme() {
  themeLight.value = !themeLight.value
}

function resetTimer() {
  if (timer) clearInterval(timer)
  timer = autoRefresh.value ? setInterval(load, 3000) : null
}

function toggleAutoRefresh() {
  autoRefresh.value = !autoRefresh.value
  resetTimer()
}

async function load() {
  if (!classroomId) {
    classroomCode.value = '未选课堂'
    return
  }
  try {
    const statsRes = await get('/api/screen/stats?classroomId=' + classroomId)
    if (statsRes.code !== 200) return
    const d = statsRes.data
    classroomCode.value = d.classroomCode || '------'
    classroomName.value = d.classroomName || ''
    correctRate.value = d.correctRate || 0
    checkinCount.value = d.checkinCount
    answerCount.value = d.answerCount
    studentCount.value = d.studentCount

    exercises.value = d.exercises || []
    if (current.value < 0 || current.value >= exercises.value.length) {
      current.value = exercises.value.length - 1
    }
    if (!userPicked.value) current.value = exercises.value.length - 1
    questionReady.value = true
  } catch (error) {
    return
  }
}

function openAnalysis() {
  if (!exercises.value.length) return
  const ex = activeExercise.value
  const texts = ex.options && ex.options.length ? ex.options : ['A', 'B', 'C', 'D']
  const right = ex.correctOption || ''
  const rightIndex = 'ABCD'.indexOf(right)
  const rightText = rightIndex >= 0 ? (texts[rightIndex] || '') : ''

  analysis.title = '第 ' + (activeIndex.value + 1) + ' 题 · 查看解析'
  analysis.question = ex.title || ''
  analysis.answer = right
    ? ('正确答案：' + right + (rightText ? '　' + rightText : ''))
    : '正确答案：（这道题没设置答案）'
  analysis.text = (ex.analysis && ex.analysis.trim()) ? ex.analysis : '老师未填写解析。'
  analysis.foot = '本题 ' + ex.total + ' 人作答，' + ex.correctCount + ' 人答对（' + ex.correctRate + '%）'
  analysis.visible = true
}

function closeAnalysis() {
  analysis.visible = false
}

function handleKeydown(e) {
  if (e.key === 'Escape') {
    if (fullscreenElement()) exitFullscreen()
    closeAnalysis()
  }
}

function prevQuestion() {
  if (current.value > 0) {
    current.value--
    userPicked.value = true
  }
}

function nextQuestion() {
  if (current.value < exercises.value.length - 1) {
    current.value++
    userPicked.value = true
  }
}

onMounted(() => {
  document.addEventListener('fullscreenchange', syncFullBtn)
  document.addEventListener('webkitfullscreenchange', syncFullBtn)
  document.addEventListener('keydown', handleKeydown)
  syncFullBtn()
  load()
  resetTimer()
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', syncFullBtn)
  document.removeEventListener('webkitfullscreenchange', syncFullBtn)
  document.removeEventListener('keydown', handleKeydown)
  if (timer) clearInterval(timer)
  timer = null
})
</script>

<template>
  <div class="screen-root" :class="{ 'theme-light': themeLight }">
    <div class="top">
      <div>
        <div class="cap">课堂口令</div>
        <div class="big" id="code">{{ classroomCode }}</div>
        <div class="name" id="className">{{ classroomName }}</div>
      </div>

      <div class="nums">
        <div><div class="num hi" id="rateNum">{{ correctRate }}%</div><div class="cap">正确率</div></div>
        <div><div class="num" id="checkinCount">{{ checkinCount }}</div><div class="cap">已签到</div></div>
        <div><div class="num" id="answerCount">{{ answerCount }}</div><div class="cap">已答题</div></div>
        <div><div class="num" id="studentCount">{{ studentCount }}</div><div class="cap">学生总数</div></div>
      </div>
    </div>

    <div class="tools">
      <button id="refreshBtn" :class="{ on: autoRefresh }" @click="toggleAutoRefresh">{{ autoRefresh ? '自动刷新：开' : '自动刷新：关' }}</button>
      <button id="themeBtn" @click="toggleTheme">{{ themeLight ? '切换深色' : '切换浅色' }}</button>
      <button id="fullBtn" @click="toggleFullscreen">{{ isFullscreen ? '退出全屏' : '全屏' }}</button>
    </div>

    <div class="question">
      <div class="qhead">
        <span class="qidx" id="qIndex">{{ questionIndexText }}</span>
        <span>
          <button id="analysisBtn" :disabled="analysisDisabled" @click="openAnalysis">查看解析</button> <button id="prev" :disabled="prevDisabled" @click="prevQuestion">上一题</button> <button id="next" :disabled="nextDisabled" @click="nextQuestion">下一题</button>
        </span>
      </div>
      <p class="qtitle" id="qTitle">{{ questionTitle }}</p>
      <div id="bars">
        <div v-for="row in optionRows" :key="row.key" class="row">
          <span class="op">{{ row.text }}</span>
          <div class="track"><div class="fill" :style="{ width: row.width }"></div></div>
          <span class="cnt">{{ row.count }} 人</span>
        </div>
      </div>
      <p class="qfoot" id="qFoot">{{ questionFoot }}</p>
    </div>

    <div class="mask" id="mask" :class="{ show: analysis.visible }" @click.self="closeAnalysis">
      <div class="panel">
        <div class="phead">
          <span id="pTitle">{{ analysis.title }}</span>
          <button class="close" id="pClose" @click="closeAnalysis">&times;</button>
        </div>
        <p class="pq" id="pQuestion">{{ analysis.question }}</p>
        <p class="pans" id="pAnswer">{{ analysis.answer }}</p>
        <div class="pline"></div>
        <p class="ptext" id="pText">{{ analysis.text }}</p>
        <p class="pfoot" id="pFoot">{{ analysis.foot }}</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
* {
  box-sizing: border-box;
}

.screen-root {
  margin: 0;
  min-height: 100vh;
  background: #123;
  color: #fff;
  padding: 24px 48px 30px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.screen-root.theme-light {
  background: #eef2f7;
  color: #17324d;
}

.screen-root.theme-light .cap {
  color: #5b7089;
}

.screen-root.theme-light .name {
  color: #33506d;
}

.screen-root.theme-light .qtitle {
  color: #17324d;
}

.screen-root.theme-light .row .op {
  color: #33506d;
}

.screen-root.theme-light .question {
  border-top-color: #b8c8da;
}

.screen-root.theme-light .qhead button {
  background: #dbe7f3;
  color: #17324d;
  border-color: #9fb8d2;
}

.screen-root.theme-light .qfoot {
  color: #5b7089;
}

.cap {
  font-size: 18px;
  color: #9fb3c8;
}

.top {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 40px;
}

.big {
  font-size: 68px;
  line-height: 1.1;
  color: #ffd54f;
  letter-spacing: 4px;
}

.name {
  font-size: 24px;
  color: #cfe3f5;
  margin-top: 6px;
}

.nums {
  display: flex;
  gap: 48px;
}

.nums .num {
  font-size: 44px;
  color: #4fc3f7;
  text-align: center;
}

.nums .num.hi {
  color: #ffd54f;
}

.nums .cap {
  margin-top: 4px;
  text-align: center;
}

.tools {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: -8px;
}

.tools button {
  font-size: 15px;
  padding: 5px 14px;
  cursor: pointer;
  background: #24405a;
  color: #fff;
  border: 1px solid #3d6b93;
  border-radius: 6px;
}

.tools button.on {
  background: #ffd54f;
  color: #1b2b3a;
  border-color: #ffd54f;
}

.question {
  border-top: 1px solid #2b4a68;
  padding-top: 16px;
}

.qhead {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.qidx {
  font-size: 22px;
  color: #ffd54f;
}

.qhead button {
  font-size: 17px;
  padding: 6px 18px;
  margin-left: 10px;
  cursor: pointer;
  background: #24405a;
  color: #fff;
  border: 1px solid #3d6b93;
  border-radius: 6px;
}

.qhead button:disabled {
  opacity: .35;
  cursor: not-allowed;
}

.qtitle {
  font-size: 28px;
  margin: 12px 0 16px;
}

.row {
  display: flex;
  align-items: center;
  gap: 16px;
  margin: 11px 0;
}

.row .op {
  width: 300px;
  font-size: 22px;
  color: #cfe3f5;
}

.row .track {
  flex: 1;
  height: 28px;
  background: #1d3550;
  border-radius: 4px;
  overflow: hidden;
}

.row .fill {
  height: 100%;
  background: #4fc3f7;
  width: 0;
  transition: width .3s;
}

.row .cnt {
  width: 90px;
  text-align: right;
  font-size: 22px;
  color: #fff;
}

.qfoot {
  margin-top: 14px;
  font-size: 19px;
  color: #9fb3c8;
}

.mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, .72);
  display: none;
  align-items: center;
  justify-content: center;
}

.mask.show {
  display: flex;
}

.panel {
  width: 880px;
  max-width: 90vw;
  max-height: 82vh;
  overflow-y: auto;
  background: #0f2233;
  border: 1px solid #3d6b93;
  border-radius: 12px;
  padding: 28px 36px 32px;
}

.phead {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.phead span {
  font-size: 20px;
  color: #ffd54f;
}

.phead .close {
  background: transparent;
  border: none;
  color: #9fb3c8;
  font-size: 30px;
  line-height: 1;
  cursor: pointer;
  padding: 0 4px;
}

.pq {
  font-size: 26px;
  margin: 18px 0 14px;
}

.pans {
  font-size: 24px;
  color: #4fc3f7;
  margin: 0 0 16px;
}

.pline {
  border-top: 1px solid #2b4a68;
  margin: 6px 0 16px;
}

.ptext {
  font-size: 21px;
  line-height: 1.75;
  color: #e6f0f8;
  white-space: pre-wrap;
  margin: 0;
}

.pfoot {
  font-size: 18px;
  color: #9fb3c8;
  margin-top: 22px;
}
</style>
