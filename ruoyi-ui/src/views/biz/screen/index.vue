<template>
  <div class="screen-page" :class="theme === 'light' ? 'theme-light' : 'theme-dark'">
    <header class="screen-top">
      <div class="brand">
        <div class="eyebrow"><span class="live-dot"></span>移动互动课堂 · 课堂大屏</div>
        <div class="code-row">
          <span class="cap">课堂口令</span>
          <span class="big-code">{{ displayCode }}</span>
        </div>
        <div class="class-line">
          <span class="class-name">{{ classroomName || '未选择课堂' }}</span>
          <span v-if="loaded && exercises.length" class="class-meta">共 {{ exercises.length }} 题</span>
        </div>
      </div>
      <div class="stat-list">
        <div v-for="s in statCards" :key="s.label" class="stat-card" :class="{ 'is-hi': s.hi }">
          <div class="stat-value">{{ s.value }}</div>
          <div class="stat-label">{{ s.label }}</div>
          <div class="stat-sub">{{ s.sub }}</div>
        </div>
      </div>
    </header>

    <div class="tools-bar">
      <div class="tools-left">
        <el-select
          v-model="currentId"
          class="class-select"
          placeholder="选择课堂"
          :loading="classLoading"
          :teleported="false"
          @change="onClassroomChange"
        >
          <el-option
            v-for="c in classrooms"
            :key="c.id"
            :label="c.name + '（口令 ' + (c.code || '—') + '）'"
            :value="c.id"
          />
        </el-select>
        <span class="updated" :class="{ 'is-error': !!errorText || !!listError }">
          <span v-if="!errorText && !listError" class="pulse-dot" :class="{ off: !autoRefresh }"></span>
          {{ refreshHint }}
        </span>
      </div>
      <div class="tools-right">
        <el-button class="tool-btn" :class="{ 'is-on': autoRefresh }" :icon="Timer" @click="toggleAutoRefresh">
          自动刷新：{{ autoRefresh ? '开' : '关' }}
        </el-button>
        <el-button class="tool-btn" :icon="theme === 'dark' ? Sunny : Moon" @click="toggleTheme">
          切换{{ theme === 'dark' ? '浅色' : '深色' }}
        </el-button>
        <el-button class="tool-btn" :icon="isFullscreen ? Close : FullScreen" @click="toggleFullscreen">
          {{ isFullscreen ? '退出全屏' : '全屏' }}
        </el-button>
        <el-button class="tool-btn" :icon="Refresh" :loading="loading" :disabled="!currentId" @click="refreshNow">
          立即刷新
        </el-button>
      </div>
    </div>

    <main class="question-panel">
      <template v-if="currentExercise">
        <div class="q-head">
          <div class="q-index">
            <span class="q-no">第 {{ current + 1 }} 题</span>
            <span class="q-total">/ 共 {{ exercises.length }} 题</span>
          </div>
          <div class="q-actions">
            <el-button class="q-btn analysis-btn" :icon="View" @click="openAnalysis">查看解析</el-button>
            <el-button class="q-btn" :icon="ArrowLeft" :disabled="!canPrev" @click="prevQuestion">上一题</el-button>
            <el-button class="q-btn" :icon="ArrowRight" :disabled="!canNext" @click="nextQuestion">下一题</el-button>
          </div>
        </div>

        <h2 class="q-title">{{ currentExercise.title || '未命名题目' }}</h2>

        <div class="q-meta">
          <div class="meta-chips">
            <span class="meta-chip">已答 <b>{{ currentTotal }}</b> 人</span>
            <span class="meta-chip">答对 <b>{{ currentCorrect }}</b> 人</span>
            <span class="meta-chip is-rate">正确率 <b>{{ currentRate }}%</b></span>
          </div>
          <span class="meta-hint">
            {{ userPicked ? '已手动切题，自动刷新时保持当前题' : '默认跟随最新一题；手动切题后可固定查看' }}
          </span>
        </div>

        <div v-if="optionRows.length" class="option-bars">
          <div
            v-for="o in optionRows"
            :key="o.key"
            class="option-row"
            :class="{ 'is-correct': analysisOpen && o.key === correctKey }"
          >
            <div class="option-label">
              <span class="option-key">{{ o.key }}</span>
              <span class="option-text">{{ o.body }}</span>
            </div>
            <div class="option-track">
              <div class="option-fill" :style="{ width: o.width + '%' }"></div>
            </div>
            <div class="option-count">
              <b>{{ o.count }}</b><span>人 · {{ o.percent }}%</span>
            </div>
          </div>
        </div>
        <div v-else class="option-empty">该题暂无选项分布数据</div>

        <div class="q-foot">
          <span>
            <el-icon><InfoFilled /></el-icon>
            {{ analysisOpen ? '正确答案已高亮显示，可结合解析讲解。' : '正确答案与解析已隐藏，讲解时点击「查看解析」。' }}
          </span>
          <span>本题已答 {{ currentTotal }} 人，答对 {{ currentCorrect }} 人，正确率 {{ currentRate }}%</span>
        </div>
      </template>

      <div v-else class="q-empty">
        <div class="empty-icon"><el-icon><Reading /></el-icon></div>
        <p class="empty-title">{{ emptyTitle }}</p>
        <p class="empty-desc">{{ emptyDesc }}</p>
        <el-button
          v-if="!loading && !classLoading && (errorText || listError)"
          class="tool-btn"
          :icon="Refresh"
          @click="retryAll"
        >
          重新加载
        </el-button>
      </div>
    </main>

    <Transition name="fade">
      <div v-if="analysisOpen" class="analysis-mask" @click.self="closeAnalysis">
        <div class="analysis-panel" role="dialog" aria-modal="true" aria-labelledby="analysis-title">
          <div class="analysis-head">
            <div>
              <div class="analysis-eyebrow">答案解析</div>
              <h3 id="analysis-title" class="analysis-title">第 {{ current + 1 }} 题 · 查看解析</h3>
            </div>
            <button type="button" class="analysis-close" aria-label="关闭解析" @click="closeAnalysis">
              <el-icon><Close /></el-icon>
            </button>
          </div>
          <p class="analysis-question">{{ currentExercise?.title || '' }}</p>
          <div class="analysis-answer">
            <span class="answer-label">正确答案</span>
            <template v-if="correctKey">
              <span class="answer-key">{{ correctKey }}</span>
              <span v-if="correctText" class="answer-text">{{ correctText }}</span>
            </template>
            <span v-else class="answer-none">（这道题未设置答案）</span>
          </div>
          <div class="analysis-divider"></div>
          <div class="analysis-label">题目解析</div>
          <p class="analysis-text">{{ analysisText }}</p>
          <div class="analysis-foot">
            <span>本题 {{ currentTotal }} 人作答，{{ currentCorrect }} 人答对（{{ currentRate }}%）</span>
            <span>按 Esc 或点击空白处关闭</span>
          </div>
        </div>
      </div>
    </Transition>
  </div>
