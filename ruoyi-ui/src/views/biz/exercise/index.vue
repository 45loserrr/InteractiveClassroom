<template>
  <div class="app-container biz-page">
    <!-- 顶部：标题与全局操作 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">题库管理</span>
            <span class="hero-sub">模块 21 · 发题 / 题库查询 / 学情统计</span>
          </div>
          <div class="hero-actions">
            <el-button icon="View" @click="openPreview">学生端题目预览</el-button>
            <el-button icon="Download" :loading="exporting === 'student'" @click="exportBank('student')">导出学生版</el-button>
            <el-button icon="Download" :loading="exporting === 'answer'" @click="exportBank('answer')">导出答案版</el-button>
            <el-button icon="Printer" @click="printBank">打印题目卡</el-button>
            <el-button type="primary" icon="Plus" @click="openCreate">发布题目</el-button>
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
          <el-button icon="Refresh" circle :loading="reloading" title="刷新课堂与题库" @click="reloadAll" />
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
        title="还没有课堂，请先到「建课与课堂」创建课堂，再回来发布题目。"
      />
      <div class="tip-line">
        题库按课堂管理：发布、编辑、删除与复制都针对所选课堂；答题数与正确率来自学生作答记录。
        当前后端支持单选题（4 个选项）与判断题（2 个选项），答案均为唯一正确项。
      </div>
    </el-card>

    <!-- 题库统计 -->
    <el-card v-loading="statsLoading" shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div>
            <span class="card-title">题库统计</span>
            <span class="card-sub">统计范围：{{ stats.scope || currentClassroom?.name || '—' }}（当前课堂）</span>
          </div>
          <el-button text type="primary" icon="DataLine" @click="statsDetailOpen = true">逐题正确率</el-button>
        </div>
      </template>

      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">题目总数</div>
          <div class="stat-value">{{ num(stats.total) }}<span class="stat-unit">道</span></div>
          <div class="stat-foot">当前课堂题库</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">答题次数</div>
          <div class="stat-value">{{ num(stats.answerCount) }}<span class="stat-unit">次</span></div>
          <div class="stat-foot">学生累计作答</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">答对次数</div>
          <div class="stat-value">{{ num(stats.rightCount) }}<span class="stat-unit">次</span></div>
          <div class="stat-foot">选择正确答案</div>
        </div>
        <div class="stat-card accent">
          <div class="stat-label">总体正确率</div>
          <div class="stat-value">{{ fmtRate(stats.accuracy) }}<span class="stat-unit">%</span></div>
          <div class="stat-foot">
            <el-progress
              :percentage="clampPct(stats.accuracy)"
              :stroke-width="6"
              :show-text="false"
              :color="rateColor(stats.accuracy)"
            />
          </div>
        </div>
      </div>

      <div class="dist-grid">
        <div class="dist-panel">
          <div class="dist-title">题型分布</div>
          <div v-if="typeDist.length" class="dist-list">
            <div v-for="it in typeDist" :key="it.key" class="dist-row">
              <div class="dist-label"><span>{{ it.label }}</span><span class="dist-num">{{ it.count }} 道</span></div>
              <el-progress :percentage="it.pct" :stroke-width="10" :show-text="false" :color="it.color" />
            </div>
          </div>
          <div v-else class="empty-mini">暂无题目数据</div>
        </div>
        <div class="dist-panel">
          <div class="dist-title">难度分布</div>
          <div v-if="diffDist.length" class="dist-list">
            <div v-for="it in diffDist" :key="it.key" class="dist-row">
              <div class="dist-label"><span>{{ it.label }}</span><span class="dist-num">{{ it.count }} 道</span></div>
              <el-progress :percentage="it.pct" :stroke-width="10" :show-text="false" :color="it.color" />
            </div>
          </div>
          <div v-else class="empty-mini">暂无题目数据</div>
        </div>
        <div class="dist-panel">
          <div class="dist-title">知识点分布 <span class="dist-sub">TOP 6</span></div>
          <div v-if="knowDist.length" class="dist-list">
            <div v-for="(it, i) in knowDist" :key="it.label + i" class="dist-row">
              <div class="dist-label"><span class="dist-know" :title="it.label">{{ it.label }}</span><span class="dist-num">{{ it.count }} 道</span></div>
              <el-progress :percentage="it.pct" :stroke-width="10" :show-text="false" :color="it.color" />
            </div>
          </div>
          <div v-else class="empty-mini">暂无知识点数据</div>
        </div>
      </div>
    </el-card>

    <!-- 题库查询 -->
    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div>
            <span class="card-title">题库查询</span>
            <span class="card-sub">筛选结果 {{ rows.length }} 道 · 支持题干、题型、难度、知识点与排序</span>
          </div>
        </div>
      </template>

      <el-form :inline="true" :model="query" class="query-form" @submit.prevent>
        <el-form-item label="关键词">
          <el-input
            v-model="query.keyword"
            placeholder="模糊匹配题干"
            clearable
            style="width: 190px"
            @keyup.enter="searchBank"
            @clear="searchBank"
          />
        </el-form-item>
        <el-form-item label="题型">
          <el-select v-model="query.type" placeholder="全部题型" clearable style="width: 122px" @change="searchBank">
            <el-option label="单选题" value="single" />
            <el-option label="判断题" value="judge" />
          </el-select>
        </el-form-item>
        <el-form-item label="难度">
          <el-select v-model="query.difficulty" placeholder="全部难度" clearable style="width: 122px" @change="searchBank">
            <el-option label="简单" value="easy" />
            <el-option label="中等" value="normal" />
            <el-option label="困难" value="hard" />
          </el-select>
        </el-form-item>
        <el-form-item label="知识点">
          <el-input
            v-model="query.knowledge"
            placeholder="如 需求"
            clearable
            style="width: 132px"
            @keyup.enter="searchBank"
            @clear="searchBank"
          />
        </el-form-item>
        <el-form-item label="范围">
          <el-select v-model="query.scope" style="width: 142px" @change="searchBank">
            <el-option label="当前课堂" value="current" />
            <el-option label="我的全部课堂" value="all" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 112px" @change="searchBank">
            <el-option label="按编号" value="id" />
            <el-option label="按题干" value="title" />
            <el-option label="按题型" value="type" />
            <el-option label="按难度" value="difficulty" />
            <el-option label="按知识点" value="knowledge" />
          </el-select>
        </el-form-item>
        <el-form-item label="方向">
          <el-select v-model="query.order" style="width: 96px" @change="searchBank">
            <el-option label="倒序" value="desc" />
            <el-option label="正序" value="asc" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="searchBank">查询</el-button>
          <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <div class="toolbar-left">
          <el-button type="primary" icon="Plus" @click="openCreate">发布题目</el-button>
          <el-button icon="CopyDocument" :disabled="!selectedRows.length" @click="openBulkCopy">
            复制所选到目标课堂
          </el-button>
          <span class="picked-text">已选 <b>{{ selectedRows.length }}</b> 道</span>
        </div>
        <span class="current-class">当前课堂：<b>{{ currentClassroom?.name || '—' }}</b> · 共 {{ rows.length }} 道</span>
      </div>

      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="pagedRows"
        row-key="id"
        border
        stripe
        class="bank-table"
        @selection-change="onSelectionChange"
      >
        <el-table-column type="selection" width="46" align="center" :reserve-selection="true" />
        <el-table-column label="编号" prop="id" width="64" align="center" />
        <el-table-column label="课堂" min-width="108" show-overflow-tooltip>
          <template #default="{ row }">{{ row.classroomName || '—' }}</template>
        </el-table-column>
        <el-table-column label="题型" width="84" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.type === 'judge' ? 'warning' : 'primary'" effect="plain">
              {{ typeText(row.type) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="难度" width="76" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="diffTag(row.difficulty)" effect="light">{{ diffText(row.difficulty) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="知识点" min-width="100" show-overflow-tooltip>
          <template #default="{ row }">{{ row.knowledge || '—' }}</template>
        </el-table-column>
        <el-table-column label="题干" min-width="260" show-overflow-tooltip>
          <template #default="{ row }"><span class="q-title-cell">{{ row.title }}</span></template>
        </el-table-column>
        <el-table-column label="答案" width="64" align="center">
          <template #default="{ row }"><span class="answer-chip">{{ row.answer || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="答题数" width="76" align="center">
          <template #default="{ row }">{{ statOf(row) ? statOf(row).answerCount : '—' }}</template>
        </el-table-column>
        <el-table-column label="正确率" width="122" align="center">
          <template #default="{ row }">
            <div v-if="statOf(row)" class="rate-cell">
              <el-progress
                :percentage="clampPct(statOf(row).accuracy)"
                :stroke-width="6"
                :show-text="false"
                :color="rateColor(statOf(row).accuracy)"
              />
              <span class="rate-num">{{ statOf(row).accuracy }}%</span>
            </div>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="164" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="openRowCopy(row)">复制</el-button>
            <el-button link type="danger" @click="removeRow(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">
            {{ classrooms.length ? '当前条件下没有题目，换个关键词筛选，或点「发布题目」新增一道。' : '请先创建课堂并选择课堂。' }}
          </div>
        </template>
      </el-table>

      <div class="pager-line">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[5, 10, 20, 50]"
          :total="rows.length"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="page = 1"
        />
      </div>
      <div v-if="query.scope === 'all'" class="tip-line">
        提示：在「我的全部课堂」范围下，答题数与正确率只显示当前课堂（{{ currentClassroom?.name || '—' }}）题目的统计；切换到对应课堂即可查看其他课堂的作答数据。
      </div>
    </el-card>

    <!-- 发布 / 编辑题目 -->
    <el-dialog
      v-model="formOpen"
      :title="formTitle"
      width="780px"
      append-to-body
      :close-on-click-modal="false"
      @closed="onFormClosed"
    >
      <el-form label-width="78px" @submit.prevent>
        <div class="form-grid">
          <el-form-item label="题型" required>
            <el-radio-group v-model="form.type" @change="onTypeChange">
              <el-radio-button value="single">单选题</el-radio-button>
              <el-radio-button value="judge">判断题</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="难度" required>
            <el-select v-model="form.difficulty" style="width: 150px">
              <el-option label="简单" value="easy" />
              <el-option label="中等" value="normal" />
              <el-option label="困难" value="hard" />
            </el-select>
          </el-form-item>
        </div>

        <el-form-item label="题干" required>
          <el-input
            v-model="form.title"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：下列关于软件需求的说法，正确的是（　）"
          />
        </el-form-item>

        <el-form-item label="选项" required>
          <div class="opt-list">
            <div v-for="idx in visibleOptionIndexes" :key="idx" class="opt-row">
              <span class="opt-key">{{ LETTERS[idx] }}</span>
              <el-input v-model="form.options[idx]" :placeholder="'选项 ' + LETTERS[idx]" maxlength="200" />
              <el-radio v-model="form.answer" :value="LETTERS[idx]" class="opt-answer">正确答案</el-radio>
            </div>
            <div class="field-tip">
              {{ form.type === 'judge' ? '判断题固定两个选项，默认 A=正确、B=错误，可按需修改；请点选一个正确答案。' : '单选题需填满 A、B、C、D 四个选项，并点选一个正确答案。' }}
            </div>
          </div>
        </el-form-item>

        <div class="form-grid">
          <el-form-item label="知识点">
            <el-input v-model="form.knowledge" maxlength="100" placeholder="例如：需求分析" />
          </el-form-item>
          <el-form-item label="所属课堂">
            <el-input :model-value="formClassroomName" disabled />
          </el-form-item>
        </div>

        <el-form-item label="解析">
          <el-input
            v-model="form.analysis"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="讲评要点，可留空；学生端作答后可见"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <span class="dialog-foot-tip">
            {{ editingId ? '正在编辑编号 ' + editingId : '将发布到「' + (currentClassroom?.name || '—') + '」' }}
          </span>
          <div>
            <el-button @click="formOpen = false">取消</el-button>
            <el-button type="primary" :loading="saving" @click="saveQuestion">
              {{ editingId ? '保存修改' : '发布题目' }}
            </el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 复制到目标课堂 -->
    <el-dialog v-model="copyOpen" title="复制题目到目标课堂" width="560px" append-to-body :close-on-click-modal="false">
      <div class="copy-info">
        <div>已选 <b>{{ copyIds.length }}</b> 道题，来源课堂：<b class="copy-src">{{ copySourceNames }}</b></div>
        <div class="field-tip">
          复制会生成带答案与解析的新题，原题及作答记录不变；同一道题不能复制到它当前所在的课堂。
        </div>
      </div>
      <el-form label-width="84px" @submit.prevent>
        <el-form-item label="目标课堂" required>
          <el-select
            v-model="copyTargetId"
            placeholder="选择目标课堂"
            style="width: 100%"
            :disabled="!copyTargets.length"
          >
            <el-option v-for="c in copyTargets" :key="c.id" :label="classroomLabel(c)" :value="c.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <el-alert
        v-if="!copyTargets.length"
        type="warning"
        :closable="false"
        show-icon
        title="没有可复制的目标课堂，请先到「建课与课堂」新建课堂。"
      />
      <template #footer>
        <el-button @click="copyOpen = false">取消</el-button>
        <el-button type="primary" icon="CopyDocument" :loading="copySaving" :disabled="!copyTargets.length" @click="doCopy">
          确认复制
        </el-button>
      </template>
    </el-dialog>

    <!-- 学生端题目预览（/exercise/list 简表，不含答案） -->
    <el-dialog
      v-model="previewOpen"
      :title="'学生端题目预览 · ' + (currentClassroom?.name || '')"
      width="840px"
      append-to-body
    >
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="以下内容来自 /biz/exercise/list：只有题干与选项，不含答案、解析和知识点，与作业选题使用的简表一致。"
      />
      <div v-loading="previewLoading" class="preview-body">
        <el-table v-if="previewRows.length" :data="previewRows" border size="small" max-height="430">
          <el-table-column label="编号" prop="id" width="60" align="center" />
          <el-table-column label="题型" width="76" align="center">
            <template #default="{ row }">{{ typeText(row.type) }}</template>
          </el-table-column>
          <el-table-column label="难度" width="70" align="center">
            <template #default="{ row }">{{ diffText(row.difficulty) }}</template>
          </el-table-column>
          <el-table-column label="题干" min-width="210">
            <template #default="{ row }">{{ row.title }}</template>
          </el-table-column>
          <el-table-column label="选项" min-width="260">
            <template #default="{ row }">
              <div v-for="o in optionRows(row.options, row.type)" :key="o.letter" class="preview-opt">
                {{ o.letter }}. {{ o.text }}
              </div>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-else-if="!previewLoading" :image-size="64" description="当前课堂还没有题目" />
      </div>
      <template #footer>
        <el-button icon="Refresh" :loading="previewLoading" @click="loadPreview">刷新预览</el-button>
        <el-button @click="previewOpen = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 逐题正确率 -->
    <el-dialog
      v-model="statsDetailOpen"
      :title="'逐题正确率 · ' + (stats.scope || '当前课堂')"
      width="900px"
      append-to-body
    >
      <div class="dialog-actions">
        <el-button size="small" icon="Refresh" :loading="statsLoading" @click="loadStats">刷新统计</el-button>
        <span class="field-tip">按学生答题记录实时统计；还没有作答的题正确率显示为 0%。</span>
      </div>
      <el-table v-if="(stats.details || []).length" :data="stats.details" border size="small" max-height="470">
        <el-table-column label="编号" prop="id" width="60" align="center" />
        <el-table-column label="题干" min-width="250" show-overflow-tooltip>
          <template #default="{ row }">{{ row.title }}</template>
        </el-table-column>
        <el-table-column label="题型" width="76" align="center">
          <template #default="{ row }">{{ typeText(row.type) }}</template>
        </el-table-column>
        <el-table-column label="难度" width="70" align="center">
          <template #default="{ row }">{{ diffText(row.difficulty) }}</template>
        </el-table-column>
        <el-table-column label="答题数" width="76" align="center" prop="answerCount" />
        <el-table-column label="答对" width="66" align="center" prop="rightCount" />
        <el-table-column label="正确率" width="176">
          <template #default="{ row }">
            <div class="rate-cell">
              <el-progress
                :percentage="clampPct(row.accuracy)"
                :stroke-width="8"
                :show-text="false"
                :color="rateColor(row.accuracy)"
              />
              <span class="rate-num">{{ row.accuracy }}%</span>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-else :image-size="64" description="还没有题目统计，先发布题目并让学生作答" />
      <template #footer>
        <el-button @click="statsDetailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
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

const LETTERS = ['A', 'B', 'C', 'D']
const TYPE_TEXT = { single: '单选题', judge: '判断题' }
const DIFF_TEXT = { easy: '简单', normal: '中等', hard: '困难' }
const DIFF_TAG = { easy: 'success', normal: 'warning', hard: 'danger' }
const KNOW_COLORS = ['#7c5cff', '#409eff', '#36cfc9', '#67c23a', '#e6a23c', '#f56c6c']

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

async function onClassroomChange() {
  const c = classrooms.value.find(x => x.id === currentId.value)
  if (c) setCurrentClassroom(c)
  Object.assign(query, {
    keyword: '',
    type: '',
    difficulty: '',
    knowledge: '',
    scope: 'current',
    sortBy: 'id',
    order: 'desc'
  })
  page.value = 1
  clearPick()
  await Promise.all([loadBank(), loadStats()])
}

async function reloadAll() {
  reloading.value = true
  try {
    await loadClassrooms()
    await Promise.all([loadBank(), loadStats()])
  } finally {
    reloading.value = false
  }
}

/* ------------------------------ 统计 ------------------------------ */
const stats = ref({})
const statsLoading = ref(false)
const statsDetailOpen = ref(false)

const statsMap = computed(() => {
  const map = {}
  for (const d of stats.value.details || []) map[d.id] = d
  return map
})

function statOf(row) {
  if (!row || row.classroomId !== currentId.value) return null
  return statsMap.value[row.id] || null
}

function num(v) {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}
function fmtRate(v) {
  const n = Number(v)
  return Number.isFinite(n) ? Math.round(n * 10) / 10 : 0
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

function buildDist(map, order, labelMap, colorMap) {
  const src = map || {}
  const keys = [
    ...order.filter(k => Object.prototype.hasOwnProperty.call(src, k)),
    ...Object.keys(src).filter(k => !order.includes(k))
  ]
  const total = Object.values(src).reduce((a, b) => a + (Number(b) || 0), 0) || num(stats.value.total)
  return keys.map(k => {
    const count = Number(src[k]) || 0
    return {
      key: k,
      label: labelMap[k] || k || '未设置',
      count,
      pct: total ? Math.round(count * 1000 / total) / 10 : 0,
      color: colorMap[k] || '#409eff'
    }
  })
}

const typeDist = computed(() => buildDist(stats.value.typeCount, ['single', 'judge'], TYPE_TEXT, { single: '#409eff', judge: '#67c23a' }))
const diffDist = computed(() =>
  buildDist(stats.value.difficultyCount, ['easy', 'normal', 'hard'], DIFF_TEXT, { easy: '#67c23a', normal: '#e6a23c', hard: '#f56c6c' })
)
const knowDist = computed(() => {
  const list = stats.value.knowledgeCount || []
  const total = num(stats.value.total) || list.reduce((a, b) => a + (Number(b.n) || 0), 0) || 0
  return list.slice(0, 6).map((it, i) => {
    const count = Number(it.n) || 0
    return {
      label: it.k || '未设置',
      count,
      pct: total ? Math.round(count * 1000 / total) / 10 : 0,
      color: KNOW_COLORS[i % KNOW_COLORS.length]
    }
  })
})

async function loadStats() {
  if (!classrooms.value.length) {
    stats.value = {}
    return
  }
  statsLoading.value = true
  try {
    const res = await bizGet('exercise/stats', { classroomId: currentId.value })
    stats.value = res.data || {}
  } catch (e) {
    stats.value = {}
  } finally {
    statsLoading.value = false
  }
}

/* ------------------------------ 题库列表 ------------------------------ */
const loading = ref(false)
const rows = ref([])
const page = ref(1)
const pageSize = ref(10)
const tableRef = ref()
const selectedRows = ref([])
const pagedRows = computed(() => rows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))

const query = reactive({
  keyword: '',
  type: '',
  difficulty: '',
  knowledge: '',
  scope: 'current',
  sortBy: 'id',
  order: 'desc'
})

function typeText(type) {
  return TYPE_TEXT[type] || type || '未知题型'
}
function diffText(d) {
  return DIFF_TEXT[d] || d || '未设置'
}
function diffTag(d) {
  return DIFF_TAG[d] || 'info'
}
function cutText(text, max) {
  const s = String(text == null ? '' : text)
  return s.length > max ? s.substring(0, max) + '…' : s
}

function bankParams() {
  const params = { sortBy: query.sortBy, order: query.order }
  if (query.scope === 'current') params.classroomId = currentId.value
  if (query.keyword.trim()) params.keyword = query.keyword.trim()
  if (query.type) params.type = query.type
  if (query.difficulty) params.difficulty = query.difficulty
  if (query.knowledge.trim()) params.knowledge = query.knowledge.trim()
  return params
}

function clearPick() {
  selectedRows.value = []
  tableRef.value?.clearSelection?.()
}
function onSelectionChange(list) {
  selectedRows.value = list || []
}

async function loadBank() {
  if (!classrooms.value.length) {
    rows.value = []
    clearPick()
    return
  }
  loading.value = true
  try {
    const res = await bizGet('exercise/bank', bankParams())
    rows.value = Array.isArray(res.data) ? res.data : []
    const maxPage = Math.max(1, Math.ceil(rows.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  } catch (e) {
    rows.value = []
  } finally {
    loading.value = false
    clearPick()
  }
}

function searchBank() {
  page.value = 1
  clearPick()
  loadBank()
}

function resetQuery() {
  Object.assign(query, {
    keyword: '',
    type: '',
    difficulty: '',
    knowledge: '',
    scope: 'current',
    sortBy: 'id',
    order: 'desc'
  })
  page.value = 1
  clearPick()
  loadBank()
}

/* ------------------------------ 发布 / 编辑 ------------------------------ */
const formOpen = ref(false)
const saving = ref(false)
const editingId = ref(null)
const editingRow = ref(null)
const singleBackup = ref(null)
const form = reactive({
  type: 'single',
  difficulty: 'normal',
  title: '',
  options: ['', '', '', ''],
  answer: 'A',
  knowledge: '',
  analysis: ''
})

const visibleOptionIndexes = computed(() => (form.type === 'judge' ? [0, 1] : [0, 1, 2, 3]))
const formTitle = computed(() => (editingId.value ? '编辑题目（编号 ' + editingId.value + '）' : '发布新题目'))
const formClassroomName = computed(() => {
  if (editingRow.value) return editingRow.value.classroomName || classroomNameOf(editingRow.value.classroomId)
  return currentClassroom.value?.name || '—'
})

function resetForm() {
  singleBackup.value = null
  Object.assign(form, {
    type: 'single',
    difficulty: 'normal',
    title: '',
    options: ['', '', '', ''],
    answer: 'A',
    knowledge: '',
    analysis: ''
  })
}

function openCreate() {
  editingId.value = null
  editingRow.value = null
  resetForm()
  formOpen.value = true
}

function openEdit(row) {
  const parts = String(row.options || '').split('|').map(s => s.trim()).filter(Boolean)
  const type = row.type === 'judge' ? 'judge' : 'single'
  let answer = String(row.answer || 'A').toUpperCase()
  if (type === 'judge' ? !['A', 'B'].includes(answer) : !LETTERS.includes(answer)) answer = 'A'
  singleBackup.value = null
  editingId.value = row.id
  editingRow.value = row
  Object.assign(form, {
    type,
    difficulty: DIFF_TEXT[row.difficulty] ? row.difficulty : 'normal',
    title: row.title || '',
    options: [parts[0] || '', parts[1] || '', parts[2] || '', parts[3] || ''],
    answer,
    knowledge: row.knowledge || '',
    analysis: row.analysis || ''
  })
  formOpen.value = true
}

function onFormClosed() {
  editingId.value = null
  editingRow.value = null
  singleBackup.value = null
}

function onTypeChange(val) {
  if (val === 'judge') {
    singleBackup.value = { options: [...form.options], answer: form.answer }
    form.options = ['正确', '错误', '', '']
    form.answer = 'A'
  } else {
    if (singleBackup.value) {
      form.options = [...singleBackup.value.options]
      form.answer = LETTERS.includes(singleBackup.value.answer) ? singleBackup.value.answer : 'A'
    } else {
      form.options = ['', '', '', '']
      form.answer = 'A'
    }
    singleBackup.value = null
  }
}

async function saveQuestion() {
  const title = form.title.trim()
  if (!title) {
    ElMessage.warning('题干不能为空')
    return
  }
  if (title.length > 500) {
    ElMessage.warning('题干最多 500 个字')
    return
  }
  const idxs = visibleOptionIndexes.value
  const opts = idxs.map(i => String(form.options[i] || '').trim())
  for (let k = 0; k < idxs.length; k++) {
    if (!opts[k]) {
      ElMessage.warning('请填写选项 ' + LETTERS[idxs[k]] + (form.type === 'judge' ? '（判断题需填 A、B 两个选项）' : '（单选题需填满 A–D 四个选项）'))
      return
    }
    if (opts[k].length > 200) {
      ElMessage.warning('选项 ' + LETTERS[idxs[k]] + ' 最多 200 个字')
      return
    }
  }
  const answer = String(form.answer || '').toUpperCase()
  if (!idxs.some(i => LETTERS[i] === answer)) {
    ElMessage.warning('请点选一个正确答案')
    return
  }
  const knowledge = form.knowledge.trim()
  if (knowledge.length > 100) {
    ElMessage.warning('知识点最多 100 个字')
    return
  }
  const analysis = form.analysis.trim()
  if (analysis.length > 500) {
    ElMessage.warning('解析最多 500 个字')
    return
  }

  const payload = {
    title,
    options: opts.join('|'),
    answer,
    analysis,
    type: form.type,
    difficulty: form.difficulty,
    knowledge
  }

  saving.value = true
  try {
    if (editingId.value) {
      const res = await bizPut('exercise/' + editingId.value, {
        ...payload,
        classroomId: editingRow.value?.classroomId ?? currentId.value
      })
      ElMessage.success(res.msg || '修改成功')
    } else {
      const res = await bizPost('exercise', { ...payload, classroomId: currentId.value })
      ElMessage.success(res.msg || '发布成功')
    }
    formOpen.value = false
    await Promise.all([loadBank(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    saving.value = false
  }
}

async function removeRow(row) {
  try {
    await ElMessageBox.confirm(
      '删除第 ' + row.id + ' 题「' + cutText(row.title, 30) + '」？该题的答题记录以及引用它的作业、批次、附件会一并删除，且不能恢复。',
      '删除题目确认',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('exercise/' + row.id)
    ElMessage.success(res.msg || '删除成功')
    await Promise.all([loadBank(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  }
}

/* ------------------------------ 复制 ------------------------------ */
const copyOpen = ref(false)
const copySaving = ref(false)
const copyIds = ref([])
const copySourceIds = ref([])
const copyTargetId = ref(null)

const copyTargets = computed(() => classrooms.value.filter(c => !copySourceIds.value.includes(c.id)))
const copySourceNames = computed(() => {
  const names = classrooms.value.filter(c => copySourceIds.value.includes(c.id)).map(c => c.name)
  return names.length ? names.join('、') : '—'
})

function openCopy(ids, sourceIds) {
  const targets = classrooms.value.filter(c => !sourceIds.includes(c.id))
  if (!targets.length) {
    ElMessage.warning('没有其他可选课堂可复制，请先到「建课与课堂」新建课堂')
    return
  }
  copyIds.value = [...ids]
  copySourceIds.value = [...sourceIds]
  copyTargetId.value = targets[0].id
  copyOpen.value = true
}

function openRowCopy(row) {
  openCopy([row.id], [row.classroomId])
}

function openBulkCopy() {
  if (!selectedRows.value.length) {
    ElMessage.warning('先勾选要复制的题目')
    return
  }
  const ids = selectedRows.value.map(r => r.id)
  const sourceIds = Array.from(new Set(selectedRows.value.map(r => r.classroomId)))
  openCopy(ids, sourceIds)
}

async function doCopy() {
  if (!copyIds.value.length) {
    ElMessage.warning('请先勾选要复制的题目')
    return
  }
  if (!copyTargetId.value) {
    ElMessage.warning('请选择目标课堂')
    return
  }
  const target = classrooms.value.find(c => c.id === copyTargetId.value)
  copySaving.value = true
  try {
    const res = await bizPost('exercise/copy', {
      exerciseIds: copyIds.value,
      targetClassroomId: copyTargetId.value
    })
    const copied = res.data?.copied ?? copyIds.value.length
    ElMessage.success('已复制 ' + copied + ' 道题到「' + (res.data?.classroomName || target?.name || '目标课堂') + '」')
    copyOpen.value = false
    await Promise.all([loadBank(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    copySaving.value = false
  }
}

/* ------------------------------ 学生端预览 ------------------------------ */
const previewOpen = ref(false)
const previewLoading = ref(false)
const previewRows = ref([])

async function loadPreview() {
  if (!classrooms.value.length) {
    previewRows.value = []
    return
  }
  previewLoading.value = true
  try {
    const res = await bizGet('exercise/list', { classroomId: currentId.value })
    previewRows.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    previewRows.value = []
  } finally {
    previewLoading.value = false
  }
}

function openPreview() {
  if (!classrooms.value.length) {
    ElMessage.warning('还没有课堂，请先创建课堂')
    return
  }
  previewRows.value = []
  previewOpen.value = true
  loadPreview()
}

/* ------------------------------ 导出 / 打印 ------------------------------ */
const exporting = ref('')

function dateStr() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return '' + d.getFullYear() + m + day
}

async function exportBank(mode) {
  if (!classrooms.value.length) {
    ElMessage.warning('还没有课堂，无法导出')
    return
  }
  exporting.value = mode
  try {
    const params = bankParams()
    // 后端 ExerciseController.export 的导出模式参数名是 mode（student / answer），不是 type
    params.mode = mode
    delete params.sortBy
    delete params.order
    const filename = '题库-' + (mode === 'student' ? '学生版' : '答案版') + '-' + dateStr() + '.csv'
    await bizDownload('exercise/export', params, filename)
    ElMessage.success(mode === 'student' ? '学生版题库已开始下载' : '答案版题库已开始下载')
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    exporting.value = ''
  }
}

/** 把 "A.xxx|B.xxx" 或 "xxx|yyy" 统一解析成 A/B/C/D 选项（去掉重复的字母前缀） */
function splitOptions(raw) {
  return String(raw == null ? '' : raw).split('|').map(s => s.trim()).filter(Boolean)
}
function stripOptionPrefix(text, letter) {
  const t = String(text == null ? '' : text).trim()
  const re = new RegExp('^' + letter + '\\s*[.、．:：)）]\\s*', 'i')
  return re.test(t) ? t.replace(re, '') : t
}
function optionRows(raw, type) {
  let parts = splitOptions(raw)
  parts = type === 'judge' ? parts.slice(0, 2) : parts.slice(0, 4)
  return parts.map((t, i) => ({ letter: LETTERS[i], text: stripOptionPrefix(t, LETTERS[i]) || t }))
}

function printBank() {
  if (!rows.value.length) {
    ElMessage.warning('当前没有题目可以打印')
    return
  }
  const scopeName = query.scope === 'current' ? (currentClassroom.value?.name || '当前课堂') : '我的全部课堂'
  let html = printHeader('题目卡 · ' + scopeName, '共 ' + rows.value.length + ' 道（含答案与解析）')
  html +=
    '<style>' +
    '.qitem{margin:0 0 14px;padding-bottom:10px;border-bottom:1px dashed #cbd5e1;page-break-inside:avoid}' +
    '.qitem h3{font-size:14px;margin:0 0 6px;line-height:1.65}' +
    '.qmeta{color:#64748b;font-size:12px;font-weight:400;margin-left:6px}' +
    '.qopt{margin:2px 0 2px 16px}' +
    '.qans{margin:6px 0 0;color:#0f5132;background:#f0fdf4;border:1px solid #bbf7d0;border-radius:6px;padding:5px 8px}' +
    '</style>'
  rows.value.forEach((r, i) => {
    const opts = optionRows(r.options, r.type)
    html +=
      '<div class="qitem"><h3>' + (i + 1) + '. ' + esc(r.title) +
      '<span class="qmeta">[' + esc(typeText(r.type)) + ' / ' + esc(diffText(r.difficulty)) +
      (r.knowledge ? ' / ' + esc(r.knowledge) : '') + ' / 编号 ' + r.id + ']</span></h3>'
    opts.forEach(o => {
      html += '<div class="qopt">' + o.letter + '. ' + esc(o.text) + '</div>'
    })
    html +=
      '<div class="qans"><b>答案：</b>' + esc(r.answer || '—') + '　<b>解析：</b>' + esc(r.analysis || '—') + '</div></div>'
  })
  html += '<div style="color:#64748b;font-size:12px;margin-top:10px">按当前筛选与排序结果打印' +
    (query.scope === 'all' ? '（范围为我的全部课堂）' : '（范围：' + esc(scopeName) + '）') + '。</div>'
  printHtml('题目卡', html)
}

onMounted(async () => {
  await loadClassrooms()
  await Promise.all([loadBank(), loadStats()])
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

.stat-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 12px; }
.stat-card { border: 1px solid #e4ecf7; border-radius: 10px; padding: 14px 16px; background: linear-gradient(135deg, #f7faff 0%, #ffffff 70%); }
.stat-card.accent { border-color: #d7ead9; background: linear-gradient(135deg, #f4fbf5 0%, #ffffff 70%); }
.stat-label { font-size: 13px; color: #6b778c; }
.stat-value { font-size: 28px; line-height: 1.35; font-weight: 700; color: #1f2d3d; margin-top: 2px; }
.stat-unit { font-size: 13px; font-weight: 400; color: #8a94a6; margin-left: 4px; }
.stat-foot { margin-top: 4px; font-size: 12px; color: #98a2b3; min-height: 12px; }
.stat-card.accent .stat-foot { margin-top: 8px; }

.dist-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; margin-top: 14px; }
.dist-panel { border: 1px solid #eef1f6; border-radius: 8px; padding: 12px 14px; background: #fbfcfe; }
.dist-title { font-size: 13px; font-weight: 600; color: #3d4a5c; margin-bottom: 10px; }
.dist-sub { font-weight: 400; color: #98a2b3; font-size: 12px; margin-left: 4px; }
.dist-row { margin-bottom: 10px; }
.dist-row:last-child { margin-bottom: 0; }
.dist-label { display: flex; justify-content: space-between; gap: 8px; font-size: 12px; color: #606266; margin-bottom: 4px; }
.dist-know { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.dist-num { flex: none; color: #8a94a6; }
.empty-mini { color: #a0a8b5; font-size: 13px; padding: 8px 0; }

.query-form { margin-bottom: 2px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 8px 12px; flex-wrap: wrap; margin: 6px 0 10px; font-size: 13px; color: #606266; }
.toolbar-left { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.picked-text { color: #7b8798; font-size: 13px; margin-left: 2px; }
.picked-text b { color: #1677ff; }
.current-class b { color: #1677ff; }
.q-title-cell { color: #303133; }
.answer-chip { display: inline-block; min-width: 24px; padding: 1px 8px; border-radius: 10px; background: #eefaf1; color: #256d36; font-weight: 700; font-family: Consolas, monospace; }
.rate-cell { display: flex; align-items: center; gap: 6px; }
.rate-cell :deep(.el-progress) { flex: 1; min-width: 36px; }
.rate-num { flex: none; font-size: 12px; color: #606266; width: 44px; text-align: right; }
.table-empty { padding: 18px 0; color: #909399; font-size: 13px; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

.field-tip { color: #909399; font-size: 12px; line-height: 1.6; margin-left: 8px; }
.opt-list { width: 100%; }
.opt-row { display: flex; align-items: center; gap: 8px; margin-bottom: 8px; }
.opt-key { width: 22px; flex: none; text-align: center; font-weight: 700; color: #1677ff; }
.opt-row :deep(.el-input) { flex: 1; }
.opt-answer { flex: none; margin-right: 0; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.dialog-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.dialog-foot-tip { color: #909399; font-size: 13px; text-align: left; line-height: 1.5; }
.copy-info { line-height: 1.8; font-size: 14px; color: #303133; margin-bottom: 14px; }
.copy-info b { color: #1677ff; }
.copy-info .field-tip { display: block; margin: 2px 0 0; }
.copy-src { color: #303133 !important; }
.dialog-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
.preview-body { margin-top: 10px; min-height: 80px; }
.preview-opt { line-height: 1.7; font-size: 12px; color: #606266; }

@media (max-width: 1100px) {
  .dist-grid { grid-template-columns: 1fr; }
}
</style>
