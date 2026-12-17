package com.classroom.m1;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.classroom.entity.ClassroomFileReference;
import com.classroom.entity.Exercise;
import com.classroom.entity.StoredFile;
import com.classroom.mapper.ClassroomFileReferenceMapper;
import com.classroom.mapper.ClassroomFileReferenceMapper.ReferenceRow;
import com.classroom.mapper.ExerciseMapper;
import com.classroom.mapper.StoredFileMapper;
import com.classroom.mapper.StoredFileMapper.FileRow;
import com.classroom.session.LoginSessionRegistry.SessionUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ClassroomFileService {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(ClassroomFileService.class);
    private final StoredFileMapper files;
    private final ClassroomFileReferenceMapper references;
    private final ExerciseMapper exercises;
    private final M1ClassroomAccess classrooms;
    private final Path directory;
    private final long maxUploadBytes;

    public ClassroomFileService(StoredFileMapper files, ClassroomFileReferenceMapper references,
                                ExerciseMapper exercises, M1ClassroomAccess classrooms,
                                @Value("${classroom.files.directory:}") String configured,
                                @Value("${spring.servlet.multipart.max-file-size:1MB}") DataSize uploadLimit) {
        this.files = files;
        this.references = references;
        this.exercises = exercises;
        this.classrooms = classrooms;
        this.directory = (configured.isBlank() ? Path.of(System.getProperty("user.home"), ".interactive-classroom", "files")
            : Path.of(configured)).toAbsolutePath().normalize();
        this.maxUploadBytes = uploadLimit.isNegative() ? MAX_BYTES : Math.min(MAX_BYTES, uploadLimit.toBytes());
    }

    public M1Support.Page<FileRow> list(SessionUser user, FileFilter filter, String sortBy, int page, int pageSize) {
        Comparator<FileRow> order = switch (M1Support.trim(sortBy)) {
            case "name" -> Comparator.comparing(FileRow::name, String.CASE_INSENSITIVE_ORDER);
            case "size" -> Comparator.comparingLong(FileRow::size).reversed();
            case "downloads" -> Comparator.comparingInt(FileRow::downloads).reversed();
            default -> Comparator.comparing(FileRow::createTime).reversed();
        };
        List<FileRow> rows = filtered(user, filter).stream()
            .sorted(order.thenComparing(FileRow::id, Comparator.reverseOrder())).toList();
        return M1Support.page(rows, page, pageSize);
    }

    public FileSummary summary(SessionUser user, FileFilter filter) {
        List<FileRow> rows = filtered(user, filter);
        Map<String, Long> bytesByType = new LinkedHashMap<>();
        for (FileRow row : rows) {
            bytesByType.merge(row.type() == null ? "未标注" : row.type(), row.size(), Long::sum);
        }
        return new FileSummary(rows.size(), rows.stream().mapToLong(FileRow::size).sum(),
            rows.stream().mapToLong(FileRow::downloads).sum(), bytesByType, maxUploadBytes);
    }

    public FileDetail detail(SessionUser user, Long id) {
        boolean teacher = "teacher".equals(user.role());
        List<FileRow> rows = files.visible(user.userId(), teacher, null, id);
        if (rows.isEmpty()) {
            throw new M1RequestException("文件不存在或无权查看");
        }
        return new FileDetail(rows.get(0), teacher ? references.references(id) : List.of());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UploadResult upload(Long teacherId, Long classroomId, String visibility, MultipartFile part) {
        validateScope(teacherId, classroomId, visibility);
        if (part == null || part.isEmpty() || part.getSize() > maxUploadBytes) {
            throw new M1RequestException("请选择非空文件，并检查页面显示的上传大小限制");
        }
        String name = FileFormats.filename(part.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = part.getBytes();
        } catch (IOException error) {
            throw new M1RequestException("读取上传文件失败");
        }
        String type = FileFormats.validate(name, bytes);
        String hash = sha256(bytes);

        if (files.lockUploader(teacherId) == null) {
            throw new M1RequestException("上传人账号已不存在");
        }
        QueryWrapper<StoredFile> duplicates = new QueryWrapper<StoredFile>()
            .eq("uploader_id", teacherId).eq("sha256", hash).orderByAsc("id").last("LIMIT 1 FOR UPDATE");
        if (classroomId == null) {
            duplicates.isNull("classroom_id");
        } else {
            duplicates.eq("classroom_id", classroomId);
        }
        // MyBatis-Plus 3.5.18 的 selectOne 会自动追加 LIMIT，带 FOR UPDATE 的 SQL 必须用 selectList 取第一条。
        List<StoredFile> dupRows = files.selectList(duplicates);
        StoredFile duplicate = dupRows.isEmpty() ? null : dupRows.get(0);
        if (duplicate != null && Files.isRegularFile(path(duplicate.getPath()), LinkOption.NOFOLLOW_LINKS)) {
            FileFormats.validateOfficePackage(type, path(duplicate.getPath()));
            return new UploadResult(duplicate.getId(), duplicate.getName(), true);
        }

        Path destination = writeFile(bytes);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) deleteQuietly(destination);
            }
        });
        FileFormats.validateOfficePackage(type, destination);

        StoredFile file = new StoredFile();
        file.setClassroomId(classroomId);
        file.setUploaderId(teacherId);
        file.setName(name);
        file.setPath(destination.getFileName().toString());
        file.setSize((long) bytes.length);
        file.setType(type);
        file.setVisibility(visibility);
        file.setSha256(hash);
        file.setDownloads(0);
        file.setCreateTime(M1Support.now());
        files.insert(file);
        return new UploadResult(file.getId(), name, false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void edit(Long teacherId, Long id, EditFile request) {
        StoredFile file = ownedLocked(teacherId, id);
        validateScope(teacherId, request.classroomId(), request.visibility());
        if (!java.util.Objects.equals(file.getClassroomId(), request.classroomId())
            && references.selectCount(forFile(id)) > 0) {
            throw new M1RequestException("文件还有题目引用，请先解绑再修改归属");
        }
        files.update(null, new UpdateWrapper<StoredFile>().eq("id", id)
            .set("classroom_id", request.classroomId()).set("visibility", request.visibility()));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Removal remove(Long teacherId, Long id) {
        StoredFile file = ownedLocked(teacherId, id);
        long removedReferences = references.delete(forFile(id));
        if (removedReferences > 0) {
            return new Removal(false, removedReferences);
        }

        Path stored = path(file.getPath());
        files.deleteById(id);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteQuietly(stored);
            }
        });
        return new Removal(true, 0);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void link(Long teacherId, Long id, Long exerciseId) {
        StoredFile file = ownedLocked(teacherId, id);
        Exercise exercise = exerciseId == null ? null : exercises.selectById(exerciseId);
        if (exercise == null || file.getClassroomId() == null ||
            !file.getClassroomId().equals(exercise.getClassroomId())) {
            throw new M1RequestException("请选择文件所属课堂的题目");
        }
        if (references.selectCount(forFile(id).eq("exercise_id", exerciseId)) > 0) {
            return;
        }
        ClassroomFileReference reference = new ClassroomFileReference();
        reference.setFileId(id);
        reference.setExerciseId(exerciseId);
        reference.setCreateTime(M1Support.now());
        references.insert(reference);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void unlink(Long teacherId, Long id, Long referenceId) {
        ownedLocked(teacherId, id);
        if (references.delete(forFile(id).eq("id", referenceId)) == 0) {
            throw new M1RequestException("文件引用不存在");
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Download download(SessionUser user, Long id) {
        StoredFile file = lock(id);
        boolean allowed = "teacher".equals(user.role()) ? user.userId().equals(file.getUploaderId()) :
            !files.visible(user.userId(), false, null, id).isEmpty();
        if (!allowed) {
            throw new M1RequestException("文件不存在或无权下载");
        }
        Path stored = path(file.getPath());
        try {
            if (!Files.isRegularFile(stored, LinkOption.NOFOLLOW_LINKS) || Files.size(stored) > MAX_BYTES) {
                throw new M1RequestException("文件内容不可用");
            }
            byte[] bytes = Files.readAllBytes(stored);
            files.update(null, new UpdateWrapper<StoredFile>().eq("id", id)
                .setSql("downloads = downloads + 1"));
            return new Download(file.getName(), bytes);
        } catch (IOException error) {
            LOG.warn("Reading classroom file {} failed", id, error);
            throw new M1RequestException("读取文件失败");
        }
    }

    private List<FileRow> filtered(SessionUser user, FileFilter filter) {
        String name = M1Support.trim(filter.name());
        String type = M1Support.trim(filter.type()).toLowerCase(Locale.ROOT);
        String uploader = M1Support.trim(filter.uploader());
        String hash = M1Support.trim(filter.sha256());
        return files.visible(user.userId(), "teacher".equals(user.role()), filter.classroomId(), null).stream()
            .filter(row -> M1Support.matches(row.name(), name))
            .filter(row -> type.isEmpty() || type.equals(row.type()))
            .filter(row -> M1Support.matches(row.uploader(), uploader))
            .filter(row -> M1Support.matches(row.sha256(), hash)).toList();
    }

    private void validateScope(Long teacherId, Long classroomId, String visibility) {
        if (!"private".equals(visibility) && !"classroom".equals(visibility)) {
            throw new M1RequestException("可见范围须为仅自己或课堂成员");
        }
        if (classroomId != null) {
            classrooms.owned(classroomId, teacherId);
        } else if ("classroom".equals(visibility)) {
            throw new M1RequestException("向课堂共享前请先选择所属课堂");
        }
    }

    private StoredFile ownedLocked(Long teacherId, Long id) {
        StoredFile file = lock(id);
        if (!teacherId.equals(file.getUploaderId())) {
            throw new M1RequestException("文件不存在或无权操作");
        }
        return file;
    }

    private StoredFile lock(Long id) {
        List<StoredFile> rows = files.selectList(new QueryWrapper<StoredFile>().eq("id", id).last("FOR UPDATE"));
        StoredFile file = rows.isEmpty() ? null : rows.get(0);
        if (file == null) {
            throw new M1RequestException("文件不存在或无权操作");
        }
        return file;
    }

    private Path path(String storageName) {
        try {
            Path name = Path.of(storageName);
            if (name.isAbsolute() || name.getNameCount() != 1 ||
                ".".equals(storageName) || "..".equals(storageName)) {
                throw new M1RequestException("文件路径不可用");
            }
            Path child = directory.resolve(name).normalize();
            if (!directory.equals(child.getParent())) {
                throw new M1RequestException("文件路径不可用");
            }
            return child;
        } catch (InvalidPathException error) {
            throw new M1RequestException("文件路径不可用");
        }
    }

    private Path writeFile(byte[] bytes) {
        Path destination = null;
        try {
            Files.createDirectories(directory);
            destination = Files.createTempFile(directory, "classroom-", ".bin");
            return Files.write(destination, bytes, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException error) {
            if (destination != null) deleteQuietly(destination);
            LOG.warn("Writing classroom file failed", error);
            throw new M1RequestException("保存文件失败");
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException error) {
            LOG.warn("Cleaning up a classroom file failed", error);
        }
    }

    private static QueryWrapper<ClassroomFileReference> forFile(Long fileId) {
        return new QueryWrapper<ClassroomFileReference>().eq("file_id", fileId);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    public record EditFile(Long classroomId, String visibility) {
    }

    public record FileFilter(Long classroomId, String type, String uploader, String name, String sha256) {
    }

    public record FileSummary(int count, long bytes, long downloads, Map<String, Long> bytesByType, long maxBytes) {
    }

    public record FileDetail(FileRow file, List<ReferenceRow> references) {
    }

    public record UploadResult(Long id, String name, boolean duplicate) {
    }

    public record Removal(boolean deleted, long detachedReferences) {
    }

    public record Download(String filename, byte[] bytes) {
    }
}
