<template>
  <div class="app-container biz-page import-page">
    <el-card shadow="never" class="biz-hero">
      <div class="hero-head">
        <div>
          <div class="hero-title">导入导出中心</div>
          <div class="hero-sub">模块 37 · 课堂名单 / 题库题目 CSV 批量导入 · 任务回执 · 失败原因分析</div>
        </div>
        <div class="hero-links">
          <el-button link type="primary" icon="DataAnalysis" @click="go('/teaching/report')">数据导出</el-button>
          <el-button link type="primary" icon="Table" @click="go('/teaching/customreport')">自定义报表</el-button>
        </div>
      </div>
      <div class="tip-line">
        导入前请先下载模板并按模板整理 UTF-8 CSV：每次 1–200 行、文件不超过 256 KB。后端逐行校验，只有通过校验的行才会写入；失败行会给出原因并保留在回执中。
      </div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">上传并导入</span>
            <span class="card-sub">选择目标课堂与导入类型，上传 CSV 后由后端校验并写入</span>
          </div>
          <el-tag v-if="uploading" type="primary" effect="light" round>正在导入…</el-tag>
        </div>
      </template>

      <el-alert
        v-if="uploadResult"
        :type="uploadResult.fail ? 'warning' : 'success'"
        show-icon
        class="mb12"
        @close="uploadResult = null"
      >
        <template #title>
          导入完成：任务 #{{ uploadResult.id }}，共 {{ uploadResult.total }} 行，成功 {{ uploadResult.success }} 行，失败 {{ uploadResult.fail }} 行。
          <el-button link type="primary" @click="openDetail(uploadResult.id)">查看回执</el-button>
        </template>
      </el-alert>

      <div class="upload-layout">
        <div class="upload-form">
          <div class="form-grid">
            <div class="field-block">
              <div class="field-label">目标课堂</div>
              <el-select
                v-model="uploadForm.classroomId"
                placeholder="请选择目标课堂"
                style="width: 100%"
                :loading="classLoading"
                @change="onUploadClassroomChange"
              >
                <el-option
                  v-for="c in classrooms"
                  :key="c.id"
                  :label="c.name + '（' + c.code + ' · ID ' + c.id + '）'"
                  :value="c.id"
                />
              </el-select>
            </div>
            <div class="field-block">
              <div class="field-label">导入类型</div>
              <el-radio-group v-model="uploadForm.type">
                <el-radio-button value="member">课堂名单</el-radio-button>
                <el-radio-button value="exercise">题库题目</el-radio-button>
              </el-radio-group>
            </div>
          </div>

          <el-alert type="info" :closable="false" show-icon class="type-tip">
            <template #title>
              <span class="type-tip-title">{{ currentType.label }}模板表头</span>
              <code class="type-tip-code">{{ currentType.columns.join(',') }}</code>
            </template>
            <div class="type-tip-desc">{{ currentType.hint }}</div>
            <div class="type-tip-example">示例行：{{ currentType.example.join(',') }}</div>
          </el-alert>

          <div class="template-line">
            <el-button icon="Download" @click="downloadTemplate">下载 CSV 模板</el-button>
            <span class="template-hint">模板含 1 行示例数据，请替换为真实数据后再上传；下载由前端生成 UTF-8 CSV（含 BOM）。</span>
          </div>

          <div class="file-pick">
            <el-upload
              ref="uploadRef"
              v-model:file-list="uploadFiles"
              drag
              :auto-upload="false"
              :show-file-list="false"
              :limit="1"
              accept=".csv,text/csv"
              :on-change="onFileChange"
              :on-remove="onFileRemove"
              :on-exceed="onFileExceed"
            >
              <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
              <div class="el-upload__text">将 CSV 文件拖到此处，或 <em>点击选择文件</em></div>
              <template #tip>
                <div class="el-upload__tip">仅支持 .csv 文件，大小不超过 256 KB，编码 UTF-8（可带 BOM）</div>
              </template>
            </el-upload>
          </div>

          <div v-if="selectedFile" class="file-precheck">
            <div class="file-line">
              <el-icon><Document /></el-icon>
              <span class="file-name">{{ selectedFile.name }}</span>
              <span class="file-size">{{ formatSize(selectedFile.size) }}</span>
              <el-tag v-if="precheck.state === 'ok'" type="success" size="small" effect="light" round>本地预检通过</el-tag>
              <el-tag v-else-if="precheck.state === 'warn'" type="warning" size="small" effect="light" round>本地预检提示</el-tag>
              <el-tag v-else-if="precheck.state === 'error'" type="danger" size="small" effect="light" round>本地预检未通过</el-tag>
              <el-tag v-else type="info" size="small" effect="light" round>预检中…</el-tag>
            </div>
            <div class="precheck-text" :class="{ 'precheck-warn': precheck.state === 'warn', 'precheck-error': precheck.state === 'error' }">
              {{ precheck.message }}
            </div>
          </div>

          <div class="submit-line">
            <el-button
              type="primary"
              icon="Upload"
              :loading="uploading"
              :disabled="!canUpload"
              @click="submitUpload"
            >校验并导入</el-button>
            <el-button :disabled="uploading || !selectedFile" @click="clearUpload">清空选择</el-button>
            <span class="submit-hint">提交后由后端再次校验表头与每一行；失败行不会写入，并生成导入回执。</span>
          </div>
        </div>

        <div class="upload-side">
          <div class="side-title"><el-icon><InfoFilled /></el-icon> 导入说明</div>
          <ul class="rule-list">
            <li>
              <b>课堂名单</b>：表头必须是 <code>账号,学号</code>；账号须为已注册学生；同一学生或学号不能重复出现在课堂名单或文件内。
            </li>
            <li>
              <b>题库题目</b>：表头必须是 <code>题干,A,B,C,D,答案,解析</code>；四个选项都要填写且不能含竖线 <code>|</code>；答案只能是 A/B/C/D；解析可留空。
            </li>
            <li>每次上传 1–200 行，文件为 UTF-8 CSV，最大 256 KB；支持带引号字段、逗号与换行。</li>
            <li>导入完成后可在下方“导入回执”中查看成功率、失败原因分布与失败明细，并下载成功行/失败行或打印回执。</li>
          </ul>
          <div class="side-note">
            <el-icon><WarningFilled /></el-icon>
            <span>上传即写入通过校验的行，请先核对目标课堂与 CSV 内容。</span>
          </div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">导入任务</span>
            <span class="card-sub">
              共 {{ allTasks.length }} 条任务<template v-if="keyword.trim()">，关键词命中 {{ filteredTasks.length }} 条</template>
            </span>
          </div>
          <el-button icon="Refresh" :loading="tasksLoading" @click="searchTasks">刷新任务</el-button>
        </div>
      </template>

      <div class="task-overview">
        <div class="ov-item">
          <span class="ov-label">任务总数</span>
          <b>{{ allTasks.length }}</b>
        </div>
        <div class="ov-item">
          <span class="ov-label">累计导入行</span>
          <b>{{ taskStats.rows }}</b>
        </div>
        <div class="ov-item">
          <span class="ov-label">成功行</span>
          <b class="ok">{{ taskStats.success }}</b>
        </div>
        <div class="ov-item">
          <span class="ov-label">失败行</span>
          <b :class="taskStats.fail ? 'bad' : 'muted'">{{ taskStats.fail }}</b>
        </div>
        <div class="ov-item">
          <span class="ov-label">行级成功率</span>
          <b>{{ taskStats.rate }}%</b>
        </div>
        <div class="ov-item ov-success">
          <span class="ov-label">全部成功任务</span>
          <b>{{ taskStats.fullSuccess }} 条</b>
        </div>
      </div>

      <el-form :inline="true" class="query-form" @submit.prevent>
        <el-form-item label="类型">
          <el-select v-model="filters.type" style="width: 130px" @change="onFilterChange">
            <el-option label="全部类型" value="" />
            <el-option label="课堂名单" value="member" />
            <el-option label="题库题目" value="exercise" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="filters.status" style="width: 130px" @change="onFilterChange">
            <el-option label="全部状态" :value="-1" />
            <el-option label="全部成功" :value="1" />
            <el-option label="有失败行" :value="2" />
            <el-option label="处理中" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="课堂">
          <el-select v-model="filters.classroomId" style="width: 190px" @change="onFilterChange">
            <el-option label="全部课堂" :value="0" />
            <el-option
              v-for="c in classrooms"
              :key="c.id"
              :label="c.name + '（ID ' + c.id + '）'"
              :value="c.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="filters.sortBy" style="width: 130px" @change="onFilterChange">
            <el-option label="提交时间" value="time" />
            <el-option label="总行数" value="rows" />
            <el-option label="状态" value="status" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input
            v-model="keyword"
            placeholder="任务号 / 课堂 / 类型 / 状态 / 时间"
            clearable
            style="width: 235px"
            @keyup.enter="searchTasks"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="tasksLoading" @click="searchTasks">查询</el-button>
          <el-button icon="RefreshLeft" @click="resetFilters">重置</el-button>
        </el-form-item>
      </el-form>
      <div class="filter-hint-line">
        类型 / 状态 / 课堂 / 排序由后端筛选（GET /biz/import/tasks）；关键词在本页已加载的任务中即时过滤（后端任务接口无关键词参数）。
      </div>

      <div v-loading="tasksLoading" element-loading-text="正在读取导入任务…">
        <el-empty
          v-if="!filteredTasks.length"
          :image-size="72"
          :description="keyword.trim() ? '没有匹配关键词“' + keyword.trim() + '”的导入任务，请调整关键词或重置筛选' : '暂无导入任务，请先下载模板并上传 CSV'"
        />
        <template v-else>
          <el-table :data="pagedTasks" border stripe class="task-table">
            <el-table-column label="任务号" width="82" align="center">
              <template #default="{ row }"><span class="task-id">#{{ row.id }}</span></template>
            </el-table-column>
            <el-table-column prop="createTime" label="提交时间" width="168" />
            <el-table-column label="类型" width="104">
              <template #default="{ row }">
                <el-tag :type="row.type === 'member' ? 'primary' : 'success'" effect="light" size="small">
                  {{ typeLabel(row.type) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="课堂" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">
                {{ row.classroomName || '—' }} <span class="muted">#{{ row.classroomId }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag :type="statusTag(row.status)" effect="light" size="small">{{ statusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="total" label="总行数" width="74" align="center" />
            <el-table-column label="成功" width="68" align="center">
              <template #default="{ row }"><span class="ok">{{ row.success ?? 0 }}</span></template>
            </el-table-column>
            <el-table-column label="失败" width="68" align="center">
              <template #default="{ row }"><span :class="Number(row.fail || 0) > 0 ? 'bad' : 'muted'">{{ row.fail ?? 0 }}</span></template>
            </el-table-column>
            <el-table-column label="成功率" width="94" align="center">
              <template #default="{ row }">
                <span :class="Number(row.fail || 0) > 0 ? 'bad' : 'ok'">{{ fmtRate(rateOf(row)) }}%</span>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="86" align="center">
              <template #default="{ row }">{{ row.elapsedMs ?? 0 }} ms</template>
            </el-table-column>
            <el-table-column label="操作" width="112" align="center" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" icon="View" @click="openDetail(row.id)">查看回执</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pager-line">
            <span class="pager-hint">
              第 {{ page }} / {{ Math.max(1, Math.ceil(filteredTasks.length / pageSize)) }} 页 ·
              本页 {{ pagedTasks.length }} 条{{ keyword.trim() ? ' · 已按关键词过滤' : '' }}
            </span>
            <el-pagination
              v-model:current-page="page"
              v-model:page-size="pageSize"
              :page-sizes="[5, 10, 20, 50]"
              :total="filteredTasks.length"
              background
              layout="total, sizes, prev, pager, next, jumper"
              @size-change="page = 1"
            />
          </div>
        </template>
      </div>
    </el-card>

    <el-card v-if="detail || detailLoading" ref="detailRef" shadow="never" class="mt12 detail-card">
      <template #header>
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-title">导入回执<template v-if="detail"> #{{ detail.id }}</template></span>
            <span v-if="detail" class="card-sub">
              {{ typeLabel(detail.type) }} · {{ detail.classroomName || '—' }} · {{ detail.createTime }}
            </span>
          </div>
          <div class="card-actions">
            <el-button
              icon="Download"
              plain
              :disabled="!detail || !canDownloadSuccess"
              :title="successIsPlaceholder ? '该任务仅保存了汇总回执，没有逐行成功明细' : ''"
              @click="downloadSuccess"
            >下载成功行</el-button>
            <el-button
              icon="Download"
              plain
              type="warning"
              :disabled="!detail || !failRows.length"
              @click="downloadFailure"
            >下载失败行</el-button>
            <el-button icon="Printer" plain :disabled="!detail" @click="printReceipt">打印回执</el-button>
            <el-button icon="Close" text @click="closeDetail">收起回执</el-button>
          </div>
        </div>
      </template>

      <div v-loading="detailLoading" element-loading-text="正在读取回执…">
        <el-alert v-if="detailError" type="error" :title="detailError" :closable="false" show-icon class="mb10" />
        <el-empty v-if="!detail && !detailLoading" :image-size="56" description="请选择一条导入任务查看回执" />
        <template v-if="detail">
          <div class="receipt-meta">
            <div class="receipt-meta-item"><span>任务号</span><b>#{{ detail.id }}</b></div>
            <div class="receipt-meta-item"><span>导入类型</span><b>{{ typeLabel(detail.type) }}</b></div>
            <div class="receipt-meta-item"><span>目标课堂</span><b>{{ detail.classroomName || '—' }}（ID {{ detail.classroomId }}）</b></div>
            <div class="receipt-meta-item"><span>提交时间</span><b>{{ detail.createTime }}</b></div>
            <div class="receipt-meta-item"><span>处理耗时</span><b>{{ detail.elapsedMs ?? 0 }} ms</b></div>
            <div class="receipt-meta-item">
              <span>任务状态</span>
              <el-tag :type="statusTag(detail.status)" size="small" effect="light">{{ statusLabel(detail.status) }}</el-tag>
            </div>
          </div>

          <div class="receipt-grid">
            <div class="receipt-panel">
              <div class="panel-title"><span class="panel-dot dot-green"></span>导入结果</div>
              <div class="receipt-result-flex">
                <div class="donut-wrap">
                  <div v-if="Number(detail.total || 0) > 0" ref="resultChartRef" class="chart-box result-chart"></div>
                  <el-empty v-else :image-size="46" description="无行数据" />
                </div>
                <div class="result-nums">
                  <div class="result-rate">
                    <span>成功率</span>
                    <b :class="Number(detail.fail || 0) > 0 ? 'warn-text' : 'ok'">{{ fmtRate(successRate(detail)) }}%</b>
                  </div>
                  <div class="result-row"><span>总行数</span><b>{{ detail.total ?? 0 }}</b></div>
                  <div class="result-row"><span>成功行</span><b class="ok">{{ detail.success ?? 0 }}</b></div>
                  <div class="result-row"><span>失败行</span><b :class="Number(detail.fail || 0) > 0 ? 'bad' : 'muted'">{{ detail.fail ?? 0 }}</b></div>
                  <div class="result-row"><span>失败率</span><b :class="Number(detail.fail || 0) > 0 ? 'bad' : 'muted'">{{ fmtRate(failRate(detail)) }}%</b></div>
                </div>
              </div>
              <el-progress
                :percentage="successPct(detail)"
                :stroke-width="10"
                :show-text="false"
                :color="Number(detail.fail || 0) > 0 ? '#e6a23c' : '#67c23a'"
                class="rate-progress"
              />
              <div class="panel-foot">
                {{ Number(detail.fail || 0) > 0
                  ? '部分行未通过校验：失败行未写入课堂数据，可查看下方失败原因与明细。'
                  : '全部行通过校验并成功写入。' }}
              </div>
            </div>

            <div class="receipt-panel">
              <div class="panel-title"><span class="panel-dot dot-orange"></span>失败原因分布</div>
              <template v-if="failureReasons.length">
                <div ref="reasonChartRef" class="chart-box" :style="{ height: reasonChartHeight + 'px' }"></div>
                <div class="reason-list">
                  <div v-for="r in failureReasons" :key="r.reason" class="reason-row">
                    <span class="reason-name" :title="r.reason">{{ r.reason }}</span>
                    <span class="reason-count">{{ r.count }} 行 · {{ reasonPercent(r.count) }}%</span>
                  </div>
                </div>
              </template>
              <el-empty v-else :image-size="52" description="暂无失败记录，全部行导入成功" />
            </div>
          </div>

          <div class="section-head">
            <div class="section-head-left">
              <span class="section-title">失败明细</span>
              <span class="section-sub">共 {{ failRows.length }} 行失败 · 失败行未写入课堂数据</span>
            </div>
          </div>
          <el-table v-if="failRows.length" :data="failRows" border stripe size="small" max-height="340">
            <el-table-column label="行号" width="76" align="center">
              <template #default="{ row }">{{ row.line || '—' }}</template>
            </el-table-column>
            <el-table-column label="字段" width="120">
              <template #default="{ row }">
                <el-tag type="danger" effect="plain" size="small">{{ row.field || '—' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="reason" label="失败原因" min-width="220" show-overflow-tooltip />
            <el-table-column label="原始内容" min-width="260" show-overflow-tooltip>
              <template #default="{ row }">{{ (row.values || []).join(' · ') || '—' }}</template>
            </el-table-column>
          </el-table>
          <el-empty v-else :image-size="48" description="暂无失败行" />

          <div class="section-head success-head">
            <div class="section-head-left">
              <span class="section-title">成功明细</span>
              <span class="section-sub">共 {{ successRows.length }} 行成功{{ successIsPlaceholder ? '（历史汇总占位记录）' : '' }}</span>
              <el-button link type="primary" size="small" @click="showSuccessRows = !showSuccessRows">
                {{ showSuccessRows ? '收起成功明细' : '展开成功明细' }}
              </el-button>
            </div>
          </div>
          <el-alert
            v-if="successIsPlaceholder"
            type="info"
            :closable="false"
            show-icon
            class="mb10"
            title="该任务为历史种子回执，后端只保存了汇总信息（成功行明细为占位记录），因此无法逐行查看或下载成功行；失败行仍可正常下载。"
          />
          <template v-if="showSuccessRows">
            <el-table v-if="successRows.length" :data="successRows" border stripe size="small" max-height="300">
              <el-table-column label="行号" width="76" align="center">
                <template #default="{ row }">{{ row.line || '—' }}</template>
              </el-table-column>
              <template v-if="successIsPlaceholder">
                <el-table-column label="说明" min-width="240">
                  <template #default="{ row }">{{ row.reason || row.field || '—' }}</template>
                </el-table-column>
              </template>
              <template v-else>
                <el-table-column
                  v-for="(col, i) in detailColumns"
                  :key="i"
                  :label="col"
                  min-width="120"
                  show-overflow-tooltip
                >
                  <template #default="{ row }">{{ row.values && row.values[i] != null ? row.values[i] : '—' }}</template>
                </el-table-column>
              </template>
            </el-table>
            <el-empty v-else :image-size="48" description="暂无成功行" />
          </template>
        </template>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, genFileId } from 'element-plus'
import * as echarts from 'echarts'
import {
  bizGet,
  bizUpload,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

const MAX_BYTES = 256 * 1024
const TYPE_INFO = {
  member: {
    label: '课堂名单',
    columns: ['账号', '学号'],
    example: ['stu01', '20260001'],
    hint: '账号须为已注册学生账号；同一学生或学号不能重复出现在课堂名单或文件内。'
  },
  exercise: {
    label: '题库题目',
    columns: ['题干', 'A', 'B', 'C', 'D', '答案', '解析'],
    example: ['Java 中哪个关键字用于继承？', 'extends', 'implements', 'return', 'static', 'A', 'extends 用于继承类。'],
    hint: '题干不超过 500 字；四个选项都要填写且不能含竖线 "|"、每项最多 200 字；答案只能为 A/B/C/D；解析可留空（最多 2000 字）。'
  }
}

const route = useRoute()
const router = useRouter()

const classrooms = ref([])
const classLoading = ref(false)

const uploadForm = reactive({ classroomId: null, type: 'member' })
const uploadRef = ref()
const uploadFiles = ref([])
const selectedFile = ref(null)
const precheck = reactive({ state: '', message: '' })
let precheckSeq = 0
const uploading = ref(false)
const uploadResult = ref(null)

const allTasks = ref([])
const tasksLoading = ref(false)
const keyword = ref('')
const filters = reactive({ type: '', status: -1, classroomId: 0, sortBy: 'time' })
const page = ref(1)
const pageSize = ref(10)

const detailRef = ref(null)
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')
const showSuccessRows = ref(false)
const resultChartRef = ref(null)
const reasonChartRef = ref(null)
let resultChart = null
let reasonChart = null
let resizeObserver = null
let tasksSeq = 0
let detailSeq = 0

const currentType = computed(() => TYPE_INFO[uploadForm.type] || TYPE_INFO.member)
const canUpload = computed(() => !!selectedFile.value && !!Number(uploadForm.classroomId) && !uploading.value)

const filteredTasks = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  if (!kw) return allTasks.value
  return allTasks.value.filter(task => {
    const haystack = [
      task.id,
      '#' + task.id,
      task.type,
      typeLabel(task.type),
      task.classroomId,
      task.classroomName,
      task.status,
      statusLabel(task.status),
      task.createTime,
      task.total,
      task.success,
      task.fail
    ]
    return haystack.some(v => String(v == null ? '' : v).toLowerCase().includes(kw))
  })
})
const pagedTasks = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredTasks.value.slice(start, start + pageSize.value)
})
const taskStats = computed(() => {
  const list = allTasks.value
  const rows = list.reduce((sum, t) => sum + Number(t.total || 0), 0)
  const success = list.reduce((sum, t) => sum + Number(t.success || 0), 0)
  const fail = list.reduce((sum, t) => sum + Number(t.fail || 0), 0)
  return {
    rows,
    success,
    fail,
    rate: fmtRate(rows ? success * 100 / rows : 0),
    fullSuccess: list.filter(t => Number(t.status) === 1).length
  }
})

