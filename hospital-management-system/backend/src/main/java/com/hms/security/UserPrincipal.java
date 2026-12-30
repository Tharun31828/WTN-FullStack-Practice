package com.hms.security;

import com.hms.user.Permission;
import com.hms.user.Role;
import com.hms.user.User;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Getter
public class UserPrincipal implements UserDetails {
    private final String id;
    private final String email;
    private final String fullName;
    private final String password;
    private final boolean active;
    private final Set<String> roleNames;
    private final Set<String> permissionNames;
    private final Collection<? extends GrantedAuthority> authorities;

    public UserPrincipal(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.fullName = user.getFullName();
        this.password = user.getPasswordHash();
        this.active = user.isActive() && user.getDeletedAt() == null;
        this.roleNames = user.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
        this.permissionNames = user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getName)
                .collect(Collectors.toSet());

        Set<GrantedAuthority> auths = new HashSet<>();
        for (String r : roleNames) {
            auths.add(new SimpleGrantedAuthority("ROLE_" + r));
        }
        for (String p : permissionNames) {
            auths.add(new SimpleGrantedAuthority(p));
        }
        this.authorities = auths;
    }

    public boolean hasRole(String role) {
        return roleNames.contains(role);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
