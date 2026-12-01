package com.elearning.authservice.service;

import com.elearning.authservice.dto.request.AuthenticationRequest;
import com.elearning.authservice.dto.request.IntrospectRequest;
import com.elearning.authservice.dto.request.LogoutRequest;
import com.elearning.authservice.dto.request.RefreshRequest;
import com.elearning.authservice.dto.response.AuthenticationResponse;
import com.elearning.authservice.dto.response.IntrospectResponse;
import com.elearning.authservice.entity.InvalidatedToken;
import com.elearning.authservice.entity.User;
import com.elearning.authservice.exception.AppException;
import com.elearning.authservice.exception.ErrorCode;
import com.elearning.authservice.repository.InvalidatedTokenRepository;
import com.elearning.authservice.repository.UserRepository;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationService {
    private final UserRepository userRepository;
    private final InvalidatedTokenRepository invalidatedTokenRepository;
    @Value("${jwt.signerKey}")
    private String signerKey;

    @Value("${jwt.valid-duration}")
    private long VALID_DURATION;

    @Value("${jwt.refreshable-duration}")
    private long REFRESHABLE_DURATION;

    public IntrospectResponse introspect(IntrospectRequest request)
            throws JOSEException, ParseException {

        var token = request.getToken();
        boolean inValid = true;
        try {
            verifyToken(token);
        }catch (AppException e){
            inValid = false;
        }
        return IntrospectResponse.builder()
                .valid(inValid)
                .build();
    }

    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        User user = authenticateUser(request);
        return createAuthenticationResponse(user);
    }

    public AuthenticationResponse authenticateAdmin(AuthenticationRequest request) {
        User user = authenticateUser(request);
        if (!"ADMIN".equals(user.getRole())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return createAuthenticationResponse(user);
    }

    @Transactional
    public AuthenticationResponse authenticateGoogle(String email, String fullName, String avatarUrl) {
        User user = userRepository.findByUsername(email).orElseGet(() -> userRepository.save(User.builder()
                .username(email)
                .password(new BCryptPasswordEncoder(10).encode(UUID.randomUUID().toString()))
                .fullName(fullName == null || fullName.isBlank() ? email : fullName)
                .avatarUrl(avatarUrl)
                .role("")
                .accountStatus("ACTIVE")
                .build()));

        if ("ADMIN".equals(user.getRole())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        rejectLockedAccount(user);

        if (user.getRole() == null || user.getRole().isBlank()) {
            return AuthenticationResponse.builder()
                    .token(generatePendingRoleToken(user))
                    .authenticated(true)
                    .requiresRole(true)
                    .build();
        }

        return createAuthenticationResponse(user);
    }

    @Transactional
    public AuthenticationResponse setRole(String token, String role) throws ParseException, JOSEException {
        if (!"USER".equals(role) && !"TEACHER".equals(role)) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        SignedJWT signedJWT = verifyToken(token);
        if (!Boolean.TRUE.equals(signedJWT.getJWTClaimsSet().getClaim("role_pending"))) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        String username = signedJWT.getJWTClaimsSet().getSubject();
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
        if (user.getRole() != null && !user.getRole().isBlank()) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        user.setRole(role);
        userRepository.save(user);
        invalidatedTokenRepository.save(InvalidatedToken.builder()
                .id(signedJWT.getJWTClaimsSet().getJWTID())
                .expiryTime(signedJWT.getJWTClaimsSet().getExpirationTime())
                .build());

        return createAuthenticationResponse(user);
    }

    private User authenticateUser(AuthenticationRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
        boolean authenticated = user.getPassword() != null
                && request.getPassword() != null
                && passwordEncoder.matches(request.getPassword(), user.getPassword());

        if (!authenticated) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        rejectLockedAccount(user);
        return user;
    }

    private void rejectLockedAccount(User user) {
        if ("LOCKED".equals(user.getAccountStatus())) {
            throw new AppException(ErrorCode.ACCOUNT_LOCKED);
        }
    }

    private AuthenticationResponse createAuthenticationResponse(User user) {
        var accessToken = generateToken(user, VALID_DURATION, false);
        var refreshToken = generateToken(user, REFRESHABLE_DURATION, true);

        return AuthenticationResponse.builder()
                .token(accessToken)
                .refreshToken(refreshToken)
                .authenticated(true)
                .build();
    }

    private String generatePendingRoleToken(User user) {
        JWSHeader header = new JWSHeader(JWSAlgorithm.HS256);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getUsername())
                .issuer("zentipol.com")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .jwtID(UUID.randomUUID().toString())
                .claim("userId", user.getId())
                .claim("role_pending", true)
                .build();

        JWSObject jwsObject = new JWSObject(header, new Payload(claims.toJSONObject()));
        try {
            jwsObject.sign(new MACSigner(signerKey.getBytes()));
            return jwsObject.serialize();
        } catch (JOSEException e) {
            log.error("Cannot create pending role token", e);
            throw new RuntimeException(e);
        }
    }

    public void logout(LogoutRequest request) throws ParseException, JOSEException {
        var signToken = verifyToken(request.getToken());
        String jti = signToken.getJWTClaimsSet().getJWTID();
        Date expiryTime = signToken.getJWTClaimsSet().getExpirationTime();

        InvalidatedToken invalidatedToken = InvalidatedToken.builder()
                .id(jti)
                .expiryTime(expiryTime)
                .build();
        invalidatedTokenRepository.save(invalidatedToken);
    }

    public AuthenticationResponse refreshToken(RefreshRequest request) throws ParseException, JOSEException {
        var signedJWT = verifyToken(request.getToken());

        var jit = signedJWT.getJWTClaimsSet().getJWTID();
        var expiryTime = signedJWT.getJWTClaimsSet().getExpirationTime();

        InvalidatedToken invalidatedToken =
                InvalidatedToken.builder().id(jit).expiryTime(expiryTime).build();

        invalidatedTokenRepository.save(invalidatedToken);

        var username = signedJWT.getJWTClaimsSet().getSubject();

        var user =
                userRepository.findByUsername(username).orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));

        var newAccessToken = generateToken(user, VALID_DURATION, false);
        var newRefreshToken = generateToken(user, REFRESHABLE_DURATION, true);

        return AuthenticationResponse.builder()
                .token(newAccessToken)
                .refreshToken(newRefreshToken)
                .authenticated(true)
                .build();
    }

    private SignedJWT verifyToken(String token) throws JOSEException, ParseException {
        SignedJWT signedJWT = SignedJWT.parse(token);
        JWSVerifier verifier = new MACVerifier(signerKey.getBytes());

        Date expiryTime = signedJWT.getJWTClaimsSet().getExpirationTime();
        boolean verified = signedJWT.verify(verifier);

        if(!(verified && expiryTime.after(new Date()))){
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        if(invalidatedTokenRepository.existsById(signedJWT.getJWTClaimsSet().getJWTID())){
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        User user = userRepository.findByUsername(signedJWT.getJWTClaimsSet().getSubject())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
        rejectLockedAccount(user);

        return signedJWT;
    }

    private String generateToken(User user, long expirationTimeInSeconds, boolean isRefresh) {

        JWSHeader header = new JWSHeader(JWSAlgorithm.HS256);

        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                .subject(user.getUsername())
                .issuer("zentipol.com")
                .issueTime(new Date())
                .expirationTime(
                        Date.from(Instant.now().plus(expirationTimeInSeconds, ChronoUnit.SECONDS))
                )
                .jwtID(UUID.randomUUID().toString())
                .claim("userId", user.getId())
                .claim("email", user.getUsername())
                .claim("name", user.getFullName());

        if (!isRefresh && user.getRole() != null && !user.getRole().isEmpty()) {
            claimsBuilder.claim("scope", "ROLE_" + user.getRole());
        }

        JWTClaimsSet jwtClaimsSet = claimsBuilder.build();

        JWSObject jwsObject =
                new JWSObject(header, new Payload(jwtClaimsSet.toJSONObject()));

        try {
            jwsObject.sign(new MACSigner(signerKey.getBytes()));
            return jwsObject.serialize();
        } catch (JOSEException e) {
            log.error("Cannot create token", e);
            throw new RuntimeException(e);
        }
    }

}