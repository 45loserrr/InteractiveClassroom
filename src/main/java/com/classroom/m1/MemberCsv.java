package com.classroom.m1;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.multipart.MultipartFile;

final class MemberCsv {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_ROWS = 1000;

    private MemberCsv() {
    }

    static List<List<String>> read(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new M1RequestException("请选择 1 MB 以内的 CSV 名单");
        }
        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (IOException error) {
            throw new M1RequestException("读取失败，请将名单另存为 UTF-8 CSV");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        return parse(content);
    }

    private static List<List<String>> parse(String content) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        boolean afterQuote = false;
        for (int i = 0; i < content.length(); i++) {
            char character = content.charAt(i);
            if (quoted) {
                if (character != '"') {
                    value.append(character);
                } else if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = false;
                    afterQuote = true;
                }
            } else if (character == ',' || character == '\r' || character == '\n') {
                row.add(value.toString());
                value.setLength(0);
                afterQuote = false;
                if (character != ',') {
                    rows.add(row);
                    row = new ArrayList<>();
                    if (character == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    if (rows.size() > MAX_ROWS + 1) {
                        throw new M1RequestException("每次最多导入 1000 条名单");
                    }
                }
            } else if (character == '"' && value.isEmpty() && !afterQuote) {
                quoted = true;
            } else if (character == '"' || afterQuote) {
                throw new M1RequestException("CSV 引号格式错误，第 " + (rows.size() + 1) + " 条记录");
            } else {
                value.append(character);
            }
        }
        if (quoted) {
            throw new M1RequestException("CSV 最后一条记录的引号未闭合");
        }
        if (!row.isEmpty() || !value.isEmpty() || afterQuote) {
            row.add(value.toString());
            rows.add(row);
        }
        if (rows.size() > MAX_ROWS + 1) {
            throw new M1RequestException("每次最多导入 1000 条名单");
        }
        return rows;
    }
}
