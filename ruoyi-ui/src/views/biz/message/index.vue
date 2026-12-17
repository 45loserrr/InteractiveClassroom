<template>
  <div class="app-container biz-page">
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">消息与待办</span>
            <span class="hero-sub">模块 35 · 站内消息与待办中心</span>
          </div>
          <div class="hero-actions">
            <div class="hero-stat">
              <span class="hero-stat-label">未读消息</span>
              <span class="hero-stat-num" :class="{ 'is-zero': unreadCount === 0 }">{{ unreadCount }}</span>
              <span class="hero-stat-unit">条</span>
            </div>
            <div class="hero-stat">
              <span class="hero-stat-label">未完成待办</span>
              <span class="hero-stat-num" :class="{ 'is-zero': todoStats.undone === 0 }">{{ todoStats.undone }}</span>
              <span class="hero-stat-unit">条</span>
            </div>
            <el-button icon="Refresh" :loading="refreshing" @click="refreshAll">刷新</el-button>
          </div>
        </div>
      </template>

      <el-tabs v-model="activeTab" class="biz-tabs" @tab-change="onTabChange">
        <!-- ============================ 我的消息 ============================ -->
        <el-tab-pane name="message">
          <template #label>
            <span class="tab-label">
              我的消息
              <span v-if="unreadCount > 0" class="tab-count is-unread">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
            </span>
          </template>
          <div class="pane">
            <div class="list-toolbar">
              <div class="toolbar-left">
                <el-input
                  v-model="msgQuery.keyword"
                  placeholder="搜索标题 / 内容 / 发送人"
                  clearable
                  style="width: 248px"
                />
                <el-select v-model="msgQuery.readState" placeholder="全部状态" clearable style="width: 130px">
                  <el-option label="未读" value="unread" />
                  <el-option label="已读" value="read" />
                </el-select>
                <el-button v-if="msgQuery.keyword || msgQuery.readState" link type="primary" @click="resetMsgQuery">
                  重置筛选
                </el-button>
              </div>
              <div class="toolbar-right">
                <el-button
                  type="primary"
                  plain
                  icon="Check"
                  :loading="readingAll"
                  :disabled="unreadCount === 0 || msgLoading"
                  @click="markAllRead"
                >
                  全部标为已读
                </el-button>
              </div>
            </div>

            <div class="list-summary">
              <span>共 {{ messages.length }} 条消息</span>
              <span class="summary-dot">·</span>
              <span>未读 <b class="text-danger">{{ unreadCount }}</b> 条</span>
              <span v-if="filteredMessages.length !== messages.length" class="summary-filter">
                （当前筛选命中 {{ filteredMessages.length }} 条）
              </span>
            </div>

            <el-table
              v-loading="msgLoading"
              :data="pagedMessages"
              border
              stripe
              row-key="id"
              :empty-text="msgEmptyText"
            >
              <el-table-column label="状态" width="82" align="center">
                <template #default="scope">
                  <span class="read-state" :class="msgIsUnread(scope.row) ? 'is-unread' : 'is-read'">
                    <span class="read-dot"></span>{{ msgIsUnread(scope.row) ? '未读' : '已读' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="标题" min-width="240">
                <template #default="scope">
                  <span
                    class="msg-title"
                    :class="{ 'is-unread': msgIsUnread(scope.row) }"
                    @click="viewMessage(scope.row)"
                  >{{ scope.row.title || '（无标题）' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="发送人" width="116">
                <template #default="scope">{{ scope.row.senderName || '系统' }}</template>
              </el-table-column>
              <el-table-column label="发送时间" width="174">
                <template #default="scope">{{ scope.row.createTime || '—' }}</template>
              </el-table-column>
              <el-table-column label="操作" width="250" fixed="right">
                <template #default="scope">
                  <el-button link type="primary" icon="View" @click="viewMessage(scope.row)">查看</el-button>
                  <el-button
                    v-if="msgIsUnread(scope.row)"
                    link
                    type="primary"
                    icon="Check"
                    :loading="msgActingId === scope.row.id"
                    :disabled="msgActingId === scope.row.id"
                    @click="markRead(scope.row)"
                  >标为已读</el-button>
                  <el-button
                    link
                    type="danger"
                    icon="Delete"
                    :disabled="msgActingId === scope.row.id"
                    @click="removeMessage(scope.row)"
                  >删除</el-button>
                </template>
              </el-table-column>
            </el-table>

            <div class="pager-line">
              <el-pagination
                v-model:current-page="msgPage"
                v-model:page-size="msgPageSize"
                :page-sizes="[8, 10, 20]"
                :total="filteredMessages.length"
                layout="total, sizes, prev, pager, next"
                background
                @size-change="msgPage = 1"
              />
            </div>
          </div>
        </el-tab-pane>

        <!-- ============================ 我的待办 ============================ -->
        <el-tab-pane name="todo" lazy>
          <template #label>
            <span class="tab-label">
              我的待办
              <span v-if="todoStats.undone > 0" class="tab-count">{{ todoStats.undone }}</span>
            </span>
          </template>
          <div class="pane">
            <div class="todo-stats">
              <div class="todo-stat">
                <div class="todo-stat-label">全部待办</div>
                <div class="todo-stat-value">{{ todoStats.total }}<small> 条</small></div>
              </div>
              <div class="todo-stat is-undone">
                <div class="todo-stat-label">未完成</div>
                <div class="todo-stat-value">{{ todoStats.undone }}<small> 条</small></div>
              </div>
              <div class="todo-stat is-done">
                <div class="todo-stat-label">已完成</div>
                <div class="todo-stat-value">{{ todoStats.done }}<small> 条</small></div>
              </div>
              <div class="todo-progress">
                <div class="todo-progress-head">
                  <span>完成率</span>
                  <b>{{ todoDoneRate }}%</b>
                </div>
                <el-progress
                  :percentage="todoDoneRate"
                  :stroke-width="10"
                  :show-text="false"
                  :color="todoStats.total > 0 && todoDoneRate === 100 ? '#67c23a' : '#1677ff'"
                />
                <div class="todo-progress-sub">已完成 {{ todoStats.done }} / 共 {{ todoStats.total }} 条</div>
              </div>
            </div>

            <div class="todo-add">
              <div class="todo-add-head">
                <span class="section-title">新增待办</span>
                <span class="section-sub">只属于当前登录账号；标题必填，截止时间与内容可选</span>
              </div>
              <el-form :model="todoForm" label-width="80px" class="todo-form" @submit.prevent>
                <el-row :gutter="14">
                  <el-col :xs="24" :sm="12">
                    <el-form-item label="标题">
                      <el-input
                        v-model="todoForm.title"
                        placeholder="要做什么（必填，最多 100 字）"
                        maxlength="100"
                        show-word-limit
                        @keyup.enter="addTodo"
                      />
                    </el-form-item>
                  </el-col>
                  <el-col :xs="24" :sm="12">
                    <el-form-item label="截止时间">
                      <el-date-picker
                        v-model="todoForm.deadline"
                        type="datetime"
                        format="YYYY-MM-DD HH:mm"
                        value-format="YYYY-MM-DD HH:mm:ss"
                        placeholder="可选，不填表示无截止时间"
                        style="width: 100%"
                      />
                    </el-form-item>
                  </el-col>
                </el-row>
                <el-form-item label="内容">
                  <el-input
                    v-model="todoForm.content"
                    type="textarea"
                    :rows="2"
                    maxlength="500"
                    show-word-limit
                    resize="none"
                    placeholder="备注（可选，最多 500 字）"
                  />
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" icon="Plus" :loading="todoSaving" @click="addTodo">添加待办</el-button>
                  <el-button icon="RefreshLeft" :disabled="todoSaving" @click="resetTodoForm">清空</el-button>
                  <span class="field-tip">添加后会出现在「未完成」列表顶部，完成后可随时改回未完成。</span>
                </el-form-item>
              </el-form>
            </div>

            <div class="list-toolbar">
              <div class="toolbar-left">
                <el-radio-group v-model="todoQuery.status" @change="todoPage = 1">
                  <el-radio-button value="all">全部</el-radio-button>
                  <el-radio-button value="undone">未完成</el-radio-button>
                  <el-radio-button value="done">已完成</el-radio-button>
                </el-radio-group>
                <span class="toolbar-tip">未完成优先，同状态按新建倒序</span>
              </div>
              <div class="toolbar-right">
                <el-button icon="Refresh" :loading="todoLoading" @click="loadTodos">刷新待办</el-button>
              </div>
            </div>

            <el-table
              v-loading="todoLoading"
              :data="pagedTodos"
              border
              stripe
              row-key="id"
              :empty-text="todoEmptyText"
            >
              <el-table-column label="状态" width="92" align="center">
                <template #default="scope">
                  <el-tag :type="Number(scope.row.status) === 1 ? 'success' : 'warning'" effect="light" round>
                    {{ Number(scope.row.status) === 1 ? '已完成' : '未完成' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="标题" min-width="190">
                <template #default="scope">
                  <span class="todo-title" :class="{ 'is-done': Number(scope.row.status) === 1 }">
                    {{ scope.row.title || '（无标题）' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="内容" min-width="200">
                <template #default="scope">
                  <span v-if="scope.row.content" class="todo-content">{{ scope.row.content }}</span>
                  <span v-else class="muted-text">—</span>
                </template>
              </el-table-column>
              <el-table-column label="截止时间" width="172">
                <template #default="scope">
                  <template v-if="scope.row.deadline">
                    <div
                      class="deadline-text"
                      :class="{ 'is-overdue': Number(scope.row.status) !== 1 && isTodoOverdue(scope.row) }"
                    >{{ scope.row.deadline }}</div>
                    <el-tag
                      v-if="Number(scope.row.status) !== 1 && isTodoOverdue(scope.row)"
                      size="small"
                      type="danger"
                      effect="light"
                      class="deadline-tag"
                    >已逾期</el-tag>
                  </template>
                  <span v-else class="muted-text">未设置</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="262" fixed="right">
                <template #default="scope">
                  <el-button
                    v-if="Number(scope.row.status) === 1"
                    link
                    type="warning"
                    icon="RefreshLeft"
                    :loading="todoActingId === scope.row.id"
                    :disabled="todoActingId === scope.row.id"
                    @click="toggleTodo(scope.row)"
                  >标为未完成</el-button>
                  <el-button
                    v-else
                    link
                    type="success"
                    icon="Check"
                    :loading="todoActingId === scope.row.id"
                    :disabled="todoActingId === scope.row.id"
                    @click="toggleTodo(scope.row)"
                  >标为完成</el-button>
                  <el-button
                    link
                    type="primary"
                    icon="Edit"
                    :disabled="todoActingId === scope.row.id"
                    @click="openTodoEdit(scope.row)"
                  >编辑</el-button>
                  <el-button
                    link
                    type="danger"
                    icon="Delete"
                    :disabled="todoActingId === scope.row.id"
                    @click="removeTodo(scope.row)"
                  >删除</el-button>
                </template>
              </el-table-column>
            </el-table>

            <div class="pager-line">
              <el-pagination
                v-model:current-page="todoPage"
                v-model:page-size="todoPageSize"
                :page-sizes="[5, 10, 20]"
                :total="filteredTodos.length"
                layout="total, sizes, prev, pager, next"
                background
                @size-change="todoPage = 1"
              />
            </div>
          </div>
        </el-tab-pane>

        <!-- ============================ 发送消息（教师） ============================ -->
        <el-tab-pane v-if="canSend" name="send" lazy>
          <template #label>
            <span class="tab-label">发送消息</span>
          </template>
          <div class="pane">
            <div class="send-intro">
              <div>
                <span class="section-title">发送站内消息</span>
                <span class="section-sub">教师端 · 可发送给全体学生或指定学生</span>
              </div>
              <el-tag type="success" effect="light" round>教师专属</el-tag>
            </div>
            <el-alert
              v-if="sendResult"
              type="success"
              :title="sendResult"
              show-icon
              class="mb10"
              @close="sendResult = ''"
            />
            <el-form :model="sendForm" label-width="100px" class="send-form" @submit.prevent>
              <el-form-item label="消息标题" required>
                <el-input
                  v-model="sendForm.title"
                  placeholder="请输入消息标题"
                  maxlength="100"
                  show-word-limit
                  style="max-width: 660px"
                  @input="sendResult = ''"
                />
              </el-form-item>
              <el-form-item label="消息内容" required>
                <el-input
                  v-model="sendForm.content"
                  type="textarea"
                  :rows="5"
                  maxlength="2000"
                  show-word-limit
                  placeholder="请输入消息内容，接收人将在「我的消息」中看到"
                  style="max-width: 660px"
                  @input="sendResult = ''"
                />
              </el-form-item>
              <el-form-item label="接收对象" required>
                <el-radio-group v-model="sendForm.toAll" @change="onSendScopeChange">
                  <el-radio :value="true">全体学生</el-radio>
                  <el-radio :value="false">指定学生</el-radio>
                </el-radio-group>
                <span class="field-tip">
                  {{ sendForm.toAll ? '由后端按「学生」角色投递给全部启用学生' : '从课堂点名册勾选，或手动填写学生用户 ID' }}
                </span>
              </el-form-item>
              <template v-if="!sendForm.toAll">
                <el-form-item label="来源课堂">
                  <el-select
                    v-model="sendForm.classroomId"
                    placeholder="选择课堂以加载点名册"
                    style="width: 340px"
                    :loading="sendClassesLoading"
                    @change="loadSendRoster"
                  >
                    <el-option
                      v-for="c in sendClasses"
                      :key="c.id"
                      :label="c.name + '（' + (c.memberCount || 0) + ' 人）'"
                      :value="c.id"
                    />
                  </el-select>
                  <span class="field-tip">仅用于筛选学生，不会改变当前课堂</span>
                </el-form-item>
                <el-form-item label="选择学生">
                  <el-select
                    v-model="sendForm.receiverIds"
                    multiple
                    filterable
                    collapse-tags
                    collapse-tags-tooltip
                    :loading="sendRosterLoading"
                    placeholder="从点名册选择一名或多名学生"
                    style="width: 100%; max-width: 660px"
                    :no-data-text="sendRosterLoading ? '加载中…' : '该课堂点名册暂无学生，可在下方手动填写用户 ID'"
                    @change="sendResult = ''"
                  >
                    <el-option
                      v-for="s in sendRoster"
                      :key="s.userId"
                      :label="studentLabel(s)"
                      :value="s.userId"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="手动用户 ID">
                  <el-input
                    v-model="sendForm.manualIds"
                    placeholder="可选，逗号分隔，例如：2,3（用于点名册之外的接收人）"
                    maxlength="200"
                    style="max-width: 660px"
                    @input="sendResult = ''"
                  />
                </el-form-item>
              </template>
              <el-form-item>
                <el-button type="primary" icon="Promotion" :loading="sending" @click="sendMessage">发送消息</el-button>
                <el-button icon="RefreshLeft" :disabled="sending" @click="resetSendForm">清空</el-button>
                <span class="field-tip">发送后不可撤回，请确认接收对象与消息内容。</span>
              </el-form-item>
            </el-form>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 消息详情 -->
    <el-dialog
      v-model="msgDetailOpen"
      title="消息详情"
      width="640px"
      append-to-body
      @closed="onDetailClosed"
    >
      <template v-if="msgDetail">
        <div class="msg-detail-head">
          <div class="msg-detail-title">{{ msgDetail.title || '（无标题）' }}</div>
          <el-tag :type="msgIsUnread(msgDetail) ? 'danger' : 'info'" effect="light" round>
            {{ msgIsUnread(msgDetail) ? '未读' : '已读' }}
          </el-tag>
        </div>
        <div class="msg-detail-meta">
          <span>发送人：{{ msgDetail.senderName || '系统' }}</span>
          <span>发送时间：{{ msgDetail.createTime || '—' }}</span>
        </div>
        <div class="msg-detail-content">{{ msgDetail.content || '（无正文）' }}</div>
      </template>
      <template #footer>
        <el-button @click="msgDetailOpen = false">关闭</el-button>
        <el-button
          v-if="msgDetail && msgIsUnread(msgDetail)"
          type="primary"
          icon="Check"
          :loading="msgActingId === msgDetail.id"
          @click="markRead(msgDetail)"
        >标为已读</el-button>
      </template>
    </el-dialog>

    <!-- 编辑待办 -->
    <el-dialog v-model="todoEditOpen" title="编辑待办" width="580px" append-to-body>
      <el-form :model="todoEditForm" label-width="86px" @submit.prevent>
        <el-form-item label="标题" required>
          <el-input
            v-model="todoEditForm.title"
            placeholder="要做什么"
            maxlength="100"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker
            v-model="todoEditForm.deadline"
            type="datetime"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="不填表示无截止时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="内容">
          <el-input
            v-model="todoEditForm.content"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            resize="none"
            placeholder="备注（可选，最多 500 字）"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="todoEditForm.status">
            <el-radio :value="0">未完成</el-radio>
            <el-radio :value="1">已完成</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="todoEditOpen = false">取消</el-button>
        <el-button type="primary" :loading="todoEditSaving" @click="saveTodoEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { bizDel, bizGet, bizPost, bizPut, getClassroomId } from '@/utils/biz'
import useUserStore from '@/store/modules/user'

const userStore = useUserStore()
/** 教师端发送入口：管理员 / teacher 角色可见（学生角色访问同一地址时不显示发送页签） */
const canSend = computed(() => {
  const roles = userStore.roles || []
  const permissions = userStore.permissions || []
  return roles.includes('admin') || roles.includes('teacher') || permissions.includes('*:*:*')
})

const activeTab = ref('message')

function clip(text, len = 32) {
  const s = String(text == null ? '' : text)
  return s.length > len ? s.slice(0, len) + '…' : s
}

/* ============================== 我的消息 ============================== */

const messages = ref([])
const unreadCount = ref(0)
const msgLoading = ref(false)
const readingAll = ref(false)
const msgActingId = ref(null)
const msgQuery = reactive({ keyword: '', readState: '' })
const msgPage = ref(1)
const msgPageSize = ref(8)
const msgDetailOpen = ref(false)
const msgDetail = ref(null)

/** 后端 isRead：0 未读、1 已读（旧 JS 变量名 unread 容易误解，这里按真实语义处理） */
function msgIsUnread(m) {
  return Number(m && m.isRead) !== 1
}

const filteredMessages = computed(() => {
  const kw = msgQuery.keyword.trim().toLowerCase()
  return messages.value.filter(m => {
    if (msgQuery.readState === 'unread' && !msgIsUnread(m)) return false
    if (msgQuery.readState === 'read' && msgIsUnread(m)) return false
    if (!kw) return true
    return [m.title, m.content, m.senderName].some(v => String(v == null ? '' : v).toLowerCase().includes(kw))
  })
})
const pagedMessages = computed(() => {
  const start = (msgPage.value - 1) * msgPageSize.value
  return filteredMessages.value.slice(start, start + msgPageSize.value)
})
const msgEmptyText = computed(() => {
  if (msgLoading.value) return '加载中…'
  if (!messages.value.length) return '暂无消息'
  return '没有符合筛选条件的消息'
})

watch([() => msgQuery.keyword, () => msgQuery.readState, msgPageSize], () => {
  msgPage.value = 1
})
watch(() => filteredMessages.value.length, len => {
  const maxPage = Math.max(1, Math.ceil(len / msgPageSize.value))
  if (msgPage.value > maxPage) msgPage.value = maxPage
})

function syncMsgDetail() {
  if (!msgDetail.value) return
  const fresh = messages.value.find(m => m.id === msgDetail.value.id)
  if (fresh) {
    msgDetail.value = { ...fresh }
  } else if (msgDetailOpen.value) {
    msgDetailOpen.value = false
    msgDetail.value = null
  }
}

async function loadUnread() {
  try {
    const res = await bizGet('message/unread')
    if (res && res.code === 200) unreadCount.value = Number(res.data || 0)
  } catch (e) {
    // 请求拦截器已提示
  }
}

async function loadMessages() {
  msgLoading.value = true
  try {
    const res = await bizGet('message/my')
    if (res && res.code === 200) {
      messages.value = res.data || []
      syncMsgDetail()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    msgLoading.value = false
  }
  await loadUnread()
}

function resetMsgQuery() {
  msgQuery.keyword = ''
  msgQuery.readState = ''
}

function viewMessage(row) {
  msgDetail.value = { ...row }
  msgDetailOpen.value = true
}

function onDetailClosed() {
  msgDetail.value = null
}

async function markRead(row) {
  if (!row || msgActingId.value != null) return
  msgActingId.value = row.id
  try {
    const res = await bizPut('message/' + row.id + '/read')
    if (res && res.code === 200) {
      ElMessage.success('已标为已读')
      await loadMessages()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    msgActingId.value = null
  }
}

async function markAllRead() {
  if (readingAll.value || msgLoading.value) return
  if (unreadCount.value === 0) {
    ElMessage.info('当前没有未读消息')
    return
  }
  readingAll.value = true
  try {
    const res = await bizPut('message/readAll')
    if (res && res.code === 200) {
      ElMessage.success('全部消息已标为已读')
      await loadMessages()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    readingAll.value = false
  }
}

async function removeMessage(row) {
  try {
    await ElMessageBox.confirm(
      '确定删除消息「' + clip(row.title, 36) + '」吗？删除后不可恢复。',
      '删除消息确认',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  msgActingId.value = row.id
  try {
    const res = await bizDel('message/' + row.id)
    if (res && res.code === 200) {
      ElMessage.success('消息已删除')
      await loadMessages()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    msgActingId.value = null
  }
}

/* ============================== 我的待办 ============================== */

const todos = ref([])
const todoLoading = ref(false)
const todoSaving = ref(false)
const todoActingId = ref(null)
const todoStats = reactive({ total: 0, done: 0, undone: 0 })
const todoQuery = reactive({ status: 'all' })
const todoPage = ref(1)
const todoPageSize = ref(5)
const todoForm = reactive({ title: '', content: '', deadline: '' })
const todoEditOpen = ref(false)
const todoEditSaving = ref(false)
const todoEditForm = reactive({ id: null, title: '', content: '', deadline: '', status: 0 })

const todoDoneRate = computed(() => {
  return todoStats.total > 0 ? Math.round((todoStats.done * 100) / todoStats.total) : 0
})
const filteredTodos = computed(() => {
  if (todoQuery.status === 'undone') return todos.value.filter(t => Number(t.status) !== 1)
  if (todoQuery.status === 'done') return todos.value.filter(t => Number(t.status) === 1)
  return todos.value
})
const pagedTodos = computed(() => {
  const start = (todoPage.value - 1) * todoPageSize.value
  return filteredTodos.value.slice(start, start + todoPageSize.value)
})
const todoEmptyText = computed(() => {
  if (todoLoading.value) return '加载中…'
  if (!todos.value.length) return '还没有待办，先在上方添加一条吧'
  return '当前筛选条件下暂无待办'
})

watch([() => todoQuery.status, todoPageSize], () => {
  todoPage.value = 1
})
watch(() => filteredTodos.value.length, len => {
  const maxPage = Math.max(1, Math.ceil(len / todoPageSize.value))
  if (todoPage.value > maxPage) todoPage.value = maxPage
})

function isTodoOverdue(row) {
  if (!row || !row.deadline) return false
  const t = new Date(String(row.deadline).replace(' ', 'T')).getTime()
  return Number.isFinite(t) && t < Date.now()
}

function applyLocalStats() {
  const total = todos.value.length
  const done = todos.value.filter(t => Number(t.status) === 1).length
  todoStats.total = total
  todoStats.done = done
  todoStats.undone = total - done
}

async function loadTodos() {
  todoLoading.value = true
  try {
    const [listRes, statsRes] = await Promise.allSettled([bizGet('todo/my'), bizGet('todo/stats')])
    if (listRes.status === 'fulfilled' && listRes.value && listRes.value.code === 200) {
      todos.value = listRes.value.data || []
    }
    if (statsRes.status === 'fulfilled' && statsRes.value && statsRes.value.code === 200 && statsRes.value.data) {
      const d = statsRes.value.data
      todoStats.total = Number(d.total || 0)
      todoStats.done = Number(d.done || 0)
      todoStats.undone = Number(d.undone || 0)
    } else {
      applyLocalStats()
    }
  } finally {
    todoLoading.value = false
  }
}

function resetTodoForm() {
  todoForm.title = ''
  todoForm.content = ''
  todoForm.deadline = ''
}

async function addTodo() {
  if (todoSaving.value) return
  const title = todoForm.title.trim()
  if (!title) {
    ElMessage.warning('待办标题不能为空')
    return
  }
  todoSaving.value = true
  try {
    // 旧 JS：POST { title, content, deadline }，deadline 形如 yyyy-MM-dd HH:mm:ss，可为 null
    const res = await bizPost('todo', {
      title,
      content: todoForm.content.trim(),
      deadline: todoForm.deadline || null
    })
    if (res && res.code === 200) {
      ElMessage.success('待办已添加')
      resetTodoForm()
      todoQuery.status = 'all'
      todoPage.value = 1
      await loadTodos()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    todoSaving.value = false
  }
}

async function toggleTodo(row) {
  if (!row || todoActingId.value != null) return
  const nextStatus = Number(row.status) === 1 ? 0 : 1
  todoActingId.value = row.id
  try {
    // 注意：后端 PUT 会无条件覆盖 content / deadline，所以完成状态切换必须把原字段一并带回
    const res = await bizPut('todo/' + row.id, {
      title: row.title || '',
      content: row.content || '',
      deadline: row.deadline || null,
      status: nextStatus
    })
    if (res && res.code === 200) {
      ElMessage.success(nextStatus === 1 ? '已标记为完成' : '已标记为未完成')
      await loadTodos()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    todoActingId.value = null
  }
}

function openTodoEdit(row) {
  Object.assign(todoEditForm, {
    id: row.id,
    title: row.title || '',
    content: row.content || '',
    deadline: row.deadline || '',
    status: Number(row.status) === 1 ? 1 : 0
  })
  todoEditOpen.value = true
}

async function saveTodoEdit() {
  if (todoEditSaving.value) return
  const title = todoEditForm.title.trim()
  if (!title) {
    ElMessage.warning('待办标题不能为空')
    return
  }
  todoEditSaving.value = true
  try {
    const res = await bizPut('todo/' + todoEditForm.id, {
      title,
      content: todoEditForm.content.trim(),
      deadline: todoEditForm.deadline || null,
      status: Number(todoEditForm.status) === 1 ? 1 : 0
    })
    if (res && res.code === 200) {
      ElMessage.success('待办已保存')
      todoEditOpen.value = false
      await loadTodos()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    todoEditSaving.value = false
  }
}

async function removeTodo(row) {
  try {
    await ElMessageBox.confirm(
      '确定删除待办「' + clip(row.title, 36) + '」吗？删除后不可恢复。',
      '删除待办确认',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  todoActingId.value = row.id
  try {
    const res = await bizDel('todo/' + row.id)
    if (res && res.code === 200) {
      ElMessage.success('待办已删除')
      if (todoEditOpen.value && todoEditForm.id === row.id) todoEditOpen.value = false
      await loadTodos()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    todoActingId.value = null
  }
}

/* ============================== 发送消息 ============================== */

const sendForm = reactive({
  title: '',
  content: '',
  toAll: true,
  classroomId: null,
  receiverIds: [],
  manualIds: ''
})
const sendClasses = ref([])
const sendClassesLoading = ref(false)
const sendRoster = ref([])
const sendRosterLoading = ref(false)
const sending = ref(false)
const sendResult = ref('')

function studentLabel(s) {
  const name = s.realName || s.username || ('学生 ' + s.userId)
  const extra = s.studentNo || s.username || ('ID ' + s.userId)
  return name + '（' + extra + '）'
}

async function loadSendClasses(force = false) {
  if (!force && sendClasses.value.length) return
  sendClassesLoading.value = true
  try {
    const res = await bizGet('classroom/list')
    sendClasses.value = res && res.code === 200 ? (res.data || []) : []
    if (!sendClasses.value.length) {
      sendForm.classroomId = null
      sendRoster.value = []
      return
    }
    const saved = getClassroomId()
    const target =
      sendClasses.value.find(c => c.id === sendForm.classroomId) ||
      sendClasses.value.find(c => c.id === saved) ||
      sendClasses.value[0]
    sendForm.classroomId = target.id
    await loadSendRoster()
  } catch (e) {
    sendClasses.value = []
  } finally {
    sendClassesLoading.value = false
  }
}

async function loadSendRoster() {
  sendForm.receiverIds = []
  if (!sendForm.classroomId) {
    sendRoster.value = []
    return
  }
  sendRosterLoading.value = true
  try {
    // 点名册接口返回课堂成员；仅保留学生角色作为「指定学生」候选
    const res = await bizGet('classroom/' + sendForm.classroomId + '/roster')
    const rows = res && res.code === 200 && res.data ? (res.data.rows || []) : []
    sendRoster.value = rows.filter(r => r && r.userId != null && (!r.role || r.role === 'student'))
  } catch (e) {
    sendRoster.value = []
  } finally {
    sendRosterLoading.value = false
  }
}

function onSendScopeChange() {
  sendResult.value = ''
  if (sendForm.toAll) return
  if (!sendClasses.value.length) {
    loadSendClasses()
  } else if (!sendRoster.value.length && sendForm.classroomId) {
    loadSendRoster()
  }
}

function parseIdList(raw) {
  const tokens = String(raw || '').split(/[,，;；\s]+/).map(s => s.trim()).filter(Boolean)
  const ids = []
  const invalid = []
  for (const t of tokens) {
    if (/^\d+$/.test(t)) {
      const n = Number(t)
      if (n > 0 && !ids.includes(n)) ids.push(n)
    } else {
      invalid.push(t)
    }
  }
  return { ids, invalid }
}

function resetSendForm() {
  sendForm.title = ''
  sendForm.content = ''
  sendForm.toAll = true
  sendForm.receiverIds = []
  sendForm.manualIds = ''
  sendResult.value = ''
}

async function sendMessage() {
  if (sending.value) return
  sendResult.value = ''
  const title = sendForm.title.trim()
  const content = sendForm.content.trim()
  if (!title) {
    ElMessage.warning('请填写消息标题')
    return
  }
  if (!content) {
    ElMessage.warning('请填写消息内容')
    return
  }

  let body
  if (sendForm.toAll) {
    // 旧 JS：{ title, content, toAllStudents: true }
    body = { title, content, toAllStudents: true }
  } else {
    const parsed = parseIdList(sendForm.manualIds)
    if (parsed.invalid.length) {
      ElMessage.warning('手动用户 ID 格式有误：' + parsed.invalid.slice(0, 3).join('、'))
      return
    }
    const ids = []
    for (const raw of [...sendForm.receiverIds, ...parsed.ids]) {
      const n = Number(raw)
      if (Number.isInteger(n) && n > 0 && !ids.includes(n)) ids.push(n)
    }
    if (!ids.length) {
      ElMessage.warning('请至少选择一名学生，或手动填写用户 ID')
      return
    }
    // 旧 JS：{ title, content, receiverIds: [2,3] }
    body = { title, content, receiverIds: ids }
  }

  sending.value = true
  try {
    const res = await bizPost('message/send', body)
    if (res && res.code === 200) {
      const msg = res.msg || '发送成功'
      sendResult.value = msg
      ElMessage.success(msg)
      sendForm.title = ''
      sendForm.content = ''
      sendForm.toAll = true
      sendForm.receiverIds = []
      sendForm.manualIds = ''
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    sending.value = false
  }
}

/* ============================== 公共刷新 / 页签切换 ============================== */

const refreshing = computed(() => msgLoading.value || todoLoading.value)

async function refreshAll() {
  const tasks = [loadMessages(), loadTodos()]
  if (activeTab.value === 'send' && canSend.value && !sendClasses.value.length) tasks.push(loadSendClasses())
  await Promise.all(tasks)
}

function onTabChange(name) {
  if (name === 'message') {
    loadMessages()
  } else if (name === 'todo') {
    loadTodos()
  } else if (name === 'send' && canSend.value) {
    loadSendClasses()
  }
}

onMounted(async () => {
  await Promise.all([loadMessages(), loadTodos()])
})
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.hero-stat { display: flex; align-items: baseline; gap: 4px; padding: 4px 12px; border-radius: 8px; background: #f5f8fc; }
.hero-stat-label { margin-right: 2px; font-size: 12px; color: #7b8798; }
.hero-stat-num { font-size: 20px; font-weight: 700; color: #f56c6c; line-height: 1; }
.hero-stat-num.is-zero { color: #67c23a; }
.hero-stat-unit { font-size: 12px; color: #909399; }
.mb10 { margin-bottom: 10px; }

.biz-tabs :deep(.el-tabs__header) { margin-bottom: 14px; }
.biz-tabs :deep(.el-tabs__item) { font-size: 14px; font-weight: 600; }
.tab-label { display: inline-flex; align-items: center; gap: 6px; }
.tab-count { box-sizing: border-box; min-width: 18px; height: 18px; padding: 0 5px; border-radius: 9px; background: #eef3fb; color: #1677ff; font-size: 12px; font-weight: 600; line-height: 18px; text-align: center; }
.tab-count.is-unread { background: #fef0f0; color: #f56c6c; }
.pane { padding: 2px 2px 0; }

.list-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
.toolbar-left, .toolbar-right { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.toolbar-tip { color: #909399; font-size: 12px; }
.list-summary { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin: 0 0 10px; color: #606266; font-size: 13px; }
.summary-dot { color: #c0c4cc; }
.text-danger { color: #f56c6c; }
.summary-filter { color: #909399; }

.read-state { display: inline-flex; align-items: center; gap: 5px; font-size: 12px; }
.read-dot { display: inline-block; width: 7px; height: 7px; border-radius: 50%; }
.read-state.is-unread { color: #f56c6c; font-weight: 600; }
.read-state.is-unread .read-dot { background: #f56c6c; }
.read-state.is-read { color: #909399; }
.read-state.is-read .read-dot { background: #c0c4cc; }
.msg-title { cursor: pointer; color: #303133; line-height: 1.5; word-break: break-word; }
.msg-title:hover { color: #1677ff; }
.msg-title.is-unread { font-weight: 700; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

/* 待办 */
.todo-stats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)) minmax(230px, 1.6fr); gap: 10px; margin-bottom: 12px; }
.todo-stat { padding: 10px 14px; border: 1px solid #edf0f5; border-radius: 10px; background: #f9fbfd; }
.todo-stat.is-undone { border-color: #fbe8cc; background: #fff9f0; }
.todo-stat.is-done { border-color: #d7f0dc; background: #f2fbf4; }
.todo-stat-label { font-size: 12px; color: #7b8798; }
.todo-stat-value { margin-top: 3px; font-size: 24px; font-weight: 700; line-height: 1.2; color: #1f2d3d; }
.todo-stat-value small { font-size: 12px; font-weight: 400; color: #909399; }
.todo-stat.is-undone .todo-stat-value { color: #e6a23c; }
.todo-stat.is-done .todo-stat-value { color: #67c23a; }
.todo-progress { display: flex; flex-direction: column; justify-content: center; padding: 10px 14px; border: 1px solid #edf0f5; border-radius: 10px; background: #fff; }
.todo-progress-head { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 6px; color: #7b8798; font-size: 12px; }
.todo-progress-head b { font-size: 18px; color: #1677ff; }
.todo-progress-sub { margin-top: 6px; color: #909399; font-size: 12px; }

.todo-add { padding: 12px 14px 0; margin-bottom: 14px; border: 1px dashed #d9e3f0; border-radius: 10px; background: #fbfcfe; }
.todo-add-head { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; margin-bottom: 10px; }
.section-title { font-size: 15px; font-weight: 700; color: #1f2d3d; }
.section-sub { color: #909399; font-size: 12px; }
.todo-form :deep(.el-form-item) { margin-bottom: 12px; }
.todo-form :deep(.el-form-item__label) { color: #606266; }
.field-tip { margin-left: 10px; color: #909399; font-size: 12px; line-height: 1.5; }

.todo-title { color: #303133; line-height: 1.5; word-break: break-word; }
.todo-title.is-done { color: #909399; text-decoration: line-through; }
.todo-content { color: #606266; font-size: 13px; line-height: 1.5; white-space: pre-wrap; word-break: break-word; }
.muted-text { color: #c0c4cc; }
.deadline-text { color: #303133; font-size: 13px; line-height: 1.5; }
.deadline-text.is-overdue { color: #f56c6c; font-weight: 600; }
.deadline-tag { margin-top: 4px; }

/* 发送消息 */
.send-intro { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; margin-bottom: 12px; }
.send-intro .section-sub { margin-left: 8px; }
.send-form { max-width: 1040px; }
.send-form :deep(.el-form-item) { margin-bottom: 16px; }

/* 消息详情弹窗 */
.msg-detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.msg-detail-title { font-size: 17px; font-weight: 700; color: #1f2d3d; line-height: 1.5; word-break: break-word; }
.msg-detail-meta { display: flex; flex-wrap: wrap; gap: 4px 18px; padding-bottom: 10px; margin-top: 8px; border-bottom: 1px solid #eef1f5; color: #909399; font-size: 12px; }
.msg-detail-content { min-height: 90px; max-height: 52vh; overflow-y: auto; margin-top: 12px; color: #303133; font-size: 14px; line-height: 1.85; white-space: pre-wrap; word-break: break-word; }

@media (max-width: 900px) {
  .todo-stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .field-tip { display: block; margin-left: 0; }
}
</style>
