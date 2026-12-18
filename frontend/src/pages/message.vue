<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'
import MessageLedger from '@/components/message/MessageLedger.vue'
import MessageTemplates from '@/components/message/MessageTemplates.vue'
import NoticeManager from '@/components/message/NoticeManager.vue'

const user = getLoginUser()
const isTeacher = user.role === 'teacher' || user.role === 'admin'
const fallbackCategories = [
  { value: 'homework', label: '作业' },
  { value: 'answer', label: '答题' },
  { value: 'grade', label: '成绩' },
  { value: 'notice', label: '公告' },
  { value: 'todo', label: '待办' },
  { value: 'system', label: '系统' }
]
const activeTab = ref('message')
const messageData = ref([])
const messagesLoaded = ref(false)
const unreadBadge = ref('')
const messageDetail = reactive({ visible: false, title: '', meta: '', content: '' })
const detailEl = ref(null)
const todoList = ref([])
const todosLoaded = ref(false)
const todoStats = ref('')
const todoTitle = ref('')
const todoDeadline = ref('')
const todoContent = ref('')
const sendTitle = ref('')
const sendContent = ref('')
const sendAll = ref(true)
const sendIds = ref('')
const sendTip = ref('')
const sendTipVisible = ref(false)
const sending = ref(false)
const templates = ref([])
const categories = ref([])
const sendTemplateId = ref('')
const sendBizType = ref('system')
const sendBizName = ref('')
const sendLinkType = ref('')
const sendLinkId = ref('')
const sendUsernames = ref('')
const matchedReceivers = ref([])
const unmatchedReceivers = ref([])
const parsedAll = ref(false)
const parsedOnce = ref(false)
const parsing = ref(false)
const parseTip = ref('')
const sendPreview = reactive({ visible: false, title: '', content: '' })

const categoryOptions = computed(() => (categories.value.length ? categories.value : fallbackCategories))
const enabledTemplates = computed(() => templates.value.filter((item) => item.status === 1))
const linkTypeOptions = computed(() => categoryOptions.value.filter((item) => item.value !== 'system'))
const sendBizLabel = computed(() => {
  const found = categoryOptions.value.find((item) => item.value === sendBizType.value)
  return found ? found.label : '系统'
})

function showTab(name) {
  if (name === 'send' && sendTemplateId.value && !enabledTemplates.value.some((item) => item.id === Number(sendTemplateId.value))) {
    sendTemplateId.value = ''
  }
  activeTab.value = name
}

async function loadMessages() {
  let res
  try {
    res = await get('/api/message/my')
  } catch {
    return
  }
  if (res.code !== 200) return
  messageData.value = Array.isArray(res.data) ? res.data : []
  messagesLoaded.value = true
  loadUnread()
}

async function loadUnread() {
  let res
  try {
    res = await get('/api/message/unread')
  } catch {
    return
  }
  if (res.code !== 200) return
  const n = res.data || 0
  unreadBadge.value = n > 0 ? n + ' 条未读' : '全部已读'
}

async function readMessage(id) {
  let res
  try {
    res = await put('/api/message/' + id + '/read')
  } catch {
    return
  }
  if (res.code === 200) await loadMessages()
}

async function readAll() {
  let res
  try {
    res = await put('/api/message/readAll')
  } catch {
    return
  }
  if (res.code === 200) await loadMessages()
}

async function removeMessage(id) {
  let res
  try {
    res = await del('/api/message/' + id)
  } catch {
    return
  }
  if (res.code === 200) await loadMessages()
}

