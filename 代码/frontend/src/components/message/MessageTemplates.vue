<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'

const emit = defineEmits(['changed'])
const fallbackCategories = [
  { value: 'homework', label: '作业' },
  { value: 'answer', label: '答题' },
  { value: 'grade', label: '成绩' },
  { value: 'notice', label: '公告' },
  { value: 'todo', label: '待办' },
  { value: 'system', label: '系统' }
]
const templates = ref([])
const categories = ref([])
const loading = ref(false)
const keyword = ref('')
const filterBizType = ref('')
const filterStatus = ref('')
const formVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const errorTip = ref('')
const previewVisible = ref(false)
const previewTitle = ref('')
const previewContent = ref('')
const previewSampleBizName = ref('第12周作业')
const previewSampleReceiver = ref('张三')
const form = reactive({
  name: '',
  bizType: 'homework',
  title: '',
  content: '',
  quietStart: '',
  quietEnd: '',
  status: 1
})

const categoryOptions = computed(() => (categories.value.length ? categories.value : fallbackCategories))

function clearTips() {
  errorTip.value = ''
}

async function loadCategories() {
  try {
    const res = await get('/api/message/categories')
    categories.value = Array.isArray(res.data) ? res.data : []
  } catch {
    categories.value = []
  }
}

async function loadTemplates() {
  loading.value = true
  try {
    const params = {}
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    if (filterBizType.value) params.bizType = filterBizType.value
    if (filterStatus.value !== '') params.status = filterStatus.value
    const res = await get('/api/message/templates', params)
    templates.value = Array.isArray(res.data) ? res.data : []
  } catch (error) {
    errorTip.value = error.message || '模板加载失败'
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.name = ''
  form.bizType = categoryOptions.value[0]?.value || 'homework'
  form.title = ''
  form.content = ''
  form.quietStart = ''
  form.quietEnd = ''
  form.status = 1
}

function openCreate() {
  clearTips()
  editingId.value = null
  resetForm()
  formVisible.value = true
  previewVisible.value = false
}

function openEdit(template) {
  clearTips()
  editingId.value = template.id
  form.name = template.name || ''
  form.bizType = template.bizType || 'system'
  form.title = template.title || ''
  form.content = template.content || ''
  form.quietStart = template.quietStart || ''
  form.quietEnd = template.quietEnd || ''
  form.status = template.status === 0 ? 0 : 1
  formVisible.value = true
  previewVisible.value = false
}

function closeForm() {
  formVisible.value = false
  editingId.value = null
}

function validateForm() {
  if (!form.name.trim()) return '请填写模板名称'
  if (!form.title.trim()) return '请填写模板标题'
  if (!form.content.trim()) return '请填写模板正文'
  if (Boolean(form.quietStart) !== Boolean(form.quietEnd)) return '免打扰开始和结束时间需同时填写'
  return ''
}

async function saveTemplate() {
  clearTips()
  const problem = validateForm()
  if (problem) {
    errorTip.value = problem
    return
  }
  if (saving.value) return
  saving.value = true
  const body = {
    name: form.name.trim(),
    bizType: form.bizType || 'system',
    title: form.title.trim(),
    content: form.content.trim(),
    channels: 'site',
    quietStart: form.quietStart || '',
    quietEnd: form.quietEnd || '',
    status: Number(form.status)
  }
  try {
    if (editingId.value) {
      await put('/api/message/templates/' + editingId.value, body)
    } else {
      await post('/api/message/templates', body)
    }
    formVisible.value = false
    editingId.value = null
    await loadTemplates()
    emit('changed')
  } catch (error) {
    errorTip.value = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function toggleStatus(template) {
  clearTips()
  try {
    await put('/api/message/templates/' + template.id, { status: template.status === 1 ? 0 : 1 })
    await loadTemplates()
    emit('changed')
  } catch (error) {
    errorTip.value = error.message || '操作失败'
  }
}

async function removeTemplate(template) {
  clearTips()
  if (template.usedCount > 0) {
    errorTip.value = '该模板已被消息使用，只能停用，不能删除'
    return
  }
  if (!window.confirm('确定删除模板「' + template.name + '」吗？')) return
  try {
    await del('/api/message/templates/' + template.id)
    await loadTemplates()
    emit('changed')
  } catch (error) {
    errorTip.value = error.message || '删除失败'
  }
}

function setPreview(data) {
  previewTitle.value = data?.title || ''
  previewContent.value = data?.content || ''
  previewVisible.value = true
}

async function previewTemplate(template) {
  clearTips()
  try {
    const res = await post('/api/message/templates/preview', {
      templateId: template.id,
      bizName: previewSampleBizName.value.trim(),
      receiverName: previewSampleReceiver.value.trim() || '张三'
    })
    setPreview(res.data)
  } catch (error) {
    errorTip.value = error.message || '预览失败'
  }
}

async function previewForm() {
  clearTips()
  if (!form.title.trim() && !form.content.trim() && !editingId.value) {
    errorTip.value = '请先填写模板标题和正文'
    return
  }
  try {
    const res = await post('/api/message/templates/preview', {
      templateId: editingId.value || null,
      title: form.title.trim(),
      content: form.content.trim(),
      bizType: form.bizType,
      bizName: previewSampleBizName.value.trim(),
      receiverName: previewSampleReceiver.value.trim() || '张三'
    })
    setPreview(res.data)
  } catch (error) {
    errorTip.value = error.message || '预览失败'
  }
}

function quietText(template) {
  if (!template.quietStart || !template.quietEnd) return '未设置'
  return template.quietStart + ' - ' + template.quietEnd
}

onMounted(() => {
  loadCategories()
  loadTemplates()
})
</script>

<template>
  <div class="card">
    <div class="section-head">
      <h2>消息模板</h2>
      <button class="btn btn-primary" @click="openCreate">新增模板</button>
    </div>
    <p class="muted">模板变量：{bizName} 业务名称，{receiverName} 接收人姓名，{bizType} 业务类型。渠道固定为站内信，免打扰时段仅作模板配置预留。</p>
    <p v-if="errorTip" class="notice notice-error">{{ errorTip }}</p>

    <div class="form-card" v-if="formVisible">
      <h3>{{ editingId ? '编辑模板' : '新增模板' }}</h3>
      <div class="form-grid">
        <div class="form-row">
          <label>模板名称</label>
          <input class="input" type="text" maxlength="100" v-model="form.name" placeholder="例如：作业截止提醒">
        </div>
        <div class="form-row">
          <label>业务类型</label>
          <select class="input" v-model="form.bizType">
            <option v-for="item in categoryOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </div>
        <div class="form-row form-span">
          <label>模板标题</label>
          <input class="input" type="text" maxlength="150" v-model="form.title" placeholder="例如：【作业提醒】{bizName}即将截止">
        </div>
        <div class="form-row form-span">
          <label>模板正文</label>
          <textarea class="input" maxlength="10000" v-model="form.content" placeholder="例如：{receiverName}同学，{bizName}即将截止，请及时完成并提交。"></textarea>
        </div>
        <div class="form-row">
          <label>发送渠道</label>
          <input class="input" type="text" value="站内信（site）" disabled>
        </div>
        <div class="form-row">
          <label>状态</label>
          <select class="input" v-model="form.status">
            <option :value="1">启用</option>
            <option :value="0">停用</option>
          </select>
        </div>
        <div class="form-row">
          <label>免打扰开始</label>
          <input class="input" type="time" v-model="form.quietStart">
        </div>
        <div class="form-row">
          <label>免打扰结束</label>
          <input class="input" type="time" v-model="form.quietEnd">
        </div>
      </div>
      <div class="form-actions">
        <button class="btn btn-primary" :disabled="saving" @click="saveTemplate">{{ saving ? '保存中…' : (editingId ? '保存修改' : '创建模板') }}</button>
        <button class="btn" @click="previewForm">预览</button>
        <button class="btn" @click="closeForm">取消</button>
      </div>
    </div>

    <div class="preview-box" v-if="previewVisible">
      <div class="preview-head">
        <span class="tag">渲染预览</span>
        <span class="muted">示例业务名称：{{ previewSampleBizName || '未填' }}，示例接收人：{{ previewSampleReceiver || '张三' }}</span>
        <button class="btn btn-small" @click="previewVisible = false">关闭预览</button>
      </div>
      <h3>{{ previewTitle }}</h3>
      <div class="preview-content">{{ previewContent }}</div>
    </div>

    <div class="filter-row">
      <input class="input filter-keyword" type="text" placeholder="搜索模板名称、标题或正文" v-model="keyword" @keyup.enter="loadTemplates">
      <select class="input filter-select" v-model="filterBizType">
        <option value="">全部业务类型</option>
        <option v-for="item in categoryOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
      </select>
      <select class="input filter-select" v-model="filterStatus">
        <option value="">全部状态</option>
        <option value="1">启用</option>
        <option value="0">停用</option>
      </select>
      <button class="btn btn-primary" @click="loadTemplates">查询</button>
      <button class="btn" @click="keyword = ''; filterBizType = ''; filterStatus = ''; loadTemplates()">重置</button>
    </div>

    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr><th>模板名称</th><th>业务类型</th><th>标题与正文</th><th>免打扰</th><th>状态</th><th>已使用</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="t in templates" :key="t.id">
            <td><b>{{ t.name }}</b><div class="muted">#{{ t.id }}</div></td>
            <td><span class="tag">{{ t.bizTypeLabel || t.bizType }}</span></td>
            <td><div>{{ t.title }}</div><div class="muted content-cut">{{ t.content }}</div></td>
            <td>{{ quietText(t) }}</td>
            <td><span class="tag" :class="t.status === 1 ? 'tag-on' : 'tag-off'">{{ t.status === 1 ? '启用' : '停用' }}</span></td>
            <td>{{ t.usedCount ?? 0 }}</td>
            <td class="ops">
              <button class="btn btn-small" @click="previewTemplate(t)">预览</button>
              <button class="btn btn-small" @click="openEdit(t)">编辑</button>
              <button class="btn btn-small" @click="toggleStatus(t)">{{ t.status === 1 ? '停用' : '启用' }}</button>
              <button class="btn btn-small" @click="removeTemplate(t)">删除</button>
            </td>
          </tr>
          <tr v-if="!loading && templates.length === 0"><td colspan="7" class="muted">暂无模板</td></tr>
          <tr v-if="loading"><td colspan="7" class="muted">加载中…</td></tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 6px;
}
.section-head h2 {
  margin: 0;
}
.form-card {
  border: 1px solid #cfe0ff;
  background: #f7faff;
  border-radius: 6px;
  padding: 16px;
  margin: 12px 0 16px;
}
.form-card h3 {
  margin: 0 0 12px;
  font-size: 15px;
  color: #1a4f9c;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 14px;
}
.form-span {
  grid-column: 1 / -1;
}
.form-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.preview-box {
  border: 1px solid #cfe0ff;
  background: #eef5ff;
  border-radius: 6px;
  padding: 14px 16px;
  margin-bottom: 14px;
}
.preview-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}
.preview-head .btn {
  margin-left: auto;
}
.preview-box h3 {
  margin: 0 0 8px;
  font-size: 16px;
}
.preview-content {
  white-space: pre-wrap;
  line-height: 1.7;
  color: #333;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 12px 0;
}
.filter-keyword {
  flex: 1 1 220px;
  width: auto;
}
.filter-select {
  width: 150px;
}
.table-wrap {
  overflow-x: auto;
}
.content-cut {
  max-width: 280px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ops {
  white-space: nowrap;
}
.btn-small {
  padding: 4px 8px;
  font-size: 12px;
}
.tag-on {
  color: #256d36;
  background: #eaf7ed;
}
.tag-off {
  color: #888;
  background: #f0f0f0;
}
@media (max-width: 760px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
  .filter-select {
    width: 100%;
  }
}
</style>
