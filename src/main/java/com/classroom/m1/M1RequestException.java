package com.classroom.m1;

/** 教师或学生可以在页面上处理的业务校验错误。 */
public class M1RequestException extends RuntimeException {
    public M1RequestException(String message) {
        super(message);
    }
}
