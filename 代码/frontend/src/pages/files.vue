<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { del, download, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'
import { escapeHtml } from '@/utils/format'
import { allRows, csv, htmlTable, transfer, url } from '@/utils/m1'
import '@/assets/m1.css'

const user = getLoginUser()
const isTeacher = user.role === 'teacher'
const captions = ['文件名', '课堂', '类型', '大小', '上传人', '可见范围', '下载次数', '上传时间', 'SHA-256']

const filters = reactive({ classroomId: '', name: '', type: '', uploader: '', sha256: '', sortBy: 'time' })
const classrooms = ref([])
const summary = ref(null)
const uploadLimit = ref(1024 * 1024)
const limitText = ref('')
const pageFiles = ref([])
const pager = ref(null)
const loaded = ref(false)
const notice = ref('')
const noticeError = ref(false)
const currentPage = ref(1)
const busyKeys = reactive(new Set())
const printHtml = ref('')
const rowActions = computed(() => (isTeacher ? ['下载', '详情', '设置', '删除'] : ['下载', '详情']))

const editorRef = ref(null)
const fileFormRef = ref(null)
const fileInputRef = ref(null)
const editingFileId = ref(null)
const fileClassroomId = ref('')
const fileVisibility = ref('private')
const editorNotice = ref('')
const editorNoticeError = ref(false)
const editorTitle = computed(() => (editingFileId.value != null ? '修改文件设置' : '上传文件'))

const detailRef = ref(null)
const detailFields = ref([])
const detailReferences = ref([])
const referencesVisible = ref(false)
const referenceFormVisible = ref(false)
const exerciseOptions = ref([])
const fileExerciseId = ref('')

let requestVersion = 0
let detailVersion = 0
let openFileId = null

function setNotice(text, error = false) {
  notice.value = text || ''
  noticeError.value = error
}

function setEditorNotice(text, error = false) {
  editorNotice.value = text || ''
  editorNoticeError.value = error
}

async function runBusy(key, action) {
  if (busyKeys.has(key)) return
  busyKeys.add(key)
  try {
    await action()
  } finally {
    busyKeys.delete(key)
  }
}

function sizeLabel(bytes) {
  if (bytes < 1024) return bytes + ' B'
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
  return (bytes / (1024 * 1024)).toFixed(1) + ' MB'
}

function fileUrl(id) {
  return '/api/file/' + id
}

function fileCells(row) {
  return [row.name, row.classroomName || '—', row.type, sizeLabel(row.size), row.uploader,
    row.visibility === 'classroom' ? '课堂成员' : '仅自己', row.downloads, row.createTime, row.sha256]
}

const metrics = computed(() => {
  const data = summary.value
  if (!data) return []
  const list = [
    { label: '文件数', value: data.count },
    { label: '存储占用', value: sizeLabel(data.bytes) },
    { label: '下载次数', value: data.downloads }
  ]
  for (const [type, bytes] of Object.entries(data.bytesByType)) {
    list.push({
      label: type.toUpperCase() + ' 占用',
      value: sizeLabel(bytes),
      progress: {
        ariaLabel: '存储占比',
        title: sizeLabel(bytes) + ' / ' + sizeLabel(data.bytes),
        value: bytes,
        max: Math.max(1, data.bytes)
      }
    })
  }
  return list
})

const pageInfo = computed(() => {
  const data = pager.value
  if (!data) return ''
  const lastPage = Math.max(1, Math.ceil(data.total / data.pageSize))
  return '第 ' + data.page + ' / ' + lastPage + ' 页，共 ' + data.total + ' 条'
})

const previousDisabled = computed(() => !pager.value || pager.value.page <= 1)

const nextDisabled = computed(() => {
  const data = pager.value
  if (!data) return true
  const lastPage = Math.max(1, Math.ceil(data.total / data.pageSize))
  return data.page >= lastPage
})

function applySummary(data) {
  summary.value = data
  uploadLimit.value = data.maxBytes
  limitText.value = '单个文件最多 ' + sizeLabel(uploadLimit.value) + '。支持 PDF、Office、JPG、PNG、UTF-8 TXT 和 CSV。'
}

async function loadClassrooms() {
  let result
  try {
    result = await get(url('/api/classroom/list', { teacherId: user.userId }))
  } catch (error) {
    return
  }
  classrooms.value = Array.isArray(result.data) ? result.data : []
}

async function reload(page = 1) {
  const version = ++requestVersion
  const parameters = { ...filters }
  const [result, summaryResult] = await Promise.allSettled([
    get(url('/api/file/list', { ...parameters, page })),
    get(url('/api/file/summary', parameters))
  ])
  if (version !== requestVersion) return
  if (summaryResult.status === 'fulfilled') applySummary(summaryResult.value.data)
  if (result.status !== 'fulfilled') return
  currentPage.value = result.value.data.page
  pageFiles.value = result.value.data.rows
  pager.value = result.value.data
  loaded.value = true
}

function handleSearch() {
  reload()
}

function previousPage() {
  reload(currentPage.value - 1)
}

function nextPage() {
  reload(currentPage.value + 1)
}

function openEditor(row) {
  editingFileId.value = row?.id ?? null
  fileClassroomId.value = String(row?.classroomId ?? (row ? '' : filters.classroomId))
  fileVisibility.value = row?.visibility || 'private'
  setEditorNotice('')
  if (fileInputRef.value) fileInputRef.value.value = ''
  editorRef.value?.showModal()
}

function closeEditor() {
  editorRef.value?.close()
}

async function saveFile() {
  const scope = Number(fileClassroomId.value) || null
  const visibility = fileVisibility.value
  if (!scope && visibility === 'classroom') {
    setEditorNotice('请选择共享课堂', true)
    return
  }
  const chosen = fileInputRef.value && fileInputRef.value.files ? fileInputRef.value.files[0] : null
  if (editingFileId.value == null && chosen && chosen.size > uploadLimit.value) {
    setEditorNotice('文件超过 ' + sizeLabel(uploadLimit.value), true)
    return
  }
  await runBusy('save-file', async () => {
    const editingId = editingFileId.value
    let result
    try {
      result = editingId != null
        ? await put(fileUrl(editingId), { classroomId: scope, visibility })
        : await transfer('/api/file/upload', 'POST', new FormData(fileFormRef.value))
    } catch (error) {
      setEditorNotice(error.message || '保存失败', true)
      return
    }
    if (result.code !== 200) {
      setEditorNotice(result.msg, true)
      return
    }
    editorRef.value?.close()
    setNotice(result.msg)
    await reload()
  })
}

async function openDetails(id) {
  const version = ++detailVersion
  let result
  try {
    result = await get(fileUrl(id))
  } catch (error) {
    return
  }
  if (version !== detailVersion) return
  const { file, references } = result.data
  openFileId = file.id
  detailFields.value = captions.map((label, index) => [label, fileCells(file)[index]])
  referencesVisible.value = isTeacher
  referenceFormVisible.value = false
  if (isTeacher) {
    detailReferences.value = references
    if (file.classroomId && file.classroomName) {
      let questions = null
      try {
        questions = await get(url('/api/exercise/list', { classroomId: file.classroomId }))
      } catch (error) {
        questions = null
      }
      if (version !== detailVersion) return
      if (questions && questions.data && questions.data.length) {
        const existing = new Set(references.map(reference => reference.exerciseId))
        const available = questions.data.filter(question => !existing.has(question.id))
        exerciseOptions.value = available
        fileExerciseId.value = available.length ? String(available[0].id) : ''
        referenceFormVisible.value = available.length > 0
      }
    }
  }
  if (detailRef.value && !detailRef.value.open) detailRef.value.showModal()
}

async function addReference() {
  const id = openFileId
  await runBusy('add-reference', async () => {
    let result
    try {
      result = await post(fileUrl(id) + '/references', { exerciseId: Number(fileExerciseId.value) })
    } catch (error) {
      return
    }
    if (result.code === 200) await openDetails(id)
  })
}

async function unbindReference(reference) {
  if (!confirm('解除该题目的文件引用？')) return
  const id = openFileId
  await runBusy('reference-' + reference.id, async () => {
    let result
    try {
      result = await del(fileUrl(id) + '/references/' + reference.id)
    } catch (error) {
      return
    }
    if (result.code === 200) await openDetails(id)
  })
}

async function handleRowAction(action, row) {
  if (action === '设置') {
    openEditor(row)
    return
  }
  await runBusy('file-' + row.id + '-' + action, async () => {
    if (action === '详情') {
      await openDetails(row.id)
      return
    }
    if (action === '下载') {
      try {
        await download(fileUrl(row.id) + '/download', row.name)
      } catch (error) {
        setNotice(error.message || '下载失败', true)
        return
      }
      await reload(currentPage.value)
      return
    }
    if (!confirm('有引用时只解绑，清除引用后再次删除才会移除文件。确认继续？')) return
    let result
    try {
      result = await del(fileUrl(row.id))
    } catch (error) {
      return
    }
    setNotice(result.msg)
    await reload()
  })
}

async function printDocument(title, content) {
  printHtml.value = '<h1>' + escapeHtml(title) + '</h1>' + content
  await nextTick()
  window.print()
}

async function handleExport(mode) {
  await runBusy(mode === 'csv' ? 'export-files' : 'print-files', async () => {
    const rows = await allRows('/api/file/list', { ...filters })
    if (!rows) return
    if (mode === 'csv') {
      csv('文件清单.csv', captions, rows.map(fileCells))
      return
    }
    await printDocument('文件移交清单', htmlTable(captions.slice(0, 8), rows.map(row => fileCells(row).slice(0, 8))))
  })
}

onMounted(() => {
  reload()
  if (isTeacher) loadClassrooms()
})
</script>

<template>
  <main class="container">
    <div class="m1-workspace">
      <h1 class="page-title">课件与附件</h1>
      <form id="fileFilters" class="card" @submit.prevent="handleSearch">
        <div class="grid">
          <div class="form-row" id="classroomFilterRow" :hidden="!isTeacher"><label for="fileClassroom">课堂</label><select id="fileClassroom" name="classroomId" class="input" v-model="filters.classroomId"><option value="">全部课堂</option><option v-for="item in classrooms" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select></div>
          <div class="form-row"><label for="fileName">文件名</label><input id="fileName" name="name" class="input" maxlength="200" v-model="filters.name"></div>
          <div class="form-row"><label for="fileType">扩展名（如 pdf）</label><input id="fileType" name="type" class="input" maxlength="10" v-model="filters.type"></div>
          <div class="form-row"><label for="fileUploader">上传人</label><input id="fileUploader" name="uploader" class="input" maxlength="50" v-model="filters.uploader"></div>
          <div class="form-row"><label for="fileHash">SHA-256</label><input id="fileHash" name="sha256" class="input" maxlength="64" v-model="filters.sha256"></div>
          <div class="form-row"><label for="fileSort">排序</label><select id="fileSort" name="sortBy" class="input" v-model="filters.sortBy">
            <option value="time">最近上传</option><option value="size">文件大小</option><option value="downloads">下载次数</option><option value="name">文件名</option>
          </select></div>
        </div>
        <div class="m1-actions"><button class="btn btn-primary" type="submit">查询</button></div>
      </form>
      <section class="card" aria-label="文件操作">
        <div class="m1-actions">
          <button id="uploadFile" class="btn btn-primary" :hidden="!isTeacher" @click="openEditor()">上传文件</button>
          <button id="exportFiles" class="btn" :disabled="busyKeys.has('export-files')" @click="handleExport('csv')">导出文件清单</button>
          <button id="printFiles" class="btn" :disabled="busyKeys.has('print-files')" @click="handleExport('print')">打印移交清单</button>
        </div>
        <p class="notice" id="fileNotice" :class="{ 'notice-error': noticeError }" role="status" :hidden="!notice">{{ notice }}</p>
        <dl id="fileMetrics" class="m1-metrics">
          <div v-for="metric in metrics" :key="metric.label">
            <dt>{{ metric.label }}</dt>
            <dd>{{ metric.value }}<progress v-if="metric.progress" :aria-label="metric.progress.ariaLabel" :title="metric.progress.title" :value="metric.progress.value" :max="metric.progress.max"></progress></dd>
          </div>
        </dl>
      </section>
      <section class="card">
        <h2>文件清单</h2>
        <div class="m1-table-wrap">
          <table class="table">
            <thead><tr><th>文件名</th><th>课堂</th><th>类型</th><th>大小</th><th>上传人</th><th>可见范围</th><th>下载次数</th><th>操作</th></tr></thead>
            <tbody id="fileRows">
              <template v-if="pageFiles.length">
                <tr v-for="row in pageFiles" :key="row.id">
                  <td v-for="(value, index) in fileCells(row).slice(0, 7)" :key="index">{{ value ?? '—' }}</td>
                  <td><button v-for="label in rowActions" :key="label" class="btn" :data-action="label" :data-id="row.id" :disabled="busyKeys.has('file-' + row.id + '-' + label)" @click="handleRowAction(label, row)">{{ label }}</button></td>
                </tr>
              </template>
              <tr v-else><td class="m1-empty" colspan="8">{{ loaded ? '暂无数据' : '正在加载…' }}</td></tr>
            </tbody>
          </table>
        </div>
        <div class="m1-actions"><button id="previousPage" class="btn" :disabled="previousDisabled" @click="previousPage">上一页</button><span id="pageInfo">{{ pageInfo }}</span><button id="nextPage" class="btn" :disabled="nextDisabled" @click="nextPage">下一页</button></div>
      </section>
    </div>
    <section id="m1Print" class="m1-print" v-html="printHtml"></section>
  </main>
  <dialog id="fileEditor" class="m1-dialog" ref="editorRef">
    <h2 id="fileEditorTitle">{{ editorTitle }}</h2>
    <form id="fileForm" enctype="multipart/form-data" ref="fileFormRef" @submit.prevent="saveFile">
      <div class="form-row" id="fileInputRow" :hidden="editingFileId != null">
        <label for="fileInput">选择文件</label>
        <input id="fileInput" name="file" type="file" accept=".pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.jpg,.jpeg,.png,.txt,.csv" ref="fileInputRef" :disabled="editingFileId != null" :required="editingFileId == null">
        <p id="fileLimit" class="muted">{{ limitText }}</p>
      </div>
      <div class="form-row"><label for="editClassroom">所属课堂</label><select class="input" id="editClassroom" name="classroomId" v-model="fileClassroomId"><option value="">不关联课堂</option><option v-for="item in classrooms" :key="item.id" :value="String(item.id)">{{ item.name }}</option></select></div>
      <div class="form-row"><label for="fileVisibility">可见范围</label><select class="input" id="fileVisibility" name="visibility" v-model="fileVisibility"><option value="private">仅自己</option><option value="classroom">课堂成员</option></select></div>
      <p id="fileEditorNotice" class="notice" :class="{ 'notice-error': editorNoticeError }" role="status" :hidden="!editorNotice">{{ editorNotice }}</p>
      <div class="m1-actions"><button class="btn btn-primary" type="submit" :disabled="busyKeys.has('save-file')">保存文件</button><button class="btn" type="button" id="cancelFileEdit" @click="closeEditor">取消</button></div>
    </form>
  </dialog>
  <dialog id="fileDetails" class="m1-dialog" ref="detailRef">
    <h2>文件详情</h2>
    <div id="fileDetailsContent" class="m1-table-wrap">
      <table v-if="detailFields.length" class="table">
        <thead><tr><th scope="col">项目</th><th scope="col">内容</th></tr></thead>
        <tbody><tr v-for="(item, index) in detailFields" :key="index"><td>{{ item[0] }}</td><td>{{ item[1] }}</td></tr></tbody>
      </table>
    </div>
    <section id="fileReferences" :hidden="!referencesVisible">
      <h3>题目引用</h3>
      <ul id="fileReferenceList">
        <template v-if="detailReferences.length">
          <li v-for="reference in detailReferences" :key="reference.id">{{ reference.title || '已删除的题目' }} <button type="button" class="btn" :data-reference-id="reference.id" :disabled="busyKeys.has('reference-' + reference.id)" @click="unbindReference(reference)">解绑</button></li>
        </template>
        <li v-else>暂无题目引用</li>
      </ul>
      <form class="m1-actions" id="fileReferenceForm" :hidden="!referenceFormVisible" @submit.prevent="addReference">
        <label for="fileExercise">关联题目</label>
        <select id="fileExercise" class="input" required v-model="fileExerciseId"><option v-for="question in exerciseOptions" :key="question.id" :value="String(question.id)">{{ question.title }}</option></select>
        <button class="btn" type="submit" :disabled="busyKeys.has('add-reference')">添加引用</button>
      </form>
    </section>
    <form method="dialog" class="m1-actions"><button class="btn">关闭</button></form>
  </dialog>
</template>