</template>

<script setup>
import { computed, onActivated, onDeactivated, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowLeft,
  ArrowRight,
  Close,
  FullScreen,
  InfoFilled,
  Moon,
  Reading,
  Refresh,
  Sunny,
  Timer,
  View
} from '@element-plus/icons-vue'
import { bizGet, getClassroomId, setCurrentClassroom } from '@/utils/biz'

const AUTO_REFRESH_MS = 3000

const route = useRoute()
const router = useRouter()

/* ------------------------------ 课堂 ------------------------------ */
const classrooms = ref([])
const classLoading = ref(false)
const listError = ref('')
const currentId = ref(resolveInitialClassroomId())
const currentClassroom = computed(() => classrooms.value.find(c => Number(c.id) === Number(currentId.value)) || null)

function resolveInitialClassroomId() {
  const raw = Array.isArray(route.query.classroomId) ? route.query.classroomId[0] : route.query.classroomId
  const fromUrl = Number(raw)
  if (raw != null && raw !== '' && Number.isFinite(fromUrl) && fromUrl > 0) return fromUrl
  return getClassroomId()
}

/* ------------------------------ 大屏数据 ------------------------------ */
const stats = ref({})
const exercises = ref([])
const current = ref(-1)
const userPicked = ref(false)
const loaded = ref(false)
const loading = ref(false)
const errorText = ref('')
const lastUpdated = ref('')
const autoRefresh = ref(true)
const theme = ref('dark')
const analysisOpen = ref(false)
const isFullscreen = ref(false)

let timer = null
let requestSeq = 0
let inFlight = false

const num = (v) => {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}
const clamp = (n, min, max) => Math.min(max, Math.max(min, n))

const displayCode = computed(() => stats.value.classroomCode || currentClassroom.value?.code || '------')
const classroomName = computed(() => stats.value.classroomName || currentClassroom.value?.name || '')

const currentExercise = computed(() => exercises.value[current.value] || null)
const currentTotal = computed(() => num(currentExercise.value?.total))
const currentCorrect = computed(() => num(currentExercise.value?.correctCount))
const currentRate = computed(() => rateOf(currentExercise.value))
const correctKey = computed(() => String(currentExercise.value?.correctOption || '').trim().toUpperCase())
const analysisText = computed(() => String(currentExercise.value?.analysis || '').trim() || '老师未填写解析。')
const canPrev = computed(() => current.value > 0)
const canNext = computed(() => current.value >= 0 && current.value < exercises.value.length - 1)

const statCards = computed(() => {
  const s = stats.value || {}
  return [
    { label: '正确率', value: displayRate(s.correctRate) + '%', sub: '答对 ' + num(s.correctCount) + ' 次', hi: true },
    { label: '已签到', value: num(s.checkinCount), sub: '签到记录数', hi: false },
    { label: '已答题', value: num(s.answerCount), sub: '答题记录数', hi: false },
    { label: '学生总数', value: num(s.studentCount), sub: '系统学生账号', hi: false }
  ]
})

function displayRate(value) {
  if (value === null || value === undefined || value === '') return 0
  return clamp(Math.round(Number(value) || 0), 0, 100)
}

function rateOf(ex) {
  if (!ex) return 0
  if (ex.correctRate !== null && ex.correctRate !== undefined && ex.correctRate !== '') {
    return clamp(Math.round(Number(ex.correctRate) || 0), 0, 100)
  }
  const total = num(ex.total)
  return total > 0 ? Math.round(num(ex.correctCount) * 100 / total) : 0
}

function countFor(counts, key) {
  if (!counts || typeof counts !== 'object') return 0
  if (counts[key] != null) return num(counts[key])
  if (counts[key.toLowerCase()] != null) return num(counts[key.toLowerCase()])
  return 0
}

