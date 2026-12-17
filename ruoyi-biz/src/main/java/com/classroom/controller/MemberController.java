package com.classroom.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.classroom.common.Result;
import com.classroom.m1.ClassroomMemberService;
import com.classroom.m1.ClassroomMemberService.CreateMember;
import com.classroom.m1.ClassroomMemberService.EditMember;
import com.classroom.m1.M1Support;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@PreAuthorize("@ss.hasPermi('biz:member:access')")
@RequestMapping("/biz/member")
public class MemberController {
    private final ClassroomMemberService members;

    public MemberController(ClassroomMemberService members) {
        this.members = members;
    }

    @GetMapping("/list")
    public Result list(HttpServletRequest request, @RequestParam Long classroomId,
                       @RequestParam(defaultValue = "") String studentNo, @RequestParam(defaultValue = "") String name,
                       @RequestParam(defaultValue = "") String role, @RequestParam(defaultValue = "") String source,
                       @RequestParam(defaultValue = "studentNo") String sortBy,
                       @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return Result.ok(members.list(M1Support.teacherId(request), classroomId,
            studentNo, name, role, source, sortBy, page, pageSize));
    }

    @GetMapping("/summary")
    public Result summary(HttpServletRequest request, @RequestParam Long classroomId) {
        return Result.ok(members.summary(M1Support.teacherId(request), classroomId));
    }

    @GetMapping("/{id}")
    public Result detail(HttpServletRequest request, @PathVariable Long id, @RequestParam Long classroomId) {
        return Result.ok(members.detail(M1Support.teacherId(request), classroomId, id));
    }

    @PostMapping
    public Result add(HttpServletRequest request, @RequestBody CreateMember body) {
        return Result.ok("已添加成员", members.add(M1Support.teacherId(request), body));
    }

    @PutMapping("/{id}")
    public Result edit(HttpServletRequest request, @PathVariable Long id, @RequestBody EditMember body) {
        members.edit(M1Support.teacherId(request), id, body);
        return Result.ok("已更新成员", null);
    }

    @DeleteMapping("/{id}")
    public Result remove(HttpServletRequest request, @PathVariable Long id, @RequestParam Long classroomId) {
        members.remove(M1Support.teacherId(request), classroomId, id);
        return Result.ok("已移出成员", null);
    }

    @PostMapping("/import")
    public Result importCsv(HttpServletRequest request, @RequestParam Long classroomId, @RequestParam MultipartFile file) {
        return Result.ok(members.importCsv(M1Support.teacherId(request), classroomId, file));
    }

    @PostMapping("/join")
    public Result join(HttpServletRequest request, @RequestBody JoinRequest body) {
        return Result.ok("已加入课堂", members.joinByCode(M1Support.student(request), body.code()));
    }

    public record JoinRequest(String code) {
    }
}
