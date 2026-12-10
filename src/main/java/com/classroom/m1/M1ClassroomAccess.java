package com.classroom.m1;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.entity.Classroom;
import com.classroom.mapper.CheckinMapper;
import com.classroom.mapper.ClassroomMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class M1ClassroomAccess {
    private final ClassroomMapper classrooms;
    private final CheckinMapper checkins;

    public M1ClassroomAccess(ClassroomMapper classrooms, CheckinMapper checkins) {
        this.classrooms = classrooms;
        this.checkins = checkins;
    }

    public Classroom owned(Long classroomId, Long teacherId) {
        Classroom classroom = classroomId == null ? null : classrooms.selectById(classroomId);
        if (classroom == null || !teacherId.equals(classroom.getTeacherId())) {
            throw new M1RequestException("课堂不存在或无权操作");
        }
        return classroom;
    }

    /** 必须在事务内调用。同一课堂的名单和签到写入使用同一把行锁。 */
    public Classroom lockOwned(Long classroomId, Long teacherId) {
        if (classroomId == null || checkins.lockClassroom(classroomId) == null) {
            throw new M1RequestException("课堂不存在或无权操作");
        }
        return owned(classroomId, teacherId);
    }

    /** 必须在事务内调用。 */
    public Classroom lockByCode(String value) {
        String code = M1Support.trim(value).toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9]{6}")) {
            throw new M1RequestException("请输入正确的 6 位课堂口令");
        }
        List<Classroom> rows = classrooms.selectList(new QueryWrapper<Classroom>()
            .eq("code", code).last("FOR UPDATE"));
        if (rows.size() != 1) {
            throw new M1RequestException("课堂口令无效");
        }
        return rows.get(0);
    }
}