/** 选项文本形如 "A.80"；展示时拆成字母徽标 + 选项正文，避免出现 "A  A.80" 的重复 */
function optionBody(text, key) {
  const raw = String(text == null ? '' : text)
  const body = raw.trim()
  if (!body) return ''
  const escapedKey = key.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  const withPunctuation = new RegExp('^\\s*' + escapedKey + '\\s*[.、:：)）]\\s*', 'i')
  const stripped = body.replace(withPunctuation, '')
  if (stripped !== body && stripped) return stripped
  const withSpace = new RegExp('^\\s*' + escapedKey + '\\s+', 'i')
  const stripped2 = body.replace(withSpace, '')
  if (stripped2 !== body && stripped2) return stripped2
  return body
}

const optionRows = computed(() => {
  const ex = currentExercise.value
  if (!ex) return []
  const texts = Array.isArray(ex.options) && ex.options.length
    ? ex.options.map(t => String(t == null ? '' : t))
    : ['A', 'B', 'C', 'D']
  const counts = ex.optionCount && typeof ex.optionCount === 'object' ? ex.optionCount : {}
  const keys = texts.map((_, i) => String.fromCharCode(65 + i))
  const values = keys.map(k => countFor(counts, k))
  const max = Math.max(0, ...values)
  const sum = values.reduce((a, b) => a + b, 0)
  return texts.map((text, i) => {
    const key = keys[i]
    const count = values[i]
    return {
      key,
      body: optionBody(text, key),
      count,
      width: max > 0 ? Math.round(count / max * 100) : 0,
      percent: sum > 0 ? Math.round(count / sum * 100) : 0
    }
  })
})

const correctText = computed(() => {
  const row = optionRows.value.find(r => r.key === correctKey.value)
  return row ? row.body : ''
})

const refreshHint = computed(() => {
  if (errorText.value) return errorText.value
  if (listError.value && !currentId.value) return listError.value
  if (loading.value && !loaded.value) return '正在读取课堂数据…'
  if (!currentId.value) return classLoading.value ? '正在读取课堂…' : '暂无可用课堂'
  if (!lastUpdated.value) return '等待数据…'
  return '更新于 ' + lastUpdated.value + (autoRefresh.value ? ' · 每 3 秒自动刷新' : ' · 自动刷新已关闭')
})

const emptyTitle = computed(() => {
  if (classLoading.value) return '正在读取课堂…'
  if (!currentId.value) return listError.value ? '课堂列表读取失败' : '暂无可用课堂'
  if (errorText.value && !loaded.value) return '统计数据暂时无法读取'
  if (loading.value && !loaded.value) return '正在读取课堂数据…'
  return '老师还没有发题'
})

const emptyDesc = computed(() => {
  if (!currentId.value) {
    return listError.value || '请先到「建课与课堂」创建课堂后再进入大屏。'
  }
  if (errorText.value && !loaded.value) return errorText.value
  if (loading.value && !loaded.value) return '正在汇总本课堂的签到、答题与题目数据…'
  return '本课堂暂未发布题目；发布后大屏会自动展示题目、选项分布与正确率。'
})

function applyStats(data) {
  const d = data || {}
  stats.value = d
  const list = Array.isArray(d.exercises)
    ? d.exercises
    : (Array.isArray(d.questions) ? d.questions : [])
  exercises.value = list
  if (!list.length) {
    current.value = -1
  } else if (!userPicked.value) {
    // 旧大屏默认跟随最后一题（最新发布的题）
    current.value = list.length - 1
  } else if (current.value < 0 || current.value >= list.length) {
    current.value = list.length - 1
  }
  if (analysisOpen.value && !currentExercise.value) analysisOpen.value = false
}

function resetForClassroom() {
  requestSeq++
  inFlight = false
  loading.value = false
  stats.value = {}
  exercises.value = []
  current.value = -1
  userPicked.value = false
  loaded.value = false
  errorText.value = ''
  lastUpdated.value = ''
  analysisOpen.value = false
}

function pad2(n) {
  return String(n).padStart(2, '0')
}

function nowText() {
  const d = new Date()
  return pad2(d.getHours()) + ':' + pad2(d.getMinutes()) + ':' + pad2(d.getSeconds())
}

/* ------------------------------ 请求 ------------------------------ */
function syncUrl(id) {
  if (!id || Number(route.query.classroomId) === Number(id)) return
  const query = { ...route.query, classroomId: String(id) }
  router.replace({ path: route.path, query }).catch(() => {})
}

async function loadClassrooms() {
  classLoading.value = true
  listError.value = ''
  try {
    const res = await bizGet('classroom/list')
    if (res && res.code === 200 && Array.isArray(res.data)) {
      classrooms.value = res.data
      if (!classrooms.value.length) {
        currentId.value = null
        return
      }
      const rawQ = Array.isArray(route.query.classroomId) ? route.query.classroomId[0] : route.query.classroomId
      const fromUrl = Number(rawQ)
      const hasValidUrl = rawQ != null && rawQ !== '' && Number.isFinite(fromUrl) && fromUrl > 0
      let row = hasValidUrl ? classrooms.value.find(c => Number(c.id) === fromUrl) : null
      const urlMatched = !!row
      if (!row) {
        row = classrooms.value.find(c => Number(c.id) === Number(currentId.value)) || classrooms.value[0]
      }
      currentId.value = Number(row.id)
      // URL 指定且命中时不覆盖 localStorage（避免串课）；其余情况保存当前课堂
      if (!urlMatched) setCurrentClassroom(row)
      syncUrl(row.id)
    } else {
      classrooms.value = []
      currentId.value = null
      listError.value = (res && res.msg) || '课堂列表读取失败，请稍后重试。'
    }
  } catch (e) {
    classrooms.value = []
    currentId.value = null
    listError.value = '课堂列表读取失败，请检查后端服务或稍后重试。'
  } finally {
    classLoading.value = false
  }
}

