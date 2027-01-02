package com.app.usochicamochabackend.auth.security;

import com.app.usochicamochabackend.auth.application.service.UserDetailsServiceImp;
import com.app.usochicamochabackend.auth.security.filter.JwtTokenValidator;
import com.app.usochicamochabackend.auth.security.filter.UploadsAccessFilter;
import com.app.usochicamochabackend.auth.infrastructure.repository.UserRepositoryJpa;
import com.app.usochicamochabackend.auth.utils.JwtUtils;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    /**
     * Orígenes de la web (CORS de la API y conexiones al WebSocket, WebSocketConfig) cuando el perfil no
     * define {@code app.cors.origenes}. Producción define solo los suyos: sin front-test ni localhost
     * (auditoría H-19).
     */
    public static final String ORIGENES_POR_DEFECTO = "https://usochicamocha.co,https://web.usochicamocha.co,"
            + "http://front-test.usochicamocha.co,https://front-test.usochicamocha.co,"
            + "http://localhost:[*],http://127.0.0.1:[*]";

    /** Propiedad con los orígenes permitidos, separados por coma. */
    public static final String PROPIEDAD_ORIGENES = "${app.cors.origenes:" + ORIGENES_POR_DEFECTO + "}";

    @Value(PROPIEDAD_ORIGENES)
    private List<String> origenesWeb;

    private final JwtUtils jwtUtils;
    private final UserRepositoryJpa userRepository;

    /** Ver UploadsAccessFilter: "registrar" (por defecto) o "exigir". */
    @Value("${app.uploads.proteccion:registrar}")
    private String modoProteccionUploads;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new JwtTokenValidator(jwtUtils, userRepository), BasicAuthenticationFilter.class)
                .addFilterAfter(new UploadsAccessFilter(jwtUtils, userRepository, modoProteccionUploads), JwtTokenValidator.class)
                .authorizeHttpRequests(http -> {
                    // 1. Acceso Público (Auth, Swagger, Imágenes)
                    http.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    http.requestMatchers(HttpMethod.POST, "/api/v1/auth/**").permitAll();
                    http.requestMatchers(HttpMethod.GET, "/uploads/**").permitAll();
                    http.requestMatchers(HttpMethod.HEAD, "/uploads/**").permitAll();
                    http.requestMatchers(
                            "/swagger-ui/**",
                            "/v3/api-docs/**",
                            "/v3/api-docs.yaml",
                            "/api/v1/auth/**",
                            "/api/v1/moto/documento/imagen/**",
                            "/ws/**").permitAll();

                     // 2a. Cambios de aceite (ESPECÍFICO - debe venir ANTES de las rutas generales de /api/v1/vehicle/**, /api/v1/moto/**)
                    http.requestMatchers(HttpMethod.POST, "/api/oil-changes/motor", "/api/v1/oil-changes/motor").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/oil-changes/hydraulic", "/api/v1/oil-changes/hydraulic").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/vehicle/oil-change").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/moto/*/oil-change").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/oil-changes/**", "/api/v1/oil-changes/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/oil-changes/**", "/api/v1/oil-changes/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    // Corregir o eliminar un cambio de aceite ya registrado ("en caso de error"): solo ADMIN.
                    // La web solo le muestra Editar/Eliminar al ADMIN y el móvil nunca corrige.
                    http.requestMatchers(HttpMethod.PUT, "/api/oil-changes/**", "/api/v1/oil-changes/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.DELETE, "/api/oil-changes/**", "/api/v1/oil-changes/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/vehicle/oil-change/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/vehicle/oil-change/**").hasRole("ADMIN");

                    // 2b. Catálogos y marcas
                    http.requestMatchers(HttpMethod.GET, "/api/v1/catalog/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/catalog/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/catalog/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/catalog/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/brand/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/brand/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/brand/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/brand/**").hasRole("ADMIN");

                    // 2c. Lecturas generales (vehículos, motos, máquinas)
                    http.requestMatchers(HttpMethod.GET, "/api/v1/machine/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/vehicle/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/moto/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");

                    // 4. OPERARIO: inspecciones pre-operativas (vehículos, motos, máquinas)
                    http.requestMatchers(HttpMethod.POST, "/api/v1/vehicle-inspection/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/vehicle-inspection/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/moto/inspeccion").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/moto/inspeccion/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/inspection/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");

                    // 4b. Subestaciones (mantenimiento Civil/Eléctrico/Electromecánico)
                    // Lecturas del móvil (el OPERARIO solo usa la app; ver ApiService.kt del móvil).
                    http.requestMatchers(HttpMethod.GET,
                            "/api/v1/substation/disciplinas",
                            "/api/v1/substation/estaciones", "/api/v1/substation/actividades",
                            "/api/v1/substation/conjuntos", "/api/v1/substation/elementos",
                            "/api/v1/substation/equipos",
                            "/api/v1/substation/observaciones/frecuentes", "/api/v1/substation/criticos/frecuentes",
                            "/api/v1/substation/programacion",
                            "/api/v1/substation/motivos-retraso",
                            "/api/v1/substation/indicadores/cumplimiento",
                            "/api/v1/substation/ejecuciones", "/api/v1/substation/ejecuciones/*",
                            "/api/v1/substation/ejecuciones/por-programacion/*",
                            "/api/v1/substation/ordenes/asignadas")
                            .hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    // Lo demás (cronograma con borradores, dashboard, resumen, criticidad) es de la web.
                    http.requestMatchers(HttpMethod.GET, "/api/v1/substation/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    // Captura desde el móvil; el PUT es el "Editar registro" del móvil, por eso incluye OPERARIO.
                    http.requestMatchers(HttpMethod.POST, "/api/v1/substation/ejecuciones", "/api/v1/substation/ejecuciones/*/evidencia").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/substation/ejecuciones/*").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    // Seguimiento de hallazgos (web).
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/substation/hallazgos/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    // Órdenes de trabajo de estación: las crean, editan, verifican y anulan Supervisor y Admin.
                    http.requestMatchers(HttpMethod.POST, "/api/v1/substation/ordenes").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/substation/ordenes/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    // Cronograma: el supervisor arma el borrador, publica la primera vez y pide aprobación para lo demás
                    // (lo decide SubstationCronogramaService). Aprobar, rechazar y deshacer: solo ADMIN (regla de abajo).
                    http.requestMatchers(HttpMethod.POST,
                            "/api/v1/substation/cronograma/citas", "/api/v1/substation/cronograma/citas/*/restaurar",
                            "/api/v1/substation/cronograma/copiar", "/api/v1/substation/cronograma/publicar",
                            "/api/v1/substation/cronograma/solicitudes", "/api/v1/substation/cronograma/solicitudes/*/retirar")
                            .hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/substation/cronograma/citas/semana").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.DELETE,
                            "/api/v1/substation/cronograma/citas/*", "/api/v1/substation/cronograma/borrador")
                            .hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    // Cualquier otra escritura (aprobar cambios del cronograma, catálogos): solo ADMIN.
                    http.requestMatchers("/api/v1/substation/**").hasRole("ADMIN");

                    // Lecturas de inspección (móvil + supervisor + admin)
                    http.requestMatchers(HttpMethod.GET, "/api/v1/inspection/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/vehicle-inspection/documentos/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/vehicle-inspection/validar-kilometraje").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/vehicle-inspection/reports/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");

                    // 6. SUPERVISOR_OPERATIVO + OPERARIO: lectura de reportes y monitoreo web
                    http.requestMatchers(HttpMethod.GET, "/api/v1/order/pendientes").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/order/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/curriculum/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/results/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");

                    // 8. Gestión administrativa (crear/editar: ADMIN + SUPERVISOR_OPERATIVO; eliminar: solo ADMIN)
                    http.requestMatchers(HttpMethod.POST, "/api/v1/machine").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/machine/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/machine/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/vehicle").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/vehicle/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");

                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/vehicle/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/moto").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/moto/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/moto/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/user/me").authenticated();
                    http.requestMatchers("/api/v1/user/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/order/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/order/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/order/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/curriculum/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/results/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers("/api/actions/**", "/api/v1/actions/**").hasRole("ADMIN");
                    http.requestMatchers("/new-data/notifications/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/admin/documents/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/oil/brand/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/oil/brand/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/oil/brand/**").hasAnyRole("ADMIN", "SUPERVISOR_OPERATIVO");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/oil/brand/**").hasRole("ADMIN");

                    // 9. Alertas preventivas (web + móvil: OPERARIO, SUPERVISOR_OPERATIVO y ADMIN pueden verlas
                    http.requestMatchers(HttpMethod.GET, "/api/v1/alerts/debug/**").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/alerts/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    // Recalcular y descartar alertas es de la web (campana de notificaciones), que el
                    // OPERARIO no usa. La limpieza masiva solo la hace ADMIN.
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/alerts/cleanup").hasRole("ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/alerts/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/alerts/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");

                    // 5. Combustibles
                    http.requestMatchers(HttpMethod.POST, "/api/v1/fuel/purchases").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/fuel/purchases").hasAnyRole( "SUPERVISOR_OPERATIVO", "ADMIN");

                    http.requestMatchers(HttpMethod.POST, "/api/v1/fuel/refueling").hasAnyRole( "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/fuel/refueling").hasAnyRole(  "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.PUT, "/api/v1/fuel/refueling/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.DELETE, "/api/v1/fuel/refueling/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");

                    http.requestMatchers(HttpMethod.GET, "/api/v1/fuel/dashboard/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers("/api/v1/fuel/monthly-discount/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/fuel/almacen/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/fuel/rendimiento/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.GET, "/api/v1/fuel/distribucion").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers(HttpMethod.POST, "/api/v1/fuel/reintegros").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    // Combustibles: SUPERVISOR_OPERATIVO tiene CRUD completo, igual que ADMIN (incluida
                    // la configuración de consumo estándar por activo).
                    http.requestMatchers("/api/v1/fuel/config/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");
                    // Catálogo de tipos, reporte de tanqueos (con precios) y cualquier otra ruta de fuel no
                    // listada arriba: solo la web (SUPERVISOR_OPERATIVO y ADMIN). El móvil no usa combustible.
                    http.requestMatchers("/api/v1/fuel/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");

                    // Presión de llantas: el móvil descarga perfiles y asignaciones; la configuración
                    // la administran ADMIN y SUPERVISOR_OPERATIVO (igual que la de combustible).
                    http.requestMatchers(HttpMethod.GET, "/api/v1/tire/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.requestMatchers("/api/v1/tire/**").hasAnyRole("SUPERVISOR_OPERATIVO", "ADMIN");

                    // Cualquier otra petición: solo ADMIN
                    // Descargas a Excel: el motor revisa el rol de cada reporte (403 si no le toca).
                    http.requestMatchers(HttpMethod.GET, "/api/v1/reportes", "/api/v1/reportes/**").hasAnyRole("OPERARIO", "SUPERVISOR_OPERATIVO", "ADMIN");
                    http.anyRequest().hasRole("ADMIN");
                })
                .exceptionHandling(ex -> ex
                        .accessDeniedHandler(accessDeniedHandler())
                        .authenticationEntryPoint(authenticationEntryPoint()));

        return httpSecurity.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration)
            throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(origenesWeb);
        configuration.addAllowedHeader("*");
        configuration.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowCredentials(true);
        // La web lee el nombre del archivo que pone el motor de reportes a Excel.
        configuration.setExposedHeaders(List.of("Content-Disposition"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider(UserDetailsServiceImp userDetailsService) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Petición sin token a una ruta protegida: 401 (antes respondía 403, como si fuera falta de
     * permisos, y los clientes no intentaban renovar la sesión). 403 queda para "sin permiso".
     */
    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, ex) -> {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\": \"Authentication required\"}");
        };
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, ex) -> {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\": \"Access denied\"}");
        };
    }

}
