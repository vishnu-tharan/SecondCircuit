package com.secondcircuit.config;

import com.secondcircuit.service.UserService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, UserService users, PasswordEncoder passwordEncoder)
            throws Exception {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(passwordEncoder);

        return http.authenticationProvider(provider)
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health", "/api/auth/csrf", "/api/categories", "/api/impact").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/login", "/logout").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/centers/apply").hasRole("USER")
                        .requestMatchers(HttpMethod.GET, "/api/centers/my-center").hasAnyRole("USER", "CENTER_STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/centers", "/api/centers/{id}").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/centers/my-center").hasRole("CENTER_STAFF")
                        .requestMatchers(HttpMethod.POST, "/api/ai/device-helper").hasRole("USER")
                        .requestMatchers(HttpMethod.POST, "/api/requests").hasRole("USER")
                        .requestMatchers(HttpMethod.GET, "/api/requests", "/api/requests/{id}").hasAnyRole("USER", "CENTER_STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/requests/{id}/accept", "/api/requests/{id}/reject",
                                "/api/requests/{id}/schedule", "/api/requests/{id}/receive", "/api/requests/{id}/processing",
                                "/api/requests/{id}/complete").hasRole("CENTER_STAFF")
                        .requestMatchers(HttpMethod.PUT, "/api/requests/{id}/outcomes").hasRole("CENTER_STAFF")
                        .requestMatchers(HttpMethod.PATCH, "/api/requests/{id}/cancel").hasAnyRole("USER", "CENTER_STAFF")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        .anyRequest().denyAll())
                .formLogin(form -> form.loginPage("/sign-in").loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .successHandler((request, response, authentication) -> response.setStatus(204))
                        .failureHandler((request, response, exception) -> {
                            if (exception instanceof AuthenticationServiceException) {
                                writeError(response, 503, "Sign-in is temporarily unavailable.");
                            } else {
                                writeError(response, 401, "The email or password is incorrect.");
                            }
                        }))
                .logout(logout -> logout.logoutUrl("/logout").deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                writeError(response, 401, "Please sign in to continue."))
                        .accessDeniedHandler((request, response, exception) ->
                                writeError(response, 403, "You do not have permission for this request.")))
                .requestCache(AbstractHttpConfigurer::disable)
                .addFilterBefore(new LoginAttemptFilter(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new SessionAccountFilter(users), AnonymousAuthenticationFilter.class)
                .build();
    }

    static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