async function loadStats(background = false) {
  if (!currentId.value) return
  if (background && inFlight) return
  const seq = ++requestSeq
  const classroomId = currentId.value
  inFlight = true
  if (!background) loading.value = true
  try {
    const res = await bizGet('screen/stats', { classroomId })
    if (seq !== requestSeq) return
    if (res && res.code === 200) {
      applyStats(res.data || {})
      loaded.value = true
      errorText.value = ''
      lastUpdated.value = nowText()
    } else {
      errorText.value = (res && res.msg) || '统计数据读取失败，请稍后重试。'
    }
  } catch (e) {
    if (seq === requestSeq) errorText.value = '统计数据读取失败，请检查后端服务或稍后重试。'
  } finally {
    if (seq === requestSeq) {
      inFlight = false
      loading.value = false
    }
  }
}

async function retryAll() {
  if (!classrooms.value.length) await loadClassrooms()
  if (currentId.value) await loadStats()
}

async function refreshNow() {
  if (!currentId.value) {
    await retryAll()
    return
  }
  await loadStats()
}

async function onClassroomChange(id) {
  const row = classrooms.value.find(c => Number(c.id) === Number(id))
  if (row) setCurrentClassroom(row)
  resetForClassroom()
  if (id) syncUrl(id)
  await loadStats()
}

/* ------------------------------ 自动刷新 ------------------------------ */
function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

function startTimer() {
  stopTimer()
  if (!autoRefresh.value) return
  timer = setInterval(() => {
    if (typeof document !== 'undefined' && document.hidden) return
    if (currentId.value) loadStats(true)
  }, AUTO_REFRESH_MS)
}

function toggleAutoRefresh() {
  autoRefresh.value = !autoRefresh.value
  if (autoRefresh.value) {
    startTimer()
    loadStats(true)
  } else {
    stopTimer()
  }
}

/* ------------------------------ 题目切换与解析 ------------------------------ */
function prevQuestion() {
  if (current.value > 0) {
    current.value--
    userPicked.value = true
    analysisOpen.value = false
  }
}

function nextQuestion() {
  if (current.value >= 0 && current.value < exercises.value.length - 1) {
    current.value++
    userPicked.value = true
    analysisOpen.value = false
  }
}

function openAnalysis() {
  if (!currentExercise.value) return
  analysisOpen.value = true
}

function closeAnalysis() {
  analysisOpen.value = false
}

/* ------------------------------ 主题与全屏 ------------------------------ */
function toggleTheme() {
  theme.value = theme.value === 'dark' ? 'light' : 'dark'
}

function syncFullscreen() {
  isFullscreen.value = Boolean(document.fullscreenElement || document.webkitFullscreenElement)
}

async function toggleFullscreen() {
  try {
    if (document.fullscreenElement || document.webkitFullscreenElement) {
      const exit = document.exitFullscreen || document.webkitExitFullscreen
      if (exit) await exit.call(document)
      return
    }
    const el = document.documentElement
    const request = el.requestFullscreen || el.webkitRequestFullscreen
    if (!request) {
      ElMessage.warning('当前浏览器不支持全屏，可按 F11')
      return
    }
    await request.call(el)
  } catch (e) {
    ElMessage.warning('当前环境不允许网页全屏，请按 F11 或在新窗口打开')
  }
}

function onKeydown(e) {
  if (e.key === 'Escape' && analysisOpen.value) closeAnalysis()
}

/* ------------------------------ 生命周期 ------------------------------ */
let consumedActivation = false
let mounted = false

onMounted(async () => {
  window.addEventListener('keydown', onKeydown)
  document.addEventListener('fullscreenchange', syncFullscreen)
  document.addEventListener('webkitfullscreenchange', syncFullscreen)
  await loadClassrooms()
  if (currentId.value) await loadStats()
  startTimer()
  mounted = true
})

// 路由被 tagsView 缓存：离开时停表，回来后补一次数据并恢复 3 秒轮询
onActivated(() => {
  if (!consumedActivation) {
    consumedActivation = true
    return
  }
  if (!mounted) return
  if (currentId.value) loadStats(true)
  startTimer()
})

onDeactivated(() => {
  stopTimer()
})

onUnmounted(() => {
  stopTimer()
  requestSeq++
  window.removeEventListener('keydown', onKeydown)
  document.removeEventListener('fullscreenchange', syncFullscreen)
  document.removeEventListener('webkitfullscreenchange', syncFullscreen)
})
</script>