async function viewMessage(id) {
  const msg = messageData.value.find((item) => item.id === id)
  if (!msg) return
  messageDetail.title = msg.title
  const parts = ['发送人：' + msg.senderName, '时间：' + msg.createTime]
  if (msg.bizTypeLabel) parts.push('类型：' + msg.bizTypeLabel + (msg.bizName ? ' / ' + msg.bizName : ''))
  if (msg.linkType) parts.push('关联：' + msg.linkType + (msg.linkId ? ' #' + msg.linkId : ''))
  if (msg.readTime) parts.push('已读：' + msg.readTime)
  messageDetail.meta = parts.join('　')
  messageDetail.content = msg.content
  messageDetail.visible = true
  await nextTick()
  detailEl.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function closeMessageDetail() {
  messageDetail.visible = false
}

function isOverdue(todo) {
  if (todo.status === 1 || !todo.deadline) return false
  return new Date(String(todo.deadline).replace(' ', 'T')).getTime() < Date.now()
}

async function loadTodos() {
  let res
  try {
    res = await get('/api/todo/my')
  } catch {
    return
  }
  if (res.code !== 200) return
  todoList.value = Array.isArray(res.data) ? res.data : []
  todosLoaded.value = true
  let stats
  try {
    stats = await get('/api/todo/stats')
  } catch {
    return
  }
  if (stats.code === 200) {
    const d = stats.data
    todoStats.value = '共 ' + d.total + ' 条，已完成 ' + d.done + ' 条，未完成 ' + d.undone + ' 条，完成率 ' + (d.doneRate ?? 0) + '%，逾期 ' + (d.overdue ?? 0) + ' 条。'
  }
}

async function addTodo() {
  const title = todoTitle.value.trim()
  if (!title) {
    alert('标题不能为空')
    return
  }
  const deadline = todoDeadline.value
  const body = {
    title: title,
    content: todoContent.value.trim(),
    deadline: deadline ? deadline.replace('T', ' ') + ':00' : null
  }
  let res
  try {
    res = await post('/api/todo', body)
  } catch {
    return
  }
  if (res.code !== 200) return
  todoTitle.value = ''
  todoContent.value = ''
  todoDeadline.value = ''
  await loadTodos()
}

async function toggleTodo(id, status) {
  let res
  try {
    res = await put('/api/todo/' + id, { status: status === 1 ? 0 : 1 })
  } catch {
    return
  }
  if (res.code === 200) await loadTodos()
}

async function removeTodo(id) {
  let res
  try {
    res = await del('/api/todo/' + id)
  } catch {
    return
  }
  if (res.code === 200) await loadTodos()
}

async function loadCategories() {
  if (!isTeacher) return
  try {
    const res = await get('/api/message/categories')
    categories.value = Array.isArray(res.data) ? res.data : []
  } catch {
    categories.value = []
  }
}

async function loadTemplates() {
  if (!isTeacher) return
  try {
    const res = await get('/api/message/templates')
    templates.value = Array.isArray(res.data) ? res.data : []
  } catch {
    templates.value = []
  }
}

function onTemplateChange() {
  const id = Number(sendTemplateId.value)
  const template = enabledTemplates.value.find((item) => item.id === id)
  if (!template) return
  sendBizType.value = template.bizType || 'system'
  sendTitle.value = template.title || ''
  sendContent.value = template.content || ''
  sendPreview.visible = false
}

function onUsernamesInput() {
  matchedReceivers.value = []
  unmatchedReceivers.value = []
  parsedAll.value = false
  parsedOnce.value = false
  parseTip.value = ''
}

function removeMatched(id) {
  matchedReceivers.value = matchedReceivers.value.filter((item) => item.id !== id)
}

async function parseReceivers() {
  if (parsing.value) return
  const source = sendUsernames.value.trim()
  if (!source) {
    alert('请输入接收人账号，例如 stu01, stu02 或 all')
    return
  }
  parsing.value = true
  parseTip.value = ''
  try {
    const res = await post('/api/message/receivers/parse', { text: source })
    const data = res.data || {}
    matchedReceivers.value = Array.isArray(data.matched) ? data.matched : []
    unmatchedReceivers.value = Array.isArray(data.unmatched) ? data.unmatched : []
    parsedAll.value = !!data.allStudents
    parsedOnce.value = true
    parseTip.value = matchedReceivers.value.length
      ? '已匹配 ' + matchedReceivers.value.length + ' 名学生' + (parsedAll.value ? '（包含全体学生）' : '')
      : '未匹配到学生，请检查账号是否正确'
  } catch (error) {
    parsedOnce.value = false
    parseTip.value = error.message || '名单解析失败'
  } finally {
    parsing.value = false
  }
}

async function previewSend() {
  if (!sendTitle.value.trim() && !sendContent.value.trim() && !sendTemplateId.value) {
    alert('请先填写标题和内容，或选择消息模板')
    return
  }
  try {
    const res = await post('/api/message/templates/preview', {
      templateId: sendTemplateId.value ? Number(sendTemplateId.value) : null,
      title: sendTitle.value.trim(),
      content: sendContent.value.trim(),
      bizType: sendBizType.value,
      bizName: sendBizName.value.trim(),
      receiverName: '张三'
    })
    sendPreview.title = res.data?.title || ''
    sendPreview.content = res.data?.content || ''
    sendPreview.visible = true
  } catch {
    sendPreview.visible = false
  }
}

function resetSendFields() {
  sendTemplateId.value = ''
  sendBizType.value = 'system'
  sendBizName.value = ''
  sendLinkType.value = ''
  sendLinkId.value = ''
  sendTitle.value = ''
  sendContent.value = ''
  sendIds.value = ''
  sendUsernames.value = ''
  matchedReceivers.value = []
  unmatchedReceivers.value = []
  parsedAll.value = false
  parsedOnce.value = false
  parseTip.value = ''
  sendPreview.visible = false
}

async function sendMessage() {
  if (sending.value) return
  const title = sendTitle.value.trim()
  const content = sendContent.value.trim()
  const templateId = sendTemplateId.value ? Number(sendTemplateId.value) : null
  if (!templateId && (!title || !content)) {
    alert('标题和内容都要填')
    return
  }
  const body = {
    title: title,
    content: content,
    templateId: templateId,
    bizType: sendBizType.value || 'system',
    bizName: sendBizName.value.trim()
  }
  if (sendLinkType.value) body.linkType = sendLinkType.value
  const linkIdText = String(sendLinkId.value ?? '').trim()
  if (linkIdText) {
    const linkId = Number(linkIdText)
    if (!Number.isInteger(linkId) || linkId <= 0) {
      alert('关联业务 ID 必须是正整数')
      return
    }
    body.linkId = linkId
  }
  if (sendAll.value) {
    body.toAllStudents = true
  } else {
    const receiverIds = []
    const rawIds = sendIds.value.split(/[\s,，;；]+/).map((item) => item.trim()).filter(Boolean)
    for (const rawId of rawIds) {
      if (!/^\d+$/.test(rawId)) {
        alert('接收人用户 ID 必须是数字')
        return
      }
      const id = Number(rawId)
      if (!receiverIds.includes(id)) receiverIds.push(id)
    }
    for (const receiver of matchedReceivers.value) {
      if (!receiverIds.includes(receiver.id)) receiverIds.push(receiver.id)
    }
    if (sendUsernames.value.trim() && !parsedOnce.value) {
      alert('请先解析接收人名单，确认匹配结果后再发送')
      return
    }
    if (!receiverIds.length) {
      alert('请填写接收人用户 ID，或输入账号并解析名单')
      return
    }
    body.receiverIds = receiverIds
  }
  sending.value = true
  try {
    const res = await post('/api/message/send', body)
    const sentCount = typeof res.data === 'number' ? res.data : null
    sendTip.value = res.msg || (sentCount != null ? '已发送 ' + sentCount + ' 条消息' : '发送成功')
    sendTipVisible.value = true
    resetSendFields()
  } catch {
    sendTipVisible.value = false
  } finally {
    sending.value = false
  }
}

onMounted(() => {
  loadMessages()
  loadTodos()
  if (isTeacher) {
    loadCategories()
    loadTemplates()
  }
})
</script>

<template>
  <div class="container">
    <h1 class="page-title">消息与待办</h1>

    <div class="tabs">
      <button class="btn" id="tabMessage" :class="{ 'btn-primary': activeTab === 'message' }" @click="showTab('message')">我的消息</button>
      <button class="btn" id="tabTodo" :class="{ 'btn-primary': activeTab === 'todo' }" @click="showTab('todo')">我的待办</button>
      <button v-if="isTeacher" class="btn" id="tabSend" :class="{ 'btn-primary': activeTab === 'send' }" @click="showTab('send')">发送消息</button>
      <button v-if="isTeacher" class="btn" id="tabLedger" :class="{ 'btn-primary': activeTab === 'ledger' }" @click="showTab('ledger')">消息台账</button>
      <button v-if="isTeacher" class="btn" id="tabTemplates" :class="{ 'btn-primary': activeTab === 'templates' }" @click="showTab('templates')">模板管理</button>
      <button v-if="isTeacher" class="btn" id="tabNotices" :class="{ 'btn-primary': activeTab === 'notices' }" @click="showTab('notices')">通告管理</button>
    </div>

    <div id="messagePanel" v-show="activeTab === 'message'">
      <div class="card">
        <h2>我的消息 <span id="unreadBadge" class="tag">{{ unreadBadge }}</span></h2>
        <div style="margin-bottom:10px;">
          <button class="btn" @click="readAll">全部标为已读</button>
        </div>
        <div class="table-wrap">
          <table class="table">
            <thead>
            <tr><th>标题</th><th>发送人</th><th>时间</th><th>状态</th><th>操作</th></tr>
            </thead>
            <tbody id="messageBody">
              <tr v-for="m in messageData" :key="m.id">
                <td>
                  <div><b v-if="m.isRead !== 1">{{ m.title }}</b><template v-else>{{ m.title }}</template></div>
                  <div class="muted message-biz">{{ m.bizTypeLabel || '系统' }}<span v-if="m.bizName"> · {{ m.bizName }}</span></div>
                </td>
                <td>{{ m.senderName }}</td>
                <td>{{ m.createTime }}</td>
                <td><span v-if="m.isRead === 1" class="tag">已读</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">未读</span></td>
                <td><button class="btn" @click="readMessage(m.id)">已读</button> <button class="btn" @click="removeMessage(m.id)">删除</button> <button class="btn" @click="viewMessage(m.id)">查看</button></td>
              </tr>
              <tr v-if="messagesLoaded && messageData.length === 0"><td colspan="5" class="muted">暂无消息</td></tr>
            </tbody>
          </table>
        </div>
        <p class="notice" id="messageTip" hidden></p>
      </div>

      <div class="card" id="messageDetail" ref="detailEl" v-show="messageDetail.visible">
        <h2 id="detailTitle">{{ messageDetail.title }}</h2>
        <p class="muted" id="detailMeta">{{ messageDetail.meta }}</p>
        <div id="detailContent" style="white-space:pre-wrap;line-height:1.7;">{{ messageDetail.content }}</div>
        <div style="margin-top:12px;">
          <button class="btn" @click="closeMessageDetail">关闭</button>
        </div>
      </div>
    </div>

    <div id="todoPanel" v-show="activeTab === 'todo'">
      <div class="card">
        <h2>我的待办</h2>
        <p class="muted" id="todoStats">{{ todoStats }}</p>
        <div class="grid">
          <div class="form-row">
            <label>标题</label>
            <input class="input" id="todoTitle" type="text" maxlength="100" placeholder="要做什么" v-model="todoTitle">
          </div>
          <div class="form-row">
            <label>截止时间（可选）</label>
            <input class="input" id="todoDeadline" type="datetime-local" v-model="todoDeadline">
          </div>
          <div class="form-row">
            <label>内容</label>
            <textarea class="input" id="todoContent" maxlength="500" placeholder="备注" v-model="todoContent"></textarea>
          </div>
        </div>
        <button class="btn btn-primary" @click="addTodo">添加待办</button>
        <div class="table-wrap" style="margin-top:12px;">
          <table class="table">
            <thead>
            <tr><th>标题</th><th>截止时间</th><th>状态</th><th>操作</th></tr>
            </thead>
            <tbody id="todoBody">
              <tr v-for="t in todoList" :key="t.id">
                <td><s v-if="t.status === 1">{{ t.title }}</s><b v-else>{{ t.title }}</b></td>
                <td><span :class="{ 'overdue-text': isOverdue(t) }">{{ t.deadline || '' }}</span></td>
                <td>
                  <span v-if="t.status === 1" class="tag">已完成</span>
                  <span v-else-if="isOverdue(t)" class="tag" style="color:#a33;background:#fff0f0;">已逾期</span>
                  <span v-else class="tag" style="color:#a33;background:#fff0f0;">未完成</span>
                </td>
                <td><button class="btn" @click="toggleTodo(t.id, t.status)">{{ t.status === 1 ? '标记未完成' : '标记完成' }}</button> <button class="btn" @click="removeTodo(t.id)">删除</button></td>
              </tr>
              <tr v-if="todosLoaded && todoList.length === 0"><td colspan="4" class="muted">暂无待办</td></tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>

    <div id="sendPanel" v-show="activeTab === 'send'">
      <div class="card">
        <h2>发送站内消息（老师）</h2>
        <div class="form-grid">
          <div class="form-row">
            <label>消息模板</label>
            <select class="input" id="sendTemplate" v-model="sendTemplateId" @change="onTemplateChange">
              <option value="">不使用模板</option>
              <option v-for="t in enabledTemplates" :key="t.id" :value="t.id">{{ t.name }}（{{ t.bizTypeLabel || t.bizType }}）</option>
            </select>
          </div>
          <div class="form-row">
            <label>业务类型</label>
            <select class="input" id="sendBizType" v-model="sendBizType">
              <option v-for="item in categoryOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </div>
          <div class="form-row">
            <label>业务名称</label>
            <input class="input" id="sendBizName" type="text" maxlength="50" :placeholder="'例如：' + sendBizLabel + '相关事项'" v-model="sendBizName">
          </div>
          <div class="form-row">
            <label>关联业务（可选）</label>
            <div class="link-row">
              <select class="input" id="sendLinkType" v-model="sendLinkType">
                <option value="">不关联</option>
                <option v-for="item in linkTypeOptions" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
              <input class="input" id="sendLinkId" type="number" min="1" placeholder="业务 ID" v-model="sendLinkId">
            </div>
          </div>
        </div>
        <p class="muted">选择模板后自动带入标题与正文，可直接修改。模板变量：{bizName} 业务名称、{receiverName} 接收人姓名。</p>
        <div class="form-row">
          <label>标题</label>
          <input class="input" id="sendTitle" type="text" maxlength="150" v-model="sendTitle">
        </div>
        <div class="form-row">
          <label>内容</label>
          <textarea class="input" id="sendContent" maxlength="2000" v-model="sendContent"></textarea>
        </div>
        <div class="form-row">
          <label><input type="checkbox" id="sendAll" v-model="sendAll"> 发送给全体学生</label>
        </div>
        <div v-show="!sendAll" id="receiverRow">
          <div class="form-row">
            <label>接收人账号（逗号或换行分隔，填 all 表示全体学生）</label>
            <textarea class="input" id="sendUsernames" placeholder="例如：stu01, stu02 或 all" v-model="sendUsernames" @input="onUsernamesInput"></textarea>
          </div>
          <div class="parse-row">
            <button class="btn" :disabled="parsing" @click="parseReceivers">{{ parsing ? '解析中…' : '解析名单' }}</button>
            <span class="muted" id="parseTip">{{ parseTip }}</span>
          </div>
          <div class="matched-box" v-if="matchedReceivers.length">
            <span class="muted">已匹配 {{ matchedReceivers.length }} 人：</span>
            <span class="chip" v-for="r in matchedReceivers" :key="r.id">{{ r.name || r.realName || r.username }}<button type="button" class="chip-x" title="移除" @click="removeMatched(r.id)">×</button></span>
          </div>
          <p class="notice notice-error" v-if="unmatchedReceivers.length">未匹配账号：{{ unmatchedReceivers.join('、') }}</p>
          <div class="form-row">
            <label>接收人用户 ID（可选，逗号分隔；与解析结果合并）</label>
            <input class="input" id="sendIds" type="text" placeholder="例如：2,3,4" v-model="sendIds">
          </div>
        </div>
        <div class="form-actions">
          <button class="btn btn-primary" :disabled="sending" @click="sendMessage">{{ sending ? '发送中…' : '发送' }}</button>
          <button class="btn" @click="previewSend">预览</button>
        </div>
        <div class="preview-box" v-if="sendPreview.visible">
          <div class="preview-head">
            <span class="tag">消息预览</span>
            <button class="btn btn-small" @click="sendPreview.visible = false">关闭预览</button>
          </div>
          <h3>{{ sendPreview.title }}</h3>
          <div class="preview-content">{{ sendPreview.content }}</div>
        </div>
        <p class="notice" id="sendTip" :hidden="!sendTipVisible">{{ sendTip }}</p>
      </div>
    </div>

    <MessageLedger v-if="isTeacher && activeTab === 'ledger'" />
    <MessageTemplates v-if="isTeacher && activeTab === 'templates'" @changed="loadTemplates" />
    <NoticeManager v-if="isTeacher && activeTab === 'notices'" />
  </div>
</template>

<style scoped>
.tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}
.table-wrap {
  overflow-x: auto;
}
.message-biz {
  margin-top: 3px;
  font-size: 12px;
}
.overdue-text {
  color: #a33;
  font-weight: bold;
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 14px;
}
.link-row {
  display: flex;
  gap: 8px;
}
.link-row .input:first-child {
  flex: 1 1 55%;
}
.link-row .input:last-child {
  flex: 1 1 45%;
}
.parse-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}
.matched-box {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
  line-height: 1.8;
}
.chip {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 4px 2px 8px;
  background: #e8f0fe;
  color: #1a4f9c;
  border-radius: 12px;
  font-size: 12px;
}
.chip-x {
  border: none;
  background: transparent;
  color: #1a4f9c;
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
  padding: 0 4px;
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
  padding: 12px 14px;
  margin-top: 12px;
}
.preview-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 8px;
}
.preview-box h3 {
  margin: 0 0 8px;
  font-size: 15px;
}
.preview-content {
  white-space: pre-wrap;
  line-height: 1.7;
}
.btn-small {
  padding: 4px 8px;
  font-size: 12px;
}
@media (max-width: 760px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
  .link-row {
    flex-direction: column;
  }
}
</style>
