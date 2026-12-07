package com.inventiq.service;

import com.inventiq.dto.AuthResponse;
import com.inventiq.entity.OAuthLoginCode;
import com.inventiq.entity.User;
import com.inventiq.exception.UnauthorizedException;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.OAuthLoginCodeRepository;
import com.inventiq.security.JwtTokenProvider;
import com.inventiq.util.HashUtils;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class OAuthLoginCodeService {

    private static final Duration CODE_LIFETIME = Duration.ofSeconds(60);

    private final OAuthLoginCodeRepository codeRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final EntityMapper mapper;

    public OAuthLoginCodeService(
            OAuthLoginCodeRepository codeRepository,
            JwtTokenProvider jwtTokenProvider,
            EntityMapper mapper) {
        this.codeRepository = codeRepository;
        this.jwtTokenProvider = jwtTokenProvider;
        this.mapper = mapper;
    }

    @Transactional
    public String issueCode(User user) {
        Instant now = Instant.now();
        codeRepository.deleteExpiredBefore(now);

        String rawCode = HashUtils.generateSecureToken();
        codeRepository.save(new OAuthLoginCode(
                HashUtils.sha256(rawCode),
                user,
                now.plus(CODE_LIFETIME)));
        return rawCode;
    }

    @Transactional
    public AuthResponse exchangeCode(String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            throw new UnauthorizedException("Invalid or expired OAuth login code");
        }

        Instant now = Instant.now();
        OAuthLoginCode code = codeRepository.findUsableForUpdate(HashUtils.sha256(rawCode), now)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired OAuth login code"));
        User user = code.getUser();
        codeRepository.delete(code);

        String token = jwtTokenProvider.generateToken(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getTokenVersion());
        return new AuthResponse(token, mapper.toUserDto(user));
    }
}
