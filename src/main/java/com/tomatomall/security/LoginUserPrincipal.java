package com.tomatomall.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Getter
public class LoginUserPrincipal implements UserDetails {

    private final Long userId;
    private final String username;
    private final String userType;
    private final List<String> roles;
    private final String jti;
    private final String rawToken;
    private final long expireTimeMs;
    private final Collection<? extends GrantedAuthority> authorities;

    public LoginUserPrincipal(Long userId,
                              String username,
                              String userType,
                              List<String> roles,
                              String jti,
                              String rawToken,
                              long expireTimeMs) {
        this.userId = userId;
        this.username = username;
        this.userType = userType;
        this.roles = roles == null ? Collections.emptyList() : roles;
        this.jti = jti;
        this.rawToken = rawToken;
        this.expireTimeMs = expireTimeMs;
        this.authorities = this.roles.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return "";
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
