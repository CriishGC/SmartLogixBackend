package com.smartlogix.auth.dto;



public record RegisterResponse(
        String username,
        String email,
        String role,
        String message
) {}