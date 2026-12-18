<script setup>
import { onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'

const notices = ref([])
const loading = ref(false)
const keyword = ref('')
const filterStatus = ref('')
const filterAudience = ref('')
const formVisible = ref(false)
const editingId = ref(null)
const saving = ref(false)
const errorTip = ref('')
const actionTip = ref('')
const preview = reactive({
  visible: false,
  title: '',
  content: '',
  audience: 'all',
  pinned: 0,
  expireTime: '',
  publishTime: '',
  viewCount: 0,
  status: 0
})
const form = reactive({
  title: '',
  content: '',
  audience: 'all',
  pinned: 0,
  expireTime: ''
})

function clearTips() {
  errorTip.value = ''
  actionTip.value = ''
}

async function loadNotices() {
  loading.value = true
  try {
    const params = {}
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    if (filterStatus.value !== '') params.status = filterStatus.value
    if (filterAudience.value) params.audience = filterAudience.value
    const res = await get('/api/notice/teacher', params)
    notices.value = Array.isArray(res.data) ? res.data : []
  } catch (error) {
    errorTip.value = error.message || '通告加载失败'
  } finally {
    loading.value = false
  }
}

function toLocalInput(value) {
  if (!value) return ''
  const text = String(value).replace(' ', 'T')
  return text.length > 16 ? text.slice(0, 16) : text
}

function toServerTime(value) {
  if (!value) return null
  const text = String(value).replace('T', ' ')
  if (text.length === 16) return text + ':00'
  return text
}

function resetForm() {
  form.title = ''
  form.content = ''
  form.audience = 'all'
  form.pinned = 0
  form.expireTime = ''
}

function openCreate() {
  clearTips()
  editingId.value = null
  resetForm()
  formVisible.value = true
  preview.visible = false
}

function openEdit(notice) {
  clearTips()
  editingId.value = notice.id
  form.title = notice.title || ''
  form.content = notice.content || ''
  form.audience = notice.audience || 'all'
  form.pinned = notice.pinned === 1 ? 1 : 0
  form.expireTime = toLocalInput(notice.expireTime)
  formVisible.value = true
  preview.visible = false
}

function closeForm() {
  formVisible.value = false
  editingId.value = null
}

async function saveNotice() {
  clearTips()
  if (!form.title.trim()) {
    errorTip.value = '请填写通告标题'
    return
  }
  if (!form.content.trim()) {
    errorTip.value = '请填写通告内容'
    return
  }
  if (saving.value) return
  saving.value = true
  const body = {
    title: form.title.trim(),
    content: form.content.trim(),
    audience: form.audience,
    pinned: form.pinned,
    expireTime: toServerTime(form.expireTime)
  }
  try {
    const res = editingId.value
      ? await put('/api/notice/' + editingId.value, body)
      : await post('/api/notice', body)
    formVisible.value = false
    editingId.value = null
    actionTip.value = res.msg || '保存成功'
    await loadNotices()
  } catch (error) {
    errorTip.value = error.message || '保存失败'
  } finally {
    saving.value = false
  }
}

async function publishNotice(notice) {
  clearTips()
  if (!window.confirm('发布后将向受众发送站内消息，确认发布「' + notice.title + '」吗？')) return
  try {
    const res = await post('/api/notice/' + notice.id + '/publish')
    const data = res.data || {}
    actionTip.value = (res.msg || '发布成功') + '（本次送达 ' + (data.sent ?? 0) + ' 人，已通知跳过 ' + (data.skipped ?? 0) + ' 人）'
    await loadNotices()
  } catch (error) {
    errorTip.value = error.message || '发布失败'
  }
}

async function withdrawNotice(notice) {
  clearTips()
  if (!window.confirm('确定撤回通告「' + notice.title + '」吗？')) return
  try {
    const res = await post('/api/notice/' + notice.id + '/withdraw')
    actionTip.value = res.msg || '已撤回'
    await loadNotices()
  } catch (error) {
    errorTip.value = error.message || '撤回失败'
  }
}

async function removeNotice(notice) {
  clearTips()
  if (!window.confirm('确定删除通告「' + notice.title + '」吗？已发送的关联站内消息也会一并清理。')) return
  try {
    const res = await del('/api/notice/' + notice.id)
    actionTip.value = res.msg || '已删除'
    await loadNotices()
  } catch (error) {
    errorTip.value = error.message || '删除失败'
  }
}

function statusText(status) {
  if (status === 1) return '已发布'
  if (status === 2) return '已撤回'
  return '草稿'
}

function statusClass(status) {
  if (status === 1) return 'tag-published'
  if (status === 2) return 'tag-withdrawn'
  return 'tag-draft'
}

function audienceText(audience) {
  if (audience === 'student') return '学生'
  if (audience === 'teacher') return '教师'
  return '全体'
}

function isExpired(notice) {
  if (!notice.expireTime) return false
  return new Date(String(notice.expireTime).replace(' ', 'T')).getTime() <= Date.now()
}

function openPreview(notice) {
  preview.visible = true
  preview.title = notice.title || ''
  preview.content = notice.content || ''
  preview.audience = notice.audience || 'all'
  preview.pinned = notice.pinned === 1 ? 1 : 0
  preview.expireTime = notice.expireTime || ''
  preview.publishTime = notice.publishTime || ''
  preview.viewCount = notice.viewCount ?? 0
  preview.status = notice.status ?? 0
}

function previewForm() {
  openPreview({
    title: form.title,
    content: form.content,
    audience: form.audience,
    pinned: form.pinned,
    expireTime: toServerTime(form.expireTime),
    publishTime: '',
    viewCount: 0,
    status: 0
  })
}

function closePreview() {
  preview.visible = false
}

function search() {
  loadNotices()
}

function resetFilters() {
  keyword.value = ''
  filterStatus.value = ''
  filterAudience.value = ''
  loadNotices()
}

onMounted(loadNotices)
</script>

<template>
  <div class="card">
    <div class="section-head">
      <h2>通告管理</h2>
      <button class="btn btn-primary" @click="openCreate">新增通告</button>
    </div>
    <p class="muted">通告发布后按受众发送站内消息；撤回后重新发布不会重复通知已送达用户。置顶通告优先展示，过期通告不再出现在有效通告中。</p>
    <p v-if="errorTip" class="notice notice-error">{{ errorTip }}</p>
    <p v-if="actionTip" class="notice notice-ok">{{ actionTip }}</p>

    <div class="form-card" v-if="formVisible">
      <h3>{{ editingId ? '编辑通告' : '新增通告草稿' }}</h3>
      <div class="form-row">
        <label>标题</label>
        <input class="input" type="text" maxlength="200" v-model="form.title" placeholder="请输入通告标题">
      </div>
      <div class="form-row">
        <label>内容</label>
        <textarea class="input notice-textarea" maxlength="10000" v-model="form.content" placeholder="请输入通告正文"></textarea>
      </div>
      <div class="form-grid">
        <div class="form-row">
          <label>受众</label>
          <select class="input" v-model="form.audience">
            <option value="all">全体（学生与教师）</option>
            <option value="student">学生</option>
            <option value="teacher">教师</option>
          </select>
        </div>
        <div class="form-row">
          <label>过期时间（留空为长期有效）</label>
          <input class="input" type="datetime-local" v-model="form.expireTime">
        </div>
        <div class="form-row">
          <label>置顶</label>
          <label class="check-line"><input type="checkbox" :checked="form.pinned === 1" @change="form.pinned = $event.target.checked ? 1 : 0"> 置顶展示</label>
        </div>
      </div>
      <div class="form-actions">
        <button class="btn btn-primary" :disabled="saving" @click="saveNotice">{{ saving ? '保存中…' : (editingId ? '保存修改' : '保存草稿') }}</button>
        <button class="btn" @click="previewForm">预览当前内容</button>
        <button class="btn" @click="closeForm">取消</button>
      </div>
    </div>

    <div class="filter-row">
      <input class="input filter-keyword" type="text" placeholder="搜索通告标题或内容" v-model="keyword" @keyup.enter="search">
      <select class="input filter-select" v-model="filterStatus">
        <option value="">全部状态</option>
        <option value="0">草稿</option>
        <option value="1">已发布</option>
        <option value="2">已撤回</option>
      </select>
      <select class="input filter-select" v-model="filterAudience">
        <option value="">全部受众</option>
        <option value="all">全体</option>
        <option value="student">学生</option>
        <option value="teacher">教师</option>
      </select>
      <button class="btn btn-primary" @click="search">查询</button>
      <button class="btn" @click="resetFilters">重置</button>
    </div>

    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr><th>标题与内容</th><th>受众</th><th>状态</th><th>发布时间</th><th>过期时间</th><th>浏览</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="n in notices" :key="n.id">
            <td>
              <div class="title-line"><span v-if="n.pinned === 1" class="tag tag-pin">置顶</span><b>{{ n.title }}</b></div>
              <div class="muted content-cut">{{ n.content }}</div>
            </td>
            <td>{{ audienceText(n.audience) }}</td>
            <td><span class="tag" :class="statusClass(n.status)">{{ statusText(n.status) }}</span><span v-if="n.status === 1 && isExpired(n)" class="tag tag-expired">已过期</span></td>
            <td class="nowrap">{{ n.publishTime || '—' }}</td>
            <td class="nowrap">{{ n.expireTime || '长期有效' }}</td>
            <td>{{ n.viewCount ?? 0 }}</td>
            <td class="ops">
              <button class="btn btn-small" @click="openPreview(n)">预览</button>
              <button class="btn btn-small" @click="openEdit(n)">编辑</button>
              <button v-if="n.status !== 1" class="btn btn-small" @click="publishNotice(n)">发布</button>
              <button v-if="n.status === 1" class="btn btn-small" @click="withdrawNotice(n)">撤回</button>
              <button class="btn btn-small" @click="removeNotice(n)">删除</button>
            </td>
          </tr>
          <tr v-if="!loading && notices.length === 0"><td colspan="7" class="muted">暂无通告</td></tr>
          <tr v-if="loading"><td colspan="7" class="muted">加载中…</td></tr>
        </tbody>
      </table>
    </div>

    <div class="preview-mask" v-if="preview.visible" @click.self="closePreview">
      <div class="preview-dialog">
        <div class="preview-head">
          <h3>通告预览</h3>
          <button class="btn btn-small" @click="closePreview">关闭</button>
        </div>
        <div class="preview-notice">
          <div class="preview-tags">
            <span v-if="preview.pinned === 1" class="tag tag-pin">置顶</span>
            <span class="tag">{{ audienceText(preview.audience) }}</span>
            <span class="tag">{{ statusText(preview.status) }}</span>
          </div>
          <h2>{{ preview.title || '（未填写标题）' }}</h2>
          <div class="preview-meta">发布时间：{{ preview.publishTime || '发布后生成' }}　有效期至：{{ preview.expireTime || '长期有效' }}　浏览：{{ preview.viewCount }}</div>
          <div class="preview-content">{{ preview.content || '（未填写内容）' }}</div>
        </div>
      </div>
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
.notice-textarea {
  min-height: 150px;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0 14px;
}
.check-line {
  display: flex;
  align-items: center;
  gap: 6px;
  padding-top: 8px;
  color: #444;
}
.form-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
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
  width: 140px;
}
.table-wrap {
  overflow-x: auto;
}
.title-line {
  display: flex;
  align-items: center;
  gap: 6px;
}
.content-cut {
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.nowrap {
  white-space: nowrap;
}
.ops {
  white-space: nowrap;
}
.btn-small {
  padding: 4px 8px;
  font-size: 12px;
}
.tag-pin {
  color: #8a5a00;
  background: #fff3d6;
}
.tag-published {
  color: #256d36;
  background: #eaf7ed;
}
.tag-draft {
  color: #666;
  background: #eeeeee;
}
.tag-withdrawn {
  color: #a35a00;
  background: #fff1dc;
}
.tag-expired {
  color: #a33;
  background: #fff0f0;
  margin-left: 4px;
}
.preview-mask {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: rgba(20, 40, 70, 0.35);
}
.preview-dialog {
  width: 620px;
  max-width: 100%;
  max-height: 86vh;
  overflow-y: auto;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 10px 32px rgba(20, 40, 70, 0.25);
  padding: 18px 20px;
}
.preview-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.preview-head h3 {
  margin: 0;
  font-size: 16px;
}
.preview-notice {
  border: 1px solid #cfe0ff;
  background: #f7faff;
  border-radius: 6px;
  padding: 18px 20px;
}
.preview-tags {
  display: flex;
  gap: 6px;
  margin-bottom: 10px;
}
.preview-notice h2 {
  margin: 0 0 8px;
  font-size: 19px;
  color: #1a4f9c;
}
.preview-meta {
  color: #6b7a90;
  font-size: 12px;
  margin-bottom: 12px;
}
.preview-content {
  white-space: pre-wrap;
  line-height: 1.8;
  border-top: 1px dashed #cfe0ff;
  padding-top: 12px;
}
@media (max-width: 900px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
  .filter-select {
    width: 100%;
  }
}
</style>
