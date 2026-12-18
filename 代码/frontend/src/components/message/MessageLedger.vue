<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { download, get } from '@/api/http'

const fallbackCategories = [
  { value: 'homework', label: '作业' },
  { value: 'answer', label: '答题' },
  { value: 'grade', label: '成绩' },
  { value: 'notice', label: '公告' },
  { value: 'todo', label: '待办' },
  { value: 'system', label: '系统' }
]
const categories = ref([])
const stats = ref(null)
const items = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const pages = ref(0)
const loading = ref(false)
const exporting = ref(false)
const errorTip = ref('')
const detail = ref(null)
const filters = reactive({
  keyword: '',
  bizType: '',
  read: '',
  receiverId: '',
  sort: 'time_desc'
})

const categoryOptions = computed(() => (categories.value.length ? categories.value : fallbackCategories))
const bizRows = computed(() => {
  const rows = stats.value?.bizStats
  return Array.isArray(rows) ? rows : []
})
const statCards = computed(() => {
  const data = stats.value || {}
  return [
    { label: '发送总量', value: data.total ?? 0 },
    { label: '已读', value: data.read ?? 0 },
    { label: '未读', value: data.unread ?? 0 },
    { label: '已读率', value: (data.readRate ?? 0) + '%' },
    { label: '今日发送', value: data.todaySent ?? 0 }
  ]
})

function filterParams() {
  const params = { sort: filters.sort }
  if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
  if (filters.bizType) params.bizType = filters.bizType
  if (filters.read !== '') params.read = filters.read
  if (filters.receiverId !== '' && filters.receiverId !== null) params.receiverId = String(filters.receiverId).trim()
  return params
}

async function loadLedger() {
  loading.value = true
  errorTip.value = ''
  try {
    const res = await get('/api/message/ledger', {
      ...filterParams(),
      page: page.value,
      size: size.value
    })
    const data = res.data || {}
    items.value = Array.isArray(data.items) ? data.items : []
    total.value = Number(data.total || 0)
    page.value = Number(data.page || 1)
    pages.value = Number(data.pages || 0)
    stats.value = data.stats || null
  } catch (error) {
    errorTip.value = error.message || '台账加载失败'
  } finally {
    loading.value = false
  }
}

async function loadCategories() {
  try {
    const res = await get('/api/message/categories')
    categories.value = Array.isArray(res.data) ? res.data : []
  } catch {
    categories.value = []
  }
}

function search() {
  page.value = 1
  detail.value = null
  loadLedger()
}

function resetFilters() {
  filters.keyword = ''
  filters.bizType = ''
  filters.read = ''
  filters.receiverId = ''
  filters.sort = 'time_desc'
  search()
}

function changePage(target) {
  if (target < 1 || target > pages.value || target === page.value) return
  page.value = target
  detail.value = null
  loadLedger()
}

function changeSize() {
  page.value = 1
  detail.value = null
  loadLedger()
}

async function exportCsv() {
  if (exporting.value) return
  const receiver = String(filters.receiverId ?? '').trim()
  if (receiver && !/^\d+$/.test(receiver)) {
    errorTip.value = '接收人用户 ID 必须是数字'
    return
  }
  exporting.value = true
  errorTip.value = ''
  try {
    const query = new URLSearchParams(filterParams()).toString()
    await download('/api/message/ledger/export?' + query, '消息台账.csv')
  } catch (error) {
    errorTip.value = error.message || '导出失败'
  } finally {
    exporting.value = false
  }
}

function esc(value) {
  return String(value == null ? '' : value).replace(/[&<>"']/g, (ch) => {
    if (ch === '&') return '&amp;'
    if (ch === '<') return '&lt;'
    if (ch === '>') return '&gt;'
    if (ch === '"') return '&quot;'
    return '&#39;'
  })
}