<style scoped>
.screen-page {
  --bg: linear-gradient(145deg, #081726 0%, #0d2238 46%, #0a1a2c 100%);
  --text: #f2f8ff;
  --muted: #95aec8;
  --soft: #c9dcef;
  --accent: #4fc3f7;
  --gold: #ffd54f;
  --gold-soft: rgba(255, 213, 79, 0.16);
  --panel-bg: rgba(11, 32, 52, 0.66);
  --panel-border: rgba(111, 170, 222, 0.22);
  --panel-shadow: 0 24px 60px rgba(0, 0, 0, 0.28);
  --track: rgba(255, 255, 255, 0.075);
  --track-border: rgba(255, 255, 255, 0.05);
  --fill-from: #2fa5e8;
  --fill-to: #67d7ff;
  --btn-bg: rgba(20, 48, 76, 0.84);
  --btn-hover: rgba(33, 73, 110, 0.96);
  --btn-border: rgba(113, 170, 222, 0.38);
  --btn-text: #eaf5ff;
  --on-bg: #ffd54f;
  --on-text: #1b2b3a;
  --menu-bg: #102b45;
  --menu-hover: rgba(79, 195, 247, 0.16);
  --key-bg: rgba(79, 195, 247, 0.13);
  --key-text: #5cccf8;
  --correct: #7ee2a8;
  --correct-bg: rgba(74, 222, 128, 0.1);
  --correct-border: rgba(110, 231, 160, 0.55);
  --fill-correct-from: #34d399;
  --fill-correct-to: #86efac;
  --correct-key-bg: #34d399;
  --correct-key-text: #053322;
  --panel-answer-bg: rgba(79, 195, 247, 0.12);
  --analysis-bg: linear-gradient(160deg, #102b46 0%, #0c2138 100%);
  --code-glow: 0 0 34px rgba(255, 213, 79, 0.28);
  --grid-line: rgba(255, 255, 255, 0.035);
  --error: #ff9b8a;

  position: relative;
  isolation: isolate;
  box-sizing: border-box;
  min-height: calc(100vh - 84px);
  display: flex;
  flex-direction: column;
  gap: clamp(12px, 1.8vh, 22px);
  padding: clamp(18px, 2.8vh, 34px) clamp(20px, 3.2vw, 62px) clamp(18px, 2.4vh, 32px);
  color: var(--text);
  background: var(--bg);
  overflow-x: hidden;
  transition: background 0.25s ease, color 0.25s ease;
}
.screen-page.theme-light {
  --bg:
    radial-gradient(900px 520px at 88% -8%, rgba(64, 158, 255, 0.16), transparent 64%),
    radial-gradient(760px 500px at -4% 106%, rgba(103, 194, 58, 0.1), transparent 60%),
    linear-gradient(145deg, #f5f9fe 0%, #eaf2fb 48%, #f2f7fc 100%);
  --text: #17324d;
  --muted: #60798f;
  --soft: #33506d;
  --accent: #1677ff;
  --gold: #b45309;
  --gold-soft: rgba(180, 83, 9, 0.1);
  --panel-bg: rgba(255, 255, 255, 0.86);
  --panel-border: rgba(140, 170, 200, 0.3);
  --panel-shadow: 0 20px 46px rgba(31, 74, 125, 0.1);
  --track: #e4ecf5;
  --track-border: rgba(23, 50, 77, 0.05);
  --fill-from: #3b82f6;
  --fill-to: #38bdf8;
  --btn-bg: rgba(255, 255, 255, 0.92);
  --btn-hover: #ffffff;
  --btn-border: #c7d6e6;
  --btn-text: #284663;
  --on-bg: #1677ff;
  --on-text: #ffffff;
  --menu-bg: #ffffff;
  --menu-hover: #ecf5ff;
  --key-bg: rgba(22, 119, 255, 0.09);
  --key-text: #1677ff;
  --correct: #15803d;
  --correct-bg: rgba(34, 197, 94, 0.1);
  --correct-border: rgba(34, 197, 94, 0.55);
  --fill-correct-from: #22c55e;
  --fill-correct-to: #4ade80;
  --correct-key-bg: #16a34a;
  --correct-key-text: #ffffff;
  --panel-answer-bg: rgba(22, 119, 255, 0.08);
  --analysis-bg: linear-gradient(160deg, #ffffff 0%, #f2f8ff 100%);
  --code-glow: none;
  --grid-line: rgba(23, 50, 77, 0.035);
  --error: #c2410c;
}
.screen-page::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  background-image:
    linear-gradient(var(--grid-line) 1px, transparent 1px),
    linear-gradient(90deg, var(--grid-line) 1px, transparent 1px);
  background-size: 46px 46px;
  -webkit-mask-image: radial-gradient(circle at 50% 35%, #000 0%, transparent 78%);
  mask-image: radial-gradient(circle at 50% 35%, #000 0%, transparent 78%);
}

/* ------------------------------ 顶部：口令与统计 ------------------------------ */
.screen-top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: clamp(16px, 3vw, 48px);
  flex-wrap: wrap;
}
.brand {
  min-width: 0;
}
.eyebrow {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: clamp(12px, 0.95vw, 15px);
  letter-spacing: 0.16em;
  color: var(--muted);
  margin-bottom: clamp(6px, 1vh, 12px);
}
.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--accent);
  box-shadow: 0 0 10px var(--accent);
}
.code-row {
  display: flex;
  align-items: baseline;
  gap: clamp(10px, 1.2vw, 18px);
  flex-wrap: wrap;
}
.cap {
  font-size: clamp(13px, 1vw, 16px);
  color: var(--muted);
  letter-spacing: 0.1em;
  font-weight: 600;
}
.big-code {
  font-family: 'Bahnschrift', 'DIN Alternate', 'Segoe UI', Consolas, monospace;
  font-size: clamp(48px, 5.2vw, 92px);
  line-height: 0.98;
  font-weight: 700;
  letter-spacing: 0.07em;
  color: var(--gold);
  text-shadow: var(--code-glow);
}
.class-line {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: clamp(6px, 1vh, 12px);
}
.class-name {
  font-size: clamp(18px, 1.55vw, 26px);
  font-weight: 600;
  color: var(--soft);
  letter-spacing: 0.02em;
}
.class-meta {
  font-size: clamp(11px, 0.95vw, 14px);
  color: var(--muted);
  padding: 2px 10px;
  border: 1px solid var(--panel-border);
  border-radius: 999px;
  background: var(--panel-bg);
}
.stat-list {
  display: flex;
  gap: clamp(8px, 0.9vw, 14px);
  flex-wrap: wrap;
}
.stat-card {
  min-width: clamp(112px, 9.2vw, 152px);
  padding: clamp(10px, 1.3vh, 16px) clamp(12px, 1.2vw, 20px);
  border-radius: 16px;
  border: 1px solid var(--panel-border);
  background: var(--panel-bg);
  box-shadow: var(--panel-shadow);
  backdrop-filter: blur(10px);
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.stat-card.is-hi {
  border-color: var(--gold);
  background: linear-gradient(160deg, var(--gold-soft), var(--panel-bg));
}
.stat-value {
  font-size: clamp(28px, 2.9vw, 48px);
  line-height: 1.12;
  font-weight: 700;
  color: var(--accent);
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.01em;
}
.stat-card.is-hi .stat-value {
  color: var(--gold);
}
.stat-label {
  font-size: clamp(12px, 1vw, 15px);
  color: var(--soft);
  font-weight: 600;
  margin-top: 2px;
}
.stat-sub {
  font-size: clamp(10px, 0.8vw, 12px);
  color: var(--muted);
}

/* ------------------------------ 工具栏 ------------------------------ */
.tools-bar {
  position: relative;
  z-index: 3;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.tools-left,
.tools-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  min-width: 0;
}
.tools-left {
  flex: 1;
}
.updated {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: clamp(11.5px, 0.9vw, 13px);
  color: var(--muted);
  line-height: 1.5;
}
.updated.is-error {
  color: var(--error);
}
.pulse-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #34d399;
  box-shadow: 0 0 0 4px rgba(52, 211, 153, 0.14);
  animation: pulse 2s ease-in-out infinite;
  flex: none;
}
.pulse-dot.off {
  background: var(--muted);
  box-shadow: none;
  animation: none;
}
@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.35;
  }
}
.tools-right :deep(.el-button + .el-button),
.q-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
.screen-page :deep(.el-button.tool-btn) {
  height: clamp(32px, 4.2vh, 38px);
  padding: 0 clamp(10px, 1vw, 15px);
  border-radius: 9px;
  background: var(--btn-bg);
  border-color: var(--btn-border);
  color: var(--btn-text);
  font-size: clamp(12px, 0.95vw, 14px);
  font-weight: 500;
  transition: background 0.18s, border-color 0.18s, color 0.18s;
}
.screen-page :deep(.el-button.tool-btn:hover),
.screen-page :deep(.el-button.tool-btn:focus-visible) {
  background: var(--btn-hover);
  border-color: var(--accent);
  color: var(--btn-text);
}
.screen-page :deep(.el-button.tool-btn.is-on) {
  background: var(--on-bg);
  border-color: var(--on-bg);
  color: var(--on-text);
  font-weight: 600;
}
.screen-page :deep(.el-button.tool-btn.is-on:hover),
.screen-page :deep(.el-button.tool-btn.is-on:focus-visible) {
  background: var(--on-bg);
  border-color: var(--on-bg);
  color: var(--on-text);
  filter: brightness(1.05);
}
.screen-page :deep(.el-button.tool-btn.is-disabled) {
  opacity: 0.45;
  background: var(--btn-bg);
  border-color: var(--btn-border);
  color: var(--btn-text);
}
.screen-page :deep(.el-button.tool-btn .el-icon) {
  font-size: 1.05em;
}
.class-select {
  width: clamp(176px, 16.5vw, 248px);
}
.screen-page :deep(.class-select .el-select__wrapper) {
  min-height: clamp(32px, 4.2vh, 38px);
  padding: 2px 10px;
  border-radius: 9px;
  background: var(--btn-bg);
  box-shadow: 0 0 0 1px var(--btn-border) inset;
  color: var(--btn-text);
  font-size: clamp(12px, 0.95vw, 14px);
}
.screen-page :deep(.class-select .el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 1px var(--accent) inset;
}
.screen-page :deep(.class-select .el-select__selected-item) {
  color: var(--btn-text);
}
.screen-page :deep(.class-select .el-select__placeholder) {
  color: var(--muted);
}
.screen-page :deep(.class-select .el-select__caret) {
  color: var(--muted);
}
.screen-page :deep(.class-select .el-select__popper.el-popper) {
  background: var(--menu-bg);
  border: 1px solid var(--panel-border);
  box-shadow: 0 14px 34px rgba(0, 0, 0, 0.26);
}
.screen-page :deep(.class-select .el-select-dropdown__item) {
  color: var(--text);
  font-size: 13px;
}
.screen-page :deep(.class-select .el-select-dropdown__item.is-hovering) {
  background: var(--menu-hover);
}
.screen-page :deep(.class-select .el-select-dropdown__item.is-selected) {
  color: var(--accent);
  font-weight: 700;
}
.screen-page :deep(.class-select .el-popper__arrow::before) {
  background: var(--menu-bg) !important;
  border-color: var(--panel-border) !important;
}

