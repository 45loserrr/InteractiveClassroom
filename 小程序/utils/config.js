
const BASE_URL = 'http://127.0.0.1:8081'

const APP_NAME = '移动互动课堂'
const APP_SUBTITLE = '学生端 · 微信小程序'
const APP_VERSION = '1.0.0'


const DEFAULT_CLASSROOM = {
  id: 1,
  name: '软件工程',
  code: 'DEMO01'
}

const DEMO_PASSWORD = '123456'
const DEMO_ACCOUNTS = [
  { username: 'stu01', name: '张三', hint: '签到 · 答题 · 成绩 · 消息' },
  { username: 'stu06', name: '周八', hint: '在线练习 · 课堂答题' }
]


const MOOD_MAP = {
  happy: { emoji: '😊', label: '开心' },
  calm: { emoji: '😌', label: '平静' },
  confused: { emoji: '🤔', label: '困惑' },
  tired: { emoji: '😪', label: '疲惫' }
}
const MOOD_ORDER = ['happy', 'calm', 'confused', 'tired']


const FILE_TYPE_LABELS = {
  'text/plain': '文本 TXT',
  'text/csv': 'CSV 表格',
  'application/pdf': 'PDF 文档',
  'application/msword': 'Word 文档',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document': 'Word 文档',
  'application/vnd.ms-excel': 'Excel 表格',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet': 'Excel 表格',
  'application/vnd.ms-powerpoint': 'PPT 演示',
  'application/vnd.openxmlformats-officedocument.presentationml.presentation': 'PPT 演示',
  'image/jpeg': 'JPG 图片',
  'image/png': 'PNG 图片',
  'image/gif': 'GIF 图片',
  'image/webp': 'WebP 图片',
  'application/zip': 'ZIP 压缩包',
  'application/x-zip-compressed': 'ZIP 压缩包',
  'application/x-rar-compressed': 'RAR 压缩包'
}


const DOC_EXTENSIONS = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx']
const IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp']

module.exports = {
  BASE_URL,
  APP_NAME,
  APP_SUBTITLE,
  APP_VERSION,
  DEFAULT_CLASSROOM,
  DEMO_PASSWORD,
  DEMO_ACCOUNTS,
  MOOD_MAP,
  MOOD_ORDER,
  FILE_TYPE_LABELS,
  DOC_EXTENSIONS,
  IMAGE_EXTENSIONS
}
