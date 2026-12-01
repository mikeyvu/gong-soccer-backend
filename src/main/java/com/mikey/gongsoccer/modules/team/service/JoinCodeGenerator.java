package com.mikey.gongsoccer.modules.team.service;

import com.mikey.gongsoccer.modules.team.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Locale;

// Join codes look like GS-7K4Q: no look-alike characters (0/O, 1/I/L), so they're easy to read out
@Component
@RequiredArgsConstructor
public class JoinCodeGenerator {
    static final String PREFIX = "GS-";
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int LENGTH = 4;
    private static final int MAX_ATTEMPTS = 10;

    private final SecureRandom random = new SecureRandom();
    private final TeamRepository teamRepository;

    // 31^4 ≈ 923k codes; the unique constraint on teams.join_code is the final guard
    public String generateUnique() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = generate();
            if (!teamRepository.existsByJoinCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique join code");
    }

    // Accepts what a user typed: any case, surrounding spaces, with or without the GS- prefix
    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String code = input.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            return null;
        }
        return code.startsWith(PREFIX) ? code : PREFIX + code;
    }

    private String generate() {
        StringBuilder code = new StringBuilder(PREFIX);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
