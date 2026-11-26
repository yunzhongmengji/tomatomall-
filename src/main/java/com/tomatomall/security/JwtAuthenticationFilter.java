package com.tomatomall.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";
    public static final String LEGACY_TOKEN_HEADER = "token";

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRedisService tokenRedisService;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, TokenRedisService tokenRedisService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenRedisService = tokenRedisService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (StringUtils.hasText(token) && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtTokenProvider.parseClaims(token);
                String tokenType = jwtTokenProvider.getTokenType(claims);
                String jti = claims.getId();

                if (JwtTokenProvider.TOKEN_TYPE_ACCESS.equals(tokenType) && !tokenRedisService.isBlacklisted(jti)) {
                    Long userId = jwtTokenProvider.getUserId(claims);
                    String username = claims.getSubject();
                    String userType = jwtTokenProvider.getUserType(claims);
                    List<String> roles = jwtTokenProvider.getRoles(claims);
                    long expireTimeMs = claims.getExpiration().getTime();

                    LoginUserPrincipal principal = new LoginUserPrincipal(
                            userId, username, userType, roles, jti, token, expireTimeMs
                    );
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException ex) {
                logger.debug("Invalid JWT token on path {}: {}", request.getRequestURI(), ex.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    public static String resolveToken(HttpServletRequest request) {
        String authHeader = request.getHeader(AUTHORIZATION_HEADER);
        if (StringUtils.hasText(authHeader) && authHeader.startsWith(BEARER_PREFIX)) {
            return authHeader.substring(BEARER_PREFIX.length()).trim();
        }
        String legacyToken = request.getHeader(LEGACY_TOKEN_HEADER);
        if (StringUtils.hasText(legacyToken)) {
            return legacyToken.trim();
        }
        return null;
    }
}
