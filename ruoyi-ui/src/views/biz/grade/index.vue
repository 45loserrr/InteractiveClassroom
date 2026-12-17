<template>
  <div class="app-container biz-page grade-page">
    <!-- 顶部：标题 + 筛选 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">成绩分析</span>
            <span class="hero-sub">模块 12 · 答题分析、成绩单与成绩公示</span>
          </div>
          <div class="hero-actions">
            <el-button icon="Refresh" :loading="loading" @click="onQuery">刷新成绩</el-button>
          </div>
        </div>
      </template>

      <el-alert
        v-if="!classroomLoading && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        class="mb10"
        title="暂无可选课堂：课堂列表为空或加载失败，请先到「建课与课堂」创建课堂后点击刷新。"
      />

      <el-form :inline="true" class="filter-form" @submit.prevent>
        <el-form-item label="课堂">
          <el-select
            v-model="classroomId"
            placeholder="请选择课堂"
            style="width: 170px"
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
          <el-select
            v-model="batchId"
            placeholder="请选择批次"
            style="width: 220px"
            :disabled="!batchOptions.length"
            @change="onBatchChange"
          >
            <el-option :value="0" label="全部题目（不按批次）" />
            <el-option
              v-for="b in batchOptions"
              :key="b.id"
              :label="batchOptionLabel(b)"
              :value="b.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input
            v-model="keyword"
            placeholder="学生账号或姓名"
            clearable
            style="width: 180px"
            @keyup.enter="onQuery"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="sortBy" style="width: 115px">
            <el-option label="总分" value="score" />
            <el-option label="正确率" value="rate" />
            <el-option label="异常标记" value="abnormal" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="loading" @click="onQuery">查询成绩</el-button>
          <el-button icon="Refresh" @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="tip-line">
        切换课堂或批次会自动重新查询；关键词与排序在点击「查询成绩」后生效。「下载成绩 CSV」与「打印班级成绩单」输出当前查询结果；排名由后端按总分计算，不随排序方式变化。
      </div>
    </el-card>

    <!-- 加载 / 错误 / 初始空态 -->
    <el-card v-if="!result" shadow="never" class="mt12 state-card">
      <div v-if="loading" v-loading="true" element-loading-text="正在查询成绩…" class="loading-box"></div>
      <el-alert v-else-if="error" type="error" :closable="false" show-icon :title="error">
        <template #default>
          <el-button type="primary" plain size="small" icon="Refresh" @click="initPage">重新加载</el-button>
        </template>
      </el-alert>
      <el-empty v-else description="请选择课堂与答题批次后点击「查询成绩」" :image-size="72" />
    </el-card>

    <template v-else>
      <!-- 成绩总览 + 图表 -->
      <el-card shadow="never" class="mt12">
        <div class="report-head">
          <div class="report-head-left">
            <div class="report-title">{{ reportTitle }}</div>
            <div class="report-meta">
              <span>参考学生 <b>{{ summary.n }}</b> 人</span>
              <span class="dot">·</span>
              <span>批次：<b>{{ batchName(activeBatchId) }}</b></span>
              <span class="dot">·</span>
              <span>查询时间：{{ activeAt }}</span>
              <span v-if="activeKeyword" class="meta-filter">关键词：{{ activeKeyword }}</span>
              <span class="meta-filter">排序：{{ sortLabel(activeSortBy) }}</span>
            </div>
          </div>
          <div class="report-actions">
            <el-button icon="Download" :disabled="!result.grades.length" @click="downloadCsv">下载成绩 CSV</el-button>
            <el-button icon="Printer" :disabled="!result.grades.length" @click="printReport">打印班级成绩单</el-button>
          </div>
        </div>

        <div class="summary-grid">
          <div class="summary-tile tile-blue">
            <div class="tile-label">参考学生</div>
            <div class="tile-value">{{ summary.n }}<span class="unit">人</span></div>
            <div class="tile-sub">当前筛选结果</div>
          </div>
          <div class="summary-tile tile-cyan">
            <div class="tile-label">平均分</div>
            <div class="tile-value">{{ summary.avgScore }}<span class="unit">/ {{ summary.maxScore }}</span></div>
            <div class="tile-sub">学生总分平均值</div>
          </div>
          <div class="summary-tile tile-green">
            <div class="tile-label">平均正确率</div>
            <div class="tile-value">{{ summary.avgRate }}<span class="unit">%</span></div>
            <div class="tile-sub">各学生正确率均值</div>
          </div>
          <div class="summary-tile tile-orange">
            <div class="tile-label">最高分</div>
            <div class="tile-value">{{ summary.top }}<span class="unit">分</span></div>
            <div class="tile-sub">满分 {{ summary.maxScore }} 分</div>
          </div>
          <div class="summary-tile tile-red">
            <div class="tile-label">重复提交标记</div>
            <div class="tile-value">{{ summary.abnormal }}<span class="unit">人</span></div>
            <div class="tile-sub">同一题存在多次提交</div>
          </div>
        </div>

        <div class="chart-grid">
          <div class="chart-panel">
            <div class="panel-head">
              <div>
                <span class="panel-title">学生正确率分布</span>
                <span class="panel-sub">按学生正确率分档（共 {{ summary.n }} 人）</span>
              </div>
            </div>
            <div v-if="summary.n && bandRows.length" class="band-list">
              <div v-for="b in bandRows" :key="b.label" class="band-row">
                <span class="band-label" :title="b.label">{{ b.label }}</span>
                <div class="bar-track">
                  <div class="bar-fill" :class="'fill-' + b.tone" :style="{ width: b.width + '%' }"></div>
                </div>
                <span class="band-num"><b>{{ b.count }}</b> 人 <span class="pct">{{ b.pct }}%</span></span>
              </div>
            </div>
            <el-empty v-else description="暂无成绩分布数据" :image-size="56" />
          </div>

          <div class="chart-panel">
            <div class="panel-head">
              <div>
                <span class="panel-title">逐题正确率</span>
                <span class="panel-sub">每题作答人数与正确率（共 {{ questionRows.length }} 题）</span>
              </div>
            </div>
            <div v-if="questionRows.length" class="q-chart">
              <div v-for="(q, idx) in questionRows" :key="idx" class="q-row">
                <div class="q-head">
                  <span class="q-index">Q{{ idx + 1 }}</span>
                  <span class="q-title" :title="q.title">{{ q.title }}</span>
                  <span class="q-rate" :class="'tone-' + q.tone">{{ q.correctRate }}%</span>
                </div>
                <div class="q-bar-line">
                  <div class="bar-track">
                    <div class="bar-fill" :class="'fill-' + q.tone" :style="{ width: q.width + '%' }"></div>
                  </div>
                  <span class="q-count">{{ q.answerCount }} 人作答</span>
                </div>
              </div>
            </div>
            <el-empty v-else description="暂无逐题数据" :image-size="56" />
          </div>
        </div>
      </el-card>

      <!-- 成绩列表 -->
      <el-card shadow="never" class="mt12">
        <div class="list-head">
          <div class="list-title">
            成绩列表 <span class="count-text">共 {{ result.grades.length }} 名学生</span>
          </div>
          <div class="list-tools">
            <span class="scope-chip">{{ activeClassroomName }} · {{ batchName(activeBatchId) }}</span>
            <span v-if="activeKeyword" class="scope-chip subtle">关键词：{{ activeKeyword }}</span>
            <el-tag v-if="summary.abnormal" type="warning" size="small">重复提交标记 {{ summary.abnormal }} 人</el-tag>
          </div>
        </div>

        <el-table :data="pagedGrades" border stripe empty-text="暂无符合条件的成绩">
          <el-table-column label="排名" width="76" align="center">
            <template #default="scope">
              <span class="rank-badge" :class="rankClass(scope.row.rank)">{{ scope.row.rank }}</span>
            </template>
          </el-table-column>
          <el-table-column label="学生" min-width="140">
            <template #default="scope">
              <div class="stu-name">{{ scope.row.name }}</div>
              <div class="stu-sub">账号 {{ scope.row.account }}</div>
            </template>
          </el-table-column>
          <el-table-column label="总分" width="112" align="center">
            <template #default="scope">
              <span class="score-num">{{ scope.row.score }}</span><span class="score-max"> / {{ scope.row.maxScore }}</span>
            </template>
          </el-table-column>
          <el-table-column label="正确率" min-width="190">
            <template #default="scope">
              <div class="rate-cell">
                <el-progress
                  :percentage="clampPercent(scope.row.correctRate)"
                  :stroke-width="10"
                  :show-text="false"
                  :color="rateColor(scope.row.correctRate)"
                />
                <span class="rate-num">{{ scope.row.correctRate }}%</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="异常" width="98" align="center">
            <template #default="scope">
              <el-tag v-if="scope.row.abnormal" type="warning" size="small">重复提交</el-tag>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="108" align="center" fixed="right">
            <template #default="scope">
              <el-button link type="primary" @click="openDetail(scope.row)">逐题详情</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager-line">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="pageSize"
            :page-sizes="[10, 20, 50]"
            :total="result.grades.length"
            layout="total, sizes, prev, pager, next"
            @size-change="page = 1"
          />
        </div>
        <div class="foot-note">
          排名按总分降序计算（并列同名次）；「重复提交」由后端按同一学生同一题多次作答标记。分页为前端分页；下载成绩 CSV 为前端按当前查询结果生成（含 BOM、防公式注入），打印使用浏览器打印窗口。
        </div>
      </el-card>

      <!-- 成绩公示 -->
      <el-card shadow="never" class="mt12 pub-card">
        <template #header>
          <div class="pub-head">
            <div>
              <span class="section-title">成绩公示</span>
              <span class="section-sub">配置学生在微信小程序「我的成绩」中可见的内容与时间</span>
            </div>
            <div class="pub-head-tags">
              <el-tag v-if="pubConfigured" :type="pubStatus.type" effect="dark" size="small">{{ pubStatus.label }}</el-tag>
              <el-tag v-else type="info" size="small">未配置公示</el-tag>
            </div>
          </div>
        </template>

        <div class="pub-status-box" :class="pubConfigured ? 'state-' + pubStatus.key : 'state-none'">
          <template v-if="pubConfigured">
            <div class="pub-status-main">
              <span class="pub-dot"></span>
              <span class="pub-status-title">已配置公示</span>
              <span class="pub-info">公示批次：<b>{{ pubBatchName }}</b></span>
              <span class="pub-info">公示时间：<b>{{ publication.startTime }} 至 {{ publication.endTime }}</b></span>
              <span class="pub-info">公示范围：<b>{{ pubScopeFlags.join('、') || '未选择' }}</b></span>
            </div>
            <div class="pub-status-hint">
              学生在公示期内通过微信小程序「我的成绩」只能看到自己的成绩；每个课堂仅保留一条公示配置。
            </div>
          </template>
          <template v-else>
            <div class="pub-status-main">
              <span class="pub-dot"></span>
              <span class="pub-status-title">当前课堂暂无公示</span>
              <span class="pub-info">保存后将按下方时间与范围向学生端展示本课堂成绩。</span>
            </div>
          </template>
        </div>

        <el-alert
          v-if="pubBatchMismatch"
          type="warning"
          :closable="false"
          show-icon
          class="mt10"
          :title="'已配置的公示针对「' + pubBatchName + '」，与当前查询的「' + batchName(activeBatchId) + '」不一致；保存公示将以当前查询批次覆盖本课堂原有配置。'"
        />

        <el-form :model="pubForm" label-width="88px" class="pub-form" @submit.prevent>
          <div class="pub-grid">
            <el-form-item label="公示开始">
              <el-date-picker
                v-model="pubForm.startTime"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                format="YYYY-MM-DD HH:mm:ss"
                placeholder="选择公示开始时间"
                style="width: 100%"
                :disabled="savingPub || withdrawing"
              />
            </el-form-item>
            <el-form-item label="公示结束">
              <el-date-picker
                v-model="pubForm.endTime"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                format="YYYY-MM-DD HH:mm:ss"
                placeholder="选择公示结束时间"
                style="width: 100%"
                :disabled="savingPub || withdrawing"
              />
            </el-form-item>
            <el-form-item label="发布批次">
              <div class="pub-label-text">
                {{ activeBatchFullLabel }}<span class="muted">（公示当前查询批次的成绩）</span>
              </div>
            </el-form-item>
            <el-form-item label="公示范围">
              <el-checkbox v-model="pubForm.showScore" :disabled="savingPub || withdrawing">公示分数</el-checkbox>
              <el-checkbox v-model="pubForm.showRank" :disabled="savingPub || withdrawing">公示排名</el-checkbox>
              <el-checkbox v-model="pubForm.showDetail" :disabled="savingPub || withdrawing">公示逐题得分</el-checkbox>
            </el-form-item>
          </div>
        </el-form>

        <div class="pub-actions">
          <el-button type="primary" icon="Check" :loading="savingPub" :disabled="withdrawing || loading" @click="savePublication">保存公示</el-button>
          <el-button type="danger" plain icon="Close" :loading="withdrawing" :disabled="!pubConfigured || savingPub || loading" @click="withdrawPublication">撤回公示</el-button>
          <span class="pub-actions-hint">公示仅在起止时间内生效；结束时间须晚于开始时间；至少选择一项公示范围。</span>
        </div>
        <div class="pub-foot-note">
          说明：公示配置按课堂保存，保存会覆盖该课堂原有配置；撤回后学生端立即不可见。当前状态按本机时间判断，实际以服务器时间为准。
        </div>
      </el-card>
    </template>

    <!-- 学生成绩详情 -->
    <el-dialog
      v-model="detailOpen"
      :title="detailRow ? detailRow.name + ' · 成绩详情' : '成绩详情'"
      width="840px"
      append-to-body
    >
      <template v-if="detailRow">
        <div class="detail-top">
          <div class="detail-who">
            <span class="detail-name">{{ detailRow.name }}</span>
            <span class="detail-account">{{ detailRow.account }}</span>
          </div>
          <div class="detail-tags">
            <el-tag type="info" effect="plain">排名 {{ detailRow.rank }}</el-tag>
            <el-tag effect="dark">总分 {{ detailRow.score }} / {{ detailRow.maxScore }}</el-tag>
            <el-tag type="success" effect="plain">正确率 {{ detailRow.correctRate }}%</el-tag>
            <el-tag v-if="detailRow.abnormal" type="warning">有重复提交</el-tag>
          </div>
        </div>
        <el-descriptions :column="4" border size="small" class="detail-desc">
          <el-descriptions-item label="账号">{{ detailRow.account }}</el-descriptions-item>
          <el-descriptions-item label="姓名">{{ detailRow.name }}</el-descriptions-item>
          <el-descriptions-item label="班级排名">{{ detailRow.rank }}</el-descriptions-item>
          <el-descriptions-item label="答对题数">{{ detailSummary.correct }} / {{ detailSummary.total }} 题</el-descriptions-item>
        </el-descriptions>
        <el-table :data="detailRow.details || []" border size="small">
          <el-table-column type="index" label="#" width="48" align="center" />
          <el-table-column label="题目" min-width="260">
            <template #default="scope">
              <span class="detail-q-title" :title="scope.row.title">{{ scope.row.title }}</span>
            </template>
          </el-table-column>
          <el-table-column label="我的作答" width="90" align="center">
            <template #default="scope">
              <span class="opt-pill" :class="{ empty: !scope.row.choice }">{{ scope.row.choice || '未作答' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="得分" width="92" align="center">
            <template #default="scope"><b>{{ scope.row.score }}</b> / {{ scope.row.maxScore }}</template>
          </el-table-column>
          <el-table-column label="判定" width="76" align="center">
            <template #default="scope">
              <el-tag :type="scope.row.correct ? 'success' : 'danger'" size="small">{{ scope.row.correct ? '正确' : '错误' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="备注" width="100" align="center">
            <template #default="scope">
              <el-tag v-if="scope.row.duplicate" type="warning" size="small">重复提交</el-tag>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="detail-foot">
          共 {{ detailSummary.total }} 题，答对 {{ detailSummary.correct }} 题，得分 {{ detailRow.score }} / {{ detailRow.maxScore }}，正确率 {{ detailRow.correctRate }}%。
        </div>
      </template>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizDel,
  bizGet,
  bizPut,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

/* ---------------- 筛选 / 加载状态 ---------------- */
const classrooms = ref([])
const classroomLoading = ref(false)
const classroomId = ref(getClassroomId())
const batchOptions = ref([])
const batchId = ref(0)
const keyword = ref('')
const sortBy = ref('score')
const loading = ref(false)
const error = ref('')

let metaSeq = 0
let querySeq = 0

/* ---------------- 查询结果 ---------------- */
const result = ref(null)
const activeClass = ref(0)
const activeBatchId = ref(0)
const activeKeyword = ref('')
const activeSortBy = ref('score')
const activeAt = ref('')
const page = ref(1)
const pageSize = ref(10)
const detailOpen = ref(false)
const detailRow = ref(null)

/* ---------------- 公示设置 ---------------- */
const publication = ref({})
const pubForm = reactive({ startTime: '', endTime: '', showScore: true, showRank: true, showDetail: false })
const savingPub = ref(false)
const withdrawing = ref(false)

/* ---------------- 计算属性 ---------------- */
const activeClassroomName = computed(() => {
  const found = classrooms.value.find(c => Number(c.id) === Number(activeClass.value))
  return found?.name || localStorage.getItem('classroomName') || '当前课堂'
})
const activeBatchFullLabel = computed(() => {
  if (!Number(activeBatchId.value)) return '全部题目'
  return '#' + activeBatchId.value + ' ' + batchName(activeBatchId.value)
})
const reportTitle = computed(() => {
  return activeClassroomName.value + ' · ' + batchName(activeBatchId.value) + ' · 成绩单'
})
const summary = computed(() => {
  const gs = result.value?.grades || []
  const n = gs.length
  if (!n) return { n: 0, avgScore: 0, avgRate: 0, top: 0, maxScore: 0, abnormal: 0 }
  const sumScore = gs.reduce((s, g) => s + (Number(g.score) || 0), 0)
  const sumRate = gs.reduce((s, g) => s + (Number(g.correctRate) || 0), 0)
  const maxScore = Math.max(...gs.map(g => Number(g.maxScore) || 0))
  const top = Math.max(...gs.map(g => Number(g.score) || 0))
  return {
    n,
    avgScore: Math.round(sumScore / n * 10) / 10,
    avgRate: Math.round(sumRate / n * 10) / 10,
    top,
    maxScore,
    abnormal: gs.filter(g => g.abnormal).length
  }
})
const bandRows = computed(() => {
  const bands = result.value?.bands || {}
  const n = summary.value.n
  return Object.entries(bands).map(([label, raw]) => {
    const count = Number(raw) || 0
    const pct = n ? Math.round(count * 1000 / n) / 10 : 0
    let tone = 'warning'
    if (/低于|60%以下/.test(label)) tone = 'danger'
    else if (/80|以上/.test(label)) tone = 'success'
    const width = n ? Math.min(100, Math.max(0, count * 100 / n)) : 0
    return { label, count, pct, width, tone }
  })
})
const questionRows = computed(() => {
  return (result.value?.questions || []).map((q, idx) => {
    const rate = Number(q.correctRate) || 0
    return {
      ...q,
      idx,
      correctRate: rate,
      width: Math.min(100, Math.max(0, rate)),
      tone: rate >= 80 ? 'success' : rate >= 60 ? 'warning' : 'danger'
    }
  })
})
const pagedGrades = computed(() => {
  const gs = result.value?.grades || []
  const start = (page.value - 1) * pageSize.value
  return gs.slice(start, start + pageSize.value)
})
const detailSummary = computed(() => {
  const r = detailRow.value
  const ds = r?.details || []
  return {
    total: ds.length,
    correct: ds.filter(d => d.correct).length,
    score: Number(r?.score) || 0,
    maxScore: Number(r?.maxScore) || 0
  }
})
const pubConfigured = computed(() => !!(publication.value && publication.value.classroomId))
const pubStatus = computed(() => {
  const p = publication.value
  if (!p || !p.classroomId) return { key: 'none', label: '未配置公示', type: 'info' }
  const s = new Date(String(p.startTime || '').replace(' ', 'T')).getTime()
  const e = new Date(String(p.endTime || '').replace(' ', 'T')).getTime()
  const now = Date.now()
  if (Number.isNaN(s) || Number.isNaN(e)) return { key: 'configured', label: '已配置公示', type: 'success' }
  if (now < s) return { key: 'pending', label: '未开始', type: 'warning' }
  if (now >= e) return { key: 'expired', label: '已结束', type: 'info' }
  return { key: 'active', label: '公示中', type: 'success' }
})
const pubScopeFlags = computed(() => {
  const p = publication.value || {}
  const arr = []
  if (p.showScore) arr.push('分数')
  if (p.showRank) arr.push('排名')
  if (p.showDetail) arr.push('逐题得分')
  return arr
})
const pubBatchName = computed(() => batchName(publication.value?.batchId || 0))
const pubBatchMismatch = computed(() => {
  return pubConfigured.value && Number(publication.value.batchId || 0) !== Number(activeBatchId.value || 0)
})

watch(pageSize, () => {
  page.value = 1
})

/* ---------------- 工具函数 ---------------- */
const SORT_LABEL = { score: '总分', rate: '正确率', abnormal: '异常标记' }
function sortLabel(v) {
  return SORT_LABEL[v] || '总分'
}
function pad2(n) {
  return String(n).padStart(2, '0')
}
function fmtDateTime(d) {
  return (
    d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate()) +
    ' ' + pad2(d.getHours()) + ':' + pad2(d.getMinutes()) + ':' + pad2(d.getSeconds())
  )
}
function batchName(id) {
  const n = Number(id || 0)
  if (!n) return '全部题目'
  const b = batchOptions.value.find(x => Number(x.id) === n)
  if (b && b.name) return b.name
  return '批次 #' + n
}
function batchOptionLabel(b) {
  return '#' + b.id + ' ' + (b.name || '未命名批次')
}
function clampPercent(v) {
  const n = Number(v)
  if (!Number.isFinite(n)) return 0
  return Math.min(100, Math.max(0, n))
}
function rateColor(v) {
  const n = Number(v) || 0
  if (n >= 80) return '#67c23a'
  if (n >= 60) return '#e6a23c'
  return '#f56c6c'
}
function rankClass(rank) {
  const n = Number(rank)
  if (n === 1) return 'rank-1'
  if (n === 2) return 'rank-2'
  if (n === 3) return 'rank-3'
  return 'rank-other'
}
function safeFileName(name) {
  return String(name || '成绩分析')
    .replace(/[\\/:*?"<>|\r\n]+/g, '_')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 80) || '成绩分析'
}

/* ---------------- 数据加载 ---------------- */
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

async function loadBatchOptions(cid) {
  const seq = ++metaSeq
  let list = []
  try {
    const res = await bizGet('batch/list', { classroomId: cid, sortBy: 'id' })
    list = Array.isArray(res?.data) ? res.data.slice() : []
  } catch (e) {
    list = []
  }
  if (seq !== metaSeq || Number(cid) !== Number(classroomId.value)) return false
  list.sort((a, b) => Number(b.id) - Number(a.id))
  batchOptions.value = list
  // 默认：软件工程（id=1）优先选“第12周随堂测”（batch 2）；其他课堂取最新批次；无批次则全部题目
  let next = 0
  if (Number(cid) === 1 && list.some(b => Number(b.id) === 2)) next = 2
  else if (list.length) next = Number(list[0].id)
  batchId.value = next
  return true
}

async function queryGrades() {
  if (!classroomId.value) return
  const seq = ++querySeq
  const cid = Number(classroomId.value)
  const bid = Number(batchId.value || 0)
  const kw = String(keyword.value || '').trim()
  const sb = sortBy.value
  loading.value = true
  error.value = ''
  result.value = null
  detailOpen.value = false
  try {
    const res = await bizGet('grade/analysis', { classroomId: cid, batchId: bid, keyword: kw, sortBy: sb })
    if (seq !== querySeq) return
    if (!res || res.code !== 200) {
      error.value = res?.msg || '成绩查询失败，请稍后重试'
      return
    }
    const data = res.data || {}
    data.grades = Array.isArray(data.grades) ? data.grades : []
    data.questions = Array.isArray(data.questions) ? data.questions : []
    data.bands = data.bands && typeof data.bands === 'object' ? data.bands : {}
    result.value = data
    activeClass.value = cid
    activeBatchId.value = bid
    activeKeyword.value = kw
    activeSortBy.value = sb
    activeAt.value = new Date().toLocaleString('zh-CN', { hour12: false })
    page.value = 1
    // 批次列表接口失败时，用分析接口返回的批次兜底（仅含 id 与 startTime）
    if (!batchOptions.value.length && Array.isArray(data.batches) && data.batches.length) {
      batchOptions.value = data.batches
        .slice()
        .sort((a, b) => Number(b.id) - Number(a.id))
        .map(b => ({ ...b, name: '' }))
    }
    applyPublication(data.publication)
  } catch (e) {
    if (seq === querySeq) {
      error.value = e?.message || '成绩查询失败，请稍后重试'
      result.value = null
    }
  } finally {
    if (seq === querySeq) loading.value = false
  }
}

async function initPage() {
  error.value = ''
  await loadClassrooms()
  if (!classrooms.value.length) {
    error.value = '课堂列表为空或加载失败：请先到「建课与课堂」创建课堂，或点击「重新加载」重试。'
    return
  }
  if (!classrooms.value.some(c => Number(c.id) === Number(classroomId.value))) {
    classroomId.value = classrooms.value[0].id
  }
  const selected = classrooms.value.find(c => Number(c.id) === Number(classroomId.value))
  if (selected) setCurrentClassroom(selected)
  const ok = await loadBatchOptions(Number(classroomId.value))
  if (ok) await queryGrades()
}

async function onClassroomChange(cid) {
  const cls = classrooms.value.find(c => Number(c.id) === Number(cid))
  if (cls) setCurrentClassroom(cls)
  keyword.value = ''
  sortBy.value = 'score'
  page.value = 1
  error.value = ''
  querySeq++
  loading.value = false
  result.value = null
  activeClass.value = 0
  activeBatchId.value = 0
  publication.value = {}
  const ok = await loadBatchOptions(Number(cid))
  if (ok) await queryGrades()
}

async function onBatchChange() {
  page.value = 1
  await queryGrades()
}

async function onQuery() {
  page.value = 1
  await queryGrades()
}

async function onReset() {
  if (!classrooms.value.length) {
    error.value = '暂无可选课堂，请先到「建课与课堂」创建课堂。'
    return
  }
  keyword.value = ''
  sortBy.value = 'score'
  page.value = 1
  const ok = await loadBatchOptions(Number(classroomId.value))
  if (ok) await queryGrades()
}

/* ---------------- 详情 ---------------- */
function openDetail(row) {
  detailRow.value = row
  detailOpen.value = true
}

/* ---------------- 导出 CSV（前端生成，后端无 export 接口） ---------------- */
function csvCell(value) {
  let text = String(value == null ? '' : value)
  if (/^[=+@\-\t\r\n]/.test(text)) text = "'" + text
  return '"' + text.replace(/"/g, '""') + '"'
}

function downloadCsv() {
  const data = result.value
  if (!data || !data.grades.length) {
    ElMessage.warning('暂无可导出的成绩')
    return
  }
  const headers = ['账号', '姓名', '班级排名', '得分', '满分', '正确率', '异常']
  const rows = data.grades.map(g => [
    g.account,
    g.name,
    g.rank,
    g.score,
    g.maxScore,
    g.correctRate + '%',
    g.abnormal ? '重复提交' : ''
  ])
  const content = [headers, ...rows].map(r => r.map(csvCell).join(',')).join('\r\n')
  const blob = new Blob(['\uFEFF' + content + '\r\n'], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = safeFileName(activeClassroomName.value + '_' + batchName(activeBatchId.value) + '_成绩分析.csv')
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1500)
  ElMessage.success('成绩 CSV 已生成，开始下载')
}

/* ---------------- 打印班级成绩单 ---------------- */
function printReport() {
  const data = result.value
  if (!data || !data.grades.length) {
    ElMessage.warning('暂无可打印的成绩')
    return
  }
  const s = summary.value
  const title = '班级成绩单 · ' + activeClassroomName.value
  let sub = batchName(activeBatchId.value) + ' ｜ 共 ' + s.n + ' 人'
  if (activeKeyword.value) sub += ' ｜ 筛选：' + activeKeyword.value
  sub += ' ｜ 排序：' + sortLabel(activeSortBy.value)
  let html = printHeader(title, sub)
  html += '<div class="kv">' +
    '<div><b>参考人数：</b>' + s.n + ' 人</div>' +
    '<div><b>平均分：</b>' + s.avgScore + ' / ' + s.maxScore + '</div>' +
    '<div><b>平均正确率：</b>' + s.avgRate + '%</div>' +
    '<div><b>最高分：</b>' + s.top + ' 分</div>' +
    '<div><b>重复提交标记：</b>' + s.abnormal + ' 人</div>' +
    '</div>'
  html += '<h2>学生成绩</h2><table><thead><tr><th>排名</th><th>账号</th><th>姓名</th><th>得分</th><th>正确率</th><th>异常</th></tr></thead><tbody>'
  html += data.grades.map(g =>
    '<tr><td>' + esc(g.rank) + '</td><td>' + esc(g.account) + '</td><td>' + esc(g.name) + '</td><td>' +
    esc(g.score) + ' / ' + esc(g.maxScore) + '</td><td>' + esc(g.correctRate) + '%</td><td>' +
    (g.abnormal ? '重复提交' : '') + '</td></tr>'
  ).join('')
  html += '</tbody></table>'
  html += '<h2>学生正确率分布</h2><table><thead><tr><th>正确率区间</th><th>人数</th><th>占比</th></tr></thead><tbody>'
  html += bandRows.value.map(b =>
    '<tr><td>' + esc(b.label) + '</td><td>' + b.count + ' 人</td><td>' + b.pct + '%</td></tr>'
  ).join('')
  html += '</tbody></table>'
  if (questionRows.value.length) {
    html += '<h2>逐题正确率</h2><table><thead><tr><th>#</th><th>题目</th><th>作答人数</th><th>正确率</th></tr></thead><tbody>'
    html += questionRows.value.map((q, i) =>
      '<tr><td>' + (i + 1) + '</td><td>' + esc(q.title) + '</td><td>' + esc(q.answerCount) + ' 人</td><td>' +
      esc(q.correctRate) + '%</td></tr>'
    ).join('')
    html += '</tbody></table>'
  }
  html += '<div class="meta">说明：班级排名按总分降序计算（并列同名次）；正确率 = 答对题数 ÷ 已作答题目数；成绩仅用于教学反馈。</div>'
  printHtml('班级成绩单', html)
}

/* ---------------- 成绩公示 ---------------- */
function resetPubForm() {
  const now = new Date()
  const end = new Date(now.getTime() + 7 * 24 * 3600 * 1000)
  now.setSeconds(0, 0)
  end.setSeconds(0, 0)
  pubForm.startTime = fmtDateTime(now)
  pubForm.endTime = fmtDateTime(end)
  pubForm.showScore = true
  pubForm.showRank = true
  pubForm.showDetail = false
}

function applyPublication(pub) {
  if (pub && pub.classroomId) {
    publication.value = { ...pub }
    pubForm.startTime = pub.startTime || ''
    pubForm.endTime = pub.endTime || ''
    pubForm.showScore = !!pub.showScore
    pubForm.showRank = !!pub.showRank
    pubForm.showDetail = !!pub.showDetail
  } else {
    publication.value = {}
    resetPubForm()
  }
}

async function savePublication() {
  if (savingPub.value || withdrawing.value) return
  if (!activeClass.value || !result.value) {
    ElMessage.warning('请先查询成绩后再保存公示')
    return
  }
  if (!pubForm.startTime || !pubForm.endTime) {
    ElMessage.warning('请填写公示开始与结束时间')
    return
  }
  if (pubForm.endTime <= pubForm.startTime) {
    ElMessage.warning('公示结束时间必须晚于开始时间')
    return
  }
  if (!pubForm.showScore && !pubForm.showRank && !pubForm.showDetail) {
    ElMessage.warning('至少选择一项公示范围（分数 / 排名 / 逐题得分）')
    return
  }
  try {
    await ElMessageBox.confirm(
      '保存后将覆盖本课堂原有的公示配置，学生在公示期内只能看到自己的成绩。确定保存？',
      '保存公示',
      { type: 'warning', confirmButtonText: '确定保存', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  const payload = {
    classroomId: Number(activeClass.value),
    batchId: Number(activeBatchId.value || 0),
    startTime: pubForm.startTime,
    endTime: pubForm.endTime,
    showScore: !!pubForm.showScore,
    showRank: !!pubForm.showRank,
    showDetail: !!pubForm.showDetail
  }
  savingPub.value = true
  try {
    const res = await bizPut('grade/publication', payload)
    if (res?.code === 200) {
      ElMessage.success(res.msg || '公示已保存')
      publication.value = { ...payload }
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    savingPub.value = false
  }
}

async function withdrawPublication() {
  if (withdrawing.value || savingPub.value) return
  if (!pubConfigured.value || !activeClass.value) return
  try {
    await ElMessageBox.confirm(
      '撤回后，学生将立即看不到本课堂的公示成绩。确定撤回？',
      '撤回公示',
      { type: 'warning', confirmButtonText: '确定撤回', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  withdrawing.value = true
  try {
    const res = await bizDel('grade/publication', { classroomId: Number(activeClass.value) })
    if (res?.code === 200) {
      ElMessage.success(res.msg || '公示已撤回')
      publication.value = {}
      resetPubForm()
    }
  } catch (e) {
    // 请求拦截器已提示错误信息
  } finally {
    withdrawing.value = false
  }
}

onMounted(initPage)
</script>

<style scoped>
.grade-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.mt10 { margin-top: 10px; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }
.muted { color: #909399; }

.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; gap: 8px; flex-wrap: wrap; }

.filter-form { display: flex; flex-wrap: wrap; align-items: flex-start; }
.filter-form :deep(.el-form-item) { margin-right: 16px; margin-bottom: 12px; }
.tip-line { color: #7b8798; font-size: 13px; line-height: 1.7; }

.state-card { border-radius: 10px; }
.loading-box { height: 150px; }
.loading-box :deep(.el-loading-spinner) { margin-top: 0; top: 45%; }

.report-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 12px; }
.report-title { font-size: 18px; font-weight: 700; color: #1f2d3d; line-height: 1.5; }
.report-meta { margin-top: 4px; font-size: 12px; color: #909399; display: flex; flex-wrap: wrap; align-items: center; gap: 4px 8px; line-height: 1.6; }
.report-meta b { color: #606266; font-weight: 600; }
.report-meta .dot { color: #c0c4cc; }
.meta-filter { padding: 0 7px; border-radius: 8px; background: #f4f6fa; color: #606266; line-height: 20px; }
.report-actions { display: flex; gap: 8px; flex-wrap: wrap; }

.summary-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px; margin-bottom: 14px; }
.summary-tile { position: relative; padding: 12px 14px; border-radius: 10px; background: #f7f9fc; border: 1px solid #edf1f7; overflow: hidden; }
.summary-tile::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 4px; background: #409eff; }
.summary-tile.tile-blue::before { background: #409eff; }
.summary-tile.tile-cyan::before { background: #17a2b8; }
.summary-tile.tile-green::before { background: #67c23a; }
.summary-tile.tile-orange::before { background: #e6a23c; }
.summary-tile.tile-red::before { background: #f56c6c; }
.tile-label { font-size: 12px; color: #909399; }
.tile-value { font-size: 25px; font-weight: 700; color: #1f2d3d; line-height: 1.35; margin-top: 2px; }
.tile-value .unit { font-size: 12px; font-weight: 400; color: #909399; margin-left: 3px; }
.tile-sub { font-size: 12px; color: #909399; line-height: 1.5; margin-top: 1px; }

.chart-grid { display: grid; grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.25fr); gap: 12px; }
.chart-panel { padding: 12px 14px; border: 1px solid #edf1f7; border-radius: 10px; background: #fff; min-height: 170px; }
.panel-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.panel-title { font-size: 14px; font-weight: 700; color: #1f2d3d; }
.panel-sub { margin-left: 8px; font-size: 12px; color: #909399; }

.band-list { padding-top: 2px; }
.band-row { display: flex; align-items: center; gap: 10px; margin: 13px 0; }
.band-label { flex: none; width: 98px; font-size: 13px; color: #606266; line-height: 1.4; }
.bar-track { flex: 1; min-width: 40px; height: 12px; border-radius: 6px; background: #f0f2f5; overflow: hidden; }
.bar-fill { height: 100%; border-radius: 6px; transition: width 0.35s ease; min-width: 0; }
.bar-fill.fill-danger { background: linear-gradient(90deg, #f89898, #f56c6c); }
.bar-fill.fill-warning { background: linear-gradient(90deg, #f3d19e, #e6a23c); }
.bar-fill.fill-success { background: linear-gradient(90deg, #95d475, #67c23a); }
.band-num { flex: none; width: 94px; text-align: right; font-size: 13px; color: #606266; }
.band-num b { color: #1f2d3d; font-size: 15px; }
.band-num .pct { color: #909399; font-size: 12px; margin-left: 2px; }

.q-chart { padding-top: 1px; }
.q-row { margin-bottom: 11px; }
.q-row:last-child { margin-bottom: 2px; }
.q-head { display: flex; align-items: center; gap: 6px; margin-bottom: 4px; min-width: 0; }
.q-index { flex: none; font-family: Consolas, monospace; font-size: 12px; font-weight: 700; color: #409eff; }
.q-title { flex: 1; min-width: 0; font-size: 13px; color: #303133; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.q-rate { flex: none; font-size: 13px; font-weight: 700; }
.q-rate.tone-success { color: #529b2e; }
.q-rate.tone-warning { color: #b88230; }
.q-rate.tone-danger { color: #c45656; }
.q-bar-line { display: flex; align-items: center; gap: 10px; }
.q-count { flex: none; width: 72px; text-align: right; font-size: 12px; color: #909399; }

.list-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 10px; }
.list-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.count-text { font-size: 13px; font-weight: 400; color: #909399; margin-left: 8px; }
.list-tools { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.scope-chip { display: inline-block; padding: 2px 10px; border-radius: 10px; font-size: 12px; color: #1677ff; background: #eef5ff; line-height: 20px; }
.scope-chip.subtle { color: #606266; background: #f4f4f5; }

.stu-name { font-size: 13px; font-weight: 600; color: #303133; line-height: 1.5; }
.stu-sub { font-size: 12px; color: #909399; line-height: 1.5; }
.score-num { font-size: 17px; font-weight: 700; color: #1f2d3d; }
.score-max { font-size: 12px; color: #909399; }
.rate-cell { display: flex; align-items: center; gap: 8px; }
.rate-cell :deep(.el-progress) { flex: 1; min-width: 50px; }
.rate-num { flex: none; width: 48px; text-align: right; font-size: 13px; color: #606266; font-weight: 600; }
.rank-badge { display: inline-flex; align-items: center; justify-content: center; min-width: 28px; height: 28px; padding: 0 5px; border-radius: 14px; font-size: 13px; font-weight: 700; line-height: 1; background: #f4f4f5; color: #606266; box-sizing: border-box; }
.rank-badge.rank-1 { background: linear-gradient(135deg, #ffe08a, #f0b429); color: #7a4b00; box-shadow: 0 1px 3px rgba(240, 180, 41, 0.35); }
.rank-badge.rank-2 { background: linear-gradient(135deg, #e8edf3, #b8c4d4); color: #44546a; }
.rank-badge.rank-3 { background: linear-gradient(135deg, #f6d6b8, #d99a6c); color: #6b3a12; }

.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }
.foot-note { margin-top: 8px; font-size: 12px; color: #909399; line-height: 1.65; }

.pub-card { border-radius: 10px; }
.pub-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.section-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.section-sub { margin-left: 8px; font-size: 12px; color: #909399; }
.pub-head-tags { display: flex; gap: 6px; align-items: center; flex-wrap: wrap; }
.pub-status-box { padding: 11px 14px; border-radius: 9px; background: #f7f9fc; border: 1px solid #edf1f7; border-left: 4px solid #c0c4cc; }
.pub-status-box.state-active { background: #f0f9eb; border-color: #e1f3d8; border-left-color: #67c23a; }
.pub-status-box.state-pending { background: #fdf6ec; border-color: #faecd8; border-left-color: #e6a23c; }
.pub-status-box.state-expired { background: #f4f4f5; border-color: #e9e9eb; border-left-color: #909399; }
.pub-status-box.state-configured { background: #f0f9eb; border-color: #e1f3d8; border-left-color: #67c23a; }
.pub-status-main { display: flex; align-items: center; gap: 6px 14px; flex-wrap: wrap; font-size: 13px; color: #606266; line-height: 1.65; }
.pub-dot { flex: none; width: 8px; height: 8px; border-radius: 50%; background: #c0c4cc; }
.state-active .pub-dot, .state-configured .pub-dot { background: #67c23a; box-shadow: 0 0 0 3px rgba(103, 194, 58, 0.15); }
.state-pending .pub-dot { background: #e6a23c; box-shadow: 0 0 0 3px rgba(230, 162, 60, 0.15); }
.pub-status-title { font-size: 14px; font-weight: 700; color: #1f2d3d; }
.pub-info b { color: #1f2d3d; font-weight: 600; }
.pub-status-hint { margin-top: 4px; font-size: 12px; color: #909399; line-height: 1.6; }

.pub-form { margin-top: 12px; }
.pub-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 24px; }
.pub-form :deep(.el-form-item) { margin-bottom: 14px; }
.pub-form :deep(.el-checkbox) { margin-right: 16px; }
.pub-label-text { font-size: 13px; color: #303133; line-height: 32px; }
.pub-label-text .muted { font-size: 12px; margin-left: 4px; }
.pub-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 2px; }
.pub-actions-hint { font-size: 12px; color: #909399; line-height: 1.6; margin-left: 2px; }
.pub-foot-note { margin-top: 8px; font-size: 12px; color: #909399; line-height: 1.65; }

.detail-top { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
.detail-who { display: flex; align-items: baseline; gap: 8px; }
.detail-name { font-size: 17px; font-weight: 700; color: #1f2d3d; }
.detail-account { font-size: 12px; color: #909399; }
.detail-tags { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.detail-desc { margin-bottom: 10px; }
.detail-q-title { font-size: 13px; color: #303133; line-height: 1.55; }
.detail-foot { margin-top: 10px; font-size: 12px; color: #909399; line-height: 1.6; }
.opt-pill { display: inline-block; min-width: 26px; padding: 1px 8px; border-radius: 5px; font-weight: 600; font-size: 13px; color: #1f2d3d; background: #f0f4fa; border: 1px solid #e3ebf5; line-height: 20px; }
.opt-pill.empty { color: #909399; font-weight: 400; background: #f7f7f7; border-color: #eee; }

@media (max-width: 1200px) {
  .summary-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .chart-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 900px) {
  .summary-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .hero-sub { display: block; margin-left: 0; margin-top: 4px; }
  .pub-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 560px) {
  .summary-grid { grid-template-columns: minmax(0, 1fr); }
}
</style>
