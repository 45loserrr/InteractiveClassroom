package com.classroom.m1;

import com.classroom.common.Result;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class M1ApiAdvice {
    @ExceptionHandler(M1RequestException.class)
    public Result rejected(M1RequestException error) {
        return Result.error(error.getMessage());
    }
}
