package com.classroom.controller;

import org.springframework.security.access.prepost.PreAuthorize;

import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.m1.ClassroomFileService;
import com.classroom.m1.ClassroomFileService.EditFile;
import com.classroom.m1.ClassroomFileService.FileFilter;
import com.classroom.m1.M1Support;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@PreAuthorize("@ss.hasPermi('biz:file:access')")
@RequestMapping("/biz/file")
public class FileController {
    private final ClassroomFileService files;

    public FileController(ClassroomFileService files) {
        this.files = files;
    }

    @GetMapping("/list")
    public Result list(HttpServletRequest request, @RequestParam(required = false) Long classroomId,
                       @RequestParam(defaultValue = "") String type, @RequestParam(defaultValue = "") String uploader,
                       @RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String sha256,
                       @RequestParam(defaultValue = "time") String sortBy,
                       @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return Result.ok(files.list(AuthUtil.user(request), new FileFilter(classroomId, type, uploader, name, sha256),
            sortBy, page, pageSize));
    }

    @GetMapping("/summary")
    public Result summary(HttpServletRequest request, @RequestParam(required = false) Long classroomId,
                          @RequestParam(defaultValue = "") String type, @RequestParam(defaultValue = "") String uploader,
                          @RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String sha256) {
        return Result.ok(files.summary(AuthUtil.user(request), new FileFilter(classroomId, type, uploader, name, sha256)));
    }

    @GetMapping("/{id}")
    public Result detail(HttpServletRequest request, @PathVariable Long id) {
        return Result.ok(files.detail(AuthUtil.user(request), id));
    }

    @PostMapping("/upload")
    public Result upload(HttpServletRequest request, @RequestParam(required = false) Long classroomId,
                         @RequestParam(defaultValue = "private") String visibility, @RequestParam MultipartFile file) {
        var upload = files.upload(M1Support.teacherId(request), classroomId, visibility, file);
        return Result.ok(upload.duplicate() ? "该课堂已上传相同文件，已保留原文件" : "上传成功", upload);
    }

    @PutMapping("/{id}")
    public Result edit(HttpServletRequest request, @PathVariable Long id, @RequestBody EditFile body) {
        files.edit(M1Support.teacherId(request), id, body);
        return Result.ok("文件设置已保存", null);
    }

    @DeleteMapping("/{id}")
    public Result remove(HttpServletRequest request, @PathVariable Long id) {
        var removed = files.remove(M1Support.teacherId(request), id);
        return Result.ok(removed.deleted() ? "文件已删除" : "已解除引用，文件已保留", removed);
    }

    @PostMapping("/{id}/references")
    public Result link(HttpServletRequest request, @PathVariable Long id, @RequestBody LinkRequest body) {
        files.link(M1Support.teacherId(request), id, body.exerciseId());
        return Result.ok("已关联题目", null);
    }

    @DeleteMapping("/{id}/references/{referenceId}")
    public Result unlink(HttpServletRequest request, @PathVariable Long id, @PathVariable Long referenceId) {
        files.unlink(M1Support.teacherId(request), id, referenceId);
        return Result.ok("已解除引用", null);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(HttpServletRequest request, @PathVariable Long id) {
        var file = files.download(AuthUtil.user(request), id);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename(file.filename(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.APPLICATION_OCTET_STREAM).body(file.bytes());
    }

    public record LinkRequest(Long exerciseId) {
    }
}