const failRows = computed(() => (detail.value && detail.value.failRows) || [])
const successRows = computed(() => (detail.value && detail.value.successRows) || [])
const detailColumns = computed(() => (detail.value && detail.value.columns) || [])
const successIsPlaceholder = computed(() => {
  const rows = successRows.value
  return rows.length > 0 && rows.every(r => !r.values || !r.values.length)
})
const canDownloadSuccess = computed(() => successRows.value.length > 0 && !successIsPlaceholder.value)
const failureReasons = computed(() => {
  const map = (detail.value && detail.value.failureReasons) || {}
  return Object.entries(map)
    .map(([reason, count]) => ({ reason, count: Number(count) || 0 }))
    .sort((a, b) => b.count - a.count)
})
const reasonChartHeight = computed(() => Math.max(140, failureReasons.value.length * 46 + 34))

function fmtRate(value) {
  const n = Number(value)
  if (!Number.isFinite(n)) return '0'
  return Number.isInteger(n) ? String(n) : n.toFixed(1)
}
function rateOf(task) {
  const total = Number((task && task.total) || 0)
  return total ? Number((task && task.success) || 0) * 100 / total : 0
}
function successRate(d) {
  return rateOf(d)
}
function failRate(d) {
  const total = Number((d && d.total) || 0)
  return total ? Number((d && d.fail) || 0) * 100 / total : 0
}
function successPct(d) {
  const n = Number(successRate(d))
  return Number.isFinite(n) ? Math.min(100, Math.max(0, Math.round(n * 10) / 10)) : 0
}
function reasonPercent(count) {
  const total = Number((detail.value && detail.value.fail) || 0)
  return total ? Math.round(Number(count || 0) * 1000 / total) / 10 : 0
}
function typeLabel(type) {
  return (TYPE_INFO[type] && TYPE_INFO[type].label) || type || '未知类型'
}
function statusLabel(status) {
  if (Number(status) === 1) return '全部成功'
  if (Number(status) === 2) return '有失败行'
  return '处理中'
}
function statusTag(status) {
  if (Number(status) === 1) return 'success'
  if (Number(status) === 2) return 'warning'
  return 'info'
}
function formatSize(bytes) {
  const n = Number(bytes || 0)
  if (n < 1024) return n + ' B'
  return (n / 1024).toFixed(1) + ' KB'
}
function go(path) {
  router.push(path)
}

