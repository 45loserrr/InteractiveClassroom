<template>
  <div class="app-container biz-page">
    <!-- 顶部：标题与全局操作 -->
    <el-card shadow="never" class="biz-hero">
      <template #header>
        <div class="hero-head">
          <div>
            <span class="hero-title">作业发布与批改</span>
            <span class="hero-sub">模块 26 · 发布 / 批改 / 统计 / 导出</span>
          </div>
          <div class="hero-actions">
            <el-button icon="Download" :loading="exporting === 'ledger'" @click="exportData('ledger')">导出作业台账</el-button>
            <el-button icon="Download" :loading="exporting === 'score'" @click="exportData('score')">导出成绩单</el-button>
            <el-button icon="Printer" @click="printList">打印作业单</el-button>
            <el-button icon="DataAnalysis" @click="openStats">作业统计</el-button>
            <el-button type="primary" icon="Plus" @click="openCreate">发布作业</el-button>
          </div>
        </div>
      </template>

      <div class="class-bar">
        <div class="class-pick">
          <span class="bar-label">当前课堂</span>
          <el-select
            v-model="currentId"
            placeholder="请选择课堂"
            filterable
            :loading="classLoading"
            style="width: 320px"
            @change="onClassroomChange"
          >
            <el-option v-for="c in classrooms" :key="c.id" :label="classroomLabel(c)" :value="c.id" />
          </el-select>
          <el-button icon="Refresh" circle :loading="reloading" title="刷新课堂与作业" @click="reloadAll" />
        </div>
        <div v-if="currentClassroom" class="class-meta">
          <span>课堂口令 <b class="code-text">{{ currentClassroom.code }}</b></span>
          <el-tag size="small" :type="currentClassroom.status === 0 ? 'info' : 'success'">
            {{ currentClassroom.status === 0 ? '已结课' : '进行中' }}
          </el-tag>
          <span>本课堂题库 <b>{{ exercises.length }}</b> 题</span>
        </div>
        <div v-else class="class-meta muted">暂无课堂</div>
      </div>

      <el-alert
        v-if="!classLoading && !classrooms.length"
        type="warning"
        :closable="false"
        show-icon
        class="mt8"
        title="还没有课堂，请先到「建课与课堂」创建课堂，再回来发布作业。"
      />
      <div class="tip-line">
        作业题目必须来自当前课堂题库；学生通过微信小程序查看并提交作业，教师在这里发布、批改、打回、关闭与统计。
        把截止时间往后改就是延长补交，已提交记录不受影响。
      </div>
    </el-card>

    <!-- 作业统计 -->
    <el-card v-loading="statsLoading" shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div>
            <span class="card-title">作业统计</span>
            <span class="card-sub">统计范围：{{ stats.scope || currentClassroom?.name || '—' }}（当前课堂）</span>
          </div>
          <el-button text type="primary" icon="DataAnalysis" @click="openStats">分项统计</el-button>
        </div>
      </template>

      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">作业总数</div>
          <div class="stat-value">{{ num(stats.homeworkTotal) }}<span class="stat-unit">份</span></div>
        </div>
        <div class="stat-card">
          <div class="stat-label">进行中</div>
          <div class="stat-value">{{ num(stats.openCount) }}<span class="stat-unit">份</span></div>
        </div>
        <div class="stat-card">
          <div class="stat-label">已关闭</div>
          <div class="stat-value">{{ num(stats.closedCount) }}<span class="stat-unit">份</span></div>
        </div>
        <div class="stat-card">
          <div class="stat-label">提交份数</div>
          <div class="stat-value">{{ num(stats.submitTotal) }}<span class="stat-unit">份</span></div>
          <div class="stat-foot">其中迟交 {{ num(stats.lateTotal) }} 份</div>
        </div>
        <div class="stat-card accent">
          <div class="stat-label">提交率</div>
          <div class="stat-value">{{ fmtRate(stats.submitRate) }}<span class="stat-unit">%</span></div>
          <div class="stat-foot">已交 / 应提交</div>
        </div>
        <div class="stat-card accent">
          <div class="stat-label">按时率</div>
          <div class="stat-value">{{ fmtRate(stats.onTimeRate) }}<span class="stat-unit">%</span></div>
          <div class="stat-foot">按时 / 已提交</div>
        </div>
        <div class="stat-card accent">
          <div class="stat-label">平均分</div>
          <div class="stat-value">{{ fmtRate(stats.avgScore) }}<span class="stat-unit">分</span></div>
          <div class="stat-foot">按已判分记录计算</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">迟交份数</div>
          <div class="stat-value">{{ num(stats.lateTotal) }}<span class="stat-unit">份</span></div>
          <div class="stat-foot">超过截止时间提交</div>
        </div>
      </div>

      <div class="rate-panel">
        <div class="rate-row">
          <span class="rate-label">提交率</span>
          <el-progress
            :percentage="clampPct(stats.submitRate)"
            :stroke-width="14"
            :show-text="false"
            :color="clampPct(stats.submitRate) >= 80 ? '#67c23a' : '#409eff'"
          />
          <b class="rate-val">{{ fmtRate(stats.submitRate) }}%</b>
        </div>
        <div class="rate-row">
          <span class="rate-label">按时率</span>
          <el-progress
            :percentage="clampPct(stats.onTimeRate)"
            :stroke-width="14"
            :show-text="false"
            :color="clampPct(stats.onTimeRate) >= 80 ? '#67c23a' : '#e6a23c'"
          />
          <b class="rate-val">{{ fmtRate(stats.onTimeRate) }}%</b>
        </div>
        <div class="rate-note">
          提交率 = 已交份数 / 应提交份数（成员数 × 作业份数）；按时率 = 按时提交 / 已提交；平均分按已有得分的提交记录计算。
        </div>
      </div>
    </el-card>

    <!-- 作业列表 -->
    <el-card shadow="never" class="mt12">
      <template #header>
        <div class="card-head">
          <div>
            <span class="card-title">作业列表</span>
            <span class="card-sub">筛选结果 {{ rows.length }} 份 · 支持标题、状态、截止情况筛选与排序</span>
          </div>
        </div>
      </template>

      <el-form :inline="true" :model="query" class="query-form" @submit.prevent>
        <el-form-item label="标题">
          <el-input
            v-model="query.keyword"
            placeholder="模糊匹配作业标题"
            clearable
            style="width: 200px"
            @keyup.enter="searchList"
            @clear="searchList"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 122px" @change="searchList">
            <el-option label="进行中" value="1" />
            <el-option label="已关闭" value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="截止">
          <el-select v-model="query.deadlineState" placeholder="全部" clearable style="width: 132px" @change="searchList">
            <el-option label="未到期" value="open" />
            <el-option label="已过期" value="overdue" />
            <el-option label="三天内到期" value="soon" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-select v-model="query.sortBy" style="width: 132px" @change="searchList">
            <el-option label="按编号" value="id" />
            <el-option label="按截止时间" value="deadline" />
            <el-option label="按发布时间" value="createTime" />
            <el-option label="按提交率" value="submitRate" />
            <el-option label="按状态" value="status" />
          </el-select>
        </el-form-item>
        <el-form-item label="方向">
          <el-select v-model="query.order" style="width: 96px" @change="searchList">
            <el-option label="倒序" value="desc" />
            <el-option label="正序" value="asc" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" @click="searchList">查询</el-button>
          <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="toolbar-line">
        <div class="toolbar-left">
          <el-button type="primary" icon="Plus" @click="openCreate">发布作业</el-button>
          <span class="count-text">共 {{ rows.length }} 份作业</span>
        </div>
        <span class="current-class">当前课堂：<b>{{ currentClassroom?.name || '—' }}</b></span>
      </div>

      <el-table v-loading="loading" :data="pagedRows" border stripe class="hw-table">
        <el-table-column label="编号" prop="id" width="58" align="center" />
        <el-table-column label="作业标题" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="hw-title">{{ row.title }}</div>
            <div class="sub-text">题目 #{{ row.exerciseId }} · {{ cutText(row.exerciseTitle || '—', 34) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="截止时间" width="146">
          <template #default="{ row }">
            <div class="deadline-text">{{ fmtTime(row.deadline) }}</div>
            <div class="tag-line">
              <el-tag v-if="row.status === 2" size="small" type="info" effect="plain">已关闭</el-tag>
              <el-tag v-else-if="row.overdue" size="small" type="warning" effect="light">已过期</el-tag>
              <el-tag v-else-if="isSoon(row)" size="small" type="warning" effect="plain">即将截止</el-tag>
              <span v-else class="sub-text">未到期</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="满分" prop="fullScore" width="56" align="center" />
        <el-table-column label="成员" prop="memberCount" width="56" align="center" />
        <el-table-column label="已交" width="56" align="center">
          <template #default="{ row }"><b :class="{ 'zero-text': !row.submitCount }">{{ row.submitCount }}</b></template>
        </el-table-column>
        <el-table-column label="提交率" width="100" align="center">
          <template #default="{ row }">
            <div class="rate-cell">
              <el-progress
                :percentage="clampPct(row.submitRate)"
                :stroke-width="6"
                :show-text="false"
                :color="clampPct(row.submitRate) >= 80 ? '#67c23a' : '#409eff'"
              />
              <span class="rate-num">{{ fmtRate(row.submitRate) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="按时率" width="72" align="center">
          <template #default="{ row }"><span class="num-text">{{ fmtRate(row.onTimeRate) }}%</span></template>
        </el-table-column>
        <el-table-column label="均分" width="56" align="center">
          <template #default="{ row }"><span class="num-text">{{ fmtRate(row.avgScore) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="78" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 2 ? 'info' : 'success'">{{ row.status === 2 ? '已关闭' : '进行中' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="282" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情/批改</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑/延期</el-button>
            <el-button v-if="row.status !== 2" link type="warning" @click="closeHomework(row)">关闭</el-button>
            <el-button v-else link type="success" @click="reopenHomework(row)">重开</el-button>
            <el-button link type="danger" @click="removeHomework(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">
            {{ classrooms.length ? '当前条件下没有作业。选择一道题后点「发布作业」即可布置。' : '请先创建课堂并选择课堂。' }}
          </div>
        </template>
      </el-table>

      <div class="pager-line">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="[5, 10, 20, 50]"
          :total="rows.length"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="page = 1"
        />
      </div>
      <div class="tip-line">
        删除仅适用于无人提交的作业；若已有学生提交，后端会拦截并提示，请改用「关闭」。学生端提交入口为微信小程序，本网页仅面向教师 / 管理员。
      </div>
    </el-card>

    <!-- 发布 / 编辑作业 -->
    <el-dialog
      v-model="formOpen"
      :title="editingId ? '编辑作业 / 延长期限（编号 ' + editingId + '）' : '发布作业'"
      width="740px"
      append-to-body
      :close-on-click-modal="false"
      @closed="onFormClosed"
    >
      <el-form label-width="88px" @submit.prevent>
        <el-form-item label="作业题目" required>
          <template v-if="!editingId">
            <el-select
              v-model="form.exerciseId"
              placeholder="选择当前课堂题库中的题目"
              filterable
              :loading="exercisesLoading"
              style="width: 100%"
              @change="onExercisePick"
            >
              <el-option
                v-for="e in exercises"
                :key="e.id"
                :label="'#' + e.id + '  ' + cutText(e.title, 42) + '（' + typeText(e.type) + ' / ' + diffText(e.difficulty) + '）'"
                :value="e.id"
              />
            </el-select>
            <div v-if="!exercisesLoading && !exercises.length" class="inline-empty">
              当前课堂还没有题目，请先到
              <el-button link type="primary" @click="goExercise">「题库管理」</el-button>
              发布题目后再来布置作业。
              <el-button link type="primary" icon="Refresh" @click="loadExercises">刷新题库</el-button>
            </div>
          </template>
          <div v-else class="readonly-box">
            <b>#{{ editingRow?.exerciseId }}</b> {{ editingRow?.exerciseTitle || '—' }}
            <span class="readonly-tip">（题目不可更换）</span>
          </div>
        </el-form-item>

        <el-form-item label="作业标题">
          <el-input v-model="form.title" maxlength="200" show-word-limit placeholder="留空默认取题干前 60 字" />
        </el-form-item>

        <div class="form-two">
          <el-form-item label="截止时间" required>
            <el-date-picker
              v-model="form.deadline"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              format="YYYY-MM-DD HH:mm"
              :default-time="defaultDeadlineTime"
              placeholder="选择截止时间"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="满分">
            <el-input-number
              v-model="form.fullScore"
              :min="1"
              :max="100"
              :step="1"
              :precision="0"
              controls-position="right"
              style="width: 100%"
            />
          </el-form-item>
        </div>

        <el-form-item label="附件要求">
          <el-input
            v-model="form.attachNote"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="例如：交实验报告 PDF，命名 学号-姓名（仅做要求说明，不做文件上传）"
          />
        </el-form-item>

        <div v-if="pickedExercise" class="preview-box">
          <div class="preview-title">题目预览</div>
          <div class="preview-q">{{ pickedExercise.title }}</div>
          <div v-for="o in optionRows(pickedExercise.options, pickedExercise.type)" :key="o.letter" class="preview-opt">
            {{ o.letter }}. {{ o.text }}
          </div>
          <div class="preview-meta">
            {{ typeText(pickedExercise.type) }} · 难度 {{ diffText(pickedExercise.difficulty) }}
            <span v-if="pickedExercise.knowledge"> · 知识点 {{ pickedExercise.knowledge }}</span>
          </div>
        </div>

        <el-alert
          v-if="editingId"
          type="info"
          :closable="false"
          show-icon
          :title="'原截止时间：' + fmtTime(editingRow?.deadline || '—') + '；把截止时间往后改就是延长补交，已提交记录不受影响。'"
        />
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <span class="dialog-foot-tip">
            {{ editingId ? '可修改标题、截止时间、满分与附件要求；学生提交的题目不可更换。' : '发布后学生可在微信小程序查看并提交，截止时间之前提交记为按时。' }}
          </span>
          <div>
            <el-button @click="formOpen = false">取消</el-button>
            <el-button type="primary" :loading="saving" @click="saveForm">
              {{ editingId ? '保存修改' : '发布作业' }}
            </el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 作业详情 / 批改 -->
    <el-dialog
      v-model="detailOpen"
      :title="'作业详情与批改' + (detail?.homework?.title ? ' · ' + detail.homework.title : '')"
      width="1140px"
      top="4vh"
      append-to-body
      :close-on-click-modal="false"
    >
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <div class="detail-head">
            <div class="detail-title">{{ detail.homework.title }}</div>
            <div class="detail-tags">
              <el-tag :type="detail.homework.status === 2 ? 'info' : 'success'">
                {{ detail.homework.status === 2 ? '已关闭' : '进行中' }}
              </el-tag>
              <el-tag v-if="isOverdue(detail.homework.deadline)" type="warning">已过截止时间</el-tag>
              <el-tag type="info" effect="plain">{{ detail.classroomName || currentClassroom?.name }}</el-tag>
            </div>
          </div>

          <el-descriptions :column="3" border size="small" class="detail-desc">
            <el-descriptions-item label="截止时间">{{ fmtTime(detail.homework.deadline) }}</el-descriptions-item>
            <el-descriptions-item label="满分">{{ detail.homework.fullScore }} 分</el-descriptions-item>
            <el-descriptions-item label="提交情况">{{ detail.submitCount }} / {{ detail.memberCount }} 人已交</el-descriptions-item>
            <el-descriptions-item label="发布时间">{{ fmtTime(detail.homework.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="附件要求" :span="2">{{ detail.homework.attachNote || '无' }}</el-descriptions-item>
          </el-descriptions>

          <div class="question-box">
            <div class="question-title">{{ detail.exerciseTitle || '（题目已被删除）' }}</div>
            <div v-for="o in detailOptions" :key="o.letter" class="question-opt" :class="{ 'is-right': o.letter === detailAnswer }">
              <span class="opt-letter">{{ o.letter }}</span>
              <span class="opt-text">{{ o.text }}</span>
              <el-tag v-if="o.letter === detailAnswer" size="small" type="success" effect="plain">正确答案</el-tag>
            </div>
            <div v-if="detail.exerciseAnalysis" class="question-analysis">
              <b>解析：</b>{{ detail.exerciseAnalysis }}
            </div>
          </div>

          <div class="grade-head">
            <span class="section-title">学生提交（{{ detailSubmits.length }}）</span>
            <span class="grade-tip">修改得分 / 评语后点「保存批改」；打回后学生可在小程序重新提交，重交后需重新判分。</span>
          </div>

          <el-table v-if="detailSubmits.length" :data="detailSubmits" border size="small" row-key="id" max-height="360">
            <el-table-column label="学生" min-width="118">
              <template #default="{ row }">
                <div class="stu-name">{{ studentName(row) }}</div>
                <div class="sub-text">{{ row.username }}<span v-if="row.studentNo"> · {{ row.studentNo }}</span></div>
              </template>
            </el-table-column>
            <el-table-column label="作答" width="64" align="center">
              <template #default="{ row }">
                <el-tag size="small" effect="plain" :type="row.chooseOption === detailAnswer ? 'success' : 'danger'">
                  {{ row.chooseOption || '—' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="得分" width="104" align="center">
              <template #default="{ row }">
                <el-input-number
                  v-model="drafts[row.studentId].score"
                  :min="0"
                  :max="Number(detail.homework.fullScore) || 100"
                  :precision="0"
                  :controls="false"
                  size="small"
                  style="width: 78px"
                  :disabled="row.status === 2"
                  placeholder="未评分"
                />
              </template>
            </el-table-column>
            <el-table-column label="迟交" width="64" align="center">
              <template #default="{ row }">
                <el-tag v-if="Number(row.late) === 1" type="warning" size="small">迟交</el-tag>
                <span v-else class="sub-text">按时</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="82" align="center">
              <template #default="{ row }">
                <el-tag :type="submitStatus(row.status).type" size="small">{{ submitStatus(row.status).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="提交时间" width="142">
              <template #default="{ row }"><span class="sub-text">{{ fmtTime(row.submitTime) }}</span></template>
            </el-table-column>
            <el-table-column label="评语 / 打回原因" min-width="180">
              <template #default="{ row }">
                <el-input
                  v-model="drafts[row.studentId].comment"
                  type="textarea"
                  :autosize="{ minRows: 1, maxRows: 3 }"
                  resize="none"
                  maxlength="500"
                  placeholder="批改评语 / 打回原因"
                  :disabled="row.status === 2"
                />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="128" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  type="primary"
                  :disabled="row.status === 2"
                  :loading="gradingId === row.studentId"
                  @click="grade(row)"
                >
                  保存批改
                </el-button>
                <el-button link type="warning" :disabled="row.status === 2" @click="reject(row)">打回</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <div class="table-empty">还没有学生提交</div>
            </template>
          </el-table>

          <el-empty
            v-else
            :image-size="60"
            description="还没有学生提交。学生通过微信小程序提交后，会显示在这里。"
          />
        </template>
        <el-empty v-else-if="!detailLoading" :image-size="64" description="暂无作业详情" />
      </div>
      <template #footer>
        <div class="dialog-footer">
          <span class="dialog-foot-tip">得分留空保存时只更新评语，不会改动已有分数；打回后该生记录暂不可批改。</span>
          <div>
            <el-button icon="Printer" :disabled="!detail" @click="printDetail">打印批改表</el-button>
            <el-button icon="Refresh" :disabled="!detailId" @click="reloadDetail">刷新</el-button>
            <el-button @click="detailOpen = false">关闭</el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 分项统计 -->
    <el-dialog
      v-model="statsDetailOpen"
      :title="'作业分项统计 · ' + (stats.scope || currentClassroom?.name || '')"
      width="940px"
      append-to-body
    >
      <div class="dialog-actions">
        <el-button size="small" icon="Refresh" :loading="statsLoading" @click="loadStats">刷新统计</el-button>
        <span class="field-tip">按每份作业汇总成员数、提交数、提交率、按时率与均分；提交率 = 已交 / 成员数。</span>
      </div>
      <el-table v-if="(stats.items || []).length" :data="stats.items" border size="small" max-height="470">
        <el-table-column label="编号" prop="id" width="60" align="center" />
        <el-table-column label="作业标题" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">{{ row.title }}</template>
        </el-table-column>
        <el-table-column label="成员" prop="memberCount" width="62" align="center" />
        <el-table-column label="提交数" prop="submitCount" width="70" align="center" />
        <el-table-column label="提交率" width="170">
          <template #default="{ row }">
            <div class="rate-cell">
              <el-progress :percentage="clampPct(row.submitRate)" :stroke-width="8" :show-text="false" :color="clampPct(row.submitRate) >= 80 ? '#67c23a' : '#409eff'" />
              <span class="rate-num">{{ fmtRate(row.submitRate) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="按时率" width="160">
          <template #default="{ row }">
            <div class="rate-cell">
              <el-progress :percentage="clampPct(row.onTimeRate)" :stroke-width="8" :show-text="false" :color="clampPct(row.onTimeRate) >= 80 ? '#67c23a' : '#e6a23c'" />
              <span class="rate-num">{{ fmtRate(row.onTimeRate) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="均分 / 满分" width="104" align="center">
          <template #default="{ row }">{{ fmtRate(row.avgScore) }} / {{ row.fullScore }}</template>
        </el-table-column>
      </el-table>
      <el-empty v-else :image-size="64" description="当前课堂还没有作业" />
      <template #footer>
        <el-button @click="statsDetailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  bizDel,
  bizDownload,
  bizGet,
  bizPost,
  bizPut,
  esc,
  getClassroomId,
  printHeader,
  printHtml,
  setCurrentClassroom
} from '@/utils/biz'

const router = useRouter()

const LETTERS = ['A', 'B', 'C', 'D']
const TYPE_TEXT = { single: '单选题', judge: '判断题' }
const DIFF_TEXT = { easy: '简单', normal: '中等', hard: '困难' }
const SUBMIT_STATUS = {
  0: { label: '待批改', type: 'info' },
  1: { label: '已批改', type: 'success' },
  2: { label: '已打回', type: 'danger' }
}
const defaultDeadlineTime = new Date(2000, 0, 1, 23, 59, 0)

/* ------------------------------ 课堂 / 题目 ------------------------------ */
const classrooms = ref([])
const classLoading = ref(false)
const reloading = ref(false)
const currentId = ref(getClassroomId())
const currentClassroom = computed(() => classrooms.value.find(c => c.id === currentId.value) || null)

const exercises = ref([])
const exercisesLoading = ref(false)

function classroomLabel(c) {
  return c.name + '（' + (c.term || '未填学期') + (c.status === 0 ? ' · 已结课' : '') + '）'
}

async function loadClassrooms() {
  classLoading.value = true
  try {
    const res = await bizGet('classroom/list', { sortBy: 'id', order: 'desc' })
    classrooms.value = Array.isArray(res.data) ? res.data : []
    if (classrooms.value.length) {
      const wanted = Number(currentId.value) || getClassroomId()
      const found = classrooms.value.find(c => c.id === wanted) || classrooms.value[0]
      currentId.value = found.id
      setCurrentClassroom(found)
    }
  } catch (e) {
    classrooms.value = []
  } finally {
    classLoading.value = false
  }
}

async function loadExercises() {
  if (!classrooms.value.length) {
    exercises.value = []
    return
  }
  exercisesLoading.value = true
  try {
    const res = await bizGet('exercise/list', { classroomId: currentId.value })
    exercises.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    exercises.value = []
  } finally {
    exercisesLoading.value = false
  }
}

async function onClassroomChange() {
  const c = classrooms.value.find(x => x.id === currentId.value)
  if (c) setCurrentClassroom(c)
  Object.assign(query, { keyword: '', status: '', deadlineState: '', sortBy: 'id', order: 'desc' })
  page.value = 1
  await Promise.all([loadExercises(), loadList(), loadStats()])
}

async function reloadAll() {
  reloading.value = true
  try {
    await loadClassrooms()
    await Promise.all([loadExercises(), loadList(), loadStats()])
  } finally {
    reloading.value = false
  }
}

function goExercise() {
  formOpen.value = false
  router.push('/teaching/exercise')
}

/* ------------------------------ 工具 ------------------------------ */
function num(v) {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}
function fmtRate(v) {
  const n = Number(v)
  return Number.isFinite(n) ? Math.round(n * 10) / 10 : 0
}
function clampPct(v) {
  return Math.max(0, Math.min(100, Number(v) || 0))
}
function cutText(text, max) {
  const s = String(text == null ? '' : text)
  return s.length > max ? s.substring(0, max) + '…' : s
}
function fmtTime(v) {
  return String(v == null ? '' : v).replace('T', ' ')
}
function typeText(type) {
  return TYPE_TEXT[type] || type || '题目'
}
function diffText(d) {
  return DIFF_TEXT[d] || d || '未设置'
}
function toTime(text) {
  return new Date(String(text || '').replace(' ', 'T')).getTime()
}
function isOverdue(deadline) {
  const t = toTime(deadline)
  return Number.isFinite(t) && t < Date.now()
}
function isSoon(row) {
  if (!row || row.status === 2 || row.overdue) return false
  const t = toTime(row.deadline)
  const now = Date.now()
  return Number.isFinite(t) && t >= now && t - now <= 3 * 24 * 3600 * 1000
}
function submitStatus(status) {
  return SUBMIT_STATUS[Number(status)] || { label: '未知', type: 'info' }
}
function studentName(s) {
  return s.realName || s.username || '学生 ' + s.studentId
}

/** 把 "A.xxx|B.xxx" 或 "xxx|yyy" 解析成带字母的选项，去掉重复字母前缀 */
function splitOptions(raw) {
  return String(raw == null ? '' : raw).split('|').map(s => s.trim()).filter(Boolean)
}
function stripOptionPrefix(text, letter) {
  const t = String(text == null ? '' : text).trim()
  const re = new RegExp('^' + letter + '\\s*[.、．:：)）]\\s*', 'i')
  return re.test(t) ? t.replace(re, '') : t
}
function optionRows(raw, type) {
  let parts = splitOptions(raw)
  parts = type === 'judge' ? parts.slice(0, 2) : parts.slice(0, 4)
  return parts.map((t, i) => ({ letter: LETTERS[i], text: stripOptionPrefix(t, LETTERS[i]) || t }))
}

/* ------------------------------ 统计 ------------------------------ */
const stats = ref({})
const statsLoading = ref(false)
const statsDetailOpen = ref(false)

async function loadStats() {
  if (!classrooms.value.length) {
    stats.value = {}
    return
  }
  statsLoading.value = true
  try {
    const res = await bizGet('homework/stats', { classroomId: currentId.value })
    stats.value = res.data || {}
  } catch (e) {
    stats.value = {}
  } finally {
    statsLoading.value = false
  }
}

function openStats() {
  statsDetailOpen.value = true
  loadStats()
}

/* ------------------------------ 作业列表 ------------------------------ */
const loading = ref(false)
const rows = ref([])
const page = ref(1)
const pageSize = ref(10)
const pagedRows = computed(() => rows.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))

const query = reactive({
  keyword: '',
  status: '',
  deadlineState: '',
  sortBy: 'id',
  order: 'desc'
})

function listParams() {
  const params = { classroomId: currentId.value, sortBy: query.sortBy, order: query.order }
  if (query.keyword.trim()) params.keyword = query.keyword.trim()
  if (query.status !== '') params.status = Number(query.status)
  if (query.deadlineState) params.deadlineState = query.deadlineState
  return params
}

async function loadList() {
  if (!classrooms.value.length) {
    rows.value = []
    return
  }
  loading.value = true
  try {
    const res = await bizGet('homework/list', listParams())
    rows.value = Array.isArray(res.data) ? res.data : []
    const maxPage = Math.max(1, Math.ceil(rows.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  } catch (e) {
    rows.value = []
  } finally {
    loading.value = false
  }
}

function searchList() {
  page.value = 1
  loadList()
}

function resetQuery() {
  Object.assign(query, { keyword: '', status: '', deadlineState: '', sortBy: 'id', order: 'desc' })
  page.value = 1
  loadList()
}

/* ------------------------------ 发布 / 编辑 ------------------------------ */
const formOpen = ref(false)
const saving = ref(false)
const editingId = ref(null)
const editingRow = ref(null)
const form = reactive({
  exerciseId: null,
  title: '',
  deadline: '',
  fullScore: 10,
  attachNote: ''
})

const pickedExercise = computed(() => exercises.value.find(e => e.id === form.exerciseId) || null)

function onExercisePick() {
  const ex = exercises.value.find(e => e.id === form.exerciseId)
  if (ex) form.title = cutText(ex.title, 60)
}

function openCreate() {
  editingId.value = null
  editingRow.value = null
  const first = exercises.value[0] || null
  Object.assign(form, {
    exerciseId: first ? first.id : null,
    title: first ? cutText(first.title, 60) : '',
    deadline: '',
    fullScore: 10,
    attachNote: ''
  })
  formOpen.value = true
}

function openEdit(row) {
  editingId.value = row.id
  editingRow.value = row
  Object.assign(form, {
    exerciseId: row.exerciseId,
    title: row.title || '',
    deadline: row.deadline || '',
    fullScore: Number(row.fullScore) || 10,
    attachNote: row.attachNote || ''
  })
  formOpen.value = true
}

function onFormClosed() {
  editingId.value = null
  editingRow.value = null
}

async function saveForm() {
  const isEdit = !!editingId.value
  if (!isEdit && !form.exerciseId) {
    ElMessage.warning('请选择作业题目')
    return
  }
  const deadline = String(form.deadline || '').trim()
  if (!deadline) {
    ElMessage.warning('请选择截止时间')
    return
  }
  const dl = toTime(deadline)
  if (!Number.isFinite(dl)) {
    ElMessage.warning('截止时间格式不正确，请重新选择')
    return
  }
  if (!isEdit && dl < Date.now()) {
    ElMessage.warning('截止时间不能早于现在')
    return
  }
  const fullScore = Number(form.fullScore)
  if (!Number.isInteger(fullScore) || fullScore < 1 || fullScore > 100) {
    ElMessage.warning('满分需为 1–100 的整数')
    return
  }
  const title = form.title.trim()
  if (isEdit && !title) {
    ElMessage.warning('作业标题不能为空')
    return
  }
  if (title.length > 200) {
    ElMessage.warning('作业标题最多 200 个字')
    return
  }
  const attachNote = form.attachNote.trim()
  if (attachNote.length > 500) {
    ElMessage.warning('附件要求最多 500 个字')
    return
  }
  if (isEdit && editingRow.value) {
    const oldTime = toTime(editingRow.value.deadline)
    if (Number.isFinite(oldTime) && dl < oldTime) {
      try {
        await ElMessageBox.confirm('新截止时间早于原截止时间，会缩短补交时间，确定保存？', '缩短截止时间确认', {
          type: 'warning',
          confirmButtonText: '仍然保存',
          cancelButtonText: '取消'
        })
      } catch (e) {
        return
      }
    }
  }

  saving.value = true
  try {
    if (isEdit) {
      const res = await bizPut('homework/' + editingId.value, { title, deadline, fullScore, attachNote })
      if (res.data && res.data.extended) ElMessage.success('已延长截止时间，迟交的同学可以继续提交')
      else ElMessage.success(res.msg || '修改成功')
    } else {
      const res = await bizPost('homework', {
        classroomId: currentId.value,
        exerciseId: form.exerciseId,
        title,
        deadline,
        fullScore,
        attachNote
      })
      ElMessage.success(res.msg || '作业已发布')
    }
    formOpen.value = false
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    saving.value = false
  }
}

/* ------------------------------ 关闭 / 重开 / 删除 ------------------------------ */
async function closeHomework(row) {
  try {
    await ElMessageBox.confirm(
      '关闭作业「' + cutText(row.title, 26) + '」？关闭后学生不能再提交（小程序端），已提交记录与成绩都会保留。',
      '关闭作业确认',
      { type: 'warning', confirmButtonText: '确认关闭', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizPost('homework/' + row.id + '/close')
    ElMessage.success(res.msg || '已关闭')
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  }
}

async function reopenHomework(row) {
  try {
    await ElMessageBox.confirm(
      '重新开放作业「' + cutText(row.title, 26) + '」？学生可以继续提交，截止时间保持不变。',
      '重开作业确认',
      { type: 'info', confirmButtonText: '确认重开', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizPost('homework/' + row.id + '/reopen')
    ElMessage.success(res.msg || '已重新开放')
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  }
}

async function removeHomework(row) {
  try {
    await ElMessageBox.confirm(
      '删除作业「' + cutText(row.title, 26) + '」？只有无人提交的作业才能删除；已有人提交的作业会被后端拦截，只能关闭。',
      '删除作业确认',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    const res = await bizDel('homework/' + row.id)
    ElMessage.success(res.msg || '已删除')
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    /* 后端拦截提示（如已有提交）由请求拦截器弹出 */
  }
}

/* ------------------------------ 详情 / 批改 / 打回 ------------------------------ */
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const detailId = ref(null)
const drafts = ref({})
const gradingId = ref(null)

const detailSubmits = computed(() => detail.value?.submits || [])
const detailOptions = computed(() => optionRows(detail.value?.exerciseOptions))
const detailAnswer = computed(() => String(detail.value?.exerciseAnswer || '').trim().toUpperCase())

function buildDrafts(data) {
  const map = {}
  for (const s of data?.submits || []) {
    map[s.studentId] = {
      score: s.score == null ? null : Number(s.score),
      comment: s.comment || ''
    }
  }
  drafts.value = map
}

async function fetchDetail(id) {
  detailLoading.value = true
  try {
    const res = await bizGet('homework/' + id + '/detail')
    detail.value = res.data || null
    buildDrafts(detail.value)
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    detailLoading.value = false
  }
}

async function openDetail(row) {
  detailId.value = row.id
  detail.value = null
  drafts.value = {}
  detailOpen.value = true
  await fetchDetail(row.id)
}

async function reloadDetail() {
  if (!detailId.value) return
  await fetchDetail(detailId.value)
}

async function grade(row) {
  const hw = detail.value?.homework
  if (!hw || !hw.id) return
  const d = drafts.value[row.studentId]
  if (!d) return
  const full = Number(hw.fullScore) || 100
  let score = d.score
  if (score !== null && score !== undefined && score !== '') {
    score = Number(score)
    if (!Number.isFinite(score) || score < 0 || score > full) {
      ElMessage.warning('得分需在 0 到 ' + full + ' 之间')
      return
    }
  } else {
    score = null
  }
  gradingId.value = row.studentId
  try {
    const res = await bizPost('homework/' + hw.id + '/grade', {
      studentId: row.studentId,
      score,
      comment: String(d.comment || '')
    })
    ElMessage.success(res.msg || '批改完成')
    await reloadDetail()
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    gradingId.value = null
  }
}

async function reject(row) {
  const hw = detail.value?.homework
  if (!hw || !hw.id) return
  let reason = ''
  try {
    const ret = await ElMessageBox.prompt(
      '打回后该同学可在小程序重新提交，重新提交后会按新作答重新判分；打回期间该记录暂不可再批改。请填写打回理由（可留空，默认「请重做后再提交」）。',
      '打回重做 · ' + studentName(row),
      {
        confirmButtonText: '确认打回',
        cancelButtonText: '取消',
        inputValue: '请重做后再提交',
        inputPlaceholder: '打回理由（可留空）',
        type: 'warning',
        inputValidator: (v) => (String(v || '').length <= 500 ? true : '打回理由最多 500 个字')
      }
    )
    reason = ret.value
  } catch (e) {
    return
  }
  try {
    const res = await bizPost('homework/' + hw.id + '/reject', {
      studentId: row.studentId,
      comment: reason || ''
    })
    ElMessage.success(res.msg || '已打回')
    await reloadDetail()
    await Promise.all([loadList(), loadStats()])
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  }
}

/* ------------------------------ 导出 / 打印 ------------------------------ */
const exporting = ref('')

function dateStr() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return '' + d.getFullYear() + m + day
}

async function exportData(type) {
  if (!classrooms.value.length) {
    ElMessage.warning('还没有课堂，无法导出')
    return
  }
  exporting.value = type
  try {
    const params = { classroomId: currentId.value, type }
    if (query.status !== '') params.status = Number(query.status)
    const filename = (type === 'score' ? '作业成绩单-' : '作业台账-') + dateStr() + '.csv'
    await bizDownload('homework/export', params, filename)
    ElMessage.success(type === 'score' ? '成绩单已开始下载' : '作业台账已开始下载')
  } catch (e) {
    /* 错误已由请求拦截器提示 */
  } finally {
    exporting.value = ''
  }
}

function printList() {
  if (!rows.value.length) {
    ElMessage.warning('当前没有作业可以打印')
    return
  }
  const scopeName = currentClassroom.value?.name || '当前课堂'
  const html =
    printHeader('作业单 · ' + scopeName, '共 ' + rows.value.length + ' 份（按当前筛选结果）') +
    '<table><thead><tr><th>编号</th><th>作业标题</th><th>截止时间</th><th>满分</th><th>已交/成员</th><th>提交率</th><th>按时率</th><th>均分</th><th>状态</th><th>附件要求</th></tr></thead><tbody>' +
    rows.value
      .map(
        r =>
          '<tr><td>' + r.id + '</td><td>' + esc(r.title) + '</td><td>' + esc(fmtTime(r.deadline)) +
          (r.overdue && r.status !== 2 ? '（已过期）' : '') + '</td><td>' + (r.fullScore == null ? '' : r.fullScore) +
          '</td><td>' + (r.submitCount || 0) + '/' + (r.memberCount || 0) + '</td><td>' + fmtRate(r.submitRate) +
          '%</td><td>' + fmtRate(r.onTimeRate) + '%</td><td>' + fmtRate(r.avgScore) + '</td><td>' +
          (r.status === 2 ? '已关闭' : '进行中') + '</td><td>' + esc(r.attachNote || '—') + '</td></tr>'
      )
      .join('') +
    '</tbody></table>' +
    '<div style="color:#64748b;font-size:12px;margin-top:8px">当前课堂：' + esc(scopeName) +
    '　｜　提交率 = 已交 / 成员数；按时率 = 按时提交 / 已提交；均分按已判分记录计算。</div>'
  printHtml('作业单', html)
}

function printDetail() {
  const d = detail.value
  if (!d) return
  const hw = d.homework || {}
  let html = printHeader(
    '作业批改表 · ' + (hw.title || ''),
    (d.classroomName || '') + ' ｜ 截止 ' + fmtTime(hw.deadline) + ' ｜ 满分 ' + hw.fullScore + ' 分 ｜ 已交 ' +
      (d.submitCount || 0) + '/' + (d.memberCount || 0) + ' 人'
  )
  html +=
    '<div class="kv"><div><b>题目：</b>' + esc(d.exerciseTitle || '—') + '</div>' +
    '<div><b>正确答案：</b>' + esc(d.exerciseAnswer || '—') + '</div>' +
    '<div><b>解析：</b>' + esc(d.exerciseAnalysis || '—') + '</div>' +
    '<div><b>附件要求：</b>' + esc(hw.attachNote || '无') + '</div></div>'
  const subs = d.submits || []
  if (!subs.length) {
    html += '<p>还没有学生提交。</p>'
  } else {
    html +=
      '<table><thead><tr><th>学生</th><th>学号</th><th>作答</th><th>得分</th><th>迟交</th><th>状态</th><th>提交时间</th><th>评语 / 打回原因</th></tr></thead><tbody>'
    subs.forEach(s => {
      const st = s.status === 2 ? '已打回' : s.status === 1 ? '已批改' : '待批改'
      html +=
        '<tr><td>' + esc(s.realName || s.username || '') + '</td><td>' + esc(s.studentNo || '—') +
        '</td><td>' + esc(s.chooseOption || '') + '</td><td>' + (s.score == null ? '' : s.score) +
        '</td><td>' + (Number(s.late) === 1 ? '迟交' : '按时') + '</td><td>' + st +
        '</td><td>' + esc(fmtTime(s.submitTime)) + '</td><td>' + esc(s.comment || '') + '</td></tr>'
    })
    html += '</tbody></table>'
  }
  printHtml('作业批改表', html)
}

onMounted(async () => {
  await loadClassrooms()
  await Promise.all([loadExercises(), loadList(), loadStats()])
})
</script>

<style scoped>
.biz-page { padding: 16px; }
.biz-hero { border-radius: 10px; }
.hero-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.hero-title { font-size: 20px; font-weight: 700; color: #1f2d3d; }
.hero-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }
.hero-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.mt8 { margin-top: 8px; }
.mt12 { margin-top: 12px; }
.tip-line { color: #7b8798; font-size: 13px; margin-top: 8px; line-height: 1.6; }
.muted { color: #a0a8b5; }
.code-text { font-family: Consolas, monospace; font-weight: 700; color: #1677ff; letter-spacing: 1px; }

.class-bar { display: flex; align-items: center; justify-content: space-between; gap: 10px 18px; flex-wrap: wrap; }
.class-pick { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.class-pick .bar-label { color: #606266; font-size: 14px; }
.class-meta { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; color: #606266; font-size: 13px; }
.class-meta b { color: #1677ff; }

.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.card-title { font-size: 16px; font-weight: 700; color: #1f2d3d; }
.card-sub { margin-left: 10px; color: #8a94a6; font-size: 13px; }

.stat-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(128px, 1fr)); gap: 10px; }
.stat-card { border: 1px solid #e4ecf7; border-radius: 10px; padding: 12px 14px; background: linear-gradient(135deg, #f7faff 0%, #ffffff 70%); }
.stat-card.accent { border-color: #d7ead9; background: linear-gradient(135deg, #f4fbf5 0%, #ffffff 70%); }
.stat-label { font-size: 13px; color: #6b778c; }
.stat-value { font-size: 26px; line-height: 1.35; font-weight: 700; color: #1f2d3d; margin-top: 2px; }
.stat-unit { font-size: 13px; font-weight: 400; color: #8a94a6; margin-left: 4px; }
.stat-foot { margin-top: 2px; font-size: 12px; color: #98a2b3; min-height: 12px; }

.rate-panel { margin-top: 14px; padding: 12px 14px 10px; border: 1px solid #eef1f6; border-radius: 8px; background: #fbfcfe; }
.rate-row { display: flex; align-items: center; gap: 12px; margin-bottom: 9px; font-size: 13px; color: #606266; }
.rate-row :deep(.el-progress) { flex: 1; }
.rate-label { width: 52px; flex: none; }
.rate-val { width: 56px; flex: none; text-align: right; color: #1f2d3d; }
.rate-note { color: #98a2b3; font-size: 12px; line-height: 1.6; }

.query-form { margin-bottom: 2px; }
.toolbar-line { display: flex; align-items: center; justify-content: space-between; gap: 8px 12px; flex-wrap: wrap; margin: 6px 0 10px; font-size: 13px; color: #606266; }
.toolbar-left { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.count-text { color: #7b8798; }
.current-class b { color: #1677ff; }

.hw-title { color: #303133; font-weight: 600; }
.sub-text { color: #98a2b3; font-size: 12px; line-height: 1.5; }
.hw-table .hw-title,
.hw-table .sub-text { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.deadline-text { color: #303133; font-size: 13px; }
.tag-line { margin-top: 2px; }
.zero-text { color: #c0c4cc; font-weight: 400; }
.num-text { color: #606266; font-size: 13px; }
.rate-cell { display: flex; align-items: center; gap: 6px; }
.rate-cell :deep(.el-progress) { flex: 1; min-width: 36px; }
.rate-num { flex: none; font-size: 12px; color: #606266; width: 46px; text-align: right; }
.table-empty { padding: 18px 0; color: #909399; font-size: 13px; }
.pager-line { display: flex; justify-content: flex-end; margin-top: 12px; }

.field-tip { color: #909399; font-size: 12px; line-height: 1.6; margin-left: 8px; }
.form-two { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
.dialog-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.dialog-foot-tip { color: #909399; font-size: 13px; text-align: left; line-height: 1.5; }
.readonly-box { width: 100%; padding: 7px 11px; border-radius: 6px; background: #f5f7fa; color: #606266; line-height: 1.5; }
.readonly-tip { color: #a0a8b5; font-size: 12px; margin-left: 4px; }
.inline-empty { color: #e6a23c; font-size: 13px; line-height: 1.8; margin-top: 4px; }
.preview-box { margin: 0 0 14px 88px; padding: 10px 12px; border: 1px dashed #cbd9ee; border-radius: 8px; background: #f8fbff; }
.preview-title { font-size: 12px; color: #1677ff; font-weight: 600; margin-bottom: 4px; }
.preview-q { font-size: 13px; color: #303133; line-height: 1.65; }
.preview-opt { font-size: 13px; color: #606266; line-height: 1.7; margin-left: 4px; }
.preview-meta { margin-top: 4px; font-size: 12px; color: #98a2b3; }

.detail-body { min-height: 200px; }
.detail-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
.detail-title { font-size: 17px; font-weight: 700; color: #1f2d3d; line-height: 1.5; }
.detail-tags { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.detail-desc { margin-bottom: 12px; }
.question-box { border: 1px solid #e4ecf7; border-radius: 8px; background: #f8fbff; padding: 12px 14px; margin-bottom: 14px; }
.question-title { font-size: 14px; font-weight: 600; color: #1f2d3d; line-height: 1.65; margin-bottom: 6px; }
.question-opt { display: flex; align-items: center; gap: 8px; font-size: 13px; color: #606266; line-height: 1.9; padding: 1px 6px; border-radius: 5px; }
.question-opt.is-right { background: #eefaf1; color: #256d36; font-weight: 600; }
.opt-letter { flex: none; width: 16px; color: #1677ff; font-weight: 700; }
.question-opt.is-right .opt-letter { color: #256d36; }
.opt-text { flex: 1; }
.question-analysis { margin-top: 6px; padding-top: 6px; border-top: 1px dashed #dbe6f5; font-size: 13px; color: #606266; line-height: 1.7; }
.grade-head { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-bottom: 8px; }
.section-title { font-size: 14px; font-weight: 700; color: #1f2d3d; }
.grade-tip { font-size: 12px; color: #98a2b3; line-height: 1.6; }
.stu-name { color: #303133; font-size: 13px; font-weight: 600; }
.dialog-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 10px; }
</style>
