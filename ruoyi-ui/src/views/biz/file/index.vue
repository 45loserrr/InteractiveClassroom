<template>
  <div class="app-container biz-page">
    <!-- 标题 + 课堂范围 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">课件与附件</span>
            <span class="hero-sub">课件文件 · 可见范围与课堂归属 · 题目引用 · 移交清单</span>
          </div>
          <div class="hero-actions">
            <span class="classroom-label">课堂范围</span>
            <el-select
              v-model="filter.classroomId"
              placeholder="全部课堂"
              filterable
              :loading="classLoading"
              style="width: 260px"
              @change="onClassroomChange"
            >
              <el-option label="全部课堂" value="" />
              <el-option
                v-for="c in classrooms"
                :key="c.id"
                :label="c.name + '（' + c.code + '）'"
                :value="c.id"
              />
            </el-select>
            <el-button icon="Refresh" :loading="loading" @click="loadList">刷新</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading" class="stat-grid">
        <div class="stat-card tone-blue">
          <div class="stat-label">文件数</div>
          <div class="stat-value">{{ summary.count }}</div>
          <div class="stat-hint">当前课堂范围与筛选条件下的文件总数</div>
        </div>
        <div class="stat-card tone-green">
          <div class="stat-label">存储占用</div>
          <div class="stat-value">{{ sizeLabel(summary.bytes) }}</div>
          <div class="stat-hint">共 {{ summary.bytes || 0 }} 字节，仅统计当前筛选结果</div>
        </div>
        <div class="stat-card tone-orange">
          <div class="stat-label">下载次数</div>
          <div class="stat-value">{{ summary.downloads }}</div>
          <div class="stat-hint">所筛选文件的累计下载次数</div>
        </div>
        <div class="stat-card tone-cyan">
          <div class="stat-label">按类型占用</div>
          <div v-if="typeStats.length" class="type-chips">
            <span v-for="t in typeStats" :key="t.type" class="type-chip">
              <b>{{ (t.type || '未标注').toUpperCase() }}</b>
              <em>{{ sizeLabel(t.bytes) }}</em>
            </span>
          </div>
          <div v-else class="stat-hint empty-type">暂无文件类型数据</div>
        </div>
      </div>
      <div class="tip-line">
        单个文件最多 {{ sizeLabel(uploadLimit) }}；支持 PDF、Office（doc / docx / xls / xlsx / ppt / pptx）、JPG / PNG、UTF-8 TXT 和 CSV，后端会校验扩展名与文件内容。教师只能看到自己上传的文件；「课堂成员」可见的文件，学生端才可查看与下载。
      </div>
    </el-card>

    <!-- 查询 + 工具栏 + 文件列表 -->
    <el-card shadow="never" class="mt12">
      <el-form :inline="true" :model="filter" class="query-form" @submit.prevent="search">
        <el-form-item label="文件名">
          <el-input v-model="filter.name" placeholder="文件名关键词" clearable style="width: 160px" @keyup.enter.stop.prevent="search" />
        </el-form-item>
        <el-form-item label="类型">
          <el-input v-model="filter.type" placeholder="如 pdf / txt" clearable style="width: 110px" @keyup.enter.stop.prevent="search" />
        </el-form-item>
        <el-form-item label="上传人">
          <el-input v-model="filter.uploader" placeholder="上传人姓名" clearable style="width: 110px" @keyup.enter.stop.prevent="search" />
        </el-form-item>
        <el-form-item label="SHA-256">
          <el-input v-model="filter.sha256" placeholder="文件哈希前缀" clearable style="width: 160px" @keyup.enter.stop.prevent="search" />
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="filter.sortBy" style="width: 120px">
            <el-option label="最近上传" value="time" />
            <el-option label="文件大小" value="size" />
            <el-option label="下载次数" value="downloads" />
            <el-option label="文件名" value="name" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="search">查询</el-button>
          <el-button icon="RefreshLeft" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <div class="toolbar-actions">
          <el-button type="primary" icon="Upload" @click="openUpload">上传文件</el-button>
          <el-button icon="Download" :loading="exporting" @click="exportFiles">导出清单</el-button>
          <el-button icon="Printer" :loading="exporting" @click="printFiles">打印移交清单</el-button>
        </div>
        <span class="count-text">
          共 <b>{{ total }}</b> 个文件<template v-if="filterActive">（按当前条件筛选）</template>
        </span>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column label="文件名" min-width="190" show-overflow-tooltip>
          <template #default="{ row }">
            <el-link type="primary" :underline="false" class="file-link" @click="openDetail(row)">{{ row.name }}</el-link>
          </template>
        </el-table-column>
        <el-table-column label="课堂" min-width="100" show-overflow-tooltip>
          <template #default="{ row }">{{ row.classroomName || '未关联课堂' }}</template>
        </el-table-column>
        <el-table-column label="类型" width="95" show-overflow-tooltip>
          <template #default="{ row }">
            <el-tag size="small" type="info" effect="plain">{{ row.type || '未标注' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="大小" width="84" align="right">
          <template #default="{ row }"><span :title="(row.size || 0) + ' 字节'">{{ sizeLabel(row.size) }}</span></template>
        </el-table-column>
        <el-table-column label="上传人" width="88" show-overflow-tooltip>
          <template #default="{ row }">{{ row.uploader || '—' }}</template>
        </el-table-column>
        <el-table-column label="可见范围" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.visibility === 'classroom' ? 'success' : 'info'" effect="plain">
              {{ row.visibility === 'classroom' ? '课堂成员' : '仅自己' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="下载" width="64" align="center">
          <template #default="{ row }">{{ row.downloads == null ? 0 : row.downloads }}</template>
        </el-table-column>
        <el-table-column label="题目引用" width="88" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.referenceCount > 0" size="small" type="success" effect="plain">引用 {{ row.referenceCount }}</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="上传时间" width="158">
          <template #default="{ row }">{{ row.createTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="214" fixed="right" align="center">
          <template #default="{ row }">
            <el-button link type="primary" :loading="downloadingId === row.id" @click="downloadFile(row)">下载</el-button>
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openEdit(row)">设置</el-button>
            <el-button link type="danger" @click="removeFile(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无符合条件的文件，点击「上传文件」添加课件或附件" :image-size="64" />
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

    <!-- 上传 / 设置 -->
    <el-dialog
      v-model="editOpen"
      :title="editMode === 'edit' ? '修改文件设置' : '上传文件'"
      width="620px"
      append-to-body
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-form label-width="92px">
        <el-form-item v-if="editMode === 'upload'" label="选择文件" required>
          <div class="pick-row">
            <el-button icon="FolderOpened" @click="pickUploadFile">选择文件</el-button>
            <span v-if="selectedFile" class="file-picked">{{ selectedFile.name }}（{{ sizeLabel(selectedFile.size) }}）</span>
            <span v-else class="muted">尚未选择文件</span>
            <input ref="fileInputRef" type="file" class="hidden-file" :accept="ACCEPT" @change="onFilePicked" />
          </div>
          <div class="field-tip">
            单个文件最多 {{ sizeLabel(uploadLimit) }}。支持 PDF、Office（doc / docx / xls / xlsx / ppt / pptx）、JPG / PNG、UTF-8 TXT 和 CSV；空文件、扩展名不符或内容与扩展名不匹配会被后端拒绝。
          </div>
        </el-form-item>
        <el-form-item v-else label="文件">
          <span class="file-picked">{{ editingName }}</span>
        </el-form-item>
        <el-form-item label="所属课堂">
          <el-select v-model="editForm.classroomId" placeholder="不关联课堂" style="width: 100%">
            <el-option label="不关联课堂" value="" />
            <el-option v-for="c in classrooms" :key="c.id" :label="c.name + '（' + c.code + '）'" :value="c.id" />
          </el-select>
          <div class="field-tip">未关联课堂的文件不能共享给课堂成员，也不能引用题目；已有题目引用的文件需先解绑才能修改归属。</div>
        </el-form-item>
        <el-form-item label="可见范围">
          <el-radio-group v-model="editForm.visibility">
            <el-radio value="private">仅自己</el-radio>
            <el-radio value="classroom">课堂成员</el-radio>
          </el-radio-group>
          <div class="field-tip">选择「课堂成员」前必须先选择所属课堂；共享后该课堂的学生端才能查看和下载。</div>
        </el-form-item>
      </el-form>
      <el-alert v-if="editError" type="error" :closable="false" show-icon :title="editError" class="mt8" />
      <template #footer>
        <el-button @click="editOpen = false">取消</el-button>
        <el-button type="primary" icon="Upload" :loading="savingFile" @click="saveFile">
          {{ editMode === 'edit' ? '保存设置' : '上传文件' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 文件详情 + 题目引用 -->
    <el-dialog v-model="detailOpen" title="文件详情" width="760px" append-to-body>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail.file">
          <div class="detail-head">
            <div class="type-badge">{{ typeShort(detail.file.type) }}</div>
            <div class="detail-head-main">
              <div class="detail-file-name">{{ detail.file.name }}</div>
              <div class="muted">
                上传人 {{ detail.file.uploader || '—' }} · {{ detail.file.createTime || '—' }} · 已下载 {{ detail.file.downloads || 0 }} 次
              </div>
            </div>
            <el-tag :type="detail.file.visibility === 'classroom' ? 'success' : 'info'" effect="plain">
              {{ detail.file.visibility === 'classroom' ? '课堂成员可见' : '仅自己可见' }}
            </el-tag>
          </div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="所属课堂">{{ detail.file.classroomName || '未关联课堂' }}</el-descriptions-item>
            <el-descriptions-item label="文件类型">{{ detail.file.type || '未标注' }}</el-descriptions-item>
            <el-descriptions-item label="文件大小">{{ sizeLabel(detail.file.size) }}（{{ detail.file.size || 0 }} 字节）</el-descriptions-item>
            <el-descriptions-item label="下载次数">{{ detail.file.downloads || 0 }}</el-descriptions-item>
            <el-descriptions-item label="上传时间">{{ detail.file.createTime || '—' }}</el-descriptions-item>
            <el-descriptions-item label="题目引用">{{ detail.file.referenceCount || 0 }} 个</el-descriptions-item>
            <el-descriptions-item label="SHA-256" :span="2">
              <span class="hash-text">{{ detail.file.sha256 || '—' }}</span>
            </el-descriptions-item>
          </el-descriptions>

          <div class="section-head">
            <span class="section-title">题目引用</span>
            <span class="muted">被引用的课件会出现在对应题目的学生端答题页，可查看或下载</span>
          </div>
          <div v-if="(detail.references || []).length" class="ref-list">
            <div v-for="ref in detail.references" :key="ref.id" class="ref-item">
              <div class="ref-main">
                <el-tag size="small" type="success" effect="plain">引用中</el-tag>
                <span class="ref-title">{{ ref.title || '已删除的题目' }}</span>
                <span class="muted ref-time">关联于 {{ ref.createTime || '—' }}</span>
              </div>
              <el-button link type="danger" @click="removeReference(ref)">解绑</el-button>
            </div>
          </div>
          <div v-else class="ref-empty">暂无题目引用</div>

          <div v-if="detail.file.classroomId != null" class="ref-add">
            <template v-if="exerciseLoading">
              <span class="muted">正在读取本课堂题目…</span>
            </template>
            <template v-else-if="availableExercises.length">
              <el-select v-model="linkExerciseId" placeholder="选择本课堂题目" filterable style="flex: 1; min-width: 260px">
                <el-option v-for="ex in availableExercises" :key="ex.id" :label="ex.title" :value="ex.id" />
              </el-select>
              <el-button type="primary" plain icon="Plus" :loading="linking" :disabled="linkExerciseId === ''" @click="addReference">
                添加引用
              </el-button>
            </template>
            <span v-else class="muted">
              {{ exercises.length ? '本课堂的题目均已引用该文件' : '本课堂暂无题目，请先到「题库管理」发布题目' }}
            </span>
          </div>
          <div v-else class="ref-empty">文件未归属课堂，关联题目前请先「设置」所属课堂。</div>
          <el-alert v-if="detailError" type="error" :closable="false" show-icon :title="detailError" class="mt8" />
        </template>
        <el-empty v-else-if="!detailLoading" :description="detailError || '未获取到文件详情'" :image-size="64" />
      </div>
      <template #footer>
        <el-button @click="detailOpen = false">关闭</el-button>
        <el-button
          v-if="detail.file"
          type="primary"
          icon="Download"
          :loading="downloadingId === detailFileId"
          @click="downloadFile(detail.file)"
        >
          下载文件
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizDel,
  bizDownload,
  bizGet,
  bizPost,
  bizPut,
  bizUpload,
  esc,
  getClassroomId,
  printHeader,
  printHtml
} from '@/utils/biz'

/* ------------------------------ 常量与基础状态 ------------------------------ */
const ACCEPT = '.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.jpg,.jpeg,.png,.txt,.csv'
const ALLOWED_EXT = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'jpg', 'jpeg', 'png', 'txt', 'csv']

const classrooms = ref([])
const classroomsLoaded = ref(false)
const classLoading = ref(false)
const filter = reactive({ classroomId: '', type: '', uploader: '', name: '', sha256: '', sortBy: 'time' })
const filterActive = computed(() => !!(filter.classroomId !== '' || filter.type || filter.uploader || filter.name || filter.sha256))

const emptySummary = () => ({ count: 0, bytes: 0, downloads: 0, bytesByType: {}, maxBytes: 10485760 })
const summary = ref(emptySummary())
const uploadLimit = computed(() => Number(summary.value.maxBytes) || 10 * 1024 * 1024)
const typeStats = computed(() =>
  Object.entries(summary.value.bytesByType || {}).map(([type, bytes]) => ({ type, bytes: Number(bytes) || 0 }))
)

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(8)
const loading = ref(false)
let requestSeq = 0

/** 上传弹窗默认归属：优先当前筛选的课堂，其次当前课堂（localStorage），再退到第一个课堂 */
const defaultClassroomId = computed(() => {
  if (filter.classroomId !== '') return filter.classroomId
  if (!classrooms.value.length) return ''
  const stored = getClassroomId()
  return classrooms.value.some((c) => c.id === stored) ? stored : classrooms.value[0].id
})

/* ------------------------------ 列表 / 统计 ------------------------------ */
function filterParams() {
  return {
    classroomId: filter.classroomId === '' ? undefined : filter.classroomId,
    type: (filter.type || '').trim(),
    uploader: (filter.uploader || '').trim(),
    name: (filter.name || '').trim(),
    sha256: (filter.sha256 || '').trim(),
    sortBy: filter.sortBy
  }
}

async function loadList() {
  const seq = ++requestSeq
  loading.value = true
  try {
    const params = { ...filterParams(), page: page.value, pageSize: pageSize.value }
    const [listRes, sumRes] = await Promise.all([
      bizGet('file/list', params),
      bizGet('file/summary', filterParams())
    ])
    if (seq !== requestSeq) return
    if (listRes && listRes.code === 200 && listRes.data) {
      rows.value = listRes.data.rows || []
      total.value = Number(listRes.data.total) || 0
      const target = Math.max(1, Math.ceil(total.value / pageSize.value))
      if (!rows.value.length && page.value > target) {
        page.value = target
        loading.value = false
        return loadList()
      }
    }
    if (sumRes && sumRes.code === 200 && sumRes.data) {
      summary.value = { ...emptySummary(), ...sumRes.data, bytesByType: sumRes.data.bytesByType || {} }
    }
  } catch (e) {
    // 请求拦截器已统一提示错误，这里只避免未处理的 Promise 拒绝
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

async function fetchAllRows(params) {
  const all = []
  for (let p = 1; p <= 100; p++) {
    const res = await bizGet('file/list', { ...params, page: p, pageSize: 100 })
    if (!res || res.code !== 200 || !res.data) break
    const chunk = res.data.rows || []
    all.push(...chunk)
    if (!chunk.length || all.length >= (Number(res.data.total) || 0)) break
  }
  return all
}

function search() {
  page.value = 1
  loadList()
}

function resetQuery() {
  filter.classroomId = ''
  filter.type = ''
  filter.uploader = ''
  filter.name = ''
  filter.sha256 = ''
  filter.sortBy = 'time'
  page.value = 1
  loadList()
}

function onPageChange(p, s) {
  page.value = p
  pageSize.value = s
  loadList()
}

function onClassroomChange() {
  page.value = 1
  loadList()
}

/* ------------------------------ 上传 / 设置 ------------------------------ */
const editOpen = ref(false)
const editMode = ref('upload')
const editFileId = ref(null)
const editingName = ref('')
const editError = ref('')
const savingFile = ref(false)
const selectedFile = ref(null)
const fileInputRef = ref()
const editForm = reactive({ classroomId: '', visibility: 'private' })

function pickUploadFile() {
  if (fileInputRef.value) fileInputRef.value.click()
}

function clearPickedFile() {
  selectedFile.value = null
  if (fileInputRef.value) fileInputRef.value.value = ''
}

function onFilePicked(e) {
  const file = (e.target.files && e.target.files[0]) || null
  selectedFile.value = file
  editError.value = ''
}

function openUpload() {
  editMode.value = 'upload'
  editFileId.value = null
  editingName.value = ''
  editError.value = ''
  selectedFile.value = null
  editForm.visibility = 'private'
  editForm.classroomId = defaultClassroomId.value
  editOpen.value = true
  nextTick(clearPickedFile)
}

function openEdit(row) {
  editMode.value = 'edit'
  editFileId.value = row.id
  editingName.value = row.name || ''
  editError.value = ''
  selectedFile.value = null
  editForm.visibility = row.visibility === 'classroom' ? 'classroom' : 'private'
  editForm.classroomId = row.classroomId == null ? '' : row.classroomId
  editOpen.value = true
}

async function saveFile() {
  editError.value = ''
  if (editMode.value === 'upload') {
    const file = selectedFile.value
    if (!file) { editError.value = '请选择要上传的文件'; return }
    const ext = file.name.includes('.') ? file.name.split('.').pop().toLowerCase() : ''
    if (!ext || !ALLOWED_EXT.includes(ext)) {
      editError.value = '仅支持 PDF、Office 文档（doc/docx/xls/xlsx/ppt/pptx）、JPG、PNG、UTF-8 TXT 和 CSV'
      return
    }
    if (!file.size) { editError.value = '不能上传空文件，请重新选择'; return }
    if (file.size > uploadLimit.value) {
      editError.value = '文件超过 ' + sizeLabel(uploadLimit.value) + '，请压缩后重试'
      return
    }
  }
  if (editForm.visibility === 'classroom' && editForm.classroomId === '') {
    editError.value = '向课堂共享前请先选择所属课堂'
    return
  }
  savingFile.value = true
  try {
    const editing = editMode.value === 'edit'
    let res
    if (editing) {
      res = await bizPut('file/' + editFileId.value, {
        classroomId: editForm.classroomId === '' ? null : editForm.classroomId,
        visibility: editForm.visibility
      })
    } else {
      const fd = new FormData()
      if (editForm.classroomId !== '') fd.append('classroomId', editForm.classroomId)
      fd.append('visibility', editForm.visibility)
      fd.append('file', selectedFile.value)
      res = await bizUpload('file/upload', fd)
    }
    if (res && res.code === 200) {
      ElMessage.success(res.msg || (editing ? '文件设置已保存' : '上传成功'))
      editOpen.value = false
      selectedFile.value = null
      if (!editing) page.value = 1
      await loadList()
    }
  } catch (e) {
    // 业务错误（大小/类型/归属/引用限制）由请求拦截器提示，弹窗保持打开以便修改
  } finally {
    savingFile.value = false
  }
}

/* ------------------------------ 下载 / 删除 ------------------------------ */
const downloadingId = ref(null)

async function downloadFile(row) {
  if (!row || row.id == null) return
  if (downloadingId.value != null) return
  downloadingId.value = row.id
  try {
    // bizDownload 走统一的 request 实例，会自动带 Authorization: Bearer <token>，responseType=blob
    await bizDownload('file/' + row.id + '/download', undefined, row.name || 'download')
    ElMessage.success('已开始下载：' + (row.name || ''))
    await loadList()
  } catch (e) {
    // 拦截器已提示
  } finally {
    downloadingId.value = null
  }
}

async function removeFile(row) {
  try {
    await ElMessageBox.confirm(
      '有引用时只解绑，清除引用后再次删除才会移除文件。确认删除「' + (row.name || '') + '」？',
      '删除确认',
      { type: 'warning', confirmButtonText: '确认继续', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('file/' + row.id)
    if (res && res.code === 200) {
      const removed = res.data || {}
      if (removed.deleted === false) ElMessage.warning(res.msg || '已解除引用，文件已保留')
      else ElMessage.success(res.msg || '文件已删除')
      await loadList()
    }
  } catch (e) {
    // 拦截器已提示
  }
}

/* ------------------------------ 详情与题目引用 ------------------------------ */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detailFileId = ref(null)
const detail = ref({ file: null, references: [] })
const exercises = ref([])
const exerciseLoading = ref(false)
const linkExerciseId = ref('')
const linking = ref(false)
const detailError = ref('')
let detailSeq = 0

const availableExercises = computed(() => {
  const used = new Set((detail.value.references || []).map((r) => r.exerciseId))
  return exercises.value.filter((ex) => !used.has(ex.id))
})

function openDetail(row) {
  detailFileId.value = row.id
  detail.value = { file: row, references: [] }
  exercises.value = []
  linkExerciseId.value = ''
  detailError.value = ''
  detailOpen.value = true
  loadDetail()
}

async function loadDetail() {
  const id = detailFileId.value
  if (!id) return
  const seq = ++detailSeq
  detailLoading.value = true
  detailError.value = ''
  try {
    const res = await bizGet('file/' + id)
    if (seq !== detailSeq) return
    if (res && res.code === 200 && res.data) {
      detail.value = { file: res.data.file || null, references: res.data.references || [] }
      if (linkExerciseId.value !== '' && !availableExercises.value.some((ex) => ex.id === linkExerciseId.value)) {
        linkExerciseId.value = ''
      }
      exercises.value = []
      const file = detail.value.file
      if (file && file.classroomId != null) {
        exerciseLoading.value = true
        try {
          const ex = await bizGet('exercise/list', { classroomId: file.classroomId })
          if (seq === detailSeq && ex && ex.code === 200 && Array.isArray(ex.data)) exercises.value = ex.data
        } catch (e) {
          exercises.value = []
        } finally {
          if (seq === detailSeq) exerciseLoading.value = false
        }
      }
    } else {
      detailError.value = '未获取到文件详情'
    }
  } catch (e) {
    if (seq === detailSeq) detailError.value = '文件详情加载失败，请稍后重试'
  } finally {
    if (seq === detailSeq) detailLoading.value = false
  }
}

async function addReference() {
  if (linkExerciseId.value === '' || linkExerciseId.value == null) {
    ElMessage.warning('请选择要关联的题目')
    return
  }
  linking.value = true
  try {
    const res = await bizPost('file/' + detailFileId.value + '/references', { exerciseId: linkExerciseId.value })
    if (res && res.code === 200) {
      ElMessage.success(res.msg || '已关联题目')
      linkExerciseId.value = ''
      await loadDetail()
      await loadList()
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    linking.value = false
  }
}

async function removeReference(ref) {
  try {
    await ElMessageBox.confirm(
      '解除题目「' + (ref.title || '已删除的题目') + '」对该文件的引用？',
      '解绑确认',
      { type: 'warning', confirmButtonText: '解除引用', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('file/' + detailFileId.value + '/references/' + ref.id)
    if (res && res.code === 200) {
      ElMessage.success(res.msg || '已解除引用')
      await loadDetail()
      await loadList()
    }
  } catch (e) {
    // 拦截器已提示
  }
}

/* ------------------------------ 导出 / 打印 ------------------------------ */
const exporting = ref(false)
const exportHeadings = ['文件名', '课堂', '类型', '大小', '上传人', '可见范围', '下载次数', '上传时间', 'SHA-256']
const printHeadings = exportHeadings.slice(0, 8)

function rowCells(row) {
  return [
    row.name || '',
    row.classroomName || '—',
    row.type || '',
    sizeLabel(row.size),
    row.uploader || '',
    row.visibility === 'classroom' ? '课堂成员' : '仅自己',
    row.downloads == null ? 0 : row.downloads,
    row.createTime || '',
    row.sha256 || ''
  ]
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

function sizeLabel(bytes) {
  const n = Number(bytes) || 0
  if (n < 1024) return n + ' B'
  if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB'
  return (n / (1024 * 1024)).toFixed(1) + ' MB'
}

function typeShort(type) {
  const t = String(type || '').toLowerCase()
  if (t === 'text/plain') return 'TXT'
  if (t === 'text/csv') return 'CSV'
  if (t === 'application/pdf') return 'PDF'
  const ext = t.split('/').pop() || 'FILE'
  return ext.replace(/[^a-z0-9]/g, '').slice(0, 4).toUpperCase() || 'FILE'
}

function scopeLabel() {
  if (filter.classroomId === '') return '全部课堂'
  const hit = classrooms.value.find((c) => c.id === filter.classroomId)
  return hit ? hit.name : '当前课堂'
}

async function exportFiles() {
  exporting.value = true
  try {
    const all = await fetchAllRows(filterParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可导出的文件'); return }
    downloadCsv('文件清单.csv', exportHeadings, all.map(rowCells))
    ElMessage.success('已导出 ' + all.length + ' 个文件')
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

async function printFiles() {
  exporting.value = true
  try {
    const all = await fetchAllRows(filterParams())
    if (!all.length) { ElMessage.warning('当前筛选条件下没有可打印的文件'); return }
    const bytes = all.reduce((sum, r) => sum + (Number(r.size) || 0), 0)
    const downloads = all.reduce((sum, r) => sum + (Number(r.downloads) || 0), 0)
    const meta = scopeLabel() + ' · 共 ' + all.length + ' 个文件 · 存储占用 ' + sizeLabel(bytes) + ' · 下载合计 ' + downloads + ' 次'
    const html = printHeader('文件移交清单', meta) +
      '<table><thead><tr>' + printHeadings.map((h) => '<th>' + esc(h) + '</th>').join('') + '</tr></thead><tbody>' +
      all.map((row) => '<tr>' + rowCells(row).slice(0, 8).map((v) => '<td>' + esc(v) + '</td>').join('') + '</tr>').join('') +
      '</tbody></table>' +
      '<div class="meta">移交说明：以上文件均为当前教师上传，可见范围以清单为准；「课堂成员」可见的文件已共享给对应课堂的学生端。</div>'
    printHtml('文件移交清单', html)
  } catch (e) {
    // 拦截器已提示
  } finally {
    exporting.value = false
  }
}

/* ------------------------------ 初始化 ------------------------------ */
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
  await loadList()
}

onMounted(init)
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.classroom-label { color: #606266; font-size: 13px; }
.mt8 { margin-top: 8px; }
.mt12 { margin-top: 12px; }
.muted { color: #909399; font-size: 12px; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 10px; line-height: 1.6; }

/* 统计卡 */
.stat-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)) minmax(0, 1.5fr); gap: 12px; }
.stat-card { position: relative; border: 1px solid #e8edf5; border-radius: 10px; padding: 14px 16px 12px; background: #f8fafd; overflow: hidden; }
.stat-card::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 3px; background: #1677ff; }
.stat-card.tone-blue::before { background: #1677ff; }
.stat-card.tone-green::before { background: #22a35a; }
.stat-card.tone-orange::before { background: #f59e0b; }
.stat-card.tone-cyan::before { background: #0ea5b7; }
.stat-label { font-size: 13px; color: #6b778c; }
.stat-value { margin-top: 6px; font-size: 26px; font-weight: 700; color: #1f2d3d; line-height: 1.2; }
.stat-hint { font-size: 12px; color: #98a2b3; line-height: 1.5; margin-top: 6px; }
.type-chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.type-chip { display: inline-flex; align-items: center; gap: 5px; padding: 3px 8px; border-radius: 6px; background: #e6f7fa; color: #0b6b78; font-size: 12px; line-height: 1.5; }
.type-chip b { font-weight: 600; }
.type-chip em { font-style: normal; color: #4d8a94; }
.empty-type { margin-top: 12px; }

/* 查询与工具栏 */
.query-form { margin-bottom: 2px; }
.query-form :deep(.el-form-item) { margin-right: 12px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin: 4px 0 10px; }
.toolbar-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.count-text { font-size: 13px; color: #606266; white-space: nowrap; }
.count-text b { color: #1677ff; }
.file-link { max-width: 100%; font-weight: 600; }
.file-link :deep(.el-link__inner) { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 100%; display: inline-block; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

/* 上传 / 设置弹窗 */
.pick-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.hidden-file { display: none; }
.file-picked { color: #303133; font-size: 13px; word-break: break-all; }
.field-tip { width: 100%; margin-top: 4px; font-size: 12px; line-height: 1.55; color: #909399; }

/* 详情弹窗 */
.detail-body { min-height: 160px; }
.detail-head { display: flex; align-items: center; gap: 12px; margin-bottom: 14px; }
.type-badge { width: 46px; height: 46px; border-radius: 10px; background: #e8f1ff; color: #1677ff; font-size: 12px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex: none; letter-spacing: 0.5px; }
.detail-head-main { min-width: 0; flex: 1; }
.detail-file-name { font-size: 16px; font-weight: 600; color: #1f2d3d; margin-bottom: 4px; word-break: break-all; }
.hash-text { font-family: Consolas, 'Courier New', monospace; font-size: 12px; word-break: break-all; color: #606266; }
.section-head { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; margin: 16px 0 8px; }
.section-title { font-size: 14px; font-weight: 600; color: #303133; }
.ref-list { display: flex; flex-direction: column; gap: 6px; }
.ref-item { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 8px 10px; border: 1px solid #e8edf5; border-radius: 8px; background: #f8fafd; }
.ref-main { display: flex; align-items: center; gap: 8px; min-width: 0; flex-wrap: wrap; }
.ref-title { font-size: 13px; color: #303133; font-weight: 600; }
.ref-time { white-space: nowrap; }
.ref-empty { padding: 12px; text-align: center; color: #909399; font-size: 13px; background: #f8fafd; border: 1px dashed #d9e2ef; border-radius: 8px; }
.ref-add { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 10px; padding: 10px 12px; border: 1px dashed #c9d5e8; border-radius: 8px; background: #fbfcfe; }

@media (max-width: 1200px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
