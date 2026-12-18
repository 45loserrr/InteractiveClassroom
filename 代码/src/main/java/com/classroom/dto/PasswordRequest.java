package com.classroom.dto;

public record PasswordRequest(Long userId, String oldPassword, String newPassword) {
}
