package com.secondcircuit.config;

import com.secondcircuit.model.User;
import com.secondcircuit.service.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

class SessionAccountFilter extends OncePerRequestFilter {

    private static final PathPatternRequestMatcher API = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
    private static final PathPatternRequestMatcher HEALTH = PathPatternRequestMatcher.withDefaults().matcher("/api/health");
    private static final PathPatternRequestMatcher CSRF =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/auth/csrf");
    private static final PathPatternRequestMatcher REGISTER =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/register");
    private static final PathPatternRequestMatcher CATEGORIES =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/categories");
    private static final PathPatternRequestMatcher IMPACT =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/impact");
    private static final PathPatternRequestMatcher DIRECTORY =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/centers");
    private static final PathPatternRequestMatcher CENTER_DETAILS =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/centers/{id}");
    private static final PathPatternRequestMatcher OWN_CENTER =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/centers/my-center");
    private final UserService users;

    SessionAccountFilter(UserService users) {
        this.users = users;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !API.matches(request) || HEALTH.matches(request) || CSRF.matches(request)
                || REGISTER.matches(request) || CATEGORIES.matches(request)
                || IMPACT.matches(request) || DIRECTORY.matches(request)
                || (CENTER_DETAILS.matches(request) && !OWN_CENTER.matches(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            chain.doFilter(request, response);
            return;
        }
        User user;
        User.Role role;
        try {
            user = users.findActiveAccount(authentication.getName()).orElse(null);
            role = user == null ? null : users.effectiveRole(user);
        } catch (DataAccessException exception) {
            SecurityConfig.writeError(response, 503, "Account information is temporarily unavailable.");
            return;
        }
        if (user == null) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
            SecurityConfig.writeError(response, 401, "Please sign in again.");
            return;
        }
        SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + role.name());
        if (!authentication.getAuthorities().contains(authority)) {
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    user.getId(), null, List.of(authority)));
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }
}
