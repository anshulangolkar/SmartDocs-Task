package com.invoice.invoice_manager.config;

import com.invoice.invoice_manager.user.entity.User;
import com.invoice.invoice_manager.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${USER_EMAIL}")
    private final String email;

    @Value("${USER_PASS}")
    private final String password;

    @Value("${USER_NAME}")
    private final String name;

    public DataSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder, @Value("${USER_EMAIL}") String email,
                      @Value("${USER_PASS}") String password, @Value("${USER_NAME}") String name) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
        this.name = name;
    }


    @Override
    public void run(String... args) throws Exception {

        if(!userRepository.existsUserByEmail(email)){
            userRepository.save(User.builder()
                    .id(UUID.randomUUID())
                    .name(name)
                    .email(email)
                    .passwordHash(passwordEncoder.encode(password))
                    .createdAt(Instant.now())
                    .build());

        }
    }
}