/* ------------------------------ 题目面板 ------------------------------ */
.question-panel {
  position: relative;
  z-index: 1;
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: clamp(16px, 2.2vw, 34px) clamp(16px, 2.4vw, 40px) clamp(14px, 1.8vw, 26px);
  border-radius: clamp(16px, 1.4vw, 24px);
  border: 1px solid var(--panel-border);
  background: var(--panel-bg);
  box-shadow: var(--panel-shadow);
  backdrop-filter: blur(12px);
  transition: background 0.25s ease, border-color 0.25s ease;
}
.q-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.q-index {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-wrap: wrap;
}
.q-no {
  font-size: clamp(19px, 1.65vw, 27px);
  font-weight: 700;
  color: var(--gold);
  letter-spacing: 0.02em;
}
.q-total {
  font-size: clamp(12px, 1vw, 15px);
  color: var(--muted);
}
.q-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.screen-page :deep(.el-button.q-btn) {
  height: clamp(32px, 4.2vh, 40px);
  padding: 0 clamp(11px, 1.1vw, 18px);
  border-radius: 9px;
  background: var(--btn-bg);
  border-color: var(--btn-border);
  color: var(--btn-text);
  font-size: clamp(13px, 1vw, 15px);
  font-weight: 500;
  transition: background 0.18s, border-color 0.18s, color 0.18s;
}
.screen-page :deep(.el-button.q-btn:hover),
.screen-page :deep(.el-button.q-btn:focus-visible) {
  background: var(--btn-hover);
  border-color: var(--accent);
  color: var(--btn-text);
}
.screen-page :deep(.el-button.q-btn.analysis-btn) {
  border-color: var(--gold);
  color: var(--gold);
  background: transparent;
}
.screen-page :deep(.el-button.q-btn.analysis-btn:hover),
.screen-page :deep(.el-button.q-btn.analysis-btn:focus-visible) {
  background: var(--gold-soft);
  border-color: var(--gold);
  color: var(--gold);
}
.screen-page :deep(.el-button.q-btn.is-disabled),
.screen-page :deep(.el-button.q-btn.is-disabled:hover) {
  opacity: 0.35;
  background: var(--btn-bg);
  border-color: var(--btn-border);
  color: var(--btn-text);
}
.q-title {
  margin: clamp(10px, 1.6vh, 20px) 0 0;
  font-size: clamp(25px, 2.35vw, 40px);
  line-height: 1.35;
  font-weight: 700;
  letter-spacing: 0.01em;
  color: var(--text);
  overflow-wrap: anywhere;
}
.q-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px 12px;
  flex-wrap: wrap;
  margin-top: clamp(10px, 1.4vh, 16px);
}
.meta-chips {
  display: flex;
  gap: 7px;
  flex-wrap: wrap;
}
.meta-chip {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
  padding: 4px 11px;
  border-radius: 999px;
  border: 1px solid var(--panel-border);
  background: var(--panel-bg);
  color: var(--soft);
  font-size: clamp(12px, 0.95vw, 14px);
  line-height: 1.5;
}
.meta-chip b {
  font-size: clamp(15px, 1.25vw, 19px);
  font-weight: 700;
  color: var(--text);
  font-variant-numeric: tabular-nums;
}
.meta-chip.is-rate {
  border-color: var(--gold);
  background: var(--gold-soft);
}
.meta-chip.is-rate b {
  color: var(--gold);
}
.meta-hint {
  font-size: clamp(11px, 0.82vw, 12.5px);
  color: var(--muted);
}
.option-bars {
  display: flex;
  flex-direction: column;
  gap: clamp(10px, 1.7vh, 20px);
  margin-top: clamp(14px, 2.6vh, 30px);
}
.option-row {
  display: grid;
  grid-template-columns: minmax(150px, 31%) minmax(0, 1fr) minmax(118px, 160px);
  align-items: center;
  gap: clamp(10px, 1.2vw, 18px);
  padding: clamp(7px, 1vh, 12px) clamp(8px, 0.9vw, 14px);
  border-radius: 12px;
  border: 1px solid transparent;
  transition: background 0.2s, border-color 0.2s;
}
.option-row.is-correct {
  background: var(--correct-bg);
  border-color: var(--correct-border);
}
.option-label {
  display: flex;
  align-items: center;
  gap: clamp(8px, 0.8vw, 12px);
  min-width: 0;
}
.option-key {
  flex: none;
  width: clamp(30px, 2.5vw, 40px);
  height: clamp(30px, 2.5vw, 40px);
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-family: 'Bahnschrift', 'Segoe UI', sans-serif;
  font-weight: 700;
  font-size: clamp(15px, 1.25vw, 20px);
  color: var(--key-text);
  background: var(--key-bg);
  transition: background 0.2s, color 0.2s;
}
.option-row.is-correct .option-key {
  background: var(--correct-key-bg);
  color: var(--correct-key-text);
}
.option-text {
  font-size: clamp(16px, 1.5vw, 25px);
  line-height: 1.4;
  color: var(--soft);
  font-weight: 500;
  overflow-wrap: anywhere;
}
.option-row.is-correct .option-text {
  color: var(--text);
}
.option-track {
  height: clamp(20px, 2.2vh, 32px);
  border-radius: 999px;
  background: var(--track);
  box-shadow: inset 0 0 0 1px var(--track-border);
  overflow: hidden;
}
.option-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--fill-from), var(--fill-to));
  transition: width 0.45s cubic-bezier(0.22, 0.8, 0.24, 1);
}
.option-row.is-correct .option-fill {
  background: linear-gradient(90deg, var(--fill-correct-from), var(--fill-correct-to));
}
.option-count {
  display: flex;
  align-items: baseline;
  justify-content: flex-end;
  gap: 5px;
  color: var(--muted);
  font-size: clamp(12px, 0.95vw, 14px);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}
