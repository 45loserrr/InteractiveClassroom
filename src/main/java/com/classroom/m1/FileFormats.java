package com.classroom.m1;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.ZipFile;

final class FileFormats {
    private FileFormats() {
    }

    static String filename(String value) {
        String supplied = M1Support.trim(value).replace('\\', '/');
        String name = M1Support.text(supplied.substring(supplied.lastIndexOf('/') + 1), "文件名", 200, true);
        if (name.chars().anyMatch(Character::isISOControl)) {
            throw new M1RequestException("文件名含有无效字符");
        }
        return name;
    }

    static String validate(String name, byte[] bytes) {
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (!name.contains(".")) {
            throw new M1RequestException("文件名需要扩展名");
        }
        boolean valid = switch (extension) {
            case "pdf" -> starts(bytes, '%', 'P', 'D', 'F', '-');
            case "docx", "xlsx", "pptx" -> starts(bytes, 'P', 'K', 3, 4);
            case "doc", "xls", "ppt" -> starts(bytes, 0xd0, 0xcf, 0x11, 0xe0, 0xa1, 0xb1, 0x1a, 0xe1);
            case "jpg", "jpeg" -> starts(bytes, 0xff, 0xd8, 0xff);
            case "png" -> starts(bytes, 0x89, 'P', 'N', 'G', 13, 10, 26, 10);
            case "txt", "csv" -> isText(bytes);
            default -> throw new M1RequestException("支持 PDF、Office 文档、JPG、PNG、UTF-8 TXT 和 CSV");
        };
        if (!valid) {
            throw new M1RequestException("文件内容与扩展名不匹配");
        }
        return extension;
    }

    static void validateOfficePackage(String type, Path file) {
        String required = switch (type) {
            case "docx" -> "word/document.xml";
            case "xlsx" -> "xl/workbook.xml";
            case "pptx" -> "ppt/presentation.xml";
            default -> null;
        };
        if (required == null) return;
        try (ZipFile archive = new ZipFile(file.toFile())) {
            if (archive.getEntry("[Content_Types].xml") == null || archive.getEntry(required) == null) {
                throw new M1RequestException("Office 文档内容与扩展名不匹配");
            }
        } catch (IOException error) {
            throw new M1RequestException("Office 文档无法读取");
        }
    }

    private static boolean starts(byte[] bytes, int... header) {
        if (bytes.length < header.length) return false;
        for (int i = 0; i < header.length; i++) {
            if ((bytes[i] & 0xff) != header[i]) return false;
        }
        return true;
    }

    private static boolean isText(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).chars()
                .noneMatch(ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t');
        } catch (CharacterCodingException error) {
            return false;
        }
    }
}
