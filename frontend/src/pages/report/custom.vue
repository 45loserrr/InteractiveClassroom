<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { get } from '@/api/http'
import { getLoginUser } from '@/utils/auth'
import { reportCsv, useReportPrint } from '@/utils/reportPages'
import '@/assets/report-tools.css'

const types = {
  checkin: ['签到报表', ['account', 'realName', 'checkinTime'], '关键词匹配账号或姓名，时间按签到时间筛选。'],
  answer: ['答题报表', ['account', 'realName', 'exerciseTitle', 'chooseOption', 'correct'],
    '关键词匹配学生或题干，时间按该学生在本课堂的首次签到筛选。'],
  grade: ['成绩报表', ['account', 'realName', 'answerCount', 'score', 'correctRate'],
    '每题 1 分，重复作答取最后一次。时间按首次签到筛选。'],
  classroom: ['课堂台账', ['classroomName', 'classroomCode', 'memberCount', 'checkinCount', 'exerciseCount', 'answerCount'],
    '关键词匹配课堂名称或口令，时间按课堂最近一次签到筛选。']
}
const labels = { account: '账号', realName: '姓名', checkinTime: '签到时间', exerciseTitle: '题目',
  chooseOption: '选择', correct: '是否正确', answerCount: '答题数', score: '得分', correctRate: '正确率',
  classroomName: '课堂', classroomCode: '口令', memberCount: '名单人数', checkinCount: '签到人数', exerciseCount: '题目数' }

const classrooms = ref([])
const classroomId = ref('')
const type = ref('checkin')
const keyword = ref('')
const sortBy = ref(types[type.value][1][0])
const selectedFields = ref([...types[type.value][1]])
const start = ref('')
const end = ref('')
const descending = ref(false)
const optionsDisabled = ref(false)
const status = ref('请选择课堂和报表类型。')
const resultShown = ref(false)
const resultTitle = ref('查询结果')
const resultScope = ref('')
const resultHeaders = ref([])
const resultRows = ref([])
const reportPage = ref(1)
const detailText = ref('')
const accessCounts = ref([])
const accessCountsMax = ref(0)
const accessTimes = ref([])
const accessTimesMax = ref(0)
const { printDate, printReport } = useReportPrint()

const currentFields = computed(() => types[type.value][1])
const scope = computed(() => types[type.value][2])
const reportPageCount = computed(() => Math.ceil(resultRows.value.length / 10))

watch(type, (value) => {
  selectedFields.value = [...types[value][1]]
  sortBy.value = types[value][1][0]
})

function loadClassrooms() {
  const user = getLoginUser()
  get('/api/classroom/list?teacherId=' + user.userId).then((result) => {
    classrooms.value = result.data
  }).catch(() => {})
}

function onFilterInput() {
  resultShown.value = false
  status.value = '请查询当前条件。'
}

function apiTime(value) {
  if (!value) return ''
  return (value.length === 16 ? value + ':00' : value).replace('T', ' ')
}

async function loadReport() {
  const fields = currentFields.value.filter((field) => selectedFields.value.includes(field))
  if (!fields.length) {
    status.value = '请至少选择一个字段。'
    return
  }
  const reportType = type.value
  const trimmedKeyword = keyword.value.trim()
  const startValue = apiTime(start.value)
  const endValue = apiTime(end.value)
  const params = new URLSearchParams({ type: reportType, fields: fields.join(','), classroomId: classroomId.value,
    keyword: trimmedKeyword, start: startValue, end: endValue, sortBy: sortBy.value, descending: descending.value })
  optionsDisabled.value = true
  resultShown.value = false
  status.value = '正在查询…'
  try {
    const result = await get('/api/report/custom?' + params.toString())
    showReport(result.data, reportType, [trimmedKeyword && '关键词 ' + trimmedKeyword, startValue && '开始 ' + startValue,
      endValue && '结束 ' + endValue].filter(Boolean).join(' · '))
  } catch (error) {
    status.value = error.message
  } finally {
    optionsDisabled.value = false
  }
}

function showReport(data, reportType, filter) {
  resultHeaders.value = data.fields.map((field) => labels[field])
  resultRows.value = data.rows.map((row) => data.fields.map((field) =>
    field === 'correctRate' && row[field] != null ? row[field] + '%' : row[field]))
  const selected = classrooms.value.find((c) => String(c.id) === String(classroomId.value))
  resultTitle.value = (selected ? selected.name : '') + ' · ' + types[reportType][0]
  resultScope.value = (filter || '全部记录') + ' · 共 ' + resultRows.value.length + ' 条'
  status.value = resultRows.value.length ? '' : '暂无符合条件的记录。'
  detailText.value = types[reportType][2] + ' 字段：' + resultHeaders.value.join('、') + '。本次查询耗时 ' + data.elapsedMs + ' ms。'
  reportPage.value = 1
  accessCounts.value = data.usage.map((row) => ({ label: types[row.type][0], value: row.accessCount, suffix: ' 次' }))
  accessCountsMax.value = Math.max(0, ...data.usage.map((row) => row.accessCount))
  accessTimes.value = data.usage.map((row) => ({ label: types[row.type][0], value: row.averageMs, suffix: ' ms' }))
  accessTimesMax.value = Math.max(0, ...data.usage.map((row) => row.averageMs))
  resultShown.value = true
}

