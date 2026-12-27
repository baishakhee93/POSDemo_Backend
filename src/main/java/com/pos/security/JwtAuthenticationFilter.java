package com.pos.security;

import com.pos.entity.Permission;
import com.pos.entity.Role;
import com.pos.entity.UserAccount;
import com.pos.repository.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.*;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserAccountRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserAccountRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            jwtService.parseAndValidate(token).ifPresent(claims -> {
                String email = Objects.toString(claims.get("sub"), null);
                if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                    userRepository.findByEmailIgnoreCaseAndDeletedFalse(email)
                            .filter(UserAccount::isActive)
                            .ifPresent(user -> {
                                Set<GrantedAuthority> authorities = new HashSet<>();
                                for (Role role : user.getRoles()) {
                                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role.getName()));
                                    for (Permission perm : role.getPermissions()) {
                                        authorities.add(new SimpleGrantedAuthority(perm.getCode()));
                                    }
                                }
                                UsernamePasswordAuthenticationToken authentication =
                                        new UsernamePasswordAuthenticationToken(user.getEmail(), null, authorities);
                                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                                SecurityContextHolder.getContext().setAuthentication(authentication);
                            });
                }
            });
        }
        filterChain.doFilter(request, response);
    }
}
