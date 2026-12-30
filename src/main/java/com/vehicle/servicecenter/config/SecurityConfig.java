package com.vehicle.servicecenter.config;

import com.vehicle.servicecenter.security.CustomUserDetailsService;
import com.vehicle.servicecenter.security.RoleBasedAuthSuccessHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final RoleBasedAuthSuccessHandler successHandler;

    public SecurityConfig(CustomUserDetailsService userDetailsService,
                          RoleBasedAuthSuccessHandler successHandler) {
        this.userDetailsService = userDetailsService;
        this.successHandler = successHandler;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    @org.springframework.core.annotation.Order(1)
    public SecurityFilterChain staticResourcesFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico")
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .requestCache(c -> c.disable())
            .securityContext(c -> c.disable())
            .sessionManagement(c -> c.disable())
            .headers(headers -> headers.cacheControl(c -> c.disable()));
        return http.build();
    }

    @Bean
    @org.springframework.core.annotation.Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authenticationProvider(authenticationProvider())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/", "/home", "/login", "/register", "/error", "/access-denied",
                    "/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico"
                ).permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/reviews", "/contractors").permitAll()
                .requestMatchers("/h2-console/**").permitAll()
                // Admin-only routes
                .requestMatchers(
                    "/admin/**",
                    "/customers/**",
                    "/mechanics/**",
                    "/reports/**",
                    "/settings/**",
                    "/reviews/*/delete",
                    "/contractors/save",
                    "/contractors/*/toggle",
                    "/contractors/*/delete",
                    "/inventory/parts/**",
                    "/inventory/suppliers/**",
                    "/api/admin/**",
                    "/api/dashboard/**",
                    "/api/customers/**"
                ).hasRole("ADMIN")
                // Mechanic & Admin routes
                .requestMatchers("/mechanic/**").hasRole("MECHANIC")
                .requestMatchers("/inventory").hasAnyRole("ADMIN", "MECHANIC")
                // Customer & Admin routes
                .requestMatchers("/customer/**").hasRole("CUSTOMER")
                // Shared authenticated routes (ownership enforced inside services)
                .requestMatchers(
                    "/vehicles/**",
                    "/appointments/**",
                    "/services/**",
                    "/tracking/**",
                    "/invoices/**",
                    "/history/**",
                    "/notifications/**",
                    "/profile/**",
                    "/api/**"
                ).authenticated()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .usernameParameter("email")
                .passwordParameter("password")
                .successHandler(successHandler)
                .failureUrl("/login?error=true")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutRequestMatcher(new AntPathRequestMatcher("/logout", "POST"))
                .logoutSuccessUrl("/login?logout=true")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
            )
            .sessionManagement(session -> session
                .maximumSessions(3)
            )
            .exceptionHandling(ex -> ex
                .accessDeniedPage("/access-denied")
            )
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/h2-console/**")
            )
            .headers(headers -> headers
                .frameOptions(frame -> frame.sameOrigin())
            );

        return http.build();
    }
}
