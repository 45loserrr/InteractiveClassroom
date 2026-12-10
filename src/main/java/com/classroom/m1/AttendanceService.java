package com.classroom.m1;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.classroom.entity.AttendanceBatch;
import com.classroom.entity.AttendanceRecord;
import com.classroom.entity.Checkin;
import com.classroom.entity.Classroom;
import com.classroom.entity.ClassroomMember;
import com.classroom.mapper.AttendanceBatchMapper;
import com.classroom.mapper.AttendanceRecordMapper;
import com.classroom.mapper.AttendanceRecordMapper.AttendanceRow;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.ClassroomMemberMapper;
import com.classroom.session.LoginSessionRegistry.SessionUser;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
public class AttendanceService {
    private static final int CLOSED = 0;
    private static final int OPEN = 1;
    private static final int VOID = 2;
    private static final Set<String> STATUSES = Set.of("present", "late", "excused", "absent");
    private final AttendanceBatchMapper batches;
    private final AttendanceRecordMapper records;
    private final ClassroomMemberMapper roster;
    private final ClassroomMemberService members;
    private final CheckinMapper checkins;
    private final M1ClassroomAccess classrooms;

    public AttendanceService(AttendanceBatchMapper batches, AttendanceRecordMapper records,
                             ClassroomMemberMapper roster, ClassroomMemberService members,
                             CheckinMapper checkins, M1ClassroomAccess classrooms) {
        this.batches = batches;
        this.records = records;
        this.roster = roster;
        this.members = members;
        this.checkins = checkins;
        this.classrooms = classrooms;
    }

    public List<BatchView> listBatches(Long teacherId, Long classroomId) {
        Classroom classroom = classrooms.owned(classroomId, teacherId);
        LocalDateTime now = M1Support.now();
        return classroomBatches(classroomId).stream().map(batch -> view(batch, classroom, now)).toList();
    }