function downloadCsv() {
  reportCsv(types[type.value][0], resultHeaders.value, resultRows.value)
}

onMounted(loadClassrooms)
</script>

<template>
  <main class="container">
    <h1 class="page-title">自定义报表</h1>
    <p class="print-date">{{ printDate }}</p>
    <form id="filters" class="card no-print" @submit.prevent="loadReport" @input="onFilterInput">
      <fieldset id="options" style="border:0;padding:0;margin:0" :disabled="optionsDisabled">
        <div class="report-grid">
          <label>课堂<select id="classroom" class="input" required v-model="classroomId"><option value="">请选择课堂</option><option v-for="c in classrooms" :key="c.id" :value="String(c.id)">{{ c.name }}</option></select></label>
          <label>报表类型<select id="type" class="input" v-model="type"><option v-for="(item, key) in types" :key="key" :value="key">{{ item[0] }}</option></select></label>
          <label>关键词<input id="keyword" type="search" class="input" v-model="keyword"></label>
          <label>排序字段<select id="sortBy" class="input" v-model="sortBy"><option v-for="field in currentFields" :key="field" :value="field">{{ labels[field] }}</option></select></label>
          <label>开始时间<input id="start" type="datetime-local" step="1" class="input" v-model="start"></label>
          <label>结束时间<input id="end" type="datetime-local" step="1" class="input" v-model="end"></label>
        </div>
        <p id="scope">{{ scope }}</p>
        <fieldset>
          <legend>显示字段</legend>
          <div class="report-actions" id="fields"><label v-for="field in currentFields" :key="field"><input type="checkbox" :value="field" v-model="selectedFields"> {{ labels[field] }}</label></div>
        </fieldset>
        <p><label><input type="checkbox" id="descending" v-model="descending"> 降序</label></p>
        <button class="btn btn-primary">查询报表</button>
      </fieldset>
    </form>
    <p id="status" role="status">{{ status }}</p>
    <section class="card" id="result" :hidden="!resultShown">
      <h2 id="resultTitle">{{ resultTitle }}</h2>
      <p id="resultScope">{{ resultScope }}</p>
      <div class="report-actions no-print">
        <button class="btn" id="export" :disabled="!resultRows.length" @click="downloadCsv">下载 CSV</button>
        <button class="btn" id="print" :disabled="!resultRows.length" @click="printReport">打印报表</button>
      </div>
      <div class="report-scroll"><table class="table" id="table">
        <thead>
          <tr><th v-for="(header, index) in resultHeaders" :key="index" scope="col">{{ header }}</th></tr>
        </thead>
        <tbody>
          <tr v-for="(row, index) in resultRows" :key="index" :class="{ 'outside-page': Math.floor(index / 10) + 1 !== reportPage }">
            <td v-for="(cell, cellIndex) in row" :key="cellIndex">{{ cell }}</td>
          </tr>
        </tbody>
      </table></div>
      <div class="report-actions no-print" id="pages">
        <template v-if="reportPageCount > 1">
          <button class="btn" :disabled="reportPage === 1" @click="reportPage = reportPage - 1">上一页</button>
          <span>第 {{ reportPage }} / {{ reportPageCount }} 页</span>
          <button class="btn" :disabled="reportPage === reportPageCount" @click="reportPage = reportPage + 1">下一页</button>
        </template>
      </div>
      <details class="no-print">
        <summary>报表详情与访问统计</summary>
        <p id="detail">{{ detailText }}</p>
        <div class="report-grid">
          <div><h3>各类报表访问次数</h3><ul class="report-chart" id="accessCounts">
            <li v-for="(row, index) in accessCounts" :key="index" :title="row.label + ' ' + row.value + row.suffix"><span>{{ row.label }}</span><progress :max="accessCountsMax || 1" :value="row.value" :aria-label="row.label"></progress><span>{{ row.value }}{{ row.suffix }}</span></li>
          </ul></div>
          <div><h3>各类报表平均查询耗时</h3><ul class="report-chart" id="accessTimes">
            <li v-for="(row, index) in accessTimes" :key="index" :title="row.label + ' ' + row.value + row.suffix"><span>{{ row.label }}</span><progress :max="accessTimesMax || 1" :value="row.value" :aria-label="row.label"></progress><span>{{ row.value }}{{ row.suffix }}</span></li>
          </ul></div>
        </div>
      </details>
    </section>
  </main>
</template>