function printLedger() {
  const win = window.open('', '_blank', 'width=1040,height=760')
  if (!win) {
    errorTip.value = '浏览器阻止了打印窗口，请允许弹出窗口后重试'
    return
  }
  const head = '<tr><th>发送时间</th><th>标题</th><th>业务类型</th><th>业务名称</th><th>接收人</th><th>发送人</th><th>状态</th><th>已读时间</th></tr>'
  const body = items.value.map((row) => '<tr><td>' + esc(row.createTime) + '</td><td>' + esc(row.title) + '</td><td>' + esc(row.bizTypeLabel) + '</td><td>' + esc(row.bizName) + '</td><td>' + esc(row.receiverName) + '</td><td>' + esc(row.senderName) + '</td><td>' + (row.isRead === 1 ? '已读' : '未读') + '</td><td>' + esc(row.readTime || '') + '</td></tr>').join('')
  const css = 'body{font-family:"Microsoft YaHei",Arial,sans-serif;color:#333;margin:24px}h1{font-size:20px;margin:0 0 6px}p{color:#666;font-size:12px;margin:0 0 14px}table{width:100%;border-collapse:collapse;font-size:12px}th,td{border:1px solid #bbb;padding:6px 8px;text-align:left;vertical-align:top}th{background:#eef5ff}'
  const html = '<!doctype html><html><head><meta charset="utf-8"><title>消息台账</title><style>' + css + '</style></head><body><h1>消息台账</h1><p>第 ' + page.value + ' 页，共 ' + total.value + ' 条，当前页 ' + items.value.length + ' 条。打印时间：' + esc(new Date().toLocaleString()) + '</p><table><thead>' + head + '</thead><tbody>' + body + '</tbody></table></body></html>'
  win.document.write(html)
  win.document.close()
  win.focus()
  window.setTimeout(() => {
    win.print()
  }, 200)
}

function viewDetail(item) {
  detail.value = item
}

function closeDetail() {
  detail.value = null
}

onMounted(() => {
  loadCategories()
  loadLedger()
})
</script>

<template>
  <div class="card">
    <h2>消息台账与统计</h2>
    <p class="muted">按发送时间、业务类型与已读状态查看全站消息台账，导出文件最多包含前 5000 条匹配记录。</p>
    <div class="stats-row">
      <div class="stat-card" v-for="card in statCards" :key="card.label">
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-value">{{ card.value }}</div>
      </div>
    </div>
    <div class="biz-panel" v-if="bizRows.length">
      <h3>业务类型统计</h3>
      <table class="table">
        <thead><tr><th>业务类型</th><th>发送量</th><th>已读</th><th>未读</th><th>已读率</th></tr></thead>
        <tbody>
          <tr v-for="row in bizRows" :key="row.bizType">
            <td>{{ row.bizTypeLabel || row.bizType }}</td>
            <td>{{ row.total }}</td>
            <td>{{ row.read }}</td>
            <td>{{ row.unread }}</td>
            <td>{{ row.readRate }}%</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="errorTip" class="notice notice-error">{{ errorTip }}</p>

    <div class="filter-grid">
      <div class="form-row">
        <label>关键词</label>
        <input class="input" type="text" placeholder="标题、内容或接收人" v-model="filters.keyword" @keyup.enter="search">
      </div>
      <div class="form-row">
        <label>业务类型</label>
        <select class="input" v-model="filters.bizType">
          <option value="">全部</option>
          <option v-for="item in categoryOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <div class="form-row">
        <label>已读状态</label>
        <select class="input" v-model="filters.read">
          <option value="">全部</option>
          <option value="0">未读</option>
          <option value="1">已读</option>
        </select>
      </div>
      <div class="form-row">
        <label>接收人用户 ID</label>
        <input class="input" type="number" min="1" placeholder="全部" v-model="filters.receiverId" @keyup.enter="search">
      </div>
      <div class="form-row">
        <label>排序</label>
        <select class="input" v-model="filters.sort" @change="search">
          <option value="time_desc">发送时间从新到旧</option>
          <option value="time_asc">发送时间从旧到新</option>
          <option value="read_asc">未读优先</option>
          <option value="read_desc">已读优先</option>
          <option value="biz_type">按业务类型</option>
        </select>
      </div>
      <div class="filter-actions">
        <button class="btn btn-primary" @click="search">查询</button>
        <button class="btn" @click="resetFilters">重置</button>
        <button class="btn" :disabled="exporting" @click="exportCsv">{{ exporting ? '导出中…' : '导出 CSV' }}</button>
        <button class="btn" @click="printLedger">打印本页</button>
      </div>
    </div>

    <div class="table-wrap">
      <table class="table">
        <thead>
          <tr><th>发送时间</th><th>标题</th><th>业务类型</th><th>接收人</th><th>发送人</th><th>状态</th><th>已读时间</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id">
            <td class="nowrap">{{ row.createTime }}</td>
            <td><div>{{ row.title }}</div><div class="muted" v-if="row.bizName">{{ row.bizName }}</div></td>
            <td><span class="tag">{{ row.bizTypeLabel || row.bizType }}</span></td>
            <td>{{ row.receiverName }}<div class="muted" v-if="row.receiverUsername">{{ row.receiverUsername }}</div></td>
            <td>{{ row.senderName }}</td>
            <td><span v-if="row.isRead === 1" class="tag">已读</span><span v-else class="tag tag-unread">未读</span></td>
            <td class="nowrap">{{ row.readTime || '—' }}</td>
            <td><button class="btn btn-small" @click="viewDetail(row)">详情</button></td>
          </tr>
          <tr v-if="!loading && items.length === 0"><td colspan="8" class="muted">暂无匹配的消息记录</td></tr>
          <tr v-if="loading"><td colspan="8" class="muted">加载中…</td></tr>
        </tbody>
      </table>
    </div>

    <div class="pager">
      <span class="muted">共 {{ total }} 条，第 {{ pages === 0 ? 0 : page }} / {{ pages }} 页</span>
      <select class="input pager-size" v-model.number="size" @change="changeSize">
        <option :value="10">10 条/页</option>
        <option :value="20">20 条/页</option>
        <option :value="50">50 条/页</option>
      </select>
      <button class="btn btn-small" :disabled="page <= 1" @click="changePage(page - 1)">上一页</button>
      <button class="btn btn-small" :disabled="page >= pages" @click="changePage(page + 1)">下一页</button>
    </div>

    <div class="detail-box" v-if="detail">
      <div class="detail-head">
        <h3>消息详情 #{{ detail.id }}</h3>
        <button class="btn btn-small" @click="closeDetail">关闭</button>
      </div>
      <div class="detail-grid">
        <div><span class="muted">标题</span><div>{{ detail.title }}</div></div>
        <div><span class="muted">发送人</span><div>{{ detail.senderName }}</div></div>
        <div><span class="muted">接收人</span><div>{{ detail.receiverName }} <span class="muted" v-if="detail.receiverUsername">({{ detail.receiverUsername }})</span></div></div>
        <div><span class="muted">业务类型</span><div>{{ detail.bizTypeLabel || detail.bizType }} <span v-if="detail.bizName">/ {{ detail.bizName }}</span></div></div>
        <div><span class="muted">发送时间</span><div>{{ detail.createTime }}</div></div>
        <div><span class="muted">已读时间</span><div>{{ detail.readTime || '未读' }}</div></div>
        <div><span class="muted">模板 ID</span><div>{{ detail.templateId ?? '未使用模板' }}</div></div>
        <div><span class="muted">关联业务</span><div>{{ detail.linkType ? detail.linkType + ' #' + (detail.linkId ?? '') : '未关联' }}</div></div>
      </div>
      <div class="detail-content">{{ detail.content }}</div>
    </div>
  </div>
