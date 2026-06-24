package com.smartlogix.auth.service;

import com.smartlogix.auth.domain.UserEntity;
import com.smartlogix.auth.dto.AuthRequest;
import com.smartlogix.auth.dto.AuthResponse;
import com.smartlogix.auth.dto.RegisterRequest;
import com.smartlogix.auth.repository.UserRepository;
import com.smartlogix.auth.security.JwtProvider; // Importacion del generador de tokens
import com.smartlogix.auth.strategy.AuthStrategyResolver;
import com.smartlogix.auth.strategy.AuthenticationStrategy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final AuthStrategyResolver authStrategyResolver;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // Inyectamos el JwtProvider directamente sin tocar el constructor para evitar errores
    @Autowired
    private JwtProvider jwtProvider;

    // Mantenemos TU constructor original exactamente como estaba
    @Autowired
    public AuthService(AuthStrategyResolver authStrategyResolver, UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.authStrategyResolver = authStrategyResolver;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public AuthResponse authenticate(AuthRequest request) {
        AuthenticationStrategy strategy = authStrategyResolver.resolve(request.getCredential());
        
        UserEntity authenticatedUser = strategy.authenticate(request.getCredential(), request.getPassword());
        
        // Obtenemos el rol o asignamos uno por defecto
        String userRole = authenticatedUser.getRole() != null ? String.valueOf(authenticatedUser.getRole()) : "ROLE_USER";
        
        // Generamos el token REAL
        String realToken = jwtProvider.generateToken(authenticatedUser.getUsername(), userRole);
        
        AuthResponse response = new AuthResponse();
        response.setUsername(authenticatedUser.getUsername());
        response.setRole(userRole); 
        response.setToken(realToken); // Entregamos el token real al frontend
        response.setTokenType("Bearer");
        response.setExpiresInMs(jwtProvider.getExpirationMs());
        
        return response;
    }

    public void registerUser(RegisterRequest request) {
        if (userRepository.findByUsername(request.getUsername()).isPresent()) {
            throw new RuntimeException("El nombre de usuario ya esta en uso");
        }
        
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new RuntimeException("El correo electronico ya esta registrado");
        }

        UserEntity newUser = new UserEntity();
        newUser.setUsername(request.getUsername());
        newUser.setEmail(request.getEmail());
        newUser.setPassword(passwordEncoder.encode(request.getPassword()));
        
        userRepository.save(newUser);
    }
}