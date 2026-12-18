package com.classroom.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;





@Data
@NoArgsConstructor
@AllArgsConstructor
public class Result {

    
    private Integer code;

    
    private String msg;

    
    private Object data;

    public static Result ok(Object data) {
        return new Result(200, "成功", data);
    }

    public static Result ok(String msg, Object data) {
        return new Result(200, msg, data);
    }

    public static Result error(String msg) {
        return new Result(400, msg, null);
    }
}