</template>

<style scoped>
.stats-row {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
  margin: 14px 0;
}
.stat-card {
  border: 1px solid #cfe0ff;
  border-radius: 6px;
  background: #f7faff;
  padding: 12px 14px;
}
.stat-label {
  color: #5b6b82;
  font-size: 12px;
  margin-bottom: 6px;
}
.stat-value {
  font-size: 22px;
  font-weight: bold;
  color: #1a4f9c;
}
.biz-panel {
  margin: 6px 0 16px;
}
.biz-panel h3 {
  margin: 0 0 8px;
  font-size: 14px;
  color: #1a4f9c;
}
.filter-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 0 10px;
  align-items: end;
  border-top: 1px solid #eee;
  padding-top: 14px;
}
.filter-actions {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.table-wrap {
  overflow-x: auto;
}
.nowrap {
  white-space: nowrap;
}
.tag-unread {
  color: #a33;
  background: #fff0f0;
}
.btn-small {
  padding: 4px 8px;
  font-size: 12px;
}
.pager {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 12px;
}
.pager-size {
  width: 110px;
}
.detail-box {
  border: 1px solid #cfe0ff;
  border-radius: 6px;
  background: #f7faff;
  padding: 14px 16px;
  margin-top: 16px;
}
.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}
.detail-head h3 {
  margin: 0;
  font-size: 15px;
  color: #1a4f9c;
}
.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 18px;
  font-size: 13px;
}
.detail-content {
  white-space: pre-wrap;
  line-height: 1.7;
  border-top: 1px dashed #cfe0ff;
  padding-top: 10px;
  margin-top: 12px;
}
@media (max-width: 900px) {
  .stats-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .filter-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 600px) {
  .filter-grid {
    grid-template-columns: 1fr;
  }
  .detail-grid {
    grid-template-columns: 1fr;
  }
}
</style>