.option-count b {
  font-size: clamp(20px, 1.9vw, 32px);
  font-weight: 700;
  color: var(--text);
  line-height: 1.1;
}
.option-empty {
  margin-top: 22px;
  color: var(--muted);
  font-size: 15px;
}
.q-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px 14px;
  flex-wrap: wrap;
  margin-top: auto;
  padding-top: clamp(12px, 1.8vh, 20px);
  font-size: clamp(11.5px, 0.9vw, 13.5px);
  color: var(--muted);
  line-height: 1.6;
}
.q-foot span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.q-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  gap: 8px;
  min-height: clamp(240px, 38vh, 420px);
  padding: 20px 0;
}
.empty-icon {
  width: clamp(58px, 5vw, 78px);
  height: clamp(58px, 5vw, 78px);
  border-radius: 24px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--gold-soft);
  color: var(--gold);
  font-size: clamp(28px, 2.4vw, 38px);
  margin-bottom: 6px;
}
.empty-title {
  margin: 0;
  font-size: clamp(21px, 1.8vw, 29px);
  font-weight: 700;
  color: var(--text);
}
.empty-desc {
  margin: 0 0 8px;
  max-width: 580px;
  font-size: clamp(13px, 1vw, 15px);
  line-height: 1.7;
  color: var(--muted);
}

