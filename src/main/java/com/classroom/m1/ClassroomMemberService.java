package com.classroom.m1;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.classroom.entity.Classroom;
import com.classroom.entity.ClassroomMember;
import com.classroom.entity.User;
import com.classroom.mapper.ClassroomMemberMapper;
import com.classroom.mapper.ClassroomMemberMapper.MemberActivity;
import com.classroom.mapper.ClassroomMemberMapper.MemberRow;
import com.classroom.mapper.UserMapper;
import com.classroom.session.LoginSessionRegistry.SessionUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
public class ClassroomMemberService {
    private static final Set<String> ROLES = Set.of("student", "assistant", "audit");
    private static final Comparator<String> BY_TEXT = Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);
    private final ClassroomMemberMapper members;
    private final UserMapper users;
    private final M1ClassroomAccess classrooms;

    public ClassroomMemberService(ClassroomMemberMapper members, UserMapper users, M1ClassroomAccess classrooms) {
        this.members = members;
        this.users = users;
        this.classrooms = classrooms;
    }

    public M1Support.Page<MemberRow> list(
        Long teacherId, Long classroomId, String studentNo, String name, String role,
        String source, String sortBy, int page, int pageSize
    ) {
        classrooms.owned(classroomId, teacherId);
        Comparator<MemberRow> order = switch (M1Support.trim(sortBy)) {
            case "name" -> Comparator.comparing(MemberRow::studentName, BY_TEXT);
            case "joined" -> Comparator.comparing(MemberRow::joinTime).reversed();
            default -> Comparator.comparing(MemberRow::studentNo, BY_TEXT);
        };
        String numberFilter = M1Support.trim(studentNo);
        String nameFilter = M1Support.trim(name);
        String roleFilter = M1Support.trim(role);
        String sourceFilter = M1Support.trim(source);
        List<MemberRow> rows = members.roster(classroomId).stream()
            .filter(row -> M1Support.matches(row.studentNo(), numberFilter))
            .filter(row -> M1Support.matches(row.studentName(), nameFilter)
                        || M1Support.matches(row.nickname(), nameFilter))
            .filter(row -> roleFilter.isEmpty() || roleFilter.equals(row.role()))
            .filter(row -> sourceFilter.isEmpty() || sourceFilter.equals(row.source()))
            .sorted(order.thenComparing(MemberRow::id)).toList();
        return M1Support.page(rows, page, pageSize);
    }

    public MemberSummary summary(Long teacherId, Long classroomId) {
        classrooms.owned(classroomId, teacherId);
        List<MemberRow> rows = members.roster(classroomId);
        long bound = rows.stream().filter(row -> row.userId() != null).count();
        long active = rows.stream().filter(MemberRow::active).count();
        return new MemberSummary(rows.size(), bound, active, countSource(rows, "manual"),
            countSource(rows, "import"), countSource(rows, "code"));
    }

    public MemberDetail detail(Long teacherId, Long classroomId, Long id) {
        classrooms.owned(classroomId, teacherId);
        MemberRow row = members.roster(classroomId).stream()
            .filter(item -> item.id().equals(id)).findFirst()
            .orElseThrow(() -> new M1RequestException("成员不存在"));
        MemberActivity activity = row.userId() == null ? new MemberActivity(0, 0, 0)
            : members.activity(classroomId, row.userId());
        return new MemberDetail(row, activity);
    }

    @Transactional
    public Long add(Long teacherId, CreateMember request) {
        classrooms.lockOwned(request.classroomId(), teacherId);
        return insert(request, "manual").getId();
    }

    @Transactional
    public void edit(Long teacherId, Long id, EditMember request) {
        classrooms.lockOwned(request.classroomId(), teacherId);
        ClassroomMember row = requireMember(request.classroomId(), id);
        String nickname = M1Support.text(request.nickname(), "课堂昵称", 50, false);
        members.update(null, new UpdateWrapper<ClassroomMember>().eq("id", row.getId())
            .set("role", memberRole(request.role())).set("nickname", nickname));
    }

    @Transactional
    public void remove(Long teacherId, Long classroomId, Long id) {
        classrooms.lockOwned(classroomId, teacherId);
        members.deleteById(requireMember(classroomId, id).getId());
    }

    @Transactional
    public ImportResult importCsv(Long teacherId, Long classroomId, MultipartFile file) {
        List<List<String>> rows = MemberCsv.read(file);
        if (rows.isEmpty() || rows.get(0).size() < 2 || !header(rows.get(0))) {
            throw new M1RequestException("CSV 表头前两列应为学号、姓名，请使用页面模板");
        }
        classrooms.lockOwned(classroomId, teacherId);
        int inserted = 0;
        List<ImportError> errors = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }
            try {
                if (row.size() < 2 || row.size() > 5) {
                    throw new M1RequestException("每条记录应有 2 至 5 列");
                }
                insert(new CreateMember(classroomId, column(row, 0), column(row, 1),
                    column(row, 2), column(row, 3), column(row, 4)), "import");
                inserted++;
            } catch (M1RequestException error) {
                errors.add(new ImportError(i + 1, column(row, 0), error.getMessage()));
            }
        }
        return new ImportResult(inserted + errors.size(), inserted, errors.size(), errors);
    }

    @Transactional
    public JoinedClassroom joinByCode(SessionUser user, String code) {
        Classroom classroom = classrooms.lockByCode(code);
        enrollLocked(classroom.getId(), user);
        return new JoinedClassroom(classroom.getId(), classroom.getName());
    }

    /** 调用方持有课堂行锁。已有名单时优先绑定原记录。 */
    public ClassroomMember enrollLocked(Long classroomId, SessionUser user) {
        ClassroomMember existing = members.selectOne(inClassroom(classroomId).eq("user_id", user.userId()));
        if (existing != null) {
            return existing;
        }
        ClassroomMember rosterEntry = members.selectOne(inClassroom(classroomId)
            .eq("expected_username", user.username()));
        if (rosterEntry != null) {
            if (rosterEntry.getUserId() != null) {
                throw new M1RequestException("名单账号已被绑定，请联系老师");
            }
            rosterEntry.setUserId(user.userId());
            members.updateById(rosterEntry);
            return rosterEntry;
        }

        ClassroomMember member = new ClassroomMember();
        member.setClassroomId(classroomId);
        member.setUserId(user.userId());
        member.setExpectedUsername(user.username());
        Long numberUsed = members.selectCount(inClassroom(classroomId).eq("student_no", user.username()));
        member.setStudentNo(numberUsed == 0 ? user.username() : null);
        member.setRosterName(user.realName());
        member.setRole("student");
        member.setSource("code");
        member.setJoinTime(M1Support.now());
        members.insert(member);
        return member;
    }

    public ClassroomMember requireMember(Long classroomId, Long memberId) {
        ClassroomMember row = memberId == null ? null : members.selectById(memberId);
        if (row == null || !classroomId.equals(row.getClassroomId())) {
            throw new M1RequestException("课堂成员不存在");
        }
        return row;
    }

    private ClassroomMember insert(CreateMember request, String source) {
        String studentNo = M1Support.text(request.studentNo(), "学号", 50, true);
        String studentName = M1Support.text(request.studentName(), "姓名", 50, true);
        String username = M1Support.text(request.username(), "账号", 50, false);
        username = username.isEmpty() ? studentNo : username;
        String nickname = M1Support.text(request.nickname(), "课堂昵称", 50, false);
        String role = memberRole(request.role());
        Long classroomId = request.classroomId();

        if (members.selectCount(inClassroom(classroomId).eq("student_no", studentNo)) > 0) {
            throw new M1RequestException("学号已在名单中");
        }
        if (members.selectCount(inClassroom(classroomId).eq("expected_username", username)) > 0) {
            throw new M1RequestException("账号已在名单中");
        }

        List<User> matches = users.selectList(new QueryWrapper<User>()
            .select("id", "username", "role", "status").eq("username", username));
        if (matches.size() > 1) {
            throw new M1RequestException("存在重名账号，请联系管理员");
        }
        User account = matches.isEmpty() ? null : matches.get(0);
        if (account != null) {
            if (!"student".equals(account.getRole()) || !Integer.valueOf(1).equals(account.getStatus())) {
                throw new M1RequestException("只能关联启用的学生账号");
            }
            if (members.selectCount(inClassroom(classroomId).eq("user_id", account.getId())) > 0) {
                throw new M1RequestException("该学生账号已加入课堂");
            }
        }

        ClassroomMember row = new ClassroomMember();
        row.setClassroomId(classroomId);
        row.setUserId(account == null ? null : account.getId());
        row.setStudentNo(studentNo);
        row.setRosterName(studentName);
        row.setExpectedUsername(username);
        row.setNickname(nickname);
        row.setRole(role);
        row.setSource(source);
        row.setJoinTime(M1Support.now());
        members.insert(row);
        return row;
    }

    private static QueryWrapper<ClassroomMember> inClassroom(Long classroomId) {
        return new QueryWrapper<ClassroomMember>().eq("classroom_id", classroomId);
    }

    private static long countSource(List<MemberRow> rows, String source) {
        return rows.stream().filter(row -> source.equals(row.source())).count();
    }

    private static String memberRole(String value) {
        String role = M1Support.trim(value);
        role = switch (role) {
            case "", "学生" -> "student";
            case "助教" -> "assistant";
            case "旁听" -> "audit";
            default -> role;
        };
        if (!ROLES.contains(role)) {
            throw new M1RequestException("角色须为学生、助教或旁听");
        }
        return role;
    }

    private static boolean header(List<String> row) {
        String number = column(row, 0).strip();
        String name = column(row, 1).strip();
        return ("学号".equals(number) && "姓名".equals(name))
            || ("studentNo".equalsIgnoreCase(number) && "studentName".equalsIgnoreCase(name));
    }

    private static String column(List<String> row, int column) {
        return column < row.size() ? row.get(column) : "";
    }

    public record CreateMember(Long classroomId, String studentNo, String studentName, String username,
                               String role, String nickname) {
    }

    public record EditMember(Long classroomId, String role, String nickname) {
    }

    public record JoinedClassroom(Long classroomId, String classroomName) {
    }

    public record MemberSummary(int total, long bound, long active, long manual, long imported, long code) {
    }

    public record MemberDetail(MemberRow member, MemberActivity activity) {
    }

    public record ImportError(int row, String studentNo, String reason) {
    }

    public record ImportResult(int total, int inserted, int skipped, List<ImportError> errors) {
    }
}
