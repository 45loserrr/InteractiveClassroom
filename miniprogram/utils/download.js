/**
 * 学生端文件下载（GET /biz/file/{id}/download，必须带 Bearer token）：
 * - 图片：wx.previewImage 预览（可长按保存/转发）
 * - PDF / Word / Excel / PPT：wx.openDocument 打开（showMenu 后可转发/保存）
 * - 其它（TXT/CSV/ZIP 等）：wx.saveFile 保存到小程序本地文件
 * 任意打开失败时兜底保存，并提示本地路径。
 */
const config = require('./config')
const session = require('./session')
const format = require('./format')

function openTempFile(tempFilePath, file) {
  const ext = format.extOf(file && file.name)
  if (config.IMAGE_EXTENSIONS.indexOf(ext) >= 0) {
    wx.previewImage({
      urls: [tempFilePath],
      current: tempFilePath,
      fail() { saveTempFile(tempFilePath) }
    })
    return
  }
  if (config.DOC_EXTENSIONS.indexOf(ext) >= 0) {
    wx.openDocument({
      filePath: tempFilePath,
      fileType: ext,
      showMenu: true,
      fail() { saveTempFile(tempFilePath) }
    })
    return
  }
  saveTempFile(tempFilePath)
}

function saveTempFile(tempFilePath) {
  wx.saveFile({
    tempFilePath: tempFilePath,
    success(res) {
      wx.showModal({
        title: '文件已保存',
        content: '已保存到小程序本地文件：' + res.savedFilePath,
        showCancel: false,
        confirmText: '知道了'
      })
    },
    fail() {
      wx.showModal({
        title: '文件已下载',
        content: '文件已下载到临时目录，可稍后重试或在微信中转发。',
        showCancel: false,
        confirmText: '知道了'
      })
    }
  })
}

function downloadAndOpen(file) {
  if (!file || !file.id) return
  const token = session.getToken()
  wx.showLoading({ title: '正在下载…', mask: true })
  wx.downloadFile({
    url: config.BASE_URL + '/biz/file/' + file.id + '/download',
    header: token ? { Authorization: 'Bearer ' + token } : {},
    timeout: 30000,
    success(res) {
      wx.hideLoading()
      if (res.statusCode === 401) {
        session.clearAuth()
        wx.reLaunch({ url: '/pages/login/login?expired=1' })
        return
      }
      if (res.statusCode !== 200) {
        wx.showToast({ title: '下载失败，请稍后重试', icon: 'none' })
        return
      }
      openTempFile(res.tempFilePath, file)
    },
    fail() {
      wx.hideLoading()
      wx.showToast({ title: '下载失败，请检查网络', icon: 'none' })
    }
  })
}

module.exports = {
  downloadAndOpen,
  saveTempFile
}