async function loadClassrooms() {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list', {})
    if (!res || res.code !== 200 || !Array.isArray(res.data)) {
      ElMessage.error((res && res.msg) || '课堂列表读取失败')
      return
    }
    classrooms.value = res.data
    if (!classrooms.value.some(c => c.id === Number(uploadForm.classroomId))) {
      const wanted = Number(route.query.classroomId) || Number(getClassroomId()) || 1
      const chosen = classrooms.value.find(c => c.id === wanted)
        || classrooms.value.find(c => c.id === 1)
        || classrooms.value[0]
        || null
      uploadForm.classroomId = chosen ? chosen.id : null
      if (chosen) setCurrentClassroom(chosen)
    }
    if (!classrooms.value.some(c => c.id === Number(filters.classroomId))) filters.classroomId = 0
  } catch (e) {
    ElMessage.error((e && e.message) || '课堂列表读取失败')
  } finally {
    classLoading.value = false
  }
}

function onUploadClassroomChange() {
  const c = classrooms.value.find(x => x.id === Number(uploadForm.classroomId))
  if (c) setCurrentClassroom(c)
}

function downloadCsv(name, columns, rows) {
  const csvCell = (value) => {
    let text = String(value == null ? '' : value)
    if (/^[=+@\-\t\r\n]/.test(text)) text = "'" + text
    return '"' + text.replace(/"/g, '""') + '"'
  }
  const lines = [columns, ...rows].map(values => values.map(csvCell).join(','))
  const blob = new Blob(['\uFEFF' + lines.join('\r\n') + '\r\n'], { type: 'text/csv;charset=UTF-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = name + '.csv'
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function downloadTemplate() {
  downloadCsv(currentType.value.label + '模板', currentType.value.columns, [currentType.value.example])
  ElMessage.success(currentType.value.label + ' CSV 模板已开始下载')
}

function parseCsvLine(line) {
  const cells = []
  let cell = ''
  let quoted = false
  for (let i = 0; i < line.length; i++) {
    const ch = line[i]
    if (quoted) {
      if (ch === '"') {
        if (line[i + 1] === '"') { cell += '"'; i++ } else quoted = false
      } else {
        cell += ch
      }
    } else if (ch === '"' && cell === '') {
      quoted = true
    } else if (ch === ',') {
      cells.push(cell)
      cell = ''
    } else {
      cell += ch
    }
  }
  cells.push(cell)
  return cells
}

async function runPrecheck(raw) {
  const seq = ++precheckSeq
  const info = currentType.value
  precheck.state = ''
  precheck.message = '正在本地预检表头…'
  try {
    const text = await raw.text()
    if (seq !== precheckSeq) return
    const source = text.charCodeAt(0) === 0xFEFF ? text.slice(1) : text
    const firstBreak = source.search(/\r\n|\n|\r/)
    const headerLine = firstBreak >= 0 ? source.slice(0, firstBreak) : source
    const rest = firstBreak >= 0 ? source.slice(firstBreak).replace(/^(\r\n|\n|\r)+/, '') : ''
    const cells = parseCsvLine(headerLine)
    const headerOk = cells.length === info.columns.length && cells.every((c, i) => c === info.columns[i])
    if (!headerOk) {
      precheck.state = 'warn'
      precheck.message = '表头为「' + (cells.join(',') || '（空）') + '」，与「' + info.label + '」模板表头「' + info.columns.join(',') + '」不一致；提交后后端校验会拒绝该文件。'
    } else if (!rest.trim()) {
      precheck.state = 'warn'
      precheck.message = '表头正确，但未检测到数据行；后端要求每次导入包含 1–200 条数据。'
    } else {
      precheck.state = 'ok'
      precheck.message = '表头与「' + info.label + '」模板一致；提交后由后端逐行校验并写入，失败行不会写入。'
    }
  } catch (e) {
    if (seq !== precheckSeq) return
    precheck.state = 'error'
    precheck.message = '无法读取文件内容，请确认文件为 UTF-8 CSV。'
  }
}

function clearUpload() {
  precheckSeq++
  try { uploadRef.value && uploadRef.value.clearFiles() } catch (e) { /* 忽略清空异常 */ }
  uploadFiles.value = []
  selectedFile.value = null
  precheck.state = ''
  precheck.message = ''
}

function onFileChange(uploadFile) {
  const raw = uploadFile && uploadFile.raw
  if (!raw) return
  if (!/\.csv$/i.test(raw.name || '')) {
    ElMessage.warning('仅支持 .csv 文件，请选择 CSV 模板文件')
    clearUpload()
    return
  }
  if (!raw.size) {
    ElMessage.warning('文件内容为空，请重新选择')
    clearUpload()
    return
  }
  if (raw.size > MAX_BYTES) {
    ElMessage.warning('文件大小不能超过 256 KB')
    clearUpload()
    return
  }
  selectedFile.value = raw
  runPrecheck(raw)
}

function onFileRemove() {
  precheckSeq++
  selectedFile.value = null
  precheck.state = ''
  precheck.message = ''
}

function onFileExceed(files) {
  const file = files && files[0]
  if (!file) return
  try { uploadRef.value && uploadRef.value.clearFiles() } catch (e) { /* 忽略 */ }
  uploadFiles.value = []
  file.uid = genFileId()
  if (uploadRef.value) uploadRef.value.handleStart(file)
}

watch(() => uploadForm.type, () => {
  if (selectedFile.value) runPrecheck(selectedFile.value)
})

async function submitUpload() {
  if (uploading.value) return
  const classroomId = Number(uploadForm.classroomId)
  if (!classroomId) { ElMessage.warning('请选择目标课堂'); return }
  const raw = selectedFile.value
  if (!raw) { ElMessage.warning('请先选择要导入的 CSV 文件'); return }
  if (!/\.csv$/i.test(raw.name || '')) { ElMessage.warning('仅支持 .csv 文件'); return }
  if (raw.size > MAX_BYTES) { ElMessage.warning('文件大小不能超过 256 KB'); return }
  const c = classrooms.value.find(x => x.id === classroomId)
  try {
    await ElMessageBox.confirm(
      '将把「' + currentType.value.label + '」CSV 校验并写入课堂「' + (c ? c.name : ('#' + classroomId)) + '」。通过校验的行会立即写入，失败行不会写入。确定继续？',
      '校验并导入',
      { type: 'warning', confirmButtonText: '校验并导入', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  uploading.value = true
  uploadResult.value = null
  try {
    const fd = new FormData()
    fd.append('classroomId', String(classroomId))
    fd.append('type', uploadForm.type)
    fd.append('file', raw, raw.name)
    const res = await bizUpload('import/upload', fd)
    if (!res || res.code !== 200) {
      ElMessage.error((res && res.msg) || '导入失败')
      return
    }
    const data = res.data || {}
    uploadResult.value = { id: data.id, total: data.total, success: data.success, fail: data.fail }
    ElMessage.success(Number(data.fail || 0) > 0
      ? '导入完成：成功 ' + (data.success || 0) + ' 行，失败 ' + (data.fail || 0) + ' 行'
      : '导入完成：' + (data.success || 0) + ' 行全部成功')
    clearUpload()
    await loadTasks()
    await openDetail(data.id)
  } catch (e) {
    ElMessage.error((e && e.message) || '上传失败，请检查文件和网络')
  } finally {
    uploading.value = false
  }
}

async function loadTasks() {
  const seq = ++tasksSeq
  tasksLoading.value = true
  try {
    const res = await bizGet('import/tasks', {
      type: filters.type,
      status: filters.status,
      classroomId: filters.classroomId,
      sortBy: filters.sortBy
    })
    if (seq !== tasksSeq) return
    if (!res || res.code !== 200 || !Array.isArray(res.data)) {
      ElMessage.error((res && res.msg) || '导入任务读取失败')
      return
    }
    allTasks.value = res.data
    const maxPage = Math.max(1, Math.ceil(filteredTasks.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  } catch (e) {
    if (seq !== tasksSeq) return
    ElMessage.error((e && e.message) || '导入任务读取失败')
  } finally {
    if (seq === tasksSeq) tasksLoading.value = false
  }
}

function onFilterChange() {
  page.value = 1
  loadTasks()
}
function searchTasks() {
  page.value = 1
  loadTasks()
}
function resetFilters() {
  filters.type = ''
  filters.status = -1
  filters.classroomId = 0
  filters.sortBy = 'time'
  keyword.value = ''
  page.value = 1
  loadTasks()
}
watch(keyword, () => { page.value = 1 })

function disposeDetailCharts() {
  if (resizeObserver) {
    resizeObserver.disconnect()
    resizeObserver = null
  }
  if (resultChart) { try { resultChart.dispose() } catch (e) { /* 忽略 */ } resultChart = null }
  if (reasonChart) { try { reasonChart.dispose() } catch (e) { /* 忽略 */ } reasonChart = null }
}

async function renderDetailCharts() {
  disposeDetailCharts()
  await nextTick()
  const d = detail.value
  if (!d) return

  if (resultChartRef.value && Number(d.total || 0) > 0) {
    const success = Number(d.success || 0)
    const fail = Number(d.fail || 0)
    resultChart = echarts.init(resultChartRef.value)
    resultChart.setOption({
      tooltip: {
        trigger: 'item',
        formatter: (p) => p.name + '：' + p.value + ' 行（' + p.percent + '%）'
      },
      legend: {
        bottom: 0,
        icon: 'circle',
        itemWidth: 10,
        itemHeight: 10,
        itemGap: 18,
        textStyle: { color: '#606266', fontSize: 12 }
      },
      series: [{
        type: 'pie',
        radius: ['56%', '76%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: false,
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: {
          show: true,
          position: 'center',
          formatter: '{rate|' + fmtRate(successRate(d)) + '%}\n{tip|成功率}',
          rich: {
            rate: { fontSize: 24, fontWeight: 700, color: '#303133', lineHeight: 32 },
            tip: { fontSize: 12, color: '#909399', lineHeight: 20 }
          }
        },
        labelLine: { show: false },
        emphasis: { scale: true, scaleSize: 4 },
        data: [
          { value: success, name: '成功', itemStyle: { color: '#67c23a' } },
          { value: fail, name: '失败', itemStyle: { color: '#f56c6c' } }
        ]
      }]
    })
  }

  if (reasonChartRef.value && failureReasons.value.length) {
    const reasons = failureReasons.value
    reasonChart = echarts.init(reasonChartRef.value)
    reasonChart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (ps) => ps[0].name + '：' + ps[0].value + ' 行'
      },
      grid: { left: 10, right: 54, top: 8, bottom: 8, containLabel: true },
      xAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: '#909399' },
        splitLine: { lineStyle: { type: 'dashed', color: '#ebeef5' } }
      },
      yAxis: {
        type: 'category',
        inverse: true,
        data: reasons.map(r => r.reason),
        axisTick: { show: false },
        axisLine: { show: false },
        axisLabel: { color: '#606266', fontSize: 12, width: 150, overflow: 'truncate' }
      },
      series: [{
        type: 'bar',
        barMaxWidth: 20,
        data: reasons.map(r => r.count),
        itemStyle: { color: '#e6a23c', borderRadius: [0, 6, 6, 0] },
        label: { show: true, position: 'right', formatter: '{c} 行', color: '#606266', fontSize: 12 }
      }]
    })
  }

  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => {
      if (resultChart) { try { resultChart.resize() } catch (e) { /* 忽略 */ } }
      if (reasonChart) { try { reasonChart.resize() } catch (e) { /* 忽略 */ } }
    })
    if (resultChartRef.value) resizeObserver.observe(resultChartRef.value)
    if (reasonChartRef.value) resizeObserver.observe(reasonChartRef.value)
  }
}

async function openDetail(id) {
  const taskId = Number(id)
  if (!taskId) return
  const seq = ++detailSeq
  detailError.value = ''
  detailLoading.value = true
  detail.value = null
  showSuccessRows.value = false
  disposeDetailCharts()
  try {
    const res = await bizGet('import/detail', { id: taskId })
    if (seq !== detailSeq) return
    if (!res || res.code !== 200 || !res.data) {
      const msg = (res && res.msg) || '导入回执读取失败'
      detailError.value = msg
      ElMessage.error(msg)
      return
    }
    detail.value = res.data
    await renderDetailCharts()
    if (seq !== detailSeq) return
    await nextTick()
    if (detailRef.value && typeof detailRef.value.scrollIntoView === 'function') {
      detailRef.value.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  } catch (e) {
    if (seq !== detailSeq) return
    const msg = (e && e.message) || '导入回执读取失败'
    detailError.value = msg
    ElMessage.error(msg)
  } finally {
    if (seq === detailSeq) detailLoading.value = false
  }
}

function closeDetail() {
  detailSeq++
  detailLoading.value = false
  detail.value = null
  detailError.value = ''
  showSuccessRows.value = false
  disposeDetailCharts()
}

function downloadSuccess() {
  const d = detail.value
  if (!d || !canDownloadSuccess.value) {
    ElMessage.warning('该任务没有可下载的逐行成功明细')
    return
  }
  const rows = successRows.value.map(r => r.values || [])
  const columns = detailColumns.value.length ? detailColumns.value : (rows[0] || [])
  downloadCsv('导入成功-' + d.id, columns, rows)
  ElMessage.success('成功行 CSV 已开始下载（' + rows.length + ' 行）')
}

function downloadFailure() {
  const d = detail.value
  if (!d || !failRows.value.length) {
    ElMessage.warning('该任务没有失败行')
    return
  }
  downloadCsv(
    '导入失败-' + d.id,
    ['行号', '字段', '原因', '原始内容'],
    failRows.value.map(r => [
      r.line == null ? '' : r.line,
      r.field || '',
      r.reason || '',
      (r.values || []).join(' · ')
    ])
  )
  ElMessage.success('失败行 CSV 已开始下载（' + failRows.value.length + ' 行）')
}

function printReceipt() {
  const d = detail.value
  if (!d) return
  const total = Number(d.total || 0)
  const success = Number(d.success || 0)
  const fail = Number(d.fail || 0)
  let html = printHeader(
    '导入回执 #' + d.id,
    typeLabel(d.type) + ' ｜ 课堂：' + (d.classroomName || '—') + ' ｜ 提交时间：' + d.createTime + ' ｜ 耗时：' + (d.elapsedMs ?? 0) + ' ms'
  )
  html += '<div class="kv">'
    + '<div><b>总行数：</b>' + total + ' 行</div>'
    + '<div><b>成功：</b>' + success + ' 行</div>'
    + '<div><b>失败：</b>' + fail + ' 行</div>'
    + '<div><b>成功率：</b>' + fmtRate(successRate(d)) + '%</div>'
    + '<div><b>失败率：</b>' + fmtRate(failRate(d)) + '%</div>'
    + '<div><b>任务状态：</b>' + esc(statusLabel(d.status)) + '</div>'
    + '</div>'
  html += '<h2>失败原因分布</h2>'
  if (failureReasons.value.length) {
    html += '<table><thead><tr><th>失败原因</th><th>行数</th><th>占比</th></tr></thead><tbody>'
    for (const r of failureReasons.value) {
      html += '<tr><td>' + esc(r.reason) + '</td><td>' + r.count + ' 行</td><td>' + reasonPercent(r.count) + '%</td></tr>'
    }
    html += '</tbody></table>'
  } else {
    html += '<p>暂无失败记录，全部行导入成功。</p>'
  }
  html += '<h2>失败明细（' + failRows.value.length + ' 行）</h2>'
  if (failRows.value.length) {
    html += '<table><thead><tr><th>行号</th><th>字段</th><th>原因</th><th>原始内容</th></tr></thead><tbody>'
    for (const r of failRows.value) {
      html += '<tr>'
        + '<td>' + esc(r.line || '—') + '</td>'
        + '<td>' + esc(r.field || '—') + '</td>'
        + '<td>' + esc(r.reason || '—') + '</td>'
        + '<td>' + esc((r.values || []).join(' · ') || '—') + '</td>'
        + '</tr>'
    }
    html += '</tbody></table>'
  } else {
    html += '<p>暂无失败行。</p>'
  }
  html += '<p style="color:#6b7280;font-size:12px">说明：成功行明细可通过“下载成功行”获取；失败行未写入课堂数据。</p>'
  printHtml('导入回执 #' + d.id, html)
}

onMounted(async () => {
  await loadClassrooms()
  await loadTasks()
})
onBeforeUnmount(disposeDetailCharts)
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-top: 4px; color: #8a94a6; font-size: 13px; }
.hero-links { display: flex; gap: 4px; flex-wrap: wrap; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 10px; line-height: 1.6; }
.mt12 { margin-top: 12px; }
.mb10 { margin-bottom: 10px; }
.mb12 { margin-bottom: 12px; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.card-head-left { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.card-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.card-sub { font-size: 12px; color: #8a94a6; }
.card-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.upload-layout { display: grid; grid-template-columns: minmax(0, 1.65fr) minmax(280px, 1fr); gap: 18px; align-items: start; }
.upload-form { min-width: 0; }
.upload-side { padding: 14px 16px; border-radius: 10px; background: #f7f9fc; border: 1px solid #edf1f7; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.field-block { min-width: 0; }
.field-label { font-size: 13px; color: #606266; margin-bottom: 6px; }
.type-tip { margin-top: 12px; }
.type-tip-title { margin-right: 8px; font-weight: 600; }
.type-tip-code { padding: 1px 6px; border-radius: 4px; background: #ecf5ff; color: #337ecc; font-family: Consolas, Monaco, monospace; font-size: 12px; }
.type-tip-desc { margin-top: 4px; font-size: 12px; color: #606266; line-height: 1.6; }
.type-tip-example { margin-top: 2px; font-size: 12px; color: #909399; word-break: break-all; line-height: 1.6; }
.template-line { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.template-hint { font-size: 12px; color: #909399; line-height: 1.6; }
.file-pick { margin-top: 12px; }
.file-pick :deep(.el-upload-dragger) { padding: 22px 16px; border-radius: 10px; }
.file-pick :deep(.el-upload__tip) { margin-top: 6px; color: #909399; font-size: 12px; }
.file-precheck { margin-top: 10px; padding: 10px 12px; border-radius: 8px; background: #f7f9fc; border: 1px solid #edf1f7; }
.file-line { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 13px; color: #303133; }
.file-name { font-weight: 600; word-break: break-all; }
.file-size { font-size: 12px; color: #909399; }
.precheck-text { margin-top: 6px; font-size: 12px; color: #67c23a; line-height: 1.6; }
.precheck-text.precheck-warn { color: #b88230; }
.precheck-text.precheck-error { color: #c45656; }
.submit-line { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 14px; }
.submit-hint { font-size: 12px; color: #909399; line-height: 1.6; }
.side-title { display: flex; align-items: center; gap: 6px; font-size: 14px; font-weight: 600; color: #303133; margin-bottom: 8px; }
.rule-list { margin: 0; padding-left: 18px; color: #606266; font-size: 13px; line-height: 1.85; }
.rule-list li { margin-bottom: 6px; }
.rule-list code { padding: 1px 5px; border-radius: 3px; background: #eef2f7; color: #337ecc; font-family: Consolas, Monaco, monospace; font-size: 12px; }
.side-note { display: flex; align-items: flex-start; gap: 6px; margin-top: 12px; padding: 8px 10px; border-radius: 6px; background: #fdf6ec; color: #b88230; font-size: 12px; line-height: 1.6; }
.task-overview { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.ov-item { flex: 1 1 120px; padding: 10px 14px; border-radius: 8px; background: #f7f9fc; border: 1px solid #edf1f7; }
.ov-label { display: block; font-size: 12px; color: #8a94a6; margin-bottom: 2px; }
.ov-item b { font-size: 20px; color: #1f2d3d; font-weight: 700; }
.ov-item.ov-success b { font-size: 16px; }
.query-form { margin-bottom: 2px; }
.filter-hint-line { margin: 0 0 10px; font-size: 12px; color: #909399; line-height: 1.6; }
.muted { color: #b1b7c2; }
.ok { color: #529b2e; font-weight: 600; }
.bad { color: #c45656; font-weight: 600; }
.warn-text { color: #b88230; }
.task-id { font-family: Consolas, Monaco, monospace; font-weight: 700; color: #1677ff; }
.task-table :deep(.el-table__header th) { background: #f5f7fa; color: #303133; font-weight: 600; }
.pager-line { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
.pager-hint { font-size: 12px; color: #909399; }
.detail-card { border-top: 3px solid #409eff; scroll-margin-top: 12px; }
.receipt-meta { display: flex; flex-wrap: wrap; gap: 8px 26px; padding: 10px 12px; margin-bottom: 12px; border-radius: 8px; background: #f7f9fc; font-size: 13px; }
.receipt-meta-item { display: inline-flex; align-items: center; gap: 6px; color: #606266; }
.receipt-meta-item > span { color: #909399; }
.receipt-meta-item b { color: #303133; font-weight: 600; }
.receipt-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.1fr); gap: 12px; }
.receipt-panel { padding: 12px 14px 10px; border: 1px solid #edf1f7; border-radius: 10px; background: #fff; min-width: 0; }
.panel-title { display: flex; align-items: center; gap: 6px; font-size: 14px; font-weight: 600; color: #303133; margin-bottom: 4px; }
.panel-dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #409eff; }
.dot-green { background: #67c23a; }
.dot-orange { background: #e6a23c; }
.receipt-result-flex { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.donut-wrap { flex: 1 1 200px; min-width: 180px; }
.chart-box { width: 100%; height: 210px; }
.result-chart { height: 200px; }
.result-nums { flex: 1 1 150px; min-width: 140px; }
.result-rate { display: flex; align-items: baseline; justify-content: space-between; padding-bottom: 6px; margin-bottom: 6px; border-bottom: 1px dashed #e4e7ed; font-size: 13px; color: #606266; }
.result-rate b { font-size: 24px; font-weight: 700; color: #1f2d3d; }
.result-row { display: flex; align-items: center; justify-content: space-between; padding: 3px 0; font-size: 13px; color: #606266; }
.result-row b { font-size: 15px; color: #303133; }
.rate-progress { margin-top: 6px; }
.panel-foot { margin-top: 4px; font-size: 12px; color: #8a94a6; line-height: 1.6; }
.reason-list { margin-top: 4px; }
.reason-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 4px 0; border-top: 1px dashed #f0f2f5; font-size: 12px; color: #606266; }
.reason-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.reason-count { flex: none; color: #8a94a6; }
.section-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin: 16px 0 8px; }
.section-head-left { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.section-title { font-size: 14px; font-weight: 700; color: #303133; }
.section-sub { font-size: 12px; color: #8a94a6; }
.success-head { margin-top: 16px; }
@media (max-width: 1000px) {
  .upload-layout { grid-template-columns: minmax(0, 1fr); }
  .receipt-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 640px) {
  .form-grid { grid-template-columns: minmax(0, 1fr); }
}
</style>
