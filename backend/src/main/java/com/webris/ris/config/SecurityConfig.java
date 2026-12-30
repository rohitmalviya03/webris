package com.webris.ris.config;

import com.webris.ris.security.CustomUserDetailsService;
import com.webris.ris.security.JwtAuthenticationEntryPoint;
import com.webris.ris.security.JwtAuthenticationFilter;
import com.webris.ris.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final JwtAuthenticationEntryPoint unauthorizedHandler;
    private final JwtTokenProvider tokenProvider;

    /** Comma-separated allowed origins from application.yml / CORS_ALLOWED_ORIGINS env var. */
    @Value("${cors.allowed-origins}")
    private String allowedOriginsRaw;

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(tokenProvider, userDetailsService);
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
        // Do NOT hide UserNotFoundException — we need to distinguish disabled/locked from bad creds
        provider.setHideUserNotFoundExceptions(false);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> origins = Arrays.asList(allowedOriginsRaw.split(","));

        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Authorization"));
        // allowCredentials is safe with explicit origins (not wildcard)
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        // The public contact form is also posted from the LabNexa company site (no cookies, POST only)
        CorsConfiguration publicForm = new CorsConfiguration();
        List<String> formOrigins = new java.util.ArrayList<>(origins);
        formOrigins.addAll(List.of("https://labnexa.in", "https://www.labnexa.in"));
        publicForm.setAllowedOrigins(formOrigins);
        publicForm.setAllowedMethods(List.of("POST", "OPTIONS"));
        publicForm.setAllowedHeaders(List.of("Content-Type"));
        publicForm.setAllowCredentials(false);
        publicForm.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/public/**", publicForm);
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(AbstractHttpConfigurer::disable)
            .exceptionHandling(ex -> ex.authenticationEntryPoint(unauthorizedHandler))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Only the login endpoint is truly public
                .requestMatchers("/auth/login").permitAll()
                // Home-page quote form (validated, rate-limited, honeypot)
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/public/contact").permitAll()
                // Razorpay payment webhook (checked with the webhook secret signature)
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/public/razorpay/webhook").permitAll()
                // Branch logos on printed reports (PNG/JPG only, checked on upload)
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/public/branch-logo/**").permitAll()
                // Swagger / OpenAPI UI (dev convenience — no sensitive data exposed here)
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                // Health/info probes are public for load-balancer liveness checks
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                // All other actuator endpoints are restricted to SUPER_ADMIN
                .requestMatchers("/actuator/**").hasRole("SUPER_ADMIN")
                // Everything else requires a valid JWT
                .anyRequest().authenticated()
            );

        http.authenticationProvider(authenticationProvider());
        http.addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
