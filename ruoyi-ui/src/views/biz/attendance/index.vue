<template>
  <div class="app-container biz-page">
    <!-- 标题 + 课堂切换 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">课堂考勤</span>
            <span class="hero-sub">考勤批次 · 签到墙 · 补签改状态 · 明细与汇总导出</span>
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
            <el-button icon="Refresh" :loading="batchLoading || loading" @click="refreshAll">刷新</el-button>
          </div>
        </div>
      </template>
      <el-alert
        v-if="classroomsLoaded && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        title="暂无课堂：请先到「建课与课堂」创建课堂并生成课堂口令，再发起考勤。"
      />
      <div v-else class="tip-line">
        新建批次会按当前课堂名单快照生成考勤记录（默认缺勤）：限时口令批次由学生输入课堂口令自助签到，教师登记批次由教师在下方明细里补签或改状态。同一课堂同一时间只能有一个有效的口令批次。切换课堂会自动刷新批次、统计与签到墙。
      </div>
    </el-card>

    <!-- 考勤批次 -->
    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">考勤批次</span>
            <span class="card-sub">共 {{ batches.length }} 个批次 · 点击批次卡切换查看范围</span>
          </div>
          <div class="card-actions">
            <el-button type="primary" icon="Plus" :disabled="!currentId" @click="openCreateBatch">新建批次</el-button>
            <el-button icon="Edit" :disabled="!selectedBatch || selectedBatch.status === 2" @click="openEditBatch">编辑节次</el-button>
            <el-button icon="CircleCheck" :disabled="!selectedBatch || selectedBatch.status !== 1" @click="closeBatch">结束批次</el-button>
            <el-button type="danger" plain icon="Delete" :disabled="!selectedBatch || selectedBatch.status === 2" @click="deleteBatch">删除或作废</el-button>
            <el-button icon="UserFilled" :loading="markLoading" :disabled="!selectedBatch || selectedBatch.status === 2" @click="openMarkNew">登记成员</el-button>
          </div>
        </div>
      </template>

      <div v-if="batches.length" class="batch-list">
        <button type="button" class="batch-chip" :class="{ active: batchId === '' }" @click="selectBatch('')">
          <span class="chip-top"><span class="chip-lesson">全部批次</span></span>
          <span class="chip-meta">查看所有批次的考勤明细</span>
        </button>
        <button
          v-for="b in batches"
          :key="b.id"
          type="button"
          class="batch-chip"
          :class="{ active: batchId === b.id }"
          @click="selectBatch(b.id)"
        >
          <span class="chip-top">
            <span class="chip-lesson">{{ b.lessonNo }}</span>
            <el-tag size="small" :type="batchState(b).type" effect="plain">{{ batchState(b).label }}</el-tag>
          </span>
          <span class="chip-meta">{{ b.signDate }} · {{ b.signType === 'code' ? '限时口令' : '教师登记' }}</span>
        </button>
      </div>
      <div v-else class="batch-empty">
        {{ currentId ? '暂无考勤批次，点击「新建批次」发起签到（默认今天、课堂口令、30 分钟有效）。' : '请先选择课堂。' }}
      </div>

      <div v-if="selectedBatch" class="batch-meta">
        <span class="meta-item"><span class="meta-label">批次编号</span><b>#{{ selectedBatch.id }}</b></span>
        <span class="meta-item"><span class="meta-label">签到日期</span><b>{{ selectedBatch.signDate }}</b></span>
        <span class="meta-item"><span class="meta-label">节次</span><b>{{ selectedBatch.lessonNo }}</b></span>
        <span class="meta-item"><span class="meta-label">签到方式</span><b>{{ selectedBatch.signType === 'code' ? '课堂口令（限时）' : '教师登记' }}</b></span>
        <span class="meta-item">
          <span class="meta-label">状态</span>
          <el-tag size="small" :type="batchState(selectedBatch).type" effect="plain">{{ batchState(selectedBatch).label }}</el-tag>
        </span>
        <template v-if="selectedBatch.signType === 'code'">
          <span class="meta-item"><span class="meta-label">有效期至</span><b>{{ selectedBatch.expiresAt || '—' }}</b></span>
          <span v-if="selectedBatch.codeOpen && selectedBatch.code" class="meta-item">
            <span class="meta-label">当前口令</span><b class="code-text">{{ selectedBatch.code }}</b>
          </span>
          <span v-if="!selectedBatch.codeOpen && selectedBatch.status === 1" class="meta-item meta-warn">
            口令已过期，学生端无法再通过口令签到，可「登记成员」补签。
          </span>
        </template>
      </div>
      <div v-else class="batch-tip">
        当前查看全部批次。选中某个批次后，可编辑节次、结束批次、删除或作废、登记成员，并查看该批次的实时签到墙。
      </div>
    </el-card>

    <!-- 查询 + 统计 + 明细 -->
    <el-card shadow="never" class="mt12">
      <el-form :inline="true" :model="query" class="query-form" @submit.prevent="search">
        <el-form-item label="起始日期">
          <el-date-picker v-model="query.from" type="date" value-format="YYYY-MM-DD" placeholder="起始日期" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="结束日期">
          <el-date-picker v-model="query.to" type="date" value-format="YYYY-MM-DD" placeholder="结束日期" clearable style="width: 140px" />
        </el-form-item>
        <el-form-item label="学号 / 姓名">
          <el-input v-model="query.student" placeholder="学号或姓名关键词" clearable style="width: 150px" @keyup.enter.stop.prevent="search" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 100px">
            <el-option label="出勤" value="present" />
            <el-option label="迟到" value="late" />
            <el-option label="请假" value="excused" />
            <el-option label="缺勤" value="absent" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 130px">
            <el-option label="签到日期倒序" value="date" />
            <el-option label="按学号" value="studentNo" />
            <el-option label="签到时间倒序" value="signTime" />
            <el-option label="按状态" value="status" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="search">查询</el-button>
          <el-button icon="RefreshLeft" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <div class="toolbar-actions">
          <el-button icon="Download" :loading="exporting" :disabled="!currentId" @click="exportDetails">导出明细</el-button>
          <el-button icon="Download" :loading="exporting" :disabled="!currentId" @click="exportSummary">导出汇总</el-button>
          <el-button icon="Printer" :loading="exporting" :disabled="!currentId" @click="printAttendance">打印考勤表</el-button>
        </div>
        <span class="count-text">
          共 <b>{{ total }}</b> 条记录
          <template v-if="selectedBatch"> · 当前批次「{{ selectedBatch.lessonNo }}」</template>
          <template v-else> · 全部批次</template>
        </span>
      </div>

      <div class="stats-head">
        <span class="block-title">考勤统计</span>
        <span class="block-sub">按当前筛选条件统计 · 作废批次不计入 · 出勤率 =（出勤 + 迟到）÷ 名单人次</span>
      </div>
      <div v-loading="loading" class="stat-grid">
        <div v-for="m in metricCards" :key="m.key" class="stat-card" :class="'tone-' + m.tone">
          <div class="stat-label">{{ m.label }}</div>
          <div class="stat-value">{{ m.value }}</div>
          <div class="stat-bar"><span :style="{ width: m.pct + '%' }"></span></div>
          <div class="stat-hint">{{ m.hint }}</div>
        </div>
      </div>

      <el-collapse v-if="(stats.absent || 0) > 0" v-model="absentOpen" class="absent-collapse">
        <el-collapse-item name="absent">
          <template #title>
            <span class="absent-head">缺勤名单 <el-tag size="small" type="danger" effect="plain">{{ stats.absent }} 人次</el-tag></span>
          </template>
          <div class="absent-list">
            <div v-for="(r, i) in (stats.absentRows || [])" :key="r.id || i" class="absent-item">
              <el-tag size="small" type="danger" effect="plain">缺勤</el-tag>
              <span class="absent-name">{{ r.studentName || '—' }}</span>
              <span class="muted">{{ r.studentNo || '—' }}</span>
              <span class="absent-meta">{{ r.signDate }} {{ r.lessonNo }}</span>
            </div>
          </div>
        </el-collapse-item>
      </el-collapse>

      <el-table v-loading="loading" :data="rows" border stripe class="mt12">
        <el-table-column label="日期" prop="signDate" width="110" />
        <el-table-column label="节次" prop="lessonNo" min-width="140" show-overflow-tooltip />
        <el-table-column label="学号" prop="studentNo" min-width="112" show-overflow-tooltip />
        <el-table-column label="姓名" prop="studentName" min-width="90" show-overflow-tooltip />
        <el-table-column label="状态" width="160" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status)" effect="plain">{{ statusLabel(row.status) }}</el-tag>
            <span v-if="row.batchStatus === 2" class="void-text">（批次作废）</span>
          </template>
        </el-table-column>
        <el-table-column label="签到时间" width="162">
          <template #default="{ row }">{{ row.signTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="来源" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.source === 'manual' ? 'warning' : row.source === 'code' ? 'success' : 'info'" effect="plain">
              {{ sourceLabel(row.source) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right" align="center">
          <template #default="{ row }">
            <el-button v-if="row.batchStatus !== 2" link type="primary" @click="openMarkRecord(row)">补签 / 改状态</el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty
            :description="currentId ? '暂无符合条件的考勤记录，可切换批次、调整筛选或新建批次' : '请先选择课堂'"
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

    <!-- 签到墙 -->
    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">签到墙</span>
            <span class="card-sub">{{ batchId === '' ? '选择一个批次后显示实时签到' : '每 3 秒自动刷新 · 出勤 / 迟到学生实时到场' }}</span>
          </div>
          <div class="card-actions">
            <el-button v-if="batchId !== ''" size="small" icon="Refresh" :loading="wallLoading" @click="fetchWall(false)">刷新签到墙</el-button>
          </div>
        </div>
      </template>

      <div v-if="!currentId" class="wall-empty">请先选择课堂。</div>
      <template v-else-if="batchId === ''">
        <div class="wall-empty">选择一个批次后显示实时签到。</div>
      </template>
      <template v-else>
        <div v-if="wallError" class="wall-error">{{ wallError }}</div>
        <template v-else-if="wall">
          <div class="wall-status">
            <el-tag :type="batchState(wall.batch).type" effect="plain">{{ batchState(wall.batch).label }}</el-tag>
            <span>{{ wall.batch.signDate }} · {{ wall.batch.lessonNo }}</span>
            <span>到场 <b>{{ (wall.signed || []).length }}</b> 人</span>
            <template v-if="wall.batch.codeOpen">
              <span>口令 <b class="code-text">{{ wall.batch.code }}</b></span>
              <span>有效至 {{ wall.batch.expiresAt }}</span>
            </template>
          </div>
          <div v-if="(wall.signed || []).length" class="wall-grid">
            <div v-for="(person, idx) in wall.signed" :key="idx" class="wall-person">
              <span class="wall-avatar" :class="'st-' + person.status">{{ (person.name || '同').slice(0, 1) }}</span>
              <div class="wall-info">
                <strong>{{ person.name }}</strong>
                <span class="wall-time">
                  <el-tag size="small" :type="statusTag(person.status)" effect="plain">{{ statusLabel(person.status) }}</el-tag>
                  {{ person.signTime || '' }}
                </span>
              </div>
            </div>
          </div>
          <div v-else class="wall-empty">
            还没有人签到。{{ wall.batch.codeOpen ? '把口令告诉学生即可开始签到，签到成功后会实时出现在这里。' : '本批次暂无可展示的签到记录。' }}
          </div>
        </template>
        <div v-else class="wall-empty">签到墙加载中…</div>
      </template>
    </el-card>

    <!-- 新建 / 编辑批次 -->
    <el-dialog
      v-model="batchOpen"
      :title="batchEditId ? '编辑考勤节次' : '新建考勤批次'"
      width="640px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-form ref="batchFormRef" :model="batchForm" :rules="batchRules" label-width="104px">
        <el-form-item label="节次" prop="lessonNo">
          <el-input v-model="batchForm.lessonNo" maxlength="50" placeholder="如 第13周 周三 第1节 / 第3次课" />
        </el-form-item>
        <template v-if="!batchEditId">
          <el-form-item label="签到日期" prop="signDate">
            <el-date-picker
              v-model="batchForm.signDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="默认今天"
              style="width: 100%"
              :clearable="batchForm.signType !== 'code'"
              :disabled="batchForm.signType === 'code'"
            />
            <div class="field-tip">默认今天。限时口令批次只能当天签到（后端校验）；教师登记批次可选择补录日期。</div>
          </el-form-item>
          <el-form-item label="签到方式" prop="signType">
            <el-radio-group v-model="batchForm.signType" @change="onSignTypeChange">
              <el-radio value="code">课堂口令（限时）</el-radio>
              <el-radio value="manual">教师登记</el-radio>
            </el-radio-group>
            <div class="field-tip">课堂口令：学生输入口令自助签到，到期自动失效；教师登记：由教师在考勤明细里补签或改状态。</div>
          </el-form-item>
          <el-form-item v-if="batchForm.signType === 'code'" label="有效分钟数" prop="durationMinutes">
            <el-input-number v-model="batchForm.durationMinutes" :min="1" :max="120" :step="5" controls-position="right" />
            <span class="field-inline-tip">默认 30 分钟，允许 1~120 分钟</span>
          </el-form-item>
          <el-alert v-if="batchForm.signType === 'code'" type="info" :closable="false" show-icon class="mb4">
            <template #title>
              创建后会按当前名单快照生成考勤记录（默认缺勤），学生用课堂口令签到；同一课堂同一时间只能有一个有效的口令批次。
            </template>
          </el-alert>
          <el-alert
            v-if="batchForm.signType === 'code' && openCodeBatch"
            type="warning"
            :closable="false"
            show-icon
            class="mt8"
          >
            <template #title>
              当前课堂已有口令开放批次「{{ openCodeBatch.lessonNo }}」（有效至 {{ openCodeBatch.expiresAt }}），请先结束它，或改用「教师登记」。
            </template>
          </el-alert>
        </template>
        <template v-else>
          <el-alert type="info" :closable="false" show-icon>
            <template #title>
              编辑只修改节次名称；签到方式、签到日期与口令有效期创建后不可修改。当前批次：{{ selectedBatch ? selectedBatch.signDate + ' · ' + selectedBatch.lessonNo : '' }}。
            </template>
          </el-alert>
        </template>
      </el-form>
      <template #footer>
        <el-button @click="batchOpen = false">取消</el-button>
        <el-button type="primary" :loading="savingBatch" @click="saveBatch">
          {{ batchEditId ? '保存节次' : '创建批次' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 补签 / 改状态 / 登记成员 -->
    <el-dialog
      v-model="markOpen"
      :title="markRecord ? '补签 / 改状态' : '登记成员考勤'"
      width="560px"
      append-to-body
      :close-on-click-modal="false"
    >
      <el-form label-width="92px">
        <el-form-item v-if="markRecord" label="成员">
          <div class="mark-student">
            <b>{{ markRecord.studentName || '—' }}</b>
            <span class="muted">学号 {{ markRecord.studentNo || '—' }} · {{ markRecord.signDate }} {{ markRecord.lessonNo }}</span>
          </div>
        </el-form-item>
        <el-form-item v-else label="课堂成员">
          <el-select v-model="markForm.memberId" filterable placeholder="选择课堂成员" style="width: 100%">
            <el-option
              v-for="m in markMembers"
              :key="m.id"
              :label="(m.studentNo || '—') + ' · ' + m.studentName + (m.nickname ? '（' + m.nickname + '）' : '')"
              :value="m.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="考勤状态">
          <el-radio-group v-model="markForm.status">
            <el-radio value="present">出勤</el-radio>
            <el-radio value="late">迟到</el-radio>
            <el-radio value="excused">请假</el-radio>
            <el-radio value="absent">缺勤</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <el-alert type="info" :closable="false" show-icon>
        <template #title>
          {{ markRecord
            ? '修改后来源记为「教师登记」；改为出勤/迟到会补记签到时间（已有签到时间则保留），改为请假/缺勤会清除签到时间。'
            : '登记后更新该成员在本批次的考勤状态，来源记为「教师登记」；出勤/迟到会记录当前时间为签到时间。' }}
        </template>
      </el-alert>
      <template #footer>
        <el-button @click="markOpen = false">取消</el-button>
        <el-button type="primary" :loading="marking" @click="saveMark">保存考勤</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onActivated, onBeforeUnmount, onDeactivated, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizDel,
  bizGet,
  bizPost,
  bizPut,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

/* ------------------------------ 常量与基础状态 ------------------------------ */
const STATUS_LABELS = { present: '出勤', late: '迟到', excused: '请假', absent: '缺勤' }
const SOURCE_LABELS = { roster: '名单', code: '口令签到', manual: '教师登记' }
const STATUS_KEYS = ['present', 'late', 'excused', 'absent']
const statusLabel = (v) => STATUS_LABELS[v] || v || '—'
const statusTag = (v) => (v === 'present' ? 'success' : v === 'late' ? 'warning' : v === 'excused' ? 'info' : 'danger')
const sourceLabel = (v) => SOURCE_LABELS[v] || v || '—'

function todayStr() {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
}

const classrooms = ref([])
const classroomsLoaded = ref(false)
const classLoading = ref(false)
const currentId = ref(null)
const currentName = computed(() => {
  const hit = classrooms.value.find((c) => c.id === currentId.value)
  return hit ? hit.name : localStorage.getItem('classroomName') || '当前课堂'
})

const batches = ref([])
const batchId = ref('')
const batchLoading = ref(false)
const selectedBatch = computed(() => batches.value.find((b) => b.id === batchId.value) || null)
const openCodeBatch = computed(() => batches.value.find((b) => b.status === 1 && b.signType === 'code' && b.codeOpen) || null)

function batchState(b) {
  if (!b) return { label: '—', type: 'info' }
  if (b.status === 2) return { label: '已作废', type: 'info' }
  if (b.status === 0) return { label: '已结束', type: 'warning' }
  if (b.signType === 'code') {
    return b.codeOpen ? { label: '口令开放', type: 'success' } : { label: '口令已过期', type: 'warning' }
  }
  return { label: '教师登记', type: 'primary' }
}

const emptyStats = () => ({ total: 0, present: 0, late: 0, excused: 0, absent: 0, absentRows: [] })
const stats = ref(emptyStats())
const absentOpen = ref(['absent'])
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(8)
let requestSeq = 0

const query = reactive({ from: '', to: '', student: '', status: '', sortBy: 'date' })

const metricCards = computed(() => {
  const s = stats.value || {}
  const t = Number(s.total) || 0
  const p = Number(s.present) || 0
  const l = Number(s.late) || 0
  const e = Number(s.excused) || 0
  const a = Number(s.absent) || 0
  const rateNum = (v) => (t ? (100 * v) / t : 0)
  const rateText = (v) => (t ? ((100 * v) / t).toFixed(1) : '0.0') + '%'
  const pct = (v) => Math.max(0, Math.min(100, Math.round(rateNum(v) * 10) / 10))
  return [
    { key: 'total', label: '名单人次', value: t, hint: '当前筛选范围内的有效考勤记录（作废批次不计入）', pct: t ? 100 : 0, tone: 'blue' },
    { key: 'present', label: '出勤人次', value: p, hint: '正常出勤 ' + p + ' 人次', pct: pct(p), tone: 'green' },
    { key: 'late', label: '迟到人次', value: l, hint: '迟到率 ' + rateText(l), pct: pct(l), tone: 'orange' },
    { key: 'excused', label: '请假人次', value: e, hint: '已登记请假 ' + e + ' 人次', pct: pct(e), tone: 'gray' },
    { key: 'absent', label: '缺勤人次', value: a, hint: '缺勤率 ' + rateText(a) + '，名单见下方', pct: pct(a), tone: 'red' },
    { key: 'rate', label: '出勤率', value: rateText(p + l), hint: '（出勤 ' + p + ' + 迟到 ' + l + '）÷ 名单人次 ' + t, pct: pct(p + l), tone: 'purple' }
  ]
})

/* ------------------------------ 列表 / 统计 ------------------------------ */
function filterParams() {
  return {
    classroomId: currentId.value,
    batchId: batchId.value === '' ? undefined : batchId.value,
    from: query.from || undefined,
    to: query.to || undefined,
    student: (query.student || '').trim(),
    status: query.status || '',
    sortBy: query.sortBy
  }
}

function validRange() {
  if (query.from && query.to && query.from > query.to) {
    ElMessage.warning('起始日期不得晚于结束日期')
    return false
  }
  return true
}

async function reload() {
  if (!currentId.value) {
    rows.value = []
    total.value = 0
    stats.value = emptyStats()
    return
  }
  if (!validRange()) return
  const seq = ++requestSeq
  loading.value = true
  try {
    const params = { ...filterParams(), page: page.value, pageSize: pageSize.value }
    const [listRes, statsRes] = await Promise.all([
      bizGet('attendance/records', params),
      bizGet('attendance/stats', params)
    ])
    if (seq !== requestSeq) return
    if (listRes && listRes.code === 200 && listRes.data) {
      rows.value = listRes.data.rows || []
      total.value = Number(listRes.data.total) || 0
      const target = Math.max(1, Math.ceil(total.value / pageSize.value))
      if (!rows.value.length && page.value > target) {
        page.value = target
        loading.value = false
        return reload()
      }
    }
    if (statsRes && statsRes.code === 200 && statsRes.data) {
      stats.value = { ...emptyStats(), ...statsRes.data, absentRows: statsRes.data.absentRows || [] }
    }
  } catch (e) {
    // 请求拦截器已统一提示错误，这里只避免未处理的 Promise 拒绝
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

async function fetchAllRows(url, params) {
  const all = []
  for (let p = 1; p <= 100; p++) {
    const res = await bizGet(url, { ...params, page: p, pageSize: 100 })
    if (!res || res.code !== 200 || !res.data) break
    const chunk = res.data.rows || []
    all.push(...chunk)
    if (!chunk.length || all.length >= (Number(res.data.total) || 0)) break
  }
  return all
}

function search() {
  if (!validRange()) return
  page.value = 1
  reload()
}

function resetQuery() {
  query.from = ''
  query.to = ''
  query.student = ''
  query.status = ''
  query.sortBy = 'date'
  page.value = 1
  reload()
}

function onPageChange(p, s) {
  page.value = p
  pageSize.value = s
  reload()
}

/* ------------------------------ 批次加载与切换 ------------------------------ */
let batchSeq = 0

async function loadBatches(preserveId = '') {
  const seq = ++batchSeq
  if (!currentId.value) {
    batches.value = []
    batchId.value = ''
    stopWall()
    rows.value = []
    total.value = 0
    stats.value = emptyStats()
    return
  }
  batchLoading.value = true
  try {
    const res = await bizGet('attendance/batch', { classroomId: currentId.value })
    if (seq !== batchSeq) return
    batches.value = res && res.code === 200 && Array.isArray(res.data) ? res.data : []
    const wanted = preserveId === '' || preserveId == null ? '' : Number(preserveId)
    if (wanted !== '' && batches.value.some((b) => b.id === wanted)) batchId.value = wanted
    else batchId.value = ''
  } catch (e) {
    if (seq !== batchSeq) return
    batches.value = []
    batchId.value = ''
  } finally {
    if (seq === batchSeq) batchLoading.value = false
  }
  startWall()
  await reload()
}

function selectBatch(id) {
  if (batchId.value === id) return
  batchId.value = id
  page.value = 1
  startWall()
  reload()
}

function onClassroomChange(id) {
  const row = classrooms.value.find((c) => c.id === id)
  if (row) setCurrentClassroom(row)
  batchId.value = ''
  page.value = 1
  loadBatches('')
}

function refreshAll() {
  if (!currentId.value) {
    loadBatches('')
    return
  }
  loadBatches(batchId.value === '' ? '' : batchId.value)
}

/* ------------------------------ 签到墙 ------------------------------ */
const wall = ref(null)
const wallError = ref('')
const wallLoading = ref(false)
let wallTimer = null
let wallSeq = 0

function stopWall() {
  if (wallTimer) {
    clearInterval(wallTimer)
    wallTimer = null
  }
  wallSeq++
  wallLoading.value = false
}

async function fetchWall(silent = false) {
  const id = batchId.value
  if (!id) {
    wall.value = null
    wallError.value = ''
    wallLoading.value = false
    return
  }
  const seq = ++wallSeq
  if (!silent) wallLoading.value = true
  try {
    const res = await bizGet('attendance/wall', { batchId: id })
    if (seq !== wallSeq || batchId.value !== id) return
    if (res && res.code === 200 && res.data) {
      wall.value = res.data
      wallError.value = ''
    }
  } catch (e) {
    if (seq === wallSeq && batchId.value === id) wallError.value = '签到墙加载失败，请重新选择批次。'
  } finally {
    if (seq === wallSeq) wallLoading.value = false
  }
}

function startWall() {
  stopWall()
  wall.value = null
  wallError.value = ''
  if (!batchId.value) return
  fetchWall(false)
  wallTimer = setInterval(() => {
    if (!document.hidden && batchId.value !== '') fetchWall(true)
  }, 3000)
}

/* ------------------------------ 批次弹窗与操作 ------------------------------ */
const batchOpen = ref(false)
const batchEditId = ref(null)
const batchFormRef = ref()
const savingBatch = ref(false)
const batchForm = reactive({ lessonNo: '', signDate: '', signType: 'code', durationMinutes: 30 })
const batchRules = {
  lessonNo: [
    { validator: (rule, value, cb) => { if (!value || !String(value).trim()) cb(new Error('请输入节次')); else cb() }, trigger: 'blur' },
    { max: 50, message: '节次最多 50 个字', trigger: 'blur' }
  ],
  signDate: [
    { validator: (rule, value, cb) => { if (!batchEditId.value && !value) cb(new Error('请选择签到日期')); else cb() }, trigger: 'change' }
  ],
  durationMinutes: [
    {
      validator: (rule, value, cb) => {
        if (!batchEditId.value && batchForm.signType === 'code' && (value == null || value < 1 || value > 120)) {
          cb(new Error('有效分钟数须为 1 至 120'))
        } else cb()
      },
      trigger: 'change'
    }
  ]
}

function openCreateBatch() {
  if (!currentId.value) { ElMessage.warning('请先选择课堂'); return }
  batchEditId.value = null
  Object.assign(batchForm, { lessonNo: '', signDate: todayStr(), signType: 'code', durationMinutes: 30 })
  batchOpen.value = true
  nextTick(() => batchFormRef.value && batchFormRef.value.clearValidate())
}

function openEditBatch() {
  const b = selectedBatch.value
  if (!b) { ElMessage.warning('请先选择要编辑的考勤批次'); return }
  if (b.status === 2) { ElMessage.warning('已作废的批次不能编辑'); return }
  batchEditId.value = b.id
  Object.assign(batchForm, {
    lessonNo: b.lessonNo || '',
    signDate: b.signDate || '',
    signType: b.signType || 'code',
    durationMinutes: 30
  })
  batchOpen.value = true
  nextTick(() => batchFormRef.value && batchFormRef.value.clearValidate())
}

function onSignTypeChange(val) {
  if (val === 'code') batchForm.signDate = todayStr()
  else if (!batchForm.signDate) batchForm.signDate = todayStr()
  nextTick(() => batchFormRef.value && batchFormRef.value.clearValidate())
}

async function saveBatch() {
  if (!currentId.value) return
  try {
    await batchFormRef.value.validate()
  } catch (e) {
    return
  }
  if (!batchEditId.value && batchForm.signType === 'code' && batchForm.signDate !== todayStr()) {
    batchForm.signDate = todayStr()
    ElMessage.warning('限时口令批次的签到日期应为当天，已重置为今天')
    return
  }
  savingBatch.value = true
  try {
    const editingId = batchEditId.value
    let res
    if (editingId) {
      res = await bizPut('attendance/batch/' + editingId, { lessonNo: (batchForm.lessonNo || '').trim() })
    } else {
      res = await bizPost('attendance/batch', {
        classroomId: currentId.value,
        lessonNo: (batchForm.lessonNo || '').trim(),
        signDate: batchForm.signDate || null,
        signType: batchForm.signType,
        durationMinutes: Number(batchForm.durationMinutes)
      })
    }
    if (res && res.code === 200) {
      ElMessage.success(res.msg || '保存成功')
      batchOpen.value = false
      const savedId = editingId || (res.data && res.data.id) || ''
      if (!editingId) page.value = 1
      await loadBatches(savedId)
    }
  } catch (e) {
    // 业务错误（如已有口令开放批次、当天限制）由请求拦截器提示，弹窗保持打开以便修改
  } finally {
    savingBatch.value = false
  }
}

async function closeBatch() {
  const b = selectedBatch.value
  if (!b) { ElMessage.warning('请先选择考勤批次'); return }
  if (b.status !== 1) return
  try {
    await ElMessageBox.confirm('结束后学生无法使用该批次签到。确认结束「' + b.lessonNo + '」？', '结束批次确认', {
      type: 'warning',
      confirmButtonText: '确认结束',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    const res = await bizPut('attendance/batch/' + b.id, { close: true })
    if (res && res.code === 200) {
      ElMessage.success(res.msg || '已结束批次')
      await loadBatches(b.id)
    }
  } catch (e) {
    // 拦截器已提示
  }
}

async function deleteBatch() {
  const b = selectedBatch.value
  if (!b) { ElMessage.warning('请先选择考勤批次'); return }
  if (b.status === 2) return
  try {
    await ElMessageBox.confirm('空批次将删除，有考勤明细的批次将作废并保留记录。确认继续？', '删除或作废确认', {
      type: 'warning',
      confirmButtonText: '确认继续',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('attendance/batch/' + b.id)
    if (res && res.code === 200) {
      const voided = !!(res.data && res.data.voided)
      if (voided) ElMessage.warning(res.msg || '已有考勤明细，批次已作废')
      else ElMessage.success(res.msg || '已删除空批次')
      await loadBatches(voided ? b.id : '')
    }
  } catch (e) {
    // 拦截器已提示
  }
}

/* ------------------------------ 补签 / 改状态 / 登记成员 ------------------------------ */
const markOpen = ref(false)
const markRecord = ref(null)
const markMembers = ref([])
const markLoading = ref(false)
const marking = ref(false)
const markForm = reactive({ batchId: null, memberId: null, status: 'present' })

async function openMarkNew() {
  const b = selectedBatch.value
  if (!b) { ElMessage.warning('请先选择考勤批次'); return }
  if (b.status === 2) { ElMessage.warning('已作废的批次不能登记考勤'); return }
  markLoading.value = true
  try {
    const all = await fetchAllRows('member/list', { classroomId: currentId.value, sortBy: 'studentNo' })
    if (!all.length) { ElMessage.warning('课堂暂无成员，请先到「课堂成员」维护班级名单'); return }
    markMembers.value = all
    markRecord.value = null
    Object.assign(markForm, { batchId: b.id, memberId: all[0].id, status: 'present' })
    markOpen.value = true
  } catch (e) {
    // 拦截器已提示
  } finally {
    markLoading.value = false
  }
}

function openMarkRecord(row) {
  if (row.batchStatus === 2) return
  markRecord.value = row
  Object.assign(markForm, { batchId: row.batchId, memberId: null, status: row.status || 'present' })
  markOpen.value = true
}

async function saveMark() {
  const rec = markRecord.value
  if (!rec && markForm.memberId == null) { ElMessage.warning('请选择课堂成员'); return }
  if (rec) {
    const targetLabel = statusLabel(markForm.status)
    try {
      await ElMessageBox.confirm(
        '确认将「' + (rec.studentName || rec.studentNo || '') + '」的考勤状态改为「' + targetLabel + '」？',
        '修改考勤确认',
        { type: 'warning', confirmButtonText: '确认修改', cancelButtonText: '取消' }
      )
    } catch (e) {
      return
    }
  }
  marking.value = true
  try {
    const body = rec
      ? { batchId: rec.batchId, recordId: rec.id, memberId: null, status: markForm.status }
      : { batchId: markForm.batchId, recordId: null, memberId: markForm.memberId, status: markForm.status }
    const res = await bizPut('attendance/record', body)
    if (res && res.code === 200) {
      ElMessage.success(res.msg || '已登记考勤')
      markOpen.value = false
      await reload()
      startWall()
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    marking.value = false
  }
}

/* ------------------------------ 导出 / 打印 ------------------------------ */
const exporting = ref(false)
const detailHeadings = ['日期', '节次', '学号', '姓名', '状态', '签到时间', '来源']
const summaryHeadings = ['维度', '分组', '总人次', '出勤', '迟到', '请假', '缺勤', '出勤率']

function percentage(value, totalCount) {
  return (totalCount ? ((100 * value) / totalCount).toFixed(1) : '0.0') + '%'
}

function detailCells(row) {
  return [
    row.signDate || '',
    row.lessonNo || '',
    row.studentNo || '',
    row.studentName || '',
    statusLabel(row.status) + (row.batchStatus === 2 ? '（批次作废）' : ''),
    row.signTime || '',
    sourceLabel(row.source)
  ]
}

function summarize(allRows) {
  const groups = new Map()
  for (const row of allRows) {
    if (row.batchStatus === 2) continue
    if (!STATUS_KEYS.includes(row.status)) continue
    const dimensions = [
      ['按批次', row.batchId, (row.signDate || '') + ' ' + (row.lessonNo || '')],
      ['按学生', row.studentId != null ? row.studentId : 'member-' + row.memberId, (row.studentNo || '—') + ' ' + (row.studentName || '')]
    ]
    for (const [dimension, id, name] of dimensions) {
      const key = dimension + id
      if (!groups.has(key)) groups.set(key, { dimension, name, present: 0, late: 0, excused: 0, absent: 0 })
      groups.get(key)[row.status]++
    }
  }
  return [...groups.values()].map((group) => {
    const count = group.present + group.late + group.excused + group.absent
    return [
      group.dimension,
      group.name,
      count,
      group.present,
      group.late,
      group.excused,
      group.absent,
      percentage(group.present + group.late, count)
    ]
  })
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

async function exportDetails() {
  if (!currentId.value) return
  exporting.value = true
  try {
    const all = await fetchAllRows('attendance/records', filterParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可导出的考勤明细'); return }
    downloadCsv('考勤明细.csv', detailHeadings, all.map(detailCells))
    ElMessage.success('已导出 ' + all.length + ' 条考勤明细')
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

async function exportSummary() {
  if (!currentId.value) return
  exporting.value = true
  try {
    const all = await fetchAllRows('attendance/records', filterParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可汇总的考勤记录'); return }
    const summaryRows = summarize(all)
    if (!summaryRows.length) { ElMessage.warning('没有有效批次可汇总（作废批次不计入）'); return }
    downloadCsv('考勤汇总.csv', summaryHeadings, summaryRows)
    ElMessage.success('已导出考勤汇总（按批次、按学生）')
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

async function printAttendance() {
  if (!currentId.value) return
  exporting.value = true
  try {
    const all = await fetchAllRows('attendance/records', filterParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可打印的考勤记录'); return }
    const scope = selectedBatch.value
      ? selectedBatch.value.signDate + ' ' + selectedBatch.value.lessonNo
      : '全部批次'
    const meta = scope + ' · 共 ' + all.length + ' 条记录' +
      (query.status ? ' · 状态：' + statusLabel(query.status) : '') +
      (query.from || query.to ? ' · 日期：' + (query.from || '不限') + ' ~ ' + (query.to || '不限') : '')
    let html = printHeader(currentName.value + '考勤表', meta) +
      '<table><thead><tr>' + detailHeadings.map((h) => '<th>' + esc(h) + '</th>').join('') + '</tr></thead><tbody>' +
      all.map((row) => '<tr>' + detailCells(row).map((v) => '<td>' + esc(v) + '</td>').join('') + '</tr>').join('') +
      '</tbody></table>'
    const valid = all.filter((row) => row.batchStatus !== 2 && STATUS_KEYS.includes(row.status))
    if (valid.length) {
      const present = valid.filter((r) => r.status === 'present').length
      const late = valid.filter((r) => r.status === 'late').length
      const excused = valid.filter((r) => r.status === 'excused').length
      const absent = valid.filter((r) => r.status === 'absent').length
      html += '<div class="kv"><div><b>名单人次：</b>' + valid.length + '</div><div><b>出勤：</b>' + present +
        '</div><div><b>迟到：</b>' + late + '</div><div><b>请假：</b>' + excused + '</div><div><b>缺勤：</b>' + absent +
        '</div><div><b>出勤率：</b>' + percentage(present + late, valid.length) + '</div></div>' +
        '<div class="meta">统计口径：作废批次不计入；出勤率 =（出勤 + 迟到）÷ 名单人次。</div>'
    }
    printHtml(currentName.value + '考勤表', html)
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

/* ------------------------------ 初始化与生命周期 ------------------------------ */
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
  await loadBatches('')
}

onMounted(init)
onBeforeUnmount(stopWall)
onDeactivated(stopWall)
onActivated(() => {
  if (currentId.value && batchId.value !== '') startWall()
})
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.classroom-label { color: #606266; font-size: 13px; }
.tip-line { color: #7b8798; font-size: 13px; line-height: 1.6; }
.mt8 { margin-top: 8px; }
.mt12 { margin-top: 12px; }
.mb4 { margin-bottom: 4px; }
.muted { color: #909399; font-size: 12px; }
.code-text { font-family: Consolas, monospace; font-weight: 700; color: #1677ff; letter-spacing: 1px; }

/* 卡片头 */
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.card-head-left { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.card-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.card-sub { font-size: 12px; color: #8a94a6; }
.card-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }

/* 批次 */
.batch-list { display: flex; flex-wrap: wrap; gap: 10px; }
.batch-chip { display: flex; flex-direction: column; align-items: flex-start; gap: 6px; min-width: 188px; max-width: 260px; padding: 10px 12px; border: 1px solid #dfe7f2; border-radius: 10px; background: #f8fafd; cursor: pointer; text-align: left; font-family: inherit; transition: all 0.15s; }
.batch-chip:hover { border-color: #9fc4ff; background: #f2f7ff; }
.batch-chip.active { border-color: #1677ff; background: #edf5ff; box-shadow: 0 0 0 2px rgba(22, 119, 255, 0.12); }
.chip-top { display: flex; align-items: center; gap: 8px; width: 100%; }
.chip-lesson { font-size: 14px; font-weight: 600; color: #1f2d3d; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 130px; }
.chip-meta { font-size: 12px; color: #8792a6; }
.batch-empty { padding: 14px; text-align: center; color: #909399; font-size: 13px; background: #f8fafd; border: 1px dashed #d9e2ef; border-radius: 8px; }
.batch-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 22px; margin-top: 12px; padding: 10px 12px; background: #f8fafd; border: 1px solid #e8edf5; border-radius: 8px; font-size: 13px; color: #606266; }
.meta-item { display: inline-flex; align-items: center; gap: 6px; }
.meta-label { color: #8a94a6; }
.meta-item b { color: #303133; font-weight: 600; }
.meta-warn { color: #b88230; background: #fdf6ec; border-radius: 6px; padding: 3px 8px; }
.batch-tip { margin-top: 12px; padding: 10px 12px; background: #f8fafd; border: 1px dashed #d9e2ef; border-radius: 8px; color: #8792a6; font-size: 13px; }

/* 查询与工具栏 */
.query-form { margin-bottom: 2px; }
.query-form :deep(.el-form-item) { margin-right: 12px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin: 4px 0 10px; }
.toolbar-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.count-text { font-size: 13px; color: #606266; white-space: nowrap; }
.count-text b { color: #1677ff; }
.stats-head { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; margin: 6px 0 8px; }
.block-title { font-size: 14px; font-weight: 600; color: #303133; }
.block-sub { font-size: 12px; color: #98a2b3; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

/* 统计卡 */
.stat-grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 12px; }
.stat-card { position: relative; border: 1px solid #e8edf5; border-radius: 10px; padding: 12px 14px 10px; background: #f8fafd; overflow: hidden; }
.stat-card::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 3px; background: #1677ff; }
.stat-card.tone-blue::before { background: #1677ff; }
.stat-card.tone-green::before { background: #22a35a; }
.stat-card.tone-orange::before { background: #f59e0b; }
.stat-card.tone-gray::before { background: #94a3b8; }
.stat-card.tone-red::before { background: #e05a5a; }
.stat-card.tone-purple::before { background: #7c5cff; }
.stat-label { font-size: 13px; color: #6b778c; }
.stat-value { margin-top: 5px; font-size: 24px; font-weight: 700; color: #1f2d3d; line-height: 1.2; }
.stat-bar { height: 4px; border-radius: 2px; background: #e9eef6; margin: 7px 0 5px; overflow: hidden; }
.stat-bar > span { display: block; height: 100%; border-radius: 2px; background: #1677ff; transition: width 0.3s; }
.tone-green .stat-bar > span { background: #22a35a; }
.tone-orange .stat-bar > span { background: #f59e0b; }
.tone-gray .stat-bar > span { background: #94a3b8; }
.tone-red .stat-bar > span { background: #e05a5a; }
.tone-purple .stat-bar > span { background: #7c5cff; }
.stat-hint { font-size: 12px; color: #98a2b3; line-height: 1.5; min-height: 36px; }

/* 缺勤名单 */
.absent-collapse { margin-top: 10px; border-top: 1px solid #f0f2f5; border-bottom: none; }
.absent-head { font-size: 13px; font-weight: 600; color: #b85252; display: inline-flex; align-items: center; gap: 8px; }
.absent-list { display: flex; flex-direction: column; gap: 6px; }
.absent-item { display: flex; align-items: center; gap: 8px; font-size: 13px; padding: 4px 0; }
.absent-name { font-weight: 600; color: #303133; }
.absent-meta { color: #8792a6; font-size: 12px; margin-left: auto; }
.void-text { margin-left: 4px; color: #909399; font-size: 12px; }

/* 签到墙 */
.wall-empty { padding: 16px; text-align: center; color: #909399; font-size: 13px; background: #f8fafd; border: 1px dashed #d9e2ef; border-radius: 8px; }
.wall-error { padding: 12px 14px; color: #c45656; background: #fef0f0; border: 1px solid #fde2e2; border-radius: 8px; font-size: 13px; }
.wall-status { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 16px; padding: 10px 12px; background: #f8fafd; border: 1px solid #e8edf5; border-radius: 8px; font-size: 13px; color: #606266; margin-bottom: 12px; }
.wall-status b { color: #303133; }
.wall-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 10px; }
.wall-person { display: flex; align-items: center; gap: 10px; border: 1px solid #e8edf5; border-radius: 10px; padding: 10px 12px; background: #fff; }
.wall-avatar { width: 38px; height: 38px; border-radius: 50%; flex: none; display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 15px; color: #fff; background: #1677ff; }
.wall-avatar.st-late { background: #e6a23c; }
.wall-avatar.st-excused { background: #909399; }
.wall-avatar.st-absent { background: #e05a5a; }
.wall-info { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.wall-info strong { font-size: 14px; color: #1f2d3d; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 180px; }
.wall-time { font-size: 12px; color: #8792a6; display: inline-flex; align-items: center; gap: 5px; flex-wrap: wrap; }

/* 弹窗 */
.field-tip { width: 100%; margin-top: 4px; font-size: 12px; line-height: 1.55; color: #909399; }
.field-inline-tip { margin-left: 10px; font-size: 12px; color: #909399; }
.mark-student { display: flex; flex-direction: column; gap: 3px; }
.mark-student b { font-size: 15px; color: #1f2d3d; }

@media (max-width: 1280px) {
  .stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 760px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
