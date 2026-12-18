import { nextTick, ref } from 'vue'

export function reportCsv(name, columns, rows) {
  const lines = [columns, ...rows].map(values => values.map(value => {
    let text = String(value ?? '')
    if (/^[=+@\-\t\r\n]/.test(text)) text = "'" + text
    return '"' + text.replaceAll('"', '""') + '"'
  }).join(','))
  const url = URL.createObjectURL(new Blob(['\uFEFF', lines.join('\r\n'), '\r\n'], { type: 'text/csv;charset=UTF-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = name + '.csv'
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function useReportPrint() {
  const printDate = ref('')
  async function printReport() {
    printDate.value = '打印时间 ' + new Date().toLocaleString('zh-CN')
    await nextTick()
    window.print()
  }
  return { printDate, printReport }
}