    @Transactional
    public BatchView create(Long teacherId, CreateBatch request) {
        Classroom classroom = classrooms.lockOwned(request.classroomId(), teacherId);
        String lesson = M1Support.text(request.lessonNo(), "节次", 50, true);
        LocalDateTime now = M1Support.now();
        LocalDate date = request.signDate() == null ? now.toLocalDate() : request.signDate();
        String type = M1Support.trim(request.signType());
        if (!"code".equals(type) && !"manual".equals(type)) {
            throw new M1RequestException("签到方式须为限时口令或教师登记");
        }
        LocalDateTime expires = null;
        if ("code".equals(type)) {
            if (!date.equals(now.toLocalDate())) {
                throw new M1RequestException("限时口令批次的签到日期应为当天");
            }
            int minutes = request.durationMinutes() == null ? 10 : request.durationMinutes();
            if (minutes < 1 || minutes > 120) {
                throw new M1RequestException("有效时间须为 1 至 120 分钟");
            }
            if (classroomBatches(classroom.getId()).stream().anyMatch(batch -> codeOpen(batch, now))) {
                throw new M1RequestException("这节课已有有效的口令批次，请先结束它");
            }
            expires = now.plusMinutes(minutes);
        }

        AttendanceBatch batch = new AttendanceBatch();
        batch.setClassroomId(classroom.getId());
        batch.setLessonNo(lesson);
        batch.setSignDate(date);
        batch.setSignType(type);
        batch.setQrExpire(expires);
        batch.setStatus(OPEN);
        batches.insert(batch);
        for (var member : roster.roster(classroom.getId())) {
            records.insert(snapshot(batch.getId(), member.id(), member.userId(), member.studentNo(),
                member.studentName(), member.nickname()));
        }
        return view(batch, classroom, now);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void editBatch(Long teacherId, Long id, EditBatch request) {
        AttendanceBatch batch = lockOwnedBatch(teacherId, id);
        if (batch.getStatus() == VOID) {
            throw new M1RequestException("该批次已作废");
        }
        String lesson = request.lessonNo() == null ? batch.getLessonNo() :
            M1Support.text(request.lessonNo(), "节次", 50, true);
        if (Boolean.TRUE.equals(request.close())) {
            batch.setStatus(CLOSED);
        }
        batch.setLessonNo(lesson);
        batches.updateById(batch);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BatchRemoval removeBatch(Long teacherId, Long id) {
        AttendanceBatch batch = lockOwnedBatch(teacherId, id);
        long marked = records.selectCount(inBatch(id).ne("source", "roster"));
        if (marked > 0) {
            batch.setStatus(VOID);
            batches.updateById(batch);
            return new BatchRemoval(true);
        }
        records.delete(inBatch(id));
        batches.deleteById(id);
        return new BatchRemoval(false);
    }

    public M1Support.Page<AttendanceRow> list(
        Long teacherId, AttendanceFilter filter, String sortBy, int page, int pageSize
    ) {
        Comparator<AttendanceRow> order = switch (M1Support.trim(sortBy)) {
            case "studentNo" -> Comparator.comparing(AttendanceRow::studentNo,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "status" -> Comparator.comparing(AttendanceRow::status);
            case "signTime" -> Comparator.comparing(AttendanceRow::signTime,
                Comparator.nullsLast(Comparator.reverseOrder()));
            default -> Comparator.comparing(AttendanceRow::signDate,
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(
                    AttendanceRow::batchId, Comparator.reverseOrder());
        };
        return M1Support.page(filtered(teacherId, filter).stream()
            .sorted(order.thenComparing(AttendanceRow::id)).toList(), page, pageSize);
    }

    public AttendanceSummary stats(Long teacherId, AttendanceFilter filter) {
        List<AttendanceRow> effective = filtered(teacherId, filter).stream()
            .filter(row -> row.batchStatus() != VOID).toList();
        List<AttendanceRow> absent = effective.stream().filter(row -> "absent".equals(row.status())).toList();
        long present = effective.stream().filter(row -> "present".equals(row.status())).count();
        long late = effective.stream().filter(row -> "late".equals(row.status())).count();
        long excused = effective.size() - present - late - absent.size();
        return new AttendanceSummary(effective.size(), present, late, excused, absent.size(), absent);
    }

    public Wall wall(Long teacherId, Long id) {
        AttendanceBatch batch = requireBatch(id);
        Classroom classroom = classrooms.owned(batch.getClassroomId(), teacherId);
        List<WallPerson> signed = batch.getStatus() == VOID ? List.of() :
            records.list(classroom.getId(), id, null, null).stream()
                .filter(row -> arrived(row.status()))
                .sorted(Comparator.comparing(AttendanceRow::signTime, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(AttendanceRow::id))
                .map(row -> new WallPerson(row.studentName(), row.status(), row.signTime())).toList();
        return new Wall(view(batch, classroom, M1Support.now()), signed);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void mark(Long teacherId, MarkRequest request) {
        AttendanceBatch batch = lockOwnedBatch(teacherId, request.batchId());
        if (batch.getStatus() == VOID) {
            throw new M1RequestException("该批次已作废");
        }
        String status = M1Support.trim(request.status());
        if (!STATUSES.contains(status)) {
            throw new M1RequestException("考勤状态无效");
        }
        AttendanceRecord row;
        if (request.recordId() != null) {
            row = records.selectById(request.recordId());
            if (row == null || !batch.getId().equals(row.getBatchId())) {
                throw new M1RequestException("考勤明细不存在");
            }
        } else {
            ClassroomMember member = members.requireMember(batch.getClassroomId(), request.memberId());
            row = recordForMember(batch.getId(), member);
        }
        LocalDateTime signTime = null;
        if (arrived(status)) {
            signTime = row.getSignTime() == null ? M1Support.now() : row.getSignTime();
        }
        writeMark(row, status, "manual", signTime);
    }

    @Transactional
    public SignResult sign(SessionUser student, String code, Long requestedClassroomId) {
        Classroom classroom = classrooms.lockByCode(code);
        Long classroomId = classroom.getId();
        if (requestedClassroomId != null && !classroomId.equals(requestedClassroomId)) {
            throw new M1RequestException("口令与所选课堂不一致");
        }
        LocalDateTime now = M1Support.now();
        List<AttendanceBatch> history = classroomBatches(classroomId);
        AttendanceBatch current = history.stream().filter(batch -> codeOpen(batch, now))
            .findFirst().orElse(null);
        if (current == null && !history.isEmpty()) {
            throw new M1RequestException("该课堂暂无有效的口令签到批次，请联系老师");
        }
        Checkin first = checkins.selectOne(new QueryWrapper<Checkin>().eq("classroom_id", classroomId)
            .eq("student_id", student.userId()).orderByAsc("create_time", "id").last("LIMIT 1"));
        if (current == null && first != null) {
            throw new M1RequestException("你已经签到过了");
        }

        ClassroomMember membership = members.enrollLocked(classroomId, student);
        if (current != null) {
            AttendanceRecord row = recordForMember(current.getId(), membership);
            if (arrived(row.getStatus())) {
                throw new M1RequestException("你已经签到过了（本批次）");
            }
            if ("excused".equals(row.getStatus())) {
                throw new M1RequestException("本批次已登记请假，请联系老师");
            }
            writeMark(row, "present", "code", now);
        }

        // 课堂级签到只记首次，继续供现有答题入口、大屏及报表使用。
        if (first == null) {
            first = new Checkin();
            first.setClassroomId(classroomId);
            first.setStudentId(student.userId());
            first.setCreateTime(now);
            checkins.insert(first);
        }
        return new SignResult(first.getId(), classroomId, classroom.getName(), classroom.getCode(),
            student.userId(), student.realName(), now, current == null ? null : current.getId());
    }

    private List<AttendanceRow> filtered(Long teacherId, AttendanceFilter filter) {
        classrooms.owned(filter.classroomId(), teacherId);
        if (filter.batchId() != null && !filter.classroomId().equals(requireBatch(filter.batchId()).getClassroomId())) {
            throw new M1RequestException("考勤批次不存在");
        }
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new M1RequestException("起始日期不得晚于结束日期");
        }
        String status = M1Support.trim(filter.status());
        if (!status.isEmpty() && !STATUSES.contains(status)) {
            throw new M1RequestException("考勤状态无效");
        }
        String keyword = M1Support.trim(filter.student());
        return records.list(filter.classroomId(), filter.batchId(), filter.from(), filter.to()).stream()
            .filter(row -> status.isEmpty() || status.equals(row.status()))
            .filter(row -> M1Support.matches(row.studentName(), keyword)
                || M1Support.matches(row.studentNo(), keyword)).toList();
    }

    private AttendanceBatch lockOwnedBatch(Long teacherId, Long id) {
        AttendanceBatch existing = requireBatch(id);
        classrooms.lockOwned(existing.getClassroomId(), teacherId);
        return requireBatch(id);
    }

    private AttendanceBatch requireBatch(Long id) {
        AttendanceBatch batch = id == null ? null : batches.selectById(id);
        if (batch == null) {
            throw new M1RequestException("考勤批次不存在");
        }
        return batch;
    }

    private List<AttendanceBatch> classroomBatches(Long classroomId) {
        return batches.selectList(new QueryWrapper<AttendanceBatch>().eq("classroom_id", classroomId)
            .orderByDesc("sign_date", "id"));
    }

    private AttendanceRecord recordForMember(Long batchId, ClassroomMember member) {
        QueryWrapper<AttendanceRecord> lookup = inBatch(batchId).and(query -> {
            query.eq("member_id", member.getId());
            if (member.getUserId() != null) query.or().eq("student_id", member.getUserId());
        });
        AttendanceRecord row = records.selectOne(lookup);
        if (row == null) {
            return snapshot(batchId, member.getId(), member.getUserId(), member.getStudentNo(),
                member.getRosterName(), member.getNickname());
        }
        if (row.getStudentId() == null) {
            row.setStudentId(member.getUserId());
        }
        return row;
    }

    private static AttendanceRecord snapshot(Long batchId, Long memberId, Long studentId, String studentNo,
                                             String studentName, String nickname) {
        AttendanceRecord row = new AttendanceRecord();
        row.setBatchId(batchId);
        row.setMemberId(memberId);
        row.setStudentId(studentId);
        row.setStudentNo(studentNo);
        row.setStudentName(!M1Support.trim(nickname).isEmpty() ? nickname :
            (!M1Support.trim(studentName).isEmpty() ? studentName : "未填写姓名"));
        row.setStatus("absent");
        row.setSource("roster");
        return row;
    }

    private void writeMark(AttendanceRecord row, String status, String source, LocalDateTime signTime) {
        if (row.getId() == null) {
            row.setStatus(status);
            row.setSource(source);
            row.setSignTime(signTime);
            records.insert(row);
            return;
        }
        records.update(null, new UpdateWrapper<AttendanceRecord>().eq("id", row.getId())
            .set("student_id", row.getStudentId()).set("status", status).set("source", source)
            .set("sign_time", signTime));
    }

    private static QueryWrapper<AttendanceRecord> inBatch(Long id) {
        return new QueryWrapper<AttendanceRecord>().eq("batch_id", id);
    }

    private static boolean arrived(String status) {
        return "present".equals(status) || "late".equals(status);
    }

    private static boolean codeOpen(AttendanceBatch batch, LocalDateTime now) {
        return batch.getStatus() == OPEN && "code".equals(batch.getSignType())
            && batch.getQrExpire() != null && now.isBefore(batch.getQrExpire());
    }

    private static BatchView view(AttendanceBatch batch, Classroom classroom, LocalDateTime now) {
        boolean codeOpen = codeOpen(batch, now);
        return new BatchView(batch.getId(), classroom.getId(), classroom.getName(), batch.getLessonNo(),
            batch.getSignDate(), batch.getSignType(), batch.getQrExpire(), batch.getStatus(), codeOpen,
            codeOpen ? classroom.getCode() : null);
    }

    public record CreateBatch(Long classroomId, String lessonNo, LocalDate signDate, String signType,
                              Integer durationMinutes) {
    }

    public record EditBatch(String lessonNo, Boolean close) {
    }

    public record BatchRemoval(boolean voided) {
    }

    public record MarkRequest(Long batchId, Long recordId, Long memberId, String status) {
    }

    public record AttendanceFilter(Long classroomId, Long batchId, LocalDate from, LocalDate to,
                                   String student, String status) {
    }

    public record AttendanceSummary(int total, long present, long late, long excused, int absent,
                                    List<AttendanceRow> absentRows) {
    }

    public record BatchView(Long id, Long classroomId, String classroomName, String lessonNo, LocalDate signDate,
                            String signType, @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime expiresAt,
                            int status, boolean codeOpen, String code) {
    }

    public record WallPerson(String name, String status,
                             @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime signTime) {
    }

    public record Wall(BatchView batch, List<WallPerson> signed) {
    }

    public record SignResult(Long id, Long classroomId, String classroomName, String classroomCode, Long studentId,
                             String studentName, @JsonFormat(pattern = M1Support.DATE_TIME) LocalDateTime createTime,
                             Long batchId) {
    }
}
