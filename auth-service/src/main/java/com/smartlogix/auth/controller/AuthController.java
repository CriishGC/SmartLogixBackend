package com.smartlogix.auth.controller;

import com.smartlogix.auth.dto.AuthRequest;
import com.smartlogix.auth.dto.AuthResponse;
import com.smartlogix.auth.dto.RegisterRequest;
import com.smartlogix.auth.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    
    @Autowired
    private AuthService authService;

    // Mantenemos tu endpoint de login tal como debia estar
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody AuthRequest request) {
        AuthResponse response = authService.authenticate(request);
        return ResponseEntity.ok(response);
    }

    // Agregamos el NUEVO endpoint de registro
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request) {
        try {
            authService.registerUser(request);
            return ResponseEntity.ok().body("{\"message\": \"Usuario registrado correctamente\"}");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("{\"message\": \"" + e.getMessage() + "\"}");
        }
    }
}