/* ------------------------------ 解析弹层 ------------------------------ */
.analysis-mask {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: rgba(3, 12, 23, 0.68);
  backdrop-filter: blur(6px);
}
.theme-light .analysis-mask {
  background: rgba(23, 50, 77, 0.38);
}
.analysis-panel {
  width: min(920px, 92vw);
  max-height: 84vh;
  overflow-y: auto;
  border-radius: 22px;
  padding: clamp(22px, 2.4vw, 36px) clamp(22px, 2.8vw, 42px) clamp(18px, 2vw, 28px);
  background: var(--analysis-bg);
  color: var(--text);
  border: 1px solid var(--panel-border);
  box-shadow: 0 30px 90px rgba(0, 0, 0, 0.42);
}
.analysis-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
}
.analysis-eyebrow {
  font-size: 12px;
  letter-spacing: 0.18em;
  color: var(--muted);
  margin-bottom: 4px;
}
.analysis-title {
  margin: 0;
  font-size: clamp(19px, 1.55vw, 24px);
  font-weight: 700;
  color: var(--gold);
}
.analysis-close {
  flex: none;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  border: 1px solid var(--btn-border);
  background: var(--btn-bg);
  color: var(--btn-text);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  transition: border-color 0.18s, color 0.18s;
}
.analysis-close:hover {
  border-color: var(--gold);
  color: var(--gold);
}
.analysis-question {
  margin: clamp(14px, 2vh, 22px) 0 0;
  font-size: clamp(19px, 1.7vw, 27px);
  line-height: 1.5;
  font-weight: 600;
  color: var(--text);
  overflow-wrap: anywhere;
}
.analysis-answer {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: clamp(12px, 1.8vh, 18px);
  padding: clamp(10px, 1.4vh, 14px) clamp(12px, 1.2vw, 18px);
  border-radius: 14px;
  background: var(--panel-answer-bg);
  border: 1px solid var(--panel-border);
}
.answer-label {
  font-size: 12px;
  letter-spacing: 0.1em;
  color: var(--muted);
}
.answer-key {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 34px;
  height: 34px;
  padding: 0 10px;
  border-radius: 10px;
  background: var(--gold);
  color: #1b2b3a;
  font-weight: 700;
  font-size: 18px;
}
.theme-light .answer-key {
  color: #ffffff;
}
.answer-text {
  font-size: clamp(16px, 1.3vw, 21px);
  font-weight: 600;
  color: var(--text);
}
.answer-none {
  color: var(--muted);
  font-size: 15px;
}
.analysis-divider {
  height: 1px;
  margin: clamp(14px, 2vh, 20px) 0;
  background: var(--panel-border);
}
.analysis-label {
  font-size: 12px;
  letter-spacing: 0.12em;
  color: var(--muted);
  margin-bottom: 7px;
}
.analysis-text {
  margin: 0;
  font-size: clamp(16px, 1.3vw, 21px);
  line-height: 1.85;
  color: var(--soft);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.analysis-foot {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: clamp(16px, 2.2vh, 24px);
  padding-top: 12px;
  border-top: 1px dashed var(--panel-border);
  font-size: 12.5px;
  color: var(--muted);
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.18s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

@media (max-width: 900px) {
  .option-row {
    grid-template-columns: minmax(0, 1fr) auto;
    row-gap: 8px;
  }
  .option-track {
    grid-column: 1 / -1;
    grid-row: 2;
  }
  .option-count {
    grid-column: 2;
    grid-row: 1;
  }
  .option-label {
    grid-column: 1;
    grid-row: 1;
  }
}
@media (max-width: 720px) {
  .screen-page {
    padding: 16px 14px;
    min-height: calc(100vh - 84px);
  }
  .screen-top {
    align-items: flex-start;
  }
  .stat-list {
    width: 100%;
  }
  .stat-card {
    flex: 1;
  }
  .tools-left,
  .tools-right {
    width: 100%;
  }
  .class-select {
    width: 100%;
  }
}
@media (prefers-reduced-motion: reduce) {
  .pulse-dot {
    animation: none;
  }
  .option-fill,
  .analysis-mask,
  .fade-enter-active,
  .fade-leave-active {
    transition: none;
  }
}
</style>
