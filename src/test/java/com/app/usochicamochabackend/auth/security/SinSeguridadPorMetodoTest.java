package com.app.usochicamochabackend.auth.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los permisos se deciden SOLO en {@link SecurityConfig} (requestMatchers por URL). El proyecto no
 * tiene @EnableMethodSecurity, así que un @PreAuthorize / @Secured / @RolesAllowed no hace nada y
 * engaña a quien lo lee (pasó: había reglas «solo ADMIN» que en realidad no se cumplían).
 * Si algún día se activa la seguridad por método, borrar esta prueba a propósito.
 */
class SinSeguridadPorMetodoTest {

    private static final List<String> PROHIBIDAS = List.of(
            "org.springframework.security.access.prepost.PreAuthorize",
            "org.springframework.security.access.prepost.PostAuthorize",
            "org.springframework.security.access.annotation.Secured",
            "jakarta.annotation.security.RolesAllowed");

    @Test
    @DisplayName("Ninguna clase usa anotaciones de seguridad por método (no se aplican)")
    void sinAnotacionesInertes() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*")));
        List<String> encontradas = new ArrayList<>();
        int revisadas = 0;
        for (BeanDefinition bd : scanner.findCandidateComponents("com.app.usochicamochabackend")) {
            Class<?> clase = Class.forName(bd.getBeanClassName(), false, getClass().getClassLoader());
            revisadas++;
            revisar(clase, clase.getName(), encontradas);
            for (Method m : clase.getDeclaredMethods()) {
                revisar(m, clase.getSimpleName() + "#" + m.getName(), encontradas);
            }
        }
        assertThat(revisadas).as("El escaneo debe recorrer las clases del proyecto").isGreaterThan(100);
        assertThat(encontradas)
                .as("Mueva estas reglas a SecurityConfig: las anotaciones por método no se aplican")
                .isEmpty();
    }

    private static void revisar(AnnotatedElement elemento, String donde, List<String> encontradas) {
        for (Annotation a : elemento.getAnnotations()) {
            if (PROHIBIDAS.contains(a.annotationType().getName())) {
                encontradas.add(donde + " @" + a.annotationType().getSimpleName());
            }
        }
    }
}
