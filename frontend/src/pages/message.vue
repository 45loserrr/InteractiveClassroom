<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const user = getLoginUser()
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

function showTab(name) {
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
  messageDetail.meta = '发送人：' + msg.senderName + '　时间：' + msg.createTime
  messageDetail.content = msg.content
  messageDetail.visible = true
  await nextTick()
  detailEl.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function closeMessageDetail() {
  messageDetail.visible = false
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
    todoStats.value = '共 ' + d.total + ' 条，已完成 ' + d.done + ' 条，未完成 ' + d.undone + ' 条。'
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

async function sendMessage() {
  const title = sendTitle.value.trim()
  const content = sendContent.value.trim()
  if (!title || !content) {
    alert('标题和内容都要填')
    return
  }
  const body = { title: title, content: content }
  if (sendAll.value) {
    body.toAllStudents = true
  } else {
    const ids = sendIds.value.split(',').map((s) => Number(s.trim())).filter(Boolean)
    if (!ids.length) {
      alert('请填接收人 ID')
      return
    }
    body.receiverIds = ids
  }
  let res
  try {
    res = await post('/api/message/send', body)
  } catch {
    return
  }
  if (res.code !== 200) return
  sendTip.value = res.msg || '发送成功'
  sendTipVisible.value = true
  sendTitle.value = ''
  sendContent.value = ''
  sendIds.value = ''
}

onMounted(() => {
  loadMessages()
  loadTodos()
})
</script>

<template>
  <div class="container">
    <h1 class="page-title">消息与待办</h1>

    <div style="margin-bottom:14px;">
      <button class="btn" id="tabMessage" :class="{ 'btn-primary': activeTab === 'message' }" @click="showTab('message')">我的消息</button> <button class="btn" id="tabTodo" :class="{ 'btn-primary': activeTab === 'todo' }" @click="showTab('todo')">我的待办</button> <button class="btn" id="tabSend" :class="{ 'btn-primary': activeTab === 'send' }" :hidden="user.role !== 'teacher'" @click="showTab('send')">发送消息</button>
    </div>

    <div id="messagePanel" v-show="activeTab === 'message'">
      <div class="card">
        <h2>我的消息 <span id="unreadBadge" class="tag">{{ unreadBadge }}</span></h2>
        <div style="margin-bottom:10px;">
          <button class="btn" @click="readAll">全部标为已读</button>
        </div>
        <table class="table">
          <thead>
          <tr><th>标题</th><th>发送人</th><th>时间</th><th>状态</th><th>操作</th></tr>
          </thead>
          <tbody id="messageBody">
            <tr v-for="m in messageData" :key="m.id">
              <td><b v-if="m.isRead !== 1">{{ m.title }}</b><template v-else>{{ m.title }}</template></td>
              <td>{{ m.senderName }}</td>
              <td>{{ m.createTime }}</td>
              <td><span v-if="m.isRead === 1" class="tag">已读</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">未读</span></td>
              <td><button class="btn" @click="readMessage(m.id)">已读</button> <button class="btn" @click="removeMessage(m.id)">删除</button> <button class="btn" @click="viewMessage(m.id)">查看</button></td>
            </tr>
            <tr v-if="messagesLoaded && messageData.length === 0"><td colspan="5" class="muted">暂无消息</td></tr>
          </tbody>
        </table>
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
        <table class="table" style="margin-top:12px;">
          <thead>
          <tr><th>标题</th><th>截止时间</th><th>状态</th><th>操作</th></tr>
          </thead>
          <tbody id="todoBody">
            <tr v-for="t in todoList" :key="t.id">
              <td><s v-if="t.status === 1">{{ t.title }}</s><b v-else>{{ t.title }}</b></td>
              <td>{{ t.deadline || '' }}</td>
              <td><span v-if="t.status === 1" class="tag">已完成</span><span v-else class="tag" style="color:#a33;background:#fff0f0;">未完成</span></td>
              <td><button class="btn" @click="toggleTodo(t.id, t.status)">{{ t.status === 1 ? '标记未完成' : '标记完成' }}</button> <button class="btn" @click="removeTodo(t.id)">删除</button></td>
            </tr>
            <tr v-if="todosLoaded && todoList.length === 0"><td colspan="4" class="muted">暂无待办</td></tr>
          </tbody>
        </table>
      </div>
    </div>

    <div id="sendPanel" v-show="activeTab === 'send'">
      <div class="card">
        <h2>发送站内消息（老师）</h2>
        <div class="form-row">
          <label>标题</label>
          <input class="input" id="sendTitle" type="text" maxlength="100" v-model="sendTitle">
        </div>
        <div class="form-row">
          <label>内容</label>
          <textarea class="input" id="sendContent" maxlength="2000" v-model="sendContent"></textarea>
        </div>
        <div class="form-row">
          <label><input type="checkbox" id="sendAll" v-model="sendAll"> 发送给全体学生</label>
        </div>
        <div class="form-row" id="receiverRow" :style="{ display: sendAll ? 'none' : '' }">
          <label>接收人用户 ID（逗号分隔）</label>
          <input class="input" id="sendIds" type="text" placeholder="例如：2,3,4" v-model="sendIds">
        </div>
        <button class="btn btn-primary" @click="sendMessage">发送</button>
        <p class="notice" id="sendTip" :hidden="!sendTipVisible">{{ sendTip }}</p>
      </div>
    </div>
  </div>
</template>
